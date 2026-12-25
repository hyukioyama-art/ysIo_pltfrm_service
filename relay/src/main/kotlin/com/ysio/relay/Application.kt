package com.ysio.relay

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.origin
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Semaphore

internal const val HEADER_RELEVANT_HISTORY_PROP = "X-Relevant-History-Prop"

@OptIn(ExperimentalSerializationApi::class)
internal val relayJson = Json {
    classDiscriminator = "t"
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

private data class Member(
    val memberId: String,
    val deviceId: String,
    val displayName: String?,
    @Volatile var lastSeenMs: Long,
    val session: DefaultWebSocketServerSession,
)

private data class PartyRoom(
    val code: String,
    val secret: String,
    val members: MutableSet<Member> = CopyOnWriteArraySet(),
    val anomalyEngine: MultivariateEwmaEngine,
)

fun main() {
    val port = (System.getenv("YSIO_RELAY_PORT") ?: "8080").toIntOrNull() ?: 8080
    val host = System.getenv("YSIO_RELAY_HOST") ?: "0.0.0.0"
    val trustedProxies = System.getenv("YSIO_RELAY_TRUSTED_PROXIES")
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?.toSet()
        ?: emptySet()
    val minSecretLen = (System.getenv("YSIO_RELAY_MIN_SECRET_LEN")?.toIntOrNull() ?: 16).coerceAtLeast(1)
    val maxActiveRooms = (System.getenv("YSIO_RELAY_MAX_ACTIVE_ROOMS")?.toIntOrNull() ?: 1_024).coerceAtLeast(1)
    val creationToken = System.getenv("YSIO_RELAY_CREATION_TOKEN")?.trim()?.takeIf { it.isNotEmpty() }
    val maxBuckets = (System.getenv("YSIO_RELAY_MAX_BUCKETS")?.toIntOrNull() ?: 10_000).coerceAtLeast(1)
    val maxHeartbeatBytes = (System.getenv("YSIO_RELAY_MAX_HEARTBEAT_BYTES")?.toIntOrNull() ?: 256).coerceAtLeast(32)
    val maxRelayWireBytes = (System.getenv("YSIO_RELAY_MAX_RELAY_WIRE_BYTES")?.toLongOrNull() ?: 12_288L).coerceAtLeast(256L)
    val ewmaMinStddev = (System.getenv("YSIO_RELAY_EWMA_MIN_STDDEV")?.toDoubleOrNull() ?: 4_096.0).coerceAtLeast(1.0)
    val buildSha = System.getenv("YSIO_RELAY_BUILD_SHA")?.trim()?.takeIf { it.isNotEmpty() } ?: "unknown"

    val rateLimitConfig = RelayRateLimitConfig(
        maxBuckets = maxBuckets,
        maxHeartbeatBytes = maxHeartbeatBytes,
        maxRelayWireBytes = maxRelayWireBytes,
    )
    val anomalyConfig = RelayAnomalyConfig(
        minStddev = ewmaMinStddev,
    )
    val securityConfig = RelaySecurityConfig(
        trustedProxyCidrs = trustedProxies,
        minSecretLength = minSecretLen,
        maxActiveRooms = maxActiveRooms,
        roomCreationToken = creationToken,
    )

    embeddedServer(Netty, port = port, host = host) {
        relayModule(
            rateLimitConfig = rateLimitConfig,
            anomalyConfig = anomalyConfig,
            securityConfig = securityConfig,
            buildSha = buildSha,
        )
    }.start(wait = true)
}

/**
 * Stateless, ciphertext-opaque Ktor relay module.
 * Enforces fail-closed `X-Relevant-History-Prop` verification, trusted-proxy CIDR gating on
 * `X-Forwarded-For`, anti-squatting [PartyRoom] creation bounds, bounded rate-limit buckets,
 * strict [WsInboundFrame] decoding, bounded heartbeat/relay frame sizes, and O(1) EWMA anomaly detection.
 */
fun Application.relayModule(
    rateLimitConfig: RelayRateLimitConfig = RelayRateLimitConfig(),
    anomalyConfig: RelayAnomalyConfig = RelayAnomalyConfig(),
    securityConfig: RelaySecurityConfig = RelaySecurityConfig(),
    clock: () -> Long = System::currentTimeMillis,
    buildSha: String = "unknown",
) {
    val rooms = ConcurrentHashMap<String, PartyRoom>()
    val activeRoomPermits = Semaphore(securityConfig.maxActiveRooms)
    val proxyMatcher = TrustedProxyMatcher(securityConfig.trustedProxyCidrs)
    val requestLimiter = FixedWindowRateLimiter(
        windowMs = rateLimitConfig.windowMs,
        maxEvents = rateLimitConfig.maxRequestsPerWindow,
        maxBuckets = rateLimitConfig.maxBuckets,
        clock = clock,
    )
    val frameLimiter = FixedWindowRateLimiter(
        windowMs = rateLimitConfig.windowMs,
        maxEvents = rateLimitConfig.maxFramesPerWindow,
        maxBuckets = rateLimitConfig.maxBuckets,
        clock = clock,
    )

    install(ContentNegotiation) {
        json(relayJson)
    }

    install(WebSockets) {
        pingPeriod = Duration.ofSeconds(15)
        timeout = Duration.ofSeconds(30)
        maxFrameSize = rateLimitConfig.maxFrameBytes
        masking = false
    }

    routing {
        get("/health") {
            val clientKey = call.clientBoundaryKey(proxyMatcher)
            val requestId = sanitizeRequestId(call.request.headers["X-Request-Id"])
            if (!requestLimiter.tryAcquire("http:$clientKey")) {
                emitPolicyAudit(
                    application = application,
                    eventType = "http_rate_limited",
                    timestampMs = clock(),
                    requestId = requestId,
                    clientKey = clientKey,
                    clientFp = call.request.headers["X-Verified-Client-FP"],
                    closeCode = HttpStatusCode.TooManyRequests.value,
                    reason = "rate limit exceeded",
                )
                call.respond(
                    HttpStatusCode.TooManyRequests,
                    HealthResponse(ok = false, error = "rate limit exceeded")
                )
                return@get
            }

            val prop = call.request.headers[HEADER_RELEVANT_HISTORY_PROP]
            if (prop.isNullOrBlank()) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    HealthResponse(ok = false, error = "missing $HEADER_RELEVANT_HISTORY_PROP")
                )
                return@get
            }

            val activeSessions = rooms.values.sumOf { it.members.size }
            call.respond(
                HealthResponse(
                    ok = true,
                    service = "ysio-relay",
                    timeMs = clock(),
                    buildSha = buildSha,
                    provenance = BuildProvenance(buildSha = buildSha),
                    telemetry = RelayRuntimeGauges(
                        activeRooms = rooms.size,
                        activeSessions = activeSessions,
                        rateLimiterBuckets = requestLimiter.bucketCount(),
                    ),
                )
            )
        }

        webSocket("/party/{code}") {
            val clientKey = call.clientBoundaryKey(proxyMatcher)
            val requestId = sanitizeRequestId(call.request.headers["X-Request-Id"])
            val clientFp = call.request.headers["X-Verified-Client-FP"]
            if (!requestLimiter.tryAcquire("ws:$clientKey")) {
                close(CloseReason(CloseReason.Codes.TRY_AGAIN_LATER, "rate limit exceeded"))
                return@webSocket
            }

            val code = call.parameters["code"]?.trim().orEmpty()
            if (code.isBlank() || code.length > securityConfig.maxPartyCodeLength) {
                close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "invalid party code"))
                return@webSocket
            }

            val secret = call.request.headers[HEADER_RELEVANT_HISTORY_PROP]?.trim().orEmpty()
            if (secret.isBlank()) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "missing $HEADER_RELEVANT_HISTORY_PROP"))
                return@webSocket
            }
            if (secret.length < securityConfig.minSecretLength) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "party secret too short"))
                return@webSocket
            }

            val providedCreationToken = call.request.headers[HEADER_RELAY_CREATION_GATE]?.trim().orEmpty()
            var creationRejection: CloseReason? = null

            val room = rooms.compute(code) { _, existing ->
                if (existing != null) {
                    existing
                } else {
                    val requiredToken = securityConfig.roomCreationToken
                    if (requiredToken != null &&
                        (providedCreationToken.isEmpty() || !constantTimeEquals(requiredToken, providedCreationToken))
                    ) {
                        creationRejection = CloseReason(
                            CloseReason.Codes.VIOLATED_POLICY,
                            "unauthorized room creation"
                        )
                        null
                    } else if (!activeRoomPermits.tryAcquire()) {
                        creationRejection = CloseReason(
                            CloseReason.Codes.TRY_AGAIN_LATER,
                            "max active rooms reached"
                        )
                        null
                    } else {
                        PartyRoom(
                            code = code,
                            secret = secret,
                            anomalyEngine = MultivariateEwmaEngine(
                                alpha = anomalyConfig.alpha,
                                k = anomalyConfig.k,
                                minSamples = anomalyConfig.minSamples,
                                minStddev = anomalyConfig.minStddev,
                            ),
                        )
                    }
                }
            }

            if (room == null) {
                close(creationRejection ?: CloseReason(CloseReason.Codes.VIOLATED_POLICY, "room unavailable"))
                return@webSocket
            }

            if (!constantTimeEquals(room.secret, secret)) {
                if (room.members.isEmpty() && rooms.remove(code, room)) {
                    activeRoomPermits.release()
                }
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "invalid party secret"))
                return@webSocket
            }

            val memberId = UUID.randomUUID().toString()
            val connectedAt = clock()
            var member: Member? = null

            try {
                // Expect an initial hello, but don't hard-fail if client closes immediately.
                val hello = receiveInboundHelloOrNull()
                val deviceId = hello?.deviceId ?: (call.request.headers["X-Device-Id"] ?: memberId)
                val displayName = hello?.displayName

                member = Member(
                    memberId = memberId,
                    deviceId = deviceId,
                    displayName = displayName,
                    lastSeenMs = connectedAt,
                    session = this,
                )

                room.members.add(member)

                sendOutbound(
                    WsOutboundFrame.ServerWelcome(
                        partyCode = code,
                        memberId = memberId,
                        serverTimeMs = clock(),
                    )
                )

                broadcastPresence(room)

                for (frame in incoming) {
                    if (!frameLimiter.tryAcquire(memberId)) {
                        emitPolicyAudit(
                            application = application,
                            eventType = "ws_rate_limited",
                            timestampMs = clock(),
                            requestId = requestId,
                            clientKey = clientKey,
                            clientFp = clientFp,
                            closeCode = CloseReason.Codes.VIOLATED_POLICY.code.toInt(),
                            reason = "rate limit exceeded",
                            frameBytes = frame.data.size,
                        )
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "rate limit exceeded"))
                        break
                    }

                    member.lastSeenMs = clock()
                    if (frame !is Frame.Text) continue

                    val frameBytes = frame.data.size
                    val rawText = frame.readText()
                    val inbound = runCatching {
                        strictInboundRelayJson.decodeFromString(WsInboundFrame.serializer(), rawText)
                    }.getOrNull()

                    if (inbound == null) {
                        emitPolicyAudit(
                            application = application,
                            eventType = "ws_invalid_frame",
                            timestampMs = clock(),
                            requestId = requestId,
                            clientKey = clientKey,
                            clientFp = clientFp,
                            closeCode = CloseReason.Codes.VIOLATED_POLICY.code.toInt(),
                            reason = "invalid inbound frame schema",
                            frameBytes = frameBytes,
                        )
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "invalid inbound frame schema"))
                        break
                    }

                    when (inbound) {
                        is WsInboundFrame.Heartbeat -> {
                            if (frameBytes > rateLimitConfig.maxHeartbeatBytes) {
                                emitPolicyAudit(
                                    application = application,
                                    eventType = "ws_heartbeat_oversized",
                                    timestampMs = clock(),
                                    requestId = requestId,
                                    clientKey = clientKey,
                                    clientFp = clientFp,
                                    closeCode = CloseReason.Codes.VIOLATED_POLICY.code.toInt(),
                                    reason = "heartbeat frame too large",
                                    frameBytes = frameBytes,
                                )
                                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "heartbeat frame too large"))
                                break
                            }
                            sendOutbound(WsOutboundFrame.Heartbeat(atMs = clock()))
                        }

                        is WsInboundFrame.RelayPayload -> {
                            if (frameBytes.toLong() > rateLimitConfig.maxRelayWireBytes) {
                                emitPolicyAudit(
                                    application = application,
                                    eventType = "ws_relay_oversized",
                                    timestampMs = clock(),
                                    requestId = requestId,
                                    clientKey = clientKey,
                                    clientFp = clientFp,
                                    closeCode = CloseReason.Codes.VIOLATED_POLICY.code.toInt(),
                                    reason = "relay frame too large",
                                    frameBytes = frameBytes,
                                )
                                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "relay frame too large"))
                                break
                            }

                            if (anomalyConfig.enabled) {
                                val eval = room.anomalyEngine.processVector(
                                    mapOf(
                                        "frameBytes" to frameBytes.toDouble(),
                                        "roomMembers" to room.members.size.toDouble(),
                                    )
                                )
                                if (eval.isAnomalous) {
                                    emitPolicyAudit(
                                        application = application,
                                        eventType = "ws_ewma_anomaly",
                                        timestampMs = clock(),
                                        requestId = requestId,
                                        clientKey = clientKey,
                                        clientFp = clientFp,
                                        closeCode = CloseReason.Codes.VIOLATED_POLICY.code.toInt(),
                                        reason = "anomalous traffic detected",
                                        frameBytes = frameBytes,
                                        ewmaDimension = eval.anomalousDimensions.firstOrNull(),
                                    )
                                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "anomalous traffic detected"))
                                    break
                                }
                            }

                            relayToOthers(
                                room,
                                fromMemberId = memberId,
                                payload = WsOutboundFrame.RelayPayload(payload = inbound.payload),
                            )
                        }

                        is WsInboundFrame.ClientHello -> {
                            // Ignore redundant client hello frames after session initialization.
                        }
                    }
                }
            } finally {
                frameLimiter.clear(memberId)
                if (member != null) {
                    room.members.remove(member)
                }
                if (room.members.isEmpty()) {
                    if (rooms.remove(code, room)) {
                        activeRoomPermits.release()
                    }
                } else if (member != null) {
                    broadcastPresence(room)
                }
            }
        }
    }
}

private fun ApplicationCall.clientBoundaryKey(proxyMatcher: TrustedProxyMatcher): String {
    return proxyMatcher.resolveClientKey(
        remoteAddress = request.origin.remoteAddress,
        xForwardedFor = request.headers["X-Forwarded-For"],
    )
}

private fun constantTimeEquals(expected: String, actual: String): Boolean {
    return MessageDigest.isEqual(
        expected.toByteArray(StandardCharsets.UTF_8),
        actual.toByteArray(StandardCharsets.UTF_8),
    )
}

private fun sha256Prefix16(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(StandardCharsets.UTF_8))
    return digest.take(8).joinToString("") { "%02x".format(it) }
}

private fun emitPolicyAudit(
    application: Application,
    eventType: String,
    timestampMs: Long,
    requestId: String?,
    clientKey: String,
    clientFp: String?,
    closeCode: Int?,
    reason: String,
    frameBytes: Int? = null,
    ewmaDimension: String? = null,
) {
    val fpPrefix = clientFp?.trim()?.takeIf { it.length >= 16 }?.substring(0, 16)
    val event = RelayAuditEvent(
        eventType = eventType,
        timestampMs = timestampMs,
        requestId = requestId,
        actor = VerifiedEdgeActor(
            clientFpSha256Prefix = fpPrefix,
            clientIpHash = sha256Prefix16(clientKey),
        ),
        policy = PolicyDecision(
            closeCode = closeCode,
            reason = reason,
            frameBytes = frameBytes,
            ewmaDimension = ewmaDimension,
        ),
    )
    application.log.info(relayJson.encodeToString(RelayAuditEvent.serializer(), event))
}

private suspend fun DefaultWebSocketServerSession.receiveInboundHelloOrNull(): WsInboundFrame.ClientHello? {
    val frame = runCatching { incoming.receive() }.getOrNull() ?: return null
    if (frame !is Frame.Text) return null
    val parsed = runCatching {
        strictInboundRelayJson.decodeFromString(WsInboundFrame.serializer(), frame.readText())
    }.getOrNull()
    return parsed as? WsInboundFrame.ClientHello
}

private suspend fun DefaultWebSocketServerSession.sendOutbound(message: WsOutboundFrame) {
    val text = relayJson.encodeToString(WsOutboundFrame.serializer(), message)
    send(Frame.Text(text))
}

private suspend fun broadcastPresence(room: PartyRoom) {
    val members = room.members.map {
        MemberView(
            memberId = it.memberId,
            deviceId = it.deviceId,
            displayName = it.displayName,
            lastSeenMs = it.lastSeenMs,
        )
    }
    val msg = WsOutboundFrame.PresenceUpdate(members = members)
    val text = relayJson.encodeToString(WsOutboundFrame.serializer(), msg)

    room.members.forEach { m ->
        runCatching { m.session.send(Frame.Text(text)) }
    }
}

private suspend fun relayToOthers(
    room: PartyRoom,
    fromMemberId: String,
    payload: WsOutboundFrame.RelayPayload,
) {
    val text = relayJson.encodeToString(WsOutboundFrame.serializer(), payload)
    room.members.forEach { m ->
        if (m.memberId == fromMemberId) return@forEach
        runCatching { m.session.send(Frame.Text(text)) }
    }
}

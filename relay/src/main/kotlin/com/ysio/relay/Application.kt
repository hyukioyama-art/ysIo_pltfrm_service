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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

internal const val HEADER_RELEVANT_HISTORY_PROP = "X-Relevant-History-Prop"

internal val relayJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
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

    embeddedServer(Netty, port = port, host = host) {
        relayModule()
    }.start(wait = true)
}

/**
 * Stateless, ciphertext-opaque Ktor relay module.
 * Enforces fail-closed `X-Relevant-History-Prop` verification, isolated [PartyRoom]
 * broadcast domains, boundary rate limiting, and O(1) EWMA anomaly detection.
 */
fun Application.relayModule(
    rateLimitConfig: RelayRateLimitConfig = RelayRateLimitConfig(),
    anomalyConfig: RelayAnomalyConfig = RelayAnomalyConfig(),
    clock: () -> Long = System::currentTimeMillis,
) {
    val rooms = ConcurrentHashMap<String, PartyRoom>()
    val requestLimiter = FixedWindowRateLimiter(
        windowMs = rateLimitConfig.windowMs,
        maxEvents = rateLimitConfig.maxRequestsPerWindow,
        clock = clock,
    )
    val frameLimiter = FixedWindowRateLimiter(
        windowMs = rateLimitConfig.windowMs,
        maxEvents = rateLimitConfig.maxFramesPerWindow,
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
            val clientKey = call.clientBoundaryKey()
            if (!requestLimiter.tryAcquire("http:$clientKey")) {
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

            call.respond(
                HealthResponse(
                    ok = true,
                    service = "ysio-relay",
                    timeMs = clock(),
                )
            )
        }

        webSocket("/party/{code}") {
            val clientKey = call.clientBoundaryKey()
            if (!requestLimiter.tryAcquire("ws:$clientKey")) {
                close(CloseReason(CloseReason.Codes.TRY_AGAIN_LATER, "rate limit exceeded"))
                return@webSocket
            }

            val code = call.parameters["code"]?.trim().orEmpty()
            if (code.isBlank()) {
                close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "missing party code"))
                return@webSocket
            }

            val secret = call.request.headers[HEADER_RELEVANT_HISTORY_PROP]?.trim().orEmpty()
            if (secret.isBlank()) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "missing $HEADER_RELEVANT_HISTORY_PROP"))
                return@webSocket
            }

            val room = rooms.compute(code) { _, existing ->
                existing ?: PartyRoom(
                    code = code,
                    secret = secret,
                    anomalyEngine = MultivariateEwmaEngine(
                        alpha = anomalyConfig.alpha,
                        k = anomalyConfig.k,
                        minSamples = anomalyConfig.minSamples,
                        minStddev = anomalyConfig.minStddev,
                    ),
                )
            }!!

            if (!constantTimeEquals(room.secret, secret)) {
                close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "invalid party secret"))
                return@webSocket
            }

            val memberId = UUID.randomUUID().toString()
            val connectedAt = clock()
            var member: Member? = null

            try {
                // Expect an initial hello, but don't hard-fail if client sends non-hello or closes.
                val hello = receiveDeserializedOrNull<ClientHello>()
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

                sendSerialized(
                    ServerWelcome(
                        partyCode = code,
                        memberId = memberId,
                        serverTimeMs = clock(),
                    )
                )

                broadcastPresence(room)

                for (frame in incoming) {
                    if (!frameLimiter.tryAcquire(memberId)) {
                        close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "rate limit exceeded"))
                        break
                    }

                    if (anomalyConfig.enabled) {
                        val eval = room.anomalyEngine.processVector(
                            mapOf(
                                "frameBytes" to frame.data.size.toDouble(),
                                "roomMembers" to room.members.size.toDouble(),
                            )
                        )
                        if (eval.isAnomalous) {
                            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "anomalous traffic detected"))
                            break
                        }
                    }

                    member.lastSeenMs = clock()
                    if (frame !is Frame.Text) continue

                    val rawText = frame.readText()
                    val jsonElement = runCatching { relayJson.parseToJsonElement(rawText) }.getOrNull()
                        ?: continue
                    val t = jsonElement.jsonObject["t"]?.jsonPrimitive?.contentOrNull

                    when (t) {
                        "heartbeat" -> {
                            sendSerialized(Heartbeat(atMs = clock()))
                        }

                        "relay" -> {
                            val payload = runCatching {
                                relayJson.decodeFromString(RelayPayload.serializer(), rawText)
                            }.getOrNull() ?: continue

                            relayToOthers(room, fromMemberId = memberId, payload = payload)
                        }

                        else -> {
                            // Ignore unsupported message types in MVP.
                        }
                    }
                }
            } finally {
                frameLimiter.clear(memberId)
                if (member != null) {
                    room.members.remove(member)
                    if (room.members.isEmpty()) {
                        rooms.remove(code, room)
                    } else {
                        broadcastPresence(room)
                    }
                }
            }
        }
    }
}

private fun ApplicationCall.clientBoundaryKey(): String {
    val forwarded = request.headers["X-Forwarded-For"]?.substringBefore(",")?.trim()
    return if (!forwarded.isNullOrBlank()) forwarded else request.origin.remoteAddress
}

private fun constantTimeEquals(expected: String, actual: String): Boolean {
    return MessageDigest.isEqual(
        expected.toByteArray(StandardCharsets.UTF_8),
        actual.toByteArray(StandardCharsets.UTF_8),
    )
}

private suspend inline fun <reified T> DefaultWebSocketServerSession.receiveDeserializedOrNull(): T? {
    val frame = runCatching { incoming.receive() }.getOrNull() ?: return null
    if (frame !is Frame.Text) return null
    return runCatching { relayJson.decodeFromString<T>(frame.readText()) }.getOrNull()
}

private suspend fun DefaultWebSocketServerSession.sendSerialized(message: WsMessage) {
    val text = when (message) {
        is ClientHello -> relayJson.encodeToString(ClientHello.serializer(), message)
        is ServerWelcome -> relayJson.encodeToString(ServerWelcome.serializer(), message)
        is PresenceUpdate -> relayJson.encodeToString(PresenceUpdate.serializer(), message)
        is Heartbeat -> relayJson.encodeToString(Heartbeat.serializer(), message)
        is RelayPayload -> relayJson.encodeToString(RelayPayload.serializer(), message)
    }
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
    val msg = PresenceUpdate(members = members)
    val text = relayJson.encodeToString(PresenceUpdate.serializer(), msg)

    room.members.forEach { m ->
        runCatching { m.session.send(Frame.Text(text)) }
    }
}

private suspend fun relayToOthers(room: PartyRoom, fromMemberId: String, payload: RelayPayload) {
    val text = relayJson.encodeToString(RelayPayload.serializer(), payload)
    room.members.forEach { m ->
        if (m.memberId == fromMemberId) return@forEach
        runCatching { m.session.send(Frame.Text(text)) }
    }
}

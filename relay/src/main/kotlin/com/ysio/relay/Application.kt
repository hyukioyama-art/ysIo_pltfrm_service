package com.ysio.relay

import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.websocket.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

private const val HEADER_RELEVANT_HISTORY_PROP = "X-Relevant-History-Prop"

private val json = Json {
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
)

private val rooms = ConcurrentHashMap<String, PartyRoom>()

fun main() {
    val port = (System.getenv("YSIO_RELAY_PORT") ?: "8080").toIntOrNull() ?: 8080
    val host = System.getenv("YSIO_RELAY_HOST") ?: "0.0.0.0"

    embeddedServer(Netty, port = port, host = host) {
        install(ContentNegotiation) {
            json(
                json
            )
        }

        install(WebSockets) {
            pingPeriod = Duration.ofSeconds(15)
            timeout = Duration.ofSeconds(30)
            maxFrameSize = Long.MAX_VALUE
            masking = false
        }

        routing {
            get("/health") {
                val prop = call.request.headers[HEADER_RELEVANT_HISTORY_PROP]
                if (prop.isNullOrBlank()) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        mapOf("ok" to false, "error" to "missing $HEADER_RELEVANT_HISTORY_PROP")
                    )
                    return@get
                }

                call.respond(
                    mapOf(
                        "ok" to true,
                        "service" to "ysio-relay",
                        "timeMs" to System.currentTimeMillis()
                    )
                )
            }

            webSocket("/party/{code}") {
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
                    when {
                        existing == null -> PartyRoom(code = code, secret = secret)
                        existing.secret == secret -> existing
                        else -> existing
                    }
                }!!

                if (room.secret != secret) {
                    close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, "invalid party secret"))
                    return@webSocket
                }

                val memberId = UUID.randomUUID().toString()
                val connectedAt = System.currentTimeMillis()

                var member: Member? = null

                try {
                    // Expect an initial hello, but don't hard-fail (keeps early testing easy).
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
                            serverTimeMs = System.currentTimeMillis(),
                        )
                    )

                    broadcastPresence(room)

                    for (frame in incoming) {
                        member.lastSeenMs = System.currentTimeMillis()

                        if (frame !is Frame.Text) continue

                        // Relay known envelope types; if unknown, ignore.
                        val jsonElement = runCatching { json.parseToJsonElement(frame.readText()) }.getOrNull()
                            ?: continue
                        val t = jsonElement.jsonObject["t"]?.jsonPrimitive?.contentOrNull

                        when (t) {
                            "heartbeat" -> {
                                // no-op; lastSeen already updated
                                sendSerialized(Heartbeat(atMs = System.currentTimeMillis()))
                            }

                            "relay" -> {
                                // forward to other members as-is
                                val payloadText = frame.readText()
                                val payload = runCatching { json.decodeFromString(RelayPayload.serializer(), payloadText) }.getOrNull()
                                    ?: continue

                                relayToOthers(room, fromMemberId = memberId, payload = payload)
                            }

                            else -> {
                                // Ignore unsupported message types in MVP.
                            }
                        }
                    }
                } finally {
                    if (member != null) {
                        room.members.remove(member)
                        if (room.members.isEmpty()) {
                            rooms.remove(code)
                        } else {
                            broadcastPresence(room)
                        }
                    }
                }
            }
        }
    }.start(wait = true)
}

private suspend inline fun <reified T> DefaultWebSocketServerSession.receiveDeserializedOrNull(): T? {
    val frame = runCatching { incoming.receive() }.getOrNull() ?: return null
    if (frame !is Frame.Text) return null
    return runCatching { json.decodeFromString<T>(frame.readText()) }.getOrNull()
}

private suspend fun DefaultWebSocketServerSession.sendSerialized(message: WsMessage) {
    val text = when (message) {
        is ClientHello -> json.encodeToString(ClientHello.serializer(), message)
        is ServerWelcome -> json.encodeToString(ServerWelcome.serializer(), message)
        is PresenceUpdate -> json.encodeToString(PresenceUpdate.serializer(), message)
        is Heartbeat -> json.encodeToString(Heartbeat.serializer(), message)
        is RelayPayload -> json.encodeToString(RelayPayload.serializer(), message)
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
    val text = json.encodeToString(PresenceUpdate.serializer(), msg)

    room.members.forEach { m ->
        runCatching { m.session.send(Frame.Text(text)) }
    }
}

private suspend fun relayToOthers(room: PartyRoom, fromMemberId: String, payload: RelayPayload) {
    val text = json.encodeToString(RelayPayload.serializer(), payload)
    room.members.forEach { m ->
        if (m.memberId == fromMemberId) return@forEach
        runCatching { m.session.send(Frame.Text(text)) }
    }
}

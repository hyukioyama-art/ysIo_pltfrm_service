package com.ysio.relay

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Minimal protocol for the relay MVP.
 * The server treats [payload] as opaque data (ciphertext/signaling) and does not inspect it.
 */
@Serializable
sealed class WsMessage {
    abstract val t: String
}

@Serializable
@SerialName("hello")
data class ClientHello(
    override val t: String = "hello",
    val deviceId: String,
    val displayName: String? = null,
) : WsMessage()

@Serializable
@SerialName("welcome")
data class ServerWelcome(
    override val t: String = "welcome",
    val partyCode: String,
    val memberId: String,
    val serverTimeMs: Long,
) : WsMessage()

@Serializable
@SerialName("presence")
data class PresenceUpdate(
    override val t: String = "presence",
    val members: List<MemberView>,
) : WsMessage()

@Serializable
data class MemberView(
    val memberId: String,
    val deviceId: String,
    val displayName: String? = null,
    val lastSeenMs: Long,
)

@Serializable
@SerialName("heartbeat")
data class Heartbeat(
    override val t: String = "heartbeat",
    val atMs: Long,
) : WsMessage()

@Serializable
@SerialName("relay")
data class RelayPayload(
    override val t: String = "relay",
    /**
     * Opaque payload. Use this for: encrypted chat, WebRTC signaling JSON, etc.
     */
    val payload: String,
) : WsMessage()

@Serializable
data class HealthResponse(
    val ok: Boolean,
    val service: String? = null,
    val timeMs: Long? = null,
    val error: String? = null,
)

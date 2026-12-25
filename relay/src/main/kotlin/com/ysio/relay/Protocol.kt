package com.ysio.relay

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonClassDiscriminator

/**
 * Strict inbound decoder for WebSocket client frames:
 * - Uses `"t"` class discriminator over [WsInboundFrame] so clients cannot submit
 *   server-only discriminators (`welcome`, `presence`).
 * - Enforces `ignoreUnknownKeys = false` to reject unexpected fields fail-closed.
 */
@OptIn(ExperimentalSerializationApi::class)
internal val strictInboundRelayJson: Json = Json {
    classDiscriminator = "t"
    ignoreUnknownKeys = false
    encodeDefaults = true
    explicitNulls = false
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("t")
sealed interface WsInboundFrame {
    @Serializable
    @SerialName("hello")
    data class ClientHello(
        val deviceId: String,
        val displayName: String? = null,
    ) : WsInboundFrame

    @Serializable
    @SerialName("heartbeat")
    data class Heartbeat(
        val atMs: Long? = null,
    ) : WsInboundFrame

    @Serializable
    @SerialName("relay")
    data class RelayPayload(
        val payload: String,
    ) : WsInboundFrame
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonClassDiscriminator("t")
sealed interface WsOutboundFrame {
    @Serializable
    @SerialName("welcome")
    data class ServerWelcome(
        val partyCode: String,
        val memberId: String,
        val serverTimeMs: Long,
    ) : WsOutboundFrame

    @Serializable
    @SerialName("presence")
    data class PresenceUpdate(
        val members: List<MemberView>,
    ) : WsOutboundFrame

    @Serializable
    @SerialName("heartbeat")
    data class Heartbeat(
        val atMs: Long,
    ) : WsOutboundFrame

    @Serializable
    @SerialName("relay")
    data class RelayPayload(
        val payload: String,
    ) : WsOutboundFrame
}

/**
 * Concrete message DTOs retained for direct wire/test serialization compatibility.
 * The server treats [RelayPayload.payload] as opaque data (ciphertext/signaling) and never inspects it.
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
data class BuildProvenance(
    val buildSha: String,
    val protocolVersion: Int = 1,
)

@Serializable
data class RelayRuntimeGauges(
    val activeRooms: Int,
    val activeSessions: Int,
    val rateLimiterBuckets: Int,
)

@Serializable
data class HealthResponse(
    val ok: Boolean,
    val service: String? = null,
    val timeMs: Long? = null,
    val error: String? = null,
    val buildSha: String? = null,
    val provenance: BuildProvenance? = null,
    val telemetry: RelayRuntimeGauges? = null,
)

@Serializable
data class VerifiedEdgeActor(
    val clientFpSha256Prefix: String? = null,
    val clientIpHash: String,
)

@Serializable
data class PolicyDecision(
    val closeCode: Int? = null,
    val reason: String,
    val frameBytes: Int? = null,
    val ewmaDimension: String? = null,
)

@Serializable
data class RelayAuditEvent(
    val eventType: String,
    val timestampMs: Long,
    val requestId: String? = null,
    val actor: VerifiedEdgeActor,
    val policy: PolicyDecision,
)

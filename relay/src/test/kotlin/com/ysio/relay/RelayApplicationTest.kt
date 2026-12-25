package com.ysio.relay

import io.ktor.client.plugins.websocket.WebSockets as ClientWebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RelayApplicationTest {

    @Test
    fun healthEndpointFailsClosedWithoutRelevantHistoryHeader() = testApplication {
        application { relayModule() }

        val missing = client.get("/health")
        assertEquals(HttpStatusCode.BadRequest, missing.status)
        assertTrue(missing.bodyAsText().contains(HEADER_RELEVANT_HISTORY_PROP))

        val blank = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "   ")
        }
        assertEquals(HttpStatusCode.BadRequest, blank.status)

        val valid = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "valid-history-prop")
        }
        assertEquals(HttpStatusCode.OK, valid.status)
        assertTrue(valid.bodyAsText().contains("ysio-relay"))
    }

    @Test
    fun websocketFailsClosedWithoutRelevantHistoryHeader() = testApplication {
        application { relayModule() }

        val wsClient = createClient { install(ClientWebSockets) }
        wsClient.webSocket("/party/alpha") {
            val reason = closeReason.await()
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains(HEADER_RELEVANT_HISTORY_PROP))
        }
    }

    @Test
    fun websocketRejectsMismatchedRoomSecret() = testApplication {
        application { relayModule() }

        val wsClient = createClient { install(ClientWebSockets) }
        coroutineScope {
            val roomReady = CompletableDeferred<Unit>()
            val releaseOwner = CompletableDeferred<Unit>()

            val ownerJob = async {
                wsClient.webSocket(
                    urlString = "/party/secret-room",
                    request = { header(HEADER_RELEVANT_HISTORY_PROP, "correct-secret-123") },
                ) {
                    send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-owner"))))
                    val welcomeFrame = withTimeout(5_000) { incoming.receive() as Frame.Text }
                    assertTrue(welcomeFrame.readText().contains("\"t\":\"welcome\""))
                    // consume initial presence
                    withTimeout(5_000) { incoming.receive() as Frame.Text }
                    roomReady.complete(Unit)
                    releaseOwner.await()
                }
            }

            roomReady.await()

            wsClient.webSocket(
                urlString = "/party/secret-room",
                request = { header(HEADER_RELEVANT_HISTORY_PROP, "wrong-secret-999") },
            ) {
                val reason = closeReason.await()
                assertNotNull(reason)
                assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
                assertTrue(reason.message.contains("invalid party secret"))
            }

            releaseOwner.complete(Unit)
            ownerJob.await()
        }
    }

    @Test
    fun opaqueRelayPayloadBroadcastsWithinRoomAndIsolatesOtherRooms() = testApplication {
        application { relayModule() }

        val wsClient = createClient { install(ClientWebSockets) }
        val opaqueCiphertext = "enc:v1:AES256GCM:9f8e7d6c5b4a==/opaque-blob"

        var memberBReceived: RelayPayload? = null
        var roomBOtherReceived: Frame? = null

        coroutineScope {
            val roomBReady = CompletableDeferred<Unit>()
            val memberBReady = CompletableDeferred<Unit>()
            val doneSignal = CompletableDeferred<Unit>()

            val roomBJob = async {
                wsClient.webSocket(
                    urlString = "/party/room-B",
                    request = { header(HEADER_RELEVANT_HISTORY_PROP, "secret-B") },
                ) {
                    send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-roomB"))))
                    withTimeout(5_000) { incoming.receive() } // welcome
                    withTimeout(5_000) { incoming.receive() } // presence
                    roomBReady.complete(Unit)
                    roomBOtherReceived = withTimeoutOrNull(400) { incoming.receive() }
                    doneSignal.await()
                }
            }

            val memberBJob = async {
                wsClient.webSocket(
                    urlString = "/party/room-A",
                    request = { header(HEADER_RELEVANT_HISTORY_PROP, "secret-A") },
                ) {
                    send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-B"))))
                    withTimeout(5_000) { incoming.receive() } // welcome
                    withTimeout(5_000) { incoming.receive() } // initial presence (1 member)
                    memberBReady.complete(Unit)

                    // Wait for relay frame (skipping presence update when member A joins)
                    withTimeout(5_000) {
                        while (memberBReceived == null) {
                            val frame = incoming.receive()
                            if (frame is Frame.Text) {
                                val text = frame.readText()
                                if (text.contains("\"t\":\"relay\"")) {
                                    memberBReceived = relayJson.decodeFromString(RelayPayload.serializer(), text)
                                }
                            }
                        }
                    }
                    doneSignal.await()
                }
            }

            roomBReady.await()
            memberBReady.await()

            wsClient.webSocket(
                urlString = "/party/room-A",
                request = { header(HEADER_RELEVANT_HISTORY_PROP, "secret-A") },
            ) {
                send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-A"))))
                withTimeout(5_000) { incoming.receive() } // welcome
                withTimeout(5_000) { incoming.receive() } // presence (2 members)

                // Send opaque ciphertext payload
                val outgoing = RelayPayload(payload = opaqueCiphertext)
                send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), outgoing)))

                // Verify sender does NOT receive its own relay echo; heartbeat should still reply
                send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = 1L))))
                val reply = withTimeout(5_000) { incoming.receive() as Frame.Text }
                assertTrue(reply.readText().contains("\"t\":\"heartbeat\""), "Sender should get heartbeat, not self-echo")
            }

            doneSignal.complete(Unit)
            memberBJob.await()
            roomBJob.await()
        }

        assertNotNull(memberBReceived, "Member B in room-A must receive opaque relay payload")
        assertEquals(opaqueCiphertext, memberBReceived?.payload)
        assertNull(roomBOtherReceived, "Isolated room-B must never receive frames from room-A")
    }

    @Test
    fun httpBoundaryRateLimitEnforces429AndResetsAfterWindow() = testApplication {
        val fakeClock = AtomicLong(1_000L)
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    windowMs = 5_000L,
                    maxRequestsPerWindow = 2,
                ),
                clock = { fakeClock.get() },
            )
        }

        val r1 = client.get("/health") { header(HEADER_RELEVANT_HISTORY_PROP, "ok") }
        val r2 = client.get("/health") { header(HEADER_RELEVANT_HISTORY_PROP, "ok") }
        val r3 = client.get("/health") { header(HEADER_RELEVANT_HISTORY_PROP, "ok") }

        assertEquals(HttpStatusCode.OK, r1.status)
        assertEquals(HttpStatusCode.OK, r2.status)
        assertEquals(HttpStatusCode.TooManyRequests, r3.status)

        // Advance clock past window boundary
        fakeClock.addAndGet(5_000L)
        val r4 = client.get("/health") { header(HEADER_RELEVANT_HISTORY_PROP, "ok") }
        assertEquals(HttpStatusCode.OK, r4.status)
    }

    @Test
    fun websocketFrameRateLimitClosesExcessiveSession() = testApplication {
        val fakeClock = AtomicLong(10_000L)
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    windowMs = 10_000L,
                    maxRequestsPerWindow = 10,
                    maxFramesPerWindow = 2,
                ),
                clock = { fakeClock.get() },
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }
        wsClient.webSocket(
            urlString = "/party/flood-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "flood-secret") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-flood"))))
            withTimeout(5_000) { incoming.receive() } // welcome
            withTimeout(5_000) { incoming.receive() } // presence

            // 2 frames allowed inside window
            send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = 1L))))
            withTimeout(5_000) { incoming.receive() }
            send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = 2L))))
            withTimeout(5_000) { incoming.receive() }

            // 3rd frame exceeds maxFramesPerWindow=2 -> server closes with VIOLATED_POLICY
            send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = 3L))))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("rate limit exceeded"))
        }
    }

    @Test
    fun websocketHandshakeBoundaryRateLimitRejectsWithTryAgainLater() = testApplication {
        val fakeClock = AtomicLong(20_000L)
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    windowMs = 10_000L,
                    maxRequestsPerWindow = 1,
                ),
                clock = { fakeClock.get() },
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }
        // 1st handshake consumes the quota (even when missing header)
        wsClient.webSocket("/party/rl-room") {
            val firstReason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(firstReason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, firstReason.code)
        }

        // 2nd handshake in same window is rejected at the boundary with TRY_AGAIN_LATER
        wsClient.webSocket(
            urlString = "/party/rl-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "valid-secret") },
        ) {
            val secondReason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(secondReason)
            assertEquals(CloseReason.Codes.TRY_AGAIN_LATER.code, secondReason.code)
            assertTrue(secondReason.message.contains("rate limit exceeded"))
        }
    }

    @Test
    fun ewmaAnomalyDetectorDisconnectsSuddenOpaquePayloadSpike() = testApplication {
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    maxRequestsPerWindow = 50,
                    maxFramesPerWindow = 100,
                ),
                anomalyConfig = RelayAnomalyConfig(
                    enabled = true,
                    alpha = 0.1,
                    k = 3.0,
                    minSamples = 5,
                    minStddev = 1.0,
                ),
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }
        wsClient.webSocket(
            urlString = "/party/ewma-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "ewma-secret") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-ewma"))))
            withTimeout(5_000) { incoming.receive() } // welcome
            withTimeout(5_000) { incoming.receive() } // presence

            // Establish steady baseline with 6 small opaque relay frames
            repeat(6) { idx ->
                send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), RelayPayload(payload = "small-$idx"))))
            }

            // Send sudden large opaque ciphertext spike -> EWMA disconnects without inspecting contents
            val oversizedOpaque = "X".repeat(8_192)
            send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), RelayPayload(payload = oversizedOpaque))))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("anomalous traffic detected"))
        }
    }

    @Test
    fun heartbeatsDoNotPoisonRelayEwmaBaselineForSyncPayloads() = testApplication {
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    maxRequestsPerWindow = 50,
                    maxFramesPerWindow = 100,
                ),
                anomalyConfig = RelayAnomalyConfig(
                    enabled = true,
                    alpha = 0.05,
                    k = 3.0,
                    minSamples = 10,
                    minStddev = 1.0,
                ),
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }
        wsClient.webSocket(
            urlString = "/party/hb-exempt-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "hb-exempt-secret") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-hb"))))
            withTimeout(5_000) { incoming.receive() } // welcome
            withTimeout(5_000) { incoming.receive() } // presence

            // Send 20 tiny heartbeats (would previously drive stddev -> 0 and disconnect on next relay frame)
            repeat(20) { idx ->
                send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = idx.toLong()))))
                val reply = withTimeout(5_000) { incoming.receive() as Frame.Text }
                assertTrue(reply.readText().contains("\"t\":\"heartbeat\""))
            }

            // First legitimate 16 KiB sync payload must pass without spurious Close 1008
            val syncPayload = "S".repeat(16_384)
            send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), RelayPayload(payload = syncPayload))))
            send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = 999L))))
            val postSyncReply = withTimeout(5_000) { incoming.receive() as Frame.Text }
            assertTrue(postSyncReply.readText().contains("\"t\":\"heartbeat\""))
        }
    }

    @Test
    fun bimodalSmallAckAndSyncPayloadHonorsConfiguredMinStddev() = testApplication {
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    maxRequestsPerWindow = 50,
                    maxFramesPerWindow = 100,
                ),
                anomalyConfig = RelayAnomalyConfig(
                    enabled = true,
                    alpha = 0.05,
                    k = 3.0,
                    minSamples = 10,
                    minStddev = 4_096.0,
                ),
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }
        wsClient.webSocket(
            urlString = "/party/bimodal-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "bimodal-secret") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-bi"))))
            withTimeout(5_000) { incoming.receive() } // welcome
            withTimeout(5_000) { incoming.receive() } // presence

            // 12 uniform ~100 B ACK relay frames
            val ack = "A".repeat(80)
            repeat(12) {
                send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), RelayPayload(payload = ack))))
            }

            // Legitimate 10 KiB sync chunk stays within k * 4096 = 12,288 B deviation floor
            val syncChunk = "C".repeat(10_240)
            send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), RelayPayload(payload = syncChunk))))
            send(Frame.Text(relayJson.encodeToString(Heartbeat.serializer(), Heartbeat(atMs = 1L))))
            val okReply = withTimeout(5_000) { incoming.receive() as Frame.Text }
            assertTrue(okReply.readText().contains("\"t\":\"heartbeat\""))

            // Extreme 48 KiB spike still trips anomaly detector and closes with 1008
            val hugeSpike = "Z".repeat(49_152)
            send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), RelayPayload(payload = hugeSpike))))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("anomalous traffic detected"))
        }
    }

    @Test
    fun untrustedXForwardedForCannotBypassRateLimit() = testApplication {
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    windowMs = 10_000L,
                    maxRequestsPerWindow = 2,
                ),
                // Default securityConfig has trustedProxyCidrs = emptySet() (fail-closed)
            )
        }

        val r1 = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "ok")
            header("X-Forwarded-For", "203.0.113.1")
        }
        val r2 = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "ok")
            header("X-Forwarded-For", "203.0.113.2")
        }
        val r3 = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "ok")
            header("X-Forwarded-For", "203.0.113.3")
        }

        assertEquals(HttpStatusCode.OK, r1.status)
        assertEquals(HttpStatusCode.OK, r2.status)
        assertEquals(
            HttpStatusCode.TooManyRequests,
            r3.status,
            "Rotating spoofed X-Forwarded-For from untrusted peer must not bypass rate limiting",
        )
    }

    @Test
    fun trustedCidrProxyHonorsXForwardedForPerClientBoundary() = testApplication {
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    windowMs = 10_000L,
                    maxRequestsPerWindow = 1,
                ),
                securityConfig = RelaySecurityConfig(
                    trustedProxyCidrs = setOf("127.0.0.0/8", "::1/128"),
                ),
            )
        }

        val clientAFirst = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "ok")
            header("X-Forwarded-For", "198.51.100.10")
        }
        val clientASecond = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "ok")
            header("X-Forwarded-For", "198.51.100.10")
        }
        val clientBFirst = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "ok")
            header("X-Forwarded-For", "198.51.100.20")
        }

        assertEquals(HttpStatusCode.OK, clientAFirst.status)
        assertEquals(HttpStatusCode.TooManyRequests, clientASecond.status)
        assertEquals(
            HttpStatusCode.OK,
            clientBFirst.status,
            "Distinct client IP forwarded by trusted proxy CIDR must receive an independent quota",
        )
    }

    @Test
    fun antiSquattingEnforcesMinSecretLengthRoomCreationGateAndMaxActiveRooms() = testApplication {
        val gateCredential = listOf("relay", "create", "gate", "v1").joinToString("-")
        val roomKeyA = listOf("party", "alpha", "key", "long").joinToString("-")
        val roomKeyB = listOf("party", "bravo", "key", "long").joinToString("-")

        application {
            relayModule(
                securityConfig = RelaySecurityConfig(
                    minSecretLength = 12,
                    maxActiveRooms = 1,
                    roomCreationToken = gateCredential,
                ),
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }

        // 1. Short secret rejected before room creation
        wsClient.webSocket(
            urlString = "/party/guarded-a",
            request = {
                header(HEADER_RELEVANT_HISTORY_PROP, "short")
                header(HEADER_RELAY_CREATION_GATE, gateCredential)
            },
        ) {
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("party secret too short"))
        }

        // 2. Missing/wrong creation credential rejected on new room creation
        wsClient.webSocket(
            urlString = "/party/guarded-a",
            request = {
                header(HEADER_RELEVANT_HISTORY_PROP, roomKeyA)
                header(HEADER_RELAY_CREATION_GATE, "wrong-gate")
            },
        ) {
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("unauthorized room creation"))
        }

        // 3. Valid creation credential creates guarded-a; joiner without creation header can join;
        //    creating second concurrent room guarded-b hits maxActiveRooms=1 (TRY_AGAIN_LATER).
        coroutineScope {
            val roomOpen = CompletableDeferred<Unit>()
            val releaseOwner = CompletableDeferred<Unit>()

            val ownerJob = async {
                wsClient.webSocket(
                    urlString = "/party/guarded-a",
                    request = {
                        header(HEADER_RELEVANT_HISTORY_PROP, roomKeyA)
                        header(HEADER_RELAY_CREATION_GATE, gateCredential)
                    },
                ) {
                    send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "owner"))))
                    withTimeout(5_000) { incoming.receive() } // welcome
                    withTimeout(5_000) { incoming.receive() } // presence
                    roomOpen.complete(Unit)
                    releaseOwner.await()
                }
            }

            roomOpen.await()

            // Existing room join succeeds with valid room secret and NO X-Relay-Creation-Token
            wsClient.webSocket(
                urlString = "/party/guarded-a",
                request = { header(HEADER_RELEVANT_HISTORY_PROP, roomKeyA) },
            ) {
                send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "joiner"))))
                val welcome = withTimeout(5_000) { incoming.receive() as Frame.Text }
                assertTrue(welcome.readText().contains("\"t\":\"welcome\""))
            }

            // Second active room exceeds maxActiveRooms=1
            wsClient.webSocket(
                urlString = "/party/guarded-b",
                request = {
                    header(HEADER_RELEVANT_HISTORY_PROP, roomKeyB)
                    header(HEADER_RELAY_CREATION_GATE, gateCredential)
                },
            ) {
                val reason = withTimeout(5_000) { closeReason.await() }
                assertNotNull(reason)
                assertEquals(CloseReason.Codes.TRY_AGAIN_LATER.code, reason.code)
                assertTrue(reason.message.contains("max active rooms reached"))
            }

            releaseOwner.complete(Unit)
            ownerJob.await()
        }

        // 4. After guarded-a empties, its active room slot is released so guarded-b can now open
        wsClient.webSocket(
            urlString = "/party/guarded-b",
            request = {
                header(HEADER_RELEVANT_HISTORY_PROP, roomKeyB)
                header(HEADER_RELAY_CREATION_GATE, gateCredential)
            },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "owner-b"))))
            val welcome = withTimeout(5_000) { incoming.receive() as Frame.Text }
            assertTrue(welcome.readText().contains("\"partyCode\":\"guarded-b\""))
        }
    }

    @Test
    fun strictInboundRejectsOversizedHeartbeatOversizedRelayUnknownKeysAndServerDiscriminators() = testApplication {
        application {
            relayModule(
                rateLimitConfig = RelayRateLimitConfig(
                    maxHeartbeatBytes = 256,
                    maxRelayWireBytes = 12_288L,
                ),
                buildSha = "b042066",
            )
        }

        // Verify /health exposes buildSha + nested provenance & telemetry without null error
        val health = client.get("/health") {
            header(HEADER_RELEVANT_HISTORY_PROP, "health-secret-1234")
        }
        assertEquals(HttpStatusCode.OK, health.status)
        val healthBody = health.bodyAsText()
        assertTrue(healthBody.contains("\"buildSha\":\"b042066\""))
        assertTrue(healthBody.contains("\"provenance\""))
        assertTrue(healthBody.contains("\"telemetry\""))

        val wsClient = createClient { install(ClientWebSockets) }

        // 1. Oversized heartbeat (> 256 B) fails closed with VIOLATED_POLICY
        wsClient.webSocket(
            urlString = "/party/hb-cap-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "hb-cap-secret-1234") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-1"))))
            withTimeout(5_000) { incoming.receive() }
            withTimeout(5_000) { incoming.receive() }

            val paddedHb = "{\"t\":\"heartbeat\",\"atMs\":1" + " ".repeat(260) + "}"
            send(Frame.Text(paddedHb))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("heartbeat frame too large"))
        }

        // 2. Oversized relay frame (> 12,288 B wire) fails closed before EWMA
        wsClient.webSocket(
            urlString = "/party/wire-cap-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "wire-cap-secret-1234") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-2"))))
            withTimeout(5_000) { incoming.receive() }
            withTimeout(5_000) { incoming.receive() }

            val tooLarge = RelayPayload(payload = "R".repeat(12_300))
            send(Frame.Text(relayJson.encodeToString(RelayPayload.serializer(), tooLarge)))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("relay frame too large"))
        }

        // 3. Unknown JSON key rejected fail-closed (ignoreUnknownKeys = false)
        wsClient.webSocket(
            urlString = "/party/strict-key-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "strict-key-secret-1234") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-3"))))
            withTimeout(5_000) { incoming.receive() }
            withTimeout(5_000) { incoming.receive() }

            send(Frame.Text("{\"t\":\"heartbeat\",\"atMs\":1,\"evil\":true}"))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
            assertTrue(reason.message.contains("invalid inbound frame schema"))
        }

        // 4. Server-only discriminator ("welcome") rejected fail-closed
        wsClient.webSocket(
            urlString = "/party/server-disc-room",
            request = { header(HEADER_RELEVANT_HISTORY_PROP, "server-disc-secret-1234") },
        ) {
            send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-4"))))
            withTimeout(5_000) { incoming.receive() }
            withTimeout(5_000) { incoming.receive() }

            send(Frame.Text("{\"t\":\"welcome\",\"partyCode\":\"x\",\"memberId\":\"m\",\"serverTimeMs\":1}"))
            val reason = withTimeout(5_000) { closeReason.await() }
            assertNotNull(reason)
            assertEquals(CloseReason.Codes.VIOLATED_POLICY.code, reason.code)
        }
    }

    @Test
    fun roomChurnEvictionReleasesPermitsAndPreventsLeakage() = testApplication {
        application {
            relayModule(
                securityConfig = RelaySecurityConfig(
                    minSecretLength = 12,
                    maxActiveRooms = 2,
                ),
            )
        }

        val wsClient = createClient { install(ClientWebSockets) }
        repeat(6) { idx ->
            wsClient.webSocket(
                urlString = "/party/churn-$idx",
                request = { header(HEADER_RELEVANT_HISTORY_PROP, "churn-secret-$idx-long") },
            ) {
                send(Frame.Text(relayJson.encodeToString(ClientHello.serializer(), ClientHello(deviceId = "dev-$idx"))))
                val welcome = withTimeout(5_000) { incoming.receive() as Frame.Text }
                assertTrue(welcome.readText().contains("\"partyCode\":\"churn-$idx\""))
            }
        }
        val health = client.get("/health") { header(HEADER_RELEVANT_HISTORY_PROP, "ok-secret-1234") }
        assertEquals(HttpStatusCode.OK, health.status)
        assertTrue(health.bodyAsText().contains("\"activeRooms\":0"))
    }
}

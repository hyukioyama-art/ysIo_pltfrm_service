package com.ysio.relay

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelayAnomalyDetectorTest {

    @Test
    fun steadyTrafficProducesZeroFalsePositives() {
        val engine = MultivariateEwmaEngine(alpha = 0.05, k = 3.0, minSamples = 5, minStddev = 1.0)
        repeat(50) { i ->
            val result = engine.processVector(
                mapOf(
                    "frameBytes" to 64.0 + (i % 3),
                    "roomMembers" to 4.0,
                )
            )
            assertFalse(result.isAnomalous, "Steady traffic at sample $i must not trigger anomaly")
        }
    }

    @Test
    fun suddenPayloadSpikeTriggersAnomalyOnFrameBytesDimension() {
        val engine = MultivariateEwmaEngine(alpha = 0.1, k = 3.0, minSamples = 5, minStddev = 1.0)
        repeat(15) {
            val normal = engine.processVector(mapOf("frameBytes" to 50.0, "roomMembers" to 2.0))
            assertFalse(normal.isAnomalous)
        }

        val spike = engine.processVector(mapOf("frameBytes" to 16_384.0, "roomMembers" to 2.0))
        assertTrue(spike.isAnomalous)
        assertTrue("frameBytes" in spike.anomalousDimensions)
        assertFalse("roomMembers" in spike.anomalousDimensions)
    }

    @Test
    fun resetClearsAccumulatedBaselineState() {
        val engine = MultivariateEwmaEngine(alpha = 0.1, k = 3.0, minSamples = 5, minStddev = 1.0)
        repeat(10) {
            engine.processVector(mapOf("frameBytes" to 50.0))
        }
        engine.reset()

        // First observation after reset re-initializes baseline without false positive
        val postReset = engine.processVector(mapOf("frameBytes" to 10_000.0))
        assertFalse(postReset.isAnomalous)
    }
}

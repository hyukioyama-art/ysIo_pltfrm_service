package com.ysio.relay

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Configuration for O(1) EWMA multivariate anomaly detection on opaque relay transport metrics.
 * Operates strictly on numeric transport telemetry (never inspects ciphertext).
 */
data class RelayAnomalyConfig(
    val enabled: Boolean = true,
    val alpha: Double = 0.05,
    val k: Double = 3.0,
    val minSamples: Int = 10,
    val minStddev: Double = 1.0,
) {
    init {
        require(alpha > 0.0 && alpha < 1.0) { "alpha must be in (0, 1)" }
        require(k > 0.0) { "k must be > 0" }
        require(minSamples >= 1) { "minSamples must be >= 1" }
        require(minStddev > 0.0) { "minStddev must be > 0" }
    }
}

data class AnomalyEvaluation(
    val isAnomalous: Boolean,
    val anomalousDimensions: Set<String>,
)

/**
 * Multi-dimensional EWMA Heuristic Engine graduated from `sandbox/.../HeuristicEngine.ts`.
 *
 * Tracks per-dimension exponentially weighted moving average and variance in O(1) time
 * and O(1) memory per metric. Total cost per telemetry vector is O(d).
 */
class MultivariateEwmaEngine(
    private val alpha: Double = 0.05,
    private val k: Double = 3.0,
    private val minSamples: Int = 10,
    private val minStddev: Double = 1.0,
) {
    private data class DimensionState(
        var mean: Double,
        var variance: Double,
        var samples: Long,
    )

    private val state = HashMap<String, DimensionState>()

    @Synchronized
    fun processVector(vector: Map<String, Double>): AnomalyEvaluation {
        val triggered = LinkedHashSet<String>()

        for ((dimension, value) in vector) {
            if (!value.isFinite()) continue

            val metrics = state[dimension]
            if (metrics == null) {
                state[dimension] = DimensionState(mean = value, variance = 0.0, samples = 1L)
                continue
            }

            val diff = value - metrics.mean
            val priorStddev = sqrt(metrics.variance)
            if (metrics.samples >= minSamples && abs(diff) > k * max(priorStddev, minStddev)) {
                triggered.add(dimension)
            }

            // O(1) EWMA mean and variance update
            metrics.mean = alpha * value + (1.0 - alpha) * metrics.mean
            metrics.variance = (1.0 - alpha) * (metrics.variance + alpha * diff * diff)
            metrics.samples += 1L
        }

        return AnomalyEvaluation(
            isAnomalous = triggered.isNotEmpty(),
            anomalousDimensions = triggered,
        )
    }

    @Synchronized
    fun reset() {
        state.clear()
    }
}

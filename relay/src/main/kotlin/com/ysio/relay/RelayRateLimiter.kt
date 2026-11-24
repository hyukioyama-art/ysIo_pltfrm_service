package com.ysio.relay

import java.util.concurrent.ConcurrentHashMap

/**
 * Configuration for stateless boundary rate limiting on the relay edge.
 * Operates strictly on opaque transport counts (never inspects ciphertext).
 */
data class RelayRateLimitConfig(
    val windowMs: Long = 10_000L,
    val maxRequestsPerWindow: Int = 60,
    val maxFramesPerWindow: Int = 120,
    val maxFrameBytes: Long = 64 * 1024L,
) {
    init {
        require(windowMs > 0) { "windowMs must be > 0" }
        require(maxRequestsPerWindow > 0) { "maxRequestsPerWindow must be > 0" }
        require(maxFramesPerWindow > 0) { "maxFramesPerWindow must be > 0" }
        require(maxFrameBytes > 0) { "maxFrameBytes must be > 0" }
    }
}

/**
 * Thread-safe fixed-window boundary rate limiter keyed by opaque caller/session identifier.
 */
class FixedWindowRateLimiter(
    private val windowMs: Long,
    private val maxEvents: Int,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Bucket(
        var windowStartMs: Long,
        var count: Int,
    )

    private val buckets = ConcurrentHashMap<String, Bucket>()

    fun tryAcquire(key: String): Boolean {
        val now = clock()
        var allowed = false
        buckets.compute(key) { _, existing ->
            val bucket = if (existing == null || now - existing.windowStartMs >= windowMs) {
                Bucket(windowStartMs = now, count = 0)
            } else {
                existing
            }
            if (bucket.count < maxEvents) {
                bucket.count += 1
                allowed = true
            }
            bucket
        }
        return allowed
    }

    fun clear(key: String) {
        buckets.remove(key)
    }
}

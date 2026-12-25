package com.ysio.relay

/**
 * Configuration for stateless boundary rate limiting on the relay edge.
 * Operates strictly on opaque transport counts (never inspects ciphertext).
 */
data class RelayRateLimitConfig(
    val windowMs: Long = 10_000L,
    val maxRequestsPerWindow: Int = 60,
    val maxFramesPerWindow: Int = 120,
    val maxFrameBytes: Long = 64 * 1024L,
    val maxBuckets: Int = 10_000,
    val maxHeartbeatBytes: Int = 256,
    val maxRelayWireBytes: Long = maxFrameBytes,
) {
    init {
        require(windowMs > 0) { "windowMs must be > 0" }
        require(maxRequestsPerWindow > 0) { "maxRequestsPerWindow must be > 0" }
        require(maxFramesPerWindow > 0) { "maxFramesPerWindow must be > 0" }
        require(maxFrameBytes > 0) { "maxFrameBytes must be > 0" }
        require(maxBuckets > 0) { "maxBuckets must be > 0" }
        require(maxHeartbeatBytes > 0) { "maxHeartbeatBytes must be > 0" }
        require(maxRelayWireBytes > 0) { "maxRelayWireBytes must be > 0" }
    }
}

/**
 * Thread-safe, memory-bounded fixed-window boundary rate limiter keyed by opaque caller/session ID.
 *
 * Enforces `buckets.size <= maxBuckets`:
 * 1. On window expiration (`now - windowStartMs >= windowMs`), entries are re-inserted at the tail
 *    of an insertion-ordered [LinkedHashMap], keeping buckets ordered from oldest to newest window.
 * 2. When inserting a new key at capacity (`buckets.size >= maxBuckets`), expired window entries
 *    are evicted first (amortized O(1) from the head under monotonic clocks), and if still at
 *    capacity, the oldest window entry is evicted so memory remains strictly O(maxBuckets).
 */
class FixedWindowRateLimiter(
    private val windowMs: Long,
    private val maxEvents: Int,
    private val maxBuckets: Int = 10_000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    init {
        require(windowMs > 0) { "windowMs must be > 0" }
        require(maxEvents > 0) { "maxEvents must be > 0" }
        require(maxBuckets > 0) { "maxBuckets must be > 0" }
    }

    private data class Bucket(
        var windowStartMs: Long,
        var count: Int,
    )

    private val lock = Any()
    private val buckets = LinkedHashMap<String, Bucket>()
    private var monotonic = true
    private var lastClockMs = Long.MIN_VALUE

    fun tryAcquire(key: String): Boolean = synchronized(lock) {
        val now = clock()
        if (now < lastClockMs) {
            monotonic = false
        }
        lastClockMs = now

        val existing = buckets[key]
        if (existing != null) {
            if (now - existing.windowStartMs >= windowMs) {
                buckets.remove(key)
                buckets[key] = Bucket(windowStartMs = now, count = 1)
                return true
            }
            if (existing.count < maxEvents) {
                existing.count += 1
                return true
            }
            return false
        }

        if (buckets.size >= maxBuckets) {
            evictForCapacityLocked(now)
        }

        buckets[key] = Bucket(windowStartMs = now, count = 1)
        return true
    }

    fun clear(key: String): Unit = synchronized(lock) {
        buckets.remove(key)
    }

    internal fun bucketCount(): Int = synchronized(lock) {
        buckets.size
    }

    internal fun containsBucket(key: String): Boolean = synchronized(lock) {
        buckets.containsKey(key)
    }

    private fun evictForCapacityLocked(now: Long) {
        if (monotonic) {
            val iter = buckets.entries.iterator()
            while (iter.hasNext()) {
                val entry = iter.next()
                if (now - entry.value.windowStartMs >= windowMs) {
                    iter.remove()
                } else {
                    break
                }
            }
            if (buckets.size >= maxBuckets) {
                val headIter = buckets.entries.iterator()
                if (headIter.hasNext()) {
                    headIter.next()
                    headIter.remove()
                }
            }
            return
        }

        // Fallback if an injected test clock ever moves backwards
        val iter = buckets.entries.iterator()
        while (iter.hasNext()) {
            if (now - iter.next().value.windowStartMs >= windowMs) {
                iter.remove()
            }
        }
        while (buckets.size >= maxBuckets) {
            val oldestKey = buckets.entries.minByOrNull { it.value.windowStartMs }?.key ?: break
            buckets.remove(oldestKey)
        }
    }
}

package com.ysio.relay

import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RelayRateLimiterTest {

    @Test
    fun maxBucketsEvictsOldestActiveEntryWhenAtCapacity() {
        val clock = AtomicLong(1_000L)
        val limiter = FixedWindowRateLimiter(
            windowMs = 10_000L,
            maxEvents = 2,
            maxBuckets = 3,
            clock = { clock.get() },
        )

        assertTrue(limiter.tryAcquire("client-1"))
        clock.addAndGet(100L)
        assertTrue(limiter.tryAcquire("client-2"))
        clock.addAndGet(100L)
        assertTrue(limiter.tryAcquire("client-3"))
        assertEquals(3, limiter.bucketCount())

        // Exhaust client-2 inside its window; must stay at 3 buckets
        assertTrue(limiter.tryAcquire("client-2"))
        assertFalse(limiter.tryAcquire("client-2"))
        assertEquals(3, limiter.bucketCount())

        // Inserting client-4 with no expired windows evicts oldest window (client-1)
        clock.addAndGet(100L)
        assertTrue(limiter.tryAcquire("client-4"))
        assertEquals(3, limiter.bucketCount())
        assertFalse(limiter.containsBucket("client-1"), "Oldest window bucket must be evicted")
        assertTrue(limiter.containsBucket("client-2"))
        assertTrue(limiter.containsBucket("client-3"))
        assertTrue(limiter.containsBucket("client-4"))
    }

    @Test
    fun insertingAtCapacityEvictsExpiredBucketsBeforeActiveOnes() {
        val clock = AtomicLong(0L)
        val limiter = FixedWindowRateLimiter(
            windowMs = 1_000L,
            maxEvents = 1,
            maxBuckets = 3,
            clock = { clock.get() },
        )

        assertTrue(limiter.tryAcquire("expired-a"))
        clock.set(100L)
        assertTrue(limiter.tryAcquire("expired-b"))
        clock.set(800L)
        assertTrue(limiter.tryAcquire("active-c"))
        assertEquals(3, limiter.bucketCount())

        // At t=1150, expired-a (0) and expired-b (100) are expired; active-c (800) is still active
        clock.set(1_150L)
        assertTrue(limiter.tryAcquire("fresh-d"))

        assertEquals(2, limiter.bucketCount(), "Both expired buckets should be swept on capacity check")
        assertFalse(limiter.containsBucket("expired-a"))
        assertFalse(limiter.containsBucket("expired-b"))
        assertTrue(limiter.containsBucket("active-c"))
        assertTrue(limiter.containsBucket("fresh-d"))
        // active-c still has its 1-event quota consumed
        assertFalse(limiter.tryAcquire("active-c"))
    }

    @Test
    fun trustedProxyMatcherValidatesIpv4AndIpv6CidrsAndRejectsUntrustedHeaders() {
        val defaultMatcher = TrustedProxyMatcher(emptySet())
        assertFalse(defaultMatcher.isTrusted("127.0.0.1"))
        assertEquals(
            "198.51.100.7",
            defaultMatcher.resolveClientKey("198.51.100.7", "203.0.113.99"),
            "Empty trusted CIDR set must fail closed and ignore X-Forwarded-For",
        )

        val matcher = TrustedProxyMatcher(
            setOf("10.0.0.0/8", "192.168.10.5/32", "fd00::/8", "2001:db8:abcd::/48")
        )
        assertTrue(matcher.isTrusted("10.255.1.9"))
        assertTrue(matcher.isTrusted("192.168.10.5"))
        assertFalse(matcher.isTrusted("192.168.10.6"))
        assertTrue(matcher.isTrusted("fd12:3456::1"))
        assertTrue(matcher.isTrusted("2001:db8:abcd:0001::ff"))
        assertFalse(matcher.isTrusted("2001:db8:abce::1"))
        assertFalse(matcher.isTrusted("not-an-ip.example.internal"))

        // Untrusted remoteAddress ignores X-Forwarded-For
        assertEquals(
            "198.51.100.40",
            matcher.resolveClientKey("198.51.100.40", "203.0.113.1"),
        )

        // Trusted proxy peels trusted right-hand proxy hops and resists client-prepended spoofed hop
        assertEquals(
            "198.51.100.88",
            matcher.resolveClientKey("10.0.0.2", "1.2.3.4, 198.51.100.88, 10.1.2.3"),
        )

        // Malformed X-Forwarded-For falls back to remoteAddress
        assertEquals(
            "10.0.0.2",
            matcher.resolveClientKey("10.0.0.2", "invalid-garbage-token"),
        )

        assertFailsWith<IllegalArgumentException> {
            TrustedProxyMatcher(setOf("10.0.0.0/99"))
        }
    }
}

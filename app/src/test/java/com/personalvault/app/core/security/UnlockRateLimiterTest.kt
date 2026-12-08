package com.personalvault.app.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockRateLimiterTest {

    @Test
    fun rateLimiter_allowsFreeAttemptsThenEnforcesProgressiveCooldown() {
        var nowMs = 1_000L
        val limiter = UnlockRateLimiter(clockMs = { nowMs })

        repeat(UnlockRateLimiter.FREE_ATTEMPTS - 1) {
            limiter.recordFailure()
            assertEquals(0L, limiter.remainingLockoutMs())
        }

        // 5th failure triggers 5s cooldown
        limiter.recordFailure()
        assertEquals(5_000L, limiter.remainingLockoutMs())

        nowMs += 5_001L
        assertEquals(0L, limiter.remainingLockoutMs())

        // 6th failure triggers 15s cooldown
        limiter.recordFailure()
        assertEquals(15_000L, limiter.remainingLockoutMs())

        limiter.recordSuccess()
        assertEquals(0L, limiter.remainingLockoutMs())
        limiter.recordFailure()
        assertTrue(limiter.remainingLockoutMs() == 0L)
    }
}

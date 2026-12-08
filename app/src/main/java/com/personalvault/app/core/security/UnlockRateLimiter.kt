package com.personalvault.app.core.security

/**
 * Progressive in-memory cooldown limiter for repeated failed unlock or recovery attempts.
 */
class UnlockRateLimiter(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private var consecutiveFailures = 0
    private var lockedUntilMs = 0L

    @Synchronized
    fun remainingLockoutMs(): Long {
        val now = clockMs()
        val remaining = lockedUntilMs - now
        return if (remaining > 0L) remaining else 0L
    }

    @Synchronized
    fun recordFailure() {
        consecutiveFailures++
        val delayMs = when {
            consecutiveFailures < FREE_ATTEMPTS -> 0L
            consecutiveFailures == FREE_ATTEMPTS -> 5_000L
            consecutiveFailures == FREE_ATTEMPTS + 1 -> 15_000L
            consecutiveFailures == FREE_ATTEMPTS + 2 -> 30_000L
            else -> MAX_COOLDOWN_MS
        }
        if (delayMs > 0L) {
            lockedUntilMs = clockMs() + delayMs
        }
    }

    @Synchronized
    fun recordSuccess() {
        consecutiveFailures = 0
        lockedUntilMs = 0L
    }

    companion object {
        const val FREE_ATTEMPTS = 5
        const val MAX_COOLDOWN_MS = 60_000L
    }
}

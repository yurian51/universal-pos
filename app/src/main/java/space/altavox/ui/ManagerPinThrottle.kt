package space.altavox.ui

import space.altavox.domain.security.ManagerPinCodec
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class PinVerifyAttemptResult(
    val matched: Boolean,
    val lockedRemainingSeconds: Int = 0,
    val failureCountInWindow: Int = 0,
    val justLockedOut: Boolean = false
)

/**
 * Rate-limiter for Manager Override PIN checks: locks after [maxAttempts] consecutive failures
 * for [lockoutMillis] ms and resets automatically on success or cooldown expiry.
 */
class ManagerPinThrottle(
    private val maxAttempts: Int = 5,
    private val lockoutMillis: Long = 30_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val failedAttempts = AtomicInteger(0)
    private val lockedUntilMs = AtomicLong(0L)
    private val totalFailures = AtomicInteger(0)
    private val totalLockouts = AtomicInteger(0)

    fun totalFailureCount(): Int = totalFailures.get()
    fun totalLockoutCount(): Int = totalLockouts.get()

    fun remainingLockoutSeconds(): Int {
        val now = clockMs()
        val until = lockedUntilMs.get()
        if (until <= now) return 0
        return (((until - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
    }

    fun recordOutcome(matched: Boolean): PinVerifyAttemptResult {
        val remainingBefore = remainingLockoutSeconds()
        if (remainingBefore > 0) {
            return PinVerifyAttemptResult(
                matched = false,
                lockedRemainingSeconds = remainingBefore,
                failureCountInWindow = failedAttempts.get(),
                justLockedOut = false
            )
        }
        val now = clockMs()
        if (matched) {
            failedAttempts.set(0)
            lockedUntilMs.set(0L)
            return PinVerifyAttemptResult(matched = true, lockedRemainingSeconds = 0)
        }
        totalFailures.incrementAndGet()
        val failures = failedAttempts.incrementAndGet()
        return if (failures >= maxAttempts) {
            val until = now + lockoutMillis
            lockedUntilMs.set(until)
            failedAttempts.set(0)
            totalLockouts.incrementAndGet()
            PinVerifyAttemptResult(
                matched = false,
                lockedRemainingSeconds = ((lockoutMillis + 999L) / 1000L).toInt(),
                failureCountInWindow = maxAttempts,
                justLockedOut = true
            )
        } else {
            PinVerifyAttemptResult(
                matched = false,
                lockedRemainingSeconds = 0,
                failureCountInWindow = failures,
                justLockedOut = false
            )
        }
    }

    fun verify(storedHashOrPin: String, candidatePin: String): PinVerifyAttemptResult {
        val remaining = remainingLockoutSeconds()
        if (remaining > 0) {
            return PinVerifyAttemptResult(
                matched = false,
                lockedRemainingSeconds = remaining,
                failureCountInWindow = failedAttempts.get(),
                justLockedOut = false
            )
        }
        val matched = ManagerPinCodec.verifyPin(storedHashOrPin, candidatePin)
        return recordOutcome(matched)
    }
}

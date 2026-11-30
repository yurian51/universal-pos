package space.altavox.domain.automation

/**
 * Exponential backoff schedule for outbox delivery retries. Keeps a failing n8n endpoint from being
 * hammered on every sync pass while still guaranteeing each event is retried at a bounded interval.
 */
object OutboxBackoff {
    const val BASE_DELAY_MS = 30_000L
    const val MAX_DELAY_MS = 60L * 60L * 1000L
    private const val MAX_DOUBLINGS = 20

    /** Delay before the next attempt once [failedAttempts] deliveries have failed (1 = first failure). */
    fun delayMs(failedAttempts: Int): Long {
        if (failedAttempts <= 0) return 0L
        val doublings = (failedAttempts - 1).coerceAtMost(MAX_DOUBLINGS)
        return (BASE_DELAY_MS shl doublings).coerceAtMost(MAX_DELAY_MS)
    }

    fun nextAttemptEpochMs(failedAttempts: Int, nowEpochMs: Long): Long =
        nowEpochMs + delayMs(failedAttempts)
}

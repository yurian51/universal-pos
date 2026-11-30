package space.altavox.domain.automation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OutboxBackoffTest {

    @Test
    fun noDelayBeforeAnyFailure() {
        assertEquals(0L, OutboxBackoff.delayMs(0))
    }

    @Test
    fun delayDoublesWithEachFailure() {
        assertEquals(30_000L, OutboxBackoff.delayMs(1))
        assertEquals(60_000L, OutboxBackoff.delayMs(2))
        assertEquals(120_000L, OutboxBackoff.delayMs(3))
    }

    @Test
    fun delayIsCappedAndNeverOverflows() {
        assertEquals(OutboxBackoff.MAX_DELAY_MS, OutboxBackoff.delayMs(50))
        assertEquals(OutboxBackoff.MAX_DELAY_MS, OutboxBackoff.delayMs(Int.MAX_VALUE))
        assertTrue(OutboxBackoff.delayMs(12) <= OutboxBackoff.MAX_DELAY_MS)
    }

    @Test
    fun nextAttemptIsScheduledAfterNow() {
        assertEquals(1_030_000L, OutboxBackoff.nextAttemptEpochMs(1, 1_000_000L))
    }
}

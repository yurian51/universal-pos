package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class DoubleEntryJournalValidatorTest {
    @Test fun acceptsBalancedJournal() {
        val result = DoubleEntryJournalValidator.requireBalanced(listOf(
            JournalLine("cash", JournalSide.DEBIT, 1000),
            JournalLine("sales", JournalSide.CREDIT, 1000)
        ))
        assertEquals(1000L, result.debitTotalMinor)
        assertTrue(result.isBalanced)
    }

    @Test fun rejectsUnbalancedJournal() {
        assertThrows(IllegalArgumentException::class.java) {
            DoubleEntryJournalValidator.requireBalanced(listOf(
                JournalLine("cash", JournalSide.DEBIT, 1000),
                JournalLine("sales", JournalSide.CREDIT, 900)
            ))
        }
    }
}

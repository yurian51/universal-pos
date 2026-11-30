package space.altavox.domain.finance

import space.altavox.domain.model.JournalEntry
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

class FinancialYearClosingEngineTest {
    private fun entry(id: String, debit: Long = 100L, credit: Long = 100L) = JournalEntry(
        id = id, entryNumber = id, totalDebitMinor = debit, totalCreditMinor = credit,
        lines = listOf(
            mapOf("accountCode" to "1010", "debitMinor" to debit, "creditMinor" to 0L),
            mapOf("accountCode" to "4000", "debitMinor" to 0L, "creditMinor" to credit)
        ),
        createdAt = Timestamp(Date(1_700_000_000_000L))
    )

    @Test fun balancedPeriodPassesJournalChecks() {
        val result = FinancialYearClosingEngine.review(1_699_000_000_000L, 1_701_000_000_000L, listOf(entry("J1")), emptyList())
        assertTrue(result.issues.none { it.contains("Journal") || it.contains("debits and credits") })
        assertEquals(1, result.journalEntryCount)
    }

    @Test fun unbalancedJournalBlocksReadiness() {
        val result = FinancialYearClosingEngine.review(1_699_000_000_000L, 1_701_000_000_000L, listOf(entry("J2", 120L, 100L)), emptyList())
        assertFalse(result.isReadyForClosing)
        assertTrue(result.issues.any { it.contains("unbalanced") })
    }

    @Test fun undatedEntriesAreReported() {
        val result = FinancialYearClosingEngine.review(1_699_000_000_000L, 1_701_000_000_000L, listOf(entry("J3"), JournalEntry(id = "pending")), emptyList())
        assertTrue(result.issues.any { it.contains("no confirmed posting date") })
    }

    @Test fun entriesOutsidePeriodAreExcluded() {
        val result = FinancialYearClosingEngine.review(1_800_000_000_000L, 1_801_000_000_000L, listOf(entry("J4")), emptyList())
        assertEquals(0, result.journalEntryCount)
        assertTrue(result.issues.any { it.contains("No dated journal entries") })
    }
}

package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.JournalEntry

class DrawerLedgerComparisonTest {
    private val session = CashSession(id = "drawer", businessId = "biz", branchId = "branch", cashSalesMinor = 1000)

    private fun entry(type: String, debit: Long, credit: Long, branch: String = "branch", drawer: String = "drawer") =
        JournalEntry(businessId = "biz", branchId = branch, cashSessionId = drawer, sourceType = type,
            lines = listOf(mapOf("accountCode" to "1010", "debitMinor" to debit, "creditMinor" to credit)))

    @Test fun comparesOnlyLinkedSalesAndShowsRefundsSeparately() {
        val result = DrawerLedgerComparisonEngine.compare(session, listOf(
            entry("SALE", 900, 0), entry("REFUND", 0, 200),
            entry("SALE", 500, 0, branch = "other"), entry("SALE", 500, 0, drawer = "")
        ))
        assertEquals(900L, result.linkedSaleMinor)
        assertEquals(200L, result.linkedRefundMinor)
        assertEquals(100L, result.salesDifferenceMinor)
        assertEquals(2, result.linkedEntries)
    }

    @Test fun rejectsOverflowAndInvalidInputs() {
        assertTrue(runCatching { DrawerLedgerComparisonEngine.compare(session, listOf(
            entry("SALE", Long.MAX_VALUE, 0), entry("SALE", 1, 0)
        )) }.isFailure)
        assertTrue(runCatching { DrawerLedgerComparisonEngine.compare(session.copy(id = ""), emptyList()) }.isFailure)
        assertTrue(runCatching { DrawerLedgerComparisonEngine.compare(session, listOf(entry("SALE", -1, 0))) }.isFailure)
    }
}

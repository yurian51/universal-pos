package space.altavox.domain.paper

import org.junit.Assert.*
import org.junit.Test

class PaperStockAccountingTest {
    @Test fun exactSheetsAreNotRoundedUp() {
        val q = PaperStockAccounting.quantity(523)
        assertEquals(1L, q.wholeReams); assertEquals(23L, q.remainderSheets)
        assertEquals("1 ream + 23 sheets (523 total)", q.label)
    }
    @Test fun belowReamDisplaysExactSheets() { assertEquals("477 sheets", PaperStockAccounting.quantity(477).label) }
    @Test fun rejectsNegativeAndInvalidReamSize() {
        assertFalse(runCatching { PaperStockAccounting.quantity(-1) }.isSuccess)
        assertFalse(runCatching { PaperStockAccounting.quantity(10, 0) }.isSuccess)
    }
    @Test fun purposeCatalogKeepsLegacyExplicitAndDistinct() {
        assertEquals(setOf("SALE_STOCK", "BUSINESS_OPERATION", "MIXED", "LEGACY_UNCLASSIFIED"), PaperStockPurpose.entries.map { it.name }.toSet())
        assertEquals("Needs classification", PaperStockPurpose.LEGACY_UNCLASSIFIED.label)
        assertEquals(PaperStockPurpose.BUSINESS_OPERATION, PaperStockPurpose.fromRaw("business_operation"))
        assertEquals(PaperStockPurpose.SALE_STOCK, PaperStockPurpose.fromRaw("SALE_STOCK"))
        assertEquals(PaperStockPurpose.LEGACY_UNCLASSIFIED, PaperStockPurpose.fromRaw("UNKNOWN_VALUE"))
    }
    @Test fun balancesAndDetectsVariance() {
        assertTrue(PaperStockAccounting.reconcile(1000, 477, 523, 0).isBalanced)
        assertEquals(7L, PaperStockAccounting.reconcile(1000, 470, 523, 0).unexplainedDeltaSheets)
    }
}
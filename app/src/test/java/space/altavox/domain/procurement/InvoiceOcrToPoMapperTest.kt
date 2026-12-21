package space.altavox.domain.procurement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class InvoiceOcrToPoMapperTest {
    private val catalog = listOf(
        PoCatalogCandidate("p1", "PAP-A4-500", "A4 Paper Ream 500 Sheets", 12500L),
        PoCatalogCandidate("p2", "PEN-BLU-01", "Ballpoint Pen Blue", 500L)
    )

    @Test
    fun mapsValidSupplierInvoiceIntoReviewGatedPoDraft() {
        val text = """
            Kibo Paper Wholesalers Ltd
            Invoice No: INV-2026-042
            Date: 21/12/2026
            A4 Paper Ream 5 x 12,500 62,500
            Ballpoint Pen Blue 20 @ 500 10,000
            Grand Total: TZS 72,500
        """.trimIndent()

        val draft = InvoiceOcrToPoMapper.mapToDraft(text, catalog)

        assertEquals("Kibo Paper Wholesalers Ltd", draft.supplierName)
        assertEquals("INV-2026-042", draft.invoiceNumber)
        assertEquals("2026-12-21", draft.invoiceDateIso)
        assertEquals(2, draft.lines.size)
        assertEquals(BigDecimal("5"), draft.lines[0].quantity)
        assertEquals(62500L, draft.lines[0].lineTotalMinor)
        assertEquals("p1", draft.lines[0].matchedProductId)
        assertEquals("p2", draft.lines[1].matchedProductId)
        assertEquals(72500L, draft.computedSubtotalMinor)
        assertEquals(72500L, draft.parsedGrandTotalMinor)
        assertTrue(draft.totalsMatch)
        assertTrue(draft.requiresHumanReview)
    }

    @Test
    fun flagsLineMathMismatchAndGrandTotalDiscrepancy() {
        val text = """
            Demo Supplier
            INV-999
            Unknown Item 2 x 1000 2500
            Total: 3000
        """.trimIndent()

        val draft = InvoiceOcrToPoMapper.mapToDraft(text, catalog)

        assertFalse(draft.totalsMatch)
        assertTrue(draft.lines.single().needsReview)
        assertTrue(draft.reviewReasons.any { it.contains("math mismatch", ignoreCase = true) })
        assertTrue(draft.reviewReasons.any { it.contains("does not match grand total", ignoreCase = true) })
    }

    @Test
    fun emptyOcrTextProducesEmptySafeDraft() {
        val draft = InvoiceOcrToPoMapper.mapToDraft("   \n  ", catalog)
        assertTrue(draft.lines.isEmpty())
        assertFalse(draft.totalsMatch)
        assertTrue(draft.requiresHumanReview)
    }
}

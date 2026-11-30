package space.altavox.domain.numbering

import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentNumberingTest {

    private fun epoch(year: Int, month: Int, day: Int): Long =
        ZonedDateTime.of(year, month, day, 12, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun calendarFinancialYear() {
        assertEquals("2026", FinancialYear.labelFor(epoch(2026, 11, 26), 1, ZoneOffset.UTC))
    }

    @Test
    fun splitFinancialYear() {
        assertEquals("2025-26", FinancialYear.labelFor(epoch(2026, 6, 30), 7, ZoneOffset.UTC))
        assertEquals("2026-27", FinancialYear.labelFor(epoch(2026, 7, 1), 7, ZoneOffset.UTC))
    }

    @Test
    fun formatsAndSanitizes() {
        assertEquals("INV-DAR01-2026-000042", DocumentNumberFormatter.format("inv ", "dar-01", "2026", 42))
        assertEquals("RCP-2026-000001", DocumentNumberFormatter.format("RCP", "", "2026", 1))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveSequence() {
        DocumentNumberFormatter.format("INV", "", "2026", 0)
    }

    @Test
    fun resolvesBusinessPrefix() {
        assertEquals("TZ", DocumentNumberFormatter.resolvePrefix(DocumentType.SALE, mapOf("SALE" to "TZ")))
        assertEquals("QTN", DocumentNumberFormatter.resolvePrefix(DocumentType.QUOTATION, emptyMap()))
    }
}

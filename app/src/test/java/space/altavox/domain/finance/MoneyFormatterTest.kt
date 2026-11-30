package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyFormatterTest {
    @Test
    fun epochFormattingHonorsBusinessDatePatternAndTimezone() {
        val epoch = java.time.Instant.parse("2026-11-21T15:04:00Z").toEpochMilli()
        assertEquals("21/11/2026, 15:04", MoneyFormatter.formatEpochMillis(epoch, "UTC", "DD/MM/YYYY"))
        assertEquals("11/21/2026, 15:04", MoneyFormatter.formatEpochMillis(epoch, "UTC", "MM/DD/YYYY"))
        assertEquals("2026-11-21, 15:04", MoneyFormatter.formatEpochMillis(epoch, "UTC", "YYYY-MM-DD"))
    }

    @Test
    fun epochFormattingHonorsTwelveAndTwentyFourHourClockPreferences() {
        val epoch = java.time.Instant.parse("2026-11-21T15:04:00Z").toEpochMilli()
        assertEquals("21/11/2026, 03:04 PM", MoneyFormatter.formatEpochMillis(epoch, "UTC", "DD/MM/YYYY", "12H"))
        assertEquals("21/11/2026, 15:04", MoneyFormatter.formatEpochMillis(epoch, "UTC", "DD/MM/YYYY", "24H"))
    }

    @Test
    fun quantityFormattingUsesBusinessPrecisionAndSeparatorsWithoutBinaryFloatingPoint() {
        assertEquals("1.234,50", MoneyFormatter.formatQuantity(java.math.BigDecimal("1234.5"), 2, ',', '.'))
        assertEquals("1 234.5670", MoneyFormatter.formatQuantity(java.math.BigDecimal("1234.567"), 4, '.', ' '))
        assertEquals("1,235", MoneyFormatter.formatQuantity(java.math.BigDecimal("1234.5"), 0, '.', ','))
    }

    @Test
    fun quantityFormattingRejectsInvalidPrecisionAndSeparators() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            MoneyFormatter.formatQuantity(java.math.BigDecimal.ONE, 5)
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            MoneyFormatter.formatQuantity(java.math.BigDecimal.ONE, 2, '.', '.')
        }
    }

    @Test
    fun localeControlsNumberSeparatorsAndLocalizedDates() {
        assertEquals("USD 1.234,50", MoneyFormatter.format(123450L, "USD", "de-DE"))
        assertEquals("1.234,50", MoneyFormatter.formatLocalizedNumber(java.math.BigDecimal("1234.5"), "de-DE", 2, 2))
        val localizedDate = MoneyFormatter.formatEpochMillis(
            java.time.Instant.parse("2026-11-21T15:04:00Z").toEpochMilli(),
            "UTC",
            "DD MMM YYYY",
            "24H",
            "fr-FR"
        )
        assertTrue(localizedDate.contains("2026"))
        assertFalse(localizedDate.contains("Nov"))
    }

    @Test
    fun isoCurrencyPrecisionSupportsZeroTwoAndThreeDecimalsWithoutChangingLegacyScales() {
        assertEquals(3, MoneyFormatter.currencyFractionDigits("KWD"))
        assertEquals(0, MoneyFormatter.currencyFractionDigits("JPY"))
        assertEquals(0, MoneyFormatter.currencyFractionDigits("TZS"))
        assertEquals(4, MoneyFormatter.currencyFractionDigits("CLF"))
        assertEquals(12345L, MoneyFormatter.parseInputToMinor("1.2345", "CLF"))
        assertEquals("123.456", MoneyFormatter.minorToPlainInput(123456L, "KWD"))
        assertEquals(1234L, MoneyFormatter.parseInputToMinor("1.234", "KWD"))
        assertEquals("KWD 123,456", MoneyFormatter.format(123456L, "KWD", "de-DE"))
    }

    @Test
    fun selectedLocaleControlsDefaultParsingAndFormatting() {
        try {
            MoneyFormatter.setLocaleTag("de-DE")
            assertEquals("USD 1.234,50", MoneyFormatter.format(123450L, "USD"))
            assertEquals(123450L, MoneyFormatter.parseInputToMinor("1.234,5", "USD"))
            assertEquals("1234,50", MoneyFormatter.minorToPlainInput(123450L, "USD"))
        } finally {
            MoneyFormatter.setLocaleTag("en-US")
        }
    }

    @Test
    fun unknownDatePatternFallsBackToReadableMonthFormat() {
        assertEquals("01 Jan 1970, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "unknown"))
    }
}

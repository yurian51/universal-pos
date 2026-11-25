package com.example.domain.finance

import org.junit.Assert.assertEquals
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
    fun unknownDatePatternFallsBackToReadableMonthFormat() {
        assertEquals("01 Jan 1970, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "unknown"))
    }
}

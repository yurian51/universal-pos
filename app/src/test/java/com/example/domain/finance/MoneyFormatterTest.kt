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
    fun unknownDatePatternFallsBackToReadableMonthFormat() {
        assertEquals("01 Jan 1970, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "unknown"))
    }
}

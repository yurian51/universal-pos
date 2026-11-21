package com.example.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {
    @Test
    fun epochFormattingHonorsBusinessDatePatternAndTimezone() {
        assertEquals("01/01/1970, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "DD/MM/YYYY"))
        assertEquals("01/01/1970, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "MM/DD/YYYY"))
        assertEquals("1970-01-01, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "YYYY-MM-DD"))
    }

    @Test
    fun unknownDatePatternFallsBackToReadableMonthFormat() {
        assertEquals("01 Jan 1970, 00:00", MoneyFormatter.formatEpochMillis(0L, "UTC", "unknown"))
    }
}

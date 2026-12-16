package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class QuickCashTenderCalculatorTest {

    @Test
    fun suggestAdditionalTenders_tzs_matchesRealisticRoundedBills() {
        assertEquals(
            listOf(1_000L, 5_000L, 10_000L, 20_000L),
            QuickCashTenderCalculator.suggestAdditionalTenders(0L, "TZS")
        )
        assertEquals(
            listOf(4_000L, 5_000L, 10_000L, 20_000L),
            QuickCashTenderCalculator.suggestAdditionalTenders(3_200L, "TZS")
        )
        val for15k = QuickCashTenderCalculator.suggestAdditionalTenders(15_000L, "TZS")
        assertTrue("Expected 20,000 tender for 15,000 TZS bill, got $for15k", 20_000L in for15k)
        assertTrue("All tenders must exceed exact total", for15k.all { it > 15_000L })
        assertEquals(listOf(20_000L, 30_000L, 50_000L, 100_000L), for15k)

        assertEquals(
            listOf(45_000L, 50_000L, 60_000L, 100_000L),
            QuickCashTenderCalculator.suggestAdditionalTenders(43_000L, "TZS")
        )
        val for125k = QuickCashTenderCalculator.suggestAdditionalTenders(125_000L, "TZS")
        assertEquals(4, for125k.size)
        assertTrue(for125k.all { it > 125_000L })
        assertEquals(130_000L, for125k.first())
        assertTrue(200_000L in for125k)
    }

    @Test
    fun suggestAdditionalTenders_usd_andEdgeCases() {
        assertEquals(
            listOf(1_000L, 2_000L, 5_000L, 10_000L),
            QuickCashTenderCalculator.suggestAdditionalTenders(0L, "USD")
        )
        assertEquals(
            listOf(1_300L, 1_500L, 2_000L, 5_000L),
            QuickCashTenderCalculator.suggestAdditionalTenders(1_250L, "USD")
        )
        assertEquals(
            emptyList<Long>(),
            QuickCashTenderCalculator.suggestAdditionalTenders(10_000L, "TZS", maxSuggestions = 0)
        )
        assertEquals("20,000", QuickCashTenderCalculator.formatCompactLabel(20_000L, "TZS"))
        assertEquals("20", QuickCashTenderCalculator.formatCompactLabel(2_000L, "USD"))
        assertEquals("12.50", QuickCashTenderCalculator.formatCompactLabel(1_250L, "USD"))
    }

    @Test
    fun homeTxDateRange_filtersExpectedWindowsAndLabels() {
        val zone = ZoneId.of("Africa/Dar_es_Salaam")
        val now = ZonedDateTime.of(2026, 12, 16, 14, 30, 0, 0, zone)
        val nowMs = now.toInstant().toEpochMilli()
        val todayMorning = ZonedDateTime.of(2026, 12, 16, 8, 0, 0, 0, zone).toEpochSecond()
        val yesterday = ZonedDateTime.of(2026, 12, 15, 23, 59, 0, 0, zone).toEpochSecond()
        val sixDaysAgo = ZonedDateTime.of(2026, 12, 10, 0, 0, 0, 0, zone).toEpochSecond()
        val tenDaysAgo = ZonedDateTime.of(2026, 12, 6, 12, 0, 0, 0, zone).toEpochSecond()
        val fortyDaysAgo = ZonedDateTime.of(2026, 11, 5, 12, 0, 0, 0, zone).toEpochSecond()

        assertTrue(HomeTxDateRange.ALL.matches(0L, nowMs, zone))
        assertFalse(HomeTxDateRange.TODAY.matches(0L, nowMs, zone))
        assertTrue(HomeTxDateRange.TODAY.matches(todayMorning, nowMs, zone))
        assertFalse(HomeTxDateRange.TODAY.matches(yesterday, nowMs, zone))

        assertTrue(HomeTxDateRange.LAST_7_DAYS.matches(sixDaysAgo, nowMs, zone))
        assertFalse(HomeTxDateRange.LAST_7_DAYS.matches(tenDaysAgo, nowMs, zone))

        assertTrue(HomeTxDateRange.LAST_30_DAYS.matches(tenDaysAgo, nowMs, zone))
        assertFalse(HomeTxDateRange.LAST_30_DAYS.matches(fortyDaysAgo, nowMs, zone))

        assertEquals("Leo", HomeTxDateRange.TODAY.label(isSw = true))
        assertEquals("Today", HomeTxDateRange.TODAY.label(isSw = false))
    }

    @Test
    fun dashboardDisplayHelper_greetingsAndMasking() {
        assertEquals("Good morning", DashboardDisplayHelper.greetingForHour(8, isSw = false))
        assertEquals("Habari za mchana", DashboardDisplayHelper.greetingForHour(13, isSw = true))
        assertEquals("Habari za jioni", DashboardDisplayHelper.greetingForHour(18, isSw = true))
        assertEquals("Habari za usiku", DashboardDisplayHelper.greetingForHour(23, isSw = true))
        assertEquals("Good morning, Amina", DashboardDisplayHelper.formatGreetingWithName(9, "Amina Hassan", isSw = false))
        assertEquals("Habari za asubuhi, yurian", DashboardDisplayHelper.formatGreetingWithName(9, "yurian@altavox.space", isSw = true))
        assertEquals("Habari za asubuhi", DashboardDisplayHelper.formatGreetingWithName(9, "   ", isSw = true))

        assertEquals("TZS 45,000", DashboardDisplayHelper.maskIfHidden("TZS 45,000", hidden = false))
        assertEquals(DashboardDisplayHelper.MASKED_AMOUNT, DashboardDisplayHelper.maskIfHidden("TZS 45,000", hidden = true))
    }
}

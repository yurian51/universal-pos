package space.altavox.ui

import space.altavox.domain.model.Sale
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DashboardMetricsTrendTest {

    @Test
    fun `buildDailyTrend produces exact 30 day buckets and aggregates net sales profit and order count`() {
        val tz = TimeZone.getTimeZone("Africa/Dar_es_Salaam")
        val nowCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.APRIL, 30, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = nowCal.timeInMillis

        val todaySale = Sale(
            id = "s1",
            totalMinor = 50_000L,
            refundedMinor = 5_000L,
            costOfGoodsMinor = 25_000L,
            status = "PARTIALLY_REFUNDED",
            createdAt = Timestamp(nowCal.time)
        )
        val fiveDaysAgoCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -5) }
        val pastSale = Sale(
            id = "s2",
            totalMinor = 30_000L,
            refundedMinor = 0L,
            costOfGoodsMinor = 12_000L,
            status = "COMPLETED",
            createdAt = Timestamp(fiveDaysAgoCal.time)
        )
        val voidedSale = Sale(
            id = "s3",
            totalMinor = 99_000L,
            status = "VOIDED",
            createdAt = Timestamp(nowCal.time)
        )
        val outsideWindowCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -40) }
        val oldSale = Sale(
            id = "s4",
            totalMinor = 80_000L,
            status = "COMPLETED",
            createdAt = Timestamp(outsideWindowCal.time)
        )

        val trend = DashboardTrendCalculator.buildDailyTrend(
            sales = listOf(todaySale, pastSale, voidedSale, oldSale),
            days = 30,
            tz = tz,
            nowMillis = nowMs
        )

        assertEquals(30, trend.size)
        val lastPoint = trend.last()
        assertEquals("30/04", lastPoint.label)
        assertEquals(45_000L, lastPoint.salesMinor)
        assertEquals(20_000L, lastPoint.profitMinor)
        assertEquals(1, lastPoint.txCount)

        val fiveDaysPoint = trend[30 - 1 - 5]
        assertEquals("25/04", fiveDaysPoint.label)
        assertEquals(30_000L, fiveDaysPoint.salesMinor)
        assertEquals(18_000L, fiveDaysPoint.profitMinor)
        assertEquals(1, fiveDaysPoint.txCount)

        // Old or voided sales must not be counted
        assertEquals(75_000L, trend.sumOf { it.salesMinor })
        assertEquals(2, trend.sumOf { it.txCount })
    }
}

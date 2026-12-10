package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CreditControlEngineTest {

    private val today = LocalDate.of(2026, 11, 30)

    private fun bill(ref: String, due: String, balance: Long) =
        OpenBill("p1", "Party", ref, due, balance)

    @Test
    fun daysOverdueIsPositiveWhenLateAndNegativeWhenNotYetDue() {
        assertEquals(10L, CreditControlEngine.daysOverdue("2026-11-20", today))
        assertEquals(0L, CreditControlEngine.daysOverdue("2026-11-30", today))
        assertEquals(-5L, CreditControlEngine.daysOverdue("2026-12-05", today))
    }

    @Test
    fun daysOverdueIsNullForBlankOrInvalidDates() {
        assertNull(CreditControlEngine.daysOverdue("", today))
        assertNull(CreditControlEngine.daysOverdue("30/11/2026", today))
    }

    @Test
    fun daysOverdueIgnoresTimeSuffix() {
        assertEquals(1L, CreditControlEngine.daysOverdue("2026-11-29T10:00:00Z", today))
    }

    @Test
    fun ageBillsSkipsSettledAndOrdersMostOverdueFirstWithUndatedLast() {
        val aged = CreditControlEngine.ageBills(
            listOf(
                bill("A", "2026-12-10", 100),
                bill("B", "", 300),
                bill("C", "2026-10-01", 200),
                bill("D", "2026-11-25", 0)
            ),
            today
        )
        assertEquals(listOf("C", "A", "B"), aged.map { it.bill.reference })
        assertEquals(60L, aged.first().daysOverdue)
        assertNull(aged.last().daysOverdue)
    }

    @Test
    fun overdueBillsIncludesOnlyPositiveOverdueBalances() {
        val overdue = CreditControlEngine.overdueBills(
            listOf(
                bill("Late", "2026-11-20", 100),
                bill("Due today", "2026-11-30", 200),
                bill("Upcoming", "2026-12-05", 300),
                bill("Undated", "", 400),
                bill("Settled", "2026-11-01", 0)
            ),
            today
        )

        assertEquals(listOf("Late"), overdue.map { it.bill.reference })
        assertEquals(10L, overdue.single().daysOverdue)
    }

    @Test
    fun creditPositionWithoutLimitIsUnlimited() {
        val position = CreditControlEngine.creditPosition(0L, 5_000L)
        assertEquals(CreditStatus.NO_LIMIT, position.status)
        assertNull(position.utilizationPct)
    }

    @Test
    fun creditPositionClassifiesUtilization() {
        assertEquals(CreditStatus.WITHIN_LIMIT, CreditControlEngine.creditPosition(1_000L, 500L).status)
        assertEquals(CreditStatus.NEAR_LIMIT, CreditControlEngine.creditPosition(1_000L, 800L).status)
        assertEquals(CreditStatus.NEAR_LIMIT, CreditControlEngine.creditPosition(1_000L, 1_000L).status)
        val over = CreditControlEngine.creditPosition(1_000L, 1_250L)
        assertEquals(CreditStatus.OVER_LIMIT, over.status)
        assertEquals(125, over.utilizationPct)
        assertEquals(-250L, over.headroomMinor)
    }

    @Test
    fun wouldExceedLimitOnlyAppliesWhenALimitIsSet() {
        assertTrue(CreditControlEngine.wouldExceedLimit(1_000L, 900L, 200L))
        assertFalse(CreditControlEngine.wouldExceedLimit(1_000L, 900L, 100L))
        assertFalse(CreditControlEngine.wouldExceedLimit(0L, 900L, 5_000L))
        assertFalse(CreditControlEngine.wouldExceedLimit(1_000L, 900L, 0L))
    }
}

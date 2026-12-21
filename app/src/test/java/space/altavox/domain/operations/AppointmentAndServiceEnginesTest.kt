package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppointmentAndServiceEnginesTest {
    private val policy = DepositPolicy(
        depositPercentBps = 2500,
        freeCancelWindowMinutes = 1440L,
        lateCancelForfeitBps = 5000,
        noShowForfeitBps = 10000
    )

    @Test
    fun detectsDoubleBookingOnSameResourceOnly() {
        val existing = listOf(
            ResourceBooking("b1", "chair_1", "c1", "Haircut", 1000L, 1060L, 20000L, 5000L, AppointmentStatus.CONFIRMED)
        )
        val overlapping = ResourceBooking("b2", "chair_1", "c2", "Beard", 1030L, 1090L, 15000L)
        val differentChair = ResourceBooking("b3", "chair_2", "c2", "Beard", 1030L, 1090L, 15000L)
        val adjacent = ResourceBooking("b4", "chair_1", "c3", "Wash", 1060L, 1100L, 10000L)

        assertTrue(AppointmentBookingEngine.hasResourceConflict(existing, overlapping))
        assertFalse(AppointmentBookingEngine.hasResourceConflict(existing, differentChair))
        assertFalse(AppointmentBookingEngine.hasResourceConflict(existing, adjacent))
    }

    @Test
    fun enforcesDepositAndSettlesCancelAndNoShow() {
        val reqDeposit = AppointmentBookingEngine.calculateRequiredDepositMinor(40000L, policy)
        assertEquals(10000L, reqDeposit)

        val unpaid = ResourceBooking("b1", "r1", "c1", "Facial", 5000L, 5060L, 40000L, depositPaidMinor = 2000L)
        assertTrue(AppointmentBookingEngine.transition(unpaid, AppointmentStatus.CONFIRMED, reqDeposit).isFailure)

        val paid = unpaid.copy(depositPaidMinor = 10000L)
        val confirmed = AppointmentBookingEngine.transition(paid, AppointmentStatus.CONFIRMED, reqDeposit).getOrThrow()
        assertEquals(AppointmentStatus.CONFIRMED, confirmed.status)

        val freeCancel = AppointmentBookingEngine.settleCancellationOrNoShow(confirmed, false, 3000L, policy)
        assertEquals("FREE_CANCEL", freeCancel.outcome)
        assertEquals(10000L, freeCancel.refundableMinor)
        assertEquals(0L, freeCancel.forfeitedMinor)

        val lateCancel = AppointmentBookingEngine.settleCancellationOrNoShow(confirmed, false, 4500L, policy)
        assertEquals("LATE_CANCEL", lateCancel.outcome)
        assertEquals(5000L, lateCancel.forfeitedMinor)
        assertEquals(5000L, lateCancel.refundableMinor)

        val noShow = AppointmentBookingEngine.settleCancellationOrNoShow(confirmed, true, 5000L, policy)
        assertEquals("NO_SHOW", noShow.outcome)
        assertEquals(10000L, noShow.forfeitedMinor)
        assertEquals(0L, noShow.refundableMinor)
    }
}

package space.altavox.domain.services

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class BookingEngineTest {
    private fun booking(id: String, start: Long, end: Long) = BusinessBooking(
        id, "biz", "customer-$id", "room-1", "service-1", start, end,
        BookingStatus.CONFIRMED, updatedAtEpochMs = 1L
    )

    @Test fun detectsOverlappingResourceBookings() {
        assertTrue(BookingEngine.overlaps(booking("a", 100, 200), booking("b", 150, 250)))
        assertFalse(BookingEngine.overlaps(booking("a", 100, 200), booking("b", 200, 300)))
    }

    @Test fun cancelledBookingDoesNotBlockResource() {
        val cancelled = booking("a", 100, 200).copy(status = BookingStatus.CANCELLED)
        assertFalse(BookingEngine.overlaps(cancelled, booking("b", 150, 250)))
    }

    @Test fun requiredDepositBlocksConfirmation() {
        val pending = booking("a", 100, 200).copy(status = BookingStatus.REQUESTED, depositRequiredMinor = 500)
        assertThrows(IllegalArgumentException::class.java) {
            BookingEngine.transition(pending, BookingStatus.CONFIRMED, 2L)
        }
    }
}

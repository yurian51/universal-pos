package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class BookingBatchEngineTest {
    private fun booking(id: String, start: Long, end: Long, resource: String = "ROOM-1") =
        BusinessBooking(
            id = id, businessId = "TENANT-1", customerId = "CUSTOMER-$id",
            resourceId = resource, serviceId = "SERVICE-1",
            startsAtEpochMs = start, endsAtEpochMs = end,
            status = BookingStatus.CONFIRMED, updatedAtEpochMs = 0L
        )

    @Test fun acceptedRequestsReserveCapacityForLaterRequests() {
        val result = BookingBatchEngine.evaluate(
            candidates = listOf(booking("A", 0, 100), booking("B", 50, 150), booking("C", 100, 200)),
            existingBookings = emptyList()
        )
        assertEquals(listOf("A", "C"), result.acceptedBookingIds)
        assertEquals(listOf("B"), result.rejectedBookingIds)
        assertEquals(listOf("A"), result.decisions[1].conflictingBookingIds)
    }

    @Test fun usesConfiguredCapacityPerResource() {
        val result = BookingBatchEngine.evaluate(
            candidates = listOf(booking("A", 0, 100), booking("B", 20, 120)),
            existingBookings = emptyList(),
            capacityByResource = mapOf("ROOM-1" to 2)
        )
        assertEquals(listOf("A", "B"), result.acceptedBookingIds)
    }

    @Test fun capacitiesAreIndependentAcrossResources() {
        val result = BookingBatchEngine.evaluate(
            candidates = listOf(
                booking("A", 0, 100, "ROOM-1"),
                booking("B", 0, 100, "ROOM-2")
            ),
            existingBookings = emptyList()
        )
        assertEquals(2, result.acceptedBookingIds.size)
    }

    @Test fun preexistingBookingsConsumeCapacity() {
        val result = BookingBatchEngine.evaluate(
            candidates = listOf(booking("NEW", 20, 80)),
            existingBookings = listOf(booking("EXISTING", 0, 100))
        )
        assertTrue(result.acceptedBookingIds.isEmpty())
        assertEquals(listOf("NEW"), result.rejectedBookingIds)
    }

    @Test fun cancelledCandidatesDoNotReserveCapacity() {
        val cancelled = booking("CANCELLED", 0, 100).copy(status = BookingStatus.CANCELLED)
        val result = BookingBatchEngine.evaluate(
            candidates = listOf(cancelled, booking("ACTIVE", 0, 100)),
            existingBookings = emptyList()
        )
        assertEquals(listOf("CANCELLED", "ACTIVE"), result.acceptedBookingIds)
    }

    @Test fun rejectsDuplicateIdsAndInvalidCapacity() {
        val a = booking("A", 0, 100)
        assertThrows(IllegalArgumentException::class.java) {
            BookingBatchEngine.evaluate(listOf(a, a), emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            BookingBatchEngine.evaluate(listOf(a), emptyList(), mapOf("ROOM-1" to 0))
        }
    }

    @Test fun rejectsCandidateAlreadyPersisted() {
        val a = booking("A", 0, 100)
        assertThrows(IllegalArgumentException::class.java) {
            BookingBatchEngine.evaluate(listOf(a), listOf(a.copy(id = "A")))
        }
    }
}

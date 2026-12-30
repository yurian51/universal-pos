package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class BookingAvailabilityEngineTest {
    private fun booking(
        id: String,
        start: Long,
        end: Long,
        status: BookingStatus = BookingStatus.CONFIRMED,
        resource: String = "ROOM-1"
    ) = BusinessBooking(
        id = id, businessId = "TENANT-1", customerId = "CUSTOMER-$id",
        resourceId = resource, serviceId = "SERVICE-1",
        startsAtEpochMs = start, endsAtEpochMs = end, status = status,
        updatedAtEpochMs = 0L
    )

    @Test fun rejectsOverlappingBookingWhenCapacityIsOne() {
        val result = BookingAvailabilityEngine.evaluate(
            booking("NEW", 50, 150), listOf(booking("EXISTING", 0, 100))
        )
        assertFalse(result.available)
        assertEquals(listOf("EXISTING"), result.conflictingBookingIds)
        assertEquals(1, result.activeBookingCount)
    }

    @Test fun acceptsAdjacentNonOverlappingBookings() {
        val result = BookingAvailabilityEngine.evaluate(
            booking("NEW", 100, 200), listOf(booking("EXISTING", 0, 100))
        )
        assertTrue(result.available)
        assertTrue(result.conflictingBookingIds.isEmpty())
    }

    @Test fun supportsExplicitSharedCapacity() {
        val result = BookingAvailabilityEngine.evaluate(
            booking("NEW", 50, 150),
            listOf(booking("A", 0, 100), booking("B", 20, 120)),
            capacity = 3
        )
        assertTrue(result.available)
        assertEquals(2, result.activeBookingCount)
    }

    @Test fun rejectsWhenSharedCapacityIsFull() {
        assertFalse(BookingAvailabilityEngine.evaluate(
            booking("NEW", 50, 150),
            listOf(booking("A", 0, 100), booking("B", 20, 120)),
            capacity = 2
        ).available)
    }

    @Test fun cancelledAndNoShowBookingsDoNotConsumeCapacity() {
        val result = BookingAvailabilityEngine.evaluate(
            booking("NEW", 50, 150),
            listOf(
                booking("CANCELLED", 0, 100, BookingStatus.CANCELLED),
                booking("NO-SHOW", 20, 120, BookingStatus.NO_SHOW)
            )
        )
        assertTrue(result.available)
        assertEquals(0, result.activeBookingCount)
    }

    @Test fun doesNotConflictAcrossTenantsOrResources() {
        val otherTenant = booking("OTHER-TENANT", 0, 100).copy(businessId = "TENANT-2")
        val otherResource = booking("OTHER-RESOURCE", 0, 100, resource = "ROOM-2")
        val result = BookingAvailabilityEngine.evaluate(
            booking("NEW", 50, 150), listOf(otherTenant, otherResource)
        )
        assertTrue(result.available)
    }

    @Test fun rejectsInvalidCapacityAndDuplicateCandidate() {
        val candidate = booking("NEW", 50, 150)
        assertThrows(IllegalArgumentException::class.java) {
            BookingAvailabilityEngine.evaluate(candidate, emptyList(), capacity = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BookingAvailabilityEngine.evaluate(candidate, listOf(candidate))
        }
    }

    @Test fun requireAvailableThrowsWhenCapacityIsExceeded() {
        assertThrows(IllegalArgumentException::class.java) {
            BookingAvailabilityEngine.requireAvailable(
                booking("NEW", 50, 150), listOf(booking("EXISTING", 0, 100))
            )
        }
    }
}

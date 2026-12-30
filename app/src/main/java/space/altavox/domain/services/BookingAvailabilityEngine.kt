package space.altavox.domain.services

/**
 * Deterministic availability checks for bookings. Callers must persist the accepted
 * booking transactionally; this engine deliberately performs no I/O.
 */
data class BookingAvailabilityResult(
    val available: Boolean,
    val conflictingBookingIds: List<String>,
    val activeBookingCount: Int,
    val capacity: Int
)

object BookingAvailabilityEngine {
    private val nonOccupyingStatuses = setOf(BookingStatus.CANCELLED, BookingStatus.NO_SHOW)

    fun evaluate(
        candidate: BusinessBooking,
        existingBookings: List<BusinessBooking>,
        capacity: Int = 1
    ): BookingAvailabilityResult {
        BookingEngine.validate(candidate)
        require(capacity > 0) { "Booking capacity must be positive." }
        require(existingBookings.none { it.id == candidate.id }) {
            "Candidate booking already exists in the availability set."
        }
        existingBookings.forEach(BookingEngine::validate)

        val overlapping = existingBookings.filter { existing ->
            existing.businessId == candidate.businessId &&
                existing.resourceId == candidate.resourceId &&
                existing.status !in nonOccupyingStatuses &&
                candidate.status !in nonOccupyingStatuses &&
                candidate.startsAtEpochMs < existing.endsAtEpochMs &&
                existing.startsAtEpochMs < candidate.endsAtEpochMs
        }
        val count = overlapping.size
        return BookingAvailabilityResult(
            available = candidate.status in nonOccupyingStatuses || count < capacity,
            conflictingBookingIds = overlapping.map { it.id }.sorted(),
            activeBookingCount = count,
            capacity = capacity
        )
    }

    fun requireAvailable(
        candidate: BusinessBooking,
        existingBookings: List<BusinessBooking>,
        capacity: Int = 1
    ) {
        val result = evaluate(candidate, existingBookings, capacity)
        require(result.available) {
            "Booking capacity exceeded for resource; conflicting bookings: ${result.conflictingBookingIds.joinToString()}."
        }
    }
}

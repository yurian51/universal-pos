package space.altavox.domain.services

data class BookingBatchDecision(
    val bookingId: String,
    val accepted: Boolean,
    val conflictingBookingIds: List<String>,
    val reason: String
)

data class BookingBatchResult(
    val decisions: List<BookingBatchDecision>,
    val acceptedBookingIds: List<String>,
    val rejectedBookingIds: List<String>
)

/**
 * Evaluates a batch in deterministic input order. Accepted earlier requests reserve
 * capacity for later requests in the same batch. Persistence must still be atomic.
 */
object BookingBatchEngine {
    fun evaluate(
        candidates: List<BusinessBooking>,
        existingBookings: List<BusinessBooking>,
        capacityByResource: Map<String, Int> = emptyMap()
    ): BookingBatchResult {
        require(candidates.map { it.id }.toSet().size == candidates.size) {
            "Candidate booking IDs must be unique."
        }
        require(capacityByResource.values.all { it > 0 }) {
            "Every configured resource capacity must be positive."
        }
        val existingIds = existingBookings.map { it.id }.toSet()
        require(candidates.none { it.id in existingIds }) {
            "A candidate booking already exists."
        }
        existingBookings.forEach(BookingEngine::validate)

        val reservations = existingBookings.toMutableList()
        val decisions = candidates.map { candidate ->
            BookingEngine.validate(candidate)
            val capacity = capacityByResource[candidate.resourceId] ?: 1
            val availability = BookingAvailabilityEngine.evaluate(
                candidate = candidate,
                existingBookings = reservations,
                capacity = capacity
            )
            if (availability.available && candidate.status !in setOf(
                    BookingStatus.CANCELLED, BookingStatus.NO_SHOW
                )
            ) {
                reservations += candidate
            }
            BookingBatchDecision(
                bookingId = candidate.id,
                accepted = availability.available,
                conflictingBookingIds = availability.conflictingBookingIds,
                reason = if (availability.available) "AVAILABLE" else "RESOURCE_CAPACITY_EXCEEDED"
            )
        }
        return BookingBatchResult(
            decisions = decisions,
            acceptedBookingIds = decisions.filter { it.accepted }.map { it.bookingId },
            rejectedBookingIds = decisions.filterNot { it.accepted }.map { it.bookingId }
        )
    }
}

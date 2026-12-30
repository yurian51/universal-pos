package space.altavox.domain.services

enum class BookingStatus { REQUESTED, CONFIRMED, CHECKED_IN, IN_PROGRESS, COMPLETED, CANCELLED, NO_SHOW }

data class BusinessBooking(
    val id: String,
    val businessId: String,
    val customerId: String,
    val resourceId: String,
    val serviceId: String,
    val startsAtEpochMs: Long,
    val endsAtEpochMs: Long,
    val status: BookingStatus,
    val depositRequiredMinor: Long = 0L,
    val depositPaidMinor: Long = 0L,
    val updatedAtEpochMs: Long
)

object BookingEngine {
    fun validate(booking: BusinessBooking) {
        require(booking.id.isNotBlank() && booking.businessId.isNotBlank() && booking.customerId.isNotBlank())
        require(booking.resourceId.isNotBlank() && booking.serviceId.isNotBlank())
        require(booking.startsAtEpochMs >= 0L && booking.endsAtEpochMs > booking.startsAtEpochMs)
        require(booking.depositRequiredMinor >= 0L && booking.depositPaidMinor >= 0L)
        require(booking.depositPaidMinor <= booking.depositRequiredMinor || booking.depositRequiredMinor == 0L)
    }

    /** Half-open intervals: an appointment ending at 10:00 does not overlap one starting at 10:00. */
    fun overlaps(a: BusinessBooking, b: BusinessBooking): Boolean {
        validate(a); validate(b)
        if (a.businessId != b.businessId || a.resourceId != b.resourceId) return false
        if (a.status in setOf(BookingStatus.CANCELLED, BookingStatus.NO_SHOW) ||
            b.status in setOf(BookingStatus.CANCELLED, BookingStatus.NO_SHOW)) return false
        return a.startsAtEpochMs < b.endsAtEpochMs && b.startsAtEpochMs < a.endsAtEpochMs
    }

    fun transition(current: BusinessBooking, target: BookingStatus, nowEpochMs: Long): BusinessBooking {
        validate(current)
        require(nowEpochMs >= current.updatedAtEpochMs)
        val allowed = when (current.status) {
            BookingStatus.REQUESTED -> setOf(BookingStatus.CONFIRMED, BookingStatus.CANCELLED)
            BookingStatus.CONFIRMED -> setOf(BookingStatus.CHECKED_IN, BookingStatus.CANCELLED, BookingStatus.NO_SHOW)
            BookingStatus.CHECKED_IN -> setOf(BookingStatus.IN_PROGRESS, BookingStatus.CANCELLED)
            BookingStatus.IN_PROGRESS -> setOf(BookingStatus.COMPLETED)
            BookingStatus.COMPLETED, BookingStatus.CANCELLED, BookingStatus.NO_SHOW -> emptySet()
        }
        require(target in allowed) { "Booking transition is not allowed." }
        if (target == BookingStatus.CONFIRMED) require(current.depositPaidMinor >= current.depositRequiredMinor) {
            "Required booking deposit has not been paid."
        }
        return current.copy(status = target, updatedAtEpochMs = nowEpochMs)
    }
}

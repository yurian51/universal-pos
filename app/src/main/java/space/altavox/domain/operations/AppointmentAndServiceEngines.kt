package space.altavox.domain.operations

// ---------------------------------------------------------------------------
// UNQ-09: No-Show Deposit Protection & Bookable Resources Engine
// ---------------------------------------------------------------------------

enum class AppointmentStatus {
    REQUESTED,
    DEPOSIT_PENDING,
    CONFIRMED,
    CHECKED_IN,
    COMPLETED,
    CANCELLED,
    NO_SHOW
}

data class ResourceBooking(
    val bookingId: String,
    val resourceId: String,
    val customerId: String,
    val serviceName: String,
    val startEpochMinutes: Long,
    val endEpochMinutes: Long,
    val servicePriceMinor: Long,
    val depositPaidMinor: Long = 0L,
    val status: AppointmentStatus = AppointmentStatus.REQUESTED
)

data class DepositPolicy(
    val depositPercentBps: Int = 2500, // 25.00%
    val freeCancelWindowMinutes: Long = 24L * 60L,
    val lateCancelForfeitBps: Int = 5000, // 50% of deposit forfeited on late cancel
    val noShowForfeitBps: Int = 10000 // 100% of deposit forfeited on no-show
)

data class CancellationSettlement(
    val outcome: String,
    val forfeitedMinor: Long,
    val refundableMinor: Long,
    val remainingBalanceMinor: Long
)

object AppointmentBookingEngine {
    private val activeBlockingStatuses = setOf(
        AppointmentStatus.REQUESTED,
        AppointmentStatus.DEPOSIT_PENDING,
        AppointmentStatus.CONFIRMED,
        AppointmentStatus.CHECKED_IN
    )

    private val allowedTransitions: Map<AppointmentStatus, Set<AppointmentStatus>> = mapOf(
        AppointmentStatus.REQUESTED to setOf(AppointmentStatus.DEPOSIT_PENDING, AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED),
        AppointmentStatus.DEPOSIT_PENDING to setOf(AppointmentStatus.CONFIRMED, AppointmentStatus.CANCELLED),
        AppointmentStatus.CONFIRMED to setOf(AppointmentStatus.CHECKED_IN, AppointmentStatus.CANCELLED, AppointmentStatus.NO_SHOW),
        AppointmentStatus.CHECKED_IN to setOf(AppointmentStatus.COMPLETED),
        AppointmentStatus.COMPLETED to emptySet(),
        AppointmentStatus.CANCELLED to emptySet(),
        AppointmentStatus.NO_SHOW to emptySet()
    )

    fun calculateRequiredDepositMinor(servicePriceMinor: Long, policy: DepositPolicy): Long {
        require(servicePriceMinor >= 0L) { "Service price cannot be negative." }
        val bps = policy.depositPercentBps.coerceIn(0, 10000).toLong()
        return (Math.multiplyExact(servicePriceMinor, bps) + 5000L) / 10000L
    }

    /** Returns true when two active bookings for the same resource overlap in time. */
    fun hasResourceConflict(existing: List<ResourceBooking>, candidate: ResourceBooking): Boolean {
        require(candidate.endEpochMinutes > candidate.startEpochMinutes) {
            "Booking end time must be after start time."
        }
        return existing.any { b ->
            b.bookingId != candidate.bookingId &&
                b.resourceId == candidate.resourceId &&
                b.status in activeBlockingStatuses &&
                candidate.startEpochMinutes < b.endEpochMinutes &&
                candidate.endEpochMinutes > b.startEpochMinutes
        }
    }

    fun transition(booking: ResourceBooking, target: AppointmentStatus, requiredDepositMinor: Long = 0L): Result<ResourceBooking> {
        val allowed = allowedTransitions[booking.status].orEmpty()
        if (target !in allowed) {
            return Result.failure(IllegalStateException("Invalid appointment transition: ${booking.status} -> $target"))
        }
        if (target == AppointmentStatus.CONFIRMED && requiredDepositMinor > 0L && booking.depositPaidMinor < requiredDepositMinor) {
            return Result.failure(IllegalStateException("Deposit required ($requiredDepositMinor minor) before confirmation."))
        }
        return Result.success(booking.copy(status = target))
    }

    fun settleCancellationOrNoShow(
        booking: ResourceBooking,
        isNoShow: Boolean,
        cancelledAtEpochMinutes: Long,
        policy: DepositPolicy
    ): CancellationSettlement {
        val deposit = booking.depositPaidMinor.coerceAtLeast(0L)
        if (isNoShow) {
            val forfeited = (Math.multiplyExact(deposit, policy.noShowForfeitBps.coerceIn(0, 10000).toLong()) + 5000L) / 10000L
            return CancellationSettlement(
                outcome = "NO_SHOW",
                forfeitedMinor = forfeited,
                refundableMinor = deposit - forfeited,
                remainingBalanceMinor = 0L
            )
        }
        val noticeMinutes = booking.startEpochMinutes - cancelledAtEpochMinutes
        return if (noticeMinutes >= policy.freeCancelWindowMinutes) {
            CancellationSettlement(
                outcome = "FREE_CANCEL",
                forfeitedMinor = 0L,
                refundableMinor = deposit,
                remainingBalanceMinor = 0L
            )
        } else {
            val forfeited = (Math.multiplyExact(deposit, policy.lateCancelForfeitBps.coerceIn(0, 10000).toLong()) + 5000L) / 10000L
            CancellationSettlement(
                outcome = "LATE_CANCEL",
                forfeitedMinor = forfeited,
                refundableMinor = deposit - forfeited,
                remainingBalanceMinor = 0L
            )
        }
    }
}

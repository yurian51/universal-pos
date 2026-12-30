package space.altavox.domain.services

/** Service workflow states persisted by the application layer as stable string values. */
enum class ServiceOrderStage {
    DRAFT, QUOTED, AWAITING_DEPOSIT, CONFIRMED, ASSIGNED, IN_PROGRESS,
    QUALITY_CHECK, READY_FOR_COLLECTION, COMPLETED, CANCELLED
}

data class ServiceOrderSnapshot(
    val orderId: String,
    val businessId: String,
    val stage: ServiceOrderStage,
    val assignedStaffId: String? = null,
    val depositRequiredMinor: Long = 0L,
    val depositPaidMinor: Long = 0L,
    val balanceDueMinor: Long = 0L,
    val updatedAtEpochMs: Long
)

data class ServiceOrderEvent(
    val orderId: String,
    val businessId: String,
    val from: ServiceOrderStage,
    val to: ServiceOrderStage,
    val actorId: String,
    val note: String,
    val occurredAtEpochMs: Long
)

data class ServiceOrderTransition(
    val snapshot: ServiceOrderSnapshot,
    val event: ServiceOrderEvent
)

/**
 * Pure domain rules for service fulfilment. Persistence, authorization and accounting posting
 * remain the responsibility of the existing repositories and transaction services.
 */
object ServiceOrderLifecycleEngine {
    private val allowed = mapOf(
        ServiceOrderStage.DRAFT to setOf(ServiceOrderStage.QUOTED, ServiceOrderStage.CANCELLED),
        ServiceOrderStage.QUOTED to setOf(ServiceOrderStage.AWAITING_DEPOSIT, ServiceOrderStage.CONFIRMED, ServiceOrderStage.CANCELLED),
        ServiceOrderStage.AWAITING_DEPOSIT to setOf(ServiceOrderStage.CONFIRMED, ServiceOrderStage.CANCELLED),
        ServiceOrderStage.CONFIRMED to setOf(ServiceOrderStage.ASSIGNED, ServiceOrderStage.CANCELLED),
        ServiceOrderStage.ASSIGNED to setOf(ServiceOrderStage.IN_PROGRESS, ServiceOrderStage.CANCELLED),
        ServiceOrderStage.IN_PROGRESS to setOf(ServiceOrderStage.QUALITY_CHECK, ServiceOrderStage.CANCELLED),
        ServiceOrderStage.QUALITY_CHECK to setOf(ServiceOrderStage.IN_PROGRESS, ServiceOrderStage.READY_FOR_COLLECTION),
        ServiceOrderStage.READY_FOR_COLLECTION to setOf(ServiceOrderStage.COMPLETED),
        ServiceOrderStage.COMPLETED to emptySet(),
        ServiceOrderStage.CANCELLED to emptySet()
    )

    fun transition(
        current: ServiceOrderSnapshot,
        target: ServiceOrderStage,
        actorId: String,
        note: String = "",
        nowEpochMs: Long
    ): ServiceOrderTransition {
        require(current.orderId.isNotBlank() && current.businessId.isNotBlank()) { "Order and business IDs are required." }
        require(actorId.isNotBlank()) { "Actor ID is required for audit." }
        require(nowEpochMs >= current.updatedAtEpochMs) { "Event time cannot move backwards." }
        require(target in (allowed[current.stage] ?: emptySet())) { "Transition from ${current.stage} to $target is not allowed." }
        require(current.depositPaidMinor >= 0L && current.depositRequiredMinor >= 0L && current.balanceDueMinor >= 0L) {
            "Payment amounts cannot be negative."
        }
        if (target == ServiceOrderStage.AWAITING_DEPOSIT) {
            require(current.depositRequiredMinor > 0L) { "A deposit amount is required." }
        }
        if (target == ServiceOrderStage.CONFIRMED && current.depositRequiredMinor > current.depositPaidMinor) {
            require(current.stage != ServiceOrderStage.AWAITING_DEPOSIT) { "Required deposit must be paid before confirmation." }
        }
        if (target == ServiceOrderStage.ASSIGNED || target == ServiceOrderStage.IN_PROGRESS) {
            require(!current.assignedStaffId.isNullOrBlank()) { "Assign a staff member before work begins." }
        }
        val next = current.copy(stage = target, updatedAtEpochMs = nowEpochMs)
        return ServiceOrderTransition(
            next,
            ServiceOrderEvent(current.orderId, current.businessId, current.stage, target, actorId, note, nowEpochMs)
        )
    }

    fun assign(current: ServiceOrderSnapshot, staffId: String, actorId: String, nowEpochMs: Long): ServiceOrderTransition {
        require(current.stage == ServiceOrderStage.CONFIRMED) { "Only confirmed orders can be assigned." }
        require(staffId.isNotBlank() && actorId.isNotBlank()) { "Staff and actor IDs are required." }
        require(nowEpochMs >= current.updatedAtEpochMs) { "Event time cannot move backwards." }
        val assigned = current.copy(assignedStaffId = staffId, stage = ServiceOrderStage.ASSIGNED, updatedAtEpochMs = nowEpochMs)
        return ServiceOrderTransition(assigned, ServiceOrderEvent(current.orderId, current.businessId,
            current.stage, ServiceOrderStage.ASSIGNED, actorId, "Assigned to staff: $staffId", nowEpochMs))
    }
}

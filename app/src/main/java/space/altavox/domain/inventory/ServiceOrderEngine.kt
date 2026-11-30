package space.altavox.domain.inventory

import space.altavox.domain.model.ServiceOrder

data class ServiceOrderValidation(
    val isValid: Boolean,
    val errors: List<String>
)

/** Validates print jobs and enforces a safe, auditable production lifecycle. */
object ServiceOrderEngine {
    private val transitions = mapOf(
        ServiceOrder.STATUS_RECEIVED to setOf(ServiceOrder.STATUS_DESIGN, ServiceOrder.STATUS_APPROVED, ServiceOrder.STATUS_CANCELLED),
        ServiceOrder.STATUS_DESIGN to setOf(ServiceOrder.STATUS_APPROVED, ServiceOrder.STATUS_CANCELLED),
        ServiceOrder.STATUS_APPROVED to setOf(ServiceOrder.STATUS_PRODUCTION, ServiceOrder.STATUS_CANCELLED),
        ServiceOrder.STATUS_PRODUCTION to setOf(ServiceOrder.STATUS_READY, ServiceOrder.STATUS_CANCELLED),
        ServiceOrder.STATUS_READY to setOf(ServiceOrder.STATUS_DELIVERED, ServiceOrder.STATUS_PRODUCTION),
        ServiceOrder.STATUS_DELIVERED to emptySet(),
        ServiceOrder.STATUS_CANCELLED to emptySet()
    )

    fun validate(order: ServiceOrder): ServiceOrderValidation {
        val errors = buildList {
            if (order.id.isBlank()) add("Order ID is required")
            if (order.businessId.isBlank()) add("Business is required")
            if (order.branchId.isBlank()) add("Branch is required")
            if (order.orderNumber.isBlank()) add("Order number is required")
            if (order.serviceProductId.isBlank()) add("A service catalogue item is required")
            if (order.serviceName.isBlank()) add("Service name is required")
            if (order.customerName.isBlank()) add("Customer name is required")
            if (order.finishing.size > 20 || order.finishing.any { it.length > 80 }) add("Finishing options are invalid")
            if (order.quantity <= 0L) add("Quantity must be greater than zero")
            if (order.pageCount < 0L || order.copyCount <= 0L) add("Page and copy counts are invalid")
            if (order.quotedAmountMinor < 0L || order.depositAmountMinor < 0L) add("Amounts cannot be negative")
            if (order.depositAmountMinor > order.quotedAmountMinor) add("Deposit cannot exceed quoted amount")
            if (order.dueDateIso.isNotBlank() && order.eventDateIso.isNotBlank() &&
                order.dueDateIso > order.eventDateIso
            ) add("Production due date cannot be after the event date")
            if (order.status !in ServiceOrder.STATUSES) add("Unknown service order status")
        }
        return ServiceOrderValidation(errors.isEmpty(), errors)
    }

    fun transition(order: ServiceOrder, nextStatus: String, note: String = "", nowEpochMs: Long = System.currentTimeMillis()): Result<ServiceOrder> {
        if (nextStatus !in ServiceOrder.STATUSES) return Result.failure(IllegalArgumentException("Unknown status: $nextStatus"))
        if (nextStatus !in transitions[order.status].orEmpty()) {
            return Result.failure(IllegalStateException("Cannot move service order from ${order.status} to $nextStatus"))
        }
        val updated = order.copy(
            status = nextStatus,
            statusNote = note.trim(),
            updatedEpochMs = nowEpochMs
        )
        val validation = validate(updated)
        return if (validation.isValid) Result.success(updated)
        else Result.failure(IllegalArgumentException(validation.errors.joinToString("; ")))
    }

    fun outstandingBalance(order: ServiceOrder): Long =
        (order.quotedAmountMinor - order.depositAmountMinor).coerceAtLeast(0L)

    fun withDeposit(order: ServiceOrder, depositMinor: Long): Result<ServiceOrder> {
        if (depositMinor < 0L || depositMinor > order.quotedAmountMinor) {
            return Result.failure(IllegalArgumentException("Deposit must be between zero and the quoted amount"))
        }
        return Result.success(order.copy(
            depositAmountMinor = depositMinor,
            balanceAmountMinor = outstandingBalance(order.copy(depositAmountMinor = depositMinor)),
            updatedEpochMs = System.currentTimeMillis()
        ))
    }
}

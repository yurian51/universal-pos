package space.altavox.domain.services

enum class PurchaseOrderStatus { DRAFT, SUBMITTED, PARTIALLY_RECEIVED, RECEIVED, CANCELLED }

data class PurchaseOrderLine(
    val productId: String,
    val orderedQuantity: Long,
    val unitCostMinor: Long,
    val receivedQuantity: Long = 0L
) {
    init {
        require(productId.isNotBlank()) { "Product ID is required." }
        require(orderedQuantity > 0L) { "Ordered quantity must be positive." }
        require(unitCostMinor >= 0L) { "Unit cost cannot be negative." }
        require(receivedQuantity in 0L..orderedQuantity) { "Received quantity is outside the ordered quantity." }
    }

    val outstandingQuantity: Long get() = orderedQuantity - receivedQuantity
    val lineTotalMinor: Long get() = Math.multiplyExact(orderedQuantity, unitCostMinor)
}

data class PurchaseOrder(
    val id: String,
    val supplierId: String,
    val lines: List<PurchaseOrderLine>,
    val status: PurchaseOrderStatus = PurchaseOrderStatus.DRAFT,
    val revision: Long = 0L
) {
    init {
        require(id.isNotBlank() && supplierId.isNotBlank())
        require(lines.isNotEmpty()) { "A purchase order must contain at least one line." }
        require(lines.map { it.productId }.distinct().size == lines.size) {
            "Each product must appear once in a purchase order."
        }
        require(revision >= 0L)
    }

    val totalMinor: Long
        get() = lines.fold(0L) { total, line -> Math.addExact(total, line.lineTotalMinor) }
    val outstandingUnits: Long get() = lines.fold(0L) { total, line -> Math.addExact(total, line.outstandingQuantity) }
}

data class PurchaseReceipt(val productId: String, val quantity: Long)
data class PurchaseOrderEvent(
    val orderId: String,
    val from: PurchaseOrderStatus,
    val to: PurchaseOrderStatus,
    val actorId: String,
    val reason: String? = null
)

object PurchaseOrderEngine {
    fun submit(order: PurchaseOrder, actorId: String): Pair<PurchaseOrder, PurchaseOrderEvent> {
        require(actorId.isNotBlank())
        require(order.status == PurchaseOrderStatus.DRAFT) { "Only draft orders can be submitted." }
        val updated = order.copy(status = PurchaseOrderStatus.SUBMITTED, revision = Math.addExact(order.revision, 1L))
        return updated to PurchaseOrderEvent(order.id, order.status, updated.status, actorId)
    }

    fun receive(
        order: PurchaseOrder,
        receipts: List<PurchaseReceipt>,
        actorId: String
    ): Pair<PurchaseOrder, PurchaseOrderEvent> {
        require(actorId.isNotBlank())
        require(order.status == PurchaseOrderStatus.SUBMITTED ||
            order.status == PurchaseOrderStatus.PARTIALLY_RECEIVED) { "Order is not open for receiving." }
        require(receipts.isNotEmpty()) { "At least one receipt line is required." }
        require(receipts.all { it.productId.isNotBlank() && it.quantity > 0L })
        require(receipts.map { it.productId }.distinct().size == receipts.size) {
            "A product can appear only once in a receipt."
        }
        val byId = receipts.associateBy { it.productId }
        val updatedLines = order.lines.map { line ->
            val receivedNow = byId[line.productId]?.quantity ?: 0L
            require(receivedNow <= line.outstandingQuantity) {
                "Received quantity exceeds outstanding quantity for ${line.productId}."
            }
            line.copy(receivedQuantity = Math.addExact(line.receivedQuantity, receivedNow))
        }
        require(receipts.all { receipt -> order.lines.any { it.productId == receipt.productId } }) {
            "Receipt contains a product that is not on the purchase order."
        }
        val newStatus = if (updatedLines.all { it.outstandingQuantity == 0L })
            PurchaseOrderStatus.RECEIVED else PurchaseOrderStatus.PARTIALLY_RECEIVED
        val updated = order.copy(lines = updatedLines, status = newStatus,
            revision = Math.addExact(order.revision, 1L))
        return updated to PurchaseOrderEvent(order.id, order.status, updated.status, actorId)
    }

    fun cancel(order: PurchaseOrder, actorId: String, reason: String): Pair<PurchaseOrder, PurchaseOrderEvent> {
        require(actorId.isNotBlank() && reason.isNotBlank())
        require(order.status == PurchaseOrderStatus.DRAFT || order.status == PurchaseOrderStatus.SUBMITTED) {
            "Orders with received stock or a closed status cannot be cancelled."
        }
        val updated = order.copy(status = PurchaseOrderStatus.CANCELLED,
            revision = Math.addExact(order.revision, 1L))
        return updated to PurchaseOrderEvent(order.id, order.status, updated.status, actorId, reason.trim())
    }
}

package space.altavox.domain.services

enum class StockTransferStatus { DRAFT, APPROVED, IN_TRANSIT, PARTIALLY_RECEIVED, RECEIVED, REJECTED, CANCELLED }

data class StockTransferLine(
    val productId: String,
    val quantity: Long,
    val receivedQuantity: Long = 0L
) {
    init {
        require(productId.isNotBlank())
        require(quantity > 0L)
        require(receivedQuantity in 0L..quantity)
    }
    val outstandingQuantity: Long get() = quantity - receivedQuantity
}

data class StockTransfer(
    val id: String,
    val sourceBranchId: String,
    val destinationBranchId: String,
    val lines: List<StockTransferLine>,
    val status: StockTransferStatus = StockTransferStatus.DRAFT,
    val revision: Long = 0L
) {
    init {
        require(id.isNotBlank() && sourceBranchId.isNotBlank() && destinationBranchId.isNotBlank())
        require(sourceBranchId != destinationBranchId) { "Source and destination must differ." }
        require(lines.isNotEmpty())
        require(lines.map { it.productId }.distinct().size == lines.size)
        require(revision >= 0L)
    }
}

data class StockTransferEvent(
    val transferId: String, val from: StockTransferStatus, val to: StockTransferStatus,
    val actorId: String, val note: String? = null
)

object StockTransferEngine {
    fun approve(transfer: StockTransfer, actorId: String): Pair<StockTransfer, StockTransferEvent> {
        require(actorId.isNotBlank())
        require(transfer.status == StockTransferStatus.DRAFT)
        val updated = transfer.copy(status = StockTransferStatus.APPROVED,
            revision = Math.addExact(transfer.revision, 1L))
        return updated to StockTransferEvent(transfer.id, transfer.status, updated.status, actorId)
    }

    fun dispatch(transfer: StockTransfer, actorId: String): Pair<StockTransfer, StockTransferEvent> {
        require(actorId.isNotBlank())
        require(transfer.status == StockTransferStatus.APPROVED)
        val updated = transfer.copy(status = StockTransferStatus.IN_TRANSIT,
            revision = Math.addExact(transfer.revision, 1L))
        return updated to StockTransferEvent(transfer.id, transfer.status, updated.status, actorId)
    }

    fun receive(
        transfer: StockTransfer, receipts: List<PurchaseReceipt>, actorId: String
    ): Pair<StockTransfer, StockTransferEvent> {
        require(actorId.isNotBlank())
        require(transfer.status == StockTransferStatus.IN_TRANSIT ||
            transfer.status == StockTransferStatus.PARTIALLY_RECEIVED)
        require(receipts.isNotEmpty())
        require(receipts.all { it.productId.isNotBlank() && it.quantity > 0L })
        require(receipts.map { it.productId }.distinct().size == receipts.size)
        val byId = receipts.associateBy { it.productId }
        val updatedLines = transfer.lines.map { line ->
            val quantity = byId[line.productId]?.quantity ?: 0L
            require(quantity <= line.outstandingQuantity) { "Receipt exceeds dispatched quantity for ${line.productId}." }
            line.copy(receivedQuantity = Math.addExact(line.receivedQuantity, quantity))
        }
        require(receipts.all { receipt -> transfer.lines.any { it.productId == receipt.productId } })
        val status = if (updatedLines.all { it.outstandingQuantity == 0L })
            StockTransferStatus.RECEIVED else StockTransferStatus.PARTIALLY_RECEIVED
        val updated = transfer.copy(lines = updatedLines, status = status,
            revision = Math.addExact(transfer.revision, 1L))
        return updated to StockTransferEvent(transfer.id, transfer.status, status, actorId)
    }

    fun reject(transfer: StockTransfer, actorId: String, reason: String): Pair<StockTransfer, StockTransferEvent> {
        require(actorId.isNotBlank() && reason.isNotBlank())
        require(transfer.status == StockTransferStatus.DRAFT || transfer.status == StockTransferStatus.APPROVED)
        val updated = transfer.copy(status = StockTransferStatus.REJECTED,
            revision = Math.addExact(transfer.revision, 1L))
        return updated to StockTransferEvent(transfer.id, transfer.status, updated.status, actorId, reason.trim())
    }
}

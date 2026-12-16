package space.altavox.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

object StockTransferStatus {
    const val REQUESTED = "REQUESTED"
    const val APPROVED = "APPROVED"
    const val IN_TRANSIT = "IN_TRANSIT"
    const val RECEIVED = "RECEIVED"
    const val REJECTED = "REJECTED"
    const val CANCELLED = "CANCELLED"

    val ACTIVE_WORKFLOW_STATUSES = setOf(REQUESTED, APPROVED, IN_TRANSIT)
    val TERMINAL_STATUSES = setOf(RECEIVED, REJECTED, CANCELLED)
    val ALL_STATUSES = ACTIVE_WORKFLOW_STATUSES + TERMINAL_STATUSES
}

@Keep
@IgnoreExtraProperties
data class StockTransferLine(
    val sourceProductId: String = "",
    val targetProductId: String = "",
    val sku: String = "",
    val productName: String = "",
    val unit: String = "Pcs",
    val requestedQty: Long = 0L,
    val dispatchedQty: Long = 0L,
    val receivedQty: Long = 0L,
    val unitCostMinor: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "sourceProductId" to sourceProductId.trim().take(128),
        "targetProductId" to targetProductId.trim().take(128),
        "sku" to sku.trim().take(64),
        "productName" to productName.trim().take(160),
        "unit" to unit.trim().ifBlank { "Pcs" }.take(32),
        "requestedQty" to requestedQty.coerceAtLeast(0L),
        "dispatchedQty" to dispatchedQty.coerceAtLeast(0L),
        "receivedQty" to receivedQty.coerceAtLeast(0L),
        "unitCostMinor" to unitCostMinor.coerceAtLeast(0L)
    )
}

@Keep
@IgnoreExtraProperties
data class StockTransferRequest(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val transferNumber: String = "",
    val sourceBranchId: String = "",
    val sourceBranchName: String = "",
    val sourceWarehouseId: String = "",
    val targetBranchId: String = "",
    val targetBranchName: String = "",
    val targetWarehouseId: String = "",
    val status: String = StockTransferStatus.REQUESTED,
    val items: List<StockTransferLine> = emptyList(),
    val totalRequestedQty: Long = 0L,
    val totalDispatchedQty: Long = 0L,
    val totalReceivedQty: Long = 0L,
    val reason: String = "",
    val notes: String = "",
    val discrepancyNote: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val dispatchedByUid: String = "",
    val dispatchedByName: String = "",
    val receivedByUid: String = "",
    val receivedByName: String = "",
    val cancelledOrRejectedByUid: String = "",
    val cancelledOrRejectedByName: String = "",
    val requestedEpochMs: Long = 0L,
    val dispatchedEpochMs: Long = 0L,
    val receivedEpochMs: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

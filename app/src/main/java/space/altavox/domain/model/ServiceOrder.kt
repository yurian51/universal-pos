package space.altavox.domain.model

/**
 * Production ticket for print-shop and stationery service work.
 * Kept independent from stock items: a service ticket never represents inventory.
 */
data class ServiceOrder(
    val id: String,
    val businessId: String,
    val branchId: String = "",
    val orderNumber: String,
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val serviceProductId: String,
    val serviceName: String,
    val serviceCategory: String,
    val quantity: Long = 1L,
    val unit: String = "Job",
    val paperSize: String = "",
    val paperType: String = "",
    val printSides: String = "",
    val colourMode: String = "",
    val pageCount: Long = 0L,
    val copyCount: Long = 1L,
    val finishing: List<String> = emptyList(),
    val eventDateIso: String = "",
    val dueDateIso: String = "",
    val designNotes: String = "",
    val customerInstructions: String = "",
    val quotedAmountMinor: Long = 0L,
    val depositAmountMinor: Long = 0L,
    val balanceAmountMinor: Long = 0L,
    val status: String = STATUS_RECEIVED,
    val statusNote: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
) {
    companion object {
        const val STATUS_RECEIVED = "RECEIVED"
        const val STATUS_DESIGN = "DESIGN"
        const val STATUS_APPROVED = "APPROVED"
        const val STATUS_PRODUCTION = "IN_PRODUCTION"
        const val STATUS_READY = "READY"
        const val STATUS_DELIVERED = "DELIVERED"
        const val STATUS_CANCELLED = "CANCELLED"

        val STATUSES = listOf(
            STATUS_RECEIVED, STATUS_DESIGN, STATUS_APPROVED,
            STATUS_PRODUCTION, STATUS_READY, STATUS_DELIVERED, STATUS_CANCELLED
        )
    }
}

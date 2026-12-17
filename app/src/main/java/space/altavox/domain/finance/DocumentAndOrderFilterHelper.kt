package space.altavox.domain.finance

import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StoreOrder
import java.util.Locale

/**
 * Status filter chips for the Sales Documents register.
 */
enum class SaleDocumentStatusFilter {
    ALL,
    OPEN,
    DELIVERED,
    CONVERTED,
    CANCELLED;

    fun label(isSw: Boolean): String = when (this) {
        ALL -> if (isSw) "Zote" else "All"
        OPEN -> if (isSw) "Wazi" else "Open"
        DELIVERED -> if (isSw) "Zimewasilishwa" else "Delivered"
        CONVERTED -> if (isSw) "Zimeuzwa" else "Converted"
        CANCELLED -> if (isSw) "Zimeghairiwa" else "Cancelled"
    }
}

/**
 * Status filter chips for incoming Online Store orders.
 */
enum class StoreOrderStatusFilter {
    ALL,
    OPEN,
    DELIVERED,
    CANCELLED;

    fun label(isSw: Boolean): String = when (this) {
        ALL -> if (isSw) "Zote" else "All"
        OPEN -> if (isSw) "Wazi" else "Open"
        DELIVERED -> if (isSw) "Zimekamilika" else "Delivered"
        CANCELLED -> if (isSw) "Zimeghairiwa" else "Cancelled"
    }
}

/**
 * Pure, offline-first search and status filtering helpers for Sales Documents and Online Store orders.
 */
object DocumentAndOrderFilterHelper {

    private val closedStoreOrderStatuses = setOf("DELIVERED", "CONVERTED", "CANCELLED")
    private val completedStoreOrderStatuses = setOf("DELIVERED", "CONVERTED")

    fun matchesSaleDocumentQuery(doc: SaleDocument, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        return doc.docNumber.contains(q, ignoreCase = true) ||
            doc.customerName.contains(q, ignoreCase = true) ||
            doc.customerPhone.contains(q, ignoreCase = true) ||
            doc.shippingAddress.contains(q, ignoreCase = true) ||
            doc.notes.contains(q, ignoreCase = true) ||
            doc.status.contains(q, ignoreCase = true)
    }

    fun matchesSaleDocumentStatus(doc: SaleDocument, filter: SaleDocumentStatusFilter): Boolean {
        if (filter == SaleDocumentStatusFilter.ALL) return true
        val status = doc.status.trim().uppercase(Locale.ROOT)
        return status == filter.name
    }

    fun countSaleDocumentsByStatus(
        docs: List<SaleDocument>,
        rawQuery: String = ""
    ): Map<SaleDocumentStatusFilter, Int> {
        val queryMatched = if (rawQuery.isBlank()) docs else docs.filter { matchesSaleDocumentQuery(it, rawQuery) }
        return SaleDocumentStatusFilter.entries.associateWith { filter ->
            if (filter == SaleDocumentStatusFilter.ALL) {
                queryMatched.size
            } else {
                queryMatched.count { matchesSaleDocumentStatus(it, filter) }
            }
        }
    }

    fun filterSaleDocuments(
        docs: List<SaleDocument>,
        rawQuery: String,
        statusFilter: SaleDocumentStatusFilter
    ): List<SaleDocument> = docs.filter { doc ->
        matchesSaleDocumentQuery(doc, rawQuery) && matchesSaleDocumentStatus(doc, statusFilter)
    }

    fun matchesQuotationQuery(receiptNumber: String, customerName: String, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        return receiptNumber.contains(q, ignoreCase = true) ||
            customerName.contains(q, ignoreCase = true)
    }

    fun matchesRefundQuery(receiptNumber: String, reason: String, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        return receiptNumber.contains(q, ignoreCase = true) ||
            reason.contains(q, ignoreCase = true)
    }

    fun matchesStoreOrderQuery(order: StoreOrder, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        return order.orderNumber.contains(q, ignoreCase = true) ||
            order.customerName.contains(q, ignoreCase = true) ||
            order.customerPhone.contains(q, ignoreCase = true) ||
            order.deliveryAddress.contains(q, ignoreCase = true) ||
            order.fulfilmentType.contains(q, ignoreCase = true) ||
            order.notes.contains(q, ignoreCase = true) ||
            order.status.contains(q, ignoreCase = true)
    }

    fun matchesStoreOrderStatus(order: StoreOrder, filter: StoreOrderStatusFilter): Boolean {
        val status = order.status.trim().uppercase(Locale.ROOT)
        return when (filter) {
            StoreOrderStatusFilter.ALL -> true
            StoreOrderStatusFilter.OPEN -> status !in closedStoreOrderStatuses
            StoreOrderStatusFilter.DELIVERED -> status in completedStoreOrderStatuses
            StoreOrderStatusFilter.CANCELLED -> status == "CANCELLED"
        }
    }

    fun countStoreOrdersByStatus(
        orders: List<StoreOrder>,
        rawQuery: String = ""
    ): Map<StoreOrderStatusFilter, Int> {
        val queryMatched = if (rawQuery.isBlank()) orders else orders.filter { matchesStoreOrderQuery(it, rawQuery) }
        return StoreOrderStatusFilter.entries.associateWith { filter ->
            if (filter == StoreOrderStatusFilter.ALL) {
                queryMatched.size
            } else {
                queryMatched.count { matchesStoreOrderStatus(it, filter) }
            }
        }
    }

    fun filterStoreOrders(
        orders: List<StoreOrder>,
        rawQuery: String,
        statusFilter: StoreOrderStatusFilter
    ): List<StoreOrder> = orders.filter { order ->
        matchesStoreOrderQuery(order, rawQuery) && matchesStoreOrderStatus(order, statusFilter)
    }
}

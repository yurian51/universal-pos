package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StoreOrder

class DocumentAndOrderFilterHelperTest {

    private val sampleDocs = listOf(
        SaleDocument(id = "d1", docNumber = "SO-1001", customerName = "Amina Juma", customerPhone = "+255712000111", status = "OPEN", notes = "Urgent delivery"),
        SaleDocument(id = "d2", docNumber = "SO-1002", customerName = "Baraka Traders", shippingAddress = "Kariakoo", status = "DELIVERED"),
        SaleDocument(id = "d3", docNumber = "SO-1003", customerName = "Neema School", status = "CONVERTED"),
        SaleDocument(id = "d4", docNumber = "SO-1004", customerName = "Amina Juma", status = "CANCELLED")
    )

    private val sampleOrders = listOf(
        StoreOrder(id = "o1", orderNumber = "ORD-1", customerName = "Halima", customerPhone = "0755111222", status = "NEW", fulfilmentType = "DELIVERY", deliveryAddress = "Mikocheni"),
        StoreOrder(id = "o2", orderNumber = "ORD-2", customerName = "Juma", status = "PACKED", fulfilmentType = "PICKUP"),
        StoreOrder(id = "o3", orderNumber = "ORD-3", customerName = "Grace", status = "DISPATCHED"),
        StoreOrder(id = "o4", orderNumber = "ORD-4", customerName = "Musa", status = "DELIVERED"),
        StoreOrder(id = "o5", orderNumber = "ORD-5", customerName = "Rehema", status = "CONVERTED"),
        StoreOrder(id = "o6", orderNumber = "ORD-6", customerName = "Halima", status = "CANCELLED")
    )

    @Test
    fun filterSaleDocuments_filtersByQueryAndStatusAndCountsAccurately() {
        val allCounts = DocumentAndOrderFilterHelper.countSaleDocumentsByStatus(sampleDocs)
        assertEquals(4, allCounts[SaleDocumentStatusFilter.ALL])
        assertEquals(1, allCounts[SaleDocumentStatusFilter.OPEN])
        assertEquals(1, allCounts[SaleDocumentStatusFilter.DELIVERED])
        assertEquals(1, allCounts[SaleDocumentStatusFilter.CONVERTED])
        assertEquals(1, allCounts[SaleDocumentStatusFilter.CANCELLED])

        val byCustomer = DocumentAndOrderFilterHelper.filterSaleDocuments(sampleDocs, "amina", SaleDocumentStatusFilter.ALL)
        assertEquals(listOf("d1", "d4"), byCustomer.map { it.id })

        val scopedCounts = DocumentAndOrderFilterHelper.countSaleDocumentsByStatus(sampleDocs, "amina")
        assertEquals(2, scopedCounts[SaleDocumentStatusFilter.ALL])
        assertEquals(1, scopedCounts[SaleDocumentStatusFilter.OPEN])
        assertEquals(1, scopedCounts[SaleDocumentStatusFilter.CANCELLED])
        assertEquals(0, scopedCounts[SaleDocumentStatusFilter.DELIVERED])

        val openAmina = DocumentAndOrderFilterHelper.filterSaleDocuments(sampleDocs, "  AMINA ", SaleDocumentStatusFilter.OPEN)
        assertEquals(listOf("d1"), openAmina.map { it.id })

        val byAddress = DocumentAndOrderFilterHelper.filterSaleDocuments(sampleDocs, "kariakoo", SaleDocumentStatusFilter.ALL)
        assertEquals(listOf("d2"), byAddress.map { it.id })

        val empty = DocumentAndOrderFilterHelper.filterSaleDocuments(sampleDocs, "nonexistent", SaleDocumentStatusFilter.ALL)
        assertTrue(empty.isEmpty())
    }

    @Test
    fun filterStoreOrders_partitionsAllStatusesWithoutDroppingRows() {
        val counts = DocumentAndOrderFilterHelper.countStoreOrdersByStatus(sampleOrders)
        assertEquals(6, counts[StoreOrderStatusFilter.ALL])
        assertEquals(3, counts[StoreOrderStatusFilter.OPEN])
        assertEquals(2, counts[StoreOrderStatusFilter.DELIVERED])
        assertEquals(1, counts[StoreOrderStatusFilter.CANCELLED])

        val open = DocumentAndOrderFilterHelper.filterStoreOrders(sampleOrders, "", StoreOrderStatusFilter.OPEN)
        assertEquals(listOf("o1", "o2", "o3"), open.map { it.id })

        val delivered = DocumentAndOrderFilterHelper.filterStoreOrders(sampleOrders, "", StoreOrderStatusFilter.DELIVERED)
        assertEquals(listOf("o4", "o5"), delivered.map { it.id })

        val cancelledHalima = DocumentAndOrderFilterHelper.filterStoreOrders(sampleOrders, "halima", StoreOrderStatusFilter.CANCELLED)
        assertEquals(listOf("o6"), cancelledHalima.map { it.id })

        val byPhone = DocumentAndOrderFilterHelper.filterStoreOrders(sampleOrders, "0755111222", StoreOrderStatusFilter.ALL)
        assertEquals(listOf("o1"), byPhone.map { it.id })
    }

    @Test
    fun quotationAndRefundQueries_matchCaseInsensitivelyAndHandleBlank() {
        assertTrue(DocumentAndOrderFilterHelper.matchesQuotationQuery("QT-01", "Zainab", "   "))
        assertTrue(DocumentAndOrderFilterHelper.matchesQuotationQuery("QT-01", "Zainab", "zain"))
        assertFalse(DocumentAndOrderFilterHelper.matchesQuotationQuery("QT-01", "Zainab", "other"))

        assertTrue(DocumentAndOrderFilterHelper.matchesRefundQuery("INV-99", "Damaged item", "damaged"))
        assertFalse(DocumentAndOrderFilterHelper.matchesRefundQuery("INV-99", "Damaged item", "missing"))
    }

    @Test
    fun labels_provideNonBlankEnglishAndSwahiliStrings() {
        SaleDocumentStatusFilter.entries.forEach {
            assertTrue(it.label(false).isNotBlank())
            assertTrue(it.label(true).isNotBlank())
        }
        StoreOrderStatusFilter.entries.forEach {
            assertTrue(it.label(false).isNotBlank())
            assertTrue(it.label(true).isNotBlank())
        }
    }
}

package space.altavox.domain.inventory

import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import org.junit.Assert.*
import org.junit.Test

class DataIntegrityEngineTest {
    @Test fun detectsDuplicateActiveSkuAndBarcode() {
        val products = listOf(
            Product(id = "p1", sku = "ITEM-1", barcode = "123"),
            Product(id = "p2", sku = "item-1", barcode = "123")
        )
        val report = DataIntegrityEngine.inspect(products, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(2, report.issues.count { it.message.contains("SKU is duplicated") })
        assertEquals(2, report.issues.count { it.message.contains("barcode is duplicated") })
    }

    @Test fun ignoresArchivedIdentityCollisions() {
        val products = listOf(
            Product(id = "p1", sku = "ITEM-1", isActive = false),
            Product(id = "p2", sku = "item-1")
        )
        val report = DataIntegrityEngine.inspect(products, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        assertFalse(report.issues.any { it.message.contains("SKU is duplicated") })
    }

    @Test fun detectsNegativeProductAndSaleAmounts() {
        val products = listOf(Product(id = "p1", sellingPriceMinor = -1L))
        val sales = listOf(Sale(id = "s1", totalMinor = -10L))
        val report = DataIntegrityEngine.inspect(products, sales, emptyList(), emptyList(), emptyList(), emptyList())
        assertTrue(report.issues.any { it.entityId == "p1" && it.severity == "CRITICAL" })
        assertTrue(report.issues.any { it.entityId == "s1" && it.severity == "CRITICAL" })
    }

    @Test fun countsAllScannedEntities() {
        val report = DataIntegrityEngine.inspect(
            listOf(Product(id = "p1")), listOf(Sale(id = "s1")), emptyList(),
            emptyList(), emptyList(), emptyList()
        )
        assertEquals(1, report.productsScanned)
        assertEquals(1, report.salesScanned)
        assertEquals(0, report.journalsScanned)
    }
}

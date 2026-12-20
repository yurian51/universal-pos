package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Product

class SupplierOrderCatalogHelperTest {

    private val catalog = listOf(
        Product(id = "svc_1", name = "Photocopy A4", itemType = "SERVICE", unit = "Page", isActive = true),
        Product(id = "svc_2", name = "Lamination", itemType = "service", unit = "Sheet", isActive = true),
        Product(id = "prd_1", name = "Daftari Counter Book", sku = "DAF-001", barcode = "6201001", category = "Stationery", itemType = "PRODUCT", unit = "Pcs", isActive = true),
        Product(id = "prd_2", name = "A4 Copy Paper", sku = "PAP-500", barcode = "6201002", category = "Paper", itemType = "PRODUCT", unit = "Ream", isActive = true),
        Product(id = "prd_inactive", name = "Old Ink", itemType = "PRODUCT", unit = "Bottle", isActive = false)
    )

    @Test
    fun filterOrderableGoodsExcludesServicesAndInactiveItems() {
        val goods = SupplierOrderCatalogHelper.filterOrderableGoods(catalog)
        assertEquals(listOf("prd_1", "prd_2"), goods.map { it.id })
        assertEquals(2, SupplierOrderCatalogHelper.countExcludedServices(catalog))
    }

    @Test
    fun searchOrderableGoodsMatchesNameSkuBarcodeAndCategoryWithoutSurfacingServices() {
        assertEquals(listOf("prd_2"), SupplierOrderCatalogHelper.searchOrderableGoods(catalog, "PAP-500").map { it.id })
        assertEquals(listOf("prd_1"), SupplierOrderCatalogHelper.searchOrderableGoods(catalog, "6201001").map { it.id })
        assertEquals(listOf("prd_1"), SupplierOrderCatalogHelper.searchOrderableGoods(catalog, "stationery").map { it.id })
        assertTrue(SupplierOrderCatalogHelper.searchOrderableGoods(catalog, "Photocopy").isEmpty())
    }

    @Test
    fun hasExactMatchAndBuildCustomGoodDraftWorkProperly() {
        assertTrue(SupplierOrderCatalogHelper.hasExactMatch(catalog, "A4 Copy Paper"))
        assertFalse(SupplierOrderCatalogHelper.hasExactMatch(catalog, "Photocopy A4"))
        assertFalse(SupplierOrderCatalogHelper.hasExactMatch(catalog, "Biro Blue"))

        val draft = SupplierOrderCatalogHelper.buildCustomGoodDraft(
            name = "  Biro Blue Bic  ",
            unit = "  Box ",
            unitCostMinor = 12_000L,
            sellingPriceMinor = 15_000L,
            category = "Pens"
        )
        assertEquals("", draft.id)
        assertEquals("PRODUCT", draft.itemType)
        assertFalse(draft.isService)
        assertEquals("Biro Blue Bic", draft.name)
        assertEquals("Box", draft.unit)
        assertEquals(12_000L, draft.purchasePriceMinor)
        assertEquals(15_000L, draft.sellingPriceMinor)
        assertEquals("Pens", draft.category)
        assertTrue(draft.sku.startsWith("PO-"))
    }
}

package com.example.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReturnLineItemInventoryTest {
    @Test fun sellableProductReturnRestoresCogs() {
        val line = ReturnLineItem(
            productId = "product-1",
            name = "Exercise book",
            soldQty = 3L,
            returnedQty = 2L,
            unitPriceMinor = 1_000L,
            unitCostMinor = 600L,
            disposition = "SELLABLE",
            inventoryTracked = true
        )
        assertEquals(1_200L, line.lineCogsRestoreMinor)
    }

    @Test fun serviceReturnNeverRestoresInventoryCogs() {
        val line = ReturnLineItem(
            productId = "service_photocopy",
            name = "Photocopy",
            soldQty = 20L,
            returnedQty = 5L,
            unitPriceMinor = 100L,
            unitCostMinor = 30L,
            disposition = "SELLABLE",
            inventoryTracked = false
        )
        assertEquals(0L, line.lineCogsRestoreMinor)
    }
}

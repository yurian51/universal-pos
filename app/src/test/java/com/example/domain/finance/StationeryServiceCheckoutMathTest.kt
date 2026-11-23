package com.example.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class StationeryServiceCheckoutMathTest {
    @Test fun serviceLineContributesRevenueAndDirectCostWithoutInventoryTracking() {
        val serviceLine = CartItem(
            productId = "service_printing",
            name = "Colour printing",
            sku = "SRV-PRINT",
            unit = "PAGE",
            qty = 10L,
            availableStock = Long.MAX_VALUE,
            unitCostMinor = 60L,
            unitPriceMinor = 200L,
            taxRateBps = 0L,
            inventoryTracked = false
        )

        val totals = PosCalculator.calculateSaleTotals(listOf(serviceLine))

        assertFalse(serviceLine.inventoryTracked)
        assertEquals(2_000L, totals.subtotalMinor)
        assertEquals(600L, totals.costOfGoodsMinor)
        assertEquals(1_400L, PosCalculator.grossProfit(totals.totalMinor, totals.costOfGoodsMinor, 0L))
    }
}

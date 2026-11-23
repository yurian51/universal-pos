package com.example.domain.stationery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StationerySaleCalculatorTest {
    @Test fun calculatesMixedProductAndServiceBasket() {
        val result = StationerySaleCalculator.calculate(
            listOf(
                StationerySaleLine.Product("p1", "Exercise book", 3, 1_000, 650),
                StationerySaleLine.Service("s1", ServiceUnit.PAGE, "B&W printing", 10, 200, 60)
            ),
            discountTzs = 500
        )
        assertEquals(5_000L, result.subtotalTzs)
        assertEquals(500L, result.discountTzs)
        assertEquals(4_500L, result.totalTzs)
        assertEquals(2_550L, result.estimatedCostTzs)
        assertEquals(1_950L, result.estimatedGrossProfitTzs)
    }

    @Test fun permitsLossMakingServiceAndReportsNegativeProfit() {
        val result = StationerySaleCalculator.calculate(
            listOf(StationerySaleLine.Service("s1", ServiceUnit.PAGE, "Print", 1, 100, 150))
        )
        assertEquals(-50L, result.estimatedGrossProfitTzs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDiscountAboveSubtotal() {
        StationerySaleCalculator.calculate(
            listOf(StationerySaleLine.Product("p1", "Pen", 1, 500, 200)),
            discountTzs = 501
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroQuantity() {
        StationerySaleCalculator.calculate(
            listOf(StationerySaleLine.Product("p1", "Pen", 0, 500, 200))
        )
    }

    @Test fun lowStockUsesInclusiveReorderThreshold() {
        assertTrue(StationeryStockRules.isLowStock(5, 5))
        assertFalse(StationeryStockRules.isLowStock(6, 5))
    }

    @Test(expected = ArithmeticException::class)
    fun detectsMoneyOverflow() {
        StationerySaleCalculator.calculate(
            listOf(StationerySaleLine.Product("p1", "Bulk item", 2, Long.MAX_VALUE, 0))
        )
    }
}

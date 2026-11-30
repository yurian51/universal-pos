package space.altavox.domain.finance

import space.altavox.domain.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BulkPriceAdjustmentEngineTest {

    @Test
    fun increaseAdjustsSellingWholesaleAndConfiguredMrpInMinorUnits() {
        val updated = BulkPriceAdjustmentEngine.adjustProduct(
            Product(sellingPriceMinor = 10001L, wholesalePriceMinor = 8000L, mrpMinor = 12000L),
            10.0
        )
        assertEquals(11001L, updated.sellingPriceMinor)
        assertEquals(8800L, updated.wholesalePriceMinor)
        assertEquals(13200L, updated.mrpMinor)
    }

    @Test
    fun decreaseRoundsHalfUpAndLeavesUnsetMrpUnset() {
        val updated = BulkPriceAdjustmentEngine.adjustProduct(
            Product(sellingPriceMinor = 10005L, wholesalePriceMinor = 5000L, mrpMinor = 0L),
            -10.0
        )
        assertEquals(9005L, updated.sellingPriceMinor)
        assertEquals(4500L, updated.wholesalePriceMinor)
        assertEquals(0L, updated.mrpMinor)
    }

    @Test
    fun zeroChangePreservesPricesAndNegativeAmountsNeverRemainNegative() {
        assertEquals(1234L, BulkPriceAdjustmentEngine.adjustMinor(1234L, 0.0))
        assertEquals(0L, BulkPriceAdjustmentEngine.adjustMinor(-500L, 5.0))
    }

    @Test
    fun maximumAdjustmentSaturatesAtLongMaxValue() {
        assertEquals(Long.MAX_VALUE, BulkPriceAdjustmentEngine.adjustMinor(Long.MAX_VALUE, 500.0))
    }

    @Test
    fun rejectsInvalidPercentagesAndNonFiniteNumbers() {
        assertThrows(IllegalArgumentException::class.java) {
            BulkPriceAdjustmentEngine.adjustMinor(100L, -100.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            BulkPriceAdjustmentEngine.adjustMinor(100L, Double.NaN)
        }
    }
}

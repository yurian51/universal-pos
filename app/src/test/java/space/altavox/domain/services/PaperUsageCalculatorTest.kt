package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class PaperUsageCalculatorTest {
    @Test fun calculatesRemainingSheetsAndPartialReam() {
        val result = PaperUsageCalculator.calculate(PaperUsageSnapshot(
            openingSheets = 500L, sheetsConsumed = 125L
        ))
        assertEquals(375L, result.availableSheets)
        assertEquals(0L, result.fullReams)
        assertEquals(375L, result.looseSheets)
        assertFalse(result.isLowStock)
    }

    @Test fun marksLowStockAndExhaustion() {
        val low = PaperUsageCalculator.calculate(PaperUsageSnapshot(openingSheets = 500L, sheetsConsumed = 470L))
        assertTrue(low.isLowStock)
        val empty = PaperUsageCalculator.calculate(PaperUsageSnapshot(openingSheets = 500L, sheetsConsumed = 500L))
        assertTrue(empty.isExhausted)
    }

    @Test fun rejectsConsumptionBeyondStock() {
        assertThrows(IllegalArgumentException::class.java) {
            PaperUsageCalculator.calculate(PaperUsageSnapshot(openingSheets = 500L, sheetsConsumed = 501L))
        }
    }
}

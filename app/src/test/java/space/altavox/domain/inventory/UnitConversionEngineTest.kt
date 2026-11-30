package space.altavox.domain.inventory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class UnitConversionEngineTest {
    private val units = listOf(
        UnitDefinition("SHEET", "Sheet", 1, 1, isBaseUnit = true),
        UnitDefinition("REAM", "Ream", 500, 1),
        UnitDefinition("PACK", "Pack of 10", 10, 1),
        UnitDefinition("HALF_REAM", "Half ream", 250, 1)
    )

    @Test
    fun validatesBaseUnitAndUniqueCodes() {
        assertEquals(UnitConversionValidation.Valid, UnitConversionEngine.validate(units))
        assertTrue(UnitConversionEngine.validate(units + UnitDefinition("ream", "Duplicate", 500)).let {
            it is UnitConversionValidation.Invalid
        })
        assertTrue(UnitConversionEngine.validate(units.drop(1)).let {
            it is UnitConversionValidation.Invalid
        })
    }

    @Test
    fun convertsReamsAndPacksToStockBaseUnit() {
        assertEquals(500L, UnitConversionEngine.convertQuantity(1, "REAM", "SHEET", units))
        assertEquals(1000L, UnitConversionEngine.convertQuantity(2, "REAM", "SHEET", units))
        assertEquals(30L, UnitConversionEngine.convertQuantity(3, "PACK", "SHEET", units))
    }

    @Test
    fun convertsScaledFractionalQuantitiesWithoutFloatingPoint() {
        // 1.25 reams represented at 2 decimal places -> 625 sheets.
        assertEquals(62500L, UnitConversionEngine.convertQuantity(125, "REAM", "SHEET", units))
        // 2.5 packs -> 25 sheets.
        assertEquals(2500L, UnitConversionEngine.convertQuantity(250, "PACK", "SHEET", units))
    }

    @Test
    fun convertsBetweenAlternateUnitsAndRoundsHalfUp() {
        assertEquals(1L, UnitConversionEngine.convertQuantity(1, "HALF_REAM", "REAM", units))
        assertEquals(2L, UnitConversionEngine.convertQuantity(1, "REAM", "HALF_REAM", units))
        assertEquals(1L, UnitConversionEngine.convertQuantity(50, "PACK", "REAM", units))
    }

    @Test
    fun convertsUnitPricesInTheOppositeDirectionOfUnitSize() {
        assertEquals(60L, UnitConversionEngine.convertUnitPriceMinor(30000, "REAM", "SHEET", units))
        assertEquals(30000L, UnitConversionEngine.convertUnitPriceMinor(60, "SHEET", "REAM", units))
        assertEquals(600L, UnitConversionEngine.convertUnitPriceMinor(6000, "PACK", "SHEET", units))
    }

    @Test
    fun rejectsUnknownUnitsAndNegativePrices() {
        assertFails { UnitConversionEngine.convertQuantity(1, "BOX", "SHEET", units) }
        assertFails { UnitConversionEngine.convertUnitPriceMinor(-1, "SHEET", "REAM", units) }
    }

    @Test
    fun detectsInvalidRatiosAndMissingBaseUnit() {
        assertTrue(UnitConversionEngine.validate(listOf(
            UnitDefinition("PCS", "Pieces", 0, 1, isBaseUnit = true)
        )) is UnitConversionValidation.Invalid)
        assertTrue(UnitConversionEngine.validate(listOf(
            UnitDefinition("PCS", "Pieces", 1, 1)
        )) is UnitConversionValidation.Invalid)
    }

    @Test
    fun detectsOverflowInsteadOfWrappingInventoryQuantities() {
        assertFails {
            UnitConversionEngine.convertQuantity(Long.MAX_VALUE, "REAM", "SHEET", units)
        }
    }

    private fun assertFails(block: () -> Unit) {
        try {
            block()
            fail("Expected conversion to reject invalid input.")
        } catch (_: IllegalArgumentException) {
            // Expected validation failure.
        } catch (_: ArithmeticException) {
            // Expected exact-overflow failure.
        }
    }
}

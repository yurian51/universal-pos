package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PharmacyMedSyncAndScaleEnginesTest {
    @Test
    fun medSyncAlignsRefillsAndProvidesBilingualCounseling() {
        val plan = MedSyncEngine.buildSyncPlan(
            prescriptions = listOf(
                PrescriptionSchedule("rx1", "Amlodipine 5mg", daysRemaining = 12, cycleDays = 30),
                PrescriptionSchedule("rx2", "Metformin 500mg", daysRemaining = 30, cycleDays = 30)
            ),
            todayEpochDay = 20000L,
            targetSyncOffsetDays = 30
        )
        assertEquals(20030L, plan.targetSyncEpochDay)
        assertEquals(18, plan.items[0].shortFillDaysNeeded)
        assertEquals(0, plan.items[1].shortFillDaysNeeded)
        assertTrue(plan.counselingChecklistEn.isNotEmpty())
        assertTrue(plan.counselingChecklistSw.isNotEmpty())
        assertTrue(plan.disclaimer.contains("pharmacist", ignoreCase = true))
    }

    @Test
    fun scaleBarcodeParserValidatesGs1ChecksumAndMode() {
        val weightBase12 = "231234501250" // Prefix 23 (weight), PLU 12345, 1250g
        val weightCheck = ScaleBarcodeParser.computeCheckDigit(weightBase12)
        val parsedWeight = ScaleBarcodeParser.parse(weightBase12 + weightCheck)
        assertNotNull(parsedWeight)
        assertTrue(parsedWeight!!.checksumValid)
        assertEquals("12345", parsedWeight.pluCode)
        assertEquals(ScaleBarcodeMode.WEIGHT_GRAMS, parsedWeight.mode)
        assertEquals(1250L, parsedWeight.embeddedValue)

        val badCheck = (weightCheck + 1) % 10
        val invalid = ScaleBarcodeParser.parse(weightBase12 + badCheck)
        assertNotNull(invalid)
        assertFalse(invalid!!.checksumValid)

        val priceBase12 = "200099115000"
        val priceParsed = ScaleBarcodeParser.parse(priceBase12 + ScaleBarcodeParser.computeCheckDigit(priceBase12))
        assertEquals(ScaleBarcodeMode.PRICE_MINOR, priceParsed!!.mode)
        assertEquals(15000L, priceParsed.embeddedValue)

        assertNull(ScaleBarcodeParser.parse("6221000012345")) // Non-scale standard EAN-13
        assertNull(ScaleBarcodeParser.parse("12345"))
    }
}

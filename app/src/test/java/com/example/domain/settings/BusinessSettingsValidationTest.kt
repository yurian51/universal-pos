package com.example.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessSettingsValidationTest {
    @Test
    fun acceptsTaxRatesWithinSupportedRange() {
        assertEquals(0L, parseTaxRateBasisPoints("0").getOrThrow())
        assertEquals(1_800L, parseTaxRateBasisPoints("18").getOrThrow())
        assertEquals(1_825L, parseTaxRateBasisPoints("18.25").getOrThrow())
        assertEquals(5_000L, parseTaxRateBasisPoints("50.00").getOrThrow())
    }

    @Test
    fun rejectsBlankMalformedAndOverPrecisionTaxRates() {
        listOf("", "abc", "18,5", "1e2", "18.555", "..5").forEach { value ->
            assertFalse("Expected '$value' to be rejected", parseTaxRateBasisPoints(value).isSuccess)
        }
    }

    @Test
    fun rejectsTaxRatesOutsideSupportedRange() {
        assertTrue(parseTaxRateBasisPoints("-1").isFailure)
        assertTrue(parseTaxRateBasisPoints("50.01").isFailure)
        assertTrue(parseTaxRateBasisPoints("99").isFailure)
    }
    @Test
    fun acceptsKnownTimeZonesAndBlankDeviceDefault() {
        assertTrue(isSupportedTimeZoneId("Africa/Dar_es_Salaam"))
        assertTrue(isSupportedTimeZoneId("UTC"))
        assertTrue(isSupportedTimeZoneId(""))
    }

    @Test
    fun rejectsUnknownTimeZoneIds() {
        assertFalse(isSupportedTimeZoneId("Africa/Definitely_Not_A_Timezone"))
    }

}

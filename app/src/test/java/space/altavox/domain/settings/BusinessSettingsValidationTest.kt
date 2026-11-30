package space.altavox.domain.settings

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

    @Test
    fun parsesValidBusinessGuardrailValues() {
        assertEquals(1L, parseLongInRange("1", 1L, 90L).getOrThrow())
        assertEquals(90L, parseLongInRange("90", 1L, 90L).getOrThrow())
        assertEquals(0L, parseLongInRange("0", 0L, 80L).getOrThrow())
        assertEquals(Long.MAX_VALUE, parseLongInRange(Long.MAX_VALUE.toString(), 0L, Long.MAX_VALUE).getOrThrow())
    }

    @Test
    fun rejectsMalformedAndOutOfRangeBusinessGuardrails() {
        listOf("", "-1", "1.5", "abc", "99999999999999999999").forEach { value ->
            assertTrue(parseLongInRange(value, 0L, 90L).isFailure)
        }
        assertTrue(parseLongInRange("0", 1L, 90L).isFailure)
        assertTrue(parseLongInRange("91", 1L, 90L).isFailure)
    }

    @Test
    fun validatesThreeLetterCurrencyCodes() {
        assertTrue(isSupportedCurrencyCode("TZS"))
        assertTrue(isSupportedCurrencyCode("USD"))
        assertFalse(isSupportedCurrencyCode("TS"))
        assertFalse(isSupportedCurrencyCode("TZS1"))
        assertFalse(isSupportedCurrencyCode("t sh"))
    }

    @Test
    fun validatesDistinctRegionalSeparators() {
        assertTrue(isSupportedSeparatorPair(".", ","))
        assertTrue(isSupportedSeparatorPair(",", " "))
        assertTrue(isSupportedSeparatorPair(",", "'"))
        assertFalse(isSupportedSeparatorPair(".", "."))
        assertFalse(isSupportedSeparatorPair(",", ","))
        assertFalse(isSupportedSeparatorPair(".", ":"))
    }

}

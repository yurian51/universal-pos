package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNormalizerTest {
    @Test
    fun normalizesTanzanianLocalAndInternationalFormats() {
        assertEquals("255712345678", PhoneNormalizer.toE164Tz("0712345678"))
        assertEquals("255712345678", PhoneNormalizer.toE164Tz("+255 712-345-678"))
        assertEquals("255712345678", PhoneNormalizer.toE164Tz("255 (712) 345 678"))
    }

    @Test
    fun rejectsUnsupportedAndMalformedNumbers() {
        listOf("", "1234567890", "+254712345678", "07123", "+255+712345678", "07abc45678")
            .forEach { assertEquals(null, PhoneNormalizer.toE164Tz(it)) }
    }

    @Test
    fun issuesCouponsOnlyOnPositiveConfiguredMultiples() {
        assertFalse(RepeatVisitCouponPolicy.shouldIssue(0L, 5L))
        assertFalse(RepeatVisitCouponPolicy.shouldIssue(4L, 5L))
        assertTrue(RepeatVisitCouponPolicy.shouldIssue(5L, 5L))
        assertTrue(RepeatVisitCouponPolicy.shouldIssue(10L, 5L))
        assertFalse(RepeatVisitCouponPolicy.shouldIssue(5L, 0L))
        assertTrue(RepeatVisitCouponPolicy.canRedeem(usedAtPresent = false, expiresAtEpochMs = 101L, nowEpochMs = 100L))
        assertFalse(RepeatVisitCouponPolicy.canRedeem(usedAtPresent = true, expiresAtEpochMs = 101L, nowEpochMs = 100L))
        assertFalse(RepeatVisitCouponPolicy.canRedeem(usedAtPresent = false, expiresAtEpochMs = 100L, nowEpochMs = 100L))
    }
}

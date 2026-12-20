package space.altavox.domain.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.data.local.SmsRecordEntity

class SmsIntelligenceEngineTest {

    @Test
    fun detectsEnglishSwahiliAndMixedLanguagesAccurately() {
        assertEquals(
            DetectedMessageLanguage.SWAHILI,
            SmsIntelligenceEngine.detectLanguage("Habari ndugu Asha, asante kwa malipo yako leo. Risiti imepokelewa.")
        )
        assertEquals(
            DetectedMessageLanguage.ENGLISH,
            SmsIntelligenceEngine.detectLanguage("Hello dear customer, thank you for your payment today. Receipt confirmed.")
        )
        assertEquals(
            DetectedMessageLanguage.MIXED,
            SmsIntelligenceEngine.detectLanguage("Habari Asha, your invoice payment imepokelewa leo.")
        )
    }

    @Test
    fun suggestsCategoriesFromMessageContent() {
        assertEquals(SmsCategory.DEBT_REMINDER, SmsIntelligenceEngine.suggestCategory("Friendly reminder about your debt balance."))
        assertEquals(SmsCategory.INVOICE_OVERDUE, SmsIntelligenceEngine.suggestCategory("Ankara yako imepita muda, tafadhali lipa."))
        assertEquals(SmsCategory.PAYMENT_CONFIRMATION, SmsIntelligenceEngine.suggestCategory("Asante, malipo yako yamepokelewa."))
        assertEquals(SmsCategory.LOW_STOCK_ALERT, SmsIntelligenceEngine.suggestCategory("Low stock alert for A4 Paper"))
    }

    @Test
    fun blocksSensitiveTokensPasswordsAndLuhnCardNumbers() {
        val apiKeyReport = SmsIntelligenceEngine.analyze("Debug key sk_live_1234567890abcdef leaked")
        assertTrue(apiKeyReport.hasBlockingRisk)
        assertTrue(apiKeyReport.sensitiveFindings.any { it.code == "SECRET_TOKEN_LEAK" })

        val pwdReport = SmsIntelligenceEngine.analyze("Use password=MySecret123 to login")
        assertTrue(pwdReport.hasBlockingRisk)
        assertTrue(pwdReport.sensitiveFindings.any { it.code == "PASSWORD_OR_CVV_LEAK" })

        // Standard Luhn-valid test PAN (Visa test number)
        val panReport = SmsIntelligenceEngine.analyze("Card 4242 4242 4242 4242 charged")
        assertTrue(panReport.hasBlockingRisk)
        assertTrue(panReport.sensitiveFindings.any { it.code == "CARD_PAN_LEAK" })

        val safeReport = SmsIntelligenceEngine.analyze("Hello Asha, receipt #1001 paid TZS 15,000.")
        assertFalse(safeReport.hasBlockingRisk)
        assertTrue(safeReport.sensitiveFindings.isEmpty())
    }

    @Test
    fun detectsDuplicateMessageWithinCooldownWindowAndIgnoresFailedRecords() {
        val now = 10_000_000L
        val recentSent = SmsRecordEntity(
            localId = "rec-1",
            reference = "REF-100",
            businessId = "biz_1",
            branchId = "main",
            recipientPhone = "255712345678",
            messageBody = "Habari Asha, asante kwa malipo yako!",
            category = "PAYMENT_CONFIRMATION",
            status = "DELIVERED",
            createdEpochMs = now - 3L * 60_000L
        )
        val failedSent = recentSent.copy(localId = "rec-2", reference = "REF-101", status = "FAILED")

        val dupReport = SmsIntelligenceEngine.analyze(
            message = "  habari  asha, asante kwa malipo yako! ",
            normalizedPhone = "255712345678",
            recentRecords = listOf(recentSent),
            nowEpochMs = now
        )
        assertNotNull(dupReport.duplicateWarning)
        assertEquals("REF-100", dupReport.duplicateWarning?.matchingReference)
        assertEquals(3L, dupReport.duplicateWarning?.minutesAgo)

        val nonDupAfterFailure = SmsIntelligenceEngine.analyze(
            message = "Habari Asha, asante kwa malipo yako!",
            normalizedPhone = "255712345678",
            recentRecords = listOf(failedSent),
            nowEpochMs = now
        )
        assertNull(nonDupAfterFailure.duplicateWarning)
    }
}

package space.altavox.domain.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppAutoTriggerEngineTest {

    private fun saleInput(
        businessId: String = "biz_1",
        rawPhone: String = "0754123456",
        isReplay: Boolean = false,
        optedOut: Boolean = false,
        transactionalConsent: Boolean = true,
        preferredContactMethod: String = "WHATSAPP",
        customerTenantId: String = "biz_1"
    ) = WhatsAppTriggerInput(
        businessId = businessId,
        eventType = WhatsAppTriggerEventType.SALE_COMPLETED,
        sourceEntityId = "sale_100",
        rawPhone = rawPhone,
        customerId = "cust_1",
        customerTenantId = customerTenantId,
        customerName = "Amina\nJuma",
        businessName = "Altavox Shop",
        referenceNumber = "INV-100",
        currency = "TZS",
        amountFormatted = "25,000",
        balanceFormatted = "0",
        isSwahili = true,
        preferredLanguage = "sw",
        isReplay = isReplay,
        customerOptedOut = optedOut,
        transactionalConsent = transactionalConsent,
        preferredContactMethod = preferredContactMethod
    )

    @Test
    fun saleTrigger_allowsConsentedNonSuppressedAndSanitizesParams() {
        val decision = WhatsAppAutoTriggerEngine.evaluateTrigger(
            input = saleInput(),
            suppressionEntries = emptyList(),
            seenIdempotencyKeys = emptySet()
        )
        assertTrue(decision.allowed)
        assertEquals("pos_receipt_tz_v1", decision.templateName)
        assertEquals("sw", decision.languageCode)
        assertEquals("255754123456", decision.recipientNormalized)
        assertEquals("Amina Juma", decision.bodyParameters[1])
    }

    @Test
    fun trigger_blocksOptOutNoConsentSuppressionReplayDuplicateAndCrossTenant() {
        assertEquals(
            "SKIPPED_OPT_OUT",
            WhatsAppAutoTriggerEngine.evaluateTrigger(saleInput(optedOut = true), emptyList(), emptySet()).skipReason
        )
        assertEquals(
            "SKIPPED_NO_CONSENT",
            WhatsAppAutoTriggerEngine.evaluateTrigger(saleInput(transactionalConsent = false), emptyList(), emptySet()).skipReason
        )
        assertEquals(
            "SKIPPED_REPLAY",
            WhatsAppAutoTriggerEngine.evaluateTrigger(saleInput(isReplay = true), emptyList(), emptySet()).skipReason
        )
        assertEquals(
            "CROSS_TENANT_CUSTOMER_BLOCKED",
            WhatsAppAutoTriggerEngine.evaluateTrigger(saleInput(customerTenantId = "biz_other"), emptyList(), emptySet()).skipReason
        )
        assertEquals(
            "SKIPPED_DUPLICATE",
            WhatsAppAutoTriggerEngine.evaluateTrigger(saleInput(), emptyList(), setOf("biz_1:SALE_COMPLETED:sale_100")).skipReason
        )

        val suppressed = listOf(
            WhatsAppSuppressionEntry("biz_1", "255754123456", WhatsAppSuppressionReason.CUSTOMER_OPT_OUT, 1000L)
        )
        val blocked = WhatsAppAutoTriggerEngine.evaluateTrigger(saleInput(), suppressed, emptySet())
        assertFalse(blocked.allowed)
        assertEquals("SKIPPED_SUPPRESSED:CUSTOMER_OPT_OUT", blocked.skipReason)

        // Suppression list is strictly tenant-scoped
        val otherTenantAllowed = WhatsAppAutoTriggerEngine.evaluateTrigger(
            saleInput(businessId = "biz_2", customerTenantId = "biz_2"),
            suppressed,
            emptySet()
        )
        assertTrue(otherTenantAllowed.allowed)
    }

    @Test
    fun paymentReceiptAndDebtReminder_enforceVerificationAndChannelPreferences() {
        val unverifiedPay = saleInput().copy(
            eventType = WhatsAppTriggerEventType.PAYMENT_RECEIPT,
            sourceEntityId = "pay_1",
            verifiedPaymentPosted = false
        )
        assertEquals(
            "PAYMENT_NOT_VERIFIED",
            WhatsAppAutoTriggerEngine.evaluateTrigger(unverifiedPay, emptyList(), emptySet()).skipReason
        )

        val partialPay = unverifiedPay.copy(
            eventType = WhatsAppTriggerEventType.PARTIAL_PAYMENT_RECEIPT,
            verifiedPaymentPosted = true,
            balanceFormatted = "10,000"
        )
        val payOk = WhatsAppAutoTriggerEngine.evaluateTrigger(partialPay, emptyList(), emptySet())
        assertTrue(payOk.allowed)
        assertEquals("payment_confirmation_tz_v1", payOk.templateName)
        assertEquals("TZS 10,000", payOk.bodyParameters[4])

        val callOnly = saleInput(preferredContactMethod = "CALL").copy(
            eventType = WhatsAppTriggerEventType.DEBT_REMINDER,
            sourceEntityId = "rem_1"
        )
        assertEquals(
            "SKIPPED_CHANNEL_PREFERENCE:CALL",
            WhatsAppAutoTriggerEngine.evaluateTrigger(callOnly, emptyList(), emptySet()).skipReason
        )

        val debtOk = callOnly.copy(preferredContactMethod = "WHATSAPP", dueDateIso = "2026-12-30")
        val debtDecision = WhatsAppAutoTriggerEngine.evaluateTrigger(debtOk, emptyList(), emptySet())
        assertTrue(debtDecision.allowed)
        assertEquals("debt_reminder_tz_v1", debtDecision.templateName)
        assertEquals("2026-12-30", debtDecision.bodyParameters[3])
    }
}

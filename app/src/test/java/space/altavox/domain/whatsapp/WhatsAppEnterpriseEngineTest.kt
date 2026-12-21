package space.altavox.domain.whatsapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhatsAppEnterpriseEngineTest {

    @Test
    fun routing_prioritizesTenantOwnedThenPlatformWithCredits() {
        val tenant = WhatsAppTenantAccountConfig(
            tenantId = "biz_1",
            enabled = true,
            tokenHealthy = true,
            revoked = false,
            phoneNumberId = "12345678901",
            routingPolicy = WhatsAppRoutingPolicy.TENANT_FIRST,
            platformAuthorized = true,
            creditBalanceMinor = 100L
        )
        assertEquals(
            WhatsAppConnectionMode.TENANT_OWNED,
            WhatsAppEnterpriseEngine.resolveChannelRoute(tenant, platformAvailable = true, estimatedChargeMinor = 23L).mode
        )
        val fallback = WhatsAppEnterpriseEngine.resolveChannelRoute(tenant.copy(revoked = true), platformAvailable = true, estimatedChargeMinor = 23L)
        assertTrue(fallback.allowed)
        assertEquals(WhatsAppConnectionMode.PLATFORM_OWNED, fallback.mode)

        val noCredits = WhatsAppEnterpriseEngine.resolveChannelRoute(tenant.copy(enabled = false, creditBalanceMinor = 5L), platformAvailable = true, estimatedChargeMinor = 23L)
        assertFalse(noCredits.allowed)
        assertEquals("INSUFFICIENT_CREDITS", noCredits.reason)
    }

    @Test
    fun templatesAndConsent_enforceApprovalOptInAndTenantIsolation() {
        val draftTpl = WhatsAppTemplateSpec("pos_receipt_tz_v1", "sw", WhatsAppTemplateCategory.UTILITY, WhatsAppTemplateStatus.PENDING, bodyText = "Hi {{1}}")
        assertTrue(WhatsAppEnterpriseEngine.validateTemplateForSend(draftTpl, mapOf("1" to "Amina")).isFailure)

        val approvedTpl = draftTpl.copy(status = WhatsAppTemplateStatus.APPROVED, footerText = "Asante")
        assertEquals("Hi Amina\n\nAsante", WhatsAppEnterpriseEngine.validateTemplateForSend(approvedTpl, mapOf("1" to "Amina")).getOrThrow())
        assertTrue(WhatsAppEnterpriseEngine.validateTemplateForSend(approvedTpl, emptyMap()).isFailure)

        val consent = WhatsAppCustomerConsent("c1", "biz_a", "255754123456", whatsappEnabled = true, transactionalConsent = true, marketingConsent = false, optedOut = false)
        assertTrue(WhatsAppEnterpriseEngine.canDispatchToCustomer("biz_a", consent, WhatsAppTemplateCategory.UTILITY).isSuccess)
        assertTrue(WhatsAppEnterpriseEngine.canDispatchToCustomer("biz_a", consent, WhatsAppTemplateCategory.MARKETING).isFailure)
        assertTrue(WhatsAppEnterpriseEngine.canDispatchToCustomer("biz_other", consent, WhatsAppTemplateCategory.UTILITY).isFailure)
    }

    @Test
    fun walletBilling_preventsDoubleDeductionAndTracksSpread() {
        val seen = mutableSetOf<String>()
        val rule = WhatsAppPricingRule(WhatsAppTemplateCategory.UTILITY, providerCostMinor = 17L, tenantSellingPriceMinor = 23L)
        val first = WhatsAppEnterpriseEngine.deductWalletIdempotently("biz_a", 100L, "msg_1", seen, rule, unitCount = 2)
        assertTrue(first.applied)
        assertEquals(54L, first.ledgerEntry!!.balanceAfterMinor)
        assertEquals(12L, first.grossMarginMinor)

        val dup = WhatsAppEnterpriseEngine.deductWalletIdempotently("biz_a", 54L, "msg_1", seen, rule, unitCount = 2)
        assertFalse(dup.applied)
        assertTrue(dup.duplicateSkipped)

        val low = WhatsAppEnterpriseEngine.deductWalletIdempotently("biz_a", 10L, "msg_2", seen, rule, unitCount = 1)
        assertFalse(low.applied)
        assertEquals("INSUFFICIENT_CREDITS", low.errorReason)
    }

    @Test
    fun campaignValidation_lifecycleAndHybridDebtReminder() {
        val consent = WhatsAppCustomerConsent("c1", "biz_a", "255754123456", true, true, true, false)
        val check = WhatsAppEnterpriseEngine.validateCampaignRecipients(
            tenantId = "biz_a",
            rawPhones = listOf("0754123456", "+255754123456", "0688000000", "bad"),
            consentsByPhone = mapOf("255754123456" to consent),
            category = WhatsAppTemplateCategory.MARKETING,
            pricing = WhatsAppPricingRule(WhatsAppTemplateCategory.MARKETING, 17L, 25L)
        )
        assertEquals(1, check.validUniqueRecipients.size)
        assertEquals(1, check.duplicateCount)
        assertEquals(1, check.invalidPhoneCount)
        assertEquals(1, check.blockedNoConsentCount)
        assertEquals(25L, check.estimatedCostMinor)

        assertTrue(WhatsAppEnterpriseEngine.canAdvanceLifecycle(WhatsAppMessageLifecycle.SENT, WhatsAppMessageLifecycle.DELIVERED))
        assertFalse(WhatsAppEnterpriseEngine.canAdvanceLifecycle(WhatsAppMessageLifecycle.READ, WhatsAppMessageLifecycle.SENT))

        val reminder = WhatsAppEnterpriseEngine.formatCombinedDebtReminder(
            customerName = "Juma",
            businessName = "Altavox",
            invoiceBalances = listOf("INV-1" to "100", "INV-2" to "200", "INV-3" to "300", "INV-4" to "400", "INV-5" to "500"),
            totalFormatted = "1,500",
            language = "hybrid",
            supportFooter = "Support: 0700"
        )
        assertTrue(reminder.contains("Habari / Dear Juma"))
        assertTrue(reminder.contains("+2 more / nyinginezo"))
        assertTrue(reminder.contains("Support: 0700"))
    }
}

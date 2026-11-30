package space.altavox.automation

import space.altavox.domain.automation.AutomationRateLimiter
import space.altavox.domain.automation.AutomationSecurity
import space.altavox.domain.automation.MultiCountryAutomationEngine
import space.altavox.domain.automation.WebhookSignatureVerifier
import space.altavox.domain.finance.CallbackVerificationOutcome
import space.altavox.domain.finance.PaymentCallbackEnvelope
import space.altavox.domain.finance.PaymentProviderConfig
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.finance.PaymentTransactionStatus
import space.altavox.domain.finance.PaymentWebhookVerificationEngine
import space.altavox.domain.i18n.GlobalLocalizationEngine
import space.altavox.domain.i18n.LocalizationGovernancePolicy
import space.altavox.domain.i18n.TranslationTask
import space.altavox.domain.i18n.TranslationTaskStatus
import space.altavox.domain.model.PosLocalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class N8nAutomationTestSuite {

    @Before
    fun resetStatics() {
        WebhookSignatureVerifier.clearNoncesForTest()
        PaymentWebhookVerificationEngine.resetProcessedForTest()
    }

    @Test
    fun `tls enforcement blocks insecure remote http and allows localhost opt-in`() {
        val rejected = AutomationSecurity.validateEndpointUrl("http://n8n.merchant.example", allowInsecureLocalHttp = false)
        assertTrue(rejected.isFailure)

        val rejectedLocalWithoutFlag = AutomationSecurity.validateEndpointUrl("http://localhost:5678", allowInsecureLocalHttp = false)
        assertTrue(rejectedLocalWithoutFlag.isFailure)

        val allowedLocalWithFlag = AutomationSecurity.validateEndpointUrl("http://localhost:5678/", allowInsecureLocalHttp = true)
        assertTrue(allowedLocalWithFlag.isSuccess)
        assertEquals("http://localhost:5678", allowedLocalWithFlag.getOrNull())

        val allowedHttps = AutomationSecurity.validateEndpointUrl("https://n8n.altavox.example/", allowInsecureLocalHttp = false)
        assertTrue(allowedHttps.isSuccess)
        assertEquals("https://n8n.altavox.example", allowedHttps.getOrNull())
    }

    @Test
    fun `payload redaction strips credentials card data and masks pii`() {
        val redacted = AutomationSecurity.redactPayload(
            mapOf(
                "apiKey" to "n8n_live_secret_999",
                "cvv" to "442",
                "cardNumber" to "4111111111111111",
                "pin" to "1234",
                "phone" to "+255712345678",
                "email" to "cashier@altavox.example",
                "receiptNumber" to "RCP-1001"
            )
        )
        assertEquals("[REDACTED]", redacted["apiKey"])
        assertEquals("[REDACTED]", redacted["cvv"])
        assertEquals("[REDACTED]", redacted["cardNumber"])
        assertEquals("[REDACTED]", redacted["pin"])
        assertFalse(redacted["phone"].orEmpty().contains("7123456"))
        assertFalse(redacted["email"].orEmpty().contains("cashier"))
        assertEquals("RCP-1001", redacted["receiptNumber"])
    }

    @Test
    fun `hmac webhook signature verifies authentic requests and blocks tampered expired and replayed calls`() {
        val secret = "whsec_altavox_super_secret_key"
        val nowMs = 1_750_000_000_000L
        val tsSec = nowMs / 1000L
        val nonce = "nonce_abcd1234"
        val body = """{"eventId":"evt_1","totalMinor":45000}"""
        val sig = WebhookSignatureVerifier.signPayload(secret, tsSec, nonce, body)

        val valid = WebhookSignatureVerifier.verifySignedRequest(
            secret = secret,
            signatureHeader = sig,
            timestampHeader = tsSec.toString(),
            nonceHeader = nonce,
            body = body,
            nowEpochMs = nowMs + 5_000L
        )
        assertTrue(valid.isSuccess)

        // Replay with exact same nonce & timestamp must fail
        val replay = WebhookSignatureVerifier.verifySignedRequest(
            secret = secret,
            signatureHeader = sig,
            timestampHeader = tsSec.toString(),
            nonceHeader = nonce,
            body = body,
            nowEpochMs = nowMs + 6_000L
        )
        assertTrue(replay.isFailure)

        // Tampered body must fail
        val tampered = WebhookSignatureVerifier.verifySignedRequest(
            secret = secret,
            signatureHeader = sig,
            timestampHeader = tsSec.toString(),
            nonceHeader = "nonce_fresh_99",
            body = """{"eventId":"evt_1","totalMinor":1}""",
            nowEpochMs = nowMs + 6_000L
        )
        assertTrue(tampered.isFailure)

        // Expired timestamp (>300s skew) must fail
        val expiredSig = WebhookSignatureVerifier.signPayload(secret, tsSec - 600L, "nonce_old_9999", body)
        val expired = WebhookSignatureVerifier.verifySignedRequest(
            secret = secret,
            signatureHeader = expiredSig,
            timestampHeader = (tsSec - 600L).toString(),
            nonceHeader = "nonce_old_9999",
            body = body,
            nowEpochMs = nowMs
        )
        assertTrue(expired.isFailure)
    }

    @Test
    fun `rate limiter enforces per-tenant burst cap without affecting other tenants`() {
        val limiter = AutomationRateLimiter(maxRequestsPerWindow = 3, windowMs = 60_000L)
        assertTrue(limiter.tryAcquire("org_1", 10_000L))
        assertTrue(limiter.tryAcquire("org_1", 10_100L))
        assertTrue(limiter.tryAcquire("org_1", 10_200L))
        assertFalse(limiter.tryAcquire("org_1", 10_300L))

        // Different tenant still has quota
        assertTrue(limiter.tryAcquire("org_2", 10_300L))

        // Window expiration restores quota
        assertTrue(limiter.tryAcquire("org_1", 71_000L))
    }

    @Test
    fun `unverified and unconfirmed payment callbacks never confirm payment across all six providers`() {
        val secret = "pay_secret_key_001"
        val nowMs = 1_750_000_000_000L
        val tsSec = nowMs / 1000L

        PaymentProviderType.entries.forEachIndexed { idx, provider ->
            val cfg = PaymentProviderConfig(
                provider = provider,
                organizationId = "org_tz",
                environment = "PRODUCTION",
                endpointBaseUrl = "https://gateway.example",
                merchantShortCode = "400$idx",
                hasEncryptedCredentials = true,
                isEnabled = true
            )
            val body = """{"provider":"${provider.name}","amount":25000}"""
            val nonce1 = "nonce_unconf_${provider.name}_$idx"
            val sig1 = WebhookSignatureVerifier.signPayload(secret, tsSec, nonce1, body)

            // 1. Unsigned / tampered signature rejected
            val badSig = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
                config = cfg,
                webhookSecret = secret,
                envelope = PaymentCallbackEnvelope(
                    provider = provider,
                    organizationId = "org_tz",
                    paymentId = "pay_$idx",
                    providerTxId = "tx_$idx",
                    idempotencyKey = "idem_$idx",
                    amountMinor = 25000L,
                    expectedAmountMinor = 25000L,
                    currency = "TZS",
                    rawStatus = "SUCCESS",
                    signatureHeader = "sha256=deadbeef",
                    timestampHeader = tsSec.toString(),
                    nonceHeader = "nonce_bad_$idx",
                    rawBody = body,
                    statusQueryConfirmed = true
                ),
                nowEpochMs = nowMs
            )
            assertTrue(badSig is CallbackVerificationOutcome.RejectedUnverified)
            assertEquals(PaymentTransactionStatus.PENDING, (badSig as CallbackVerificationOutcome.RejectedUnverified).resultingTxStatus)

            // 2. Signed callback WITHOUT authoritative status query stays PROCESSING (never SUCCESS)
            val unconfirmed = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
                config = cfg,
                webhookSecret = secret,
                envelope = PaymentCallbackEnvelope(
                    provider = provider,
                    organizationId = "org_tz",
                    paymentId = "pay_$idx",
                    providerTxId = "tx_$idx",
                    idempotencyKey = "idem_$idx",
                    amountMinor = 25000L,
                    expectedAmountMinor = 25000L,
                    currency = "TZS",
                    rawStatus = "SUCCESS",
                    signatureHeader = sig1,
                    timestampHeader = tsSec.toString(),
                    nonceHeader = nonce1,
                    rawBody = body,
                    statusQueryConfirmed = false
                ),
                nowEpochMs = nowMs
            )
            assertTrue(unconfirmed is CallbackVerificationOutcome.RejectedUnverified)
            assertEquals(PaymentTransactionStatus.PROCESSING, (unconfirmed as CallbackVerificationOutcome.RejectedUnverified).resultingTxStatus)

            // 3. Valid signed + statusQueryConfirmed + matching amount confirms SUCCESS
            val nonce2 = "nonce_ok_${provider.name}_$idx"
            val sig2 = WebhookSignatureVerifier.signPayload(secret, tsSec, nonce2, body)
            val confirmed = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
                config = cfg,
                webhookSecret = secret,
                envelope = PaymentCallbackEnvelope(
                    provider = provider,
                    organizationId = "org_tz",
                    paymentId = "pay_$idx",
                    providerTxId = "tx_$idx",
                    idempotencyKey = "idem_$idx",
                    amountMinor = 25000L,
                    expectedAmountMinor = 25000L,
                    currency = "TZS",
                    rawStatus = "SUCCESS",
                    signatureHeader = sig2,
                    timestampHeader = tsSec.toString(),
                    nonceHeader = nonce2,
                    rawBody = body,
                    statusQueryConfirmed = true
                ),
                nowEpochMs = nowMs
            )
            assertTrue(confirmed is CallbackVerificationOutcome.VerifiedSuccess)

            // 4. Duplicate callback with fresh transport nonce is ignored idempotently
            val nonce3 = "nonce_dup_${provider.name}_$idx"
            val sig3 = WebhookSignatureVerifier.signPayload(secret, tsSec, nonce3, body)
            val dup = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
                config = cfg,
                webhookSecret = secret,
                envelope = PaymentCallbackEnvelope(
                    provider = provider,
                    organizationId = "org_tz",
                    paymentId = "pay_$idx",
                    providerTxId = "tx_$idx",
                    idempotencyKey = "idem_$idx",
                    amountMinor = 25000L,
                    expectedAmountMinor = 25000L,
                    currency = "TZS",
                    rawStatus = "SUCCESS",
                    signatureHeader = sig3,
                    timestampHeader = tsSec.toString(),
                    nonceHeader = nonce3,
                    rawBody = body,
                    statusQueryConfirmed = true
                ),
                nowEpochMs = nowMs
            )
            assertTrue(dup is CallbackVerificationOutcome.DuplicateIgnored)
        }
    }

    @Test
    fun `payment callback amount mismatch or failed provider status marks failed`() {
        val secret = "pay_secret_key_002"
        val nowMs = 1_750_000_000_000L
        val tsSec = nowMs / 1000L
        val cfg = PaymentProviderConfig(
            provider = PaymentProviderType.MPESA_DARAJA,
            organizationId = "org_ke",
            hasEncryptedCredentials = true,
            isEnabled = true
        )
        val body = """{"amount":500}"""
        val nonce = "nonce_amt_mismatch"
        val sig = WebhookSignatureVerifier.signPayload(secret, tsSec, nonce, body)
        val mismatch = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
            config = cfg,
            webhookSecret = secret,
            envelope = PaymentCallbackEnvelope(
                provider = PaymentProviderType.MPESA_DARAJA,
                organizationId = "org_ke",
                paymentId = "pay_m1",
                providerTxId = "MP123",
                idempotencyKey = "idem_m1",
                amountMinor = 500L,
                expectedAmountMinor = 5000L,
                currency = "KES",
                rawStatus = "SUCCESS",
                signatureHeader = sig,
                timestampHeader = tsSec.toString(),
                nonceHeader = nonce,
                rawBody = body,
                statusQueryConfirmed = true
            ),
            nowEpochMs = nowMs
        )
        assertTrue(mismatch is CallbackVerificationOutcome.RejectedUnverified)
        assertEquals(PaymentTransactionStatus.FAILED, (mismatch as CallbackVerificationOutcome.RejectedUnverified).resultingTxStatus)
    }

    @Test
    fun `localization engine detects missing keys invalid placeholders and enforces ai review gate`() {
        val partialEntries = mapOf(
            "nav.dashboard" to "Tableau de bord",
            "pos.total_items_notice" to "Articles scannés" // Missing {count} and {branch}
        )
        val gap = GlobalLocalizationEngine.detectGaps("org_1", "fr", partialEntries)
        assertTrue(gap.missingKeys.contains("nav.pos"))
        assertTrue(gap.invalidPlaceholderKeys.contains("pos.total_items_notice"))
        assertTrue(gap.completionPct < 10.0)

        val aiBlockedTask = TranslationTask(
            organizationId = "org_1",
            targetLocale = "fr",
            key = "nav.pos",
            componentName = "PosScaffold",
            sourceTextEn = "POS",
            proposedText = "Point de vente",
            status = TranslationTaskStatus.AI_SUGGESTED,
            aiGenerated = true
        )
        assertTrue(
            GlobalLocalizationEngine.canPublishTask(
                aiBlockedTask,
                LocalizationGovernancePolicy("org_1", allowAiAutoPublish = false)
            ).isFailure
        )
        assertTrue(
            GlobalLocalizationEngine.canPublishTask(
                aiBlockedTask.copy(status = TranslationTaskStatus.APPROVED),
                LocalizationGovernancePolicy("org_1", allowAiAutoPublish = false)
            ).isSuccess
        )

        val hash1 = GlobalLocalizationEngine.computePackChecksum(mapOf("a" to "1", "b" to "2"))
        val hash2 = GlobalLocalizationEngine.computePackChecksum(mapOf("b" to "2", "a" to "1"))
        val hash3 = GlobalLocalizationEngine.computePackChecksum(mapOf("a" to "1", "b" to "3"))
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, hash3)

        PosLocalization.registerApprovedPack("fr", mapOf("nav.dashboard" to "Tableau POS Fr"))
        assertEquals("Tableau POS Fr", PosLocalization.forLanguage("fr").dashboard)
    }

    @Test
    fun `multi country profiles provide distinct tax currency timezone and fiscal integration`() {
        val tz = MultiCountryAutomationEngine.profileFor("TZ")
        val ke = MultiCountryAutomationEngine.profileFor("KE")
        val ae = MultiCountryAutomationEngine.profileFor("AE")
        val us = MultiCountryAutomationEngine.profileFor("US")

        assertEquals("TZS", tz.currencyCode)
        assertEquals(1800L, tz.standardVatBps)
        assertEquals("KES", ke.currencyCode)
        assertEquals(1600L, ke.standardVatBps)
        assertEquals("AED", ae.currencyCode)
        assertEquals(500L, ae.standardVatBps)
        assertEquals("USD", us.currencyCode)
        assertFalse(us.taxInclusiveDefault)
    }
}

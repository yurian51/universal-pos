package space.altavox.security

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.analyst.CsvAndGcsLoader
import space.altavox.domain.automation.WebhookSignatureVerifier
import space.altavox.domain.finance.CallbackVerificationOutcome
import space.altavox.domain.finance.PaymentCallbackDedupRecord
import space.altavox.domain.finance.PaymentCallbackEnvelope
import space.altavox.domain.finance.PaymentCallbackIdempotencyStore
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.domain.finance.PaymentProviderConfig
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.finance.PaymentWebhookVerificationEngine
import space.altavox.domain.telemetry.AnalyticsEventType
import space.altavox.domain.telemetry.DiagnosticRedactor
import space.altavox.domain.telemetry.PrivacySafeAnalyticsTracker
import space.altavox.ui.export.ReceiptAndExportHelper
import java.util.concurrent.ConcurrentHashMap

class SecurityHardeningVerificationTest {

    @After
    fun tearDown() {
        WebhookSignatureVerifier.clearNoncesForTest()
        PaymentWebhookVerificationEngine.resetProcessedForTest()
        PaymentGatewayRegistry.bindPersistentStore(null)
        PrivacySafeAnalyticsTracker.clear()
    }

    @Test
    fun csvFormulaNeutralization_blocksFormulaTriggersWhilePreservingNegativeNumbers() {
        val payloads = listOf(
            "=CMD|' /C calc'!A0",
            "+1+1",
            "-2+3",
            "@SUM(1+1)",
            "\t=HYPERLINK(\"https://evil.example\")",
            "\r=1+1",
            "  =1+1"
        )
        payloads.forEach { payload ->
            val sanitizedAnalyst = CsvAndGcsLoader.sanitizeCsvCell(payload)
            assertTrue("Expected sanitized formula prefix for '$payload', got '$sanitizedAnalyst'", sanitizedAnalyst.startsWith("'") || sanitizedAnalyst.startsWith("\"'"))

            val sanitizedExport = ReceiptAndExportHelper.csvCell(payload)
            assertTrue("Expected quoted safe cell for '$payload', got '$sanitizedExport'", sanitizedExport.startsWith("\"'"))
        }

        // Plain negative decimals remain unquoted numeric values
        assertEquals("-42.50", CsvAndGcsLoader.sanitizeCsvCell("-42.50"))
        assertEquals("\"-42.50\"", ReceiptAndExportHelper.csvCell("-42.50"))
    }

    @Test
    fun escapeHtml_neutralizesQuotesApostrophesAndTags() {
        val escaped = ReceiptAndExportHelper.escapeHtml("<script>alert(\"xss\" & '1')</script>")
        assertEquals("&lt;script&gt;alert(&quot;xss&quot; &amp; &#39;1&#39;)&lt;/script&gt;", escaped)
    }

    @Test
    fun paymentCallbackIdempotency_persistsAcrossSimulatedRestartAndScopesByOrganization() {
        // Backing store simulates SQLite table with UNIQUE (organizationId, provider, providerTxId, idempotencyKey)
        val backingRows = ConcurrentHashMap<String, PaymentCallbackDedupRecord>()

        class SimulatedRestartStore : PaymentCallbackIdempotencyStore {
            override fun tryAcquire(record: PaymentCallbackDedupRecord): Boolean {
                val uniqueConstraintKey = "${record.organizationId}|${record.provider}|${record.providerTxId}|${record.idempotencyKey}"
                return backingRows.putIfAbsent(uniqueConstraintKey, record) == null
            }
        }

        val secret = "whsec_live_test_secret_123456"
        val nowMs = 1_700_000_000_000L
        val tsSec = nowMs / 1000L
        val rawBody = """{"txId":"TX-9001","amount":50000}"""

        val storeBeforeRestart = SimulatedRestartStore()
        val sig1 = WebhookSignatureVerifier.signPayload(secret, tsSec, "nonce_alpha_001", rawBody)
        val cfgOrgA = PaymentProviderConfig(
            provider = PaymentProviderType.MPESA_DARAJA,
            organizationId = "org_a",
            hasEncryptedCredentials = true,
            isEnabled = true
        )
        val envelopeOrgA = PaymentCallbackEnvelope(
            provider = PaymentProviderType.MPESA_DARAJA,
            organizationId = "org_a",
            paymentId = "pay_1",
            providerTxId = "TX-9001",
            idempotencyKey = "idem_1",
            amountMinor = 50_000L,
            expectedAmountMinor = 50_000L,
            currency = "TZS",
            rawStatus = "CONFIRMED",
            signatureHeader = sig1,
            timestampHeader = tsSec.toString(),
            nonceHeader = "nonce_alpha_001",
            rawBody = rawBody,
            statusQueryConfirmed = true
        )

        val firstOutcome = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
            config = cfgOrgA,
            webhookSecret = secret,
            envelope = envelopeOrgA,
            nowEpochMs = nowMs,
            idempotencyStore = storeBeforeRestart
        )
        assertTrue(firstOutcome is CallbackVerificationOutcome.VerifiedSuccess)

        // Simulate app process restart: fresh store wrapper reading same backingRows + fresh nonce cache
        WebhookSignatureVerifier.clearNoncesForTest()
        val storeAfterRestart = SimulatedRestartStore()
        val sigReplay = WebhookSignatureVerifier.signPayload(secret, tsSec, "nonce_alpha_002", rawBody)
        val replayOutcome = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
            config = cfgOrgA,
            webhookSecret = secret,
            envelope = envelopeOrgA.copy(signatureHeader = sigReplay, nonceHeader = "nonce_alpha_002"),
            nowEpochMs = nowMs + 1000L,
            idempotencyStore = storeAfterRestart
        )
        assertTrue("Replay after restart must be ignored idempotently", replayOutcome is CallbackVerificationOutcome.DuplicateIgnored)

        // Different tenant with same providerTxId / idempotencyKey must remain isolated and succeed
        val cfgOrgB = cfgOrgA.copy(organizationId = "org_b")
        val sigOrgB = WebhookSignatureVerifier.signPayload(secret, tsSec, "nonce_alpha_003", rawBody)
        val orgBOutcome = PaymentWebhookVerificationEngine.verifyAndProcessCallback(
            config = cfgOrgB,
            webhookSecret = secret,
            envelope = envelopeOrgA.copy(
                organizationId = "org_b",
                signatureHeader = sigOrgB,
                nonceHeader = "nonce_alpha_003"
            ),
            nowEpochMs = nowMs + 2000L,
            idempotencyStore = storeAfterRestart
        )
        assertTrue("Distinct organization must not collide on idempotency key", orgBOutcome is CallbackVerificationOutcome.VerifiedSuccess)

        // Registry acceptCallbackOnce respects persistent store and tenant scope
        PaymentGatewayRegistry.bindPersistentStore(storeAfterRestart)
        assertTrue(PaymentGatewayRegistry.acceptCallbackOnce("MP-100", organizationId = "org_a", provider = "MPESA"))
        assertFalse(PaymentGatewayRegistry.acceptCallbackOnce("MP-100", organizationId = "org_a", provider = "MPESA"))
        assertTrue(PaymentGatewayRegistry.acceptCallbackOnce("MP-100", organizationId = "org_b", provider = "MPESA"))
    }

    @Test
    fun diagnosticRedactorAndPrivacyTelemetry_enforceConsentAndStripSensitiveData() {
        // Default opted-out drops events completely
        val recordedWhenDisabled = PrivacySafeAnalyticsTracker.record(
            type = AnalyticsEventType.SALE_COMPLETED,
            consentEnabled = false,
            properties = mapOf("payment_method" to "CASH")
        )
        assertFalse(recordedWhenDisabled)
        assertTrue(PrivacySafeAnalyticsTracker.snapshotEvents().isEmpty())

        // Opted-in enforces allowlist and redacts PII/secrets
        val recordedWhenEnabled = PrivacySafeAnalyticsTracker.record(
            type = AnalyticsEventType.SALE_COMPLETED,
            consentEnabled = true,
            properties = mapOf(
                "payment_method" to "MPESA",
                "customer_phone" to "+255712345678",
                "screen" to "user@example.com"
            )
        )
        assertTrue(recordedWhenEnabled)
        val stored = PrivacySafeAnalyticsTracker.snapshotEvents().single()
        assertEquals("MPESA", stored.properties["payment_method"])
        assertFalse(stored.properties.containsKey("customer_phone"))
        assertEquals("[REDACTED_EMAIL]", stored.properties["screen"])

        val rawDiagnosticText = "Bearer eyJhbGciOiJIUzI1NiJ9.secret AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz " +
            "tin=123456789 password=mySecretValue user=cashier@altavox.space phone=+255712345678 " +
            "path=/data/user/0/space.altavox.universalpos/files/backup.db"
        val redacted = DiagnosticRedactor.redactText(rawDiagnosticText)
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("AIzaSyAbCdEf"))
        assertFalse(redacted.contains("123456789"))
        assertFalse(redacted.contains("mySecretValue"))
        assertFalse(redacted.contains("cashier@altavox.space"))
        assertFalse(redacted.contains("+255712345678"))
        assertFalse(redacted.contains("/data/user/0/"))
        assertTrue(redacted.contains("Bearer [REDACTED]"))
        assertTrue(redacted.contains("[REDACTED_API_KEY]"))
        assertTrue(redacted.contains("[REDACTED_EMAIL]"))
        assertTrue(redacted.contains("[REDACTED_PHONE]"))
        assertTrue(redacted.contains("[REDACTED_PATH]"))
    }
}

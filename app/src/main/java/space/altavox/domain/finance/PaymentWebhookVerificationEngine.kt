package space.altavox.domain.finance

import space.altavox.domain.automation.AutomationAuditEntry
import space.altavox.domain.automation.WebhookSignatureVerifier
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class PaymentProviderType(
    val displayName: String,
    val authScheme: String,
    val callbackHeaderName: String
) {
    MPESA_DARAJA("M-Pesa Daraja API", "OAuth2 Client Credentials (Basic -> Bearer)", "X-Mpesa-Signature"),
    AIRTEL_MONEY("Airtel Money", "OAuth2 Bearer + RSA Payload Hash", "X-Airtel-Signature"),
    MIXX_BY_YAS("Mixx by Yas", "API Token + HMAC-SHA256 Callback", "X-Mixx-Signature"),
    HALOPESA("HaloPesa", "HMAC-SHA256 + Merchant Secret", "X-HaloPesa-Signature"),
    AZAMPESA("AzamPesa", "OAuth2 Bearer + Azam Callback Secret", "X-AzamPesa-Signature"),
    BANK_INTEGRATION("Bank Payment Gateway", "mTLS / ISO-20022 HMAC-SHA256", "X-Bank-Signature"),
    FIMIPAY("FimiPay Payment Gateway", "Server-Side Secret Key + HMAC-SHA256 Webhook", "X-FimiPay-Signature")
}

data class PaymentProviderConfig(
    val provider: PaymentProviderType,
    val organizationId: String,
    val environment: String = "SANDBOX", // SANDBOX or PRODUCTION
    val endpointBaseUrl: String = "",
    val merchantShortCode: String = "",
    val hasEncryptedCredentials: Boolean = false,
    val isEnabled: Boolean = false
)

data class PaymentCallbackEnvelope(
    val provider: PaymentProviderType,
    val organizationId: String,
    val paymentId: String,
    val providerTxId: String,
    val idempotencyKey: String,
    val amountMinor: Long,
    val expectedAmountMinor: Long,
    val currency: String,
    val rawStatus: String,
    val signatureHeader: String,
    val timestampHeader: String,
    val nonceHeader: String,
    val rawBody: String,
    val statusQueryConfirmed: Boolean = false
)

sealed class CallbackVerificationOutcome {
    data class VerifiedSuccess(
        val provider: PaymentProviderType,
        val paymentId: String,
        val providerTxId: String,
        val txStatus: PaymentTransactionStatus,
        val auditEntry: AutomationAuditEntry
    ) : CallbackVerificationOutcome()

    data class DuplicateIgnored(
        val provider: PaymentProviderType,
        val providerTxId: String,
        val reason: String,
        val auditEntry: AutomationAuditEntry
    ) : CallbackVerificationOutcome()

    data class RejectedUnverified(
        val provider: PaymentProviderType,
        val paymentId: String,
        val reason: String,
        val resultingTxStatus: PaymentTransactionStatus,
        val auditEntry: AutomationAuditEntry
    ) : CallbackVerificationOutcome()
}

data class PaymentCallbackDedupRecord(
    val dedupKey: String,
    val organizationId: String,
    val provider: String,
    val providerTxId: String,
    val idempotencyKey: String,
    val paymentId: String,
    val outcome: String,
    val processedEpochMs: Long
)

interface PaymentCallbackIdempotencyStore {
    fun tryAcquire(record: PaymentCallbackDedupRecord): Boolean
    fun clearForTest() {}
}

class InMemoryPaymentCallbackIdempotencyStore : PaymentCallbackIdempotencyStore {
    private val processed: MutableSet<String> =
        Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    override fun tryAcquire(record: PaymentCallbackDedupRecord): Boolean =
        processed.add(record.dedupKey)

    override fun clearForTest() {
        processed.clear()
    }
}

/**
 * Independent verifier & reconciliation engine for mobile money & bank callbacks.
 * SECURITY MANDATE: Never marks a payment SUCCESS/CONFIRMED from an unverified webhook callback.
 */
object PaymentWebhookVerificationEngine {
    private val defaultInMemoryStore = InMemoryPaymentCallbackIdempotencyStore()

    fun verifyAndProcessCallback(
        config: PaymentProviderConfig,
        webhookSecret: String,
        envelope: PaymentCallbackEnvelope,
        nowEpochMs: Long = System.currentTimeMillis(),
        idempotencyStore: PaymentCallbackIdempotencyStore = defaultInMemoryStore
    ): CallbackVerificationOutcome {
        fun audit(outcome: String, details: String) = AutomationAuditEntry(
            id = "paud_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            organizationId = envelope.organizationId,
            actorUid = "webhook:${envelope.provider.name}",
            action = "PAYMENT_CALLBACK_${outcome.uppercase()}",
            targetType = "PAYMENT",
            targetId = envelope.paymentId,
            outcome = outcome,
            redactedDetails = details
        )

        if (!config.isEnabled || !config.hasEncryptedCredentials) {
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = "${envelope.provider.displayName} is not configured/enabled for tenant ${envelope.organizationId}",
                resultingTxStatus = PaymentTransactionStatus.PENDING,
                auditEntry = audit("REJECTED", "Provider not configured")
            )
        }
        if (config.organizationId != envelope.organizationId) {
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = "Tenant mismatch between provider config and callback",
                resultingTxStatus = PaymentTransactionStatus.PENDING,
                auditEntry = audit("REJECTED", "Cross-tenant callback blocked")
            )
        }
        if (envelope.providerTxId.isBlank() || envelope.idempotencyKey.isBlank()) {
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = "Missing providerTxId or idempotencyKey",
                resultingTxStatus = PaymentTransactionStatus.PENDING,
                auditEntry = audit("REJECTED", "Missing transaction identifiers")
            )
        }
        val sigCheck = WebhookSignatureVerifier.verifySignedRequest(
            secret = webhookSecret,
            signatureHeader = envelope.signatureHeader,
            timestampHeader = envelope.timestampHeader,
            nonceHeader = envelope.nonceHeader,
            body = envelope.rawBody,
            nowEpochMs = nowEpochMs
        )
        if (sigCheck.isFailure) {
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = sigCheck.exceptionOrNull()?.message ?: "Unverified callback signature",
                resultingTxStatus = PaymentTransactionStatus.PENDING,
                auditEntry = audit("REJECTED", "HMAC/Replay check failed: ${sigCheck.exceptionOrNull()?.message}")
            )
        }
        if (!envelope.statusQueryConfirmed) {
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = "Authoritative provider status query confirmation required before settlement",
                resultingTxStatus = PaymentTransactionStatus.PROCESSING,
                auditEntry = audit("PENDING_RECONCILIATION", "Callback signed; awaiting provider status query check")
            )
        }
        if (envelope.amountMinor <= 0L || envelope.amountMinor != envelope.expectedAmountMinor) {
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = "Amount mismatch: callback=${envelope.amountMinor}, expected=${envelope.expectedAmountMinor}",
                resultingTxStatus = PaymentTransactionStatus.FAILED,
                auditEntry = audit("REJECTED", "Amount mismatch detected")
            )
        }
        val dedupKey = "${envelope.organizationId}:${envelope.provider.name}:${envelope.providerTxId}:${envelope.idempotencyKey}"
        val normalizedStatus = envelope.rawStatus.trim().uppercase()
        val dedupRecord = PaymentCallbackDedupRecord(
            dedupKey = dedupKey,
            organizationId = envelope.organizationId,
            provider = envelope.provider.name,
            providerTxId = envelope.providerTxId,
            idempotencyKey = envelope.idempotencyKey,
            paymentId = envelope.paymentId,
            outcome = normalizedStatus.ifBlank { "CONFIRMED" },
            processedEpochMs = nowEpochMs
        )
        if (!idempotencyStore.tryAcquire(dedupRecord)) {
            return CallbackVerificationOutcome.DuplicateIgnored(
                provider = envelope.provider,
                providerTxId = envelope.providerTxId,
                reason = "Duplicate callback ignored idempotently",
                auditEntry = audit("DUPLICATE_IGNORED", "Duplicate tx ${envelope.providerTxId}")
            )
        }
        if (normalizedStatus in setOf("FAILED", "CANCELLED", "TIMEOUT", "REVERSED")) {
            val mapped = if (normalizedStatus == "CANCELLED") PaymentTransactionStatus.CANCELLED
            else if (normalizedStatus == "REVERSED") PaymentTransactionStatus.REVERSED
            else PaymentTransactionStatus.FAILED
            return CallbackVerificationOutcome.RejectedUnverified(
                provider = envelope.provider,
                paymentId = envelope.paymentId,
                reason = "Provider reported status $normalizedStatus",
                resultingTxStatus = mapped,
                auditEntry = audit("FAILED", "Provider terminal failure: $normalizedStatus")
            )
        }
        return CallbackVerificationOutcome.VerifiedSuccess(
            provider = envelope.provider,
            paymentId = envelope.paymentId,
            providerTxId = envelope.providerTxId,
            txStatus = PaymentTransactionStatus.SUCCESS,
            auditEntry = audit("CONFIRMED", "Verified ${envelope.provider.displayName} tx ${envelope.providerTxId}")
        )
    }

    fun resetProcessedForTest() {
        defaultInMemoryStore.clearForTest()
    }
}

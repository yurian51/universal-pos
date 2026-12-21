package space.altavox.domain.finance.fimipay

import space.altavox.data.local.FimiPayTransactionEntity
import space.altavox.domain.finance.TanzaniaIntegrationAdapters
import space.altavox.domain.finance.TanzaniaTelecomOperator

data class PaymentRouteDecision(
    val allowed: Boolean,
    val recommendedChannel: FimiPayChannel,
    val detectedOperator: TanzaniaTelecomOperator?,
    val reasonEn: String,
    val reasonSw: String
)

enum class RecoveryBucket(val labelEn: String, val labelSw: String, val actionHintEn: String, val actionHintSw: String) {
    MANUAL_REVIEW(
        "Requires Manual Review",
        "Inahitaji Ukaguzi wa Mikono",
        "Verify provider statement & reconcile",
        "Kagua taarifa ya mtoa huduma na ulinganishe"
    ),
    STALE_PENDING(
        "Delayed / Stale Pending",
        "Imechelewa / Inasubiri Zaidi ya Dakika 15",
        "Re-query status from gateway",
        "Ulizia hali upya kutoka kwenye gateway"
    ),
    RETRYABLE_FAILED(
        "Failed / Expired / Cancelled",
        "Imeshindwa / Imeisha / Imeghairiwa",
        "Initiate a new payment request",
        "Anzisha ombi jipya la malipo"
    ),
    REFUND_EXCEPTION(
        "Refund Anomaly",
        "Dosari ya Urejesho",
        "Review refund ledger immediately",
        "Kagua leja ya urejesho mara moja"
    )
}

data class PaymentRecoveryItem(
    val transaction: FimiPayTransactionEntity,
    val bucket: RecoveryBucket,
    val ageMinutes: Long
)

/**
 * Provider-independent payment routing guard and Payment Recovery Center classifier.
 * Never routes a payment through a disabled or unverified gateway capability.
 */
object FimiPayRoutingAndRecoveryEngine {

    private const val STALE_PENDING_MS = 15L * 60L * 1000L

    fun evaluateRoute(
        gatewayEnabled: Boolean,
        capabilities: FimiPayCapabilityMatrix,
        requestedChannel: FimiPayChannel,
        amountMinor: Long,
        currency: String,
        customerPhone: String = ""
    ): PaymentRouteDecision {
        val detectedOp = if (customerPhone.isNotBlank()) {
            TanzaniaIntegrationAdapters.detectOperator(customerPhone)
        } else {
            null
        }

        if (amountMinor <= 0L) {
            return PaymentRouteDecision(
                allowed = false,
                recommendedChannel = requestedChannel,
                detectedOperator = detectedOp,
                reasonEn = "Transaction amount must be greater than zero.",
                reasonSw = "Kiasi cha malipo lazima kiwe kikubwa kuliko sifuri."
            )
        }
        if (currency.trim().length != 3) {
            return PaymentRouteDecision(
                allowed = false,
                recommendedChannel = requestedChannel,
                detectedOperator = detectedOp,
                reasonEn = "A valid 3-letter ISO-4217 currency code is required.",
                reasonSw = "Weka msimbo sahihi wa sarafu wa herufi 3 (mf. TZS)."
            )
        }
        if (!gatewayEnabled) {
            return PaymentRouteDecision(
                allowed = false,
                recommendedChannel = requestedChannel,
                detectedOperator = detectedOp,
                reasonEn = "FimiPay gateway is not enabled in Settings.",
                reasonSw = "FimiPay haijawashwa kwenye Mipangilio."
            )
        }

        val suggestedChannel = when (detectedOp) {
            TanzaniaTelecomOperator.VODACOM_MPESA -> FimiPayChannel.MPESA
            TanzaniaTelecomOperator.AIRTEL_MONEY -> FimiPayChannel.AIRTEL_MONEY
            TanzaniaTelecomOperator.MIXX_BY_YAS -> FimiPayChannel.MIXX_BY_YAS
            TanzaniaTelecomOperator.HALOPESA -> FimiPayChannel.HALOPESA
            else -> requestedChannel
        }

        if (!capabilities.isChannelEnabled(requestedChannel)) {
            val fallback = FimiPayChannel.entries.firstOrNull { capabilities.isChannelEnabled(it) }
            return PaymentRouteDecision(
                allowed = false,
                recommendedChannel = fallback ?: requestedChannel,
                detectedOperator = detectedOp,
                reasonEn = "${requestedChannel.displayLabel} capability is disabled. Enable it in Settings only after merchant verification.",
                reasonSw = "Njia ya ${requestedChannel.displayLabel} imezimwa kwenye Mipangilio baada ya uhakiki wa mfanyabiashara."
            )
        }

        if (requestedChannel.requiresPhone && customerPhone.isBlank()) {
            return PaymentRouteDecision(
                allowed = false,
                recommendedChannel = suggestedChannel,
                detectedOperator = detectedOp,
                reasonEn = "${requestedChannel.displayLabel} requires a valid Tanzania mobile number.",
                reasonSw = "${requestedChannel.displayLabel} inahitaji namba halali ya simu ya Tanzania."
            )
        }

        val mismatchNote = if (requestedChannel.requiresPhone && detectedOp != null && detectedOp != TanzaniaTelecomOperator.UNKNOWN && suggestedChannel != requestedChannel) {
            " (Detected ${detectedOp.displayName} — verify operator)"
        } else {
            ""
        }

        return PaymentRouteDecision(
            allowed = true,
            recommendedChannel = suggestedChannel,
            detectedOperator = detectedOp,
            reasonEn = "Route ready via ${requestedChannel.displayLabel}$mismatchNote",
            reasonSw = "Njia iko tayari kupitia ${requestedChannel.displayLabel}$mismatchNote"
        )
    }

    fun buildRecoveryQueue(
        transactions: List<FimiPayTransactionEntity>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<PaymentRecoveryItem> {
        val out = mutableListOf<PaymentRecoveryItem>()
        for (tx in transactions) {
            val status = FimiPayTransactionStatus.fromWire(tx.status)
            val ageMinutes = ((nowEpochMs - tx.updatedEpochMs).coerceAtLeast(0L)) / 60_000L

            when {
                tx.refundedMinor > tx.amountMinor -> {
                    out.add(PaymentRecoveryItem(tx, RecoveryBucket.REFUND_EXCEPTION, ageMinutes))
                }
                status == FimiPayTransactionStatus.REQUIRES_REVIEW -> {
                    out.add(PaymentRecoveryItem(tx, RecoveryBucket.MANUAL_REVIEW, ageMinutes))
                }
                status.needsPolling && (nowEpochMs - tx.updatedEpochMs) >= STALE_PENDING_MS -> {
                    out.add(PaymentRecoveryItem(tx, RecoveryBucket.STALE_PENDING, ageMinutes))
                }
                status == FimiPayTransactionStatus.FAILED ||
                    status == FimiPayTransactionStatus.CANCELLED ||
                    status == FimiPayTransactionStatus.EXPIRED -> {
                    out.add(PaymentRecoveryItem(tx, RecoveryBucket.RETRYABLE_FAILED, ageMinutes))
                }
            }
        }
        return out.sortedWith(compareBy<PaymentRecoveryItem> { it.bucket.ordinal }.thenByDescending { it.ageMinutes })
    }
}

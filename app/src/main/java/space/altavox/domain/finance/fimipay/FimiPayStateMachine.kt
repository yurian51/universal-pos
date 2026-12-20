package space.altavox.domain.finance.fimipay

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

object FimiPayStateMachine {

    private val allowedTransitions: Map<FimiPayTransactionStatus, Set<FimiPayTransactionStatus>> = mapOf(
        FimiPayTransactionStatus.DRAFT to setOf(
            FimiPayTransactionStatus.PENDING_INITIATION,
            FimiPayTransactionStatus.CANCELLED
        ),
        FimiPayTransactionStatus.PENDING_INITIATION to setOf(
            FimiPayTransactionStatus.INITIATED,
            FimiPayTransactionStatus.AWAITING_CUSTOMER_ACTION,
            FimiPayTransactionStatus.PROCESSING,
            FimiPayTransactionStatus.FAILED,
            FimiPayTransactionStatus.CANCELLED,
            FimiPayTransactionStatus.EXPIRED,
            FimiPayTransactionStatus.REQUIRES_REVIEW
        ),
        FimiPayTransactionStatus.INITIATED to setOf(
            FimiPayTransactionStatus.AWAITING_CUSTOMER_ACTION,
            FimiPayTransactionStatus.PROCESSING,
            FimiPayTransactionStatus.SUCCEEDED,
            FimiPayTransactionStatus.FAILED,
            FimiPayTransactionStatus.CANCELLED,
            FimiPayTransactionStatus.EXPIRED,
            FimiPayTransactionStatus.REQUIRES_REVIEW
        ),
        FimiPayTransactionStatus.AWAITING_CUSTOMER_ACTION to setOf(
            FimiPayTransactionStatus.PROCESSING,
            FimiPayTransactionStatus.SUCCEEDED,
            FimiPayTransactionStatus.FAILED,
            FimiPayTransactionStatus.CANCELLED,
            FimiPayTransactionStatus.EXPIRED,
            FimiPayTransactionStatus.REQUIRES_REVIEW
        ),
        FimiPayTransactionStatus.PROCESSING to setOf(
            FimiPayTransactionStatus.SUCCEEDED,
            FimiPayTransactionStatus.FAILED,
            FimiPayTransactionStatus.CANCELLED,
            FimiPayTransactionStatus.EXPIRED,
            FimiPayTransactionStatus.REQUIRES_REVIEW
        ),
        FimiPayTransactionStatus.REQUIRES_REVIEW to setOf(
            FimiPayTransactionStatus.SUCCEEDED,
            FimiPayTransactionStatus.FAILED,
            FimiPayTransactionStatus.CANCELLED,
            FimiPayTransactionStatus.PARTIALLY_REFUNDED,
            FimiPayTransactionStatus.REFUNDED
        ),
        FimiPayTransactionStatus.SUCCEEDED to setOf(
            FimiPayTransactionStatus.PARTIALLY_REFUNDED,
            FimiPayTransactionStatus.REFUNDED
        ),
        FimiPayTransactionStatus.PARTIALLY_REFUNDED to setOf(
            FimiPayTransactionStatus.PARTIALLY_REFUNDED,
            FimiPayTransactionStatus.REFUNDED
        ),
        FimiPayTransactionStatus.FAILED to emptySet(),
        FimiPayTransactionStatus.CANCELLED to emptySet(),
        FimiPayTransactionStatus.EXPIRED to emptySet(),
        FimiPayTransactionStatus.REFUNDED to emptySet()
    )

    fun canTransition(from: FimiPayTransactionStatus, to: FimiPayTransactionStatus): Boolean {
        if (from == to) return true
        return allowedTransitions[from]?.contains(to) == true
    }

    fun requireTransition(from: FimiPayTransactionStatus, to: FimiPayTransactionStatus) {
        require(canTransition(from, to)) {
            "Invalid FimiPay status transition: $from -> $to"
        }
    }

    fun mapProviderStatus(rawStatus: String?): FimiPayTransactionStatus {
        return when (rawStatus?.trim()?.lowercase()?.replace(Regex("[\\s\\-]+"), "_")) {
            "initiated", "created", "accepted" -> FimiPayTransactionStatus.INITIATED
            "awaiting_customer", "awaiting_action", "awaiting_payment",
            "awaiting_customer_action", "pending_confirmation" -> FimiPayTransactionStatus.AWAITING_CUSTOMER_ACTION
            "pending", "processing", "in_progress", "queued" -> FimiPayTransactionStatus.PROCESSING
            "succeeded", "success", "paid", "completed", "settled" -> FimiPayTransactionStatus.SUCCEEDED
            "failed", "declined", "error", "rejected" -> FimiPayTransactionStatus.FAILED
            "cancelled", "canceled", "aborted" -> FimiPayTransactionStatus.CANCELLED
            "expired", "timeout", "timed_out" -> FimiPayTransactionStatus.EXPIRED
            "partially_refunded", "partial_refund" -> FimiPayTransactionStatus.PARTIALLY_REFUNDED
            "refunded", "reversed" -> FimiPayTransactionStatus.REFUNDED
            else -> FimiPayTransactionStatus.REQUIRES_REVIEW
        }
    }

    fun validateAmount(amountMinor: Long, currency: String) {
        require(amountMinor > 0L) { "Payment amount must be greater than zero." }
        require(currency.trim().length == 3) { "Currency must be a 3-letter ISO code." }
    }

    fun validateRefundCap(originalMinor: Long, alreadyRefundedMinor: Long, requestedMinor: Long) {
        require(requestedMinor > 0L) { "Refund amount must be greater than zero." }
        val remaining = (originalMinor - alreadyRefundedMinor).coerceAtLeast(0L)
        require(requestedMinor <= remaining) {
            "Refund amount ($requestedMinor) exceeds remaining refundable balance ($remaining)."
        }
    }

    fun computeRemainingDebtAfterPayment(
        currentDebtMinor: Long,
        paymentMinor: Long,
        status: FimiPayTransactionStatus
    ): Long {
        require(currentDebtMinor >= 0L) { "Current debt cannot be negative." }
        require(paymentMinor >= 0L) { "Payment amount cannot be negative." }
        // Debt only decreases after a verified SUCCEEDED payment.
        if (status != FimiPayTransactionStatus.SUCCEEDED) return currentDebtMinor
        return (currentDebtMinor - paymentMinor).coerceAtLeast(0L)
    }

    fun verifyHmacSha256Signature(
        rawBody: ByteArray,
        signatureHeader: String?,
        webhookSecret: String,
        timestampEpochSeconds: Long? = null,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L,
        toleranceSeconds: Long = 300L
    ): Boolean {
        if (webhookSecret.isBlank() || signatureHeader.isNullOrBlank()) return false
        if (timestampEpochSeconds != null && kotlin.math.abs(nowEpochSeconds - timestampEpochSeconds) > toleranceSeconds) {
            return false
        }
        val normalizedSig = signatureHeader.trim()
            .removePrefix("sha256=")
            .removePrefix("hmac-sha256=")
            .removePrefix("v1=")
            .trim()
            .lowercase()
        if (!normalizedSig.matches(Regex("[0-9a-f]{64}"))) return false

        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(webhookSecret.trim().toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val expectedHex = mac.doFinal(rawBody).joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(
            expectedHex.toByteArray(StandardCharsets.UTF_8),
            normalizedSig.toByteArray(StandardCharsets.UTF_8)
        )
    }
}

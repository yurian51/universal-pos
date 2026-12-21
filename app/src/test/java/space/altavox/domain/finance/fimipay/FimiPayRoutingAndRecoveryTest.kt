package space.altavox.domain.finance.fimipay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.data.local.FimiPayTransactionEntity

class FimiPayRoutingAndRecoveryTest {

    @Test
    fun routingEnforcesGatewayEnabledCapabilitiesAmountCurrencyAndPhone() {
        val disabledDecision = FimiPayRoutingAndRecoveryEngine.evaluateRoute(
            gatewayEnabled = false,
            capabilities = FimiPayCapabilityMatrix(mobileMoneyPushEnabled = true),
            requestedChannel = FimiPayChannel.MPESA,
            amountMinor = 10_000L,
            currency = "TZS",
            customerPhone = "0754123456"
        )
        assertFalse(disabledDecision.allowed)

        val capDisabledDecision = FimiPayRoutingAndRecoveryEngine.evaluateRoute(
            gatewayEnabled = true,
            capabilities = FimiPayCapabilityMatrix(mobileMoneyPushEnabled = false, hostedCheckoutEnabled = true),
            requestedChannel = FimiPayChannel.MPESA,
            amountMinor = 10_000L,
            currency = "TZS",
            customerPhone = "0754123456"
        )
        assertFalse(capDisabledDecision.allowed)
        assertEquals(FimiPayChannel.HOSTED_CHECKOUT, capDisabledDecision.recommendedChannel)

        val validDecision = FimiPayRoutingAndRecoveryEngine.evaluateRoute(
            gatewayEnabled = true,
            capabilities = FimiPayCapabilityMatrix(mobileMoneyPushEnabled = true),
            requestedChannel = FimiPayChannel.MPESA,
            amountMinor = 10_000L,
            currency = "TZS",
            customerPhone = "0754123456"
        )
        assertTrue(validDecision.allowed)
        assertEquals(FimiPayChannel.MPESA, validDecision.recommendedChannel)

        val mismatchDecision = FimiPayRoutingAndRecoveryEngine.evaluateRoute(
            gatewayEnabled = true,
            capabilities = FimiPayCapabilityMatrix(mobileMoneyPushEnabled = true),
            requestedChannel = FimiPayChannel.MPESA,
            amountMinor = 10_000L,
            currency = "TZS",
            customerPhone = "0688123456" // Airtel prefix
        )
        assertTrue(mismatchDecision.allowed)
        assertEquals(FimiPayChannel.AIRTEL_MONEY, mismatchDecision.recommendedChannel)
        assertTrue(mismatchDecision.reasonEn.contains("Airtel"))
    }

    @Test
    fun recoveryQueueClassifiesReviewStalePendingFailedAndRefundAnomalyBuckets() {
        val now = 20_000_000L
        fun tx(id: String, status: String, amount: Long = 10_000L, refunded: Long = 0L, updatedMs: Long = now) =
            FimiPayTransactionEntity(
                id = id,
                businessId = "biz_1",
                branchId = "main",
                idempotencyKey = "idem-$id",
                internalReference = "UP-$id",
                purpose = "SALE_PAYMENT",
                channel = "MPESA",
                amountMinor = amount,
                refundedMinor = refunded,
                currency = "TZS",
                status = status,
                createdEpochMs = updatedMs,
                updatedEpochMs = updatedMs
            )

        val queue = FimiPayRoutingAndRecoveryEngine.buildRecoveryQueue(
            transactions = listOf(
                tx("ok", "SUCCEEDED"),
                tx("fresh_pending", "PROCESSING", updatedMs = now - 2L * 60_000L),
                tx("stale", "AWAITING_CUSTOMER_ACTION", updatedMs = now - 25L * 60_000L),
                tx("review", "REQUIRES_REVIEW", updatedMs = now - 5L * 60_000L),
                tx("failed", "FAILED", updatedMs = now - 10L * 60_000L),
                tx("anomaly", "REFUNDED", amount = 5_000L, refunded = 7_500L, updatedMs = now)
            ),
            nowEpochMs = now
        )

        assertEquals(4, queue.size)
        val byId = queue.associate { it.transaction.id to it.bucket }
        assertEquals(RecoveryBucket.MANUAL_REVIEW, byId["review"])
        assertEquals(RecoveryBucket.STALE_PENDING, byId["stale"])
        assertEquals(RecoveryBucket.RETRYABLE_FAILED, byId["failed"])
        assertEquals(RecoveryBucket.REFUND_EXCEPTION, byId["anomaly"])
    }
}

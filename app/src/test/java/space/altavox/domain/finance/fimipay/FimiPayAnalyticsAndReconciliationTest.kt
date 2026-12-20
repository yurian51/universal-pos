package space.altavox.domain.finance.fimipay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.data.local.FimiPaySettlementEntity
import space.altavox.data.local.FimiPayTransactionEntity

class FimiPayAnalyticsAndReconciliationTest {

    private fun tx(
        id: String,
        channel: String = "MPESA",
        status: String = "SUCCEEDED",
        amountMinor: Long = 10_000L,
        feesMinor: Long = 300L,
        refundedMinor: Long = 0L,
        providerRef: String = "",
        updatedEpochMs: Long = 1_000_000L
    ) = FimiPayTransactionEntity(
        id = id,
        businessId = "biz_1",
        branchId = "main",
        internalReference = "UP-$id",
        idempotencyKey = "idem-$id",
        providerReference = providerRef,
        purpose = "SALE_PAYMENT",
        channel = channel,
        status = status,
        amountMinor = amountMinor,
        feeMinor = feesMinor,
        refundedMinor = refundedMinor,
        currency = "TZS",
        createdByUid = "u1",
        createdEpochMs = updatedEpochMs,
        updatedEpochMs = updatedEpochMs
    )

    @Test
    fun emptyRecordsReturnCleanZeroAnalytics() {
        val result = FimiPayAnalyticsEngine.compute(emptyList(), emptyList(), nowEpochMs = 2_000_000L)
        assertEquals(0, result.totalTransactions)
        assertEquals(0L, result.totalCollectedMinor)
        assertTrue(result.isReconciledClean)
        assertTrue(result.discrepancies.isEmpty())
    }

    @Test
    fun computesSuccessFailureChannelStatsAndNetCollectedAccurately() {
        val now = 2_000_000L
        val transactions = listOf(
            tx("1", channel = "MPESA", status = "SUCCEEDED", amountMinor = 50_000L, feesMinor = 1_000L, providerRef = "MP1", updatedEpochMs = now),
            tx("2", channel = "MPESA", status = "FAILED", amountMinor = 10_000L, feesMinor = 0L, providerRef = "MP2", updatedEpochMs = now),
            tx("3", channel = "AIRTEL_MONEY", status = "PARTIALLY_REFUNDED", amountMinor = 30_000L, feesMinor = 500L, refundedMinor = 5_000L, providerRef = "AM1", updatedEpochMs = now)
        )
        val settlements = listOf(
            FimiPaySettlementEntity(
                id = "s1",
                businessId = "biz_1",
                settlementReference = "SET-001",
                grossAmountMinor = 73_500L,
                feesMinor = 0L,
                netAmountMinor = 73_500L,
                currency = "TZS",
                settledEpochMs = now,
                recordedByUid = "u1"
            )
        )

        val result = FimiPayAnalyticsEngine.compute(transactions, settlements, nowEpochMs = now)
        assertEquals(3, result.totalTransactions)
        assertEquals(1, result.succeededCount)
        assertEquals(1, result.refundedCount)
        assertEquals(1, result.failedCount)
        assertEquals(80_000L, result.totalCollectedMinor)
        assertEquals(1_500L, result.totalFeesMinor)
        assertEquals(5_000L, result.totalRefundedMinor)
        assertEquals(73_500L, result.netCollectedMinor)
        assertEquals(66, result.successRatePercent)
        assertEquals(33, result.failureRatePercent)
        assertTrue(result.isReconciledClean)
        assertEquals(2, result.channelStats.size)
        assertEquals("MPESA", result.channelStats[0].channel)
        assertEquals(50, result.channelStats[0].successRatePercent)
    }

    @Test
    fun detectsRequiresReviewDuplicateProviderRefStalePendingAndOverSettlement() {
        val now = 20_000_000L
        val transactions = listOf(
            tx("1", status = "SUCCEEDED", amountMinor = 10_000L, feesMinor = 0L, providerRef = "DUP-1", updatedEpochMs = now),
            tx("2", status = "SUCCEEDED", amountMinor = 10_000L, feesMinor = 0L, providerRef = "DUP-1", updatedEpochMs = now),
            tx("3", status = "REQUIRES_REVIEW", amountMinor = 5_000L, updatedEpochMs = now),
            tx("4", status = "AWAITING_CUSTOMER_ACTION", amountMinor = 8_000L, updatedEpochMs = now - 20L * 60L * 1000L)
        )
        val settlements = listOf(
            FimiPaySettlementEntity(
                id = "s1",
                businessId = "biz_1",
                settlementReference = "SET-OVER",
                grossAmountMinor = 25_000L,
                feesMinor = 0L,
                netAmountMinor = 25_000L,
                currency = "TZS",
                settledEpochMs = now,
                recordedByUid = "u1"
            )
        )

        val result = FimiPayAnalyticsEngine.compute(transactions, settlements, nowEpochMs = now)
        assertFalse(result.isReconciledClean)
        val codes = result.discrepancies.map { it.code }.toSet()
        assertTrue("REQUIRES_REVIEW" in codes)
        assertTrue("DUPLICATE_PROVIDER_REF" in codes)
        assertTrue("STALE_PENDING" in codes)
        assertTrue("OVER_SETTLED" in codes)
    }
}

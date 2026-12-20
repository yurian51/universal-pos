package space.altavox.domain.finance.fimipay

import space.altavox.data.local.FimiPaySettlementEntity
import space.altavox.data.local.FimiPayTransactionEntity

data class ChannelPerformanceStat(
    val channel: String,
    val displayLabel: String,
    val totalCount: Int,
    val succeededCount: Int,
    val failedCount: Int,
    val collectedMinor: Long,
    val feesMinor: Long,
    val successRatePercent: Int
)

data class ReconciliationDiscrepancy(
    val code: String,
    val severity: String, // "HIGH", "MEDIUM", "INFO"
    val count: Int,
    val amountMinor: Long,
    val titleEn: String,
    val titleSw: String
)

data class FimiPayDashboardAnalytics(
    val totalTransactions: Int = 0,
    val succeededCount: Int = 0,
    val pendingCount: Int = 0,
    val failedCount: Int = 0,
    val reviewCount: Int = 0,
    val refundedCount: Int = 0,
    val totalCollectedMinor: Long = 0L,
    val totalFeesMinor: Long = 0L,
    val totalRefundedMinor: Long = 0L,
    val netCollectedMinor: Long = 0L,
    val successRatePercent: Int = 0,
    val failureRatePercent: Int = 0,
    val channelStats: List<ChannelPerformanceStat> = emptyList(),
    val discrepancies: List<ReconciliationDiscrepancy> = emptyList(),
    val isReconciledClean: Boolean = true
)

/**
 * Pure Kotlin analytics and reconciliation discrepancy checker strictly computed from
 * persisted Room FimiPay transaction and settlement records — zero fabricated figures.
 */
object FimiPayAnalyticsEngine {

    private const val STALE_PENDING_THRESHOLD_MS = 15L * 60L * 1000L

    fun compute(
        transactions: List<FimiPayTransactionEntity>,
        settlements: List<FimiPaySettlementEntity>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FimiPayDashboardAnalytics {
        if (transactions.isEmpty() && settlements.isEmpty()) {
            return FimiPayDashboardAnalytics()
        }

        var succeeded = 0
        var pending = 0
        var failed = 0
        var review = 0
        var refunded = 0
        var collectedMinor = 0L
        var feesMinor = 0L
        var refundedMinor = 0L
        var stalePendingCount = 0
        var stalePendingMinor = 0L
        var reviewMinor = 0L

        val byChannel = mutableMapOf<String, MutableList<FimiPayTransactionEntity>>()
        val providerRefCounts = mutableMapOf<String, Int>()

        for (tx in transactions) {
            val status = FimiPayTransactionStatus.fromWire(tx.status)
            byChannel.getOrPut(tx.channel.ifBlank { "HOSTED_CHECKOUT" }) { mutableListOf() }.add(tx)

            if (tx.providerReference.isNotBlank()) {
                val pKey = tx.providerReference.trim()
                providerRefCounts[pKey] = (providerRefCounts[pKey] ?: 0) + 1
            }

            when {
                status == FimiPayTransactionStatus.SUCCEEDED -> {
                    succeeded++
                    collectedMinor += tx.amountMinor
                    feesMinor += tx.feeMinor
                }
                status == FimiPayTransactionStatus.PARTIALLY_REFUNDED || status == FimiPayTransactionStatus.REFUNDED -> {
                    refunded++
                    collectedMinor += tx.amountMinor
                    feesMinor += tx.feeMinor
                    refundedMinor += tx.refundedMinor
                }
                status == FimiPayTransactionStatus.REQUIRES_REVIEW -> {
                    review++
                    reviewMinor += tx.amountMinor
                }
                status == FimiPayTransactionStatus.FAILED ||
                    status == FimiPayTransactionStatus.CANCELLED ||
                    status == FimiPayTransactionStatus.EXPIRED -> {
                    failed++
                }
                else -> {
                    pending++
                    if (nowEpochMs - tx.updatedEpochMs > STALE_PENDING_THRESHOLD_MS) {
                        stalePendingCount++
                        stalePendingMinor += tx.amountMinor
                    }
                }
            }
        }

        val total = transactions.size
        val finalizedCount = succeeded + refunded + failed
        val successRate = if (finalizedCount > 0) ((succeeded + refunded) * 100) / finalizedCount else 0
        val failureRate = if (finalizedCount > 0) (failed * 100) / finalizedCount else 0
        val settledGrossMinor = settlements.sumOf { it.grossAmountMinor }
        val clearingBalanceMinor = (collectedMinor - feesMinor - refundedMinor - settledGrossMinor)

        val channelStats = byChannel.entries
            .map { (chKey, list) ->
                val chEnum = FimiPayChannel.fromWire(chKey)
                val chSuccess = list.count {
                    val s = FimiPayTransactionStatus.fromWire(it.status)
                    s.isConfirmedPaid
                }
                val chFailed = list.count {
                    val s = FimiPayTransactionStatus.fromWire(it.status)
                    s == FimiPayTransactionStatus.FAILED || s == FimiPayTransactionStatus.CANCELLED || s == FimiPayTransactionStatus.EXPIRED
                }
                val chCollected = list.filter { FimiPayTransactionStatus.fromWire(it.status).isConfirmedPaid }
                    .sumOf { it.amountMinor }
                val chFees = list.filter { FimiPayTransactionStatus.fromWire(it.status).isConfirmedPaid }
                    .sumOf { it.feeMinor }
                val chFinalized = chSuccess + chFailed
                ChannelPerformanceStat(
                    channel = chKey,
                    displayLabel = chEnum.displayLabel,
                    totalCount = list.size,
                    succeededCount = chSuccess,
                    failedCount = chFailed,
                    collectedMinor = chCollected,
                    feesMinor = chFees,
                    successRatePercent = if (chFinalized > 0) (chSuccess * 100) / chFinalized else 0
                )
            }
            .sortedByDescending { it.collectedMinor }

        val discrepancies = mutableListOf<ReconciliationDiscrepancy>()
        if (review > 0) {
            discrepancies.add(
                ReconciliationDiscrepancy(
                    code = "REQUIRES_REVIEW",
                    severity = "HIGH",
                    count = review,
                    amountMinor = reviewMinor,
                    titleEn = "$review transaction(s) require manual review",
                    titleSw = "Miamala $review inahitaji ukaguzi wa mikono"
                )
            )
        }
        val duplicateRefs = providerRefCounts.filter { it.value > 1 }
        if (duplicateRefs.isNotEmpty()) {
            discrepancies.add(
                ReconciliationDiscrepancy(
                    code = "DUPLICATE_PROVIDER_REF",
                    severity = "HIGH",
                    count = duplicateRefs.size,
                    amountMinor = 0L,
                    titleEn = "${duplicateRefs.size} duplicate provider reference(s) detected",
                    titleSw = "Kumbukumbu ${duplicateRefs.size} za mtoa huduma zimejirudia"
                )
            )
        }
        if (stalePendingCount > 0) {
            discrepancies.add(
                ReconciliationDiscrepancy(
                    code = "STALE_PENDING",
                    severity = "MEDIUM",
                    count = stalePendingCount,
                    amountMinor = stalePendingMinor,
                    titleEn = "$stalePendingCount pending transaction(s) older than 15 min",
                    titleSw = "Miamala $stalePendingCount inasubiri zaidi ya dakika 15"
                )
            )
        }
        if (clearingBalanceMinor < 0L) {
            discrepancies.add(
                ReconciliationDiscrepancy(
                    code = "OVER_SETTLED",
                    severity = "HIGH",
                    count = 1,
                    amountMinor = -clearingBalanceMinor,
                    titleEn = "Settlements exceed collected clearing balance",
                    titleSw = "Malipo yaliyotolewa benki yanazidi salio la clearing"
                )
            )
        } else if (clearingBalanceMinor > 0L) {
            discrepancies.add(
                ReconciliationDiscrepancy(
                    code = "UNSETTLED_BALANCE",
                    severity = "INFO",
                    count = 1,
                    amountMinor = clearingBalanceMinor,
                    titleEn = "Unsettled clearing balance awaiting bank payout",
                    titleSw = "Salio la clearing linasubiri kuhamishiwa benki"
                )
            )
        }

        val hasBlockingIssue = discrepancies.any { it.severity == "HIGH" }

        return FimiPayDashboardAnalytics(
            totalTransactions = total,
            succeededCount = succeeded,
            pendingCount = pending,
            failedCount = failed,
            reviewCount = review,
            refundedCount = refunded,
            totalCollectedMinor = collectedMinor,
            totalFeesMinor = feesMinor,
            totalRefundedMinor = refundedMinor,
            netCollectedMinor = (collectedMinor - feesMinor - refundedMinor).coerceAtLeast(0L),
            successRatePercent = successRate,
            failureRatePercent = failureRate,
            channelStats = channelStats,
            discrepancies = discrepancies,
            isReconciledClean = !hasBlockingIssue
        )
    }
}

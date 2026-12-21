package space.altavox.domain.v2

import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale

enum class ShieldRiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}

enum class ShieldConfidence {
    LOW_SAMPLE_SUPPRESSED,
    MODERATE,
    HIGH
}

data class ShieldSignal(
    val code: String,
    val weightPoints: Int,
    val actorUid: String,
    val summary: String,
    val evidenceRefs: List<String>
)

data class ShieldRiskAssessment(
    val businessId: String,
    val score0To100: Int,
    val level: ShieldRiskLevel,
    val confidence: ShieldConfidence,
    val autoBlockAllowed: Boolean,
    val requiresHumanReview: Boolean,
    val signals: List<ShieldSignal>
)

enum class DeviceApprovalStatus {
    PENDING_APPROVAL,
    APPROVED,
    REVOKED
}

data class ManagedPosDevice(
    val deviceId: String,
    val businessId: String,
    val branchId: String,
    val label: String,
    val appVersionCode: Int,
    val status: DeviceApprovalStatus,
    val lastHeartbeatEpochMs: Long,
    val printerReady: Boolean = true,
    val scannerReady: Boolean = true,
    val drawerReady: Boolean = true,
    val dbIntegrityOk: Boolean = true,
    val pendingSyncItems: Int = 0
)

data class DeviceHealthAssessment(
    val deviceId: String,
    val label: String,
    val accessAllowed: Boolean,
    val healthScore0To100: Int,
    val issues: List<String>
)

/**
 * Phase 4 (Universal Shield 2.0) & Phase 11 (Universal Device Intelligence).
 * Enforces false-positive suppression on small sample sizes and strictly sets
 * autoBlockAllowed = false so legitimate customers are never automatically blocked.
 */
object ShieldRiskAndDeviceEngine {

    private const val STALE_HEARTBEAT_MS = 24L * 60L * 60L * 1_000L

    fun assessStaffAndTransactionRisk(
        businessId: String,
        sales: List<Sale>,
        refunds: List<RefundRecord>,
        maxAuthorizedDiscountBps: Long = 1_500L, // 15%
        minSampleForHighConfidence: Int = 5
    ): ShieldRiskAssessment {
        val scopedSales = sales.filter { it.businessId == businessId && it.status !in setOf("QUOTATION", "HELD") }
        val scopedRefunds = refunds.filter { it.businessId == businessId }
        val signals = mutableListOf<ShieldSignal>()

        // 1. Unauthorized/excessive discount abuse
        val excessiveDiscounts = scopedSales.filter { sale ->
            val gross = (sale.totalMinor + sale.discountMinor).coerceAtLeast(0L)
            gross > 0L && sale.discountMinor > 0L &&
                ((sale.discountMinor * 10_000L) / gross) > maxAuthorizedDiscountBps
        }
        if (excessiveDiscounts.isNotEmpty()) {
            val weight = (excessiveDiscounts.size * 15).coerceAtMost(35)
            signals += ShieldSignal(
                code = "EXCESSIVE_DISCOUNT",
                weightPoints = weight,
                actorUid = excessiveDiscounts.first().cashierUid,
                summary = "${excessiveDiscounts.size} sale(s) exceeded ${maxAuthorizedDiscountBps / 100.0}% discount cap.",
                evidenceRefs = excessiveDiscounts.take(5).map { it.receiptNumber.ifBlank { it.id } }
            )
        }

        // 2. Cashier void-rate anomaly vs peer median
        val byCashier = scopedSales.filter { it.cashierUid.isNotBlank() }.groupBy { it.cashierUid }
        if (byCashier.size >= 2) {
            val voidRates = byCashier.mapValues { (_, list) ->
                val voids = list.count { it.status == "VOIDED" || it.status == "CANCELLED" }
                if (list.isEmpty()) 0.0 else (voids * 100.0) / list.size
            }
            val sortedRates = voidRates.values.sorted()
            val median = sortedRates[sortedRates.size / 2]
            voidRates.forEach { (cashier, rate) ->
                val txCount = byCashier[cashier]?.size ?: 0
                if (txCount >= minSampleForHighConfidence && rate >= 15.0 && rate >= (median + 10.0)) {
                    signals += ShieldSignal(
                        code = "CASHIER_VOID_ANOMALY",
                        weightPoints = 25,
                        actorUid = cashier,
                        summary = "Cashier void rate ${"%.1f".format(rate)}% exceeds peer median ${"%.1f".format(median)}%.",
                        evidenceRefs = listOf("cashier=$cashier", "txCount=$txCount")
                    )
                }
            }
        }

        // 3. Refund abuse ratio
        val completedCount = scopedSales.count { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }
        if (scopedRefunds.size >= 3 && completedCount > 0) {
            val refundRatioPct = (scopedRefunds.size * 100.0) / completedCount
            if (refundRatioPct >= 15.0) {
                signals += ShieldSignal(
                    code = "REFUND_ABUSE_RATIO",
                    weightPoints = if (refundRatioPct >= 30.0) 35 else 20,
                    actorUid = scopedRefunds.first().processedByUid,
                    summary = "Refund ratio ${"%.1f".format(refundRatioPct)}% (${scopedRefunds.size}/$completedCount).",
                    evidenceRefs = scopedRefunds.take(5).map { it.receiptNumber.ifBlank { it.id } }
                )
            }
        }

        val rawScore = signals.sumOf { it.weightPoints }.coerceIn(0, 100)
        val lowSample = scopedSales.size < minSampleForHighConfidence
        val effectiveScore = if (lowSample) rawScore.coerceAtMost(45) else rawScore
        val confidence = when {
            lowSample -> ShieldConfidence.LOW_SAMPLE_SUPPRESSED
            scopedSales.size >= 25 -> ShieldConfidence.HIGH
            else -> ShieldConfidence.MODERATE
        }
        val level = when {
            effectiveScore >= 75 -> ShieldRiskLevel.CRITICAL
            effectiveScore >= 50 -> ShieldRiskLevel.HIGH
            effectiveScore >= 25 -> ShieldRiskLevel.MEDIUM
            else -> ShieldRiskLevel.LOW
        }

        return ShieldRiskAssessment(
            businessId = businessId,
            score0To100 = effectiveScore,
            level = level,
            confidence = confidence,
            autoBlockAllowed = false, // Hard invariant: never auto-block legitimate customers
            requiresHumanReview = level == ShieldRiskLevel.HIGH || level == ShieldRiskLevel.CRITICAL,
            signals = signals
        )
    }

    fun evaluateDeviceFleet(
        activeBusinessId: String,
        devices: List<ManagedPosDevice>,
        minRecommendedVersionCode: Int = 4,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<DeviceHealthAssessment> {
        return devices
            .filter { it.businessId == activeBusinessId }
            .map { d ->
                var score = 100
                val issues = mutableListOf<String>()
                val accessAllowed = d.status == DeviceApprovalStatus.APPROVED

                when (d.status) {
                    DeviceApprovalStatus.PENDING_APPROVAL -> {
                        score -= 40
                        issues += "Awaiting owner/admin approval"
                    }
                    DeviceApprovalStatus.REVOKED -> {
                        score = 0
                        issues += "Device access revoked"
                    }
                    DeviceApprovalStatus.APPROVED -> Unit
                }

                if (d.status != DeviceApprovalStatus.REVOKED) {
                    if (nowEpochMs - d.lastHeartbeatEpochMs > STALE_HEARTBEAT_MS) {
                        score -= 25
                        issues += "Heartbeat older than 24h"
                    }
                    if (!d.dbIntegrityOk) {
                        score -= 40
                        issues += "Local DB integrity check failed"
                    }
                    if (!d.printerReady) {
                        score -= 10
                        issues += "Thermal printer offline/unready"
                    }
                    if (!d.scannerReady) {
                        score -= 10
                        issues += "Barcode scanner unready"
                    }
                    if (d.pendingSyncItems >= 20) {
                        score -= 15
                        issues += "High offline sync backlog (${d.pendingSyncItems} items)"
                    }
                    if (d.appVersionCode < minRecommendedVersionCode) {
                        score -= 10
                        issues += "App update recommended (v${d.appVersionCode} < v$minRecommendedVersionCode)"
                    }
                }

                DeviceHealthAssessment(
                    deviceId = d.deviceId,
                    label = d.label,
                    accessAllowed = accessAllowed,
                    healthScore0To100 = score.coerceIn(0, 100),
                    issues = issues
                )
            }
    }
}

package space.altavox.domain.security

import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.RiskAlert
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

data class SecurityEventSignal(
    val id: String,
    val businessId: String,
    val branchId: String = "",
    val eventType: String, // PIN_FAILED, PIN_LOCKOUT, SENSITIVE_OVERRIDE, HASH_TAMPER, ROLE_CHANGE
    val severity: String = "WARNING", // INFO, WARNING, CRITICAL
    val actorUid: String = "",
    val actorName: String = "",
    val detail: String = "",
    val createdEpochMs: Long = 0L
)

/**
 * Universal Shield 2.0 behavioral & security anomaly monitor.
 * Evaluates persistent security signals, refund clustering, excessive voids,
 * and unusual stock adjustments cleanly with evidence-backed explanations.
 */
object SecurityMonitorEngine {

    fun evaluateSecurityRisks(
        business: Business?,
        sales: List<Sale>,
        refunds: List<RefundRecord>,
        stockMovements: List<StockMovement>,
        securitySignals: List<SecurityEventSignal> = emptyList(),
        hashVerification: HashChainVerificationResult? = null,
        timezoneId: String = "Africa/Dar_es_Salaam"
    ): List<RiskAlert> {
        if (business == null) return emptyList()
        val currency = business.currency.ifBlank { "TZS" }
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.systemDefault() }
        val alerts = mutableListOf<RiskAlert>()

        // 1. Audit hash-chain integrity check
        if (hashVerification != null && !hashVerification.isValid) {
            alerts.add(
                RiskAlert(
                    id = "sec_hash_chain_tamper",
                    businessId = business.id,
                    branchId = "",
                    category = "AUDIT_INTEGRITY",
                    severity = "CRITICAL",
                    title = "Audit Log Integrity Mismatch",
                    explanation = hashVerification.summary,
                    evidenceSummary = "Checked ${hashVerification.totalChecked} entries; brokenId=${hashVerification.brokenEntryId.orEmpty()}",
                    referenceType = "SECURITY_AUDIT",
                    referenceId = hashVerification.brokenEntryId ?: business.id,
                    estimatedImpactMinor = 0L
                )
            )
        }

        // 2. Repeated failed Manager PIN attempts / Lockouts
        val pinLockouts = securitySignals.filter { it.eventType == "PIN_LOCKOUT" }
        val pinFailures = securitySignals.filter { it.eventType == "PIN_FAILED" }
        if (pinLockouts.isNotEmpty() || pinFailures.size >= 3) {
            val actorPreview = (pinLockouts + pinFailures)
                .mapNotNull { it.actorName.takeIf(String::isNotBlank) }
                .distinct()
                .take(3)
                .joinToString(", ")
                .ifBlank { "Active terminal" }
            alerts.add(
                RiskAlert(
                    id = "sec_pin_abuse_${business.id}",
                    businessId = business.id,
                    branchId = pinLockouts.lastOrNull()?.branchId ?: "",
                    category = "PIN_LOCKOUT_ALERT",
                    severity = if (pinLockouts.isNotEmpty()) "CRITICAL" else "WARNING",
                    title = if (pinLockouts.isNotEmpty()) {
                        "Manager Override PIN Lockout (${pinLockouts.size}x)"
                    } else {
                        "Repeated Failed Manager PIN Attempts (${pinFailures.size}x)"
                    },
                    explanation = "Multiple failed Manager Override PIN checks were recorded on $actorPreview. Verify authorized supervision.",
                    evidenceSummary = "${pinFailures.size} failed attempt(s), ${pinLockouts.size} cooldown lockout(s)",
                    referenceType = "SECURITY_EVENT",
                    referenceId = pinLockouts.lastOrNull()?.id ?: pinFailures.last().id,
                    estimatedImpactMinor = 0L
                )
            )
        }

        // 3. Refund clustering per actor/day (>= 3 refunds on the same local date)
        val refundsByActorDay = refunds.groupBy { r ->
            val day = r.createdAt?.seconds?.let {
                Instant.ofEpochSecond(it).atZone(zone).toLocalDate().toString()
            } ?: "RECENT"
            val actor = r.processedByUid.ifBlank { "staff" }
            "$actor|$day"
        }
        refundsByActorDay.forEach { (key, cluster) ->
            if (cluster.size >= 3) {
                val totalMinor = cluster.sumOf { it.amountMinor.coerceAtLeast(0L) }
                val dayPart = key.substringAfter('|')
                alerts.add(
                    RiskAlert(
                        id = "sec_refund_cluster_${key.replace("|", "_")}",
                        businessId = business.id,
                        branchId = cluster.first().branchId,
                        category = "REFUND_CLUSTERING",
                        severity = if (cluster.size >= 5) "CRITICAL" else "WARNING",
                        title = "Refund Cluster Detected (${cluster.size} refunds on $dayPart)",
                        explanation = "${cluster.size} refunds totaling ${MoneyFormatter.format(totalMinor, currency)} occurred on $dayPart by one operator.",
                        evidenceSummary = cluster.take(3).joinToString(", ") { it.receiptNumber.ifBlank { it.id.take(8) } },
                        referenceType = "REFUNDS",
                        referenceId = cluster.first().id,
                        estimatedImpactMinor = totalMinor
                    )
                )
            }
        }

        // 4. Void spike detection
        val nonQuoteSales = sales.filter { it.status !in setOf("QUOTATION", "HELD") }
        val voidedSales = nonQuoteSales.filter { it.status == "VOIDED" || it.status == "CANCELLED" }
        if (voidedSales.size >= 3 || (nonQuoteSales.size >= 10 && (voidedSales.size * 100.0 / nonQuoteSales.size) > 12.0)) {
            val voidTotal = voidedSales.sumOf { it.totalMinor.coerceAtLeast(0L) }
            alerts.add(
                RiskAlert(
                    id = "sec_void_spike_${business.id}",
                    businessId = business.id,
                    branchId = voidedSales.firstOrNull()?.branchId.orEmpty(),
                    category = "EXCESSIVE_VOIDS",
                    severity = if (voidedSales.size >= 5) "CRITICAL" else "WARNING",
                    title = "Elevated Void/Cancellation Volume (${voidedSales.size})",
                    explanation = "${voidedSales.size} receipts totaling ${MoneyFormatter.format(voidTotal, currency)} were voided or cancelled.",
                    evidenceSummary = "${voidedSales.size} of ${nonQuoteSales.size} submitted receipts voided",
                    referenceType = "SALES",
                    referenceId = voidedSales.first().id,
                    estimatedImpactMinor = voidTotal
                )
            )
        }

        // 5. Unusual stock adjustment clustering (multiple negative adjustments in short window)
        val negAdjustments = stockMovements.filter {
            it.type == "ADJUSTMENT" && it.quantityDelta < 0L
        }
        if (negAdjustments.size >= 3) {
            val totalUnits = negAdjustments.sumOf { abs(it.quantityDelta) }
            alerts.add(
                RiskAlert(
                    id = "sec_adj_cluster_${business.id}",
                    businessId = business.id,
                    branchId = negAdjustments.first().branchId,
                    category = "SUSPICIOUS_ADJUSTMENT",
                    severity = if (negAdjustments.size >= 6 || totalUnits >= 30L) "CRITICAL" else "WARNING",
                    title = "Frequent Negative Stock Adjustments (${negAdjustments.size}x)",
                    explanation = "${negAdjustments.size} downward manual stock adjustments removed $totalUnits units. Schedule a physical bin count.",
                    evidenceSummary = negAdjustments.take(3).joinToString(", ") { "${it.productName} (${it.quantityDelta})" },
                    referenceType = "STOCK_MOVEMENT",
                    referenceId = negAdjustments.first().id,
                    estimatedImpactMinor = 0L
                )
            )
        }

        return alerts
    }
}

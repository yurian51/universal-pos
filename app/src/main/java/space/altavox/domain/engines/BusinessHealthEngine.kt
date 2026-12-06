package space.altavox.domain.engines

import space.altavox.domain.model.BiSnapshot
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessHealthEvaluation
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.HealthDimensionScore
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Engine 09: Business Health Score.
 * Transparently scores 10 operational & financial dimensions from persisted business records.
 * Reports "Insufficient data" instead of fabricating synthetic baselines when records are absent.
 */
object BusinessHealthEngine {

    fun evaluate(
        business: Business?,
        snapshot: BiSnapshot,
        products: List<Product>,
        sales: List<Sale>,
        payments: List<PaymentRecord>,
        purchases: List<PurchaseOrder>,
        cashSessions: List<CashSession>,
        journals: List<JournalEntry>,
        offlinePendingCount: Int
    ): BusinessHealthEvaluation {
        val dims = mutableListOf<HealthDimensionScore>()

        // 1. Profitability (15%)
        val profScore = if (snapshot.completedSalesCount == 0) null else when {
            snapshot.netMarginPct >= 20.0 -> 92
            snapshot.netMarginPct >= 12.0 -> 80
            snapshot.netMarginPct >= 5.0 -> 64
            snapshot.netMarginPct >= 0.0 -> 48
            else -> 25
        }
        dims.add(
            dimension(
                key = "PROFITABILITY",
                title = "Profitability & Margins",
                score = profScore,
                weight = 15,
                formula = "Net Margin % = (Revenue - Refunds - COGS - Expenses) / Revenue",
                evidence = if (profScore == null) "0 completed sales recorded" else "Gross ${String.format("%.1f", snapshot.grossMarginPct)}%, Net ${String.format("%.1f", snapshot.netMarginPct)}%",
                action = if ((profScore ?: 100) < 65) "Audit high-discount SKUs and operating expenses." else "Maintain margin discipline across top categories."
            )
        )

        // 2. Liquidity & Working Capital (15%)
        val liqScore = if (products.isEmpty() && snapshot.completedSalesCount == 0) null else when {
            snapshot.workingCapitalEstimateMinor > snapshot.accountsPayableMinor * 2L -> 88
            snapshot.workingCapitalEstimateMinor > 0L -> 74
            snapshot.workingCapitalEstimateMinor == 0L -> 55
            else -> 32
        }
        dims.add(
            dimension(
                key = "LIQUIDITY",
                title = "Liquidity & Working Capital",
                score = liqScore,
                weight = 15,
                formula = "Working Capital = Inventory Cost + Accounts Receivable - Accounts Payable",
                evidence = "AR=${snapshot.accountsReceivableMinor}, AP=${snapshot.accountsPayableMinor}",
                action = if (snapshot.accountsReceivableMinor > snapshot.accountsPayableMinor) "Follow up overdue customer receivables." else "Keep supplier payables balanced with cash inflow."
            )
        )

        // 3. Inventory Health (15%) — evaluate stock-tracked products only (exclude SERVICE items)
        val activeStockProducts = products.filter { it.isActive && !it.isService }
        val lowOrOut = activeStockProducts.count { it.stockQty <= it.minStockLevel }
        val invScore = if (activeStockProducts.isEmpty()) null else {
            val quarantinedOrDamaged = activeStockProducts.count { it.isQuarantined || it.damagedQty > 0L || it.expiredQty > 0L }
            val healthyRatio = 1.0 - ((lowOrOut + quarantinedOrDamaged * 0.5) / activeStockProducts.size.coerceAtLeast(1))
            (healthyRatio * 100.0).roundToInt().coerceIn(20, 98)
        }
        dims.add(
            dimension(
                key = "INVENTORY_HEALTH",
                title = "Inventory Health",
                score = invScore,
                weight = 15,
                formula = "Healthy SKU Ratio excluding stockouts, low stock, damaged & quarantined items (services excluded)",
                evidence = if (activeStockProducts.isEmpty()) "0 stock-tracked SKUs" else "${activeStockProducts.size} active stock SKUs ($lowOrOut low/out)",
                action = if ((invScore ?: 100) < 70) "Review Autonomous Replenishment recommendations." else "Stock levels align cleanly with safety thresholds."
            )
        )

        // 4. Sales Performance (10%)
        val salesScore = if (sales.isEmpty()) null else {
            val completionRate = snapshot.completedSalesCount.toDouble() / sales.size.coerceAtLeast(1)
            ((completionRate * 75.0) + minOf(25.0, snapshot.completedSalesCount * 2.5)).roundToInt().coerceIn(25, 98)
        }
        dims.add(
            dimension(
                key = "SALES_PERFORMANCE",
                title = "Sales Performance",
                score = salesScore,
                weight = 10,
                formula = "Completed sale conversion rate & volume activity",
                evidence = "${snapshot.completedSalesCount} completed of ${sales.size} total transactions",
                action = "Convert held quotes/carts and grow repeat buyer frequency."
            )
        )

        // 5. Operational Efficiency (10%)
        val opScore = if (cashSessions.isEmpty() && offlinePendingCount == 0 && sales.isEmpty()) null else {
            val penalty = (offlinePendingCount * 8) + cashSessions.count { abs(it.varianceMinor) > 0L } * 10
            (94 - penalty).coerceIn(30, 96)
        }
        dims.add(
            dimension(
                key = "OPERATIONAL_EFFICIENCY",
                title = "Operational Efficiency",
                score = opScore,
                weight = 10,
                formula = "100 - Offline Backlog Penalty - Shift Variance Penalty",
                evidence = "$offlinePendingCount pending offline queue items, ${cashSessions.size} shifts",
                action = if (offlinePendingCount > 0) "Sync pending offline queue items to cloud ledger." else "Keep shift close discipline consistent."
            )
        )

        // 6. Payment Reconciliation (10%)
        val payScore = if (payments.isEmpty()) null else {
            val confirmed = payments.count { it.status == "CONFIRMED" }
            ((confirmed * 100.0) / payments.size).roundToInt().coerceIn(20, 100)
        }
        dims.add(
            dimension(
                key = "PAYMENT_RECONCILIATION",
                title = "Payment Reconciliation",
                score = payScore,
                weight = 10,
                formula = "Confirmed Payments / Total Payment Records",
                evidence = "${payments.count { it.status == "CONFIRMED" }} / ${payments.size} payments confirmed",
                action = "Verify pending mobile money / card settlement references."
            )
        )

        // 7. Procurement Reliability (5%)
        val procScore = if (purchases.isEmpty()) null else {
            val received = purchases.count { it.status == "RECEIVED" }
            val active = purchases.count { it.status != "CANCELLED" }.coerceAtLeast(1)
            (50 + (received * 50.0 / active)).roundToInt().coerceIn(30, 100)
        }
        dims.add(
            dimension(
                key = "PROCUREMENT_RELIABILITY",
                title = "Procurement Reliability",
                score = procScore,
                weight = 5,
                formula = "PO Receipt Completion Ratio",
                evidence = "${purchases.count { it.status == "RECEIVED" }} received of ${purchases.size} POs",
                action = "Close open Purchase Orders promptly on goods receipt."
            )
        )

        // 8. Financial Control (10%)
        val balancedJournals = journals.count { it.totalDebitMinor == it.totalCreditMinor && it.totalDebitMinor > 0L }
        val ctrlScore = if (journals.isEmpty() && cashSessions.isEmpty()) null else {
            val jScore = if (journals.isNotEmpty()) (balancedJournals * 100.0 / journals.size) else 80.0
            jScore.roundToInt().coerceIn(25, 100)
        }
        dims.add(
            dimension(
                key = "FINANCIAL_CONTROL",
                title = "Financial Control",
                score = ctrlScore,
                weight = 10,
                formula = "Balanced Double-Entry Journal Integrity & Shift Control",
                evidence = "$balancedJournals / ${journals.size} balanced GL journal entries",
                action = "Ensure every shift closes with counted cash variance review."
            )
        )

        // 9. Data Quality (5%) — services require SKU + selling price; physical products also require purchase cost
        val activeCatalog = products.filter { it.isActive }
        val completeSkus = activeCatalog.count {
            it.sku.isNotBlank() && it.sellingPriceMinor > 0L && (it.isService || it.purchasePriceMinor > 0L)
        }
        val dqScore = if (activeCatalog.isEmpty()) null else {
            ((completeSkus * 100.0) / activeCatalog.size).roundToInt().coerceIn(20, 100)
        }
        dims.add(
            dimension(
                key = "DATA_QUALITY",
                title = "Catalog & Data Quality",
                score = dqScore,
                weight = 5,
                formula = "SKUs with complete code, selling price & cost basis (products only)",
                evidence = "$completeSkus / ${activeCatalog.size} complete SKUs",
                action = "Fill missing purchase costs on stock products so margin and COGS analytics remain exact."
            )
        )

        // 10. Compliance & Tax Readiness (5%)
        val compScore = if (business == null) null else {
            var pts = 40
            if (business.tinNumber.isNotBlank()) pts += 25
            if (business.address.isNotBlank() && business.phone.isNotBlank()) pts += 20
            if (business.taxRateBps > 0L) pts += 15
            pts.coerceIn(20, 100)
        }
        dims.add(
            dimension(
                key = "COMPLIANCE",
                title = "Compliance & Tax Readiness",
                score = compScore,
                weight = 5,
                formula = "Business TIN/Tax ID, Address, Phone & Tax Rate configuration completeness",
                evidence = if (business?.tinNumber.isNullOrBlank()) "TIN / Tax ID not yet entered" else "TIN configured (${business?.tinNumber})",
                action = "Verify TIN/VAT settings before fiscal export."
            )
        )

        val scoredDims = dims.filter { it.score != null }
        val totalWeight = scoredDims.sumOf { it.weightPct }
        val overall = if (scoredDims.size < 3 || totalWeight == 0) {
            null
        } else {
            val weighted = scoredDims.sumOf { (it.score ?: 0) * it.weightPct }
            (weighted.toDouble() / totalWeight.toDouble()).roundToInt().coerceIn(0, 100)
        }
        val confidence = ((scoredDims.size * 100.0) / dims.size).roundToInt()
        val grade = when {
            overall == null -> "Insufficient Data"
            overall >= 85 -> "Grade A — Resilient"
            overall >= 70 -> "Grade B — Healthy"
            overall >= 50 -> "Grade C — Watch"
            else -> "Grade D — Action Required"
        }

        return BusinessHealthEvaluation(
            overallScore = overall,
            gradeLabel = grade,
            confidencePct = confidence,
            dimensions = dims
        )
    }

    private fun dimension(
        key: String,
        title: String,
        score: Int?,
        weight: Int,
        formula: String,
        evidence: String,
        action: String
    ): HealthDimensionScore {
        val status = when {
            score == null -> "INSUFFICIENT_DATA"
            score >= 82 -> "STRONG"
            score >= 65 -> "HEALTHY"
            score >= 45 -> "WATCH"
            else -> "CRITICAL"
        }
        return HealthDimensionScore(
            key = key,
            title = title,
            score = score,
            weightPct = weight,
            statusLabel = status,
            formulaDescription = formula,
            evidenceSummary = evidence,
            recommendedAction = action
        )
    }
}

package space.altavox.domain.engines

import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.RiskAlert
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.domain.security.SecurityEventSignal
import space.altavox.domain.security.SecurityMonitorEngine
import kotlin.math.abs

/**
 * Engine 03: Profit Protection System.
 * Evaluates explainable financial and operational risk rules over persisted records.
 * Frames findings objectively as variance/policy review alerts without blaming staff.
 */
object ProfitProtectionEngine {

    fun evaluateRisks(
        business: Business?,
        sales: List<Sale>,
        refunds: List<RefundRecord>,
        payments: List<PaymentRecord>,
        cashSessions: List<CashSession>,
        products: List<Product>,
        stockMovements: List<StockMovement>,
        purchases: List<PurchaseOrder>,
        securitySignals: List<SecurityEventSignal> = emptyList(),
        hashVerification: HashChainVerificationResult? = null
    ): List<RiskAlert> {
        if (business == null) return emptyList()
        val currency = business.currency.ifBlank { "TZS" }
        val maxDiscountPct = business.profitAlertMaxDiscountPct.coerceIn(1L, 90L)
        val minMarginPct = business.profitAlertMinMarginPct.coerceIn(0L, 80L)
        val maxCashVarianceMinor = business.profitAlertCashVarianceMinor.coerceAtLeast(1000L)

        val alerts = mutableListOf<RiskAlert>()

        // 1. Excessive discount & negative margin on sales
        sales.filter { it.status == "COMPLETED" }.forEach { sale ->
            if (sale.subtotalMinor > 0L) {
                val discountPct = (sale.discountMinor * 100.0) / sale.subtotalMinor
                if (discountPct > maxDiscountPct) {
                    alerts.add(
                        RiskAlert(
                            id = "risk_disc_${sale.id}",
                            businessId = business.id,
                            branchId = sale.branchId,
                            category = "EXCESSIVE_DISCOUNT",
                            severity = if (discountPct >= maxDiscountPct * 1.5) "CRITICAL" else "WARNING",
                            title = "Discount Exceeded Policy (${String.format("%.1f", discountPct)}%)",
                            explanation = "Receipt ${sale.receiptNumber} applied ${MoneyFormatter.format(sale.discountMinor, currency)} discount above ${maxDiscountPct}% policy threshold.",
                            evidenceSummary = "Subtotal ${MoneyFormatter.format(sale.subtotalMinor, currency)} vs Discount ${MoneyFormatter.format(sale.discountMinor, currency)}",
                            referenceType = "SALE",
                            referenceId = sale.id,
                            estimatedImpactMinor = sale.discountMinor
                        )
                    )
                }
            }
            val netRev = sale.totalMinor - sale.refundedMinor
            val grossMargin = netRev - sale.costOfGoodsMinor
            if (netRev > 0L && sale.costOfGoodsMinor > 0L) {
                val marginPct = (grossMargin * 100.0) / netRev
                if (grossMargin < 0L) {
                    alerts.add(
                        RiskAlert(
                            id = "risk_neg_margin_${sale.id}",
                            businessId = business.id,
                            branchId = sale.branchId,
                            category = "NEGATIVE_MARGIN",
                            severity = "CRITICAL",
                            title = "Below-Cost Sale Detected (${sale.receiptNumber})",
                            explanation = "Sale generated negative gross margin (${MoneyFormatter.format(grossMargin, currency)}). Review unit cost or override.",
                            evidenceSummary = "Net ${MoneyFormatter.format(netRev, currency)} vs COGS ${MoneyFormatter.format(sale.costOfGoodsMinor, currency)}",
                            referenceType = "SALE",
                            referenceId = sale.id,
                            estimatedImpactMinor = abs(grossMargin)
                        )
                    )
                } else if (marginPct < minMarginPct) {
                    alerts.add(
                        RiskAlert(
                            id = "risk_low_margin_${sale.id}",
                            businessId = business.id,
                            branchId = sale.branchId,
                            category = "MARGIN_EROSION",
                            severity = "WARNING",
                            title = "Low Margin Sale (${String.format("%.1f", marginPct)}%)",
                            explanation = "Receipt ${sale.receiptNumber} fell below minimum margin target of $minMarginPct%.",
                            evidenceSummary = "Gross Profit ${MoneyFormatter.format(grossMargin, currency)}",
                            referenceType = "SALE",
                            referenceId = sale.id,
                            estimatedImpactMinor = ((netRev * minMarginPct) / 100L) - grossMargin
                        )
                    )
                }
            }
        }

        // 2. Cash session variances requiring audit verification
        cashSessions.filter { it.status == "CLOSED" && abs(it.varianceMinor) >= maxCashVarianceMinor }
            .forEach { session ->
                alerts.add(
                    RiskAlert(
                        id = "risk_cash_${session.id}",
                        businessId = business.id,
                        branchId = session.branchId,
                        category = "CASH_VARIANCE",
                        severity = if (abs(session.varianceMinor) >= maxCashVarianceMinor * 3) "CRITICAL" else "WARNING",
                        title = "Cash Drawer Variance (${session.terminalName})",
                        explanation = "Shift close recorded ${MoneyFormatter.format(session.varianceMinor, currency)} variance between expected and counted cash.",
                        evidenceSummary = "Expected ${MoneyFormatter.format(session.expectedClosingMinor, currency)}, Counted ${MoneyFormatter.format(session.actualClosingMinor, currency)}",
                        referenceType = "CASH_SESSION",
                        referenceId = session.id,
                        estimatedImpactMinor = abs(session.varianceMinor)
                    )
                )
            }

        // 3. Unreconciled / pending verification mobile money or card payments
        payments.filter { it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED" }
            .forEach { pay ->
                alerts.add(
                    RiskAlert(
                        id = "risk_pay_${pay.id}",
                        businessId = business.id,
                        branchId = pay.branchId,
                        category = "UNRECONCILED_PAYMENT",
                        severity = "WARNING",
                        title = "Unreconciled ${pay.method} Payment",
                        explanation = "Receipt ${pay.receiptNumber} (${MoneyFormatter.format(pay.amountMinor, currency)}) requires settlement confirmation against provider statement.",
                        evidenceSummary = "Ref: ${pay.providerRef.ifBlank { "No reference" }} | Status: ${pay.status}",
                        referenceType = "PAYMENT",
                        referenceId = pay.id,
                        estimatedImpactMinor = pay.amountMinor
                    )
                )
            }

        // 4. Negative stock adjustments & damaged/expired write-offs (Shrinkage verification)
        val productCosts = products.associateBy { it.id }
        stockMovements.filter {
            (it.type == "ADJUSTMENT" || it.type == "DAMAGED" || it.type == "EXPIRED") && it.quantityDelta < 0L
        }.forEach { mov ->
            val unitCost = productCosts[mov.productId]?.purchasePriceMinor ?: 0L
            val lossMinor = abs(mov.quantityDelta) * unitCost
            if (abs(mov.quantityDelta) >= 5L || lossMinor >= maxCashVarianceMinor) {
                alerts.add(
                    RiskAlert(
                        id = "risk_shrink_${mov.id}",
                        businessId = business.id,
                        branchId = mov.branchId,
                        category = "STOCK_SHRINKAGE",
                        severity = if (lossMinor >= maxCashVarianceMinor * 2) "CRITICAL" else "WARNING",
                        title = "Inventory Shrinkage / Write-off (${mov.productName})",
                        explanation = "${abs(mov.quantityDelta)} units removed via ${mov.type}. Reason: ${mov.reason.ifBlank { "Not specified" }}.",
                        evidenceSummary = "Prev ${mov.previousQty} -> New ${mov.newQty} | Est cost ${MoneyFormatter.format(lossMinor, currency)}",
                        referenceType = "STOCK_MOVEMENT",
                        referenceId = mov.id,
                        estimatedImpactMinor = lossMinor
                    )
                )
            }
        }

        // 5. High refund ratio check
        val totalGrossSalesMinor = sales.filter { it.status == "COMPLETED" || it.status == "REFUNDED" || it.status == "PARTIALLY_REFUNDED" }
            .sumOf { it.totalMinor }
        val totalRefundsMinor = refunds.sumOf { it.amountMinor }
        if (totalGrossSalesMinor > 0L && (totalRefundsMinor * 100.0 / totalGrossSalesMinor) > 8.0) {
            alerts.add(
                RiskAlert(
                    id = "risk_refund_rate",
                    businessId = business.id,
                    branchId = "",
                    category = "EXCESSIVE_REFUNDS",
                    severity = "WARNING",
                    title = "Elevated Refund Ratio (${String.format("%.1f", (totalRefundsMinor * 100.0 / totalGrossSalesMinor))}%)",
                    explanation = "Refund volume (${MoneyFormatter.format(totalRefundsMinor, currency)}) exceeds 8% of gross sales.",
                    evidenceSummary = "${refunds.size} refund records recorded",
                    referenceType = "REFUNDS",
                    referenceId = business.id,
                    estimatedImpactMinor = totalRefundsMinor
                )
            )
        }

        // 6. Supplier cost spike vs catalog purchase price
        purchases.filter { it.status != "CANCELLED" }.forEach { po ->
            po.items.forEach { item ->
                val pid = item["productId"]?.toString().orEmpty()
                val poUnitCost = (item["unitCostMinor"] as? Number)?.toLong() ?: 0L
                val catalogCost = productCosts[pid]?.purchasePriceMinor ?: 0L
                if (catalogCost > 0L && poUnitCost > (catalogCost * 1.15)) {
                    val spikePct = ((poUnitCost - catalogCost) * 100.0) / catalogCost
                    alerts.add(
                        RiskAlert(
                            id = "risk_cost_${po.id}_$pid",
                            businessId = business.id,
                            branchId = po.branchId,
                            category = "COST_SPIKE",
                            severity = "INFO",
                            title = "Supplier Price Increase (+${String.format("%.0f", spikePct)}%)",
                            explanation = "${po.poNumber} billed ${item["productName"]} at ${MoneyFormatter.format(poUnitCost, currency)} vs baseline cost ${MoneyFormatter.format(catalogCost, currency)}.",
                            evidenceSummary = "Supplier: ${po.supplierName}",
                            referenceType = "PURCHASE",
                            referenceId = po.id,
                            estimatedImpactMinor = poUnitCost - catalogCost
                        )
                    )
                }
            }
        }

        alerts.addAll(
            SecurityMonitorEngine.evaluateSecurityRisks(
                business = business,
                sales = sales,
                refunds = refunds,
                stockMovements = stockMovements,
                securitySignals = securitySignals,
                hashVerification = hashVerification,
                timezoneId = business.timezone.ifBlank { "Africa/Dar_es_Salaam" }
            )
        )

        return alerts.sortedWith(
            compareBy<RiskAlert> {
                when (it.severity) {
                    "CRITICAL" -> 0
                    "WARNING" -> 1
                    else -> 2
                }
            }.thenByDescending { it.estimatedImpactMinor }
        )
    }
}

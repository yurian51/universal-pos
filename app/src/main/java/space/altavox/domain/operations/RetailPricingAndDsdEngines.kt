package space.altavox.domain.operations

// ---------------------------------------------------------------------------
// UNQ-05: Case vs. Single Unit Mixed Pricing & Bottle/Crate Deposit Engine
// ---------------------------------------------------------------------------

data class CasePricingConfig(
    val unitsPerCase: Int,
    val singleUnitPriceMinor: Long,
    val casePriceMinor: Long,
    val unitDepositMinor: Long = 0L,
    val caseDepositMinor: Long = 0L
)

data class MixedUnitBreakdown(
    val fullCases: Int,
    val looseUnits: Int,
    val goodsSubtotalMinor: Long,
    val depositSubtotalMinor: Long,
    val grandTotalMinor: Long,
    val savingsVsSingleMinor: Long
)

object CaseUnitPricingEngine {
    /**
     * Splits a total unit quantity into the optimal mix of full cases + loose units using
     * integer minor-unit math (zero floating-point drift). Never raises total above loose pricing.
     */
    fun calculateOptimalMix(totalUnits: Int, config: CasePricingConfig): MixedUnitBreakdown {
        require(totalUnits >= 0) { "Total units cannot be negative." }
        require(config.unitsPerCase >= 1) { "Units per case must be at least 1." }
        require(config.singleUnitPriceMinor >= 0L && config.casePriceMinor >= 0L) { "Prices cannot be negative." }
        require(config.unitDepositMinor >= 0L && config.caseDepositMinor >= 0L) { "Deposits cannot be negative." }

        val allSingleGoods = Math.multiplyExact(totalUnits.toLong(), config.singleUnitPriceMinor)
        val allSingleDeposit = Math.multiplyExact(totalUnits.toLong(), config.unitDepositMinor)

        val caseIsCheaper = config.casePriceMinor <= Math.multiplyExact(config.unitsPerCase.toLong(), config.singleUnitPriceMinor)
        if (!caseIsCheaper || totalUnits < config.unitsPerCase || config.unitsPerCase == 1) {
            return MixedUnitBreakdown(
                fullCases = 0,
                looseUnits = totalUnits,
                goodsSubtotalMinor = allSingleGoods,
                depositSubtotalMinor = allSingleDeposit,
                grandTotalMinor = Math.addExact(allSingleGoods, allSingleDeposit),
                savingsVsSingleMinor = 0L
            )
        }

        val fullCases = totalUnits / config.unitsPerCase
        val looseUnits = totalUnits % config.unitsPerCase
        val goodsSubtotal = Math.addExact(
            Math.multiplyExact(fullCases.toLong(), config.casePriceMinor),
            Math.multiplyExact(looseUnits.toLong(), config.singleUnitPriceMinor)
        )
        val depositSubtotal = Math.addExact(
            Math.multiplyExact(fullCases.toLong(), config.caseDepositMinor),
            Math.multiplyExact(looseUnits.toLong(), config.unitDepositMinor)
        )
        return MixedUnitBreakdown(
            fullCases = fullCases,
            looseUnits = looseUnits,
            goodsSubtotalMinor = goodsSubtotal,
            depositSubtotalMinor = depositSubtotal,
            grandTotalMinor = Math.addExact(goodsSubtotal, depositSubtotal),
            savingsVsSingleMinor = (allSingleGoods - goodsSubtotal).coerceAtLeast(0L)
        )
    }
}

// ---------------------------------------------------------------------------
// UNQ-04: Direct Store Delivery (DSD) Receiving & Vendor Allowance Engine
// ---------------------------------------------------------------------------

data class DsdLineInput(
    val sku: String,
    val orderedQty: Int,
    val deliveredQty: Int,
    val damagedQty: Int = 0,
    val invoiceUnitCostMinor: Long,
    val offInvoiceAllowancePerUnitMinor: Long = 0L,
    val flatPromoAllowanceMinor: Long = 0L
)

data class DsdLineSettlement(
    val sku: String,
    val acceptedQty: Int,
    val varianceQty: Int,
    val grossGoodsMinor: Long,
    val totalAllowanceMinor: Long,
    val netPayableMinor: Long,
    val hasDiscrepancy: Boolean
)

data class DsdReceivingSummary(
    val lines: List<DsdLineSettlement>,
    val grossTotalMinor: Long,
    val totalAllowanceMinor: Long,
    val netPayableMinor: Long,
    val discrepancyCount: Int
)

object DsdReceivingEngine {
    /**
     * Computes accepted units (delivered - damaged), shortage/overage variances, and vendor
     * allowances (off-invoice + flat promo) strictly on accepted stock using integer math.
     */
    fun settleDelivery(lines: List<DsdLineInput>): DsdReceivingSummary {
        if (lines.isEmpty()) {
            return DsdReceivingSummary(emptyList(), 0L, 0L, 0L, 0)
        }
        val settled = lines.map { line ->
            require(line.orderedQty >= 0 && line.deliveredQty >= 0 && line.damagedQty >= 0) {
                "DSD quantities cannot be negative."
            }
            require(line.invoiceUnitCostMinor >= 0L && line.offInvoiceAllowancePerUnitMinor >= 0L && line.flatPromoAllowanceMinor >= 0L) {
                "DSD cost and allowance values cannot be negative."
            }
            val acceptedQty = (line.deliveredQty - line.damagedQty).coerceAtLeast(0)
            val varianceQty = acceptedQty - line.orderedQty
            val grossMinor = Math.multiplyExact(acceptedQty.toLong(), line.invoiceUnitCostMinor)
            val unitAllowMinor = Math.multiplyExact(acceptedQty.toLong(), line.offInvoiceAllowancePerUnitMinor)
            val totalAllow = Math.addExact(unitAllowMinor, line.flatPromoAllowanceMinor).coerceAtMost(grossMinor)
            val netMinor = grossMinor - totalAllow
            val hasDiscrepancy = varianceQty != 0 || line.damagedQty > 0

            DsdLineSettlement(
                sku = line.sku,
                acceptedQty = acceptedQty,
                varianceQty = varianceQty,
                grossGoodsMinor = grossMinor,
                totalAllowanceMinor = totalAllow,
                netPayableMinor = netMinor,
                hasDiscrepancy = hasDiscrepancy
            )
        }
        return DsdReceivingSummary(
            lines = settled,
            grossTotalMinor = settled.fold(0L) { acc, it -> Math.addExact(acc, it.grossGoodsMinor) },
            totalAllowanceMinor = settled.fold(0L) { acc, it -> Math.addExact(acc, it.totalAllowanceMinor) },
            netPayableMinor = settled.fold(0L) { acc, it -> Math.addExact(acc, it.netPayableMinor) },
            discrepancyCount = settled.count { it.hasDiscrepancy }
        )
    }
}

// ---------------------------------------------------------------------------
// UNQ-08: Revenue-Scaled Starter Billing Bracket Calculator (Configurable)
// ---------------------------------------------------------------------------

data class BillingBracket(
    val tierName: String,
    val maxMonthlyRevenueInclusiveMinor: Long?, // null = uncapped top tier
    val monthlyFeeMinor: Long
)

data class BillingBracketQuote(
    val tierName: String,
    val monthlyFeeMinor: Long,
    val isFreeStarter: Boolean,
    val remainingHeadroomMinor: Long?
)

object SaasTierBillingEngine {
    /**
     * Evaluates a configurable revenue-scaled pricing schedule (inspired by Tebi's low-friction
     * starter model). Does NOT hardcode commercial prices or charge any customer.
     */
    fun evaluateQuote(monthlyGrossRevenueMinor: Long, brackets: List<BillingBracket>): BillingBracketQuote {
        require(monthlyGrossRevenueMinor >= 0L) { "Monthly revenue cannot be negative." }
        require(brackets.isNotEmpty()) { "At least one billing bracket must be configured." }

        val sorted = brackets.sortedBy { it.maxMonthlyRevenueInclusiveMinor ?: Long.MAX_VALUE }
        val matched = sorted.firstOrNull {
            it.maxMonthlyRevenueInclusiveMinor == null || monthlyGrossRevenueMinor <= it.maxMonthlyRevenueInclusiveMinor
        } ?: sorted.last()

        val headroom = matched.maxMonthlyRevenueInclusiveMinor?.let { (it - monthlyGrossRevenueMinor).coerceAtLeast(0L) }
        return BillingBracketQuote(
            tierName = matched.tierName,
            monthlyFeeMinor = matched.monthlyFeeMinor.coerceAtLeast(0L),
            isFreeStarter = matched.monthlyFeeMinor <= 0L,
            remainingHeadroomMinor = headroom
        )
    }
}

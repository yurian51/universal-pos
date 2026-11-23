package com.example.domain.finance

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.min

private val CALC_MC: MathContext = MathContext.DECIMAL128
private val BD_TEN_THOUSAND: BigDecimal = BigDecimal(10_000L)
private val BD_ONE_HUNDRED: BigDecimal = BigDecimal(100L)

/** Tax can be calculated as a rate or as a fixed amount for each sold unit. */
enum class TaxCalculationType { PERCENTAGE, FIXED_AMOUNT }

private fun BigDecimal.toSafeMinor(): Long = this.setScale(0, RoundingMode.HALF_UP)
    .coerceIn(BigDecimal.ZERO, BigDecimal.valueOf(Long.MAX_VALUE)).toLong()

private fun safeAdd(a: Long, b: Long): Long = BigDecimal.valueOf(a).add(BigDecimal.valueOf(b)).toSafeMinor()
private fun safeMultiply(a: Long, b: Long): Long = BigDecimal.valueOf(a).multiply(BigDecimal.valueOf(b)).toSafeMinor()
private fun safeSum(values: Iterable<Long>): Long = values.fold(0L, ::safeAdd)

data class CartItem(
    val productId: String,
    val name: String,
    val sku: String,
    val unit: String,
    val qty: Long,
    val availableStock: Long,
    val unitCostMinor: Long,
    val unitPriceMinor: Long,
    val lineDiscountMinor: Long = 0L,
    val taxRateBps: Long = 1800L,
    val taxCalculationType: TaxCalculationType = TaxCalculationType.PERCENTAGE,
    /** Fixed tax charged per sold unit, in the currency minor unit (e.g. cents). */
    val fixedTaxMinorPerUnit: Long = 0L,
    val taxEnabled: Boolean = true,
    val isSecondaryUnit: Boolean = false,
    val unitConversionFactor: Long = 1L,
    val secondaryUnitName: String = "",
    val isService: Boolean = false,
    val requiresPrescription: Boolean = false,
    val expiryDateIso: String = ""
) {
    val grossLineMinor: Long get() = safeMultiply(max(0L, unitPriceMinor), max(0L, qty))
    val netLineMinor: Long get() = max(0L, grossLineMinor - min(max(0L, lineDiscountMinor), grossLineMinor))
    val lineTaxMinor: Long
        get() {
            if (!taxEnabled || netLineMinor <= 0L) return 0L
            return when (taxCalculationType) {
                TaxCalculationType.PERCENTAGE -> if (taxRateBps <= 0L) 0L else BigDecimal.valueOf(netLineMinor)
                    .multiply(BigDecimal.valueOf(taxRateBps.coerceAtLeast(0L)), CALC_MC)
                    .divide(BD_TEN_THOUSAND, 0, RoundingMode.HALF_UP).toSafeMinor()
                TaxCalculationType.FIXED_AMOUNT -> safeMultiply(fixedTaxMinorPerUnit.coerceAtLeast(0L), qty.coerceAtLeast(0L))
            }
        }
    val lineCostMinor: Long get() = safeMultiply(max(0L, unitCostMinor), max(0L, qty))
}

data class SaleTotals(
    val subtotalMinor: Long,
    val lineDiscountsMinor: Long,
    val cartDiscountMinor: Long,
    val totalDiscountMinor: Long,
    val taxableAmountMinor: Long,
    val taxMinor: Long,
    val totalMinor: Long,
    val costOfGoodsMinor: Long,
    val additionalChargeMinor: Long = 0L,
    val additionalChargeLabel: String = "",
    val roundOffMinor: Long = 0L
)

data class SplitPaymentEntry(
    val method: PaymentMethod,
    val amountMinor: Long,
    val reference: String = ""
)

data class PaymentAllocationResult(
    val paidMinor: Long,
    val balanceDueMinor: Long,
    val changeDueMinor: Long,
    val isFullyCovered: Boolean
)

/**
 * Decimal-safe POS financial calculator backed by java.math.BigDecimal (RoundingMode.HALF_UP).
 */
object PosCalculator {

    fun calculateSaleTotals(
        items: List<CartItem>,
        cartDiscountMinor: Long = 0L,
        cartDiscountPercent: Int = 0,
        taxInclusivePricing: Boolean = false,
        additionalChargeMinor: Long = 0L,
        additionalChargeLabel: String = "",
        roundOffStep: Long = 0L
    ): SaleTotals {
        val grossSubtotal = safeSum(items.map { it.grossLineMinor })
        val lineDiscounts = safeSum(items.map { min(max(0L, it.lineDiscountMinor), it.grossLineMinor) })
        val afterLineDiscounts = max(0L, grossSubtotal - lineDiscounts)

        val percentDiscount = if (cartDiscountPercent > 0 && afterLineDiscounts > 0L) {
            BigDecimal.valueOf(afterLineDiscounts)
                .multiply(BigDecimal.valueOf(min(cartDiscountPercent, 100).toLong()), CALC_MC)
                .divide(BD_ONE_HUNDRED, 0, RoundingMode.HALF_UP)
                .toSafeMinor()
        } else {
            0L
        }
        val cappedCartDiscount = min(afterLineDiscounts, safeAdd(max(0L, cartDiscountMinor), percentDiscount))
        val afterAllDiscounts = max(0L, afterLineDiscounts - cappedCartDiscount)

        val ratioBd: BigDecimal = if (afterLineDiscounts <= 0L) {
            BigDecimal.ZERO
        } else {
            BigDecimal.valueOf(afterAllDiscounts)
                .divide(BigDecimal.valueOf(afterLineDiscounts), CALC_MC)
        }

        val taxableAmount: Long
        val taxMinor: Long
        val baseTotalMinor: Long

        if (taxInclusivePricing) {
            var rawInclusiveTaxSum = BigDecimal.ZERO
            for (item in items) {
                if (item.taxEnabled && item.netLineMinor > 0L) {
                    val lineTax = when (item.taxCalculationType) {
                        TaxCalculationType.PERCENTAGE -> if (item.taxRateBps <= 0L) BigDecimal.ZERO else {
                            val rateBd = BigDecimal.valueOf(item.taxRateBps)
                            val denom = BD_TEN_THOUSAND.add(rateBd, CALC_MC)
                            BigDecimal.valueOf(item.netLineMinor).multiply(ratioBd, CALC_MC)
                                .multiply(rateBd, CALC_MC).divide(denom, CALC_MC)
                        }
                        TaxCalculationType.FIXED_AMOUNT -> BigDecimal.valueOf(safeMultiply(item.fixedTaxMinorPerUnit.coerceAtLeast(0L), item.qty.coerceAtLeast(0L)))
                            .multiply(ratioBd, CALC_MC)
                    }
                    rawInclusiveTaxSum = rawInclusiveTaxSum.add(lineTax, CALC_MC)
                }
            }
            taxMinor = rawInclusiveTaxSum
                .setScale(0, RoundingMode.HALF_UP)
                .toSafeMinor()
                .coerceIn(0L, afterAllDiscounts)
            taxableAmount = max(0L, afterAllDiscounts - taxMinor)
            baseTotalMinor = afterAllDiscounts
        } else {
            // Proportional tax across taxable items after cart-level discount using exact decimal ratio
            var rawExclusiveTaxSum = BigDecimal.ZERO
            for (item in items) {
                if (item.taxEnabled && item.netLineMinor > 0L) {
                    val lineTax = when (item.taxCalculationType) {
                        TaxCalculationType.PERCENTAGE -> if (item.taxRateBps <= 0L) BigDecimal.ZERO else BigDecimal.valueOf(item.netLineMinor)
                            .multiply(BigDecimal.valueOf(item.taxRateBps), CALC_MC).divide(BD_TEN_THOUSAND, CALC_MC)
                        TaxCalculationType.FIXED_AMOUNT -> BigDecimal.valueOf(safeMultiply(item.fixedTaxMinorPerUnit.coerceAtLeast(0L), item.qty.coerceAtLeast(0L)))
                    }
                    rawExclusiveTaxSum = rawExclusiveTaxSum.add(lineTax, CALC_MC)
                }
            }
            taxMinor = if (afterLineDiscounts <= 0L) {
                0L
            } else {
                rawExclusiveTaxSum
                    .multiply(ratioBd, CALC_MC)
                    .setScale(0, RoundingMode.HALF_UP)
                    .toSafeMinor()
                    .coerceAtLeast(0L)
            }
            taxableAmount = afterAllDiscounts
            baseTotalMinor = safeAdd(taxableAmount, taxMinor)
        }

        val safeExtra = max(0L, additionalChargeMinor)
        val preRoundTotal = safeAdd(baseTotalMinor, safeExtra)
        val roundOffMinor = if (roundOffStep > 1L && preRoundTotal > 0L) {
            val rounded = BigDecimal.valueOf(preRoundTotal).add(BigDecimal.valueOf(roundOffStep / 2L))
                .divide(BigDecimal.valueOf(roundOffStep), 0, RoundingMode.DOWN)
                .multiply(BigDecimal.valueOf(roundOffStep)).toSafeMinor()
            rounded - preRoundTotal
        } else {
            0L
        }
        val finalTotalMinor = max(0L, safeAdd(preRoundTotal, roundOffMinor))
        val cogsMinor = safeSum(items.map { it.lineCostMinor })

        return SaleTotals(
            subtotalMinor = grossSubtotal,
            lineDiscountsMinor = lineDiscounts,
            cartDiscountMinor = cappedCartDiscount,
            totalDiscountMinor = lineDiscounts + cappedCartDiscount,
            taxableAmountMinor = taxableAmount,
            taxMinor = taxMinor,
            totalMinor = finalTotalMinor,
            costOfGoodsMinor = cogsMinor,
            additionalChargeMinor = safeExtra,
            additionalChargeLabel = additionalChargeLabel.trim(),
            roundOffMinor = roundOffMinor
        )
    }

    fun calculatePayments(
        totalDueMinor: Long,
        payments: List<SplitPaymentEntry>
    ): PaymentAllocationResult {
        val validPaid = safeSum(payments.filter { it.amountMinor > 0L }.map { it.amountMinor })
        val balanceDue = if (totalDueMinor <= 0L) 0L else (BigDecimal.valueOf(totalDueMinor).subtract(BigDecimal.valueOf(validPaid)).coerceAtLeast(BigDecimal.ZERO)).toSafeMinor()
        val changeDue = if (validPaid <= totalDueMinor) 0L else BigDecimal.valueOf(validPaid).subtract(BigDecimal.valueOf(totalDueMinor)).toSafeMinor()
        return PaymentAllocationResult(
            paidMinor = validPaid,
            balanceDueMinor = balanceDue,
            changeDueMinor = changeDue,
            isFullyCovered = validPaid >= totalDueMinor && totalDueMinor > 0L
        )
    }

    fun maxRefundableAmount(totalMinor: Long, alreadyRefundedMinor: Long): Long {
        return max(0L, totalMinor - max(0L, alreadyRefundedMinor))
    }

    fun isRefundValid(requestedMinor: Long, totalMinor: Long, alreadyRefundedMinor: Long): Boolean {
        if (requestedMinor <= 0L) return false
        return requestedMinor <= maxRefundableAmount(totalMinor, alreadyRefundedMinor)
    }

    fun calculateCashVariance(
        openingMinor: Long,
        cashSalesMinor: Long,
        cashInMinor: Long,
        cashOutMinor: Long,
        actualClosingMinor: Long
    ): Pair<Long, Long> {
        val reconciliation = CashDrawerReconciliationEngine.calculate(
            openingMinor, cashSalesMinor, cashInMinor, cashOutMinor, actualClosingMinor
        )
        return reconciliation.expectedClosingMinor to reconciliation.varianceMinor
    }

    fun grossProfit(revenueMinor: Long, cogsMinor: Long, refundedMinor: Long): Long {
        return (revenueMinor - refundedMinor) - cogsMinor
    }

    fun netProfit(grossProfitMinor: Long, expensesMinor: Long): Long {
        return grossProfitMinor - expensesMinor
    }

    /**
     * Exact integer secondary-unit stock deduction:
     * totalAvailable = currentPrimaryQty * factor + currentRemainder
     * remaining = totalAvailable - deductSecondaryQty
     * Returns Pair(newPrimaryQty, newSecondaryRemainder).
     */
    fun calculateSecondaryStockDeduction(
        currentPrimaryQty: Long,
        currentRemainder: Long,
        factor: Long,
        deductSecondaryQty: Long
    ): Pair<Long, Long> {
        val safeFactor = factor.coerceAtLeast(1L)
        val safeRemainder = currentRemainder.coerceIn(0L, safeFactor - 1L)
        val totalUnits = (currentPrimaryQty.coerceAtLeast(0L) * safeFactor) + safeRemainder
        val remainingUnits = (totalUnits - deductSecondaryQty.coerceAtLeast(0L)).coerceAtLeast(0L)
        return (remainingUnits / safeFactor) to (remainingUnits % safeFactor)
    }
}

data class LoanInstallmentPlan(
    val installmentNumber: Int,
    val dueDateIso: String,
    val emiMinor: Long,
    val principalMinor: Long,
    val interestMinor: Long,
    val closingBalanceMinor: Long,
    val status: String = "PENDING"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "installmentNumber" to installmentNumber,
        "dueDateIso" to dueDateIso,
        "emiMinor" to emiMinor,
        "principalMinor" to principalMinor,
        "interestMinor" to interestMinor,
        "closingBalanceMinor" to closingBalanceMinor,
        "status" to status
    )
}

object LoanEmiEngine {
    /**
     * Decimal-safe amortization generator for both Loan Taken and Loan Given accounts.
     */
    fun generateSchedule(
        principalMinor: Long,
        annualInterestBps: Long,
        tenureMonths: Int,
        startDateIso: String
    ): List<LoanInstallmentPlan> {
        val safePrincipal = principalMinor.coerceAtLeast(0L)
        val safeTenure = tenureMonths.coerceIn(1, 360)
        if (safePrincipal == 0L) return emptyList()

        val startDate = runCatching { java.time.LocalDate.parse(startDateIso) }
            .getOrElse { java.time.LocalDate.now() }

        val monthlyRate = if (annualInterestBps <= 0L) {
            BigDecimal.ZERO
        } else {
            BigDecimal.valueOf(annualInterestBps)
                .divide(BigDecimal(120_000L), CALC_MC) // bps -> decimal / 12 months
        }

        val computedEmi = if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.valueOf(safePrincipal)
                .divide(BigDecimal.valueOf(safeTenure.toLong()), 0, RoundingMode.HALF_UP)
                .toSafeMinor()
                .coerceAtLeast(1L)
        } else {
            val onePlusR = BigDecimal.ONE.add(monthlyRate, CALC_MC)
            val powN = onePlusR.pow(safeTenure, CALC_MC)
            val numer = BigDecimal.valueOf(safePrincipal).multiply(monthlyRate, CALC_MC).multiply(powN, CALC_MC)
            val denom = powN.subtract(BigDecimal.ONE, CALC_MC)
            if (denom.compareTo(BigDecimal.ZERO) <= 0) {
                safePrincipal / safeTenure
            } else {
                numer.divide(denom, 0, RoundingMode.HALF_UP).toSafeMinor().coerceAtLeast(1L)
            }
        }

        var remaining = safePrincipal
        val schedule = mutableListOf<LoanInstallmentPlan>()
        for (i in 1..safeTenure) {
            if (remaining <= 0L) break
            val interest = if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
                0L
            } else {
                BigDecimal.valueOf(remaining).multiply(monthlyRate, CALC_MC)
                    .setScale(0, RoundingMode.HALF_UP).toSafeMinor()
            }
            val isLast = i == safeTenure || remaining + interest <= computedEmi
            val principalPart = if (isLast) remaining else (computedEmi - interest).coerceIn(0L, remaining)
            val emiAmount = principalPart + interest
            remaining = max(0L, remaining - principalPart)
            schedule.add(
                LoanInstallmentPlan(
                    installmentNumber = i,
                    dueDateIso = startDate.plusMonths(i.toLong()).toString(),
                    emiMinor = emiAmount,
                    principalMinor = principalPart,
                    interestMinor = interest,
                    closingBalanceMinor = remaining,
                    status = "PENDING"
                )
            )
        }
        return schedule
    }
}

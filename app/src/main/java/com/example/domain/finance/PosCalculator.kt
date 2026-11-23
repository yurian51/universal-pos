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
    val requiresPrescription: Boolean = false,
    val expiryDateIso: String = "",
    /** False for billable services: they contribute revenue/cost but never reserve or deduct stock. */
    val inventoryTracked: Boolean = true
) {
    val grossLineMinor: Long get() = safeMultiply(max(0L, unitPriceMinor), max(0L, qty))
    val netLineMinor: Long get() = max(0L, grossLineMinor - min(max(0L, lineDiscountMinor), grossLineMinor))
    val lineTaxMinor: Long
        get() {
            if (netLineMinor <= 0L) return 0L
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
                if (item.netLineMinor > 0L) {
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
                if (item.netLineMinor > 0L) {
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
}

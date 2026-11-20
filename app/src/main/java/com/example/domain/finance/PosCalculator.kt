package com.example.domain.finance

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.min

private val CALC_MC: MathContext = MathContext.DECIMAL128
private val BD_TEN_THOUSAND: BigDecimal = BigDecimal(10_000L)
private val BD_ONE_HUNDRED: BigDecimal = BigDecimal(100L)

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
    val requiresPrescription: Boolean = false,
    val expiryDateIso: String = ""
) {
    val grossLineMinor: Long get() = max(0L, unitPriceMinor * qty)
    val netLineMinor: Long get() = max(0L, grossLineMinor - min(lineDiscountMinor, grossLineMinor))
    val lineTaxMinor: Long
        get() {
            if (netLineMinor <= 0L || taxRateBps <= 0L) return 0L
            return BigDecimal.valueOf(netLineMinor)
                .multiply(BigDecimal.valueOf(taxRateBps), CALC_MC)
                .divide(BD_TEN_THOUSAND, 0, RoundingMode.HALF_UP)
                .toLong()
        }
    val lineCostMinor: Long get() = max(0L, unitCostMinor * qty)
}

data class SaleTotals(
    val subtotalMinor: Long,
    val lineDiscountsMinor: Long,
    val cartDiscountMinor: Long,
    val totalDiscountMinor: Long,
    val taxableAmountMinor: Long,
    val taxMinor: Long,
    val totalMinor: Long,
    val costOfGoodsMinor: Long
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
        taxInclusivePricing: Boolean = false
    ): SaleTotals {
        val grossSubtotal = items.sumOf { it.grossLineMinor }
        val lineDiscounts = items.sumOf { min(it.lineDiscountMinor, it.grossLineMinor) }
        val afterLineDiscounts = max(0L, grossSubtotal - lineDiscounts)

        val percentDiscount = if (cartDiscountPercent > 0 && afterLineDiscounts > 0L) {
            BigDecimal.valueOf(afterLineDiscounts)
                .multiply(BigDecimal.valueOf(min(cartDiscountPercent, 100).toLong()), CALC_MC)
                .divide(BD_ONE_HUNDRED, 0, RoundingMode.HALF_UP)
                .toLong()
        } else {
            0L
        }
        val cappedCartDiscount = min(afterLineDiscounts, max(0L, cartDiscountMinor) + percentDiscount)
        val afterAllDiscounts = max(0L, afterLineDiscounts - cappedCartDiscount)

        val ratioBd: BigDecimal = if (afterLineDiscounts <= 0L) {
            BigDecimal.ZERO
        } else {
            BigDecimal.valueOf(afterAllDiscounts)
                .divide(BigDecimal.valueOf(afterLineDiscounts), CALC_MC)
        }

        val taxableAmount: Long
        val taxMinor: Long
        val totalMinor: Long

        if (taxInclusivePricing) {
            var rawInclusiveTaxSum = BigDecimal.ZERO
            for (item in items) {
                if (item.taxRateBps > 0L && item.netLineMinor > 0L) {
                    val rateBd = BigDecimal.valueOf(item.taxRateBps)
                    val denom = BD_TEN_THOUSAND.add(rateBd, CALC_MC)
                    val lineTax = BigDecimal.valueOf(item.netLineMinor)
                        .multiply(ratioBd, CALC_MC)
                        .multiply(rateBd, CALC_MC)
                        .divide(denom, CALC_MC)
                    rawInclusiveTaxSum = rawInclusiveTaxSum.add(lineTax, CALC_MC)
                }
            }
            taxMinor = rawInclusiveTaxSum
                .setScale(0, RoundingMode.HALF_UP)
                .toLong()
                .coerceIn(0L, afterAllDiscounts)
            taxableAmount = max(0L, afterAllDiscounts - taxMinor)
            totalMinor = afterAllDiscounts
        } else {
            // Proportional tax across taxable items after cart-level discount using exact decimal ratio
            var rawExclusiveTaxSum = BigDecimal.ZERO
            for (item in items) {
                if (item.taxRateBps > 0L && item.netLineMinor > 0L) {
                    val lineTax = BigDecimal.valueOf(item.netLineMinor)
                        .multiply(BigDecimal.valueOf(item.taxRateBps), CALC_MC)
                        .divide(BD_TEN_THOUSAND, CALC_MC)
                    rawExclusiveTaxSum = rawExclusiveTaxSum.add(lineTax, CALC_MC)
                }
            }
            taxMinor = if (afterLineDiscounts <= 0L) {
                0L
            } else {
                rawExclusiveTaxSum
                    .multiply(ratioBd, CALC_MC)
                    .setScale(0, RoundingMode.HALF_UP)
                    .toLong()
                    .coerceAtLeast(0L)
            }
            taxableAmount = afterAllDiscounts
            totalMinor = taxableAmount + taxMinor
        }

        val cogsMinor = items.sumOf { it.lineCostMinor }

        return SaleTotals(
            subtotalMinor = grossSubtotal,
            lineDiscountsMinor = lineDiscounts,
            cartDiscountMinor = cappedCartDiscount,
            totalDiscountMinor = lineDiscounts + cappedCartDiscount,
            taxableAmountMinor = taxableAmount,
            taxMinor = taxMinor,
            totalMinor = totalMinor,
            costOfGoodsMinor = cogsMinor
        )
    }

    fun calculatePayments(
        totalDueMinor: Long,
        payments: List<SplitPaymentEntry>
    ): PaymentAllocationResult {
        val validPaid = payments.filter { it.amountMinor > 0L }.sumOf { it.amountMinor }
        val balanceDue = max(0L, totalDueMinor - validPaid)
        val changeDue = max(0L, validPaid - totalDueMinor)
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
        val expected = openingMinor + cashSalesMinor + cashInMinor - cashOutMinor
        val variance = actualClosingMinor - expected
        return expected to variance
    }

    fun grossProfit(revenueMinor: Long, cogsMinor: Long, refundedMinor: Long): Long {
        return (revenueMinor - refundedMinor) - cogsMinor
    }

    fun netProfit(grossProfitMinor: Long, expensesMinor: Long): Long {
        return grossProfitMinor - expensesMinor
    }
}

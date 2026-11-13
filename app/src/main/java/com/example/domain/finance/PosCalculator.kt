package com.example.domain.finance

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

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
    val lineTaxMinor: Long get() = ((netLineMinor * taxRateBps) / 10_000.0).roundToLong()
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

        val percentDiscount = if (cartDiscountPercent > 0) {
            ((afterLineDiscounts * min(cartDiscountPercent, 100)) / 100.0).roundToLong()
        } else {
            0L
        }
        val cappedCartDiscount = min(afterLineDiscounts, max(0L, cartDiscountMinor) + percentDiscount)
        val afterAllDiscounts = max(0L, afterLineDiscounts - cappedCartDiscount)

        val ratio = if (afterLineDiscounts <= 0L) 0.0 else afterAllDiscounts.toDouble() / afterLineDiscounts.toDouble()
        val taxableAmount: Long
        val taxMinor: Long
        val totalMinor: Long

        if (taxInclusivePricing) {
            val rawInclusiveTax = items.sumOf { item ->
                if (item.taxRateBps <= 0L || item.netLineMinor <= 0L) 0.0
                else (item.netLineMinor * ratio) * (item.taxRateBps.toDouble() / (10_000.0 + item.taxRateBps.toDouble()))
            }
            taxMinor = rawInclusiveTax.roundToLong().coerceIn(0L, afterAllDiscounts)
            taxableAmount = max(0L, afterAllDiscounts - taxMinor)
            totalMinor = afterAllDiscounts
        } else {
            // Proportional tax across taxable items after cart-level discount
            val rawItemTax = items.sumOf { it.lineTaxMinor }
            taxMinor = if (afterLineDiscounts <= 0L) {
                0L
            } else {
                (rawItemTax * ratio).roundToLong()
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

package space.altavox.domain.finance

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.min
import space.altavox.domain.model.RefundRecord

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
    val expiryDateIso: String = "",
    val barcode: String = "",
    val fractionalQty: BigDecimal? = null,
    val lineDiscountPercent: Int = 0,
    val discountAppliedBy: String = "",
    val isPriceOverridden: Boolean = false,
    val originalUnitPriceMinor: Long = unitPriceMinor,
    val lineId: String = productId
) {
    val effectiveQty: BigDecimal
        get() = (fractionalQty ?: BigDecimal.valueOf(max(0L, qty))).let {
            if (it.compareTo(BigDecimal.ZERO) < 0) BigDecimal.ZERO else it
        }

    val effectiveStockUnitsForDeduction: Long
        get() = effectiveQty.setScale(0, RoundingMode.CEILING).toSafeMinor()

    val grossLineMinor: Long
        get() = BigDecimal.valueOf(max(0L, unitPriceMinor))
            .multiply(effectiveQty, CALC_MC)
            .setScale(0, RoundingMode.HALF_UP)
            .toSafeMinor()

    val effectiveLineDiscountMinor: Long
        get() {
            val fixed = max(0L, lineDiscountMinor)
            val pctAmt = if (lineDiscountPercent > 0 && grossLineMinor > 0L) {
                BigDecimal.valueOf(grossLineMinor)
                    .multiply(BigDecimal.valueOf(min(lineDiscountPercent, 100).toLong()), CALC_MC)
                    .divide(BD_ONE_HUNDRED, 0, RoundingMode.HALF_UP)
                    .toSafeMinor()
            } else 0L
            return min(grossLineMinor, safeAdd(fixed, pctAmt))
        }

    val netLineMinor: Long get() = max(0L, grossLineMinor - effectiveLineDiscountMinor)

    val lineTaxMinor: Long
        get() {
            if (!taxEnabled || netLineMinor <= 0L) return 0L
            return when (taxCalculationType) {
                TaxCalculationType.PERCENTAGE -> if (taxRateBps <= 0L) 0L else BigDecimal.valueOf(netLineMinor)
                    .multiply(BigDecimal.valueOf(taxRateBps.coerceAtLeast(0L)), CALC_MC)
                    .divide(BD_TEN_THOUSAND, 0, RoundingMode.HALF_UP).toSafeMinor()
                TaxCalculationType.FIXED_AMOUNT -> BigDecimal.valueOf(fixedTaxMinorPerUnit.coerceAtLeast(0L))
                    .multiply(effectiveQty, CALC_MC)
                    .setScale(0, RoundingMode.HALF_UP)
                    .toSafeMinor()
            }
        }

    val lineCostMinor: Long
        get() = BigDecimal.valueOf(max(0L, unitCostMinor))
            .multiply(effectiveQty, CALC_MC)
            .setScale(0, RoundingMode.HALF_UP)
            .toSafeMinor()
}

data class DiscountBreakdown(
    val manualMinor: Long = 0L,
    val manualPercent: Int = 0,
    val promoCode: String = "",
    val promoMinor: Long = 0L,
    val promoPercent: Int = 0,
    val loyaltyPointsUsed: Long = 0L,
    val loyaltyMinor: Long = 0L
)

object DiscountEngine {
    fun totalMinor(baseMinor: Long, breakdown: DiscountBreakdown): Long {
        val base = baseMinor.coerceAtLeast(0L)
        fun percent(amount: Long, percent: Int): Long = BigDecimal.valueOf(amount.coerceAtLeast(0L))
            .multiply(BigDecimal.valueOf(percent.coerceIn(0, 100).toLong()))
            .divide(BD_ONE_HUNDRED, 0, RoundingMode.HALF_UP)
            .toSafeMinor()
        val requested = listOf(
            breakdown.manualMinor.coerceAtLeast(0L),
            percent(base, breakdown.manualPercent),
            breakdown.promoMinor.coerceAtLeast(0L),
            percent(base, breakdown.promoPercent),
            breakdown.loyaltyMinor.coerceAtLeast(0L)
        ).fold(BigDecimal.ZERO) { total, value -> total.add(BigDecimal.valueOf(value)) }
        return requested.min(BigDecimal.valueOf(base)).toLong()
    }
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
    val isFullyCovered: Boolean,
    val nonCashOverpaymentMinor: Long = 0L,
    val isOverpaymentBlocked: Boolean = false,
    val cashTenderedMinor: Long = 0L,
    val nonCashPaidMinor: Long = 0L,
    val creditChargeMinor: Long = 0L,
    val settledCashAndNonCashMinor: Long = 0L
)

/**
 * Decimal-safe POS financial calculator backed by java.math.BigDecimal (RoundingMode.HALF_UP).
 *
 * Canonical Order of Calculation:
 * 1. Gross line amount = unitPriceMinor * effectiveQty
 * 2. Line discount (fixed and/or %) -> Net line amount
 * 3. Bill/cart discount (% and/or fixed) applied proportionally across lines after line discounts
 * 4. Taxes (Percentage VAT or Fixed per-unit levy; inclusive extraction or exclusive addition)
 * 5. Additional charges (shipping / packaging / service fees)
 * 6. Explicit round-off to configured step (nearest 1, 10, 50, 100 TZS — never silent)
 * 7. Grand total = preRoundTotal + roundOffMinor
 */
sealed interface SecondaryStockDeductionResult {
    data class Ok(val newPrimaryQty: Long, val newSecondaryRemainder: Long) : SecondaryStockDeductionResult
    data class InsufficientStock(val availableSecondaryQty: Long, val requestedSecondaryQty: Long) : SecondaryStockDeductionResult
    data class InvalidInput(val reason: String) : SecondaryStockDeductionResult
}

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
        val lineDiscounts = safeSum(items.map { it.effectiveLineDiscountMinor })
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
                        TaxCalculationType.FIXED_AMOUNT -> BigDecimal.valueOf(item.fixedTaxMinorPerUnit.coerceAtLeast(0L))
                            .multiply(item.effectiveQty, CALC_MC)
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
            // Exclusive tax is rounded HALF_UP per line, then summed. This matches line-tax
            // receipts without cart discounts and keeps cart totals consistent with the line breakdown.
            val exclusiveLineTaxes = items.map { item ->
                if (!item.taxEnabled || item.netLineMinor <= 0L || afterLineDiscounts <= 0L) {
                    0L
                } else {
                    val unroundedLineTax = when (item.taxCalculationType) {
                        TaxCalculationType.PERCENTAGE -> if (item.taxRateBps <= 0L) BigDecimal.ZERO else {
                            BigDecimal.valueOf(item.netLineMinor)
                                .multiply(BigDecimal.valueOf(item.taxRateBps), CALC_MC)
                                .divide(BD_TEN_THOUSAND, CALC_MC)
                        }
                        TaxCalculationType.FIXED_AMOUNT -> BigDecimal.valueOf(item.fixedTaxMinorPerUnit.coerceAtLeast(0L))
                            .multiply(item.effectiveQty, CALC_MC)
                    }
                    unroundedLineTax
                        .multiply(ratioBd, CALC_MC)
                        .setScale(0, RoundingMode.HALF_UP)
                        .toSafeMinor()
                        .coerceAtLeast(0L)
                }
            }
            taxMinor = safeSum(exclusiveLineTaxes)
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
        val validEntries = payments.filter { it.amountMinor > 0L }
        val creditCharge = safeSum(validEntries.filter { it.method == PaymentMethod.CUSTOMER_CREDIT }.map { it.amountMinor })
        val nonCashCollected = safeSum(
            validEntries
                .filter { it.method != PaymentMethod.CASH && it.method != PaymentMethod.CUSTOMER_CREDIT }
                .map { it.amountMinor }
        )
        val nonCashPaidAll = safeAdd(nonCashCollected, creditCharge)
        val cashPaid = safeSum(validEntries.filter { it.method == PaymentMethod.CASH }.map { it.amountMinor })
        val collectedGross = safeAdd(nonCashCollected, cashPaid)
        val totalCoveredWithCredit = safeAdd(collectedGross, creditCharge)

        val nonCashExcess = if (totalDueMinor <= 0L) nonCashPaidAll else max(0L, nonCashPaidAll - totalDueMinor)
        val remainingAfterNonCashAndCredit = max(0L, totalDueMinor - nonCashPaidAll)
        val cashChange = if (cashPaid <= remainingAfterNonCashAndCredit) 0L else {
            BigDecimal.valueOf(cashPaid).subtract(BigDecimal.valueOf(remainingAfterNonCashAndCredit)).toSafeMinor()
        }
        val collectedNet = min(totalDueMinor.coerceAtLeast(0L), collectedGross)
        val balanceDue = if (totalDueMinor <= 0L) 0L else max(0L, totalDueMinor - collectedNet)
        val overpaymentBlocked = nonCashExcess > 0L

        return PaymentAllocationResult(
            paidMinor = if (creditCharge > 0L) collectedNet else collectedGross,
            balanceDueMinor = balanceDue,
            changeDueMinor = cashChange,
            isFullyCovered = totalCoveredWithCredit >= totalDueMinor && totalDueMinor > 0L && !overpaymentBlocked,
            nonCashOverpaymentMinor = nonCashExcess,
            isOverpaymentBlocked = overpaymentBlocked,
            cashTenderedMinor = cashPaid,
            nonCashPaidMinor = nonCashPaidAll,
            creditChargeMinor = creditCharge,
            settledCashAndNonCashMinor = collectedNet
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

    fun grossProfit(
        revenueMinor: Long,
        cogsMinor: Long,
        refundedMinor: Long,
        cogsReturnedMinor: Long = 0L
    ): Long {
        val adjustedCogs = (cogsMinor.coerceAtLeast(0L) - cogsReturnedMinor.coerceAtLeast(0L)).coerceAtLeast(0L)
        return (revenueMinor - refundedMinor) - adjustedCogs
    }

    fun cogsReturnedMinor(refunds: Iterable<RefundRecord>, saleIds: Set<String>? = null): Long = safeSum(
        refunds.asSequence()
            .filter { saleIds == null || it.saleId in saleIds }
            .flatMap { it.returnedItems.asSequence() }
            .filter { (it["disposition"] as? String)?.equals("SELLABLE", ignoreCase = true) == true }
            .map { item ->
                val unitCostMinor = (item["unitCostMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val returnedQty = (item["returnedQty"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                safeMultiply(unitCostMinor, returnedQty)
            }
            .asIterable()
    )

    fun netProfit(grossProfitMinor: Long, expensesMinor: Long): Long {
        return grossProfitMinor - expensesMinor
    }

    /**
     * Calculates an exact secondary-unit deduction without mutating or clamping stock.
     * Invalid quantities/factors are reported as InvalidInput; an otherwise valid request
     * larger than available stock is reported as InsufficientStock for the caller to handle.
     */
    fun calculateSecondaryStockDeduction(
        currentPrimaryQty: Long,
        currentRemainder: Long,
        factor: Long,
        deductSecondaryQty: Long
    ): SecondaryStockDeductionResult {
        if (factor <= 0L) return SecondaryStockDeductionResult.InvalidInput("Unit conversion factor must be positive.")
        if (currentPrimaryQty < 0L || currentRemainder < 0L || currentRemainder >= factor || deductSecondaryQty < 0L) {
            return SecondaryStockDeductionResult.InvalidInput("Stock quantities and remainder must be non-negative and within the unit factor.")
        }

        val availableUnits = try {
            Math.addExact(Math.multiplyExact(currentPrimaryQty, factor), currentRemainder)
        } catch (_: ArithmeticException) {
            return SecondaryStockDeductionResult.InvalidInput("Available stock exceeds the supported quantity range.")
        }
        if (deductSecondaryQty > availableUnits) {
            return SecondaryStockDeductionResult.InsufficientStock(availableUnits, deductSecondaryQty)
        }

        val remainingUnits = availableUnits - deductSecondaryQty
        return SecondaryStockDeductionResult.Ok(
            newPrimaryQty = remainingUnits / factor,
            newSecondaryRemainder = remainingUnits % factor
        )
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
        require(tenureMonths in 1..360) { "Loan tenure must be between 1 and 360 months." }
        val startDate = try {
            java.time.LocalDate.parse(startDateIso)
        } catch (exception: java.time.format.DateTimeParseException) {
            throw IllegalArgumentException("Loan start date must be a valid ISO date (YYYY-MM-DD).", exception)
        }

        val safePrincipal = principalMinor.coerceAtLeast(0L)
        val safeTenure = tenureMonths
        if (safePrincipal == 0L) return emptyList()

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

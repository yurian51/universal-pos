package space.altavox.domain.finance

import java.math.BigDecimal
import java.math.RoundingMode

enum class CostEntryMode {
    UNIT_COST,
    TOTAL_BATCH_COST
}

/**
 * Resolves unit purchase cost from either a per-unit price or a total batch cost,
 * and flags suspicious entries where unit cost exceeds selling price on multi-unit stock.
 */
object PurchaseCostCalculator {
    fun resolveUnitCostMinor(
        enteredAmountMinor: Long,
        quantity: Long,
        mode: CostEntryMode
    ): Long {
        val safeAmount = enteredAmountMinor.coerceAtLeast(0L)
        return when (mode) {
            CostEntryMode.UNIT_COST -> safeAmount
            CostEntryMode.TOTAL_BATCH_COST -> {
                if (quantity <= 0L) 0L
                else BigDecimal.valueOf(safeAmount)
                    .divide(BigDecimal.valueOf(quantity), 0, RoundingMode.HALF_UP)
                    .toLong()
            }
        }
    }

    fun suggestUnitCostFromBatchTotal(totalCostMinor: Long, quantity: Long): Long =
        resolveUnitCostMinor(totalCostMinor, quantity, CostEntryMode.TOTAL_BATCH_COST)

    fun isSuspiciousBatchTotalCost(
        unitCostMinor: Long,
        sellingPriceMinor: Long,
        stockQty: Long
    ): Boolean = stockQty > 1L && sellingPriceMinor > 0L && unitCostMinor > sellingPriceMinor
}

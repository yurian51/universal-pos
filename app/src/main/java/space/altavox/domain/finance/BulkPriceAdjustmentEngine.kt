package space.altavox.domain.finance

import space.altavox.domain.model.Product
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Deterministic, minor-unit-safe price adjustment rules shared by inventory bulk actions.
 */
object BulkPriceAdjustmentEngine {
    const val MIN_PERCENT_CHANGE = -99.0
    const val MAX_PERCENT_CHANGE = 500.0

    fun adjustMinor(amountMinor: Long, percentageChange: Double): Long {
        require(percentageChange.isFinite() && percentageChange in MIN_PERCENT_CHANGE..MAX_PERCENT_CHANGE) {
            "Price adjustment must be between -99% and +500%"
        }
        val multiplier = BigDecimal.ONE.add(
            BigDecimal.valueOf(percentageChange).divide(BigDecimal.valueOf(100L))
        )
        return BigDecimal.valueOf(amountMinor.coerceAtLeast(0L))
            .multiply(multiplier)
            .setScale(0, RoundingMode.HALF_UP)
            .min(BigDecimal.valueOf(Long.MAX_VALUE))
            .longValueExact()
            .coerceAtLeast(0L)
    }

    fun adjustProduct(product: Product, percentageChange: Double): Product {
        return product.copy(
            sellingPriceMinor = adjustMinor(product.sellingPriceMinor, percentageChange),
            wholesalePriceMinor = adjustMinor(product.wholesalePriceMinor, percentageChange),
            mrpMinor = if (product.mrpMinor > 0L) adjustMinor(product.mrpMinor, percentageChange) else 0L
        )
    }
}

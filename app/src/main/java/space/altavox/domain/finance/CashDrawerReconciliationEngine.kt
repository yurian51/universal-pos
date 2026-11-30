package space.altavox.domain.finance

import java.math.BigInteger

/**
 * Validates and reconciles a physical cash drawer using integer minor units.
 * Rejects corrupt/negative inputs and arithmetic overflow instead of silently wrapping.
 */
data class CashDrawerReconciliation(
    val expectedClosingMinor: Long,
    val actualClosingMinor: Long,
    val varianceMinor: Long
) {
    val shortageMinor: Long get() = if (varianceMinor < 0L) -varianceMinor else 0L
    val overageMinor: Long get() = if (varianceMinor > 0L) varianceMinor else 0L
    val isBalanced: Boolean get() = varianceMinor == 0L
}

object CashDrawerReconciliationEngine {
    private val maxLong = BigInteger.valueOf(Long.MAX_VALUE)

    fun calculate(
        openingMinor: Long,
        cashSalesMinor: Long,
        cashInMinor: Long,
        cashOutMinor: Long,
        actualClosingMinor: Long
    ): CashDrawerReconciliation {
        require(openingMinor >= 0L) { "Opening float cannot be negative." }
        require(cashSalesMinor >= 0L) { "Cash sales cannot be negative." }
        require(cashInMinor >= 0L) { "Cash In cannot be negative." }
        require(cashOutMinor >= 0L) { "Cash Out cannot be negative." }
        require(actualClosingMinor >= 0L) { "Counted cash cannot be negative." }

        val expected = BigInteger.valueOf(openingMinor)
            .add(BigInteger.valueOf(cashSalesMinor))
            .add(BigInteger.valueOf(cashInMinor))
            .subtract(BigInteger.valueOf(cashOutMinor))

        require(expected.signum() >= 0) { "Cash Out exceeds the available drawer balance." }
        require(expected <= maxLong) { "Expected drawer balance exceeds the supported amount." }

        val variance = BigInteger.valueOf(actualClosingMinor).subtract(expected)
        require(variance >= BigInteger.valueOf(Long.MIN_VALUE) && variance <= maxLong) {
            "Cash variance exceeds the supported amount."
        }

        return CashDrawerReconciliation(
            expectedClosingMinor = expected.toLong(),
            actualClosingMinor = actualClosingMinor,
            varianceMinor = variance.toLong()
        )
    }
}

package com.example.domain.finance

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Locale

data class CurrencyConversionResult(
    val sourceAmountMinor: Long,
    val sourceCurrency: String,
    val targetAmountMinor: Long,
    val targetCurrency: String,
    val rateUsed: BigDecimal,
    val roundingDeltaMinor: Long
)

/**
 * Decimal-safe multi-currency FX rate parser and minor-unit converter.
 * Supports East African (TZS, KES, UGX, RWF, BIF) and international (USD, EUR, GBP, ZAR) currencies.
 */
object CurrencyExchangeEngine {
    private val mc = MathContext.DECIMAL128

    /**
     * Parses rates formatted like "1 USD = 2650 TZS, 1 KES = 20.5 TZS" into (Pair<BASE, QUOTE> -> rate).
     */
    fun parseFxRatesSummary(summary: String): Map<Pair<String, String>, BigDecimal> {
        if (summary.isBlank()) return emptyMap()
        val result = linkedMapOf<Pair<String, String>, BigDecimal>()
        val regex = Regex("""(\d+(?:\.\d+)?)\s*([A-Za-z]{3})\s*=\s*(\d+(?:\.\d+)?)\s*([A-Za-z]{3})""")
        regex.findAll(summary).forEach { m ->
            val lhsAmt = m.groupValues[1].toBigDecimalOrNull() ?: return@forEach
            val base = m.groupValues[2].uppercase(Locale.US)
            val rhsAmt = m.groupValues[3].toBigDecimalOrNull() ?: return@forEach
            val quote = m.groupValues[4].uppercase(Locale.US)
            if (lhsAmt > BigDecimal.ZERO && rhsAmt > BigDecimal.ZERO) {
                val unitRate = rhsAmt.divide(lhsAmt, mc)
                result[base to quote] = unitRate
                result[quote to base] = BigDecimal.ONE.divide(unitRate, mc)
            }
        }
        return result
    }

    /**
     * Converts minor units between [fromCurrency] and [toCurrency] using exact BigDecimal scale math.
     */
    fun convertMinorUnits(
        amountMinor: Long,
        fromCurrency: String,
        toCurrency: String,
        fxRateBaseToQuote: BigDecimal
    ): CurrencyConversionResult {
        val src = fromCurrency.uppercase(Locale.US)
        val dst = toCurrency.uppercase(Locale.US)
        if (src == dst || amountMinor == 0L) {
            return CurrencyConversionResult(
                sourceAmountMinor = amountMinor,
                sourceCurrency = src,
                targetAmountMinor = amountMinor,
                targetCurrency = dst,
                rateUsed = BigDecimal.ONE,
                roundingDeltaMinor = 0L
            )
        }
        require(fxRateBaseToQuote > BigDecimal.ZERO) { "FX rate must be positive." }

        val srcDivisor = if (MoneyFormatter.isTwoDecimalCurrency(src)) BigDecimal(100L) else BigDecimal.ONE
        val dstMultiplier = if (MoneyFormatter.isTwoDecimalCurrency(dst)) BigDecimal(100L) else BigDecimal.ONE

        val wholeSource = BigDecimal.valueOf(amountMinor).divide(srcDivisor, mc)
        val exactTargetMinor = wholeSource.multiply(fxRateBaseToQuote, mc).multiply(dstMultiplier, mc)
        val roundedTargetMinor = exactTargetMinor.setScale(0, RoundingMode.HALF_UP).toLong()
        val delta = exactTargetMinor.subtract(BigDecimal.valueOf(roundedTargetMinor), mc)
            .abs()
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()

        return CurrencyConversionResult(
            sourceAmountMinor = amountMinor,
            sourceCurrency = src,
            targetAmountMinor = roundedTargetMinor,
            targetCurrency = dst,
            rateUsed = fxRateBaseToQuote.setScale(6, RoundingMode.HALF_UP),
            roundingDeltaMinor = delta
        )
    }
}

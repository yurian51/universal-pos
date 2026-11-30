package space.altavox.domain.inventory

import java.math.BigInteger

/**
 * A unit's exact rational size relative to the product's stock/base unit.
 *
 * Example: if stock is tracked in sheets, one ream is 500 sheets:
 * UnitDefinition("REAM", "Ream", numeratorToBase = 500, denominatorToBase = 1)
 *
 * Ratios are rational integers (not Double) so conversions remain deterministic.
 */
data class UnitDefinition(
    val code: String,
    val name: String,
    val numeratorToBase: Long,
    val denominatorToBase: Long = 1L,
    val isBaseUnit: Boolean = false
)

sealed interface UnitConversionValidation {
    data object Valid : UnitConversionValidation
    data class Invalid(val reason: String) : UnitConversionValidation
}

/**
 * Shared, business-neutral unit conversion rules for inventory, purchases and sales.
 *
 * Quantity values are persisted as scaled integers. For precision=2, 1.25 units is
 * represented by 125 and quantityScale=100. Conversion rounds HALF_UP exactly once.
 */
object UnitConversionEngine {
    private val ZERO = BigInteger.ZERO
    private val ONE = BigInteger.ONE
    private val LONG_MIN = BigInteger.valueOf(Long.MIN_VALUE)
    private val LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE)

    fun validate(units: List<UnitDefinition>): UnitConversionValidation {
        if (units.isEmpty()) return UnitConversionValidation.Invalid("At least one unit is required.")
        if (units.size > 100) return UnitConversionValidation.Invalid("A product cannot have more than 100 units.")

        val normalizedCodes = mutableSetOf<String>()
        units.forEach { unit ->
            val code = unit.code.trim().uppercase()
            if (!code.matches(Regex("[A-Z0-9_-]{1,24}"))) {
                return UnitConversionValidation.Invalid("Unit code must contain 1–24 letters, numbers, '_' or '-'.")
            }
            if (!normalizedCodes.add(code)) {
                return UnitConversionValidation.Invalid("Unit codes must be unique.")
            }
            if (unit.name.isBlank() || unit.name.trim().length > 60) {
                return UnitConversionValidation.Invalid("Unit name is required and must not exceed 60 characters.")
            }
            if (unit.numeratorToBase <= 0L || unit.denominatorToBase <= 0L) {
                return UnitConversionValidation.Invalid("Unit conversion ratio must be positive.")
            }
            if (unit.isBaseUnit && (unit.numeratorToBase != 1L || unit.denominatorToBase != 1L)) {
                return UnitConversionValidation.Invalid("The base unit must have a 1:1 conversion ratio.")
            }
        }

        if (units.count { it.isBaseUnit } != 1) {
            return UnitConversionValidation.Invalid("Exactly one base unit must be selected.")
        }
        return UnitConversionValidation.Valid
    }

    /**
     * Converts a scaled quantity from [fromCode] into [toCode].
     * Uses BigInteger to avoid intermediate Long overflow and HALF_UP rounding.
     */
    fun convertQuantity(
        quantityScaled: Long,
        fromCode: String,
        toCode: String,
        units: List<UnitDefinition>
    ): Long {
        requireValid(units)
        val from = findUnit(units, fromCode)
        val to = findUnit(units, toCode)
        if (from.code.equals(to.code, ignoreCase = true)) return quantityScaled

        val numerator = BigInteger.valueOf(quantityScaled)
            .multiply(BigInteger.valueOf(from.numeratorToBase))
            .multiply(BigInteger.valueOf(to.denominatorToBase))
        val denominator = BigInteger.valueOf(from.denominatorToBase)
            .multiply(BigInteger.valueOf(to.numeratorToBase))
        return divideHalfUp(numerator, denominator).toExactLong()
    }

    /**
     * Converts a price-per-unit from one unit to another.
     * Example: TZS 30,000 per ream (500 sheets) becomes TZS 60 per sheet.
     */
    fun convertUnitPriceMinor(
        priceMinor: Long,
        fromCode: String,
        toCode: String,
        units: List<UnitDefinition>
    ): Long {
        require(priceMinor >= 0L) { "Unit price cannot be negative." }
        requireValid(units)
        val from = findUnit(units, fromCode)
        val to = findUnit(units, toCode)
        val numerator = BigInteger.valueOf(priceMinor)
            .multiply(BigInteger.valueOf(to.numeratorToBase))
            .multiply(BigInteger.valueOf(from.denominatorToBase))
        val denominator = BigInteger.valueOf(from.numeratorToBase)
            .multiply(BigInteger.valueOf(to.denominatorToBase))
        return divideHalfUp(numerator, denominator).longValueExact()
    }

    private fun findUnit(units: List<UnitDefinition>, code: String): UnitDefinition =
        units.firstOrNull { it.code.trim().equals(code.trim(), ignoreCase = true) }
            ?: throw IllegalArgumentException("Unknown unit code: $code")

    private fun requireValid(units: List<UnitDefinition>) {
        when (val result = validate(units)) {
            UnitConversionValidation.Valid -> Unit
            is UnitConversionValidation.Invalid -> throw IllegalArgumentException(result.reason)
        }
    }

    private fun BigInteger.toExactLong(): Long {
        if (this < LONG_MIN || this > LONG_MAX) {
            throw ArithmeticException("Converted quantity or price exceeds the supported 64-bit range.")
        }
        return toLong()
    }

    private fun divideHalfUp(numerator: BigInteger, denominator: BigInteger): BigInteger {
        require(denominator > ZERO) { "Conversion denominator must be positive." }
        val parts = numerator.divideAndRemainder(denominator)
        if (parts[1].abs().multiply(BigInteger.valueOf(2L)) < denominator) return parts[0]
        return parts[0].add(if (numerator.signum() < 0) ONE.negate() else ONE)
    }
}

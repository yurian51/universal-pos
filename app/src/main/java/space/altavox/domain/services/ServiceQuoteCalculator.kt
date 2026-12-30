package space.altavox.domain.services

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Immutable commercial inputs for a service quotation.
 *
 * All monetary values are stored in the currency's minor unit (for example,
 * cents or TZS minor units). Tax is intentionally excluded: the verified tax
 * engine remains the single authority for tax calculation.
 */
data class ServiceQuoteLine(
    val serviceId: String,
    val description: String,
    val quantity: Long,
    val unitPriceMinor: Long,
    val directCostPerUnitMinor: Long = 0L
)

data class ServiceQuoteTotals(
    val subtotalMinor: Long,
    val discountMinor: Long,
    val totalMinor: Long,
    val directCostMinor: Long,
    val grossProfitMinor: Long,
    val depositMinor: Long,
    val balanceMinor: Long
)

object ServiceQuoteCalculator {
    /**
     * Calculates a quote without mutating inventory, accounting, or payment state.
     * A caller must post an accepted quote through the existing transaction engine.
     */
    fun calculate(
        lines: List<ServiceQuoteLine>,
        discountBasisPoints: Int = 0,
        depositMinor: Long = 0L
    ): ServiceQuoteTotals {
        require(lines.isNotEmpty()) { "A service quote must contain at least one line." }
        require(discountBasisPoints in 0..10_000) { "Discount must be between 0 and 100 percent." }
        require(depositMinor >= 0L) { "Deposit cannot be negative." }

        lines.forEach { line ->
            require(line.serviceId.isNotBlank()) { "Service ID cannot be blank." }
            require(line.description.isNotBlank()) { "Service description cannot be blank." }
            require(line.quantity > 0L) { "Service quantity must be greater than zero." }
            require(line.unitPriceMinor >= 0L) { "Unit selling price cannot be negative." }
            require(line.directCostPerUnitMinor >= 0L) { "Direct unit cost cannot be negative." }
        }

        val subtotal = lines.fold(0L) { total, line ->
            Math.addExact(total, Math.multiplyExact(line.quantity, line.unitPriceMinor))
        }
        val directCost = lines.fold(0L) { total, line ->
            Math.addExact(total, Math.multiplyExact(line.quantity, line.directCostPerUnitMinor))
        }
        val discount = BigDecimal.valueOf(subtotal)
            .multiply(BigDecimal.valueOf(discountBasisPoints.toLong()))
            .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
            .longValueExact()
        val total = Math.subtractExact(subtotal, discount)

        require(depositMinor <= total) { "Deposit cannot exceed the quoted total." }

        return ServiceQuoteTotals(
            subtotalMinor = subtotal,
            discountMinor = discount,
            totalMinor = total,
            directCostMinor = directCost,
            grossProfitMinor = Math.subtractExact(total, directCost),
            depositMinor = depositMinor,
            balanceMinor = Math.subtractExact(total, depositMinor)
        )
    }
}

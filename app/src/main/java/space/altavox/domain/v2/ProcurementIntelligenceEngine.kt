package space.altavox.domain.v2

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

data class ThreeWayMatchLine(
    val sku: String,
    val poQty: Long,
    val poUnitCostMinor: Long,
    val grnQty: Long,
    val invoiceQty: Long,
    val invoiceUnitCostMinor: Long
)

enum class ThreeWayMatchStatus {
    MATCHED_OK,
    HOLD_QTY_DISCREPANCY,
    HOLD_PRICE_DISCREPANCY,
    HOLD_QTY_AND_PRICE_DISCREPANCY
}

data class ThreeWayMatchResult(
    val sku: String,
    val status: ThreeWayMatchStatus,
    val qtyVariance: Long,
    val priceVarianceMinor: Long,
    val totalVarianceMinor: Long
)

data class SupplierPerformanceInput(
    val supplierId: String,
    val supplierName: String,
    val onTimeDeliveries: Int,
    val totalDeliveries: Int,
    val damagedUnits: Long,
    val totalReceivedUnits: Long,
    val quotedUnitPriceMinor: Long,
    val lowestMarketUnitPriceMinor: Long
)

data class SupplierScorecard(
    val supplierId: String,
    val supplierName: String,
    val score0To100: Int,
    val tier: String, // PREFERRED, STANDARD, REVIEW_REQUIRED
    val onTimePct: Int,
    val qualityPct: Int,
    val priceCompetitivenessPct: Int
)

/**
 * Phase 7: Universal Procurement Intelligence engine (3-way match, supplier scoring,
 * and cross-supplier price benchmarking).
 */
object ProcurementIntelligenceEngine {

    fun evaluateThreeWayMatch(
        lines: List<ThreeWayMatchLine>,
        priceToleranceMinor: Long = 0L
    ): List<ThreeWayMatchResult> {
        val tol = priceToleranceMinor.coerceAtLeast(0L)
        return lines.map { line ->
            val qtyMismatch = line.grnQty != line.poQty || line.invoiceQty != line.grnQty
            val priceDiff = line.invoiceUnitCostMinor - line.poUnitCostMinor
            val priceMismatch = abs(priceDiff) > tol
            val qtyVar = line.invoiceQty - line.grnQty
            val totalVar = (line.invoiceQty * line.invoiceUnitCostMinor) - (line.grnQty * line.poUnitCostMinor)
            val status = when {
                qtyMismatch && priceMismatch -> ThreeWayMatchStatus.HOLD_QTY_AND_PRICE_DISCREPANCY
                qtyMismatch -> ThreeWayMatchStatus.HOLD_QTY_DISCREPANCY
                priceMismatch -> ThreeWayMatchStatus.HOLD_PRICE_DISCREPANCY
                else -> ThreeWayMatchStatus.MATCHED_OK
            }
            ThreeWayMatchResult(
                sku = line.sku,
                status = status,
                qtyVariance = qtyVar,
                priceVarianceMinor = priceDiff,
                totalVarianceMinor = totalVar
            )
        }
    }

    fun scoreSuppliers(inputs: List<SupplierPerformanceInput>): List<SupplierScorecard> {
        return inputs.map { s ->
            val onTimePct = if (s.totalDeliveries > 0) {
                ((s.onTimeDeliveries.coerceIn(0, s.totalDeliveries) * 100.0) / s.totalDeliveries).toInt()
            } else 0
            val qualityPct = if (s.totalReceivedUnits > 0L) {
                val good = (s.totalReceivedUnits - s.damagedUnits.coerceAtLeast(0L)).coerceAtLeast(0L)
                BigDecimal.valueOf(good).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(s.totalReceivedUnits), 0, RoundingMode.HALF_UP).toInt()
            } else 0
            val pricePct = if (s.quotedUnitPriceMinor > 0L && s.lowestMarketUnitPriceMinor > 0L) {
                BigDecimal.valueOf(s.lowestMarketUnitPriceMinor).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(s.quotedUnitPriceMinor), 0, RoundingMode.HALF_UP)
                    .toInt().coerceIn(0, 100)
            } else 0

            // Weighted score: 40% on-time, 35% quality, 25% price competitiveness
            val composite = ((onTimePct * 40) + (qualityPct * 35) + (pricePct * 25)) / 100
            val tier = when {
                composite >= 80 -> "PREFERRED"
                composite >= 60 -> "STANDARD"
                else -> "REVIEW_REQUIRED"
            }
            SupplierScorecard(
                supplierId = s.supplierId,
                supplierName = s.supplierName,
                score0To100 = composite.coerceIn(0, 100),
                tier = tier,
                onTimePct = onTimePct,
                qualityPct = qualityPct,
                priceCompetitivenessPct = pricePct
            )
        }.sortedByDescending { it.score0To100 }
    }

    fun rankAlternativeSuppliers(
        quotesBySupplier: Map<String, Long>
    ): List<Pair<String, Long>> = quotesBySupplier
        .filterValues { it > 0L }
        .entries
        .sortedBy { it.value }
        .map { it.key to it.value }
}

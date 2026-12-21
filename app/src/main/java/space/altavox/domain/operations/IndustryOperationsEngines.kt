package space.altavox.domain.operations

import java.math.BigDecimal
import java.math.RoundingMode

// ---------------------------------------------------------------------------
// UNQ-06: Hardware Cut-Length, Board-Foot & Offcut Accounting Engine
// ---------------------------------------------------------------------------

data class CutLengthRequest(
    val sourceStockLengthMm: Long,
    val sourceCostMinor: Long,
    val requestedCutLengthMm: Long,
    val quantity: Int,
    val bladeKerfMm: Long = 3L
)

data class CutLengthAllocation(
    val totalConsumedMm: Long,
    val totalKerfWasteMm: Long,
    val remainingOffcutMm: Long,
    val allocatedCostMinor: Long,
    val offcutValueMinor: Long,
    val fitsSinglePiece: Boolean,
    val piecesRequired: Int
)

object CutLengthEngine {
    /**
     * Exact integer millimeter allocation with kerf allowance and proportional cost-per-mm.
     * Prevents floating-point rounding drift on timber, pipes, cables, and sheet metal.
     */
    fun calculateCutAllocation(request: CutLengthRequest): CutLengthAllocation {
        require(request.sourceStockLengthMm > 0L) { "Source stock length must be positive." }
        require(request.sourceCostMinor >= 0L) { "Source cost cannot be negative." }
        require(request.requestedCutLengthMm > 0L) { "Requested cut length must be positive." }
        require(request.quantity > 0) { "Cut quantity must be positive." }
        require(request.bladeKerfMm >= 0L) { "Blade kerf cannot be negative." }

        val cutSumMm = Math.multiplyExact(request.requestedCutLengthMm, request.quantity.toLong())
        val totalKerfMm = Math.multiplyExact(request.bladeKerfMm, request.quantity.toLong())
        val requiredLengthMm = Math.addExact(cutSumMm, totalKerfMm)
        val fitsSingle = requiredLengthMm <= request.sourceStockLengthMm

        // Compute how many source pieces are needed greedily (without assuming zero-waste gluing).
        val cutsPerPiece = (request.sourceStockLengthMm / (request.requestedCutLengthMm + request.bladeKerfMm))
            .coerceAtLeast(1L)
        val piecesRequired = if (request.requestedCutLengthMm > request.sourceStockLengthMm) {
            0
        } else {
            ((request.quantity.toLong() + cutsPerPiece - 1L) / cutsPerPiece).toInt()
        }

        val totalSourceMm = if (piecesRequired == 0) {
            request.sourceStockLengthMm
        } else {
            Math.multiplyExact(request.sourceStockLengthMm, piecesRequired.toLong())
        }
        val remainingOffcutMm = (totalSourceMm - requiredLengthMm).coerceAtLeast(0L)
        val totalSourceCostMinor = if (piecesRequired == 0) {
            request.sourceCostMinor
        } else {
            Math.multiplyExact(request.sourceCostMinor, piecesRequired.toLong())
        }

        val allocatedCostMinor = if (totalSourceMm == 0L) 0L else {
            BigDecimal.valueOf(totalSourceCostMinor)
                .multiply(BigDecimal.valueOf(cutSumMm))
                .divide(BigDecimal.valueOf(totalSourceMm), 0, RoundingMode.HALF_UP)
                .longValueExact()
        }
        val offcutValueMinor = if (totalSourceMm == 0L) 0L else {
            BigDecimal.valueOf(totalSourceCostMinor)
                .multiply(BigDecimal.valueOf(remainingOffcutMm))
                .divide(BigDecimal.valueOf(totalSourceMm), 0, RoundingMode.HALF_UP)
                .longValueExact()
        }

        return CutLengthAllocation(
            totalConsumedMm = cutSumMm,
            totalKerfWasteMm = totalKerfMm,
            remainingOffcutMm = remainingOffcutMm,
            allocatedCostMinor = allocatedCostMinor,
            offcutValueMinor = offcutValueMinor,
            fitsSinglePiece = fitsSingle,
            piecesRequired = piecesRequired
        )
    }

    /** Standard timber board-foot formula: (thickness_in * width_in * length_ft) / 12. */
    fun boardFeet(thicknessInches: BigDecimal, widthInches: BigDecimal, lengthFeet: BigDecimal): BigDecimal {
        require(thicknessInches > BigDecimal.ZERO && widthInches > BigDecimal.ZERO && lengthFeet > BigDecimal.ZERO) {
            "Timber dimensions must be positive."
        }
        return thicknessInches.multiply(widthInches).multiply(lengthFeet)
            .divide(BigDecimal.valueOf(12L), 4, RoundingMode.HALF_UP)
    }
}

// ---------------------------------------------------------------------------
// UNQ-07: ABC Inventory Velocity Analysis & Reorder Draft Engine
// ---------------------------------------------------------------------------

enum class AbcVelocityClass { A, B, C }

data class ProductVelocityInput(
    val productId: String,
    val sku: String,
    val name: String,
    val periodRevenueMinor: Long,
    val periodUnitsSold: Int,
    val currentStockQty: Int,
    val periodDays: Int,
    val leadTimeDays: Int,
    val safetyStockDays: Int = 3
)

data class ProductVelocityResult(
    val productId: String,
    val sku: String,
    val name: String,
    val abcClass: AbcVelocityClass,
    val revenueSharePercent: BigDecimal,
    val cumulativeSharePercent: BigDecimal,
    val reorderPointUnits: Int,
    val recommendedOrderQty: Int,
    val needsReorder: Boolean
)

object AbcVelocityEngine {
    /**
     * Classifies real product sales into Pareto A (<=80%), B (<=95%), C (>95%) classes
     * and computes lead-time reorder drafts. Returns empty list when there are no inputs.
     */
    fun analyze(items: List<ProductVelocityInput>): List<ProductVelocityResult> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedByDescending { it.periodRevenueMinor.coerceAtLeast(0L) }
        val totalRevenue = sorted.fold(0L) { acc, item -> acc + item.periodRevenueMinor.coerceAtLeast(0L) }

        var cumulative = BigDecimal.ZERO
        return sorted.map { item ->
            val safeRev = item.periodRevenueMinor.coerceAtLeast(0L)
            val share = if (totalRevenue == 0L) {
                BigDecimal.ZERO
            } else {
                BigDecimal.valueOf(safeRev)
                    .multiply(BigDecimal.valueOf(100L))
                    .divide(BigDecimal.valueOf(totalRevenue), 2, RoundingMode.HALF_UP)
            }
            val prevCum = cumulative
            cumulative = cumulative.add(share).min(BigDecimal.valueOf(100L))

            val abcClass = when {
                totalRevenue == 0L -> AbcVelocityClass.C
                prevCum < BigDecimal.valueOf(80L) -> AbcVelocityClass.A
                prevCum < BigDecimal.valueOf(95L) -> AbcVelocityClass.B
                else -> AbcVelocityClass.C
            }

            val days = item.periodDays.coerceAtLeast(1)
            val dailyVelocity = BigDecimal.valueOf(item.periodUnitsSold.coerceAtLeast(0).toLong())
                .divide(BigDecimal.valueOf(days.toLong()), 4, RoundingMode.HALF_UP)
            val coverDays = (item.leadTimeDays.coerceAtLeast(0) + item.safetyStockDays.coerceAtLeast(0)).toLong()
            val reorderPoint = dailyVelocity.multiply(BigDecimal.valueOf(coverDays))
                .setScale(0, RoundingMode.CEILING)
                .toInt()
            val targetStock = dailyVelocity.multiply(BigDecimal.valueOf(coverDays + 7L))
                .setScale(0, RoundingMode.CEILING)
                .toInt()
            val orderQty = (targetStock - item.currentStockQty).coerceAtLeast(0)

            ProductVelocityResult(
                productId = item.productId,
                sku = item.sku,
                name = item.name,
                abcClass = abcClass,
                revenueSharePercent = share,
                cumulativeSharePercent = cumulative,
                reorderPointUnits = reorderPoint,
                recommendedOrderQty = orderQty,
                needsReorder = item.currentStockQty <= reorderPoint && orderQty > 0
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Pharmacy TMDA Controlled-Substance Register CSV Exporter
// ---------------------------------------------------------------------------

data class TmdaDispenseRecord(
    val dateIso: String,
    val prescriptionRef: String,
    val productName: String,
    val batchNumber: String,
    val expiryDateIso: String,
    val quantityDispensed: Int,
    val patientName: String,
    val prescriberName: String,
    val pharmacistUid: String
)

object TmdaRegisterExporter {
    private const val HEADER = "date_iso,prescription_ref,product_name,batch_number,expiry_date_iso,qty_dispensed,patient_name,prescriber_name,pharmacist_uid"

    /**
     * Exports real dispensing rows as RFC-4180 CSV with spreadsheet formula-injection neutralization
     * (prefixes leading =, +, -, @, \t, \r with a single quote).
     */
    fun exportCsv(records: List<TmdaDispenseRecord>): String {
        val sb = StringBuilder(HEADER)
        for (r in records) {
            sb.append('\n')
                .append(csvCell(r.dateIso)).append(',')
                .append(csvCell(r.prescriptionRef)).append(',')
                .append(csvCell(r.productName)).append(',')
                .append(csvCell(r.batchNumber)).append(',')
                .append(csvCell(r.expiryDateIso)).append(',')
                .append(r.quantityDispensed.coerceAtLeast(0)).append(',')
                .append(csvCell(r.patientName)).append(',')
                .append(csvCell(r.prescriberName)).append(',')
                .append(csvCell(r.pharmacistUid))
        }
        return sb.toString()
    }

    internal fun csvCell(raw: String): String {
        val trimmed = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val neutralized = if (trimmed.isNotEmpty() && trimmed[0] in charArrayOf('=', '+', '-', '@', '\t')) {
            "'$trimmed"
        } else {
            trimmed
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return if (escaped.contains(',') || escaped.contains('"') || escaped.contains(' ')) {
            "\"$escaped\""
        } else {
            escaped
        }
    }
}

package space.altavox.domain.operations

// ---------------------------------------------------------------------------
// INV-005: Warehouse Bin / Rack Locations & Optimal Pick-List Generator
// ---------------------------------------------------------------------------

data class BinLocation(
    val zone: String,
    val aisle: Int,
    val rack: Int,
    val shelf: Int
) : Comparable<BinLocation> {
    val code: String get() = "$zone-${aisle.toString().padStart(2, '0')}-R$rack-S$shelf"

    override fun compareTo(other: BinLocation): Int = compareValuesBy(
        this, other,
        { it.zone }, { it.aisle }, { it.rack }, { it.shelf }
    )

    companion object {
        private val pattern = Regex("""^([A-Z]{1,3})-(\d{1,3})-R(\d{1,3})-S(\d{1,3})$""")
        fun parse(raw: String): BinLocation? {
            val m = pattern.matchEntire(raw.trim().uppercase()) ?: return null
            return BinLocation(
                zone = m.groupValues[1],
                aisle = m.groupValues[2].toIntOrNull() ?: return null,
                rack = m.groupValues[3].toIntOrNull() ?: return null,
                shelf = m.groupValues[4].toIntOrNull() ?: return null
            )
        }
    }
}

data class WarehouseBinStock(
    val sku: String,
    val productName: String,
    val binCode: String,
    val availableQty: Int
)

data class PickOrderLine(val sku: String, val requestedQty: Int)

data class PickListItem(
    val sku: String,
    val productName: String,
    val binCode: String,
    val pickQty: Int,
    val shortQty: Int
)

object WarehousePickEngine {
    /** Generates an aisle-ordered walk sequence across warehouse bins and flags short-picks. */
    fun buildPickList(
        stock: List<WarehouseBinStock>,
        orderLines: List<PickOrderLine>
    ): List<PickListItem> {
        if (orderLines.isEmpty()) return emptyList()
        val stockBySku = stock.groupBy { it.sku }
        val picks = mutableListOf<Pair<BinLocation?, PickListItem>>()

        for (line in orderLines) {
            if (line.requestedQty <= 0) continue
            var remaining = line.requestedQty
            val candidates = stockBySku[line.sku].orEmpty()
                .sortedBy { BinLocation.parse(it.binCode) ?: BinLocation("ZZZ", 999, 999, 999) }

            for (bin in candidates) {
                if (remaining <= 0) break
                val take = minOf(remaining, bin.availableQty.coerceAtLeast(0))
                if (take > 0) {
                    picks += BinLocation.parse(bin.binCode) to PickListItem(
                        sku = line.sku,
                        productName = bin.productName,
                        binCode = bin.binCode,
                        pickQty = take,
                        shortQty = 0
                    )
                    remaining -= take
                }
            }
            if (remaining > 0) {
                picks += null to PickListItem(
                    sku = line.sku,
                    productName = candidates.firstOrNull()?.productName ?: line.sku,
                    binCode = "UNASSIGNED",
                    pickQty = 0,
                    shortQty = remaining
                )
            }
        }
        return picks
            .sortedBy { it.first ?: BinLocation("ZZZ", 999, 999, 999) }
            .map { it.second }
    }
}

// ---------------------------------------------------------------------------
// CAT-005: Size/Color Variant Matrix & GS1 IMEI Luhn Validator
// ---------------------------------------------------------------------------

data class VariantSkuEntry(val sku: String, val size: String, val color: String)

object VariantAndImeiEngine {
    /** Builds deterministic cartesian SKUs while rejecting duplicates or blank base SKU. */
    fun buildMatrix(baseSku: String, sizes: List<String>, colors: List<String>): List<VariantSkuEntry> {
        val cleanBase = baseSku.trim().uppercase().replace(Regex("[^A-Z0-9-]"), "")
        if (cleanBase.isBlank()) return emptyList()
        val cleanSizes = sizes.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
        val cleanColors = colors.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
        if (cleanSizes.isEmpty() || cleanColors.isEmpty()) return emptyList()

        val result = mutableListOf<VariantSkuEntry>()
        for (size in cleanSizes) {
            for (color in cleanColors) {
                val colorTag = color.take(3)
                result += VariantSkuEntry(sku = "$cleanBase-$size-$colorTag", size = size, color = color)
            }
        }
        return result.distinctBy { it.sku }
    }

    /** Real Luhn check-digit verification for 15-digit IMEI serial numbers. */
    fun isValidImei(rawImei: String): Boolean {
        val imei = rawImei.trim()
        if (imei.length != 15 || !imei.all(Char::isDigit)) return false
        var sum = 0
        for (i in 0 until 15) {
            var digit = imei[i] - '0'
            if (i % 2 == 1) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
        }
        return sum % 10 == 0
    }
}

// ---------------------------------------------------------------------------
// INV-006: BOM Production Costing Variance & Yield Engine
// ---------------------------------------------------------------------------

data class BomComponentUsage(
    val name: String,
    val standardQty: Long,
    val actualQty: Long,
    val unitCostMinor: Long
)

data class ProductionVarianceReport(
    val standardCostMinor: Long,
    val actualCostMinor: Long,
    val costVarianceMinor: Long, // positive = unfavorable overrun
    val yieldPercentBps: Int,
    val isOverBudget: Boolean
)

object BomVarianceEngine {
    fun evaluate(
        plannedOutputUnits: Long,
        actualGoodUnits: Long,
        components: List<BomComponentUsage>
    ): ProductionVarianceReport {
        require(plannedOutputUnits > 0L) { "Planned output must be positive." }
        var stdTotal = 0L
        var actTotal = 0L
        for (c in components) {
            stdTotal = Math.addExact(stdTotal, Math.multiplyExact(c.standardQty.coerceAtLeast(0L), c.unitCostMinor.coerceAtLeast(0L)))
            actTotal = Math.addExact(actTotal, Math.multiplyExact(c.actualQty.coerceAtLeast(0L), c.unitCostMinor.coerceAtLeast(0L)))
        }
        val yieldBps = ((Math.multiplyExact(actualGoodUnits.coerceAtLeast(0L), 10000L) + plannedOutputUnits / 2L) / plannedOutputUnits)
            .coerceIn(0L, 20000L).toInt()
        val variance = actTotal - stdTotal
        return ProductionVarianceReport(
            standardCostMinor = stdTotal,
            actualCostMinor = actTotal,
            costVarianceMinor = variance,
            yieldPercentBps = yieldBps,
            isOverBudget = variance > 0L
        )
    }
}

// ---------------------------------------------------------------------------
// PRC-003: Supplier Return & Debit Note Draft Engine
// ---------------------------------------------------------------------------

data class SupplierReturnLine(
    val sku: String,
    val qty: Int,
    val unitCostMinor: Long,
    val taxRateBps: Int = 1800,
    val reason: String
)

data class SupplierDebitNoteDraft(
    val supplierName: String,
    val sourcePoRef: String,
    val lines: List<SupplierReturnLine>,
    val subtotalMinor: Long,
    val taxReversalMinor: Long,
    val totalDebitMinor: Long,
    val requiresApproval: Boolean = true
)

object SupplierDebitNoteEngine {
    fun buildDraft(
        supplierName: String,
        sourcePoRef: String,
        lines: List<SupplierReturnLine>
    ): SupplierDebitNoteDraft {
        var subtotal = 0L
        var taxTotal = 0L
        val validLines = lines.filter { it.qty > 0 && it.unitCostMinor >= 0L }
        for (line in validLines) {
            val lineNet = Math.multiplyExact(line.qty.toLong(), line.unitCostMinor)
            val bps = line.taxRateBps.coerceIn(0, 10000).toLong()
            val lineTax = (Math.multiplyExact(lineNet, bps) + 5000L) / 10000L
            subtotal = Math.addExact(subtotal, lineNet)
            taxTotal = Math.addExact(taxTotal, lineTax)
        }
        return SupplierDebitNoteDraft(
            supplierName = supplierName.trim(),
            sourcePoRef = sourcePoRef.trim(),
            lines = validLines,
            subtotalMinor = subtotal,
            taxReversalMinor = taxTotal,
            totalDebitMinor = Math.addExact(subtotal, taxTotal),
            requiresApproval = true
        )
    }
}

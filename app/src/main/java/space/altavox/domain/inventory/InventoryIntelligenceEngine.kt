package space.altavox.domain.inventory

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import space.altavox.domain.model.DataConfidence
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement

enum class StockAgingBucket(val labelEn: String, val labelSw: String) {
    FAST_MOVING("Fast (<15d cover)", "Haraka (<15d)"),
    NORMAL("Healthy Flow", "Mzunguko Mzuri"),
    AGING_30D("Aging 30-59d", "Inapungua 30-59d"),
    SLOW_60D("Slow 60-89d", "Taratibu 60-89d"),
    DEAD_90D("Dead Stock 90d+", "Stoku Imekwama 90d+"),
    NO_SALES_HISTORY("No Sales History", "Hakuna Mauzo Bado")
}

data class SkuIntelligenceItem(
    val productId: String,
    val name: String,
    val sku: String,
    val branchId: String,
    val stockQty: Long,
    val stockValueCostMinor: Long,
    val unitsSold30d: Long,
    val unitsSold90d: Long,
    val avgDailyVelocity: Double?,
    val daysOfStockCover: Double?,
    val daysSinceLastSale: Int?,
    val agingBucket: StockAgingBucket,
    val recommendedMinStock: Long,
    val recommendedMaxStock: Long,
    val velocityConfidence: DataConfidence,
    val expiryDaysRemaining: Long?
)

data class SupplierCostVarianceItem(
    val productId: String,
    val productName: String,
    val bestSupplierName: String,
    val bestUnitCostMinor: Long,
    val latestSupplierName: String,
    val latestUnitCostMinor: Long,
    val highestUnitCostMinor: Long,
    val variancePct: Double,
    val poCount: Int
)

data class StockAdjustmentDiscrepancyItem(
    val productId: String,
    val productName: String,
    val adjustmentCount: Int,
    val netDiscrepancyUnits: Long,
    val estimatedCostImpactMinor: Long
)

data class InventoryIntelligenceSnapshot(
    val totalActiveSkus: Int,
    val totalStockCostMinor: Long,
    val deadStockSkus: List<SkuIntelligenceItem>,
    val deadStockCapitalLockedMinor: Long,
    val overstockSkus: List<SkuIntelligenceItem>,
    val overstockCapitalMinor: Long,
    val expiringSoonCount: Int,
    val expiredCount: Int,
    val supplierCostVariances: List<SupplierCostVarianceItem>,
    val adjustmentDiscrepancies: List<StockAdjustmentDiscrepancyItem>,
    val skuInsights: List<SkuIntelligenceItem>
)

/**
 * Computes transparent, refund-adjusted inventory velocity, aging, dead/overstock capital lockup,
 * supplier PO cost variance, and stock adjustment discrepancy analytics.
 */
object InventoryIntelligenceEngine {

    private const val DAY_MS = 24L * 60L * 60L * 1_000L
    private val VALID_SALE_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED")

    fun analyze(
        products: List<Product>,
        sales: List<Sale>,
        refunds: List<RefundRecord> = emptyList(),
        purchases: List<PurchaseOrder> = emptyList(),
        stockMovements: List<StockMovement> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now()
    ): InventoryIntelligenceSnapshot {
        val activeProducts = products.filter { it.isActive && !it.isService }
        val cutoff30d = nowEpochMs - (30L * DAY_MS)
        val cutoff90d = nowEpochMs - (90L * DAY_MS)

        // Track net units sold per sale -> product after refunds
        val validSales = sales.filter { it.status in VALID_SALE_STATUSES }
        val saleMap = validSales.associateBy { it.id }
        val saleTimestampById = validSales.associate { it.id to (it.createdAt?.toDate()?.time ?: 0L) }

        val soldQtyBySaleProduct = mutableMapOf<String, MutableMap<String, Long>>()
        for (sale in validSales) {
            val map = soldQtyBySaleProduct.getOrPut(sale.id) { mutableMapOf() }
            for (line in sale.items) {
                val pid = line["productId"]?.toString().orEmpty()
                val qty = (line["qty"] as? Number)?.toLong() ?: 0L
                if (pid.isNotBlank() && qty > 0L) {
                    map[pid] = (map[pid] ?: 0L) + qty
                }
            }
        }

        for (refund in refunds) {
            val sale = saleMap[refund.saleId] ?: continue
            val map = soldQtyBySaleProduct[refund.saleId] ?: continue
            when {
                refund.returnedItems.isNotEmpty() -> {
                    for (line in refund.returnedItems) {
                        val pid = line["productId"]?.toString().orEmpty()
                        val retQty = (line["returnedQty"] as? Number)?.toLong() ?: 0L
                        val cur = map[pid] ?: 0L
                        if (pid.isNotBlank() && retQty > 0L && cur > 0L) {
                            map[pid] = (cur - retQty.coerceAtMost(cur)).coerceAtLeast(0L)
                        }
                    }
                }
                refund.restoreInventory && sale.totalMinor > 0L -> {
                    val ratio = ((sale.totalMinor - refund.amountMinor).coerceAtLeast(0L).toDouble() / sale.totalMinor.toDouble())
                        .coerceIn(0.0, 1.0)
                    map.keys.toList().forEach { pid ->
                        map[pid] = ((map[pid] ?: 0L) * ratio).toLong().coerceAtLeast(0L)
                    }
                }
            }
        }

        val sold30dByProduct = mutableMapOf<String, Long>()
        val sold90dByProduct = mutableMapOf<String, Long>()
        val lastSaleEpochByProduct = mutableMapOf<String, Long>()

        for ((saleId, productQtyMap) in soldQtyBySaleProduct) {
            val ts = saleTimestampById[saleId] ?: 0L
            for ((pid, qty) in productQtyMap) {
                if (qty <= 0L) continue
                if (ts > (lastSaleEpochByProduct[pid] ?: 0L)) {
                    lastSaleEpochByProduct[pid] = ts
                }
                if (ts >= cutoff30d) {
                    sold30dByProduct[pid] = (sold30dByProduct[pid] ?: 0L) + qty
                }
                if (ts >= cutoff90d) {
                    sold90dByProduct[pid] = (sold90dByProduct[pid] ?: 0L) + qty
                }
            }
        }

        var expiringSoonCount = 0
        var expiredCount = 0

        val skuInsights = activeProducts.map { p ->
            val stockCost = runCatching {
                Math.multiplyExact(p.stockQty.coerceAtLeast(0L), p.purchasePriceMinor.coerceAtLeast(0L))
            }.getOrDefault(Long.MAX_VALUE)

            val expiryDays = p.expiryDateIso.takeIf { it.isNotBlank() }?.let { iso ->
                runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(iso)) }.getOrNull()
            }
            if (p.stockQty > 0L && expiryDays != null) {
                if (expiryDays < 0L) expiredCount++
                else if (expiryDays <= 30L) expiringSoonCount++
            }

            val s30 = sold30dByProduct[p.id] ?: 0L
            val s90 = sold90dByProduct[p.id] ?: 0L
            val lastSaleTs = lastSaleEpochByProduct[p.id]
            val daysSinceSale = lastSaleTs?.takeIf { it > 0L }?.let {
                ((nowEpochMs - it).coerceAtLeast(0L) / DAY_MS).toInt()
            }
            val createdMs = p.createdAt?.toDate()?.time
            val ageDays = createdMs?.let { ((nowEpochMs - it).coerceAtLeast(0L) / DAY_MS).toInt() }

            val observedVelocity: Double? = when {
                s30 > 0L -> s30 / 30.0
                s90 > 0L -> s90 / 90.0
                else -> null
            }
            val confidence = when {
                s30 >= 5L -> DataConfidence.HISTORICAL_FACT
                s90 > 0L -> DataConfidence.STATISTICAL_ESTIMATE
                else -> DataConfidence.INSUFFICIENT_DATA
            }
            val daysCover = if (observedVelocity != null && observedVelocity > 0.0 && p.stockQty >= 0L) {
                p.stockQty.toDouble() / observedVelocity
            } else null

            val bucket = when {
                s30 >= 10L || (daysCover != null && daysCover < 15.0 && s30 > 0L) -> StockAgingBucket.FAST_MOVING
                s30 > 0L -> StockAgingBucket.NORMAL
                daysSinceSale != null && daysSinceSale >= 90 -> StockAgingBucket.DEAD_90D
                daysSinceSale != null && daysSinceSale >= 60 -> StockAgingBucket.SLOW_60D
                daysSinceSale != null && daysSinceSale >= 30 -> StockAgingBucket.AGING_30D
                s90 == 0L && ageDays != null && ageDays >= 90 -> StockAgingBucket.DEAD_90D
                else -> StockAgingBucket.NO_SALES_HISTORY
            }

            val recMin = if (observedVelocity != null && observedVelocity > 0.0) {
                kotlin.math.ceil(observedVelocity * 7.0).toLong().coerceAtLeast(1L)
            } else p.minStockLevel.coerceAtLeast(1L)

            val recMax = if (observedVelocity != null && observedVelocity > 0.0) {
                kotlin.math.ceil(observedVelocity * 30.0).toLong().coerceAtLeast(recMin * 2L)
            } else (p.minStockLevel.coerceAtLeast(1L) * 4L)

            SkuIntelligenceItem(
                productId = p.id,
                name = p.name,
                sku = p.sku,
                branchId = p.branchId,
                stockQty = p.stockQty,
                stockValueCostMinor = stockCost,
                unitsSold30d = s30,
                unitsSold90d = s90,
                avgDailyVelocity = observedVelocity,
                daysOfStockCover = daysCover,
                daysSinceLastSale = daysSinceSale,
                agingBucket = bucket,
                recommendedMinStock = recMin,
                recommendedMaxStock = recMax,
                velocityConfidence = confidence,
                expiryDaysRemaining = expiryDays
            )
        }

        val deadStock = skuInsights
            .filter { it.stockQty > 0L && it.agingBucket == StockAgingBucket.DEAD_90D }
            .sortedByDescending { it.stockValueCostMinor }

        val overstock = skuInsights
            .filter {
                it.stockQty > 0L && (
                    (it.daysOfStockCover != null && it.daysOfStockCover > 90.0) ||
                        (it.unitsSold90d == 0L && it.stockQty > it.recommendedMaxStock && it.agingBucket != StockAgingBucket.DEAD_90D)
                    )
            }
            .sortedByDescending { it.stockValueCostMinor }

        // Supplier PO cost variance per product
        data class PoCostPoint(val supplierName: String, val unitCostMinor: Long, val timestampMs: Long)
        val poCostsByProduct = mutableMapOf<String, Pair<String, MutableList<PoCostPoint>>>()
        for (po in purchases.filter { it.status != "CANCELLED" }) {
            val ts = po.createdAt?.toDate()?.time ?: 0L
            for (item in po.items) {
                val pid = item["productId"]?.toString().orEmpty()
                val pname = item["productName"]?.toString().orEmpty()
                val cost = (item["unitCostMinor"] as? Number)?.toLong() ?: 0L
                if (pid.isNotBlank() && cost > 0L) {
                    val entry = poCostsByProduct.getOrPut(pid) { pname to mutableListOf() }
                    entry.second.add(PoCostPoint(po.supplierName.ifBlank { "Unknown" }, cost, ts))
                }
            }
        }
        val supplierVariances = poCostsByProduct.mapNotNull { (pid, pair) ->
            val points = pair.second
            if (points.size < 2) return@mapNotNull null
            val best = points.minByOrNull { it.unitCostMinor } ?: return@mapNotNull null
            val highest = points.maxByOrNull { it.unitCostMinor } ?: return@mapNotNull null
            val latest = points.maxByOrNull { it.timestampMs } ?: points.last()
            if (highest.unitCostMinor <= best.unitCostMinor) return@mapNotNull null
            val variancePct = ((highest.unitCostMinor - best.unitCostMinor).toDouble() / best.unitCostMinor.toDouble()) * 100.0
            if (variancePct < 5.0) return@mapNotNull null
            val fallbackName = activeProducts.firstOrNull { it.id == pid }?.name ?: pair.first.ifBlank { pid }
            SupplierCostVarianceItem(
                productId = pid,
                productName = fallbackName,
                bestSupplierName = best.supplierName,
                bestUnitCostMinor = best.unitCostMinor,
                latestSupplierName = latest.supplierName,
                latestUnitCostMinor = latest.unitCostMinor,
                highestUnitCostMinor = highest.unitCostMinor,
                variancePct = variancePct,
                poCount = points.size
            )
        }.sortedByDescending { it.variancePct }

        // Stock adjustment discrepancies
        val costByProductId = products.associate { it.id to it.purchasePriceMinor.coerceAtLeast(0L) }
        val nameByProductId = products.associate { it.id to it.name }
        val adjByProduct = stockMovements
            .filter {
                it.type in setOf("ADJUSTMENT", "DAMAGED", "EXPIRED", "STOCK_COUNT", "STOCKTAKE_RECONCILIATION") &&
                    it.quantityDelta < 0L
            }
            .groupBy { it.productId }

        val discrepancies = adjByProduct.map { (pid, rows) ->
            val netDelta = rows.sumOf { it.quantityDelta }
            val unitCost = costByProductId[pid] ?: 0L
            val impact = kotlin.math.abs(netDelta) * unitCost
            StockAdjustmentDiscrepancyItem(
                productId = pid,
                productName = rows.firstOrNull()?.productName?.ifBlank { null } ?: nameByProductId[pid] ?: pid,
                adjustmentCount = rows.size,
                netDiscrepancyUnits = netDelta,
                estimatedCostImpactMinor = impact
            )
        }.sortedByDescending { it.estimatedCostImpactMinor }

        return InventoryIntelligenceSnapshot(
            totalActiveSkus = activeProducts.size,
            totalStockCostMinor = skuInsights.sumOf { it.stockValueCostMinor },
            deadStockSkus = deadStock,
            deadStockCapitalLockedMinor = deadStock.sumOf { it.stockValueCostMinor },
            overstockSkus = overstock,
            overstockCapitalMinor = overstock.sumOf { it.stockValueCostMinor },
            expiringSoonCount = expiringSoonCount,
            expiredCount = expiredCount,
            supplierCostVariances = supplierVariances,
            adjustmentDiscrepancies = discrepancies,
            skuInsights = skuInsights
        )
    }
}

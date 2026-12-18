package space.altavox.domain.engines

import space.altavox.domain.model.Branch
import space.altavox.domain.model.BranchTransferSuggestion
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import kotlin.math.ceil
import kotlin.math.max

/**
 * Engine 07: Autonomous Replenishment Network.
 * Computes demand velocity, days-of-cover, safety stock, draft PO suggestions,
 * and cross-branch stock rebalancing opportunities.
 */
object ReplenishmentEngine {
    private const val DEMAND_WINDOW_MILLIS = 30L * 24L * 60L * 60L * 1_000L
    private val INCLUDED_SALE_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED")

    private fun saturatingAdd(left: Long, right: Long): Long = when {
        right > 0L && left > Long.MAX_VALUE - right -> Long.MAX_VALUE
        right < 0L && left < Long.MIN_VALUE - right -> Long.MIN_VALUE
        else -> left + right
    }

    private fun saturatingSubtract(left: Long, right: Long): Long = when {
        right < 0L && left > Long.MAX_VALUE + right -> Long.MAX_VALUE
        right > 0L && left < Long.MIN_VALUE + right -> Long.MIN_VALUE
        else -> left - right
    }

    private fun saturatingMultiply(left: Long, right: Long): Long = try {
        Math.multiplyExact(left, right)
    } catch (_: ArithmeticException) {
        if ((left >= 0L) == (right >= 0L)) Long.MAX_VALUE else Long.MIN_VALUE
    }

    private fun ceilToNonNegativeLong(value: Double): Long = when {
        value.isNaN() || value <= 0.0 -> 0L
        value.isInfinite() || value >= Long.MAX_VALUE.toDouble() -> Long.MAX_VALUE
        else -> ceil(value).toLong()
    }

    fun generateRecommendations(
        products: List<Product>,
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        suppliers: List<Supplier>,
        branches: List<Branch>,
        targetCoverDays: Int = 14,
        safetyDays: Int = 5,
        nowMillis: Long = System.currentTimeMillis(),
        refunds: List<RefundRecord> = emptyList()
    ): Pair<List<ReplenishmentRecommendation>, List<BranchTransferSuggestion>> {
        val branchMap = branches.associateBy { it.id }
        val windowStartMillis = nowMillis - DEMAND_WINDOW_MILLIS
        val completedSales = sales.filter { sale ->
            val createdAtMillis = sale.createdAt?.toDate()?.time
            sale.status in INCLUDED_SALE_STATUSES &&
                createdAtMillis != null && createdAtMillis in windowStartMillis..nowMillis
        }
        val completedSalesById = completedSales.associateBy { it.id }
        val soldQtyBySale = mutableMapOf<String, MutableMap<String, Long>>()
        for (sale in completedSales) {
            val soldByProduct = soldQtyBySale.getOrPut(sale.id) { mutableMapOf() }
            for (line in sale.items) {
                val pid = line["productId"]?.toString().orEmpty()
                val qty = (line["qty"] as? Number)?.toLong() ?: 0L
                if (pid.isNotBlank() && qty > 0L) {
                    soldByProduct[pid] = saturatingAdd(soldByProduct[pid] ?: 0L, qty)
                }
            }
        }

        for (refund in refunds) {
            val originalSale = completedSalesById[refund.saleId] ?: continue
            val soldByProduct = soldQtyBySale[refund.saleId] ?: continue
            val returnedLines: List<Map<String, Any>>
            val quantityField: String
            when {
                refund.returnedItems.isNotEmpty() -> {
                    returnedLines = refund.returnedItems
                    quantityField = "returnedQty"
                }
                refund.restoreInventory -> {
                    returnedLines = originalSale.items
                    quantityField = "qty"
                }
                else -> continue
            }
            for (line in returnedLines) {
                val pid = line["productId"]?.toString().orEmpty()
                val returnedQty = (line[quantityField] as? Number)?.toLong() ?: 0L
                val soldQty = soldByProduct[pid] ?: 0L
                if (pid.isNotBlank() && returnedQty > 0L && soldQty > 0L) {
                    soldByProduct[pid] = (soldQty - returnedQty.coerceAtMost(soldQty)).coerceAtLeast(0L)
                }
            }
        }

        val soldQtyByProduct = mutableMapOf<String, Long>()
        for (soldByProduct in soldQtyBySale.values) {
            for ((pid, qty) in soldByProduct) {
                soldQtyByProduct[pid] = saturatingAdd(soldQtyByProduct[pid] ?: 0L, qty)
            }
        }

        // Open incoming qty on ORDERED/PARTIAL POs
        val pendingOrderQty = mutableMapOf<String, Long>()
        val lastSupplierForProduct = mutableMapOf<String, Pair<String, String>>()
        for (po in purchases) {
            for (item in po.items) {
                val pid = item["productId"]?.toString().orEmpty()
                if (pid.isBlank()) continue
                lastSupplierForProduct[pid] = po.supplierId to po.supplierName
                if (po.status == "ORDERED" || po.status == "PARTIAL") {
                    val ordered = ((item["orderedQty"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val received = ((item["receivedQty"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                    val remaining = if (ordered > received) ordered - received else 0L
                    pendingOrderQty[pid] = saturatingAdd(pendingOrderQty[pid] ?: 0L, remaining)
                }
            }
        }

        val fallbackSupplier = suppliers.minByOrNull { it.outstandingBalanceMinor } ?: suppliers.firstOrNull()

        val recommendations = products
            .filter { it.isActive && !it.isQuarantined && !it.isService }
            .mapNotNull { product ->
                val sold30d = soldQtyByProduct[product.id] ?: 0L
                val minStock = product.minStockLevel.coerceAtLeast(0L)
                val velocity = if (sold30d > 0L) sold30d / 30.0 else if (product.stockQty <= minStock) 0.5 else 0.0
                val incoming = pendingOrderQty[product.id] ?: 0L
                val effectiveStock = saturatingAdd(product.stockQty, incoming)
                val safetyStock = max(
                    minStock,
                    ceilToNonNegativeLong(velocity * safetyDays.coerceAtLeast(0).toDouble())
                )
                val daysCover = if (velocity > 0.0) effectiveStock.coerceAtLeast(0L) / velocity else 999.0

                val needsOrder = effectiveStock <= safetyStock || (velocity > 0.0 && daysCover < targetCoverDays)
                if (!needsOrder) return@mapNotNull null

                val safeTargetCoverDays = targetCoverDays.coerceAtLeast(1)
                val targetDemand = ceilToNonNegativeLong(velocity * safeTargetCoverDays.toDouble())
                val desiredQty = max(
                    saturatingMultiply(minStock, 2L),
                    saturatingAdd(targetDemand, safetyStock)
                )
                val orderQty = max(1L, saturatingSubtract(desiredQty, effectiveStock))
                val unitCost = product.purchasePriceMinor.coerceAtLeast(0L)
                val (supId, supName) = lastSupplierForProduct[product.id]
                    ?: (fallbackSupplier?.id to (fallbackSupplier?.name ?: "Select Supplier"))
                val urgency = when {
                    product.stockQty <= 0L -> "CRITICAL"
                    daysCover <= 4.0 || product.stockQty <= minStock -> "HIGH"
                    else -> "MEDIUM"
                }

                val velocityConfidence = when {
                    sold30d >= 5L -> space.altavox.domain.model.DataConfidence.HISTORICAL_FACT
                    sold30d > 0L -> space.altavox.domain.model.DataConfidence.STATISTICAL_ESTIMATE
                    else -> space.altavox.domain.model.DataConfidence.INSUFFICIENT_DATA
                }
                ReplenishmentRecommendation(
                    productId = product.id,
                    productName = product.name,
                    sku = product.sku,
                    branchId = product.branchId,
                    branchName = branchMap[product.branchId]?.name ?: "Main Branch",
                    currentStock = product.stockQty,
                    minStockLevel = product.minStockLevel,
                    avgDailySales = velocity,
                    daysOfCover = daysCover,
                    safetyStock = safetyStock,
                    suggestedOrderQty = orderQty,
                    estimatedUnitCostMinor = unitCost,
                    estimatedTotalCostMinor = saturatingMultiply(orderQty, unitCost),
                    recommendedSupplierId = supId,
                    recommendedSupplierName = supName,
                    urgency = urgency,
                    rationale = buildString {
                        append("Effective stock $effectiveStock (${product.stockQty} on hand")
                        if (incoming > 0L) append(" + $incoming incoming")
                        append(") vs safety floor $safetyStock.")
                        if (sold30d == 0L) append(" No 30d sales history; safety-floor estimate.")
                    },
                    observedSoldUnits30d = sold30d,
                    velocityConfidence = velocityConfidence
                )
            }
            .sortedWith(
                compareBy<ReplenishmentRecommendation> {
                    when (it.urgency) {
                        "CRITICAL" -> 0
                        "HIGH" -> 1
                        else -> 2
                    }
                }.thenBy { it.daysOfCover }
            )

        // Branch redistribution: pair same SKU across branches where one has surplus and one is below min
        val transferSuggestions = mutableListOf<BranchTransferSuggestion>()
        val bySku = products.filter { it.isActive && !it.isQuarantined && !it.isService && it.sku.isNotBlank() && it.branchId.isNotBlank() }
            .groupBy { it.sku.uppercase() }
        for ((sku, branchVariants) in bySku) {
            if (branchVariants.size < 2) continue
            val deficit = branchVariants.filter { it.stockQty <= it.minStockLevel.coerceAtLeast(0L) }
            val surplus = branchVariants.filter { product ->
                val safetyReserve = saturatingAdd(saturatingMultiply(product.minStockLevel.coerceAtLeast(0L), 2L), 4L)
                product.stockQty > safetyReserve
            }
            for (need in deficit) {
                val donor = surplus.firstOrNull { it.branchId != need.branchId } ?: continue
                val donorReserve = saturatingMultiply(donor.minStockLevel.coerceAtLeast(0L), 2L)
                val spare = saturatingSubtract(donor.stockQty, donorReserve) / 2L
                if (spare > 0L) {
                    transferSuggestions.add(
                        BranchTransferSuggestion(
                            productName = need.name,
                            sku = sku,
                            fromBranchId = donor.branchId,
                            fromBranchName = branchMap[donor.branchId]?.name ?: donor.branchId,
                            fromProductId = donor.id,
                            fromAvailableQty = donor.stockQty,
                            toBranchId = need.branchId,
                            toBranchName = branchMap[need.branchId]?.name ?: need.branchId,
                            toProductId = need.id,
                            toCurrentQty = need.stockQty,
                            suggestedTransferQty = spare
                        )
                    )
                }
            }
        }

        return recommendations to transferSuggestions
    }
}

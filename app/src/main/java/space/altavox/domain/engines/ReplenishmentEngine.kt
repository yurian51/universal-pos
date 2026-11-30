package space.altavox.domain.engines

import space.altavox.domain.model.Branch
import space.altavox.domain.model.BranchTransferSuggestion
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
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

    fun generateRecommendations(
        products: List<Product>,
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        suppliers: List<Supplier>,
        branches: List<Branch>,
        targetCoverDays: Int = 14,
        safetyDays: Int = 5
    ): Pair<List<ReplenishmentRecommendation>, List<BranchTransferSuggestion>> {
        val branchMap = branches.associateBy { it.id }
        val completedSales = sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }

        // Compute sold units over observed active window (default 30d window if sparse)
        val soldQtyByProduct = mutableMapOf<String, Long>()
        for (sale in completedSales) {
            for (line in sale.items) {
                val pid = line["productId"]?.toString().orEmpty()
                val qty = (line["qty"] as? Number)?.toLong() ?: 0L
                if (pid.isNotBlank() && qty > 0L) {
                    soldQtyByProduct[pid] = (soldQtyByProduct[pid] ?: 0L) + qty
                }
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
                    val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
                    val received = (item["receivedQty"] as? Number)?.toLong() ?: 0L
                    pendingOrderQty[pid] = (pendingOrderQty[pid] ?: 0L) + max(0L, ordered - received)
                }
            }
        }

        val fallbackSupplier = suppliers.minByOrNull { it.outstandingBalanceMinor } ?: suppliers.firstOrNull()

        val recommendations = products
            .filter { it.isActive && !it.isQuarantined }
            .mapNotNull { product ->
                val sold30d = soldQtyByProduct[product.id] ?: 0L
                val velocity = if (sold30d > 0L) sold30d / 30.0 else if (product.stockQty <= product.minStockLevel) 0.5 else 0.0
                val incoming = pendingOrderQty[product.id] ?: 0L
                val effectiveStock = product.stockQty + incoming
                val safetyStock = max(product.minStockLevel, ceil(velocity * safetyDays).toLong())
                val daysCover = if (velocity > 0.0) effectiveStock / velocity else 999.0

                val needsOrder = effectiveStock <= safetyStock || (velocity > 0.0 && daysCover < targetCoverDays)
                if (!needsOrder) return@mapNotNull null

                val desiredQty = max(product.minStockLevel * 2L, ceil(velocity * targetCoverDays).toLong() + safetyStock)
                val orderQty = max(1L, desiredQty - effectiveStock)
                val (supId, supName) = lastSupplierForProduct[product.id]
                    ?: (fallbackSupplier?.id to (fallbackSupplier?.name ?: "Select Supplier"))
                val urgency = when {
                    product.stockQty <= 0L -> "CRITICAL"
                    daysCover <= 4.0 || product.stockQty <= product.minStockLevel -> "HIGH"
                    else -> "MEDIUM"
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
                    estimatedUnitCostMinor = product.purchasePriceMinor,
                    estimatedTotalCostMinor = orderQty * product.purchasePriceMinor,
                    recommendedSupplierId = supId,
                    recommendedSupplierName = supName,
                    urgency = urgency,
                    rationale = buildString {
                        append("Effective stock $effectiveStock (${product.stockQty} on hand")
                        if (incoming > 0L) append(" + $incoming incoming")
                        append(") vs safety floor $safetyStock.")
                    }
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
        val bySku = products.filter { it.isActive && it.sku.isNotBlank() && it.branchId.isNotBlank() }
            .groupBy { it.sku.uppercase() }
        for ((sku, branchVariants) in bySku) {
            if (branchVariants.size < 2) continue
            val deficit = branchVariants.filter { it.stockQty <= it.minStockLevel }
            val surplus = branchVariants.filter { it.stockQty > (it.minStockLevel * 2L + 4L) }
            for (need in deficit) {
                val donor = surplus.firstOrNull { it.branchId != need.branchId } ?: continue
                val spare = (donor.stockQty - donor.minStockLevel * 2L) / 2L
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

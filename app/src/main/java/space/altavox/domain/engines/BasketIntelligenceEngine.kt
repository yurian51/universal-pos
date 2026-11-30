package space.altavox.domain.engines

import space.altavox.domain.finance.CartItem
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale

data class BasketSuggestion(
    val product: Product,
    val badgeText: String,
    val confidencePct: Int,
    val isCoPurchase: Boolean
)

/**
 * Market-basket association & fast-mover recommender powered strictly by real branch sales history.
 */
object BasketIntelligenceEngine {

    fun suggestCompanions(
        cartItems: List<CartItem>,
        branchProducts: List<Product>,
        sales: List<Sale>,
        limit: Int = 5
    ): List<BasketSuggestion> {
        val eligibleById = branchProducts
            .filter { p ->
                p.isActive &&
                    !p.isQuarantined &&
                    p.sellingPriceMinor > 0L &&
                    (p.isService || p.stockQty > 0L)
            }
            .associateBy { it.id }

        if (eligibleById.isEmpty()) return emptyList()

        val inCartIds = cartItems.map { it.productId }.toSet()
        val completedSales = sales.filter { it.status != "VOIDED" }

        // Track overall item frequency and co-occurrence with cart items
        val overallUnitQty = mutableMapOf<String, Long>()
        val coOccurrenceCount = mutableMapOf<String, Int>()
        var anchorSalesCount = 0

        for (sale in completedSales) {
            val lineProductIds = mutableSetOf<String>()
            for (line in sale.items) {
                val pid = (line["productId"] as? String).orEmpty()
                if (pid.isBlank()) continue
                lineProductIds.add(pid)
                val qty = (line["qty"] as? Number)?.toLong()?.coerceAtLeast(1L) ?: 1L
                overallUnitQty[pid] = (overallUnitQty[pid] ?: 0L) + qty
            }
            if (inCartIds.isNotEmpty() && lineProductIds.any { it in inCartIds }) {
                anchorSalesCount++
                for (pid in lineProductIds) {
                    if (pid !in inCartIds && pid in eligibleById) {
                        coOccurrenceCount[pid] = (coOccurrenceCount[pid] ?: 0) + 1
                    }
                }
            }
        }

        if (inCartIds.isNotEmpty() && coOccurrenceCount.isNotEmpty() && anchorSalesCount > 0) {
            val coSuggestions = coOccurrenceCount.entries
                .sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.value }
                        .thenByDescending { overallUnitQty[it.key] ?: 0L }
                )
                .take(limit)
                .mapNotNull { (pid, count) ->
                    val prod = eligibleById[pid] ?: return@mapNotNull null
                    val pct = ((count.toDouble() / anchorSalesCount.toDouble()) * 100.0)
                        .toInt()
                        .coerceIn(1, 99)
                    BasketSuggestion(
                        product = prod,
                        badgeText = "${pct}% pair",
                        confidencePct = pct,
                        isCoPurchase = true
                    )
                }
            if (coSuggestions.size >= limit) return coSuggestions
            val alreadyPicked = coSuggestions.map { it.product.id }.toSet() + inCartIds
            val topUps = topMovers(eligibleById, overallUnitQty, alreadyPicked, limit - coSuggestions.size)
            return coSuggestions + topUps
        }

        return topMovers(eligibleById, overallUnitQty, inCartIds, limit)
    }

    private fun topMovers(
        eligibleById: Map<String, Product>,
        overallUnitQty: Map<String, Long>,
        excludeIds: Set<String>,
        limit: Int
    ): List<BasketSuggestion> {
        if (limit <= 0) return emptyList()
        return eligibleById.values
            .asSequence()
            .filter { it.id !in excludeIds }
            .sortedWith(
                compareByDescending<Product> { overallUnitQty[it.id] ?: 0L }
                    .thenByDescending { if (it.isService) 1L else it.stockQty }
                    .thenBy { it.name }
            )
            .take(limit)
            .map { prod ->
                val sold = overallUnitQty[prod.id] ?: 0L
                BasketSuggestion(
                    product = prod,
                    badgeText = if (sold > 0L) "$sold sold" else if (prod.isService) "Service" else "${prod.stockQty} in stock",
                    confidencePct = 0,
                    isCoPurchase = false
                )
            }
            .toList()
    }
}

package space.altavox.domain.finance

import space.altavox.domain.model.Product
import java.util.Locale

/**
 * Keeps supplier procurement focused strictly on physical orderable goods
 * (excluding services) and supports searching or manually entering new goods.
 */
object SupplierOrderCatalogHelper {

    val COMMON_UNITS: List<String> = listOf(
        "Pcs", "Ream", "Box", "Carton", "Pack", "Kg", "Ltr", "Roll", "Dozen", "Bag"
    )

    fun isOrderableGood(product: Product): Boolean =
        product.isActive &&
            !product.isService &&
            !product.itemType.equals("SERVICE", ignoreCase = true)

    fun filterOrderableGoods(products: List<Product>): List<Product> =
        products.filter(::isOrderableGood)

    fun countExcludedServices(products: List<Product>): Int =
        products.count { it.isActive && (it.isService || it.itemType.equals("SERVICE", ignoreCase = true)) }

    fun searchOrderableGoods(
        products: List<Product>,
        query: String,
        limit: Int = 20
    ): List<Product> {
        val goods = filterOrderableGoods(products)
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return goods.take(limit.coerceAtLeast(1))
        val needle = trimmed.lowercase(Locale.ROOT)
        return goods.filter { product ->
            product.name.lowercase(Locale.ROOT).contains(needle) ||
                product.sku.lowercase(Locale.ROOT).contains(needle) ||
                product.barcode.lowercase(Locale.ROOT).contains(needle) ||
                product.category.lowercase(Locale.ROOT).contains(needle) ||
                product.brand.lowercase(Locale.ROOT).contains(needle)
        }.sortedWith(
            compareByDescending<Product> { it.name.lowercase(Locale.ROOT).startsWith(needle) }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        ).take(limit.coerceAtLeast(1))
    }

    fun hasExactMatch(products: List<Product>, query: String): Boolean {
        val needle = query.trim().lowercase(Locale.ROOT)
        if (needle.isEmpty()) return false
        return filterOrderableGoods(products).any {
            it.name.trim().lowercase(Locale.ROOT) == needle ||
                (it.sku.isNotBlank() && it.sku.trim().lowercase(Locale.ROOT) == needle) ||
                (it.barcode.isNotBlank() && it.barcode.trim().lowercase(Locale.ROOT) == needle)
        }
    }

    fun buildCustomGoodDraft(
        name: String,
        unit: String,
        unitCostMinor: Long,
        sellingPriceMinor: Long = 0L,
        category: String = "General",
        sku: String = "",
        businessId: String = "",
        branchId: String = "",
        warehouseId: String = ""
    ): Product {
        val cleanName = name.trim().take(160)
        val cleanUnit = unit.trim().ifBlank { "Pcs" }.take(30)
        val cleanCategory = category.trim().ifBlank { "General" }.take(80)
        val cleanSku = sku.trim().ifBlank { generateDraftSku(cleanName) }.take(64)
        return Product(
            id = "",
            businessId = businessId,
            branchId = branchId,
            warehouseId = warehouseId,
            itemType = "PRODUCT",
            name = cleanName,
            sku = cleanSku,
            category = cleanCategory,
            unit = cleanUnit,
            purchasePriceMinor = unitCostMinor.coerceAtLeast(0L),
            sellingPriceMinor = sellingPriceMinor.coerceAtLeast(0L),
            stockQty = 0L,
            isActive = true
        )
    }

    private fun generateDraftSku(name: String): String {
        val letters = name.uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9]+"), "-")
            .trim('-')
            .take(10)
            .ifBlank { "ITEM" }
        return "PO-$letters"
    }
}

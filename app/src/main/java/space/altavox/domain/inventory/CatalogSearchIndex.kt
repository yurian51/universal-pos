package space.altavox.domain.inventory

import space.altavox.domain.model.Product
import java.util.Locale

/**
 * Pre-normalized catalog search index built once per product catalog snapshot so
 * interactive search filtering avoids per-keystroke Locale lowercase allocations.
 */
class CatalogSearchIndex private constructor(
    private val entries: List<IndexedProduct>
) {
    private data class IndexedProduct(
        val product: Product,
        val nameLower: String,
        val skuLower: String,
        val barcodeLower: String,
        val category: String
    )

    fun filter(query: String, selectedCategory: String): List<Product> {
        val cleanQuery = query.trim().lowercase(Locale.ROOT)
        val filterCategory = selectedCategory != "All"
        if (!filterCategory && cleanQuery.isEmpty()) {
            return entries.map { it.product }
        }
        val result = ArrayList<Product>(minOf(entries.size, 64))
        for (item in entries) {
            if (filterCategory && item.category != selectedCategory) continue
            if (cleanQuery.isEmpty() ||
                item.nameLower.contains(cleanQuery) ||
                item.skuLower.contains(cleanQuery) ||
                item.barcodeLower.contains(cleanQuery)
            ) {
                result.add(item.product)
            }
        }
        return result
    }

    companion object {
        fun fromProducts(products: List<Product>): CatalogSearchIndex {
            val indexed = ArrayList<IndexedProduct>(products.size)
            for (product in products) {
                indexed.add(
                    IndexedProduct(
                        product = product,
                        nameLower = product.name.lowercase(Locale.ROOT),
                        skuLower = product.sku.lowercase(Locale.ROOT),
                        barcodeLower = product.barcode.lowercase(Locale.ROOT),
                        category = product.category
                    )
                )
            }
            return CatalogSearchIndex(indexed)
        }
    }
}

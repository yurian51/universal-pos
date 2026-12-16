package space.altavox.data.catalog

import space.altavox.data.local.CatalogImageJobEntity
import space.altavox.domain.model.Product

data class CatalogCacheDiffResult(
    val changedProducts: List<Product>,
    val removedProductIds: List<String>
)

/**
 * Computes minimal diff sets between incoming Firestore product snapshots and the
 * previously persisted SQLite cache signatures so unchanged catalog snapshots
 * perform zero Room writes and avoid rewriting large inline-image rows.
 */
object CatalogCacheDiffSyncer {

    fun productCacheSignature(
        product: Product,
        localStagedImagePath: String = "",
        pendingStoragePath: String = ""
    ): String {
        val updatedSec = product.updatedAt?.seconds ?: 0L
        val updatedNs = product.updatedAt?.nanoseconds ?: 0
        return buildString(128) {
            append(product.id).append('|')
            append(product.businessId).append('|')
            append(product.branchId).append('|')
            append(product.name).append('|')
            append(product.sku).append('|')
            append(product.barcode).append('|')
            append(product.category).append('|')
            append(product.brand).append('|')
            append(product.variantName).append('|')
            append(product.unit).append('|')
            append(product.itemType).append('|')
            append(product.purchasePriceMinor).append('|')
            append(product.sellingPriceMinor).append('|')
            append(product.wholesalePriceMinor).append('|')
            append(product.taxRateBps).append('|')
            append(product.taxCalculationType).append('|')
            append(product.fixedTaxMinorPerUnit).append('|')
            append(product.stockQty).append('|')
            append(product.minStockLevel).append('|')
            append(product.damagedQty).append('|')
            append(product.expiredQty).append('|')
            append(product.expiryDateIso).append('|')
            append(product.isQuarantined).append('|')
            append(product.isActive).append('|')
            append(product.imageUrl.length).append(':').append(product.imageUrl.hashCode()).append('|')
            append(product.imageStoragePath).append('|')
            append(product.imageStatus).append('|')
            append(product.imageUpdatedEpochMs).append('|')
            append(localStagedImagePath).append('|')
            append(pendingStoragePath).append('|')
            append(updatedSec).append('.').append(updatedNs)
        }
    }

    fun computeDiff(
        products: List<Product>,
        pendingUploadsByProductId: Map<String, CatalogImageJobEntity>,
        knownSignatures: MutableMap<String, String>
    ): CatalogCacheDiffResult {
        val changed = ArrayList<Product>()
        val seenIds = HashSet<String>(products.size.coerceAtLeast(16))

        for (product in products) {
            seenIds.add(product.id)
            val pending = pendingUploadsByProductId[product.id]
            val sig = productCacheSignature(
                product = product,
                localStagedImagePath = pending?.stagedFilePath.orEmpty(),
                pendingStoragePath = pending?.targetStoragePath.orEmpty()
            )
            if (knownSignatures[product.id] != sig) {
                knownSignatures[product.id] = sig
                changed.add(product)
            }
        }

        val removed = ArrayList<String>()
        val iter = knownSignatures.keys.iterator()
        while (iter.hasNext()) {
            val existingId = iter.next()
            if (existingId !in seenIds) {
                removed.add(existingId)
                iter.remove()
            }
        }

        return CatalogCacheDiffResult(
            changedProducts = changed,
            removedProductIds = removed
        )
    }
}

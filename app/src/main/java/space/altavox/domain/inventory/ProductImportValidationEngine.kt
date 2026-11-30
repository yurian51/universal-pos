package space.altavox.domain.inventory

import space.altavox.domain.model.Product

enum class ProductImportRejection {
    MISSING_NAME,
    MISSING_SKU,
    DUPLICATE_SKU,
    DUPLICATE_BARCODE,
    INVALID_PRICE,
    INVALID_TAX_RATE,
    INVALID_STOCK
}

data class ProductImportRejectionRow(
    val rowNumber: Int,
    val product: Product,
    val reasons: Set<ProductImportRejection>
)

data class ProductImportValidationResult(
    val accepted: List<Product>,
    val rejected: List<ProductImportRejectionRow>
) {
    val totalRows: Int get() = accepted.size + rejected.size
}

/**
 * Pure preflight validation for product imports. Identity checks are case-insensitive
 * and include both the existing catalogue and earlier rows in the same import.
 */
object ProductImportValidationEngine {
    fun validate(
        incoming: List<Product>,
        existing: List<Product>,
        defaultBranchId: String = ""
    ): ProductImportValidationResult {
        val knownSkus = existing.mapNotNull { it.sku.trim().takeIf(String::isNotBlank)?.identityKey() }.toMutableSet()
        val knownBarcodes = existing.mapNotNull { it.barcode.trim().takeIf(String::isNotBlank)?.identityKey() }.toMutableSet()
        val accepted = mutableListOf<Product>()
        val rejected = mutableListOf<ProductImportRejectionRow>()

        incoming.forEachIndexed { index, candidate ->
            val name = candidate.name.trim()
            val sku = candidate.sku.trim()
            val barcode = candidate.barcode.trim()
            val reasons = linkedSetOf<ProductImportRejection>()

            if (name.isBlank()) reasons += ProductImportRejection.MISSING_NAME
            if (sku.isBlank()) reasons += ProductImportRejection.MISSING_SKU
            if (sku.isNotBlank() && sku.identityKey() in knownSkus) reasons += ProductImportRejection.DUPLICATE_SKU
            if (barcode.isNotBlank() && barcode.identityKey() in knownBarcodes) reasons += ProductImportRejection.DUPLICATE_BARCODE
            if (candidate.purchasePriceMinor < 0L || candidate.sellingPriceMinor < 0L ||
                candidate.wholesalePriceMinor < 0L || candidate.mrpMinor < 0L
            ) reasons += ProductImportRejection.INVALID_PRICE
            if (candidate.taxRateBps !in 0L..5000L || candidate.fixedTaxMinorPerUnit < 0L) {
                reasons += ProductImportRejection.INVALID_TAX_RATE
            }
            if (candidate.stockQty < 0L || candidate.minStockLevel < 0L) {
                reasons += ProductImportRejection.INVALID_STOCK
            }

            if (reasons.isEmpty()) {
                knownSkus += sku.identityKey()
                if (barcode.isNotBlank()) knownBarcodes += barcode.identityKey()
                accepted += candidate.copy(
                    name = name,
                    sku = sku,
                    barcode = barcode,
                    category = candidate.category.trim().ifBlank { "General" },
                    unit = candidate.unit.trim().ifBlank { "Pcs" },
                    branchId = candidate.branchId.ifBlank { defaultBranchId }
                )
            } else {
                rejected += ProductImportRejectionRow(index + 2, candidate, reasons)
            }
        }
        return ProductImportValidationResult(accepted, rejected)
    }

    private fun String.identityKey(): String = trim().lowercase()
}

package space.altavox.domain.inventory

import space.altavox.domain.model.Customer
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier

data class DataIntegrityIssue(
    val severity: String,
    val entityType: String,
    val entityId: String,
    val message: String
)

data class DataIntegrityReport(
    val productsScanned: Int,
    val salesScanned: Int,
    val purchasesScanned: Int,
    val customersScanned: Int,
    val suppliersScanned: Int,
    val journalsScanned: Int,
    val issues: List<DataIntegrityIssue>
) {
    val criticalCount: Int get() = issues.count { it.severity == "CRITICAL" }
    val warningCount: Int get() = issues.count { it.severity == "WARNING" }
    val passed: Boolean get() = issues.isEmpty()
}

object DataIntegrityEngine {
    fun inspect(
        products: List<Product>,
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        journals: List<JournalEntry>
    ): DataIntegrityReport {
        val issues = mutableListOf<DataIntegrityIssue>()
        fun add(severity: String, type: String, id: String, message: String) {
            issues += DataIntegrityIssue(severity, type, id, message)
        }

        products.forEach { p ->
            if (p.name.isBlank()) add("CRITICAL", "PRODUCT", p.id, "Product name is missing.")
            if (p.sku.isBlank()) add("CRITICAL", "PRODUCT", p.id, "SKU is missing.")
            if (p.sellingPriceMinor < 0L || p.purchasePriceMinor < 0L || p.wholesalePriceMinor < 0L || p.mrpMinor < 0L) {
                add("CRITICAL", "PRODUCT", p.id, "One or more product prices are negative.")
            }
            if (p.taxRateBps !in 0L..5000L) add("WARNING", "PRODUCT", p.id, "Tax rate is outside the supported 0–50% range.")
            if (p.fixedTaxMinorPerUnit < 0L) add("CRITICAL", "PRODUCT", p.id, "Fixed tax amount is negative.")
            if (p.minStockLevel < 0L) add("WARNING", "PRODUCT", p.id, "Minimum stock threshold is negative.")
        }
        products.filter { it.isActive && it.sku.isNotBlank() }
            .groupBy { it.sku.trim().lowercase() }
            .filterValues { it.size > 1 }
            .forEach { (_, duplicates) ->
                duplicates.forEach { add("CRITICAL", "PRODUCT", it.id, "Active SKU is duplicated: " + it.sku) }
            }
        products.filter { it.isActive && it.barcode.isNotBlank() }
            .groupBy { it.barcode.trim().lowercase() }
            .filterValues { it.size > 1 }
            .forEach { (_, duplicates) ->
                duplicates.forEach { add("CRITICAL", "PRODUCT", it.id, "Active barcode is duplicated.") }
            }

        sales.forEach { sale ->
            if (sale.totalMinor < 0L || sale.subtotalMinor < 0L || sale.discountMinor < 0L ||
                sale.taxMinor < 0L || sale.paidMinor < 0L || sale.balanceMinor < 0L ||
                sale.refundedMinor < 0L || sale.refundedMinor > sale.totalMinor
            ) add("CRITICAL", "SALE", sale.id, "Sale contains an invalid negative or out-of-range amount.")
            if (sale.status == "COMPLETED" && sale.receiptNumber.isBlank()) {
                add("WARNING", "SALE", sale.id, "Completed sale has no receipt number.")
            }
            if (sale.createdAt == null) add("WARNING", "SALE", sale.id, "Sale has no confirmed creation timestamp.")
        }
        sales.filter { it.receiptNumber.isNotBlank() && it.status != "VOIDED" }
            .groupBy { it.receiptNumber.trim().lowercase() }
            .filterValues { it.size > 1 }
            .forEach { (_, duplicates) ->
                duplicates.forEach { add("WARNING", "SALE", it.id, "Receipt number is duplicated.") }
            }

        purchases.forEach { purchase ->
            if (purchase.totalCostMinor < 0L || purchase.paidAmountMinor < 0L) {
                add("CRITICAL", "PURCHASE", purchase.id, "Purchase contains a negative amount.")
            }
            if (purchase.paidAmountMinor > purchase.totalCostMinor) {
                add("WARNING", "PURCHASE", purchase.id, "Paid amount exceeds purchase total.")
            }
            if (purchase.createdAt == null) add("WARNING", "PURCHASE", purchase.id, "Purchase has no confirmed creation timestamp.")
        }

        customers.filter { it.phone.isNotBlank() }
            .groupBy { it.phone.filter { digit -> digit.isDigit() } }
            .filter { it.key.isNotBlank() && it.value.size > 1 }
            .values.flatten().forEach { add("WARNING", "CUSTOMER", it.id, "Customer phone number is duplicated.") }
        suppliers.filter { it.phone.isNotBlank() }
            .groupBy { it.phone.filter(Char::isDigit) }
            .filter { it.key.isNotBlank() && it.value.size > 1 }
            .values.flatten().forEach { add("WARNING", "SUPPLIER", it.id, "Supplier phone number is duplicated.") }

        journals.forEach { entry ->
            if (entry.createdAt == null) add("WARNING", "JOURNAL", entry.id, "Journal entry has no confirmed posting timestamp.")
            val debit = entry.lines.sumOf { (it["debitMinor"] as? Number)?.toLong() ?: 0L }
            val credit = entry.lines.sumOf { (it["creditMinor"] as? Number)?.toLong() ?: 0L }
            val invalidLine = entry.lines.any { line ->
                val d = (line["debitMinor"] as? Number)?.toLong() ?: 0L
                val c = (line["creditMinor"] as? Number)?.toLong() ?: 0L
                d < 0L || c < 0L || (d > 0L && c > 0L) ||
                    (line["accountCode"] as? String).isNullOrBlank()
            }
            if (invalidLine || entry.totalDebitMinor <= 0L ||
                entry.totalDebitMinor != entry.totalCreditMinor ||
                debit != entry.totalDebitMinor || credit != entry.totalCreditMinor
            ) add("CRITICAL", "JOURNAL", entry.id, "Journal entry is incomplete or unbalanced.")
        }

        return DataIntegrityReport(
            products.size, sales.size, purchases.size, customers.size, suppliers.size,
            journals.size, issues.distinct()
        )
    }
}

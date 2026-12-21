package space.altavox.domain.enterprise.v4

import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.IndustryCapability
import space.altavox.domain.model.IndustryCapabilityResolver
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement

data class RecordRelationshipSummary(
    val entityType: String,
    val entityId: String,
    val title: String,
    val linkedSalesCount: Int,
    val linkedSalesRevenueMinor: Long,
    val linkedPurchasesCount: Int,
    val linkedStockMovementsCount: Int,
    val linkedExpensesCount: Int,
    val estimatedGrossProfitMinor: Long,
    val highlights: List<String>
)

data class FeatureHealthItem(
    val moduleName: String,
    val status: String, // ACTIVE, ATTENTION, NEEDS_REVIEW
    val metricLabel: String,
    val detail: String
)

data class FeatureIntelligenceSnapshot(
    val activeProfilesCount: Int,
    val enabledCapabilitiesCount: Int,
    val totalRecordsScanned: Int,
    val activeRulesCount: Int,
    val openExceptionsCount: Int,
    val pendingApprovalsCount: Int,
    val lockedPeriodsCount: Int,
    val modules: List<FeatureHealthItem>
)

/**
 * Pure domain aggregator for V4 Record Relationship Intelligence and honest
 * live Universal Feature Intelligence (zero fabricated metrics).
 */
object RecordAndFeatureIntelligenceEngine {

    fun summarizeProductLinks(
        product: Product,
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        stockMovements: List<StockMovement>
    ): RecordRelationshipSummary {
        var soldUnits = 0L
        var salesRevenueMinor = 0L
        var linkedSales = 0
        sales.forEach { sale ->
            if (sale.status == "VOIDED") return@forEach
            val matchingLines = sale.items.filter { (it["productId"] as? String) == product.id }
            if (matchingLines.isNotEmpty()) {
                linkedSales++
                matchingLines.forEach { line ->
                    val qty = (line["qty"] as? Number)?.toLong()
                        ?: (line["quantity"] as? Number)?.toLong() ?: 0L
                    val lineTotal = (line["totalMinor"] as? Number)?.toLong()
                        ?: ((line["unitPriceMinor"] as? Number)?.toLong() ?: product.sellingPriceMinor) * qty
                    soldUnits += qty
                    salesRevenueMinor += lineTotal
                }
            }
        }
        val linkedPurchases = purchases.count { po ->
            po.items.any { (it["productId"] as? String) == product.id }
        }
        val movements = stockMovements.filter { it.productId == product.id }
        val estimatedCost = soldUnits * product.purchasePriceMinor
        val grossProfit = salesRevenueMinor - estimatedCost
        val highlights = buildList {
            if (product.stockQty <= product.minStockLevel && !product.isService) {
                add("Stock (${product.stockQty}) is at/below minimum (${product.minStockLevel}).")
            }
            if (linkedSales > 0) add("Appears in $linkedSales sale(s), $soldUnits unit(s) sold.")
            if (linkedPurchases > 0) add("Linked to $linkedPurchases purchase order(s).")
            if (movements.isNotEmpty()) add("${movements.size} stock movement ledger entry(s).")
        }
        return RecordRelationshipSummary(
            entityType = "PRODUCT",
            entityId = product.id,
            title = product.name,
            linkedSalesCount = linkedSales,
            linkedSalesRevenueMinor = salesRevenueMinor,
            linkedPurchasesCount = linkedPurchases,
            linkedStockMovementsCount = movements.size,
            linkedExpensesCount = 0,
            estimatedGrossProfitMinor = grossProfit,
            highlights = highlights
        )
    }

    fun summarizeCustomerLinks(
        customer: Customer,
        sales: List<Sale>
    ): RecordRelationshipSummary {
        val matchingSales = sales.filter {
            it.status != "VOIDED" && (it.customerId == customer.id ||
                (it.customerPhone.isNotBlank() && it.customerPhone == customer.phone))
        }
        val revenue = matchingSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        val cogs = matchingSales.sumOf { it.costOfGoodsMinor }
        val highlights = buildList {
            if (customer.outstandingBalanceMinor > 0L) add("Has outstanding receivable balance.")
            if (customer.creditLimitMinor > 0L && customer.outstandingBalanceMinor > customer.creditLimitMinor) {
                add("Balance exceeds configured credit limit.")
            }
            if (matchingSales.isNotEmpty()) add("${matchingSales.size} completed/partial sale(s) recorded.")
        }
        return RecordRelationshipSummary(
            entityType = "CUSTOMER",
            entityId = customer.id,
            title = customer.name,
            linkedSalesCount = matchingSales.size,
            linkedSalesRevenueMinor = revenue,
            linkedPurchasesCount = 0,
            linkedStockMovementsCount = 0,
            linkedExpensesCount = 0,
            estimatedGrossProfitMinor = revenue - cogs,
            highlights = highlights
        )
    }

    fun buildFeatureIntelligence(
        business: Business?,
        products: List<Product>,
        sales: List<Sale>,
        customers: List<Customer>,
        expenses: List<Expense>,
        activeRulesCount: Int,
        ruleConflictsCount: Int,
        openExceptionsCount: Int,
        criticalExceptionsCount: Int,
        pendingApprovalsCount: Int,
        lockedPeriodsCount: Int,
        integrityCriticalCount: Int,
        integrityWarningCount: Int
    ): FeatureIntelligenceSnapshot {
        val profiles = space.altavox.domain.engines.BusinessDnaEngine.activeProfiles(business)
        val capabilities = IndustryCapabilityResolver.resolve(profiles)
        val totalRecords = products.size + sales.size + customers.size + expenses.size

        val modules = listOf(
            FeatureHealthItem(
                moduleName = "Business Rules Engine",
                status = if (ruleConflictsCount > 0) "ATTENTION" else "ACTIVE",
                metricLabel = "$activeRulesCount active",
                detail = if (ruleConflictsCount > 0) "$ruleConflictsCount priority conflict(s) detected" else "No rule conflicts detected"
            ),
            FeatureHealthItem(
                moduleName = "Exception Management",
                status = when {
                    criticalExceptionsCount > 0 -> "NEEDS_REVIEW"
                    openExceptionsCount > 0 -> "ATTENTION"
                    else -> "ACTIVE"
                },
                metricLabel = "$openExceptionsCount open",
                detail = if (criticalExceptionsCount > 0) "$criticalExceptionsCount critical unresolved issue(s)" else "Queue monitored"
            ),
            FeatureHealthItem(
                moduleName = "Approvals & Four-Eyes",
                status = if (pendingApprovalsCount > 0) "ATTENTION" else "ACTIVE",
                metricLabel = "$pendingApprovalsCount pending",
                detail = "Self-approval blocked across all requests"
            ),
            FeatureHealthItem(
                moduleName = "Financial Period Locks",
                status = "ACTIVE",
                metricLabel = "$lockedPeriodsCount closed/locked",
                detail = "Backdated posting guard ready"
            ),
            FeatureHealthItem(
                moduleName = "Data Integrity Scan",
                status = when {
                    integrityCriticalCount > 0 -> "NEEDS_REVIEW"
                    integrityWarningCount > 0 -> "ATTENTION"
                    else -> "ACTIVE"
                },
                metricLabel = "$integrityCriticalCount crit / $integrityWarningCount warn",
                detail = "Live scan across $totalRecords record(s)"
            ),
            FeatureHealthItem(
                moduleName = "Industry DNA Capabilities",
                status = "ACTIVE",
                metricLabel = "${capabilities.size}/${IndustryCapability.entries.size}",
                detail = "${profiles.size} active profile(s): ${profiles.joinToString { it.name }}"
            )
        )

        return FeatureIntelligenceSnapshot(
            activeProfilesCount = profiles.size,
            enabledCapabilitiesCount = capabilities.size,
            totalRecordsScanned = totalRecords,
            activeRulesCount = activeRulesCount,
            openExceptionsCount = openExceptionsCount,
            pendingApprovalsCount = pendingApprovalsCount,
            lockedPeriodsCount = lockedPeriodsCount,
            modules = modules
        )
    }
}

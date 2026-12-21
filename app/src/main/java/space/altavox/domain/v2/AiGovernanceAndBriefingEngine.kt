package space.altavox.domain.v2

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier

enum class AiClaimBasis {
    ACTUAL_FACT,
    STATISTICAL_FORECAST,
    INSUFFICIENT_DATA
}

data class AiFactCitation(
    val metricKey: String,
    val label: String,
    val valueFormatted: String,
    val basis: AiClaimBasis,
    val sourceRefs: List<String>,
    val calculationNote: String
)

data class AiUncertaintyNotice(
    val code: String,
    val messageEn: String,
    val messageSw: String
)

data class AiScopedBriefing(
    val businessId: String,
    val generatedEpochMs: Long,
    val currency: String,
    val canViewFinancialProfit: Boolean,
    val canViewSupplierPayables: Boolean,
    val redactedSections: List<String>,
    val citations: List<AiFactCitation>,
    val uncertainties: List<AiUncertaintyNotice>,
    val branchRevenueRank: List<Pair<String, Long>>,
    val groundedContextForAi: String
)

enum class AiActionProposalStatus {
    PROPOSED_READ_ONLY,
    APPROVED_BY_HUMAN,
    REJECTED_BY_HUMAN
}

data class AiActionProposal(
    val proposalId: String,
    val businessId: String,
    val requestedByUid: String,
    val targetDomain: String,
    val summary: String,
    val requiredPermission: PosPermission,
    val sourceRefs: List<String>,
    val status: AiActionProposalStatus = AiActionProposalStatus.PROPOSED_READ_ONLY,
    val approvedByUid: String? = null,
    val createdEpochMs: Long,
    val decidedEpochMs: Long? = null
)

/**
 * Phase 3: AI Business Brain governance layer.
 * Enforces tenant isolation, permission-scoped context redaction (e.g., cashiers never see
 * confidential net profit or supplier AP inside AI prompts), explicit ACTUAL_FACT vs
 * STATISTICAL_FORECAST labeling, and human-approved action proposal audit records.
 * Never mutates financial records autonomously.
 */
object AiGovernanceAndBriefingEngine {

    private val VALID_SALE_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED")

    fun buildScopedBriefing(
        activeBusinessId: String,
        currency: String,
        grantedPermissions: Set<PosPermission>,
        isOwnerOrAdmin: Boolean,
        sales: List<Sale>,
        expenses: List<Expense>,
        products: List<Product>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        purchases: List<PurchaseOrder>,
        branches: List<Branch>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): AiScopedBriefing {
        val cleanBiz = activeBusinessId.trim()
        require(cleanBiz.isNotBlank()) { "activeBusinessId is required for scoped AI briefing." }
        val curr = currency.ifBlank { "TZS" }

        // Strict tenant isolation before any aggregation
        val scopedSales = sales.filter { it.businessId == cleanBiz && it.status in VALID_SALE_STATUSES }
        val scopedExpenses = expenses.filter { it.businessId == cleanBiz }
        val scopedProducts = products.filter { it.businessId == cleanBiz && it.isActive }
        val scopedCustomers = customers.filter { it.businessId == cleanBiz }
        val scopedSuppliers = suppliers.filter { it.businessId == cleanBiz }
        val scopedPurchases = purchases.filter { it.businessId == cleanBiz }
        val branchNames = branches.filter { it.businessId == cleanBiz }.associate { it.id to it.name }

        val canProfit = isOwnerOrAdmin || PosPermission.ACCESS_FINANCIALS in grantedPermissions
        val canPayables = isOwnerOrAdmin || PosPermission.ACCESS_FINANCIALS in grantedPermissions ||
            PosPermission.MANAGE_INVENTORY in grantedPermissions
        val canDebt = isOwnerOrAdmin || PosPermission.VIEW_CUSTOMER_DEBTS in grantedPermissions

        val redacted = mutableListOf<String>()
        val citations = mutableListOf<AiFactCitation>()
        val uncertainties = mutableListOf<AiUncertaintyNotice>()

        val netRevenue = scopedSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        val saleRefs = scopedSales.take(5).map { it.receiptNumber.ifBlank { it.id } }

        citations += AiFactCitation(
            metricKey = "NET_REVENUE",
            label = "Net Revenue",
            valueFormatted = MoneyFormatter.format(netRevenue, curr),
            basis = if (scopedSales.isEmpty()) AiClaimBasis.INSUFFICIENT_DATA else AiClaimBasis.ACTUAL_FACT,
            sourceRefs = saleRefs,
            calculationNote = "sum(totalMinor - refundedMinor) over ${scopedSales.size} tenant-scoped sales"
        )

        val lowStock = scopedProducts.filter { !it.isService && it.stockQty <= it.minStockLevel }
        citations += AiFactCitation(
            metricKey = "LOW_STOCK_COUNT",
            label = "Low Stock SKUs",
            valueFormatted = "${lowStock.size}",
            basis = if (scopedProducts.isEmpty()) AiClaimBasis.INSUFFICIENT_DATA else AiClaimBasis.ACTUAL_FACT,
            sourceRefs = lowStock.take(5).map { it.sku.ifBlank { it.name } },
            calculationNote = "count(active non-service products where stockQty <= minStockLevel)"
        )

        if (canProfit) {
            val totalCogs = scopedSales.sumOf { it.costOfGoodsMinor.coerceAtLeast(0L) }
            val grossProfit = netRevenue - totalCogs
            val totalExp = scopedExpenses.sumOf { it.amountMinor.coerceAtLeast(0L) }
            val netProfit = grossProfit - totalExp
            val marginPct = if (netRevenue > 0L) {
                BigDecimal.valueOf(grossProfit)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(netRevenue), 1, RoundingMode.HALF_UP)
                    .toPlainString()
            } else "0.0"
            citations += AiFactCitation(
                metricKey = "GROSS_PROFIT",
                label = "Gross Profit",
                valueFormatted = "${MoneyFormatter.format(grossProfit, curr)} ($marginPct%)",
                basis = if (scopedSales.isEmpty()) AiClaimBasis.INSUFFICIENT_DATA else AiClaimBasis.ACTUAL_FACT,
                sourceRefs = saleRefs,
                calculationNote = "netRevenue - sum(costOfGoodsMinor)"
            )
            citations += AiFactCitation(
                metricKey = "NET_PROFIT",
                label = "Net Profit",
                valueFormatted = MoneyFormatter.format(netProfit, curr),
                basis = if (scopedSales.isEmpty() && scopedExpenses.isEmpty()) AiClaimBasis.INSUFFICIENT_DATA else AiClaimBasis.ACTUAL_FACT,
                sourceRefs = scopedExpenses.take(3).map { it.id } + saleRefs.take(2),
                calculationNote = "grossProfit - sum(operatingExpenses)"
            )
        } else {
            redacted += "PROFIT_AND_EXPENSES"
        }

        if (canDebt) {
            val totalAr = scopedCustomers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
            citations += AiFactCitation(
                metricKey = "CUSTOMER_AR",
                label = "Customer Receivables (AR)",
                valueFormatted = MoneyFormatter.format(totalAr, curr),
                basis = if (scopedCustomers.isEmpty()) AiClaimBasis.INSUFFICIENT_DATA else AiClaimBasis.ACTUAL_FACT,
                sourceRefs = scopedCustomers.filter { it.outstandingBalanceMinor > 0L }.take(5).map { it.name },
                calculationNote = "sum(customer.outstandingBalanceMinor)"
            )
        } else {
            redacted += "CUSTOMER_RECEIVABLES"
        }

        if (canPayables) {
            val totalAp = scopedSuppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
            citations += AiFactCitation(
                metricKey = "SUPPLIER_AP",
                label = "Supplier Payables (AP)",
                valueFormatted = MoneyFormatter.format(totalAp, curr),
                basis = if (scopedSuppliers.isEmpty()) AiClaimBasis.INSUFFICIENT_DATA else AiClaimBasis.ACTUAL_FACT,
                sourceRefs = scopedSuppliers.filter { it.outstandingBalanceMinor > 0L }.take(5).map { it.name },
                calculationNote = "sum(supplier.outstandingBalanceMinor)"
            )
            val openPos = scopedPurchases.count { it.status in setOf("DRAFT", "ORDERED", "PARTIAL") }
            citations += AiFactCitation(
                metricKey = "OPEN_PO_COUNT",
                label = "Open Purchase Orders",
                valueFormatted = "$openPos",
                basis = AiClaimBasis.ACTUAL_FACT,
                sourceRefs = scopedPurchases.filter { it.status in setOf("DRAFT", "ORDERED", "PARTIAL") }.take(5).map { it.poNumber.ifBlank { it.id } },
                calculationNote = "count(POs in DRAFT/ORDERED/PARTIAL)"
            )
        } else {
            redacted += "SUPPLIER_PAYABLES"
        }

        // Statistical 30-day run-rate forecast (explicitly labeled STATISTICAL_FORECAST)
        val dayMs = 86_400_000L
        val cutoff30d = nowEpochMs - (30L * dayMs)
        val sales30d = scopedSales.filter { (it.createdAt?.toDate()?.time ?: 0L) >= cutoff30d }
        val activeDays = sales30d.mapNotNull { it.createdAt?.toDate()?.time?.div(dayMs) }.distinct().size
        if (sales30d.size >= 5 && activeDays >= 3) {
            val rev30d = sales30d.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
            val dailyRunRate = BigDecimal.valueOf(rev30d)
                .divide(BigDecimal.valueOf(activeDays.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
            val projected30d = dailyRunRate * 30L
            citations += AiFactCitation(
                metricKey = "FORECAST_30D_REVENUE",
                label = "30-Day Revenue Forecast (Run-Rate)",
                valueFormatted = MoneyFormatter.format(projected30d, curr),
                basis = AiClaimBasis.STATISTICAL_FORECAST,
                sourceRefs = listOf("activeDays=$activeDays", "sales30d=${sales30d.size}"),
                calculationNote = "(sales30dNetRevenue / activeDays) * 30 — simple projection, not guaranteed revenue"
            )
        } else {
            uncertainties += AiUncertaintyNotice(
                code = "LOW_HISTORY_FORECAST",
                messageEn = "At least 5 sales across 3 active days are required before generating a revenue forecast.",
                messageSw = "Angalau mauzo 5 katika siku 3 tofauti yanahitajika kabla ya kutoa utabiri wa mapato."
            )
        }

        if (scopedSales.any { it.costOfGoodsMinor == 0L && it.totalMinor > 0L } && canProfit) {
            uncertainties += AiUncertaintyNotice(
                code = "MISSING_COGS",
                messageEn = "Some completed sales have zero recorded COGS; reported gross profit may be overstated.",
                messageSw = "Baadhi ya mauzo hayana gharama ya bidhaa (COGS); faida ghafi inaweza kuonekana kubwa kuliko halisi."
            )
        }

        val branchRank = scopedSales
            .groupBy { branchNames[it.branchId] ?: it.branchId.ifBlank { "Main" } }
            .map { (branch, list) -> branch to list.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) } }
            .sortedByDescending { it.second }

        val contextText = buildString {
            appendLine("TENANT_SCOPE_ID=$cleanBiz")
            appendLine("CURRENCY=$curr")
            appendLine("REDACTED_FOR_ROLE=${redacted.joinToString(",").ifBlank { "NONE" }}")
            citations.forEach { c ->
                appendLine("[${c.basis.name}] ${c.label}: ${c.valueFormatted} | formula=${c.calculationNote} | refs=${c.sourceRefs.joinToString(",")}")
            }
            if (branchRank.size > 1) {
                appendLine("[ACTUAL_FACT] Branch Ranking: ${branchRank.joinToString { "${it.first}=${MoneyFormatter.format(it.second, curr)}" }}")
            }
            uncertainties.forEach { u ->
                appendLine("[UNCERTAINTY:${u.code}] ${u.messageEn}")
            }
        }

        return AiScopedBriefing(
            businessId = cleanBiz,
            generatedEpochMs = nowEpochMs,
            currency = curr,
            canViewFinancialProfit = canProfit,
            canViewSupplierPayables = canPayables,
            redactedSections = redacted,
            citations = citations,
            uncertainties = uncertainties,
            branchRevenueRank = branchRank,
            groundedContextForAi = contextText
        )
    }

    fun createReadOnlyProposal(
        businessId: String,
        requestedByUid: String,
        targetDomain: String,
        summary: String,
        requiredPermission: PosPermission,
        sourceRefs: List<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): AiActionProposal {
        require(businessId.isNotBlank()) { "businessId is required" }
        require(summary.trim().length >= 5) { "Action proposal summary must be descriptive." }
        return AiActionProposal(
            proposalId = "aiprop_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            businessId = businessId.trim(),
            requestedByUid = requestedByUid.trim(),
            targetDomain = targetDomain.trim().uppercase(),
            summary = summary.trim(),
            requiredPermission = requiredPermission,
            sourceRefs = sourceRefs.distinct().take(10),
            status = AiActionProposalStatus.PROPOSED_READ_ONLY,
            createdEpochMs = nowEpochMs
        )
    }

    fun decideProposal(
        proposal: AiActionProposal,
        approverUid: String,
        approverPermissions: Set<PosPermission>,
        isOwnerOrAdmin: Boolean,
        approve: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<AiActionProposal> {
        if (proposal.status != AiActionProposalStatus.PROPOSED_READ_ONLY) {
            return Result.failure(IllegalStateException("Proposal ${proposal.proposalId} is already finalized (${proposal.status})."))
        }
        val allowed = isOwnerOrAdmin || proposal.requiredPermission in approverPermissions
        if (!allowed) {
            return Result.failure(SecurityException("Missing permission ${proposal.requiredPermission.name} to decide AI action proposal."))
        }
        return Result.success(
            proposal.copy(
                status = if (approve) AiActionProposalStatus.APPROVED_BY_HUMAN else AiActionProposalStatus.REJECTED_BY_HUMAN,
                approvedByUid = approverUid.trim(),
                decidedEpochMs = nowEpochMs
            )
        )
    }
}

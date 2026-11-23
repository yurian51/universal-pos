package com.example.domain.reports

import com.example.domain.finance.MoneyFormatter
import com.example.domain.finance.PosCalculator
import com.example.domain.model.Customer
import com.example.domain.model.JournalEntry
import com.example.domain.model.Product
import com.example.domain.model.RefundRecord
import com.example.domain.model.PurchaseOrder
import com.example.domain.model.Sale
import com.example.domain.model.Supplier
import com.example.ui.PosUiState
import com.example.ui.VyaparUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class VyaparReportType(
    val titleEn: String,
    val titleSw: String,
    val categoryEn: String
) {
    DAY_BOOK("Day Book", "Kitabu cha Siku", "Transaction"),
    SALE_SUMMARY("Sale Report", "Ripoti ya Mauzo", "Transaction"),
    PURCHASE_SUMMARY("Purchase Report", "Ripoti ya Manunuzi", "Transaction"),
    BILL_WISE_PROFIT("Bill-wise Profit", "Faida kwa Kila Risiti", "Transaction"),
    DISCOUNT_SUMMARY("Discount & Promo Report", "Ripoti ya Punguzo", "Transaction"),
    PARTY_SUMMARY("All Parties (AR/AP)", "Pande Zote (Madeni)", "Party"),
    PARTY_STATEMENT("Party Running Ledger", "Leja ya Mteja/Msambazaji", "Party"),
    AGEING_REPORT("Receivable / Payable Ageing", "Umri wa Madeni (Ageing)", "Party"),
    PARTY_WISE_PL("Party-wise Profit & Loss", "Faida kwa Kila Mteja", "Party"),
    VAT_TAX_SUMMARY("Tax / VAT Summary", "Muhtasari wa Kodi (VAT)", "Tax"),
    TAX_INPUT_OUTPUT_REGISTER("VAT Input vs Output", "Kodi ya Mauzo vs Manunuzi", "Tax"),
    ITEM_PROFIT_LOSS("Item-wise Profit & Loss", "Faida kwa Kila Bidhaa", "Stock"),
    STOCK_VALUATION("Stock Summary & Valuation", "Thamani ya Stoo", "Stock"),
    ITEM_STOCK_LEDGER("Item Stock Ledger", "Leja ya Mwendo wa Stoo", "Stock"),
    LOW_STOCK("Low & Out of Stock", "Stoo Ndogo & Zilizokwisha", "Stock"),
    BATCH_EXPIRY("Batch & Expiry Report", "Bachi & Muda wa Kuisha", "Stock"),
    EXPENSE_CATEGORY("Expense by Category", "Matumizi kwa Kundi", "Finance"),
    CASH_BANK_FLOW("Cash, Bank & Cheques", "Mtiririko wa Fedha & Benki", "Finance"),
    BALANCE_SHEET("Balance Sheet", "Mizania ya Biashara", "Finance"),
    CASH_FLOW("Cash Flow Statement", "Mzunguko wa Fedha", "Finance"),
    LOAN_EMI_REPORT("Loan & EMI Summary", "Ripoti ya Mikopo & EMI", "Finance"),
    SERVICE_PROFIT_LOSS("Service Revenue & Profit", "Mapato na Faida za Huduma", "Service"),
    SERVICE_PERFORMANCE("Service Branch Performance", "Utendaji wa Huduma kwa Tawi", "Service")
}

data class ServiceBranchPerformance(
    val branchId: String,
    val dayEpoch: Long,
    val serviceUnits: Long,
    val refundedUnits: Long,
    val serviceCount: Int,
    val grossRevenueMinor: Long,
    val refundsMinor: Long,
    val estimatedCostMinor: Long
) {
    val netRevenueMinor: Long get() = (grossRevenueMinor - refundsMinor).coerceAtLeast(0L)
    val grossProfitMinor: Long get() = netRevenueMinor - estimatedCostMinor
}

data class ServiceProfitRow(
    val serviceId: String,
    val serviceName: String,
    val quantitySold: Long,
    val quantityRefunded: Long,
    val grossRevenueMinor: Long,
    val refundsMinor: Long,
    val netRevenueMinor: Long,
    val estimatedCostMinor: Long,
    val grossProfitMinor: Long,
    val marginPct: Double
)

data class VyaparReportResult(
    val type: VyaparReportType,
    val title: String,
    val subtitle: String,
    val kpis: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalsRow: List<String> = emptyList(),
    val rightAlignedColumns: Set<Int> = emptySet(),
    val printableLines: List<String>
)

data class LedgerTableData(
    val title: String,
    val subtitle: String,
    val kpis: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalsRow: List<String>,
    val rightAlignedColumns: Set<Int>
)

data class AgeingBuckets(
    val days0To30Minor: Long = 0L,
    val days31To60Minor: Long = 0L,
    val days61To90Minor: Long = 0L,
    val days90PlusMinor: Long = 0L
) {
    val totalMinor: Long get() = days0To30Minor + days31To60Minor + days61To90Minor + days90PlusMinor
}

object VyaparReportBuilder {

    fun computeCustomerAgeing(customer: Customer, sales: List<Sale>, nowMs: Long = System.currentTimeMillis()): AgeingBuckets {
        if (customer.outstandingBalanceMinor <= 0L) return AgeingBuckets()
        val creditSales = sales.filter {
            it.customerId == customer.id &&
                it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED") &&
                it.paymentSummary.contains("CREDIT", ignoreCase = true)
        }.sortedByDescending { it.createdAt?.seconds ?: 0L }

        if (creditSales.isEmpty()) {
            return AgeingBuckets(days0To30Minor = customer.outstandingBalanceMinor)
        }
        var remaining = customer.outstandingBalanceMinor
        var b30 = 0L
        var b60 = 0L
        var b90 = 0L
        var b90p = 0L
        for (sale in creditSales) {
            if (remaining <= 0L) break
            val createdMs = (sale.createdAt?.seconds ?: (nowMs / 1000L)) * 1000L
            val ageDays = ((nowMs - createdMs) / 86_400_000L).coerceAtLeast(0L)
            val slice = minOf(remaining, sale.totalMinor.coerceAtLeast(0L))
            when {
                ageDays <= 30L -> b30 += slice
                ageDays <= 60L -> b60 += slice
                ageDays <= 90L -> b90 += slice
                else -> b90p += slice
            }
            remaining -= slice
        }
        if (remaining > 0L) b90p += remaining
        return AgeingBuckets(b30, b60, b90, b90p)
    }

    fun computeSupplierAgeing(supplier: Supplier, purchases: List<PurchaseOrder>, nowMs: Long = System.currentTimeMillis()): AgeingBuckets {
        if (supplier.outstandingBalanceMinor <= 0L) return AgeingBuckets()
        val unpaidPos = purchases.filter {
            it.supplierId == supplier.id && it.status in setOf("RECEIVED", "PARTIAL") && it.totalCostMinor > it.paidAmountMinor
        }.sortedByDescending { it.createdAt?.seconds ?: 0L }

        if (unpaidPos.isEmpty()) {
            return AgeingBuckets(days0To30Minor = supplier.outstandingBalanceMinor)
        }
        var remaining = supplier.outstandingBalanceMinor
        var b30 = 0L
        var b60 = 0L
        var b90 = 0L
        var b90p = 0L
        for (po in unpaidPos) {
            if (remaining <= 0L) break
            val createdMs = (po.createdAt?.seconds ?: (nowMs / 1000L)) * 1000L
            val ageDays = ((nowMs - createdMs) / 86_400_000L).coerceAtLeast(0L)
            val slice = minOf(remaining, (po.totalCostMinor - po.paidAmountMinor).coerceAtLeast(0L))
            when {
                ageDays <= 30L -> b30 += slice
                ageDays <= 60L -> b60 += slice
                ageDays <= 90L -> b90 += slice
                else -> b90p += slice
            }
            remaining -= slice
        }
        if (remaining > 0L) b90p += remaining
        return AgeingBuckets(b30, b60, b90, b90p)
    }

    fun computeServiceBranchPerformance(
        sales: List<Sale>,
        refunds: List<RefundRecord>
    ): List<ServiceBranchPerformance> {
        data class Key(val branchId: String, val dayEpoch: Long)
        data class Acc(
            var units: Long = 0L,
            var returnedUnits: Long = 0L,
            val serviceIds: MutableSet<String> = mutableSetOf(),
            var revenue: Long = 0L,
            var refunds: Long = 0L,
            var cost: Long = 0L
        )
        val aggregates = linkedMapOf<Key, Acc>()
        val eligibleSales = sales.filter { it.status !in setOf("QUOTATION", "HELD", "CANCELLED") }
        val saleById = eligibleSales.associateBy { it.id }
        eligibleSales.forEach { sale ->
            val key = Key(sale.branchId.ifBlank { "UNASSIGNED" }, (sale.createdAt?.seconds ?: 0L) / 86_400L)
            sale.items.forEach itemLoop@{ item ->
                val productId = (item["productId"] as? String).orEmpty()
                if ((item["inventoryTracked"] as? Boolean) != false && !productId.startsWith("service_")) return@itemLoop
                val serviceId = productId.removePrefix("service_").ifBlank {
                    (item["name"] as? String).orEmpty().trim().lowercase()
                }
                if (serviceId.isBlank()) return@itemLoop
                val qty = (item["qty"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val revenue = (item["netLineMinor"] as? Number)?.toLong()?.coerceAtLeast(0L)
                    ?: (((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * qty).coerceAtLeast(0L)
                val cost = ((item["unitCostMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L) * qty
                val acc = aggregates.getOrPut(key) { Acc() }
                acc.units += qty
                acc.serviceIds += serviceId
                acc.revenue += revenue
                acc.cost += cost
            }
        }
        refunds.forEach { refund ->
            val sale = saleById[refund.saleId] ?: return@forEach
            val key = Key(sale.branchId.ifBlank { "UNASSIGNED" }, (sale.createdAt?.seconds ?: 0L) / 86_400L)
            val acc = aggregates[key] ?: return@forEach
            refund.returnedItems.forEach itemLoop@{ item ->
                val productId = (item["productId"] as? String).orEmpty()
                if ((item["inventoryTracked"] as? Boolean) != false && !productId.startsWith("service_")) return@itemLoop
                val qty = (item["returnedQty"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val unitPrice = (item["unitPriceMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val unitCost = (item["unitCostMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                acc.returnedUnits += qty
                acc.refunds += unitPrice * qty
                acc.cost = (acc.cost - unitCost * qty).coerceAtLeast(0L)
            }
        }
        return aggregates.map { (key, acc) ->
            ServiceBranchPerformance(
                branchId = key.branchId,
                dayEpoch = key.dayEpoch,
                serviceUnits = acc.units,
                refundedUnits = acc.returnedUnits,
                serviceCount = acc.serviceIds.size,
                grossRevenueMinor = acc.revenue,
                refundsMinor = acc.refunds.coerceAtMost(acc.revenue),
                estimatedCostMinor = acc.cost
            )
        }.sortedWith(compareByDescending<ServiceBranchPerformance> { it.dayEpoch }.thenBy { it.branchId })
    }

    fun computeServiceProfitLoss(
        sales: List<Sale>,
        refunds: List<RefundRecord>
    ): List<ServiceProfitRow> {
        data class Accumulator(
            var name: String = "",
            var soldQty: Long = 0L,
            var refundedQty: Long = 0L,
            var grossRevenue: Long = 0L,
            var refundAmount: Long = 0L,
            var estimatedCost: Long = 0L
        )
        val totals = linkedMapOf<String, Accumulator>()
        val saleIds = sales.mapTo(mutableSetOf()) { it.id }
        sales.filter { it.status !in setOf("QUOTATION", "HELD", "CANCELLED") }.forEach { sale ->
            sale.items.forEach itemLoop@{ item ->
                val id = (item["productId"] as? String).orEmpty()
                val isService = (item["inventoryTracked"] as? Boolean) == false ||
                    id.startsWith("service_")
                if (!isService) return@itemLoop
                val serviceId = id.removePrefix("service_").ifBlank {
                    (item["name"] as? String).orEmpty().trim().lowercase()
                }
                if (serviceId.isBlank()) return@itemLoop
                val qty = (item["qty"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val revenue = (item["netLineMinor"] as? Number)?.toLong()?.coerceAtLeast(0L)
                    ?: (((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * qty).coerceAtLeast(0L)
                val unitCost = (item["unitCostMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val row = totals.getOrPut(serviceId) { Accumulator() }
                row.name = (item["name"] as? String).orEmpty().ifBlank { "Service" }
                row.soldQty += qty
                row.grossRevenue += revenue
                row.estimatedCost += unitCost * qty
            }
        }
        refunds.filter { it.saleId in saleIds }.forEach { refund ->
            refund.returnedItems.forEach itemLoop@{ item ->
                val id = (item["productId"] as? String).orEmpty()
                val isService = (item["inventoryTracked"] as? Boolean) == false ||
                    id.startsWith("service_")
                if (!isService) return@itemLoop
                val serviceId = id.removePrefix("service_").ifBlank {
                    (item["name"] as? String).orEmpty().trim().lowercase()
                }
                val row = totals[serviceId] ?: return@itemLoop
                val qty = (item["returnedQty"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val unitPrice = (item["unitPriceMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                val unitCost = (item["unitCostMinor"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
                row.refundedQty += qty
                row.refundAmount += unitPrice * qty
                row.estimatedCost = (row.estimatedCost - unitCost * qty).coerceAtLeast(0L)
            }
        }
        return totals.map { (id, row) ->
            val refundsMinor = row.refundAmount.coerceAtMost(row.grossRevenue)
            val netRevenue = (row.grossRevenue - refundsMinor).coerceAtLeast(0L)
            val profit = netRevenue - row.estimatedCost
            ServiceProfitRow(
                serviceId = id,
                serviceName = row.name,
                quantitySold = row.soldQty,
                quantityRefunded = row.refundedQty,
                grossRevenueMinor = row.grossRevenue,
                refundsMinor = refundsMinor,
                netRevenueMinor = netRevenue,
                estimatedCostMinor = row.estimatedCost,
                grossProfitMinor = profit,
                marginPct = if (netRevenue > 0L) profit.toDouble() * 100.0 / netRevenue else 0.0
            )
        }.sortedByDescending { it.grossProfitMinor }
    }

    fun buildReport(
        type: VyaparReportType,
        state: PosUiState,
        vyapar: VyaparUiState,
        filteredSales: List<Sale>,
        selectedPartyCustomer: Customer? = null,
        selectedPartySupplier: Supplier? = null,
        isSwahili: Boolean = false
    ): VyaparReportResult {
        val currency = state.activeBusiness?.currency ?: "TZS"
        val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
        val dateFmt = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY"
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val completedSales = filteredSales.filter { it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED") }

        return when (type) {
            VyaparReportType.SERVICE_PROFIT_LOSS -> {
                val rowsData = computeServiceProfitLoss(filteredSales, state.refunds)
                val grossRevenue = rowsData.sumOf { it.grossRevenueMinor }
                val refundsTotal = rowsData.sumOf { it.refundsMinor }
                val netRevenue = rowsData.sumOf { it.netRevenueMinor }
                val estimatedCost = rowsData.sumOf { it.estimatedCostMinor }
                val grossProfit = netRevenue - estimatedCost
                val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
                val rows = rowsData.map { row ->
                    listOf(
                        row.serviceName,
                        row.quantitySold.toString(),
                        row.quantityRefunded.toString(),
                        fmt(row.grossRevenueMinor),
                        fmt(row.refundsMinor),
                        fmt(row.netRevenueMinor),
                        fmt(row.estimatedCostMinor),
                        fmt(row.grossProfitMinor),
                        String.format(Locale.US, "%.1f%%", row.marginPct)
                    )
                }
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${rowsData.size} billable services • estimated direct costs",
                    kpis = listOf(
                        (if (isSwahili) "Mapato halisi" else "Net service revenue") to fmt(netRevenue),
                        (if (isSwahili) "Gharama za makadirio" else "Estimated direct cost") to fmt(estimatedCost),
                        (if (isSwahili) "Faida ghafi" else "Gross service profit") to fmt(grossProfit)
                    ),
                    headers = listOf("Service", "Qty Sold", "Qty Refunded", "Gross Revenue", "Refunds", "Net Revenue", "Est. Cost", "Gross Profit", "Margin"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", rowsData.sumOf { it.quantitySold }.toString(), rowsData.sumOf { it.quantityRefunded }.toString(), fmt(grossRevenue), fmt(refundsTotal), fmt(netRevenue), fmt(estimatedCost), fmt(grossProfit), if (netRevenue > 0L) String.format(Locale.US, "%.1f%%", grossProfit.toDouble() * 100.0 / netRevenue) else "0.0%"),
                    rightAlignedColumns = setOf(1, 2, 3, 4, 5, 6, 7, 8),
                    printableLines = listOf("Net service revenue: ${fmt(netRevenue)} | Estimated cost: ${fmt(estimatedCost)} | Gross profit: ${fmt(grossProfit)}") + rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.SERVICE_PERFORMANCE -> {
                val performance = computeServiceBranchPerformance(filteredSales, state.refunds)
                val branchNames = state.branches.associate { it.id to it.name }
                val rows = performance.map { row ->
                    val dayFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                    val day = dayFormatter.format(Date(row.dayEpoch * 86_400_000L))
                    listOf(
                        branchNames[row.branchId] ?: if (row.branchId == "UNASSIGNED") "Unassigned" else row.branchId,
                        day,
                        row.serviceCount.toString(),
                        row.serviceUnits.toString(),
                        row.refundedUnits.toString(),
                        fmt(row.grossRevenueMinor),
                        fmt(row.refundsMinor),
                        fmt(row.netRevenueMinor),
                        fmt(row.estimatedCostMinor),
                        fmt(row.grossProfitMinor)
                    )
                }
                val revenue = performance.sumOf { it.netRevenueMinor }
                val refundsTotal = performance.sumOf { it.refundsMinor }
                val cost = performance.sumOf { it.estimatedCostMinor }
                val profit = revenue - cost
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${performance.size} branch-day service performance records • day grouped in UTC",
                    kpis = listOf(
                        (if (isSwahili) "Mapato halisi" else "Net service revenue") to fmt(revenue),
                        (if (isSwahili) "Marejesho" else "Service refunds") to fmt(refundsTotal),
                        (if (isSwahili) "Faida ghafi" else "Gross service profit") to fmt(profit)
                    ),
                    headers = listOf("Branch", "Day (UTC)", "Services", "Units Sold", "Units Refunded", "Gross Revenue", "Refunds", "Net Revenue", "Est. Cost", "Gross Profit"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${performance.size} branch-days", performance.sumOf { it.serviceCount }.toString(), performance.sumOf { it.serviceUnits }.toString(), performance.sumOf { it.refundedUnits }.toString(), fmt(performance.sumOf { it.grossRevenueMinor }), fmt(refundsTotal), fmt(revenue), fmt(cost), fmt(profit)),
                    rightAlignedColumns = setOf(2, 3, 4, 5, 6, 7, 8, 9),
                    printableLines = listOf("Net service revenue: ${fmt(revenue)} | Estimated cost: ${fmt(cost)} | Gross profit: ${fmt(profit)}") + rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.DAY_BOOK -> {
                data class DayRow(val ts: Long, val date: String, val type: String, val party: String, val ref: String, val inMinor: Long, val outMinor: Long)
                val entries = mutableListOf<DayRow>()
                completedSales.forEach { s ->
                    entries.add(DayRow(s.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), "Sale", s.customerName.ifBlank { "Walk-in" }, s.receiptNumber, s.totalMinor, 0L))
                }
                vyapar.partyPayments.forEach { pp ->
                    entries.add(DayRow(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), if (pp.direction == "IN") "Payment-In" else "Payment-Out", pp.partyName, pp.receiptNumber, if (pp.direction == "IN") pp.amountMinor else 0L, if (pp.direction == "OUT") pp.amountMinor else 0L))
                }
                vyapar.otherIncomes.forEach { inc ->
                    entries.add(DayRow(inc.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(inc.createdAt, tz, dateFmt), "Other Income", inc.category, inc.title, inc.amountMinor, 0L))
                }
                state.refunds.forEach { r ->
                    entries.add(DayRow(r.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(r.createdAt, tz, dateFmt), "Credit Note", r.reason, r.receiptNumber, 0L, r.amountMinor))
                }
                state.expenses.forEach { e ->
                    entries.add(DayRow(e.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(e.createdAt, tz, dateFmt), "Expense", e.category, e.title, 0L, e.amountMinor))
                }
                state.purchases.filter { it.status == "RECEIVED" }.forEach { po ->
                    entries.add(DayRow(po.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(po.createdAt, tz, dateFmt), "Purchase", po.supplierName, po.poNumber, 0L, po.paidAmountMinor))
                }
                val sorted = entries.sortedByDescending { it.ts }
                val totalIn = sorted.sumOf { it.inMinor }
                val totalOut = sorted.sumOf { it.outMinor }
                val headers = listOf("Date", "Voucher Type", "Particulars", "Ref #", "Money In (CR)", "Money Out (DR)")
                val rows = sorted.map { listOf(it.date, it.type, it.party, it.ref, if (it.inMinor > 0) fmt(it.inMinor) else "-", if (it.outMinor > 0) fmt(it.outMinor) else "-") }
                val totals = listOf("TOTAL (${sorted.size})", "", "", "Net: ${fmt(totalIn - totalOut)}", fmt(totalIn), fmt(totalOut))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${sorted.size} accounting vouchers",
                    kpis = listOf("Total In" to fmt(totalIn), "Total Out" to fmt(totalOut), "Net Cash Flow" to fmt(totalIn - totalOut)),
                    headers = headers,
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5),
                    printableLines = listOf("Total In: ${fmt(totalIn)} | Total Out: ${fmt(totalOut)}") + rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.SALE_SUMMARY -> {
                val totalSales = completedSales.sumOf { it.totalMinor }
                val totalDiscount = completedSales.sumOf { it.discountMinor }
                val totalTax = completedSales.sumOf { it.taxMinor }
                val rows = completedSales.map { s ->
                    listOf(s.receiptNumber, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), s.customerName.ifBlank { "Walk-in" }, s.paymentSummary, fmt(s.discountMinor), fmt(s.taxMinor), fmt(s.totalMinor))
                }
                val totals = listOf("TOTAL", "${completedSales.size} Bills", "", "", fmt(totalDiscount), fmt(totalTax), fmt(totalSales))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${completedSales.size} tax invoices & cash bills",
                    kpis = listOf("Gross Sales" to fmt(totalSales), "VAT" to fmt(totalTax), "Discounts" to fmt(totalDiscount)),
                    headers = listOf("Receipt #", "Date", "Customer", "Method", "Discount", "Tax", "Total"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5, 6),
                    printableLines = listOf("Total Sales: ${fmt(totalSales)} (${completedSales.size} receipts)") + rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.PURCHASE_SUMMARY -> {
                val totalPo = state.purchases.sumOf { it.totalCostMinor }
                val totalPaid = state.purchases.sumOf { it.paidAmountMinor }
                val totalDue = (totalPo - totalPaid).coerceAtLeast(0L)
                val rows = state.purchases.map { po ->
                    listOf(po.poNumber, po.supplierName, po.status, po.invoiceNumber.ifBlank { "-" }, fmt(po.totalCostMinor), fmt(po.paidAmountMinor), fmt((po.totalCostMinor - po.paidAmountMinor).coerceAtLeast(0L)))
                }
                val totals = listOf("TOTAL", "${state.purchases.size} Orders", "", "", fmt(totalPo), fmt(totalPaid), fmt(totalDue))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${state.purchases.size} purchase bills / POs",
                    kpis = listOf("Total Purchases" to fmt(totalPo), "Paid" to fmt(totalPaid), "Balance Payable" to fmt(totalDue)),
                    headers = listOf("PO #", "Supplier", "Status", "Bill #", "Total Cost", "Paid", "Due"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5, 6),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.RETURNS_CREDIT_DEBIT_NOTES -> {
                val creditTotal = state.refunds.sumOf { it.amountMinor }
                val debitTotal = vyapar.purchaseReturns.sumOf { it.totalAmountMinor }
                val rows = state.refunds.map { r ->
                    listOf(MoneyFormatter.formatTimestamp(r.createdAt, tz, dateFmt), "Credit Note (Sale Return)", r.receiptNumber, r.reason, fmt(r.amountMinor), "-")
                } + vyapar.purchaseReturns.map { pr ->
                    listOf(MoneyFormatter.formatTimestamp(pr.createdAt, tz, dateFmt), "Debit Note (Purchase Return)", pr.returnNumber, "${pr.supplierName}: ${pr.reason}", "-", fmt(pr.totalAmountMinor))
                }
                val totals = listOf("TOTAL", "${rows.size} Notes", "", "Net: ${fmt(creditTotal - debitTotal)}", fmt(creditTotal), fmt(debitTotal))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${state.refunds.size} Credit Notes • ${vyapar.purchaseReturns.size} Debit Notes",
                    kpis = listOf("Credit Notes (Sales)" to fmt(creditTotal), "Debit Notes (Purchases)" to fmt(debitTotal)),
                    headers = listOf("Date", "Note Type", "Doc #", "Party / Reason", "Credit Note", "Debit Note"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.PARTY_SUMMARY -> {
                val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
                val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }
                val volTotal = state.customers.sumOf { it.totalSpentMinor } + state.suppliers.sumOf { it.totalPurchasedMinor }
                val rows = state.customers.map { c ->
                    listOf("Customer", c.name, c.phone, fmt(c.totalSpentMinor), fmt(c.outstandingBalanceMinor), "Receivable (DR)")
                } + state.suppliers.map { s ->
                    listOf("Supplier", s.name, s.phone, fmt(s.totalPurchasedMinor), fmt(s.outstandingBalanceMinor), "Payable (CR)")
                }
                val totals = listOf("TOTAL", "${rows.size} Parties", "", fmt(volTotal), fmt(arTotal - apTotal), if (arTotal >= apTotal) "Net AR" else "Net AP")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${state.customers.size} customers, ${state.suppliers.size} suppliers",
                    kpis = listOf("To Receive (AR)" to fmt(arTotal), "To Pay (AP)" to fmt(apTotal), "Net Position" to fmt(arTotal - apTotal)),
                    headers = listOf("Side", "Party Name", "Phone", "Total Volume", "Closing Balance", "Nature"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(3, 4),
                    printableLines = listOf("Receivable: ${fmt(arTotal)} | Payable: ${fmt(apTotal)}") + rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.PARTY_STATEMENT -> {
                val cust = selectedPartyCustomer ?: state.customers.firstOrNull()
                val sup = if (selectedPartyCustomer == null) selectedPartySupplier else null
                data class StmtLine(val ts: Long, val date: String, val ref: String, val desc: String, val drMinor: Long, val crMinor: Long)
                val lines = mutableListOf<StmtLine>()
                var closingMinor = 0L
                val partyTitle: String
                when {
                    cust != null -> {
                        state.sales.filter { it.customerId == cust.id && it.status != "CANCELLED" && it.status != "QUOTATION" }.forEach { s ->
                            lines.add(StmtLine(s.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), s.receiptNumber, "Sale Invoice (${s.paymentSummary})", s.totalMinor, if (s.paymentSummary.contains("CREDIT", true)) 0L else s.paidMinor.coerceAtMost(s.totalMinor)))
                        }
                        vyapar.partyPayments.filter { it.partyId == cust.id && it.direction == "IN" }.forEach { pp ->
                            lines.add(StmtLine(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), pp.receiptNumber, "Payment-In (${pp.method})", 0L, pp.amountMinor))
                        }
                        closingMinor = cust.outstandingBalanceMinor
                        partyTitle = "${cust.name} (AR Account)"
                    }
                    sup != null -> {
                        state.purchases.filter { it.supplierId == sup.id }.forEach { po ->
                            lines.add(StmtLine(po.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(po.createdAt, tz, dateFmt), po.poNumber, "Purchase ${po.status}", po.paidAmountMinor, po.totalCostMinor))
                        }
                        vyapar.partyPayments.filter { it.partyId == sup.id && it.direction == "OUT" }.forEach { pp ->
                            lines.add(StmtLine(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), pp.receiptNumber, "Payment-Out (${pp.method})", pp.amountMinor, 0L))
                        }
                        closingMinor = sup.outstandingBalanceMinor
                        partyTitle = "${sup.name} (AP Account)"
                    }
                    else -> partyTitle = "No parties available"
                }
                val sortedAsc = lines.sortedBy { it.ts }
                var running = 0L
                var totalDr = 0L
                var totalCr = 0L
                val rows = sortedAsc.map { l ->
                    totalDr += l.drMinor
                    totalCr += l.crMinor
                    running += (l.drMinor - l.crMinor)
                    listOf(l.date, l.ref, l.desc, if (l.drMinor > 0L) fmt(l.drMinor) else "-", if (l.crMinor > 0L) fmt(l.crMinor) else "-", fmt(running))
                }
                val totals = listOf("CLOSING", "${rows.size} entries", partyTitle, fmt(totalDr), fmt(totalCr), fmt(closingMinor))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "$partyTitle | Ledger Outstanding: ${fmt(closingMinor)}",
                    kpis = listOf("Vouchers" to "${rows.size}", "Total Debit" to fmt(totalDr), "Total Credit" to fmt(totalCr), "Closing Balance" to fmt(closingMinor)),
                    headers = listOf("Date", "Voucher #", "Particulars", "Debit (DR)", "Credit (CR)", "Running Balance"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(3, 4, 5),
                    printableLines = listOf("$partyTitle | Closing: ${fmt(closingMinor)}") + rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.AGEING_REPORT -> {
                val rows = mutableListOf<List<String>>()
                var t30 = 0L; var t60 = 0L; var t90 = 0L; var t90p = 0L; var grand = 0L
                state.customers.filter { it.outstandingBalanceMinor > 0L }.forEach { c ->
                    val b = computeCustomerAgeing(c, state.sales)
                    t30 += b.days0To30Minor; t60 += b.days31To60Minor; t90 += b.days61To90Minor; t90p += b.days90PlusMinor; grand += c.outstandingBalanceMinor
                    rows.add(listOf("Customer (AR)", c.name, fmt(b.days0To30Minor), fmt(b.days31To60Minor), fmt(b.days61To90Minor), fmt(b.days90PlusMinor), fmt(c.outstandingBalanceMinor)))
                }
                state.suppliers.filter { it.outstandingBalanceMinor > 0L }.forEach { s ->
                    val b = computeSupplierAgeing(s, state.purchases)
                    rows.add(listOf("Supplier (AP)", s.name, fmt(b.days0To30Minor), fmt(b.days31To60Minor), fmt(b.days61To90Minor), fmt(b.days90PlusMinor), fmt(s.outstandingBalanceMinor)))
                }
                val totals = listOf("TOTAL AR", "${rows.size} Parties", fmt(t30), fmt(t60), fmt(t90), fmt(t90p), fmt(grand))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "30/60/90+ day overdue ageing schedule",
                    kpis = listOf("AR 0-30d" to fmt(t30), "AR 31-60d" to fmt(t60), "AR 61+d" to fmt(t90 + t90p)),
                    headers = listOf("Side", "Party", "0-30d", "31-60d", "61-90d", "90+d", "Total"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(2, 3, 4, 5, 6),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.PARTY_WISE_PL -> {
                val byCustomer = completedSales.groupBy { it.customerName.ifBlank { "Walk-in Customer" } }
                var sumRev = 0L; var sumCogs = 0L; var sumProfit = 0L
                val rows = byCustomer.entries.map { (name, list) ->
                    val rev = list.sumOf { it.totalMinor - it.refundedMinor }
                    val cogs = list.sumOf { it.costOfGoodsMinor }
                    val profit = rev - cogs
                    val margin = if (rev > 0L) (profit * 100.0 / rev) else 0.0
                    sumRev += rev; sumCogs += cogs; sumProfit += profit
                    listOf(name, "${list.size}", fmt(rev), fmt(cogs), fmt(profit), String.format(Locale.US, "%.1f%%", margin))
                }.sortedByDescending { it[4].length }
                val totalMargin = if (sumRev > 0L) (sumProfit * 100.0 / sumRev) else 0.0
                val totals = listOf("TOTAL", "${completedSales.size}", fmt(sumRev), fmt(sumCogs), fmt(sumProfit), String.format(Locale.US, "%.1f%%", totalMargin))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Customer-level revenue & margin contribution",
                    kpis = listOf("Party Revenue" to fmt(sumRev), "COGS" to fmt(sumCogs), "Gross Profit" to fmt(sumProfit)),
                    headers = listOf("Customer", "Bills", "Net Revenue", "COGS", "Gross Profit", "Margin %"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(1, 2, 3, 4, 5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.VAT_TAX_SUMMARY -> {
                val byRate = mutableMapOf<Long, Pair<Long, Long>>()
                completedSales.forEach { s ->
                    s.items.forEach { m ->
                        val rate = (m["taxRateBps"] as? Number)?.toLong() ?: (state.activeBusiness?.taxRateBps ?: 1800L)
                        val net = (m["netLineMinor"] as? Number)?.toLong() ?: 0L
                        val tax = if (rate > 0L) (net * rate) / 10000L else 0L
                        val cur = byRate[rate] ?: (0L to 0L)
                        byRate[rate] = (cur.first + net) to (cur.second + tax)
                    }
                }
                val totalOutputTax = completedSales.sumOf { it.taxMinor }
                val totalTaxable = completedSales.sumOf { it.totalMinor - it.taxMinor }
                val rows = byRate.entries.sortedBy { it.key }.map { (bps, pair) ->
                    listOf("${bps / 100.0}%", fmt(pair.first), fmt(pair.second), fmt(pair.first + pair.second))
                }
                val totals = listOf("TOTAL", fmt(totalTaxable), fmt(totalOutputTax), fmt(totalTaxable + totalOutputTax))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Output VAT breakdown by tax rate slab",
                    kpis = listOf("Output VAT" to fmt(totalOutputTax), "Taxable Value" to fmt(totalTaxable)),
                    headers = listOf("Tax Rate", "Taxable Sales", "VAT Amount", "Gross Value"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(1, 2, 3),
                    printableLines = listOf("Total Output VAT: ${fmt(totalOutputTax)}") + rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.TAX_INPUT_OUTPUT_REGISTER -> {
                val rateBps = state.activeBusiness?.taxRateBps ?: 1800L
                val outputTax = completedSales.sumOf { it.taxMinor }
                val outputTaxable = completedSales.sumOf { it.totalMinor - it.taxMinor }
                val receivedPurchases = state.purchases.filter { it.status == "RECEIVED" }
                val inputBase = receivedPurchases.sumOf { it.totalCostMinor }
                val estInputTax = if (rateBps > 0L) (inputBase * rateBps) / (10000L + rateBps) else 0L
                val netTaxPayable = outputTax - estInputTax
                val rows = listOf(
                    listOf("Output Tax (Sales Invoices)", "${completedSales.size} Bills", fmt(outputTaxable), fmt(outputTax), "Payable (CR)"),
                    listOf("Est. Input Tax Credit (Purchases)", "${receivedPurchases.size} POs", fmt(inputBase - estInputTax), fmt(estInputTax), "Input Credit (DR)"),
                    listOf("Credit Note Adjustments", "${state.refunds.size} Refunds", "-", fmt(state.refunds.sumOf { it.amountMinor * rateBps / (10000L + rateBps) }), "Adjustment")
                )
                val totals = listOf("NET VAT LIABILITY", "", fmt(outputTaxable), fmt(netTaxPayable), if (netTaxPayable >= 0) "Net Payable" else "Tax Credit")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "GST / VAT Return preparation summary",
                    kpis = listOf("Output VAT" to fmt(outputTax), "Input Credit" to fmt(estInputTax), "Net Payable" to fmt(netTaxPayable)),
                    headers = listOf("Tax Component", "Vouchers", "Taxable Base", "Tax Amount", "Nature"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(2, 3),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.ITEM_PROFIT_LOSS -> {
                data class ItemAgg(var name: String, var qty: Long = 0L, var rev: Long = 0L, var cogs: Long = 0L)
                val map = mutableMapOf<String, ItemAgg>()
                completedSales.forEach { s ->
                    s.items.forEach { m ->
                        val pid = m["productId"] as? String ?: (m["name"] as? String ?: "item")
                        val name = m["name"] as? String ?: "Item"
                        val qty = (m["qty"] as? Number)?.toLong() ?: 1L
                        val net = (m["netLineMinor"] as? Number)?.toLong() ?: 0L
                        val unitCost = (m["unitCostMinor"] as? Number)?.toLong() ?: (state.products.firstOrNull { it.id == pid }?.purchasePriceMinor ?: 0L)
                        val cur = map.getOrPut(pid) { ItemAgg(name) }
                        cur.qty += qty
                        cur.rev += net
                        cur.cogs += unitCost * qty
                    }
                }
                val sorted = map.values.sortedByDescending { it.rev - it.cogs }
                val rows = sorted.map { a ->
                    val profit = a.rev - a.cogs
                    val margin = if (a.rev > 0L) (profit * 100.0 / a.rev) else 0.0
                    listOf(a.name, "${a.qty}", fmt(a.rev), fmt(a.cogs), fmt(profit), String.format(Locale.US, "%.1f%%", margin))
                }
                val totalQty = sorted.sumOf { it.qty }
                val totalRev = sorted.sumOf { it.rev }
                val totalCogs = sorted.sumOf { it.cogs }
                val totalProfit = totalRev - totalCogs
                val totalMargin = if (totalRev > 0L) (totalProfit * 100.0 / totalRev) else 0.0
                val totals = listOf("TOTAL", "$totalQty", fmt(totalRev), fmt(totalCogs), fmt(totalProfit), String.format(Locale.US, "%.1f%%", totalMargin))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${sorted.size} sold SKUs analyzed",
                    kpis = listOf("Item Revenue" to fmt(totalRev), "Est. COGS" to fmt(totalCogs), "Gross Margin" to fmt(totalProfit)),
                    headers = listOf("Product", "Qty", "Revenue", "COGS", "Profit", "Margin %"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(1, 2, 3, 4, 5),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.STOCK_VALUATION -> {
                val totalUnits = state.products.sumOf { it.stockQty }
                val totalCostVal = state.products.sumOf { it.stockQty * it.purchasePriceMinor }
                val totalRetailVal = state.products.sumOf { it.stockQty * it.sellingPriceMinor }
                val rows = state.products.map { p ->
                    val cv = p.stockQty * p.purchasePriceMinor
                    val rv = p.stockQty * p.sellingPriceMinor
                    listOf(p.name, p.sku, "${p.stockQty} ${p.unit}", fmt(p.purchasePriceMinor), fmt(cv), fmt(rv))
                }
                val totals = listOf("TOTAL", "${state.products.size} SKUs", "$totalUnits Units", "", fmt(totalCostVal), fmt(totalRetailVal))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${state.products.size} active SKUs",
                    kpis = listOf("Units" to "$totalUnits", "Cost Value" to fmt(totalCostVal), "Retail Value" to fmt(totalRetailVal)),
                    headers = listOf("Product", "SKU", "Stock", "Buy Price", "Cost Value", "Retail Value"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(2, 3, 4, 5),
                    printableLines = listOf("Cost Valuation: ${fmt(totalCostVal)} | Retail Value: ${fmt(totalRetailVal)}") + rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.ITEM_STOCK_LEDGER -> {
                val moves = state.stockMovements.sortedByDescending { it.createdAt?.seconds ?: 0L }
                var totalIn = 0L; var totalOut = 0L
                val rows = moves.map { m ->
                    val qIn = if (m.quantityDelta > 0L) m.quantityDelta else 0L
                    val qOut = if (m.quantityDelta < 0L) -m.quantityDelta else 0L
                    totalIn += qIn; totalOut += qOut
                    listOf(
                        MoneyFormatter.formatTimestamp(m.createdAt, tz, dateFmt),
                        m.productName.ifBlank { m.productId },
                        m.type,
                        if (qIn > 0L) "+$qIn" else "-",
                        if (qOut > 0L) "-$qOut" else "-",
                        "${m.newQty}",
                        m.reason.ifBlank { m.referenceId }
                    )
                }
                val totals = listOf("TOTAL", "${rows.size} Moves", "", "+$totalIn", "-$totalOut", "", "")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Stock audit trail across sales, GRN, counts & returns",
                    kpis = listOf("Movements" to "${rows.size}", "Total Stock In" to "+$totalIn", "Total Stock Out" to "-$totalOut"),
                    headers = listOf("Date", "Product", "Voucher Type", "In (+)", "Out (-)", "Closing Qty", "Ref / Reason"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(3, 4, 5),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.LOW_STOCK -> {
                val low = state.products.filter { it.stockQty <= it.minStockLevel }.sortedBy { it.stockQty }
                val rows = low.map { p ->
                    val status = if (p.stockQty <= 0L) "OUT OF STOCK" else "LOW"
                    val estReorder = ((p.minStockLevel * 2 - p.stockQty).coerceAtLeast(1L)) * p.purchasePriceMinor
                    listOf(p.name, p.sku, "${p.stockQty}", "${p.minStockLevel}", status, fmt(estReorder))
                }
                val totalReorderCost = low.sumOf { ((it.minStockLevel * 2 - it.stockQty).coerceAtLeast(1L)) * it.purchasePriceMinor }
                val totals = listOf("TOTAL", "${low.size} SKUs", "", "", "", fmt(totalReorderCost))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${low.size} items need replenishment",
                    kpis = listOf("Out of Stock" to "${low.count { it.stockQty <= 0L }}", "Low Stock" to "${low.count { it.stockQty in 1..it.minStockLevel }}", "Est. Reorder" to fmt(totalReorderCost)),
                    headers = listOf("Product", "SKU", "On Hand", "Min Level", "Status", "Est. Reorder Cost"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(2, 3, 5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.BATCH_EXPIRY -> {
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val batched = state.products.filter { it.batchNumber.isNotBlank() || it.expiryDateIso.isNotBlank() }
                    .sortedBy { it.expiryDateIso.ifBlank { "9999-12-31" } }
                val expiredCount = batched.count { it.expiryDateIso.isNotBlank() && it.expiryDateIso <= todayStr }
                val rows = batched.map { p ->
                    val status = when {
                        p.isQuarantined -> "QUARANTINED"
                        p.expiryDateIso.isNotBlank() && p.expiryDateIso <= todayStr -> "EXPIRED"
                        else -> "VALID"
                    }
                    listOf(p.name, p.batchNumber.ifBlank { "-" }, p.expiryDateIso.ifBlank { "-" }, "${p.stockQty}", "${p.expiredQty}", status)
                }
                val totals = listOf("TOTAL", "${batched.size} Batches", "", "${batched.sumOf { it.stockQty }}", "${batched.sumOf { it.expiredQty }}", "$expiredCount Expired")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${batched.size} tracked batch/expiry SKUs",
                    kpis = listOf("Tracked SKUs" to "${batched.size}", "Expired" to "$expiredCount"),
                    headers = listOf("Product", "Batch #", "Expiry", "Good Qty", "Expired Qty", "Status"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(3, 4),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.EXPENSE_CATEGORY -> {
                val grouped = state.expenses.groupBy { it.category.ifBlank { "Operations" } }
                val totalExp = state.expenses.sumOf { it.amountMinor }
                val rows = grouped.entries.sortedByDescending { e -> e.value.sumOf { it.amountMinor } }.map { (cat, list) ->
                    val sum = list.sumOf { it.amountMinor }
                    val pct = if (totalExp > 0L) (sum * 100.0 / totalExp) else 0.0
                    listOf(cat, "${list.size}", fmt(sum), String.format(Locale.US, "%.1f%%", pct))
                }
                val totals = listOf("TOTAL", "${state.expenses.size}", fmt(totalExp), if (totalExp > 0) "100.0%" else "0.0%")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${state.expenses.size} expense vouchers",
                    kpis = listOf("Total Expenses" to fmt(totalExp), "Categories" to "${grouped.size}"),
                    headers = listOf("Category", "Vouchers", "Amount", "Share %"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(1, 2, 3),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.CASH_BANK_FLOW -> {
                val totalBankBal = vyapar.bankAccounts.sumOf { it.balanceMinor }
                val pendingChequesIn = vyapar.chequeEntries.filter { it.status == "PENDING" && it.direction == "RECEIVED" }.sumOf { it.amountMinor }
                val pendingChequesOut = vyapar.chequeEntries.filter { it.status == "PENDING" && it.direction == "ISSUED" }.sumOf { it.amountMinor }
                val openDrawer = state.openCashSession?.expectedClosingMinor ?: 0L
                val rows = vyapar.bankAccounts.map { b ->
                    listOf("Bank Account", "${b.bankName} (${b.accountNumber})", b.accountName, fmt(b.balanceMinor))
                } + vyapar.chequeEntries.map { c ->
                    listOf("Cheque (${c.direction})", "#${c.chequeNumber} - ${c.partyName}", c.status, fmt(c.amountMinor))
                }
                val totals = listOf("LIQUIDITY", "${rows.size} Instruments", "Net Liquid", fmt(totalBankBal + openDrawer + pendingChequesIn - pendingChequesOut))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Banks, Cash Drawer & Cheque Clearing",
                    kpis = listOf("Bank Total" to fmt(totalBankBal), "Open Drawer" to fmt(openDrawer), "Pending Cheques In" to fmt(pendingChequesIn), "Pending Out" to fmt(pendingChequesOut)),
                    headers = listOf("Instrument", "Account / Party", "Status", "Amount"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(3),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.BILL_WISE_PROFIT -> {
                var sumNet = 0L; var sumCogs = 0L; var sumProfit = 0L
                val rows = completedSales.map { s ->
                    val netSale = (s.totalMinor - s.refundedMinor).coerceAtLeast(0L)
                    val profit = netSale - s.costOfGoodsMinor
                    val margin = if (netSale > 0L) (profit * 100.0 / netSale) else 0.0
                    sumNet += netSale; sumCogs += s.costOfGoodsMinor; sumProfit += profit
                    listOf(
                        s.receiptNumber,
                        MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt),
                        s.customerName.ifBlank { "Walk-in" },
                        fmt(netSale),
                        fmt(s.costOfGoodsMinor),
                        fmt(profit),
                        String.format(Locale.US, "%.1f%%", margin)
                    )
                }
                val avgMargin = if (sumNet > 0L) (sumProfit * 100.0 / sumNet) else 0.0
                val totals = listOf("TOTAL", "${completedSales.size} Bills", "", fmt(sumNet), fmt(sumCogs), fmt(sumProfit), String.format(Locale.US, "%.1f%%", avgMargin))
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Invoice-by-invoice revenue, COGS & profit margin",
                    kpis = listOf("Net Sales" to fmt(sumNet), "Total COGS" to fmt(sumCogs), "Bill-wise Profit" to fmt(sumProfit)),
                    headers = listOf("Invoice #", "Date", "Customer", "Net Sale", "COGS", "Profit", "Margin %"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(3, 4, 5, 6),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.DISCOUNT_SUMMARY -> {
                val discounted = completedSales.filter { it.discountMinor > 0L }
                val totalDisc = discounted.sumOf { it.discountMinor }
                val totalGross = discounted.sumOf { it.subtotalMinor }
                val rows = discounted.map { s ->
                    val pct = if (s.subtotalMinor > 0L) (s.discountMinor * 100.0 / s.subtotalMinor) else 0.0
                    listOf(
                        s.receiptNumber,
                        MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt),
                        s.customerName.ifBlank { "Walk-in" },
                        s.cashierName.ifBlank { "Staff" },
                        fmt(s.subtotalMinor),
                        fmt(s.discountMinor),
                        String.format(Locale.US, "%.1f%%", pct)
                    )
                }
                val totals = listOf("TOTAL", "${discounted.size} Discounted", "", "", fmt(totalGross), fmt(totalDisc), if (totalGross > 0L) String.format(Locale.US, "%.1f%%", totalDisc * 100.0 / totalGross) else "0.0%")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Discounts granted per invoice & cashier oversight",
                    kpis = listOf("Discounted Bills" to "${discounted.size}", "Total Discount Given" to fmt(totalDisc)),
                    headers = listOf("Invoice #", "Date", "Customer", "Cashier", "Gross Bill", "Discount", "Rate %"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5, 6),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.BALANCE_SHEET -> {
                val cashInDrawer = state.openCashSession?.expectedClosingMinor ?: 0L
                val bankBal = vyapar.bankAccounts.sumOf { it.balanceMinor }
                val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
                val inventoryVal = state.products.sumOf { it.stockQty * it.purchasePriceMinor }
                val totalAssets = cashInDrawer + bankBal + arTotal + inventoryVal

                val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }
                val taxPayable = completedSales.sumOf { it.taxMinor }
                val loansOutstanding = vyapar.loanAccounts.sumOf { it.outstandingMinor }
                val totalLiabilities = apTotal + taxPayable + loansOutstanding
                val ownerEquity = totalAssets - totalLiabilities

                val rows = listOf(
                    listOf("ASSET", "Cash-in-Hand / Open Drawer", fmt(cashInDrawer)),
                    listOf("ASSET", "Bank Accounts Balance (${vyapar.bankAccounts.size})", fmt(bankBal)),
                    listOf("ASSET", "Accounts Receivable (Customers Due)", fmt(arTotal)),
                    listOf("ASSET", "Closing Inventory (At Cost)", fmt(inventoryVal)),
                    listOf("LIABILITY", "Accounts Payable (Suppliers Due)", fmt(apTotal)),
                    listOf("LIABILITY", "Output VAT / Tax Obligations", fmt(taxPayable)),
                    listOf("LIABILITY", "Loans Outstanding (${vyapar.loanAccounts.size})", fmt(loansOutstanding)),
                    listOf("EQUITY", "Net Owner Capital & Retained Earnings", fmt(ownerEquity))
                )
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Assets, Liabilities & Capital Equity snapshot",
                    kpis = listOf("Total Assets" to fmt(totalAssets), "Total Liabilities" to fmt(totalLiabilities), "Net Worth / Equity" to fmt(ownerEquity)),
                    headers = listOf("Section", "Schedule Line Item", "Balance"),
                    rows = rows,
                    totalsRow = listOf("BALANCED", "Total Assets vs Liab + Equity", "${fmt(totalAssets)} = ${fmt(totalLiabilities + ownerEquity)}"),
                    rightAlignedColumns = setOf(2),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.CASH_FLOW -> {
                val cashSalesIn = completedSales.filter { !it.paymentSummary.contains("CREDIT", true) }.sumOf { it.paidMinor.coerceAtMost(it.totalMinor) }
                val partyPayIn = vyapar.partyPayments.filter { it.direction == "IN" }.sumOf { it.amountMinor }
                val otherIncIn = vyapar.otherIncomes.sumOf { it.amountMinor }
                val totalInflow = cashSalesIn + partyPayIn + otherIncIn

                val purchasesOut = state.purchases.sumOf { it.paidAmountMinor }
                val partyPayOut = vyapar.partyPayments.filter { it.direction == "OUT" }.sumOf { it.amountMinor }
                val expensesOut = state.expenses.sumOf { it.amountMinor }
                val refundsOut = state.refunds.sumOf { it.amountMinor }
                val totalOutflow = purchasesOut + partyPayOut + expensesOut + refundsOut
                val netFlow = totalInflow - totalOutflow

                val rows = listOf(
                    listOf("INFLOW (+)", "Cash & Mobile Money Sales", fmt(cashSalesIn)),
                    listOf("INFLOW (+)", "Payment-In Collections (Customers)", fmt(partyPayIn)),
                    listOf("INFLOW (+)", "Other Non-Sales Income", fmt(otherIncIn)),
                    listOf("OUTFLOW (-)", "Purchases Paid to Suppliers", fmt(purchasesOut)),
                    listOf("OUTFLOW (-)", "Payment-Out (Supplier Settlements)", fmt(partyPayOut)),
                    listOf("OUTFLOW (-)", "Operating Expenses", fmt(expensesOut)),
                    listOf("OUTFLOW (-)", "Refunds & Credit Notes Paid", fmt(refundsOut))
                )
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Operating cash inflows & outflows reconciliation",
                    kpis = listOf("Cash Inflow" to fmt(totalInflow), "Cash Outflow" to fmt(totalOutflow), "Net Cash Flow" to fmt(netFlow)),
                    headers = listOf("Direction", "Operating Activity", "Amount"),
                    rows = rows,
                    totalsRow = listOf("NET FLOW", if (netFlow >= 0) "Net Cash Surplus" else "Net Cash Deficit", fmt(netFlow)),
                    rightAlignedColumns = setOf(2),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            VyaparReportType.LOAN_EMI_REPORT -> {
                val totalPrin = vyapar.loanAccounts.sumOf { it.principalMinor }
                val totalOut = vyapar.loanAccounts.sumOf { it.outstandingMinor }
                val totalEmi = vyapar.loanAccounts.filter { it.status == "ACTIVE" }.sumOf { it.emiMinor }
                val rows = vyapar.loanAccounts.map { l ->
                    listOf(
                        l.accountName,
                        l.lenderName,
                        "${String.format(Locale.US, "%.2f", l.interestRateBps / 100.0)}%",
                        fmt(l.principalMinor),
                        fmt(l.emiMinor),
                        fmt(l.outstandingMinor),
                        l.status
                    )
                }
                val totals = listOf("TOTAL", "${vyapar.loanAccounts.size} Loans", "", fmt(totalPrin), fmt(totalEmi), fmt(totalOut), "${vyapar.loanAccounts.count { it.status == "ACTIVE" }} Active")
                VyaparReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Business loan accounts, rates & monthly EMI obligations",
                    kpis = listOf("Total Principal" to fmt(totalPrin), "Outstanding" to fmt(totalOut), "Monthly EMI" to fmt(totalEmi)),
                    headers = listOf("Loan Account", "Lender", "Rate p.a.", "Principal", "EMI", "Outstanding", "Status"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(2, 3, 4, 5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }
        }
    }

    /**
     * Builds a formatted Running General Ledger or Account-Filtered Ledger table
     * (`Date | Voucher # | Account | Particulars | Debit (DR) | Credit (CR) | Running Balance`).
     */
    fun buildGeneralLedgerTable(
        journalEntries: List<JournalEntry>,
        selectedAccountCode: String?,
        currency: String,
        timezone: String,
        dateFormat: String
    ): LedgerTableData {
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val sortedAsc = journalEntries.sortedBy { it.createdAt?.seconds ?: 0L }
        var runningBalance = 0L
        var sumDr = 0L
        var sumCr = 0L
        val rows = mutableListOf<List<String>>()

        sortedAsc.forEach { jrn ->
            val dateStr = MoneyFormatter.formatTimestamp(jrn.createdAt, timezone, dateFormat)
            val voucher = "${jrn.entryNumber} (${jrn.sourceType})"
            jrn.lines.forEach { line ->
                val code = line["accountCode"] as? String ?: ""
                val name = line["accountName"] as? String ?: ""
                if (selectedAccountCode == null || selectedAccountCode == "ALL" || code == selectedAccountCode) {
                    val dr = (line["debitMinor"] as? Number)?.toLong() ?: 0L
                    val cr = (line["creditMinor"] as? Number)?.toLong() ?: 0L
                    sumDr += dr
                    sumCr += cr
                    runningBalance += (dr - cr)
                    rows.add(
                        listOf(
                            dateStr,
                            voucher,
                            "$code $name".trim(),
                            jrn.description,
                            if (dr > 0L) fmt(dr) else "-",
                            if (cr > 0L) fmt(cr) else "-",
                            fmt(runningBalance)
                        )
                    )
                }
            }
        }

        val acctTitle = if (selectedAccountCode.isNullOrBlank() || selectedAccountCode == "ALL") {
            "General Journal & Ledger (All Accounts)"
        } else {
            "Account Ledger — $selectedAccountCode"
        }

        return LedgerTableData(
            title = acctTitle,
            subtitle = "${rows.size} double-entry postings | Currency: $currency",
            kpis = listOf(
                "Total Debit (DR)" to fmt(sumDr),
                "Total Credit (CR)" to fmt(sumCr),
                "Net Balance" to fmt(runningBalance),
                "Posting Count" to "${rows.size}"
            ),
            headers = listOf("Date", "Voucher #", "Account", "Particulars", "Debit (DR)", "Credit (CR)", "Balance"),
            rows = rows,
            totalsRow = listOf("CLOSING", "", "${rows.size} Postings", "DR - CR Net", fmt(sumDr), fmt(sumCr), fmt(runningBalance)),
            rightAlignedColumns = setOf(4, 5, 6)
        )
    }

    fun buildTrialBalanceTable(state: PosUiState, currency: String): LedgerTableData {
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val totalDr = state.trialBalance.sumOf { it.debitTotalMinor }
        val totalCr = state.trialBalance.sumOf { it.creditTotalMinor }
        val rows = state.trialBalance.map { r ->
            listOf(
                r.accountCode,
                r.accountName,
                r.accountType,
                fmt(r.debitTotalMinor),
                fmt(r.creditTotalMinor),
                fmt(r.netBalanceMinor)
            )
        }
        return LedgerTableData(
            title = "Trial Balance",
            subtitle = "${state.trialBalance.size} Chart of Accounts | Currency: $currency",
            kpis = listOf(
                "Total Debit" to fmt(totalDr),
                "Total Credit" to fmt(totalCr),
                "Status" to if (totalDr == totalCr) "BALANCED" else "UNBALANCED"
            ),
            headers = listOf("Code", "Account Name", "Type", "Debit (DR)", "Credit (CR)", "Net Balance"),
            rows = rows,
            totalsRow = listOf("TOTAL", "${state.trialBalance.size} Accounts", if (totalDr == totalCr) "BALANCED" else "UNBALANCED", fmt(totalDr), fmt(totalCr), fmt(totalDr - totalCr)),
            rightAlignedColumns = setOf(3, 4, 5)
        )
    }

    fun buildProfitAndLossStatementTable(
        state: PosUiState,
        vyaparState: VyaparUiState,
        currency: String
    ): LedgerTableData {
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val totalRev = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.totalMinor }
        val totalRefunded = state.sales.sumOf { it.refundedMinor }
        val totalTax = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.taxMinor }
        val totalCogs = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.costOfGoodsMinor }
        val grossProfit = PosCalculator.grossProfit(totalRev, totalCogs, totalRefunded)
        val otherIncomeMinor = vyaparState.otherIncomes.sumOf { it.amountMinor }
        val expenseTotal = state.dashboard.totalExpensesMinor
        val netProfit = PosCalculator.netProfit(grossProfit + otherIncomeMinor, expenseTotal)
        val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
        val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }
        val bankTotal = vyaparState.bankAccounts.sumOf { it.balanceMinor }

        val rows = listOf(
            listOf("4000", "Gross Sales Revenue", "Income", "-", fmt(totalRev)),
            listOf("4050", "Less: Sales Returns & Credit Notes", "Contra-Income", fmt(totalRefunded), "-"),
            listOf("5000", "Less: Cost of Goods Sold (COGS)", "Direct Cost", fmt(totalCogs), "-"),
            listOf("—", "Gross Profit", "Subtotal", "", fmt(grossProfit)),
            listOf("4200", "Add: Other Non-Sales Income", "Income", "-", fmt(otherIncomeMinor)),
            listOf("6000", "Less: Operating Expenses", "Expense", fmt(expenseTotal), "-"),
            listOf("2200", "Output VAT / Tax Collected", "Tax Liability", "-", fmt(totalTax)),
            listOf("1200", "Accounts Receivable (AR)", "Asset", fmt(arTotal), "-"),
            listOf("2010", "Accounts Payable (AP)", "Liability", "-", fmt(apTotal)),
            listOf("1020", "Total Bank Balances", "Asset", fmt(bankTotal), "-")
        )
        return LedgerTableData(
            title = "Profit & Loss and Position Statement",
            subtitle = "Double-entry summary with Tax, AR/AP & Bank position ($currency)",
            kpis = listOf(
                "Gross Profit" to fmt(grossProfit),
                "Net Profit" to fmt(netProfit),
                "Expenses" to fmt(expenseTotal),
                "Bank + AR - AP" to fmt(bankTotal + arTotal - apTotal)
            ),
            headers = listOf("Code", "Particulars", "Classification", "Debit / Outflow", "Credit / Inflow"),
            rows = rows,
            totalsRow = listOf("NET P&L", "Net Profit / (Loss)", if (netProfit >= 0) "PROFIT" else "LOSS", fmt(expenseTotal + totalCogs + totalRefunded), fmt(netProfit)),
            rightAlignedColumns = setOf(3, 4)
        )
    }
}

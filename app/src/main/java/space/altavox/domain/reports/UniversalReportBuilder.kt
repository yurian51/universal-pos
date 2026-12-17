package space.altavox.domain.reports

import space.altavox.domain.finance.ExpenseCategoryCatalog
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.finance.BusinessRatioEngine
import space.altavox.domain.finance.CreditControlEngine
import space.altavox.domain.finance.CreditStatus
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.OpenBill
import space.altavox.domain.finance.PurchaseCostCalculator
import space.altavox.domain.finance.RatioInputs
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import space.altavox.ui.PosUiState
import space.altavox.ui.BusinessSuiteUiState
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

enum class BusinessReportType(
    val titleEn: String,
    val titleSw: String,
    val categoryEn: String
) {
    DAY_BOOK("Day Book", "Kitabu cha Siku", "Transaction"),
    ALL_TRANSACTIONS("All Transactions", "Miamala Yote", "Transaction"),
    SALE_SUMMARY("Sale Report", "Ripoti ya Mauzo", "Transaction"),
    DAILY_SALES_DETAILED("Daily Sales (Detailed)", "Mauzo ya Kila Siku (Kina)", "Transaction"),
    MONTHLY_SALES_DETAILED("Monthly Sales (Detailed)", "Mauzo ya Kila Mwezi (Kina)", "Transaction"),
    PURCHASE_SUMMARY("Purchase Report", "Ripoti ya Manunuzi", "Transaction"),
    RETURNS_CREDIT_DEBIT_NOTES("Credit & Debit Notes", "Hati za Marejesho", "Transaction"),
    PROFIT_AND_LOSS("Profit & Loss", "Faida na Hasara", "Transaction"),
    BILL_WISE_PROFIT("Bill-wise Profit", "Faida kwa Kila Risiti", "Transaction"),
    SALE_AGING("Sale Aging", "Umri wa Madai ya Mauzo", "Transaction"),
    PURCHASE_AGING("Purchase Aging", "Umri wa Madai ya Manunuzi", "Transaction"),
    DISCOUNT_SUMMARY("Discount & Promo Report", "Ripoti ya Punguzo", "Transaction"),
    PARTY_SUMMARY("All Parties Report", "Pande Zote (Madeni)", "Party"),
    PARTY_STATEMENT("Party Statement", "Leja ya Mteja/Msambazaji", "Party"),
    PARTY_REPORT_BY_ITEMS("Party Report by Items", "Ripoti ya Mteja kwa Bidhaa", "Party"),
    AGEING_REPORT("Receivable / Payable Ageing", "Umri wa Madeni (Ageing)", "Party"),
    BILLS_OUTSTANDING("Bills Outstanding (Bill-wise)", "Madeni kwa Kila Bili", "Party"),
    CREDIT_LIMIT_WATCH("Credit Limit Watch", "Ufuatiliaji wa Kikomo cha Deni", "Party"),
    PARTY_WISE_PL("Party-wise Profit & Loss", "Faida kwa Kila Mteja", "Party"),
    VAT_TAX_SUMMARY("Tax / VAT Summary", "Muhtasari wa Kodi (VAT)", "Tax"),
    TAX_INPUT_OUTPUT_REGISTER("VAT Input vs Output", "Kodi ya Mauzo vs Manunuzi", "Tax"),
    ITEM_PROFIT_LOSS("Item-wise Profit & Loss", "Faida kwa Kila Bidhaa", "Stock"),
    ITEM_REPORT_BY_PARTY("Item Report by Party", "Ripoti ya Bidhaa kwa Mteja", "Stock"),
    STOCK_VALUATION("Stock Summary", "Muhtasari & Thamani ya Stoo", "Stock"),
    ITEM_STOCK_LEDGER("Item Stock Ledger", "Leja ya Mwendo wa Stoo", "Stock"),
    LOW_STOCK("Low Stock Summary", "Stoo Ndogo & Zilizokwisha", "Stock"),
    BATCH_EXPIRY("Batch & Expiry Report", "Bachi & Muda wa Kuisha", "Stock"),
    EXPENSE_CATEGORY("Expense by Category", "Matumizi kwa Kundi", "Finance"),
    CASH_BANK_FLOW("Cash, Bank & Cheques", "Mtiririko wa Fedha & Benki", "Finance"),
    BALANCE_SHEET("Balance Sheet", "Mizania ya Biashara", "Finance"),
    TRIAL_BALANCE("Trial Balance", "Mizania ya Majaribio", "Finance"),
    RATIO_ANALYSIS("Ratio Analysis", "Uchambuzi wa Viwango (Ratios)", "Finance"),
    CASH_FLOW("Cash Flow", "Mzunguko wa Fedha", "Finance"),
    LOAN_EMI_REPORT("Loan & EMI Summary", "Ripoti ya Mikopo & EMI", "Finance")
}

data class BusinessReportResult(
    val type: BusinessReportType,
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

enum class SalesPeriodGranularity { DAILY, MONTHLY }

data class SalesPeriodSummary(
    val periodKey: String,
    val label: String,
    val receiptsCount: Int,
    val unitsSold: Long,
    val grossSalesMinor: Long,
    val discountMinor: Long,
    val taxMinor: Long,
    val refundedMinor: Long,
    val netSalesMinor: Long,
    val collectedMinor: Long,
    val creditUnpaidMinor: Long,
    val cogsMinor: Long,
    val grossProfitMinor: Long,
    val avgBasketMinor: Long,
    val marginBps: Int,
    val changeBpsVsPrevious: Int?
)

object UniversalReportBuilder {

    fun computeCustomerAgeing(customer: Customer, sales: List<Sale>, nowMs: Long = System.currentTimeMillis()): AgeingBuckets {
        if (customer.outstandingBalanceMinor <= 0L) return AgeingBuckets()
        val creditSales = sales.filter {
            it.customerId == customer.id && CustomerDebtEngine.saleUnpaidMinor(it) > 0L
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
            val slice = minOf(remaining, CustomerDebtEngine.saleUnpaidMinor(sale))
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

    fun buildReport(
        type: BusinessReportType,
        state: PosUiState,
        suite: BusinessSuiteUiState,
        filteredSales: List<Sale>,
        selectedPartyCustomer: Customer? = null,
        selectedPartySupplier: Supplier? = null,
        filterPartyKey: String = "ALL",
        filterProductId: String = "ALL",
        filterCategory: String = "ALL",
        isSwahili: Boolean = false
    ): BusinessReportResult {
        val currency = state.activeBusiness?.currency ?: "TZS"
        val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
        val dateFmt = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY"
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val productById = state.products.associateBy { it.id }

        val custFilterId = filterPartyKey.takeIf { it.startsWith("CUST:") }?.removePrefix("CUST:")
        val supFilterId = filterPartyKey.takeIf { it.startsWith("SUP:") }?.removePrefix("SUP:")

        val completedSales = filteredSales.filter { s ->
            val validStatus = s.status in setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED")
            val matchParty = when {
                custFilterId != null -> s.customerId == custFilterId
                supFilterId != null -> false
                else -> true
            }
            val matchItem = filterProductId == "ALL" || s.items.any { (it["productId"] as? String) == filterProductId }
            val matchCat = filterCategory == "ALL" || s.items.any { m ->
                val pid = m["productId"] as? String
                val cat = (m["category"] as? String) ?: productById[pid]?.category.orEmpty()
                cat.equals(filterCategory, ignoreCase = true)
            }
            validStatus && matchParty && matchItem && matchCat
        }

        val scopedPurchases = state.purchases.filter { po ->
            val matchParty = when {
                supFilterId != null -> po.supplierId == supFilterId
                custFilterId != null -> false
                else -> true
            }
            val matchItem = filterProductId == "ALL" || po.items.any { (it["productId"] as? String) == filterProductId }
            val matchCat = filterCategory == "ALL" || po.items.any { m ->
                val pid = m["productId"] as? String
                val cat = productById[pid]?.category.orEmpty()
                cat.equals(filterCategory, ignoreCase = true)
            }
            matchParty && matchItem && matchCat
        }

        val scopedExpenses = state.expenses.filter { e ->
            filterCategory == "ALL" || e.category.equals(filterCategory, ignoreCase = true)
        }

        val scopedProducts = state.products.filter { p ->
            (filterProductId == "ALL" || p.id == filterProductId) &&
                (filterCategory == "ALL" || p.category.equals(filterCategory, ignoreCase = true))
        }

        val scopedPartyPayments = suite.partyPayments.filter { pp ->
            when {
                custFilterId != null -> pp.partyId == custFilterId && pp.direction == "IN"
                supFilterId != null -> pp.partyId == supFilterId && pp.direction == "OUT"
                else -> true
            }
        }

        return when (type) {
            BusinessReportType.DAY_BOOK -> {
                data class DayRow(val ts: Long, val date: String, val type: String, val party: String, val ref: String, val inMinor: Long, val outMinor: Long)
                val entries = mutableListOf<DayRow>()
                completedSales.forEach { s ->
                    entries.add(DayRow(s.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), "Sale", s.customerName.ifBlank { "Walk-in" }, s.receiptNumber, s.totalMinor, 0L))
                }
                suite.partyPayments.filter { !it.status.equals("REVERSED", ignoreCase = true) && !it.isReversalEntry }.forEach { pp ->
                    entries.add(DayRow(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), if (pp.direction == "IN") "Payment-In" else "Payment-Out", pp.partyName, pp.receiptNumber, if (pp.direction == "IN") pp.amountMinor else 0L, if (pp.direction == "OUT") pp.amountMinor else 0L))
                }
                suite.otherIncomes.forEach { inc ->
                    entries.add(DayRow(inc.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(inc.createdAt, tz, dateFmt), "Other Income", inc.category, inc.title, inc.amountMinor, 0L))
                }
                state.refunds.forEach { r ->
                    entries.add(DayRow(r.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(r.createdAt, tz, dateFmt), "Credit Note", r.reason, r.receiptNumber, 0L, r.amountMinor))
                }
                scopedExpenses.forEach { e ->
                    entries.add(DayRow(e.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(e.createdAt, tz, dateFmt), "Expense", e.category, e.title, 0L, e.amountMinor))
                }
                scopedPurchases.filter { it.status == "RECEIVED" }.forEach { po ->
                    entries.add(DayRow(po.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(po.createdAt, tz, dateFmt), "Purchase", po.supplierName, po.poNumber, 0L, po.paidAmountMinor))
                }
                val sorted = entries.sortedByDescending { it.ts }
                val totalIn = sorted.sumOf { it.inMinor }
                val totalOut = sorted.sumOf { it.outMinor }
                val headers = listOf("Date", "Voucher Type", "Particulars", "Ref #", "Money In (CR)", "Money Out (DR)")
                val rows = sorted.map { listOf(it.date, it.type, it.party, it.ref, if (it.inMinor > 0) fmt(it.inMinor) else "-", if (it.outMinor > 0) fmt(it.outMinor) else "-") }
                val totals = listOf("TOTAL (${sorted.size})", "", "", "Net: ${fmt(totalIn - totalOut)}", fmt(totalIn), fmt(totalOut))
                BusinessReportResult(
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

            BusinessReportType.ALL_TRANSACTIONS -> {
                data class TxRow(
                    val ts: Long,
                    val date: String,
                    val txType: String,
                    val ref: String,
                    val party: String,
                    val method: String,
                    val amountIn: Long,
                    val amountOut: Long
                )
                val all = mutableListOf<TxRow>()
                completedSales.forEach { s ->
                    all.add(TxRow(s.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), "SALE", s.receiptNumber, s.customerName.ifBlank { "Walk-in" }, s.paymentSummary, s.totalMinor, 0L))
                }
                scopedPurchases.forEach { po ->
                    all.add(TxRow(po.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(po.createdAt, tz, dateFmt), "PURCHASE", po.poNumber, po.supplierName, po.status, 0L, po.totalCostMinor))
                }
                scopedExpenses.forEach { e ->
                    all.add(TxRow(e.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(e.createdAt, tz, dateFmt), "EXPENSE", e.expenseNumber.ifBlank { e.id.take(6) }, e.category, e.paymentMethod, 0L, e.amountMinor))
                }
                scopedPartyPayments.filter { !it.status.equals("REVERSED", ignoreCase = true) && !it.isReversalEntry }.forEach { pp ->
                    all.add(TxRow(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), if (pp.direction == "IN") "PAYMENT IN" else "PAYMENT OUT", pp.receiptNumber, pp.partyName, pp.method, if (pp.direction == "IN") pp.amountMinor else 0L, if (pp.direction == "OUT") pp.amountMinor else 0L))
                }
                suite.otherIncomes.forEach { inc ->
                    all.add(TxRow(inc.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(inc.createdAt, tz, dateFmt), "OTHER INCOME", inc.title, inc.category, "CASH/BANK", inc.amountMinor, 0L))
                }
                state.refunds.forEach { r ->
                    all.add(TxRow(r.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(r.createdAt, tz, dateFmt), "CREDIT NOTE", r.receiptNumber, r.reason, "REFUND", 0L, r.amountMinor))
                }
                val sorted = all.sortedByDescending { it.ts }
                val totalIn = sorted.sumOf { it.amountIn }
                val totalOut = sorted.sumOf { it.amountOut }
                val rows = sorted.map { r ->
                    listOf(r.date, r.txType, r.ref, r.party, r.method, if (r.amountIn > 0L) fmt(r.amountIn) else "-", if (r.amountOut > 0L) fmt(r.amountOut) else "-")
                }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${sorted.size} unified transactions across Sales, Purchases, Expenses & Payments",
                    kpis = listOf("Transactions" to "${sorted.size}", "Total Inflow" to fmt(totalIn), "Total Outflow" to fmt(totalOut)),
                    headers = listOf("Date", "Type", "Voucher #", "Party / Category", "Method / Status", "In (+)", "Out (-)"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${sorted.size} Txns", "", "", "", fmt(totalIn), fmt(totalOut)),
                    rightAlignedColumns = setOf(5, 6),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.SALE_SUMMARY -> {
                val totalSales = completedSales.sumOf { it.totalMinor }
                val totalDiscount = completedSales.sumOf { it.discountMinor }
                val totalTax = completedSales.sumOf { it.taxMinor }
                val rows = completedSales.map { s ->
                    listOf(s.receiptNumber, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), s.customerName.ifBlank { "Walk-in" }, s.paymentSummary, fmt(s.discountMinor), fmt(s.taxMinor), fmt(s.totalMinor))
                }
                val totals = listOf("TOTAL", "${completedSales.size} Bills", "", "", fmt(totalDiscount), fmt(totalTax), fmt(totalSales))
                BusinessReportResult(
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

            BusinessReportType.DAILY_SALES_DETAILED -> buildPeriodSalesReport(
                type = type,
                granularity = SalesPeriodGranularity.DAILY,
                completedSales = completedSales,
                refunds = state.refunds,
                currency = currency,
                timezoneId = tz,
                dateFormat = dateFmt,
                isSwahili = isSwahili
            )

            BusinessReportType.MONTHLY_SALES_DETAILED -> buildPeriodSalesReport(
                type = type,
                granularity = SalesPeriodGranularity.MONTHLY,
                completedSales = completedSales,
                refunds = state.refunds,
                currency = currency,
                timezoneId = tz,
                dateFormat = dateFmt,
                isSwahili = isSwahili
            )

            BusinessReportType.PURCHASE_SUMMARY -> {
                val totalPo = scopedPurchases.sumOf { it.totalCostMinor }
                val totalPaid = scopedPurchases.sumOf { it.paidAmountMinor }
                val totalDue = (totalPo - totalPaid).coerceAtLeast(0L)
                val rows = scopedPurchases.map { po ->
                    listOf(po.poNumber, po.supplierName, po.status, po.invoiceNumber.ifBlank { "-" }, fmt(po.totalCostMinor), fmt(po.paidAmountMinor), fmt((po.totalCostMinor - po.paidAmountMinor).coerceAtLeast(0L)))
                }
                val totals = listOf("TOTAL", "${scopedPurchases.size} Orders", "", "", fmt(totalPo), fmt(totalPaid), fmt(totalDue))
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${scopedPurchases.size} purchase bills / POs",
                    kpis = listOf("Total Purchases" to fmt(totalPo), "Paid" to fmt(totalPaid), "Balance Payable" to fmt(totalDue)),
                    headers = listOf("PO #", "Supplier", "Status", "Bill #", "Total Cost", "Paid", "Due"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5, 6),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.RETURNS_CREDIT_DEBIT_NOTES -> {
                val creditTotal = state.refunds.sumOf { it.amountMinor }
                val debitTotal = suite.purchaseReturns.sumOf { it.totalAmountMinor }
                val rows = state.refunds.map { r ->
                    listOf(MoneyFormatter.formatTimestamp(r.createdAt, tz, dateFmt), "Credit Note (Sale Return)", r.receiptNumber, r.reason, fmt(r.amountMinor), "-")
                } + suite.purchaseReturns.map { pr ->
                    listOf(MoneyFormatter.formatTimestamp(pr.createdAt, tz, dateFmt), "Debit Note (Purchase Return)", pr.returnNumber, "${pr.supplierName}: ${pr.reason}", "-", fmt(pr.totalAmountMinor))
                }
                val totals = listOf("TOTAL", "${rows.size} Notes", "", "Net: ${fmt(creditTotal - debitTotal)}", fmt(creditTotal), fmt(debitTotal))
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "${state.refunds.size} Credit Notes • ${suite.purchaseReturns.size} Debit Notes",
                    kpis = listOf("Credit Notes (Sales)" to fmt(creditTotal), "Debit Notes (Purchases)" to fmt(debitTotal)),
                    headers = listOf("Date", "Note Type", "Doc #", "Party / Reason", "Credit Note", "Debit Note"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(4, 5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.PARTY_SUMMARY -> {
                val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
                val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }
                val volTotal = state.customers.sumOf { it.totalSpentMinor } + state.suppliers.sumOf { it.totalPurchasedMinor }
                val rows = state.customers.map { c ->
                    listOf("Customer", c.name, c.phone, fmt(c.totalSpentMinor), fmt(c.outstandingBalanceMinor), "Receivable (DR)")
                } + state.suppliers.map { s ->
                    listOf("Supplier", s.name, s.phone, fmt(s.totalPurchasedMinor), fmt(s.outstandingBalanceMinor), "Payable (CR)")
                }
                val totals = listOf("TOTAL", "${rows.size} Parties", "", fmt(volTotal), fmt(arTotal - apTotal), if (arTotal >= apTotal) "Net AR" else "Net AP")
                BusinessReportResult(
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

            BusinessReportType.PARTY_STATEMENT -> {
                val cust = selectedPartyCustomer ?: state.customers.firstOrNull()
                val sup = if (selectedPartyCustomer == null) selectedPartySupplier else null
                data class StmtLine(val ts: Long, val date: String, val ref: String, val desc: String, val drMinor: Long, val crMinor: Long)
                val lines = mutableListOf<StmtLine>()
                var closingMinor = 0L
                val partyTitle: String
                when {
                    cust != null -> {
                        if (cust.openingBalanceMinor > 0L) {
                            val isReceivable = cust.openingBalanceType.equals("RECEIVABLE", ignoreCase = true)
                            lines.add(
                                StmtLine(
                                    ts = cust.createdAt?.seconds ?: 0L,
                                    date = MoneyFormatter.formatTimestamp(cust.createdAt, tz, dateFmt),
                                    ref = "OPENING",
                                    desc = "Opening balance (${cust.openingBalanceType})",
                                    drMinor = if (isReceivable) cust.openingBalanceMinor else 0L,
                                    crMinor = if (!isReceivable) cust.openingBalanceMinor else 0L
                                )
                            )
                        }
                        val custPayments = suite.partyPayments.filter { it.partyId == cust.id && it.direction == "IN" }
                        state.sales.filter { it.customerId == cust.id && it.status !in setOf("CANCELLED", "VOIDED", "QUOTATION") }.forEach { s ->
                            val unpaidNow = CustomerDebtEngine.saleUnpaidMinor(s)
                            val activeInstallmentsPaid = custPayments
                                .filter { p ->
                                    !p.isReversalEntry && !p.status.equals("REVERSED", ignoreCase = true) &&
                                        (p.linkedDocId == s.id || p.invoiceAllocations.any {
                                            (it["docId"] ?: it["saleId"] ?: it["invoiceId"]) == s.id
                                        })
                                }
                                .sumOf { p ->
                                    if (p.invoiceAllocations.isNotEmpty()) {
                                        p.invoiceAllocations.sumOf { a ->
                                            val id = (a["docId"] ?: a["saleId"] ?: a["invoiceId"]) as? String
                                            if (id == s.id) ((a["allocatedMinor"] as? Number)?.toLong() ?: (a["amountMinor"] as? Number)?.toLong() ?: 0L) else 0L
                                        }
                                    } else if (p.linkedDocId == s.id) p.amountMinor else 0L
                                }
                            val collectedAtCheckout = (s.totalMinor - s.refundedMinor - unpaidNow - activeInstallmentsPaid).coerceAtLeast(0L)
                            lines.add(StmtLine(s.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(s.createdAt, tz, dateFmt), s.receiptNumber, "Sale Invoice (${s.paymentStatus})", s.totalMinor, collectedAtCheckout))
                        }
                        custPayments.forEach { pp ->
                            when {
                                pp.isReversalEntry -> lines.add(StmtLine(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), pp.receiptNumber, "Reversal: ${pp.reversalReason.ifBlank { pp.notes }}", pp.amountMinor, 0L))
                                pp.status.equals("REVERSED", ignoreCase = true) -> Unit
                                else -> lines.add(StmtLine(pp.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(pp.createdAt, tz, dateFmt), pp.receiptNumber, "Payment-In (${pp.method})", 0L, pp.amountMinor))
                            }
                        }
                        closingMinor = cust.outstandingBalanceMinor
                        partyTitle = "${cust.name} (AR Account)"
                    }
                    sup != null -> {
                        state.purchases.filter { it.supplierId == sup.id }.forEach { po ->
                            lines.add(StmtLine(po.createdAt?.seconds ?: 0L, MoneyFormatter.formatTimestamp(po.createdAt, tz, dateFmt), po.poNumber, "Purchase ${po.status}", po.paidAmountMinor, po.totalCostMinor))
                        }
                        suite.partyPayments.filter { it.partyId == sup.id && it.direction == "OUT" }.forEach { pp ->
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
                BusinessReportResult(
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

            BusinessReportType.AGEING_REPORT -> {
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
                BusinessReportResult(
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

            BusinessReportType.SALE_AGING -> {
                val scopedCusts = state.customers.filter { c ->
                    c.outstandingBalanceMinor > 0L && (custFilterId == null || c.id == custFilterId)
                }
                var t30 = 0L; var t60 = 0L; var t90 = 0L; var t90p = 0L; var grand = 0L
                val rows = scopedCusts.map { c ->
                    val b = computeCustomerAgeing(c, state.sales)
                    t30 += b.days0To30Minor; t60 += b.days31To60Minor; t90 += b.days61To90Minor; t90p += b.days90PlusMinor; grand += c.outstandingBalanceMinor
                    listOf(c.name, c.phone.ifBlank { "-" }, fmt(b.days0To30Minor), fmt(b.days31To60Minor), fmt(b.days61To90Minor), fmt(b.days90PlusMinor), fmt(c.outstandingBalanceMinor))
                }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Accounts Receivable (Customer Sale Aging) by overdue bucket",
                    kpis = listOf("0-30d" to fmt(t30), "31-60d" to fmt(t60), "61-90d" to fmt(t90), "90+d" to fmt(t90p)),
                    headers = listOf("Customer", "Phone", "0-30d", "31-60d", "61-90d", "90+d", "Total Due"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} Customers", fmt(t30), fmt(t60), fmt(t90), fmt(t90p), fmt(grand)),
                    rightAlignedColumns = setOf(2, 3, 4, 5, 6),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.PURCHASE_AGING -> {
                val scopedSups = state.suppliers.filter { s ->
                    s.outstandingBalanceMinor > 0L && (supFilterId == null || s.id == supFilterId)
                }
                var t30 = 0L; var t60 = 0L; var t90 = 0L; var t90p = 0L; var grand = 0L
                val rows = scopedSups.map { s ->
                    val b = computeSupplierAgeing(s, state.purchases)
                    t30 += b.days0To30Minor; t60 += b.days31To60Minor; t90 += b.days61To90Minor; t90p += b.days90PlusMinor; grand += s.outstandingBalanceMinor
                    listOf(s.name, s.phone.ifBlank { "-" }, fmt(b.days0To30Minor), fmt(b.days31To60Minor), fmt(b.days61To90Minor), fmt(b.days90PlusMinor), fmt(s.outstandingBalanceMinor))
                }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Accounts Payable (Supplier Purchase Aging) by overdue bucket",
                    kpis = listOf("0-30d" to fmt(t30), "31-60d" to fmt(t60), "61-90d" to fmt(t90), "90+d" to fmt(t90p)),
                    headers = listOf("Supplier", "Phone", "0-30d", "31-60d", "61-90d", "90+d", "Total Payable"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} Suppliers", fmt(t30), fmt(t60), fmt(t90), fmt(t90p), fmt(grand)),
                    rightAlignedColumns = setOf(2, 3, 4, 5, 6),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.PARTY_REPORT_BY_ITEMS -> {
                data class PartyItemAgg(val side: String, val party: String, val item: String, val category: String, var qty: Long = 0L, var amtMinor: Long = 0L)
                val map = linkedMapOf<String, PartyItemAgg>()
                completedSales.forEach { s ->
                    val party = s.customerName.ifBlank { "Walk-in" }
                    s.items.forEach { m ->
                        val pid = m["productId"] as? String ?: ""
                        if (filterProductId == "ALL" || pid == filterProductId) {
                            val name = m["name"] as? String ?: "Item"
                            val cat = (m["category"] as? String) ?: productById[pid]?.category.orEmpty()
                            if (filterCategory == "ALL" || cat.equals(filterCategory, true)) {
                                val qty = (m["qty"] as? Number)?.toLong() ?: 1L
                                val net = (m["netLineMinor"] as? Number)?.toLong() ?: 0L
                                val key = "SALE|$party|$name"
                                val cur = map.getOrPut(key) { PartyItemAgg("Sale", party, name, cat.ifBlank { "General" }) }
                                cur.qty += qty
                                cur.amtMinor += net
                            }
                        }
                    }
                }
                scopedPurchases.forEach { po ->
                    val party = po.supplierName.ifBlank { "Supplier" }
                    po.items.forEach { m ->
                        val pid = m["productId"] as? String ?: ""
                        if (filterProductId == "ALL" || pid == filterProductId) {
                            val name = m["productName"] as? String ?: m["name"] as? String ?: "Item"
                            val cat = productById[pid]?.category.orEmpty()
                            if (filterCategory == "ALL" || cat.equals(filterCategory, true)) {
                                val qty = (m["orderedQty"] as? Number)?.toLong() ?: (m["qty"] as? Number)?.toLong() ?: 1L
                                val cost = (m["unitCostMinor"] as? Number)?.toLong() ?: 0L
                                val key = "PUR|$party|$name"
                                val cur = map.getOrPut(key) { PartyItemAgg("Purchase", party, name, cat.ifBlank { "General" }) }
                                cur.qty += qty
                                cur.amtMinor += cost * qty
                            }
                        }
                    }
                }
                val rows = map.values.sortedByDescending { it.amtMinor }.map { a ->
                    listOf(a.side, a.party, a.item, a.category, "${a.qty}", fmt(a.amtMinor))
                }
                val totalQty = map.values.sumOf { it.qty }
                val totalAmt = map.values.sumOf { it.amtMinor }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Item-wise quantity & turnover broken down by Customer & Supplier",
                    kpis = listOf("Lines" to "${rows.size}", "Total Qty" to "$totalQty", "Total Value" to fmt(totalAmt)),
                    headers = listOf("Side", "Party", "Item", "Category", "Qty", "Amount"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} Entries", "", "", "$totalQty", fmt(totalAmt)),
                    rightAlignedColumns = setOf(4, 5),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.PARTY_WISE_PL -> {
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
                BusinessReportResult(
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

            BusinessReportType.VAT_TAX_SUMMARY -> {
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
                BusinessReportResult(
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

            BusinessReportType.TAX_INPUT_OUTPUT_REGISTER -> {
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
                BusinessReportResult(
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

            BusinessReportType.ITEM_PROFIT_LOSS -> {
                data class ItemAgg(var name: String, var qty: Long = 0L, var rev: Long = 0L, var cogs: Long = 0L)
                val map = mutableMapOf<String, ItemAgg>()
                completedSales.forEach { s ->
                    s.items.forEach { m ->
                        val pid = m["productId"] as? String ?: (m["name"] as? String ?: "item")
                        if (filterProductId == "ALL" || pid == filterProductId) {
                            val name = m["name"] as? String ?: "Item"
                            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
                            val net = (m["netLineMinor"] as? Number)?.toLong() ?: 0L
                            val unitCost = (m["unitCostMinor"] as? Number)?.toLong() ?: (productById[pid]?.purchasePriceMinor ?: 0L)
                            val cur = map.getOrPut(pid) { ItemAgg(name) }
                            cur.qty += qty
                            cur.rev += net
                            cur.cogs += unitCost * qty
                        }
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
                BusinessReportResult(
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

            BusinessReportType.ITEM_REPORT_BY_PARTY -> {
                data class ItemPartyAgg(val item: String, val sku: String, val side: String, val party: String, var qty: Long = 0L, var amtMinor: Long = 0L)
                val map = linkedMapOf<String, ItemPartyAgg>()
                completedSales.forEach { s ->
                    val party = s.customerName.ifBlank { "Walk-in" }
                    s.items.forEach { m ->
                        val pid = m["productId"] as? String ?: ""
                        if (filterProductId == "ALL" || pid == filterProductId) {
                            val name = m["name"] as? String ?: "Item"
                            val prod = productById[pid]
                            val cat = (m["category"] as? String) ?: prod?.category.orEmpty()
                            if (filterCategory == "ALL" || cat.equals(filterCategory, true)) {
                                val sku = (m["sku"] as? String) ?: prod?.sku.orEmpty()
                                val qty = (m["qty"] as? Number)?.toLong() ?: 1L
                                val net = (m["netLineMinor"] as? Number)?.toLong() ?: 0L
                                val key = "SALE|$name|$party"
                                val cur = map.getOrPut(key) { ItemPartyAgg(name, sku.ifBlank { "-" }, "Sale", party) }
                                cur.qty += qty
                                cur.amtMinor += net
                            }
                        }
                    }
                }
                scopedPurchases.forEach { po ->
                    val party = po.supplierName.ifBlank { "Supplier" }
                    po.items.forEach { m ->
                        val pid = m["productId"] as? String ?: ""
                        if (filterProductId == "ALL" || pid == filterProductId) {
                            val prod = productById[pid]
                            val cat = prod?.category.orEmpty()
                            if (filterCategory == "ALL" || cat.equals(filterCategory, true)) {
                                val name = m["productName"] as? String ?: m["name"] as? String ?: "Item"
                                val sku = prod?.sku.orEmpty().ifBlank { "-" }
                                val qty = (m["orderedQty"] as? Number)?.toLong() ?: (m["qty"] as? Number)?.toLong() ?: 1L
                                val cost = (m["unitCostMinor"] as? Number)?.toLong() ?: 0L
                                val key = "PUR|$name|$party"
                                val cur = map.getOrPut(key) { ItemPartyAgg(name, sku, "Purchase", party) }
                                cur.qty += qty
                                cur.amtMinor += cost * qty
                            }
                        }
                    }
                }
                val rows = map.values.sortedBy { it.item }.map { a ->
                    listOf(a.item, a.sku, a.side, a.party, "${a.qty}", fmt(a.amtMinor))
                }
                val totalQty = map.values.sumOf { it.qty }
                val totalAmt = map.values.sumOf { it.amtMinor }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Sales & purchases per product broken down by party",
                    kpis = listOf("Item-Party Rows" to "${rows.size}", "Total Qty" to "$totalQty", "Total Value" to fmt(totalAmt)),
                    headers = listOf("Item", "SKU", "Side", "Party", "Qty", "Amount"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} Lines", "", "", "$totalQty", fmt(totalAmt)),
                    rightAlignedColumns = setOf(4, 5),
                    printableLines = rows.take(40).map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.STOCK_VALUATION -> {
                val stockScoped = scopedProducts.filter { !it.isService }
                val totalUnits = stockScoped.sumOf { it.stockQty.coerceAtLeast(0L) }
                val totalCostVal = stockScoped.sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor }
                val totalRetailVal = stockScoped.sumOf { it.stockQty.coerceAtLeast(0L) * it.sellingPriceMinor }
                val flaggedCostCount = stockScoped.count {
                    PurchaseCostCalculator.isSuspiciousBatchTotalCost(it.purchasePriceMinor, it.sellingPriceMinor, it.stockQty.coerceAtLeast(0L))
                }
                val rows = stockScoped.map { p ->
                    val safeQty = p.stockQty.coerceAtLeast(0L)
                    val cv = safeQty * p.purchasePriceMinor
                    val rv = safeQty * p.sellingPriceMinor
                    listOf(p.name, p.sku, "${p.stockQty} ${p.unit}", fmt(p.purchasePriceMinor), fmt(cv), fmt(rv))
                }
                val totals = listOf("TOTAL", "${stockScoped.size} SKUs", "$totalUnits Units", "", fmt(totalCostVal), fmt(totalRetailVal))
                val subtitleText = buildString {
                    append("${stockScoped.size} active SKUs")
                    if (flaggedCostCount > 0) {
                        append(" • Check Unit Buy Cost on $flaggedCostCount item(s) where unit cost > sell price")
                    }
                }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = subtitleText,
                    kpis = listOf("Units" to "$totalUnits", "Cost Value" to fmt(totalCostVal), "Retail Value" to fmt(totalRetailVal)),
                    headers = listOf("Product", "SKU", "Stock", "Unit Buy Cost", "Cost Value", "Retail Value"),
                    rows = rows,
                    totalsRow = totals,
                    rightAlignedColumns = setOf(2, 3, 4, 5),
                    printableLines = listOf("Cost Valuation: ${fmt(totalCostVal)} | Retail Value: ${fmt(totalRetailVal)}") + rows.take(40).map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.ITEM_STOCK_LEDGER -> {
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
                BusinessReportResult(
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

            BusinessReportType.LOW_STOCK -> {
                val low = scopedProducts.filter { it.isActive && !it.isService && it.stockQty <= it.minStockLevel }.sortedBy { it.stockQty }
                val rows = low.map { p ->
                    val status = if (p.stockQty <= 0L) "OUT OF STOCK" else "LOW"
                    val estReorder = ((p.minStockLevel * 2 - p.stockQty).coerceAtLeast(1L)) * p.purchasePriceMinor
                    listOf(p.name, p.sku, "${p.stockQty}", "${p.minStockLevel}", status, fmt(estReorder))
                }
                val totalReorderCost = low.sumOf { ((it.minStockLevel * 2 - it.stockQty).coerceAtLeast(1L)) * it.purchasePriceMinor }
                val totals = listOf("TOTAL", "${low.size} SKUs", "", "", "", fmt(totalReorderCost))
                BusinessReportResult(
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

            BusinessReportType.BATCH_EXPIRY -> {
                val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                val batched = scopedProducts.filter { !it.isService && (it.batchNumber.isNotBlank() || it.expiryDateIso.isNotBlank()) }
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
                BusinessReportResult(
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

            BusinessReportType.EXPENSE_CATEGORY -> {
                val grouped = scopedExpenses.groupBy { it.category.ifBlank { "Operations" } }
                val totalExp = scopedExpenses.sumOf { it.amountMinor }
                val rows = grouped.entries.sortedByDescending { e -> e.value.sumOf { it.amountMinor } }.map { (cat, list) ->
                    val sum = list.sumOf { it.amountMinor }
                    val pct = if (totalExp > 0L) (sum * 100.0 / totalExp) else 0.0
                    listOf(cat, "${list.size}", fmt(sum), String.format(Locale.US, "%.1f%%", pct))
                }
                val totals = listOf("TOTAL", "${scopedExpenses.size}", fmt(totalExp), if (totalExp > 0) "100.0%" else "0.0%")
                BusinessReportResult(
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

            BusinessReportType.CASH_BANK_FLOW -> {
                val totalBankBal = suite.bankAccounts.sumOf { it.balanceMinor }
                val pendingChequesIn = suite.chequeEntries.filter { it.status == "PENDING" && it.direction == "RECEIVED" }.sumOf { it.amountMinor }
                val pendingChequesOut = suite.chequeEntries.filter { it.status == "PENDING" && it.direction == "ISSUED" }.sumOf { it.amountMinor }
                val openDrawer = state.openCashSession?.expectedClosingMinor ?: 0L
                val rows = suite.bankAccounts.map { b ->
                    listOf("Bank Account", "${b.bankName} (${b.accountNumber})", b.accountName, fmt(b.balanceMinor))
                } + suite.chequeEntries.map { c ->
                    listOf("Cheque (${c.direction})", "#${c.chequeNumber} - ${c.partyName}", c.status, fmt(c.amountMinor))
                }
                val totals = listOf("LIQUIDITY", "${rows.size} Instruments", "Net Liquid", fmt(totalBankBal + openDrawer + pendingChequesIn - pendingChequesOut))
                BusinessReportResult(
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

            BusinessReportType.BILL_WISE_PROFIT -> {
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
                BusinessReportResult(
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

            BusinessReportType.DISCOUNT_SUMMARY -> {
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
                BusinessReportResult(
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

            BusinessReportType.BALANCE_SHEET -> {
                val cashInDrawer = state.openCashSession?.expectedClosingMinor ?: 0L
                val bankBal = suite.bankAccounts.sumOf { it.balanceMinor }
                val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
                val inventoryVal = state.products
                    .filter { it.isActive && !it.isService }
                    .sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor }
                val totalAssets = cashInDrawer + bankBal + arTotal + inventoryVal

                val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }
                val taxPayable = completedSales.sumOf { it.taxMinor }
                val loansOutstanding = suite.loanAccounts.sumOf { it.outstandingMinor }
                val totalLiabilities = apTotal + taxPayable + loansOutstanding
                val ownerEquity = totalAssets - totalLiabilities

                val rows = listOf(
                    listOf("ASSET", "Cash-in-Hand / Open Drawer", fmt(cashInDrawer)),
                    listOf("ASSET", "Bank Accounts Balance (${suite.bankAccounts.size})", fmt(bankBal)),
                    listOf("ASSET", "Accounts Receivable (Customers Due)", fmt(arTotal)),
                    listOf("ASSET", "Closing Inventory (At Cost)", fmt(inventoryVal)),
                    listOf("LIABILITY", "Accounts Payable (Suppliers Due)", fmt(apTotal)),
                    listOf("LIABILITY", "Output VAT / Tax Obligations", fmt(taxPayable)),
                    listOf("LIABILITY", "Loans Outstanding (${suite.loanAccounts.size})", fmt(loansOutstanding)),
                    listOf("EQUITY", "Net Owner Capital & Retained Earnings", fmt(ownerEquity))
                )
                BusinessReportResult(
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

            BusinessReportType.CASH_FLOW -> {
                val cashSalesIn = completedSales.filter { !it.paymentSummary.contains("CREDIT", true) }.sumOf { it.paidMinor.coerceAtMost(it.totalMinor) }
                val partyPayIn = suite.partyPayments.filter { it.direction == "IN" }.sumOf { it.amountMinor }
                val otherIncIn = suite.otherIncomes.sumOf { it.amountMinor }
                val totalInflow = cashSalesIn + partyPayIn + otherIncIn

                val purchasesOut = state.purchases.sumOf { it.paidAmountMinor }
                val partyPayOut = suite.partyPayments.filter { it.direction == "OUT" }.sumOf { it.amountMinor }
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
                BusinessReportResult(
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

            BusinessReportType.PROFIT_AND_LOSS -> {
                val totalRev = completedSales.sumOf { it.totalMinor }
                val totalRefunded = completedSales.sumOf { it.refundedMinor }
                val totalCogs = completedSales.sumOf { it.costOfGoodsMinor }
                val cogsReturned = PosCalculator.cogsReturnedMinor(state.refunds, completedSales.mapTo(mutableSetOf()) { it.id })
                val adjustedCogs = (totalCogs - cogsReturned).coerceAtLeast(0L)
                val grossProfit = PosCalculator.grossProfit(totalRev, totalCogs, totalRefunded, cogsReturned)
                val otherIncomeMinor = suite.otherIncomes.sumOf { it.amountMinor }
                val expenseTotal = scopedExpenses.sumOf { it.amountMinor }
                val netProfit = PosCalculator.netProfit(grossProfit + otherIncomeMinor, expenseTotal)
                val plRows = listOf(
                    listOf("4000", "Gross Sales Revenue", "Income", "-", fmt(totalRev)),
                    listOf("4050", "Less: Sales Returns & Refunds", "Contra-Income", fmt(totalRefunded), "-"),
                    listOf("5000", "Less: Cost of Goods Sold (COGS)", "Direct Cost", fmt(adjustedCogs), "-"),
                    listOf("—", "Gross Profit", "Subtotal", "-", fmt(grossProfit)),
                    listOf("4200", "Add: Other Non-Sales Income", "Income", "-", fmt(otherIncomeMinor)),
                    listOf("6000", "Less: Operating Expenses (${scopedExpenses.size})", "Expense", fmt(expenseTotal), "-"),
                    listOf("2200", "Output VAT / Tax Collected", "Tax Liability", "-", fmt(completedSales.sumOf { it.taxMinor }))
                )
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Trading, Gross Profit, Operating Expenses & Net Profit/Loss",
                    kpis = listOf("Net Sales" to fmt(totalRev - totalRefunded), "Gross Profit" to fmt(grossProfit), "Expenses" to fmt(expenseTotal), "Net Profit" to fmt(netProfit)),
                    headers = listOf("Code", "Particulars", "Classification", "Debit / Outflow", "Credit / Inflow"),
                    rows = plRows,
                    totalsRow = listOf("NET P&L", "Net Profit / (Loss)", if (netProfit >= 0) "PROFIT" else "LOSS", fmt(adjustedCogs + totalRefunded + expenseTotal), fmt(netProfit)),
                    rightAlignedColumns = setOf(3, 4),
                    printableLines = plRows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.TRIAL_BALANCE -> {
                val tb = buildTrialBalanceTable(state, currency)
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = tb.subtitle,
                    kpis = tb.kpis,
                    headers = tb.headers,
                    rows = tb.rows,
                    totalsRow = tb.totalsRow,
                    rightAlignedColumns = tb.rightAlignedColumns,
                    printableLines = tb.rows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.LOAN_EMI_REPORT -> {
                val totalPrin = suite.loanAccounts.sumOf { it.principalMinor }
                val totalOut = suite.loanAccounts.sumOf { it.outstandingMinor }
                val totalEmi = suite.loanAccounts.filter { it.status == "ACTIVE" }.sumOf { it.emiMinor }
                val rows = suite.loanAccounts.map { l ->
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
                val totals = listOf("TOTAL", "${suite.loanAccounts.size} Loans", "", fmt(totalPrin), fmt(totalEmi), fmt(totalOut), "${suite.loanAccounts.count { it.status == "ACTIVE" }} Active")
                BusinessReportResult(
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

            BusinessReportType.BILLS_OUTSTANDING -> {
                val today = todayIn(tz)
                val receivableBills = if (supFilterId != null) emptyList() else state.sales
                    .filter { s ->
                        s.status in setOf("COMPLETED", "PARTIALLY_REFUNDED") &&
                            (custFilterId == null || s.customerId == custFilterId)
                    }
                    .map { s ->
                        OpenBill(
                            partyId = s.customerId,
                            partyName = s.customerName.ifBlank { "Walk-in" },
                            reference = s.receiptNumber,
                            dueDateIso = s.dueDateIso,
                            balanceMinor = if (s.balanceMinor > 0L) s.balanceMinor else s.dueAmountMinor
                        )
                    }
                val payableBills = if (custFilterId != null) emptyList() else state.purchases
                    .filter { po ->
                        po.status == "RECEIVED" && (supFilterId == null || po.supplierId == supFilterId)
                    }
                    .map { po ->
                        OpenBill(po.supplierId, po.supplierName, po.poNumber, po.dueDateIso, po.balanceMinor)
                    }

                val agedReceivables = CreditControlEngine.ageBills(receivableBills, today)
                val agedPayables = CreditControlEngine.ageBills(payableBills, today)
                val daysText = { days: Long? ->
                    when {
                        days == null -> "No due date"
                        days > 0L -> "$days d overdue"
                        days == 0L -> "Due today"
                        else -> "Due in ${-days} d"
                    }
                }
                val rows = agedReceivables.map { listOf("Receivable", it.bill.partyName, it.bill.reference.ifBlank { "-" }, it.bill.dueDateIso.ifBlank { "-" }, daysText(it.daysOverdue), fmt(it.bill.balanceMinor)) } +
                    agedPayables.map { listOf("Payable", it.bill.partyName, it.bill.reference.ifBlank { "-" }, it.bill.dueDateIso.ifBlank { "-" }, daysText(it.daysOverdue), fmt(it.bill.balanceMinor)) }
                val totalReceivable = agedReceivables.sumOf { it.bill.balanceMinor }
                val overdueReceivable = agedReceivables.filter { (it.daysOverdue ?: 0L) > 0L }.sumOf { it.bill.balanceMinor }
                val totalPayable = agedPayables.sumOf { it.bill.balanceMinor }
                val overduePayable = agedPayables.filter { (it.daysOverdue ?: 0L) > 0L }.sumOf { it.bill.balanceMinor }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Open invoices and purchase bills with days overdue against their due dates",
                    kpis = listOf(
                        "Receivable" to fmt(totalReceivable),
                        "Overdue Receivable" to fmt(overdueReceivable),
                        "Payable" to fmt(totalPayable),
                        "Overdue Payable" to fmt(overduePayable)
                    ),
                    headers = listOf("Type", "Party", "Bill #", "Due Date", "Status", "Balance"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} Bills", "", "", "Net: ${fmt(totalReceivable - totalPayable)}", fmt(totalReceivable + totalPayable)),
                    rightAlignedColumns = setOf(5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.CREDIT_LIMIT_WATCH -> {
                val watched = state.customers
                    .filter { it.creditLimitMinor > 0L && (custFilterId == null || it.id == custFilterId) }
                    .map { it to CreditControlEngine.creditPosition(it.creditLimitMinor, it.outstandingBalanceMinor) }
                    .sortedByDescending { it.second.utilizationPct ?: 0 }
                val statusLabel = { s: CreditStatus ->
                    when (s) {
                        CreditStatus.OVER_LIMIT -> "OVER LIMIT"
                        CreditStatus.NEAR_LIMIT -> "Near limit"
                        CreditStatus.WITHIN_LIMIT -> "OK"
                        CreditStatus.NO_LIMIT -> "No limit"
                    }
                }
                val rows = watched.map { (c, p) ->
                    listOf(c.name, c.phone.ifBlank { "-" }, fmt(p.limitMinor), fmt(p.outstandingMinor), fmt(p.headroomMinor), "${p.utilizationPct ?: 0}%", statusLabel(p.status))
                }
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Customers with a credit limit, ranked by how much of it they have used",
                    kpis = listOf(
                        "Customers With Limit" to "${watched.size}",
                        "Over Limit" to "${watched.count { it.second.status == CreditStatus.OVER_LIMIT }}",
                        "Near Limit" to "${watched.count { it.second.status == CreditStatus.NEAR_LIMIT }}"
                    ),
                    headers = listOf("Customer", "Phone", "Credit Limit", "Outstanding", "Headroom", "Used", "Status"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} Customers", fmt(watched.sumOf { it.second.limitMinor }), fmt(watched.sumOf { it.second.outstandingMinor }), "", "", ""),
                    rightAlignedColumns = setOf(2, 3, 4, 5),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }

            BusinessReportType.RATIO_ANALYSIS -> {
                val totalRev = completedSales.sumOf { it.totalMinor }
                val totalRefunded = completedSales.sumOf { it.refundedMinor }
                val totalCogs = completedSales.sumOf { it.costOfGoodsMinor }
                val cogsReturned = PosCalculator.cogsReturnedMinor(state.refunds, completedSales.mapTo(mutableSetOf()) { it.id })
                val adjustedCogs = (totalCogs - cogsReturned).coerceAtLeast(0L)
                val grossProfit = PosCalculator.grossProfit(totalRev, totalCogs, totalRefunded, cogsReturned)
                val netProfit = PosCalculator.netProfit(
                    grossProfit + suite.otherIncomes.sumOf { it.amountMinor },
                    scopedExpenses.sumOf { it.amountMinor }
                )
                val saleSeconds = completedSales.mapNotNull { it.createdAt?.seconds }
                val periodDays = if (saleSeconds.size < 2) 1 else ((saleSeconds.max() - saleSeconds.min()) / 86_400L + 1L).toInt()
                val ratios = BusinessRatioEngine.compute(
                    RatioInputs(
                        cashAndBankMinor = (state.openCashSession?.expectedClosingMinor ?: 0L) + suite.bankAccounts.sumOf { it.balanceMinor },
                        receivablesMinor = state.customers.sumOf { it.outstandingBalanceMinor },
                        inventoryMinor = state.products.filter { it.isActive && !it.isService }
                            .sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor },
                        payablesMinor = state.suppliers.sumOf { it.outstandingBalanceMinor },
                        taxPayableMinor = completedSales.sumOf { it.taxMinor },
                        loansMinor = suite.loanAccounts.sumOf { it.outstandingMinor },
                        netSalesMinor = totalRev - totalRefunded,
                        cogsMinor = adjustedCogs,
                        grossProfitMinor = grossProfit,
                        netProfitMinor = netProfit,
                        periodDays = periodDays
                    )
                )
                val num = { v: Double?, suffix: String -> v?.let { String.format(Locale.US, "%.2f", it) + suffix } ?: "-" }
                val rows = listOf(
                    listOf("Liquidity", "Current Ratio", num(ratios.currentRatio, ""), "Healthy at 1.5 or above"),
                    listOf("Liquidity", "Quick Ratio", num(ratios.quickRatio, ""), "Healthy at 1.0 or above"),
                    listOf("Leverage", "Debt / Equity", num(ratios.debtToEquity, ""), "Lower is safer; below 1.0 is comfortable"),
                    listOf("Profitability", "Gross Profit Margin", num(ratios.grossMarginPct, "%"), "Compare against your sector"),
                    listOf("Profitability", "Net Profit Margin", num(ratios.netMarginPct, "%"), "Positive means profit after expenses"),
                    listOf("Efficiency", "Debtor Days", num(ratios.debtorDays, " d"), "Average days customers take to pay"),
                    listOf("Efficiency", "Creditor Days", num(ratios.creditorDays, " d"), "Average days you take to pay suppliers"),
                    listOf("Efficiency", "Inventory Turnover", num(ratios.inventoryTurnover, " x"), "Higher means stock sells faster"),
                    listOf("Efficiency", "Inventory Days", num(ratios.inventoryDays, " d"), "Average days stock stays on the shelf")
                )
                BusinessReportResult(
                    type = type,
                    title = if (isSwahili) type.titleSw else type.titleEn,
                    subtitle = "Liquidity, leverage, profitability and efficiency over $periodDays day(s) of sales",
                    kpis = listOf(
                        "Current Ratio" to num(ratios.currentRatio, ""),
                        "Net Margin" to num(ratios.netMarginPct, "%"),
                        "Debtor Days" to num(ratios.debtorDays, " d")
                    ),
                    headers = listOf("Group", "Ratio", "Value", "Reading"),
                    rows = rows,
                    rightAlignedColumns = setOf(2),
                    printableLines = rows.map { it.joinToString(" | ") }
                )
            }
        }
    }

    private fun todayIn(timezone: String): java.time.LocalDate =
        runCatching { java.time.LocalDate.now(java.time.ZoneId.of(timezone)) }
            .getOrElse { java.time.LocalDate.now() }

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
        suiteState: BusinessSuiteUiState,
        currency: String
    ): LedgerTableData {
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val totalRev = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.totalMinor }
        val totalRefunded = state.sales.sumOf { it.refundedMinor }
        val totalTax = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.taxMinor }
        val profitSales = state.sales.filter { it.status != "QUOTATION" }
        val totalCogs = profitSales.sumOf { it.costOfGoodsMinor }
        val cogsReturned = PosCalculator.cogsReturnedMinor(state.refunds, profitSales.mapTo(mutableSetOf()) { it.id })
        val adjustedCogs = (totalCogs - cogsReturned).coerceAtLeast(0L)
        val grossProfit = PosCalculator.grossProfit(totalRev, totalCogs, totalRefunded, cogsReturned)
        val otherIncomeMinor = suiteState.otherIncomes.sumOf { it.amountMinor }
        val expenseTotal = state.dashboard.totalExpensesMinor
        val netProfit = PosCalculator.netProfit(grossProfit + otherIncomeMinor, expenseTotal)
        val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
        val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }
        val bankTotal = suiteState.bankAccounts.sumOf { it.balanceMinor }

        val rows = listOf(
            listOf("4000", "Gross Sales Revenue", "Income", "-", fmt(totalRev)),
            listOf("4050", "Less: Sales Returns & Credit Notes", "Contra-Income", fmt(totalRefunded), "-"),
            listOf("5000", "Less: Cost of Goods Sold (COGS)", "Direct Cost", fmt(adjustedCogs), "-"),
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
            totalsRow = listOf("NET P&L", "Net Profit / (Loss)", if (netProfit >= 0) "PROFIT" else "LOSS", fmt(expenseTotal + adjustedCogs + totalRefunded), fmt(netProfit)),
            rightAlignedColumns = setOf(3, 4)
        )
    }

    fun buildExpensesLedgerTable(
        expenses: List<Expense>,
        currency: String,
        timezone: String,
        dateFormat: String,
        isSwahili: Boolean = false
    ): LedgerTableData {
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val sorted = expenses.sortedWith(
            compareByDescending<Expense> { it.createdAt?.seconds ?: 0L }
                .thenByDescending { it.expenseDateIso }
        )
        val totalMinor = sorted.sumOf { it.amountMinor }
        val totalTaxMinor = sorted.sumOf { if (it.taxEnabled) it.taxMinor.coerceAtLeast(0L) else 0L }
        val distinctCategories = sorted.map { it.category.ifBlank { ExpenseCategoryCatalog.OPERATIONS } }.distinct().size
        val rows = sorted.map { exp ->
            val dateLabel = exp.expenseDateIso.takeIf { it.isNotBlank() }
                ?: MoneyFormatter.formatTimestamp(exp.createdAt, timezone, dateFormat)
            val taxLabel = if (exp.taxEnabled && exp.taxMinor > 0L) fmt(exp.taxMinor) else "-"
            listOf(
                dateLabel,
                exp.expenseNumber.ifBlank { "-" },
                exp.firmName.ifBlank { "-" },
                exp.title,
                ExpenseCategoryCatalog.displayLabel(exp.category, isSwahili),
                exp.paymentMethod,
                taxLabel,
                fmt(exp.amountMinor)
            )
        }
        return LedgerTableData(
            title = if (isSwahili) "Taarifa ya Matumizi ya Biashara" else "Business Expenses Register",
            subtitle = if (isSwahili)
                "Vocha ${sorted.size} • Makundi $distinctCategories • Sarafu: $currency"
            else
                "${sorted.size} expense vouchers • $distinctCategories categories • Currency: $currency",
            kpis = listOf(
                (if (isSwahili) "Vocha" else "Vouchers") to "${sorted.size}",
                (if (isSwahili) "Makundi" else "Categories") to "$distinctCategories",
                (if (isSwahili) "Kodi / VAT" else "Tax / VAT") to fmt(totalTaxMinor),
                (if (isSwahili) "Jumla ya Matumizi" else "Total Expenses") to fmt(totalMinor)
            ),
            headers = if (isSwahili)
                listOf("Tarehe", "Namba #", "Mpokeaji / Duka", "Maelezo", "Kundi", "Malipo", "Kodi", "Kiasi")
            else
                listOf("Date", "Voucher #", "Vendor / Firm", "Description", "Category", "Method", "Tax", "Amount"),
            rows = rows,
            totalsRow = listOf("TOTAL", "${sorted.size}", "", "", "", "", fmt(totalTaxMinor), fmt(totalMinor)),
            rightAlignedColumns = setOf(6, 7)
        )
    }

    private val shortMonthsEn = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val shortMonthsSw = listOf(
        "Jan", "Feb", "Mac", "Apr", "Mei", "Jun",
        "Jul", "Ago", "Sep", "Okt", "Nov", "Des"
    )

    private fun safeAddMinor(a: Long, b: Long): Long =
        BigDecimal.valueOf(a).add(BigDecimal.valueOf(b))
            .coerceIn(BigDecimal.valueOf(Long.MIN_VALUE / 2), BigDecimal.valueOf(Long.MAX_VALUE / 2))
            .toLong()

    private fun formatBpsPercent(bps: Int, showPlus: Boolean = false): String {
        val absBps = kotlin.math.abs(bps)
        val whole = absBps / 100
        val tenth = (absBps % 100) / 10
        val sign = when {
            bps < 0 -> "-"
            showPlus && bps > 0 -> "+"
            else -> ""
        }
        return "$sign$whole.$tenth%"
    }

    /**
     * Groups completed sales into calendar-day or calendar-month buckets in [timezoneId]
     * using exact integer minor-unit arithmetic. Unpaid credit sales are tracked separately
     * from collected revenue and returned sellable COGS is deducted from cost of goods sold.
     * Results are returned newest-first, with unknown timestamps placed last.
     */
    fun aggregateSalesByPeriod(
        sales: List<Sale>,
        refunds: List<space.altavox.domain.model.RefundRecord>,
        granularity: SalesPeriodGranularity,
        timezoneId: String = "Africa/Dar_es_Salaam",
        dateFormat: String = "DD/MM/YYYY",
        isSwahili: Boolean = false
    ): List<SalesPeriodSummary> {
        val eligible = sales.filter { it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED") }
        if (eligible.isEmpty()) return emptyList()

        val zone = runCatching { ZoneId.of(timezoneId.ifBlank { "Africa/Dar_es_Salaam" }) }
            .getOrElse { ZoneId.systemDefault() }
        val dayPattern = when (dateFormat.uppercase(Locale.US)) {
            "MM/DD/YYYY" -> "MM/dd/yyyy"
            "YYYY-MM-DD" -> "yyyy-MM-dd"
            else -> "dd/MM/yyyy"
        }
        val dayFormatter = DateTimeFormatter.ofPattern(dayPattern, Locale.US)

        data class BucketKey(val key: String, val label: String)
        val grouped = linkedMapOf<BucketKey, MutableList<Sale>>()
        for (sale in eligible) {
            val ts = sale.createdAt
            val bucket = if (ts != null) {
                val zdt = Instant.ofEpochSecond(ts.seconds, ts.nanoseconds.toLong()).atZone(zone)
                when (granularity) {
                    SalesPeriodGranularity.DAILY -> {
                        val localDate = zdt.toLocalDate()
                        BucketKey(localDate.toString(), localDate.format(dayFormatter))
                    }
                    SalesPeriodGranularity.MONTHLY -> {
                        val ym = YearMonth.from(zdt)
                        val monthName = if (isSwahili) shortMonthsSw[ym.monthValue - 1] else shortMonthsEn[ym.monthValue - 1]
                        BucketKey(ym.toString(), "$monthName ${ym.year}")
                    }
                }
            } else {
                BucketKey("0000-00-00", if (isSwahili) "Haijulikani" else "Unknown")
            }
            grouped.getOrPut(bucket) { mutableListOf() }.add(sale)
        }

        // Compute ascending chronologically so changeBpsVsPrevious reflects the preceding active period.
        val sortedAsc = grouped.entries.sortedBy { it.key.key }
        var previousNetMinor: Long? = null
        val summariesAsc = sortedAsc.map { (bucket, list) ->
            var gross = 0L
            var discount = 0L
            var tax = 0L
            var refunded = 0L
            var net = 0L
            var collected = 0L
            var creditUnpaid = 0L
            var rawCogs = 0L
            var units = 0L
            val saleIds = HashSet<String>(list.size)

            for (s in list) {
                if (s.id.isNotBlank()) saleIds.add(s.id)
                gross = safeAddMinor(gross, s.totalMinor)
                discount = safeAddMinor(discount, s.discountMinor.coerceAtLeast(0L))
                tax = safeAddMinor(tax, s.taxMinor.coerceAtLeast(0L))
                val saleRefunded = s.refundedMinor.coerceIn(0L, s.totalMinor.coerceAtLeast(0L))
                refunded = safeAddMinor(refunded, saleRefunded)
                val saleNet = (s.totalMinor - saleRefunded).coerceAtLeast(0L)
                net = safeAddMinor(net, saleNet)
                val saleUnpaid = CustomerDebtEngine.saleUnpaidMinor(s).coerceIn(0L, saleNet)
                creditUnpaid = safeAddMinor(creditUnpaid, saleUnpaid)
                collected = safeAddMinor(collected, (saleNet - saleUnpaid).coerceAtLeast(0L))
                rawCogs = safeAddMinor(rawCogs, s.costOfGoodsMinor.coerceAtLeast(0L))
                for (item in s.items) {
                    val qtyLong = (item["qty"] as? Number)?.toLong()?.coerceAtLeast(0L)
                        ?: (item["qtyDecimal"] as? String)?.toBigDecimalOrNull()
                            ?.setScale(0, RoundingMode.HALF_UP)?.toLong()?.coerceAtLeast(0L)
                        ?: 0L
                    units = safeAddMinor(units, qtyLong)
                }
            }

            val cogsReturned = if (saleIds.isEmpty()) 0L else PosCalculator.cogsReturnedMinor(refunds, saleIds)
            val adjustedCogs = (rawCogs - cogsReturned).coerceAtLeast(0L)
            val profit = PosCalculator.grossProfit(gross, rawCogs, refunded, cogsReturned)
            val count = list.size
            val avgBasket = if (count > 0) {
                BigDecimal.valueOf(net)
                    .divide(BigDecimal.valueOf(count.toLong()), 0, RoundingMode.HALF_UP)
                    .toLong()
            } else {
                0L
            }
            val marginBps = if (net > 0L) {
                BigDecimal.valueOf(profit)
                    .multiply(BigDecimal(10_000L))
                    .divide(BigDecimal.valueOf(net), 0, RoundingMode.HALF_UP)
                    .coerceIn(BigDecimal(-100_000), BigDecimal(100_000))
                    .toInt()
            } else {
                0
            }
            val changeBps = if (bucket.key != "0000-00-00" && previousNetMinor != null && previousNetMinor!! > 0L) {
                BigDecimal.valueOf(net - previousNetMinor!!)
                    .multiply(BigDecimal(10_000L))
                    .divide(BigDecimal.valueOf(previousNetMinor!!), 0, RoundingMode.HALF_UP)
                    .coerceIn(BigDecimal(-999_900), BigDecimal(999_900))
                    .toInt()
            } else {
                null
            }
            if (bucket.key != "0000-00-00") {
                previousNetMinor = net
            }

            SalesPeriodSummary(
                periodKey = bucket.key,
                label = bucket.label,
                receiptsCount = count,
                unitsSold = units,
                grossSalesMinor = gross,
                discountMinor = discount,
                taxMinor = tax,
                refundedMinor = refunded,
                netSalesMinor = net,
                collectedMinor = collected,
                creditUnpaidMinor = creditUnpaid,
                cogsMinor = adjustedCogs,
                grossProfitMinor = profit,
                avgBasketMinor = avgBasket,
                marginBps = marginBps,
                changeBpsVsPrevious = changeBps
            )
        }

        return summariesAsc.sortedByDescending { it.periodKey }
    }

    private fun buildPeriodSalesReport(
        type: BusinessReportType,
        granularity: SalesPeriodGranularity,
        completedSales: List<Sale>,
        refunds: List<space.altavox.domain.model.RefundRecord>,
        currency: String,
        timezoneId: String,
        dateFormat: String,
        isSwahili: Boolean
    ): BusinessReportResult {
        val fmt = { minor: Long -> MoneyFormatter.format(minor, currency) }
        val summaries = aggregateSalesByPeriod(
            sales = completedSales,
            refunds = refunds,
            granularity = granularity,
            timezoneId = timezoneId,
            dateFormat = dateFormat,
            isSwahili = isSwahili
        )
        val isDaily = granularity == SalesPeriodGranularity.DAILY
        val totalBills = summaries.sumOf { it.receiptsCount }
        val totalUnits = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.unitsSold) }
        val totalGross = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.grossSalesMinor) }
        val totalDiscount = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.discountMinor) }
        val totalRefunds = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.refundedMinor) }
        val totalNet = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.netSalesMinor) }
        val totalCollected = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.collectedMinor) }
        val totalCredit = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.creditUnpaidMinor) }
        val totalTax = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.taxMinor) }
        val totalProfit = summaries.fold(0L) { acc, s -> safeAddMinor(acc, s.grossProfitMinor) }
        val overallAvgBill = if (totalBills > 0) {
            BigDecimal.valueOf(totalNet).divide(BigDecimal.valueOf(totalBills.toLong()), 0, RoundingMode.HALF_UP).toLong()
        } else 0L
        val overallAvgPeriod = if (summaries.isNotEmpty()) {
            BigDecimal.valueOf(totalNet).divide(BigDecimal.valueOf(summaries.size.toLong()), 0, RoundingMode.HALF_UP).toLong()
        } else 0L
        val overallMarginBps = if (totalNet > 0L) {
            BigDecimal.valueOf(totalProfit)
                .multiply(BigDecimal(10_000L))
                .divide(BigDecimal.valueOf(totalNet), 0, RoundingMode.HALF_UP)
                .coerceIn(BigDecimal(-100_000), BigDecimal(100_000))
                .toInt()
        } else 0
        val bestPeriod = summaries.maxByOrNull { it.netSalesMinor }

        val headers = if (isSwahili) {
            listOf(
                if (isDaily) "Tarehe" else "Mwezi",
                "Risiti",
                "Idadi",
                "Mauzo Ghafi",
                "Punguzo",
                "Marejesho",
                "Mauzo Halisi",
                "Imekusanywa",
                "Deni / Mkopo",
                "Kodi / VAT",
                "Faida Ghafi",
                "Wastani/Bili",
                "Mwelekeo"
            )
        } else {
            listOf(
                if (isDaily) "Date" else "Month",
                "Bills",
                "Units",
                "Gross Sales",
                "Discounts",
                "Refunds",
                "Net Sales",
                "Collected",
                "Credit Due",
                "VAT / Tax",
                "Gross Profit",
                "Avg Bill",
                "Trend"
            )
        }

        val rows = summaries.map { s ->
            val trendLabel = s.changeBpsVsPrevious?.let { formatBpsPercent(it, showPlus = true) } ?: "—"
            listOf(
                s.label,
                s.receiptsCount.toString(),
                s.unitsSold.toString(),
                fmt(s.grossSalesMinor),
                if (s.discountMinor > 0L) fmt(s.discountMinor) else "-",
                if (s.refundedMinor > 0L) fmt(s.refundedMinor) else "-",
                fmt(s.netSalesMinor),
                fmt(s.collectedMinor),
                if (s.creditUnpaidMinor > 0L) fmt(s.creditUnpaidMinor) else "-",
                fmt(s.taxMinor),
                fmt(s.grossProfitMinor),
                fmt(s.avgBasketMinor),
                trendLabel
            )
        }

        val totalsRow = if (summaries.isEmpty()) {
            emptyList()
        } else {
            listOf(
                if (isSwahili) "JUMLA (${summaries.size})" else "TOTAL (${summaries.size})",
                totalBills.toString(),
                totalUnits.toString(),
                fmt(totalGross),
                fmt(totalDiscount),
                fmt(totalRefunds),
                fmt(totalNet),
                fmt(totalCollected),
                fmt(totalCredit),
                fmt(totalTax),
                fmt(totalProfit),
                fmt(overallAvgBill),
                formatBpsPercent(overallMarginBps)
            )
        }

        val periodUnitEn = if (isDaily) "day(s)" else "month(s)"
        val periodUnitSw = if (isDaily) "siku" else "mwezi/miezi"
        val subtitle = if (isSwahili) {
            "${summaries.size} $periodUnitSw • risiti $totalBills • idadi $totalUnits • Saa: $timezoneId"
        } else {
            "${summaries.size} $periodUnitEn • $totalBills receipts • $totalUnits units • TZ: $timezoneId"
        }

        val kpis = if (isSwahili) {
            listOf(
                "Mauzo Halisi" to fmt(totalNet),
                "Zilizokusanywa" to fmt(totalCollected),
                "Madeni ya Mauzo" to fmt(totalCredit),
                "Faida Ghafi" to "${fmt(totalProfit)} (${formatBpsPercent(overallMarginBps)})",
                (if (isDaily) "Wastani / Siku" else "Wastani / Mwezi") to fmt(overallAvgPeriod),
                (if (isDaily) "Siku Bora" else "Mwezi Bora") to (bestPeriod?.let { "${it.label} • ${fmt(it.netSalesMinor)}" } ?: "—")
            )
        } else {
            listOf(
                "Net Sales" to fmt(totalNet),
                "Collected" to fmt(totalCollected),
                "Credit / Unpaid" to fmt(totalCredit),
                "Gross Profit" to "${fmt(totalProfit)} (${formatBpsPercent(overallMarginBps)})",
                (if (isDaily) "Avg / Day" else "Avg / Month") to fmt(overallAvgPeriod),
                (if (isDaily) "Best Day" else "Best Month") to (bestPeriod?.let { "${it.label} • ${fmt(it.netSalesMinor)}" } ?: "—")
            )
        }

        val printableHeader = if (isSwahili) {
            "Mauzo Halisi: ${fmt(totalNet)} | Zilizokusanywa: ${fmt(totalCollected)} | Madeni: ${fmt(totalCredit)}"
        } else {
            "Net Sales: ${fmt(totalNet)} | Collected: ${fmt(totalCollected)} | Credit Due: ${fmt(totalCredit)}"
        }
        val printableLines = buildList {
            add(printableHeader)
            rows.take(40).forEach { add(it.joinToString(" | ")) }
            if (totalsRow.isNotEmpty()) add(totalsRow.joinToString(" | "))
        }

        return BusinessReportResult(
            type = type,
            title = if (isSwahili) type.titleSw else type.titleEn,
            subtitle = subtitle,
            kpis = kpis,
            headers = headers,
            rows = rows,
            totalsRow = totalsRow,
            rightAlignedColumns = (1..12).toSet(),
            printableLines = printableLines
        )
    }
}

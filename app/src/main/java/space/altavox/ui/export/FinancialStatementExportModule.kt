package space.altavox.ui.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.Supplier
import space.altavox.domain.reports.UniversalReportBuilder
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Scope selector for Firestore -> Excel (.xlsx) and Financial Statement PDF exports.
 */
enum class ExportReportSelection {
    ALL,
    SALES,
    INVENTORY,
    LEDGER,
    FINANCIAL_STATEMENTS
}

/**
 * Snapshot of stored Firestore collections (or active workspace mirror) consumed by
 * [FinancialStatementExportModule] to render IAS-1 / GAAP financial statements and registers.
 */
data class StoredTransactionsSnapshot(
    val business: Business,
    val branchName: String = "All Branches",
    val branchFilterId: String? = null,
    val sales: List<Sale> = emptyList(),
    val refunds: List<RefundRecord> = emptyList(),
    val products: List<Product> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val journalEntries: List<JournalEntry> = emptyList(),
    val ledgerAccounts: List<LedgerAccount> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val purchases: List<PurchaseOrder> = emptyList(),
    val otherIncomes: List<OtherIncome> = emptyList(),
    val bankAccounts: List<BankAccount> = emptyList(),
    val cashSessions: List<CashSession> = emptyList(),
    val fetchedFromCloud: Boolean = true,
    val exportedAtEpochMs: Long = System.currentTimeMillis()
)

data class FinancialStatementSection(
    val code: String,
    val title: String,
    val subtitle: String,
    val kpis: List<Pair<String, String>> = emptyList(),
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalsRow: List<String> = emptyList(),
    val rightAlignedColumns: Set<Int> = emptySet(),
    val sectionRowIndices: Set<Int> = emptySet()
)

/**
 * Dedicated PDF & Excel (.xlsx) financial statement and accounting ledger generator.
 * Converts stored transactions and double-entry journal postings into industry-standard
 * Income Statements, Balance Sheets, Trial Balances, General Ledgers, Sales Registers,
 * and Inventory Valuation reports.
 */
object FinancialStatementExportModule {

    fun buildAllSheets(
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): List<ExcelSheetData> {
        val sections = buildFinancialSections(snapshot, selection)
        return sections.map { sec ->
            ExcelSheetData(
                sheetName = sec.title,
                title = sec.title,
                subtitle = sec.subtitle,
                kpis = sec.kpis,
                headers = sec.headers,
                rows = sec.rows,
                totalsRow = sec.totalsRow,
                rightAlignedColumns = sec.rightAlignedColumns,
                sectionRowIndices = sec.sectionRowIndices,
                freezeHeader = true
            )
        }
    }

    fun buildWorkbookBytes(
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): ByteArray {
        val bizName = snapshot.business.name.ifBlank { AppBrand.APP_NAME }
        val sheets = buildAllSheets(snapshot, selection)
        return ExcelWorkbookExporter.buildWorkbookBytes(
            sheets = sheets,
            businessName = bizName,
            businessLogoBase64 = snapshot.business.logoBase64,
            accentColorHex = snapshot.business.invoiceAccentColorHex
        )
    }

    fun writeWorkbookToUri(
        context: Context,
        uri: Uri,
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): Result<Unit> {
        val bizName = snapshot.business.name.ifBlank { AppBrand.APP_NAME }
        val sheets = buildAllSheets(snapshot, selection)
        return ExcelWorkbookExporter.writeWorkbookToUri(
            context = context,
            uri = uri,
            sheets = sheets,
            businessName = bizName,
            businessLogoBase64 = snapshot.business.logoBase64,
            accentColorHex = snapshot.business.invoiceAccentColorHex
        )
    }

    fun buildFinancialSections(
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): List<FinancialStatementSection> {
        val currency = snapshot.business.currency.ifBlank { "TZS" }
        val tz = snapshot.business.timezone.ifBlank { TimeZone.getDefault().id }
        val dateFmt = snapshot.business.dateFormat.ifBlank { "DD/MM/YYYY" }
        val branchScopedSales = snapshot.sales.filter {
            snapshot.branchFilterId.isNullOrBlank() || it.branchId == snapshot.branchFilterId
        }
        val branchScopedExpenses = snapshot.expenses.filter {
            snapshot.branchFilterId.isNullOrBlank() || it.branchId == snapshot.branchFilterId
        }
        val branchSaleIds = branchScopedSales.mapTo(mutableSetOf()) { it.id }
        val branchScopedRefunds = snapshot.refunds.filter { it.saleId in branchSaleIds }
        val branchScopedProducts = snapshot.products.filter {
            snapshot.branchFilterId.isNullOrBlank() || it.branchId.isBlank() || it.branchId == snapshot.branchFilterId
        }
        val branchScopedMovements = snapshot.stockMovements.filter {
            snapshot.branchFilterId.isNullOrBlank() || it.branchId.isBlank() || it.branchId == snapshot.branchFilterId
        }
        val branchScopedJournals = snapshot.journalEntries.filter {
            snapshot.branchFilterId.isNullOrBlank() || it.branchId.isBlank() || it.branchId == snapshot.branchFilterId
        }

        val sections = mutableListOf<FinancialStatementSection>()
        val sourceBadge = if (snapshot.fetchedFromCloud) "Firestore Live Snapshot" else "Synced Workspace Snapshot"
        val periodLabel = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(snapshot.exportedAtEpochMs))

        if (selection == ExportReportSelection.ALL || selection == ExportReportSelection.FINANCIAL_STATEMENTS) {
            sections += buildIncomeStatementSection(
                sales = branchScopedSales,
                refunds = branchScopedRefunds,
                expenses = branchScopedExpenses,
                otherIncomes = snapshot.otherIncomes,
                currency = currency,
                sourceBadge = sourceBadge,
                periodLabel = periodLabel
            )
            sections += buildBalanceSheetSection(
                snapshot = snapshot,
                sales = branchScopedSales,
                products = branchScopedProducts,
                expenses = branchScopedExpenses,
                journalEntries = branchScopedJournals,
                currency = currency,
                sourceBadge = sourceBadge,
                periodLabel = periodLabel
            )
        }

        if (selection == ExportReportSelection.ALL ||
            selection == ExportReportSelection.LEDGER ||
            selection == ExportReportSelection.FINANCIAL_STATEMENTS
        ) {
            sections += buildTrialBalanceSection(
                accounts = snapshot.ledgerAccounts,
                journalEntries = branchScopedJournals,
                currency = currency,
                sourceBadge = sourceBadge,
                periodLabel = periodLabel
            )
            sections += buildGeneralLedgerSection(
                journalEntries = branchScopedJournals,
                currency = currency,
                timezone = tz,
                dateFormat = dateFmt,
                sourceBadge = sourceBadge
            )
        }

        if (selection == ExportReportSelection.ALL || selection == ExportReportSelection.SALES) {
            sections += buildSalesReportSection(
                sales = branchScopedSales,
                currency = currency,
                timezone = tz,
                dateFormat = dateFmt,
                branchName = snapshot.branchName,
                sourceBadge = sourceBadge
            )
        }

        if (selection == ExportReportSelection.ALL || selection == ExportReportSelection.INVENTORY) {
            sections += buildInventoryReportSection(
                products = branchScopedProducts,
                currency = currency,
                branchName = snapshot.branchName,
                sourceBadge = sourceBadge
            )
            sections += buildStockMovementSection(
                movements = branchScopedMovements,
                timezone = tz,
                dateFormat = dateFmt,
                sourceBadge = sourceBadge
            )
        }

        return sections
    }

    private fun buildIncomeStatementSection(
        sales: List<Sale>,
        refunds: List<RefundRecord>,
        expenses: List<Expense>,
        otherIncomes: List<OtherIncome>,
        currency: String,
        sourceBadge: String,
        periodLabel: String
    ): FinancialStatementSection {
        val fmt = { m: Long -> MoneyFormatter.format(m, currency) }
        val completed = sales.filter { it.status != "QUOTATION" }
        val grossSales = completed.sumOf { it.totalMinor }
        val salesTax = completed.sumOf { it.taxMinor }
        val returnsMinor = completed.sumOf { it.refundedMinor }
        val netSalesExTax = (grossSales - returnsMinor - salesTax).coerceAtLeast(0L)
        val cogs = completed.sumOf { it.costOfGoodsMinor }
        val cogsReturned = PosCalculator.cogsReturnedMinor(refunds)
        val adjustedCogs = (cogs - cogsReturned).coerceAtLeast(0L)
        val grossProfit = PosCalculator.grossProfit(grossSales, cogs, returnsMinor, cogsReturned)
        val grossMarginPct = if (grossSales > 0L) (grossProfit * 100.0 / grossSales) else 0.0
        val otherIncomeTotal = otherIncomes.sumOf { it.amountMinor }
        val totalOperatingExpense = expenses.sumOf { it.amountMinor }
        val netIncome = PosCalculator.netProfit(grossProfit + otherIncomeTotal, totalOperatingExpense)
        val netMarginPct = if (grossSales > 0L) (netIncome * 100.0 / grossSales) else 0.0

        val rows = mutableListOf<List<String>>()
        val sectionIndices = mutableSetOf<Int>()

        fun addHeading(code: String, heading: String) {
            sectionIndices.add(rows.size)
            rows += listOf(code, heading, "SECTION", "", "")
        }

        addHeading("4000", "OPERATING REVENUE")
        rows += listOf("4010", "Gross Sales Invoiced (Incl. Tax)", "Revenue", fmt(grossSales), "")
        rows += listOf("4020", "Less: Sales Returns & Credit Notes", "Contra-Revenue", "(${fmt(returnsMinor)})", "")
        rows += listOf("2100", "Less: Output VAT / Sales Tax Collected", "Tax Deduction", "(${fmt(salesTax)})", "")
        rows += listOf("", "Net Sales Revenue (Excl. Tax)", "Subtotal", "", fmt(netSalesExTax))

        addHeading("5000", "COST OF GOODS SOLD")
        rows += listOf("5010", "Direct Cost of Merchandise Sold (COGS)", "Direct Cost", "(${fmt(adjustedCogs)})", "")
        rows += listOf("", "Gross Profit (${String.format(Locale.US, "%.1f%%", grossMarginPct)} Margin)", "Subtotal", "", fmt(grossProfit))

        if (otherIncomeTotal > 0L || otherIncomes.isNotEmpty()) {
            addHeading("4100", "OTHER OPERATING INCOME")
            otherIncomes.groupBy { it.category.ifBlank { "Other Income" } }.forEach { (cat, list) ->
                rows += listOf("4110", cat, "Non-Sales Income", fmt(list.sumOf { it.amountMinor }), "")
            }
            rows += listOf("", "Total Other Income", "Subtotal", "", fmt(otherIncomeTotal))
        }

        addHeading("6000", "OPERATING EXPENSES")
        val groupedExpenses = expenses.groupBy { it.category.ifBlank { "Operations" } }
            .entries
            .sortedByDescending { e -> e.value.sumOf { it.amountMinor } }
        if (groupedExpenses.isEmpty()) {
            rows += listOf("6010", "No Operating Expenses Recorded", "Expense", fmt(0L), "")
        } else {
            groupedExpenses.forEach { (cat, list) ->
                rows += listOf("6010", "$cat (${list.size} vouchers)", "Expense", "(${fmt(list.sumOf { it.amountMinor })})", "")
            }
        }
        rows += listOf("", "Total Operating Expenses", "Subtotal", "", "(${fmt(totalOperatingExpense)})")

        return FinancialStatementSection(
            code = "INCOME_STATEMENT",
            title = "Income Statement",
            subtitle = "Statement of Profit or Loss (IAS 1 Format) | $sourceBadge | As of $periodLabel | $currency",
            kpis = listOf(
                "Gross Sales" to fmt(grossSales),
                "Gross Profit" to fmt(grossProfit),
                "Operating Expenses" to fmt(totalOperatingExpense),
                "Net Profit" to fmt(netIncome)
            ),
            headers = listOf("Acct Code", "Line Item / Particulars", "Classification", "Sub-Amount ($currency)", "Total ($currency)"),
            rows = rows,
            totalsRow = listOf(
                "NET",
                "Net Profit / (Loss) for Period (${String.format(Locale.US, "%.1f%%", netMarginPct)} Net Margin)",
                if (netIncome >= 0L) "PROFIT" else "LOSS",
                "",
                fmt(netIncome)
            ),
            rightAlignedColumns = setOf(3, 4),
            sectionRowIndices = sectionIndices
        )
    }

    private fun buildBalanceSheetSection(
        snapshot: StoredTransactionsSnapshot,
        sales: List<Sale>,
        products: List<Product>,
        expenses: List<Expense>,
        journalEntries: List<JournalEntry>,
        currency: String,
        sourceBadge: String,
        periodLabel: String
    ): FinancialStatementSection {
        val fmt = { m: Long -> MoneyFormatter.format(m, currency) }
        val trialBalance = AccountingEngine.computeTrialBalance(snapshot.ledgerAccounts, journalEntries)
        val ledgerBs = AccountingEngine.computeBalanceSheet(trialBalance)

        // If double-entry journal postings exist, prioritize ledger balances; also provide operational asset reconciliation
        val hasJournalPostings = journalEntries.isNotEmpty()
        val cashDrawerMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "1010" }?.netBalanceMinor ?: 0L
        } else {
            snapshot.cashSessions.firstOrNull { it.status == "OPEN" }?.expectedClosingMinor ?: 0L
        }
        val bankMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "1020" }?.netBalanceMinor ?: 0L
        } else {
            snapshot.bankAccounts.sumOf { it.balanceMinor }
        }
        val chequesMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "1025" }?.netBalanceMinor ?: 0L
        } else 0L
        val arMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "1200" }?.netBalanceMinor ?: 0L
        } else {
            snapshot.customers.sumOf { it.outstandingBalanceMinor }
        }
        val inventoryMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "1300" }?.netBalanceMinor ?: 0L
        } else {
            products.sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor.coerceAtLeast(0L) }
        }

        val totalAssets = if (hasJournalPostings) ledgerBs.totalAssetsMinor else (cashDrawerMinor + bankMinor + arMinor + inventoryMinor)

        val apMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "2010" }?.netBalanceMinor ?: 0L
        } else {
            snapshot.suppliers.sumOf { it.outstandingBalanceMinor }
        }
        val vatMinor = if (hasJournalPostings) {
            trialBalance.firstOrNull { it.accountCode == "2100" }?.netBalanceMinor ?: 0L
        } else {
            sales.filter { it.status != "QUOTATION" }.sumOf { it.taxMinor }
        }
        val totalLiabilities = if (hasJournalPostings) ledgerBs.totalLiabilitiesMinor else (apMinor + vatMinor)

        val retainedEarnings = if (hasJournalPostings) {
            ledgerBs.retainedEarningsMinor
        } else {
            // Operational balancing capital / retained earnings when no ledger postings exist yet
            val completed = sales.filter { it.status != "QUOTATION" }
            PosCalculator.netProfit(
                PosCalculator.grossProfit(
                    completed.sumOf { it.totalMinor },
                    completed.sumOf { it.costOfGoodsMinor },
                    completed.sumOf { it.refundedMinor },
                    PosCalculator.cogsReturnedMinor(
                        snapshot.refunds.filter { refund -> completed.any { it.id == refund.saleId } }
                    )
                ) + snapshot.otherIncomes.sumOf { it.amountMinor },
                expenses.sumOf { it.amountMinor }
            )
        }
        val totalLiabAndEquity = if (hasJournalPostings) ledgerBs.totalLiabilitiesAndEquityMinor else (totalLiabilities + retainedEarnings)
        val isBalanced = if (hasJournalPostings) ledgerBs.isBalanced else (totalAssets == totalLiabAndEquity)

        val rows = mutableListOf<List<String>>()
        val sectionIndices = mutableSetOf<Int>()
        fun addHeading(code: String, title: String) {
            sectionIndices.add(rows.size)
            rows += listOf(code, title, "SECTION", "", "")
        }

        addHeading("1000", "ASSETS")
        rows += listOf("1010", "Cash on Hand & Open Drawer", "Current Asset", fmt(cashDrawerMinor), "")
        rows += listOf("1020", "Bank & Mobile Money Clearing", "Current Asset", fmt(bankMinor), "")
        if (chequesMinor != 0L) {
            rows += listOf("1025", "Cheques in Hand / Clearing", "Current Asset", fmt(chequesMinor), "")
        }
        rows += listOf("1200", "Accounts Receivable (Customers)", "Current Asset", fmt(arMinor), "")
        rows += listOf("1300", "Inventory Asset (Cost Valuation)", "Current Asset", fmt(inventoryMinor), "")
        rows += listOf("", "Total Assets", "Total Assets", "", fmt(totalAssets))

        addHeading("2000", "LIABILITIES & EQUITY")
        rows += listOf("2010", "Accounts Payable (Suppliers)", "Current Liability", fmt(apMinor), "")
        rows += listOf("2100", "Output VAT / Tax Payable", "Current Liability", fmt(vatMinor), "")
        rows += listOf("", "Total Liabilities", "Subtotal", "", fmt(totalLiabilities))
        rows += listOf("3000", "Retained Earnings (Net P&L + Capital)", "Equity", fmt(retainedEarnings), "")
        rows += listOf("", "Total Liabilities & Equity", "Total L+E", "", fmt(totalLiabAndEquity))

        return FinancialStatementSection(
            code = "BALANCE_SHEET",
            title = "Balance Sheet",
            subtitle = "Statement of Financial Position | $sourceBadge | As of $periodLabel | $currency",
            kpis = listOf(
                "Total Assets" to fmt(totalAssets),
                "Total Liabilities" to fmt(totalLiabilities),
                "Retained Equity" to fmt(retainedEarnings),
                "Equation Check" to if (isBalanced) "BALANCED" else "VARIANCE"
            ),
            headers = listOf("Acct Code", "Statement Line Item", "Group", "Sub-Amount ($currency)", "Total ($currency)"),
            rows = rows,
            totalsRow = listOf(
                "CHECK",
                if (isBalanced) "Assets Equal Liabilities + Equity" else "Operational Assets vs L+E Delta",
                if (isBalanced) "BALANCED" else "DELTA",
                "",
                fmt(totalAssets - totalLiabAndEquity)
            ),
            rightAlignedColumns = setOf(3, 4),
            sectionRowIndices = sectionIndices
        )
    }

    private fun buildTrialBalanceSection(
        accounts: List<LedgerAccount>,
        journalEntries: List<JournalEntry>,
        currency: String,
        sourceBadge: String,
        periodLabel: String
    ): FinancialStatementSection {
        val fmt = { m: Long -> MoneyFormatter.format(m, currency) }
        val tb = AccountingEngine.computeTrialBalance(accounts, journalEntries)
        val totalDr = tb.sumOf { it.debitTotalMinor }
        val totalCr = tb.sumOf { it.creditTotalMinor }
        val rows = tb.map { row ->
            listOf(
                row.accountCode,
                row.accountName,
                row.accountType,
                fmt(row.debitTotalMinor),
                fmt(row.creditTotalMinor),
                fmt(row.netBalanceMinor)
            )
        }
        return FinancialStatementSection(
            code = "TRIAL_BALANCE",
            title = "Trial Balance",
            subtitle = "${tb.size} Chart of Accounts | $sourceBadge | As of $periodLabel | $currency",
            kpis = listOf(
                "Total Debit (DR)" to fmt(totalDr),
                "Total Credit (CR)" to fmt(totalCr),
                "Out of Balance" to fmt(totalDr - totalCr),
                "Status" to if (totalDr == totalCr) "BALANCED" else "UNBALANCED"
            ),
            headers = listOf("Code", "Account Name", "Type", "Debit (DR)", "Credit (CR)", "Net Balance"),
            rows = rows,
            totalsRow = listOf(
                "TOTAL",
                "${tb.size} Accounts",
                if (totalDr == totalCr) "BALANCED" else "UNBALANCED",
                fmt(totalDr),
                fmt(totalCr),
                fmt(totalDr - totalCr)
            ),
            rightAlignedColumns = setOf(3, 4, 5)
        )
    }

    private fun buildGeneralLedgerSection(
        journalEntries: List<JournalEntry>,
        currency: String,
        timezone: String,
        dateFormat: String,
        sourceBadge: String
    ): FinancialStatementSection {
        val table = UniversalReportBuilder.buildGeneralLedgerTable(
            journalEntries = journalEntries,
            selectedAccountCode = "ALL",
            currency = currency,
            timezone = timezone,
            dateFormat = dateFormat
        )
        return FinancialStatementSection(
            code = "GENERAL_LEDGER",
            title = "General Ledger",
            subtitle = "${table.rows.size} double-entry postings | $sourceBadge | $currency",
            kpis = table.kpis,
            headers = table.headers,
            rows = table.rows,
            totalsRow = table.totalsRow,
            rightAlignedColumns = table.rightAlignedColumns
        )
    }

    private fun buildSalesReportSection(
        sales: List<Sale>,
        currency: String,
        timezone: String,
        dateFormat: String,
        branchName: String,
        sourceBadge: String
    ): FinancialStatementSection {
        val fmt = { m: Long -> MoneyFormatter.format(m, currency) }
        val sorted = sales.sortedByDescending { it.createdAt?.seconds ?: 0L }
        var sumSub = 0L
        var sumDisc = 0L
        var sumTax = 0L
        var sumTot = 0L
        var sumPaid = 0L
        var sumRef = 0L
        var sumCogs = 0L

        val rows = sorted.map { s ->
            sumSub += s.subtotalMinor
            sumDisc += s.discountMinor
            sumTax += s.taxMinor
            sumTot += s.totalMinor
            sumPaid += s.paidMinor
            sumRef += s.refundedMinor
            sumCogs += s.costOfGoodsMinor
            val margin = s.totalMinor - s.refundedMinor - s.costOfGoodsMinor
            listOf(
                MoneyFormatter.formatTimestamp(s.createdAt, timezone, dateFormat = dateFormat),
                s.receiptNumber,
                s.customerName.ifBlank { "Walk-in" },
                s.cashierName.ifBlank { "-" },
                s.paymentSummary.ifBlank { "CASH" },
                s.status,
                fmt(s.subtotalMinor),
                fmt(s.discountMinor),
                fmt(s.taxMinor),
                fmt(s.totalMinor),
                fmt(s.paidMinor),
                fmt(s.refundedMinor),
                fmt(s.costOfGoodsMinor),
                fmt(margin)
            )
        }

        val totalMargin = sumTot - sumRef - sumCogs
        return FinancialStatementSection(
            code = "SALES_REPORT",
            title = "Sales Report",
            subtitle = "${sorted.size} Invoices | Branch: $branchName | $sourceBadge | $currency",
            kpis = listOf(
                "Transactions" to "${sorted.size}",
                "Gross Sales" to fmt(sumTot),
                "Tax Collected" to fmt(sumTax),
                "Gross Margin" to fmt(totalMargin)
            ),
            headers = listOf(
                "Date", "Receipt #", "Customer", "Cashier", "Payment",
                "Status", "Subtotal", "Discount", "Tax/VAT", "Total",
                "Paid", "Refunded", "COGS", "Gross Margin"
            ),
            rows = rows,
            totalsRow = listOf(
                "TOTAL", "${sorted.size} Bills", "", "", "", "",
                fmt(sumSub), fmt(sumDisc), fmt(sumTax), fmt(sumTot),
                fmt(sumPaid), fmt(sumRef), fmt(sumCogs), fmt(totalMargin)
            ),
            rightAlignedColumns = setOf(6, 7, 8, 9, 10, 11, 12, 13)
        )
    }

    private fun buildInventoryReportSection(
        products: List<Product>,
        currency: String,
        branchName: String,
        sourceBadge: String
    ): FinancialStatementSection {
        val fmt = { m: Long -> MoneyFormatter.format(m, currency) }
        val sorted = products.sortedBy { it.name.lowercase(Locale.US) }
        var totalUnits = 0L
        var totalCostVal = 0L
        var totalRetailVal = 0L

        val rows = sorted.map { p ->
            val stock = p.stockQty.coerceAtLeast(0L)
            val costVal = stock * p.purchasePriceMinor
            val retailVal = stock * p.sellingPriceMinor
            val marginVal = retailVal - costVal
            totalUnits += stock
            totalCostVal += costVal
            totalRetailVal += retailVal
            val status = when {
                p.isQuarantined -> "QUARANTINED"
                stock <= 0L -> "OUT OF STOCK"
                stock <= p.minStockLevel -> "LOW STOCK"
                else -> "IN STOCK"
            }
            listOf(
                p.sku,
                p.barcode.ifBlank { "-" },
                p.name,
                p.category.ifBlank { "General" },
                p.unit.ifBlank { "Pcs" },
                "$stock",
                "${p.minStockLevel}",
                status,
                fmt(p.purchasePriceMinor),
                fmt(p.sellingPriceMinor),
                fmt(costVal),
                fmt(retailVal),
                fmt(marginVal),
                p.batchNumber.ifBlank { "-" },
                p.expiryDateIso.ifBlank { "-" }
            )
        }

        val totalMargin = totalRetailVal - totalCostVal
        return FinancialStatementSection(
            code = "INVENTORY_REPORT",
            title = "Inventory Report",
            subtitle = "${sorted.size} SKUs | Branch: $branchName | $sourceBadge | $currency",
            kpis = listOf(
                "Active SKUs" to "${sorted.size}",
                "Total Units" to "$totalUnits",
                "Stock Cost Value" to fmt(totalCostVal),
                "Stock Retail Value" to fmt(totalRetailVal)
            ),
            headers = listOf(
                "SKU", "Barcode", "Product Name", "Category", "Unit",
                "On Hand", "Min Stock", "Status", "Unit Cost", "Sell Price",
                "Cost Value", "Retail Value", "Margin Value", "Batch #", "Expiry"
            ),
            rows = rows,
            totalsRow = listOf(
                "TOTAL", "", "${sorted.size} SKUs", "", "",
                "$totalUnits", "", "", "", "",
                fmt(totalCostVal), fmt(totalRetailVal), fmt(totalMargin), "", ""
            ),
            rightAlignedColumns = setOf(5, 6, 8, 9, 10, 11, 12)
        )
    }

    private fun buildStockMovementSection(
        movements: List<StockMovement>,
        timezone: String,
        dateFormat: String,
        sourceBadge: String
    ): FinancialStatementSection {
        val sorted = movements.sortedByDescending { it.createdAt?.seconds ?: 0L }
        var totalIn = 0L
        var totalOut = 0L
        val rows = sorted.map { m ->
            val qIn = if (m.quantityDelta > 0L) m.quantityDelta else 0L
            val qOut = if (m.quantityDelta < 0L) -m.quantityDelta else 0L
            totalIn += qIn
            totalOut += qOut
            listOf(
                MoneyFormatter.formatTimestamp(m.createdAt, timezone, dateFormat = dateFormat),
                m.productName.ifBlank { m.productId },
                m.type,
                if (qIn > 0L) "+$qIn" else "-",
                if (qOut > 0L) "-$qOut" else "-",
                "${m.newQty}",
                m.reason.ifBlank { m.referenceId }
            )
        }
        return FinancialStatementSection(
            code = "STOCK_LEDGER",
            title = "Stock Movement Ledger",
            subtitle = "${rows.size} stock audit movements | $sourceBadge",
            kpis = listOf(
                "Movements" to "${rows.size}",
                "Total In (+)" to "+$totalIn",
                "Total Out (-)" to "-$totalOut"
            ),
            headers = listOf("Date", "Product", "Type", "In (+)", "Out (-)", "Closing Qty", "Ref / Reason"),
            rows = rows,
            totalsRow = listOf("TOTAL", "${rows.size} Entries", "", "+$totalIn", "-$totalOut", "", ""),
            rightAlignedColumns = setOf(3, 4, 5)
        )
    }

    /**
     * Generates a multi-section A4 Landscape Financial Statements & Accounting Ledgers PDF
     * using Android [PdfDocument], with automatic pure-Kotlin multi-page PDF fallback for JVM tests.
     */
    fun writeFinancialStatementsPacketPdfToUri(
        context: Context,
        uri: Uri,
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): Result<Unit> {
        return try {
            val bytes = buildFinancialStatementsPacketPdfBytes(snapshot, selection)
            val outStream = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val target = File(uri.path!!)
                target.parentFile?.mkdirs()
                target.outputStream()
            } else {
                context.contentResolver.openOutputStream(uri)
                    ?: error("Unable to open output stream for $uri")
            }
            outStream.use { it.write(bytes) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildFinancialStatementsPacketPdfBytes(
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): ByteArray {
        val sections = buildFinancialSections(snapshot, selection)
        val bizName = snapshot.business.name.ifBlank { AppBrand.APP_NAME }
        val currency = snapshot.business.currency.ifBlank { "TZS" }
        val meta = buildString {
            append("Currency: $currency | Branch: ${snapshot.branchName}")
            snapshot.business.address.takeIf { it.isNotBlank() }?.let { append(" | $it") }
            snapshot.business.phone.takeIf { it.isNotBlank() }?.let { append(" | Tel: $it") }
            snapshot.business.tinNumber.takeIf { it.isNotBlank() }?.let { append(" | TIN: $it") }
            snapshot.business.vatNumber.takeIf { it.isNotBlank() }?.let { append(" | VAT: $it") }
            snapshot.business.fiscalPeriodLabel.takeIf { it.isNotBlank() }?.let { append(" | $it") }
        }

        val androidPdfResult = runCatching {
            val templateStyle = UniversalInvoiceTemplateStyle.fromCode(snapshot.business.invoiceTemplateStyle)
            val logoBitmap = if (snapshot.business.showLogoOnReceipt) {
                UniversalInvoiceTemplateEngine.decodeLogoBitmap(snapshot.business)
            } else null
            val brandColor = UniversalInvoiceTemplateEngine.resolveAccentColorInt(snapshot.business, templateStyle)
            val secBannerTint = UniversalInvoiceTemplateEngine.tintColorInt(brandColor, 0.14f)
            val kpiTint = UniversalInvoiceTemplateEngine.tintColorInt(brandColor, 0.09f)

            val doc = PdfDocument()
            try {
                val pageW = 842 // A4 Landscape width in points
                val pageH = 595 // A4 Landscape height in points
                val margin = 28f
                val contentW = pageW - (margin * 2f)

                val bannerBg = Paint().apply { color = brandColor; style = Paint.Style.FILL }
                val accentStroke = Paint().apply { color = brandColor; style = Paint.Style.STROKE; strokeWidth = 1.5f }
                val secBannerBg = Paint().apply { color = secBannerTint; style = Paint.Style.FILL }
                val thBg = Paint().apply { color = brandColor; style = Paint.Style.FILL }
                val zebraBg = Paint().apply { color = android.graphics.Color.rgb(248, 250, 252); style = Paint.Style.FILL }
                val totalBg = Paint().apply { color = android.graphics.Color.rgb(226, 232, 240); style = Paint.Style.FILL }
                val kpiBg = Paint().apply { color = kpiTint; style = Paint.Style.FILL }
                val borderPaint = Paint().apply {
                    color = android.graphics.Color.rgb(203, 213, 225)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f
                }
                val rulePaint = Paint().apply {
                    color = brandColor
                    style = Paint.Style.STROKE
                    strokeWidth = 1.3f
                }
                val bannerTitlePaint = Paint().apply { color = android.graphics.Color.WHITE; textSize = 13.5f; isFakeBoldText = true }
                val bannerSubPaint = Paint().apply { color = android.graphics.Color.rgb(226, 232, 240); textSize = 8f }
                val secTitlePaint = Paint().apply { color = brandColor; textSize = 11.5f; isFakeBoldText = true }
                val thTextPaint = Paint().apply { color = android.graphics.Color.WHITE; textSize = 8f; isFakeBoldText = true }
                val cellTextPaint = Paint().apply { color = android.graphics.Color.rgb(15, 23, 42); textSize = 7.8f }
                val boldCellPaint = Paint().apply { color = android.graphics.Color.rgb(15, 23, 42); textSize = 8f; isFakeBoldText = true }
                val kpiLabelPaint = Paint().apply { color = android.graphics.Color.rgb(71, 85, 105); textSize = 7.2f }
                val kpiValPaint = Paint().apply { color = brandColor; textSize = 9.5f; isFakeBoldText = true }
                val footerPaint = Paint().apply { color = android.graphics.Color.rgb(100, 116, 139); textSize = 7.5f }

                fun clip(text: String, paint: Paint, maxPx: Float): String {
                    if (paint.measureText(text) <= maxPx) return text
                    var len = text.length
                    while (len > 1 && paint.measureText(text.substring(0, len) + "..") > maxPx) len--
                    return if (len <= 1) text.take(1) else text.substring(0, len) + ".."
                }

                val sigLabel = snapshot.business.invoiceSignatureLabel.ifBlank { "Authorized Signatory" }
                val bizFooterNote = snapshot.business.receiptFooter.takeIf { it.isNotBlank() }?.let { " | $it" }.orEmpty()
                val footerLineText = "$bizName | ${AppBrand.FOOTER_LINE}$bizFooterNote | $sigLabel"

                var pageNum = 0
                var page: PdfDocument.Page? = null
                var canvas: android.graphics.Canvas? = null
                var y = 0f
                val maxBottomY = pageH - 30f

                fun startNewPage(sectionHeader: String): Float {
                    page?.let { p ->
                        canvas?.drawText(
                            clip("$footerLineText | Page $pageNum", footerPaint, contentW),
                            margin,
                            pageH - 12f,
                            footerPaint
                        )
                        doc.finishPage(p)
                    }
                    pageNum++
                    val newPage = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    page = newPage
                    val c = newPage.canvas
                    canvas = c
                    UniversalInvoiceTemplateEngine.drawTemplateFrame(
                        canvas = c,
                        pageWidth = pageW,
                        pageHeight = pageH,
                        style = templateStyle,
                        accentPaint = bannerBg,
                        accentStroke = accentStroke,
                        borderPaint = borderPaint
                    )
                    c.drawRoundRect(RectF(margin, margin, margin + contentW, margin + 44f), 5f, 5f, bannerBg)
                    var textStartX = margin + 10f
                    if (logoBitmap != null) {
                        val logoDst = RectF(margin + 8f, margin + 5f, margin + 42f, margin + 39f)
                        UniversalInvoiceTemplateEngine.drawCircularLogo(c, logoBitmap, logoDst, borderPaint)
                        textStartX = margin + 50f
                    }
                    val availW = (margin + contentW - 10f) - textStartX
                    c.drawText(clip("$bizName — $sectionHeader", bannerTitlePaint, availW), textStartX, margin + 18f, bannerTitlePaint)
                    c.drawText(clip(meta, bannerSubPaint, availW), textStartX, margin + 33f, bannerSubPaint)
                    return margin + 54f
                }

                sections.forEach { sec ->
                    y = if (page == null) {
                        startNewPage(sec.title)
                    } else if (y + 130f > maxBottomY) {
                        startNewPage(sec.title)
                    } else {
                        y + 12f
                    }

                    val c0 = canvas!!
                    // Section heading + subtitle
                    c0.drawText(sec.title.uppercase(Locale.US), margin, y + 10f, secTitlePaint)
                    c0.drawText(clip(sec.subtitle, footerPaint, contentW), margin, y + 21f, footerPaint)
                    y += 28f

                    // Section KPI strip
                    if (sec.kpis.isNotEmpty()) {
                        val shown = sec.kpis.take(4)
                        val gap = 6f
                        val boxW = (contentW - gap * (shown.size - 1)) / shown.size.toFloat()
                        val boxH = 30f
                        shown.forEachIndexed { idx, (k, v) ->
                            val bx = margin + idx * (boxW + gap)
                            c0.drawRect(bx, y, bx + boxW, y + boxH, kpiBg)
                            c0.drawRect(bx, y, bx + boxW, y + boxH, borderPaint)
                            c0.drawText(clip(k, kpiLabelPaint, boxW - 8f), bx + 5f, y + 10f, kpiLabelPaint)
                            c0.drawText(clip(v, kpiValPaint, boxW - 8f), bx + 5f, y + 23f, kpiValPaint)
                        }
                        y += boxH + 8f
                    }

                    val colCount = sec.headers.size.coerceAtLeast(1)
                    val weights = FloatArray(colCount) { col ->
                        maxOf(
                            sec.headers.getOrElse(col) { "" }.length,
                            sec.rows.take(50).maxOfOrNull { it.getOrElse(col) { "" }.length } ?: 0,
                            sec.totalsRow.getOrElse(col) { "" }.length
                        ).coerceIn(5, 28).toFloat()
                    }
                    val sumW = weights.sum().coerceAtLeast(1f)
                    val colWidths = FloatArray(colCount) { col -> (weights[col] / sumW) * contentW }

                    fun drawTableHeaders(c: android.graphics.Canvas, topY: Float): Float {
                        val rh = 20f
                        c.drawRect(margin, topY, margin + contentW, topY + rh, thBg)
                        var x = margin
                        for (col in 0 until colCount) {
                            val w = colWidths[col]
                            val lbl = clip(sec.headers[col].uppercase(Locale.US), thTextPaint, w - 8f)
                            if (col in sec.rightAlignedColumns) {
                                c.drawText(lbl, x + w - 4f - thTextPaint.measureText(lbl), topY + 13f, thTextPaint)
                            } else {
                                c.drawText(lbl, x + 4f, topY + 13f, thTextPaint)
                            }
                            c.drawRect(x, topY, x + w, topY + rh, borderPaint)
                            x += w
                        }
                        return topY + rh
                    }

                    y = drawTableHeaders(canvas!!, y)
                    val rowH = 17f

                    val renderRows = if (sec.rows.isEmpty()) {
                        listOf(List(colCount) { idx -> if (idx == 0) "No records recorded" else "" })
                    } else sec.rows

                    renderRows.forEachIndexed { rIdx, row ->
                        if (y + rowH > maxBottomY) {
                            y = startNewPage("${sec.title} (cont.)")
                            y = drawTableHeaders(canvas!!, y)
                        }
                        val curCanvas = canvas!!
                        val isSectionBand = rIdx in sec.sectionRowIndices
                        when {
                            isSectionBand -> curCanvas.drawRect(margin, y, margin + contentW, y + rowH, secBannerBg)
                            rIdx % 2 == 1 -> curCanvas.drawRect(margin, y, margin + contentW, y + rowH, zebraBg)
                        }
                        val paintToUse = if (isSectionBand) boldCellPaint else cellTextPaint
                        var x = margin
                        for (col in 0 until colCount) {
                            val w = colWidths[col]
                            val txt = clip(row.getOrElse(col) { "" }, paintToUse, w - 8f)
                            if (col in sec.rightAlignedColumns) {
                                curCanvas.drawText(txt, x + w - 4f - paintToUse.measureText(txt), y + 12f, paintToUse)
                            } else {
                                curCanvas.drawText(txt, x + 4f, y + 12f, paintToUse)
                            }
                            curCanvas.drawRect(x, y, x + w, y + rowH, borderPaint)
                            x += w
                        }
                        y += rowH
                    }

                    if (sec.totalsRow.isNotEmpty()) {
                        val th = 20f
                        if (y + th + 4f > maxBottomY) {
                            y = startNewPage("${sec.title} (Totals)")
                            y = drawTableHeaders(canvas!!, y)
                        }
                        val curCanvas = canvas!!
                        curCanvas.drawRect(margin, y, margin + contentW, y + th, totalBg)
                        var x = margin
                        for (col in 0 until colCount) {
                            val w = colWidths[col]
                            val txt = clip(sec.totalsRow.getOrElse(col) { "" }, boldCellPaint, w - 8f)
                            if (col in sec.rightAlignedColumns) {
                                curCanvas.drawText(txt, x + w - 4f - boldCellPaint.measureText(txt), y + 13f, boldCellPaint)
                            } else {
                                curCanvas.drawText(txt, x + 4f, y + 13f, boldCellPaint)
                            }
                            curCanvas.drawRect(x, y, x + w, y + th, borderPaint)
                            x += w
                        }
                        curCanvas.drawLine(margin, y, margin + contentW, y, rulePaint)
                        curCanvas.drawLine(margin, y + th, margin + contentW, y + th, rulePaint)
                        curCanvas.drawLine(margin, y + th + 2f, margin + contentW, y + th + 2f, rulePaint)
                        y += th + 6f
                    }
                }

                page?.let { p ->
                    canvas?.drawText(
                        clip("$footerLineText | Page $pageNum", footerPaint, contentW),
                        margin,
                        pageH - 12f,
                        footerPaint
                    )
                    doc.finishPage(p)
                }

                val baos = ByteArrayOutputStream()
                doc.writeTo(baos)
                baos.toByteArray()
            } finally {
                runCatching { logoBitmap?.recycle() }
                runCatching { doc.close() }
            }
        }

        return androidPdfResult.getOrElse { err ->
            val msg = err.message.orEmpty()
            val isJvmStub = err is IllegalStateException ||
                err is UnsatisfiedLinkError ||
                (err is RuntimeException && (msg.contains("not mocked", ignoreCase = true) || msg.contains("Stub", ignoreCase = true)))
            if (isJvmStub) {
                buildMultiPageAsciiAccountingPdf(bizName, meta, sections)
            } else {
                throw err
            }
        }
    }

    private fun buildMultiPageAsciiAccountingPdf(
        businessName: String,
        meta: String,
        sections: List<FinancialStatementSection>
    ): ByteArray {
        fun pdfEsc(raw: String): String = buildString {
            for (ch in raw) {
                val c = if (ch.code in 32..126) ch else ' '
                if (c == '\\' || c == '(' || c == ')') append('\\')
                append(c)
            }
        }

        val allLines = mutableListOf<String>()
        allLines += "$businessName — FINANCIAL STATEMENTS & ACCOUNTING LEDGERS"
        allLines += meta
        allLines += "=".repeat(88)
        sections.forEach { sec ->
            allLines += ""
            allLines += "[${sec.code}] ${sec.title.uppercase(Locale.US)}"
            allLines += sec.subtitle
            if (sec.kpis.isNotEmpty()) {
                allLines += sec.kpis.joinToString(" | ") { "${it.first}: ${it.second}" }
            }
            allLines += "-".repeat(88)
            allLines += sec.headers.joinToString(" | ")
            allLines += "-".repeat(88)
            sec.rows.forEach { r -> allLines += r.joinToString(" | ") }
            if (sec.totalsRow.isNotEmpty()) {
                allLines += "=".repeat(88)
                allLines += sec.totalsRow.joinToString(" | ")
            }
        }

        val linesPerPage = 44
        val pagesLines = allLines.chunked(linesPerPage).ifEmpty { listOf(listOf(businessName)) }
        val pageCount = pagesLines.size

        // Objects: 1=Catalog, 2=Pages, 3=Font, then per page i: Page=(4 + 2*i), Content=(5 + 2*i)
        val out = ByteArrayOutputStream()
        val offsets = mutableListOf<Int>()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))

        writeAscii("%PDF-1.4\n")
        offsets.add(out.size())
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        val kidsRefs = (0 until pageCount).joinToString(" ") { "${4 + it * 2} 0 R" }
        offsets.add(out.size())
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kidsRefs] /Count $pageCount >>\nendobj\n")

        offsets.add(out.size())
        writeAscii("3 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>\nendobj\n")

        pagesLines.forEachIndexed { idx, chunk ->
            val pageObjId = 4 + idx * 2
            val contentObjId = pageObjId + 1
            val stream = buildString {
                var y = 556f
                chunk.forEachIndexed { lineIdx, line ->
                    val sz = if (idx == 0 && lineIdx == 0) 11 else 8
                    append("BT\n/F1 $sz Tf\n32 $y Td\n(${pdfEsc(line.take(125))}) Tj\nET\n")
                    y -= 11.5f
                }
                append("BT\n/F1 7 Tf\n32 18 Td\n(${pdfEsc("${AppBrand.APP_NAME} | Page ${idx + 1} of $pageCount")}) Tj\nET\n")
            }
            val streamBytes = stream.toByteArray(Charsets.US_ASCII)

            offsets.add(out.size())
            writeAscii("$pageObjId 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentObjId 0 R >>\nendobj\n")

            offsets.add(out.size())
            writeAscii("$contentObjId 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n")
            out.write(streamBytes)
            writeAscii("\nendstream\nendobj\n")
        }

        val xrefPos = out.size()
        writeAscii("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { off ->
            writeAscii(off.toString().padStart(10, '0') + " 00000 n \n")
        }
        writeAscii("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        return out.toByteArray()
    }
}

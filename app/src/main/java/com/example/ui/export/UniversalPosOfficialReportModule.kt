package com.example.ui.export

import com.example.domain.model.AppBrand
import com.example.domain.finance.MoneyFormatter
import java.lang.reflect.Modifier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Official Universal POS workbook layout.
 *
 * Keeps the existing financial statement calculations as the source of truth while
 * adding the operational registers and export-control sheets expected in the
 * Universal POS Official Reports Template v1.0.
 */
object UniversalPosOfficialReportModule {
    private const val TEMPLATE_VERSION = "1.0"

    fun buildAllSheets(
        snapshot: StoredTransactionsSnapshot,
        selection: ExportReportSelection = ExportReportSelection.ALL
    ): List<ExcelSheetData> {
        val currency = snapshot.business.currency.ifBlank { "TZS" }
        val exportedAt = Date(snapshot.exportedAtEpochMs)
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(snapshot.business.timezone.ifBlank { TimeZone.getDefault().id })
        }
        val allFinancialSections = FinancialStatementExportModule.buildFinancialSections(
            snapshot,
            ExportReportSelection.ALL
        )
        val sectionByTitle = allFinancialSections.associateBy { it.title }

        val sales = branchScoped(snapshot.sales, snapshot.branchFilterId)
        val expenses = branchScoped(snapshot.expenses, snapshot.branchFilterId)
        val products = branchScoped(snapshot.products, snapshot.branchFilterId, allowBlankBranch = true)
        val movements = branchScoped(snapshot.stockMovements, snapshot.branchFilterId, allowBlankBranch = true)
        val journals = branchScoped(snapshot.journalEntries, snapshot.branchFilterId, allowBlankBranch = true)

        val period = listOfNotNull(
            minEpoch(sales + expenses + journals + movements)?.let { dateFormat.format(Date(it)) },
            maxEpoch(sales + expenses + journals + movements)?.let { dateFormat.format(Date(it)) }
        ).let { if (it.size == 2) "${it[0]} — ${it[1]}" else "All available records" }

        val sheets = mutableListOf<ExcelSheetData>()
        sheets += sheet(
            "Report Cover",
            "UNIVERSAL POS | OFFICIAL REPORTS",
            "Official system-generated reporting workbook",
            listOf("Field", "Value"),
            listOf(
                listOf("Organisation", snapshot.business.name),
                listOf("Business ID", snapshot.business.id),
                listOf("Business Type", snapshot.business.businessType),
                listOf("Industry Profiles", snapshot.business.industryProfiles.joinToString(", ")),
                listOf("Country", snapshot.business.country),
                listOf("Business Address", snapshot.business.address),
                listOf("Business Phone", snapshot.business.phone),
                listOf("TIN Number", snapshot.business.tinNumber),
                listOf("VAT Number", snapshot.business.vatNumber),
                listOf("Branch Scope", snapshot.branchName),
                listOf("Branch ID", snapshot.branchFilterId ?: "ALL"),
                listOf("Reporting Period", period),
                listOf("Fiscal Period", snapshot.business.fiscalPeriodLabel),
                listOf("Currency", currency),
                listOf("Base Currency", snapshot.business.baseCurrency),
                listOf("Tax Rate", "${snapshot.business.taxRateBps / 100.0}%"),
                listOf("Timezone", snapshot.business.timezone),
                listOf("Date Format", snapshot.business.dateFormat),
                listOf("Brand Accent", snapshot.business.invoiceAccentColorHex),
                listOf("Invoice Template", snapshot.business.invoiceTemplateStyle),
                listOf("Business Logo", if (snapshot.business.logoBase64.isNotBlank()) "Uploaded and embedded in workbook" else "Not uploaded — business initials branding used"),
                listOf("Receipt Logo Enabled", snapshot.business.showLogoOnReceipt.toString()),
                listOf("QR on Receipt", snapshot.business.showQrOnReceipt.toString()),
                listOf("Invoice Tax Table", snapshot.business.invoiceShowTaxTable.toString()),
                listOf("Invoice Amount in Words", snapshot.business.invoiceShowAmountInWords.toString()),
                listOf("Invoice Party Balance", snapshot.business.invoiceShowPartyBalance.toString()),
                listOf("Invoice Signature Label", snapshot.business.invoiceSignatureLabel),
                listOf("Printer Width (mm)", snapshot.business.printerWidthMm.toString()),
                listOf("Receipt Header Note", snapshot.business.receiptHeaderNote),
                listOf("Receipt Footer", snapshot.business.receiptFooter),
                listOf("Invoice Bank Details", snapshot.business.invoiceBankDetails),
                listOf("Invoice Terms", snapshot.business.invoiceTermsAndConditions),
                listOf("Export Source", if (snapshot.fetchedFromCloud) "Firestore cloud snapshot" else "Synced workspace snapshot"),
                listOf("Exported At", dateFormat.format(exportedAt)),
                listOf("Template Version", TEMPLATE_VERSION),
                listOf("Application", AppBrand.APP_NAME),
                listOf("Developer", "Altavox Technologies"),
                listOf("Website", "https://altavox.space")
            )
        )
        sheets += sheet(
            "Export Guide",
            "EXPORT GUIDE & CONTROL CHECKLIST",
            "Review these controls before relying on exported figures",
            listOf("Step", "Required action"),
            listOf(
                listOf("1. Scope", "Confirm business, branch, reporting period and currency"),
                listOf("2. Completeness", "Confirm the export source and verify that the latest sync completed"),
                listOf("3. Sales", "Reconcile sales, refunds, discounts and payment totals against POS transactions"),
                listOf("4. Inventory", "Reconcile stock on hand and stock movements against a physical count"),
                listOf("5. Accounting", "Review journal entries, trial balance and financial statements"),
                listOf("6. Exceptions", "Investigate missing, duplicated, unverified or pending records"),
                listOf("7. Approval", "Have an authorised manager review and approve the report"),
                listOf("8. Security", "Store exports securely; they may contain customer and financial information"),
                listOf("9. Branding", "Upload a separate logo for each business under Settings > Business OS > Business Logo & Brand Identity; saved branding is applied automatically to exports"),
                listOf("10. Permissions", "Only authorised workspace members should generate, approve or distribute financial exports"),
                listOf("11. Limitations", "A report is a snapshot at export time, not a live connection to the POS")
            )
        )

        val completedSales = sales.filter { it.status != "QUOTATION" }
        val grossSales = completedSales.sumOf { it.totalMinor }
        val refunds = completedSales.sumOf { it.refundedMinor }
        val totalExpenses = expenses.sumOf { it.amountMinor }
        val stockValue = products.sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor.coerceAtLeast(0L) }
        val grossProfit = completedSales.sumOf { it.totalMinor - it.costOfGoodsMinor - it.refundedMinor }
        val netProfit = grossProfit - totalExpenses
        val fmt: (Long) -> String = { MoneyFormatter.format(it, currency) }
        sheets += sheet(
            "Executive Dashboard",
            "EXECUTIVE DASHBOARD",
            "Operational snapshot | $period | ${snapshot.branchName}",
            listOf("Metric", "Value"),
            listOf(
                listOf("Completed Sales", completedSales.size.toString()),
                listOf("Gross Sales", fmt(grossSales)),
                listOf("Refunds", fmt(refunds)),
                listOf("Net Sales After Refunds", fmt(grossSales - refunds)),
                listOf("Operating Expenses", fmt(totalExpenses)),
                listOf("Indicative Gross Profit", fmt(grossProfit)),
                listOf("Indicative Net Result", fmt(netProfit)),
                listOf("Products in Catalogue", products.size.toString()),
                listOf("Inventory Cost Valuation", fmt(stockValue)),
                listOf("Stock Movement Records", movements.size.toString()),
                listOf("Journal Entries", journals.size.toString()),
                listOf("Data Source", if (snapshot.fetchedFromCloud) "Cloud snapshot" else "Local synced snapshot")
            )
        )

        fun sectionSheet(title: String, outputName: String) {
            val section = sectionByTitle[title]
            if (section == null) {
                sheets += sheet(outputName, outputName.uppercase(Locale.US), "No section data available", listOf("Status"), listOf(listOf("Not available")))
            } else {
                sheets += ExcelSheetData(
                    sheetName = outputName,
                    title = section.title,
                    subtitle = section.subtitle,
                    kpis = section.kpis,
                    headers = section.headers,
                    rows = section.rows,
                    totalsRow = section.totalsRow,
                    rightAlignedColumns = section.rightAlignedColumns,
                    sectionRowIndices = section.sectionRowIndices,
                    freezeHeader = true
                )
            }
        }
        sectionSheet("Sales Report", "Sales Report")
        sectionSheet("Inventory Report", "Inventory Report")
        sectionSheet("Stock Movement Ledger", "Stock Movement Ledger")
        sectionSheet("Income Statement", "Income Statement")
        sectionSheet("Balance Sheet", "Balance Sheet")
        sectionSheet("Trial Balance", "Trial Balance")
        sectionSheet("General Ledger", "General Ledger")

        sheets += sheet(
            "Field Dictionary",
            "FIELD DICTIONARY",
            "Common exported field meanings; exact fields depend on enabled modules",
            listOf("Field", "Definition"),
            listOf(
                listOf("businessId", "Unique business/workspace identifier"),
                listOf("branchId", "Branch identifier associated with a record"),
                listOf("createdAt", "Record creation timestamp"),
                listOf("totalMinor", "Transaction total stored in the currency's minor unit"),
                listOf("refundedMinor", "Amount refunded, stored in minor units"),
                listOf("amountMinor", "Monetary amount stored in minor units"),
                listOf("stockQty", "Recorded stock quantity"),
                listOf("purchasePriceMinor", "Unit purchase cost stored in minor units"),
                listOf("status", "Current lifecycle or verification status"),
                listOf("memberUids", "Workspace member access identifiers")
            )
        )

        sheets += reflectedSheet("Chart of Accounts", "CHART OF ACCOUNTS", snapshot.ledgerAccounts)
        sheets += reflectedSheet("Journal Entries", "JOURNAL ENTRIES", journals)
        sheets += reflectedSheet("Sales Register", "SALES REGISTER", sales)
        sheets += reflectedSheet("Expense Register", "EXPENSE REGISTER", expenses)
        sheets += reflectedSheet("Inventory Master", "INVENTORY MASTER", products)
        sheets += reflectedSheet("Stock Movements", "STOCK MOVEMENTS", movements)
        sheets += reflectedSheet("Bank Reconciliation", "BANK RECONCILIATION", snapshot.bankAccounts)
        sheets += combinedReceivablesPayables(snapshot)

        // The official template always has a stable 19-tab structure. The selection
        // remains in the API for compatibility with existing callers; the official
        // workbook intentionally preserves all registers for audit/reconciliation.
        return sheets.take(19)
    }

    private fun combinedReceivablesPayables(snapshot: StoredTransactionsSnapshot): ExcelSheetData {
        val receivables = snapshot.customers.map { "CUSTOMER" to it }
        val payables = snapshot.suppliers.map { "SUPPLIER" to it }
        val all = receivables + payables
        val fields = fieldsFor(all.map { it.second })
        val headers = listOf("recordType") + fields
        val rows = all.map { (type, value) -> listOf(type) + fields.map { readField(value, it) } }
        return ExcelSheetData(
            sheetName = "Receivables & Payables",
            title = "RECEIVABLES & PAYABLES",
            subtitle = "Customer receivables and supplier payables | ${snapshot.branchName}",
            headers = headers.ifEmpty { listOf("recordType", "status") },
            rows = rows.ifEmpty { listOf(listOf("No customer or supplier records")) },
            freezeHeader = true
        )
    }

    private fun reflectedSheet(name: String, title: String, values: List<Any>): ExcelSheetData {
        val fields = fieldsFor(values)
        val headers = fields.ifEmpty { listOf("status") }
        val rows = values.map { value -> fields.map { readField(value, it) } }
            .ifEmpty { listOf(listOf("No records available")) }
        return ExcelSheetData(
            sheetName = name,
            title = title,
            subtitle = "Universal POS operational register | records: ${values.size}",
            headers = headers,
            rows = rows,
            freezeHeader = true
        )
    }

    private fun fieldsFor(values: List<Any>): List<String> {
        return values.firstOrNull()?.let { value ->
            generateSequence(value.javaClass) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .filterNot { Modifier.isStatic(it.modifiers) || it.isSynthetic || it.name.startsWith("$") }
                .map { it.name }
                .distinct()
                .take(24)
                .toList()
        } ?: emptyList()
    }

    private fun readField(value: Any, name: String): String {
        return try {
            val field = generateSequence(value.javaClass) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .firstOrNull { it.name == name } ?: return ""
            field.isAccessible = true
            val raw = field.get(value) ?: return ""
            when (raw) {
                is String, is Number, is Boolean -> raw.toString()
                is Date -> SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(raw)
                is Collection<*> -> "Count: ${raw.size}"
                is Map<*, *> -> "Entries: ${raw.size}"
                else -> raw.toString().take(500)
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun branchScoped(values: List<Any>, branchId: String?, allowBlankBranch: Boolean = false): List<Any> {
        if (branchId.isNullOrBlank()) return values
        return values.filter { value ->
            val field = generateSequence(value.javaClass) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .firstOrNull { it.name == "branchId" }
            if (field == null) true else {
                field.isAccessible = true
                val valueBranch = field.get(value)?.toString().orEmpty()
                valueBranch == branchId || (allowBlankBranch && valueBranch.isBlank())
            }
        }
    }

    private fun minEpoch(values: List<Any>): Long? = values.mapNotNull { epochOf(it) }.minOrNull()
    private fun maxEpoch(values: List<Any>): Long? = values.mapNotNull { epochOf(it) }.maxOrNull()

    private fun epochOf(value: Any): Long? {
        return try {
            val field = generateSequence(value.javaClass) { it.superclass }
                .flatMap { it.declaredFields.asSequence() }
                .firstOrNull { it.name == "createdAt" } ?: return null
            field.isAccessible = true
            val timestamp = field.get(value) ?: return null
            val seconds = timestamp.javaClass.methods.firstOrNull { it.name == "getSeconds" && it.parameterCount == 0 }
            (seconds?.invoke(timestamp) as? Number)?.toLong()?.times(1000L)
        } catch (_: Exception) {
            null
        }
    }

    private fun sheet(
        name: String,
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>
    ) = ExcelSheetData(
        sheetName = name,
        title = title,
        subtitle = subtitle,
        headers = headers,
        rows = rows,
        freezeHeader = true
    )
}

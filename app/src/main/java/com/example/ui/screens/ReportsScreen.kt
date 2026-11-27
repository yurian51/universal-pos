package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.export.FirestoreExportSummary
import com.example.domain.finance.MoneyFormatter
import com.example.domain.finance.PosCalculator
import com.example.domain.model.Business
import com.example.domain.model.Customer
import com.example.domain.model.PosPermission
import com.example.domain.model.Supplier
import com.example.domain.reports.UniversalReportBuilder
import com.example.domain.reports.BusinessReportType
import com.example.ui.PosUiState
import com.example.ui.BusinessSuiteUiState
import com.example.ui.components.HybridExportToolbar
import com.example.ui.components.PosPageHeader
import com.example.ui.components.ProfessionalLedgerTable
import com.example.ui.export.ExcelSheetData
import com.example.ui.export.ExcelWorkbookExporter
import com.example.ui.export.ExportReportSelection
import com.example.ui.export.FinancialStatementExportModule
import com.example.ui.export.ReceiptAndExportHelper
import com.example.ui.export.StoredTransactionsSnapshot
import com.example.ui.theme.LocalPosColors
import java.util.Calendar
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState = BusinessSuiteUiState(),
    initialReportKey: String? = null,
    onExportFirestoreWorkbook: ((Uri, ExportReportSelection, String?, (Result<FirestoreExportSummary>) -> Unit) -> Unit)? = null,
    onExportFinancialStatementsPdf: ((Uri, ExportReportSelection, String?, (Result<FirestoreExportSummary>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    if (!state.hasPermission(PosPermission.VIEW_REPORTS)) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Access Denied", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("VIEW_REPORTS permission is required.", color = posColors.mutedText)
        }
        return
    }

    val currency = state.activeBusiness?.currency ?: "TZS"
    val bizName = state.activeBusiness?.name ?: "Universal POS"
    val bizMeta = buildString {
        append("Currency: $currency")
        state.activeBranch?.let { append(" | Branch: ${it.name}") }
        state.activeBusiness?.tinNumber?.takeIf { it.isNotBlank() }?.let { append(" | TIN: $it") }
        state.activeBusiness?.vatNumber?.takeIf { it.isNotBlank() }?.let { append(" | VAT: $it") }
    }

    var dateRange by remember { mutableStateOf("MONTH") } // TODAY, 7D, MONTH, ALL
    var branchFilter by remember { mutableStateOf("ALL") }
    var methodFilter by remember { mutableStateOf("ALL") }
    var partyFilterKey by remember { mutableStateOf("ALL") }
    var productFilterId by remember { mutableStateOf("ALL") }
    var itemCategoryFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var reportCatalogQuery by remember { mutableStateOf("") }
    var balanceSheetTab by remember { mutableIntStateOf(0) } // 0=All, 1=Assets, 2=Liabilities & Equity
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedReportType by remember { mutableStateOf(BusinessReportType.DAY_BOOK) }
    androidx.compose.runtime.LaunchedEffect(initialReportKey) {
        if (!initialReportKey.isNullOrBlank()) {
            val match = BusinessReportType.entries.firstOrNull { it.name.equals(initialReportKey, ignoreCase = true) }
                ?: when (initialReportKey.uppercase()) {
                    "SALE", "SALES" -> BusinessReportType.SALE_SUMMARY
                    "PURCHASE", "PURCHASES" -> BusinessReportType.PURCHASE_SUMMARY
                    "PROFIT_AND_LOSS", "PNL" -> BusinessReportType.PROFIT_AND_LOSS
                    "STOCK_SUMMARY" -> BusinessReportType.STOCK_VALUATION
                    "BALANCE_SHEET" -> BusinessReportType.BALANCE_SHEET
                    "TRIAL_BALANCE" -> BusinessReportType.TRIAL_BALANCE
                    else -> null
                }
            if (match != null) selectedReportType = match
        }
    }
    var selectedCustomer by remember { mutableStateOf<Customer?>(state.customers.firstOrNull()) }
    var selectedSupplier by remember { mutableStateOf<Supplier?>(null) }
    var exportScope by remember { mutableStateOf(ExportReportSelection.ALL) }
    var isExportingFirestore by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showReportFilters by remember { mutableStateOf(false) }

    val now = System.currentTimeMillis()
    val filteredSales = remember(state.sales, dateRange, branchFilter, methodFilter) {
        val cutoffMillis = when (dateRange) {
            "TODAY" -> Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
            }.timeInMillis
            "7D" -> now - 7L * 24 * 60 * 60 * 1000
            "MONTH" -> Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            }.timeInMillis
            else -> 0L
        }
        state.sales.filter { s ->
            val ts = (s.createdAt?.toDate() ?: Date()).time
            val matchDate = ts >= cutoffMillis
            val matchBranch = branchFilter == "ALL" || s.branchId == branchFilter
            val matchMethod = methodFilter == "ALL" || s.paymentSummary.contains(methodFilter, ignoreCase = true)
            matchDate && matchBranch && matchMethod
        }
    }

    val rawActiveReport = remember(
        selectedReportType, state, suiteState, filteredSales, selectedCustomer, selectedSupplier,
        partyFilterKey, productFilterId, itemCategoryFilter, isSwahili
    ) {
        UniversalReportBuilder.buildReport(
            type = selectedReportType,
            state = state,
            suite = suiteState,
            filteredSales = filteredSales,
            selectedPartyCustomer = selectedCustomer,
            selectedPartySupplier = selectedSupplier,
            filterPartyKey = partyFilterKey,
            filterProductId = productFilterId,
            filterCategory = itemCategoryFilter,
            isSwahili = isSwahili
        )
    }

    val displayedRows = remember(rawActiveReport, searchQuery, selectedReportType, balanceSheetTab) {
        val q = searchQuery.trim()
        val tabFiltered = if (selectedReportType == BusinessReportType.BALANCE_SHEET) {
            when (balanceSheetTab) {
                1 -> rawActiveReport.rows.filter { it.firstOrNull().equals("ASSET", ignoreCase = true) }
                2 -> rawActiveReport.rows.filter { it.firstOrNull() in setOf("LIABILITY", "EQUITY") }
                else -> rawActiveReport.rows
            }
        } else {
            rawActiveReport.rows
        }
        if (q.isBlank()) tabFiltered
        else tabFiltered.filter { row -> row.any { cell -> cell.contains(q, ignoreCase = true) } }
    }
    val activeReport = remember(rawActiveReport, displayedRows) {
        rawActiveReport.copy(rows = displayedRows)
    }

    val plTable = remember(state, suiteState, currency) {
        UniversalReportBuilder.buildProfitAndLossStatementTable(state, suiteState, currency)
    }

    val excelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            val res = ExcelWorkbookExporter.writeWorkbookToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessLogoBase64 = state.activeBusiness?.logoBase64.orEmpty(),
                accentColorHex = state.activeBusiness?.invoiceAccentColorHex ?: "#1D4ED8",
                sheets = listOf(
                    ExcelSheetData(
                        sheetName = activeReport.title,
                        title = activeReport.title,
                        subtitle = "${activeReport.subtitle} | Filter: $dateRange / $branchFilter / $methodFilter",
                        kpis = activeReport.kpis,
                        headers = activeReport.headers,
                        rows = activeReport.rows,
                        totalsRow = activeReport.totalsRow,
                        rightAlignedColumns = activeReport.rightAlignedColumns
                    ),
                    ExcelSheetData(
                        sheetName = "KPI Summary",
                        title = "${activeReport.title} — Summary Metrics",
                        subtitle = bizMeta,
                        headers = listOf("Metric", "Value"),
                        rows = activeReport.kpis.map { listOf(it.first, it.second) },
                        rightAlignedColumns = setOf(1)
                    ),
                    ExcelSheetData(
                        sheetName = "P&L Statement",
                        title = plTable.title,
                        subtitle = plTable.subtitle,
                        kpis = plTable.kpis,
                        headers = plTable.headers,
                        rows = plTable.rows,
                        totalsRow = plTable.totalsRow,
                        rightAlignedColumns = plTable.rightAlignedColumns
                    )
                )
            )
            statusBanner = if (res.isSuccess) "${activeReport.title} exported to Excel (.xlsx)" else "Excel export failed: ${res.exceptionOrNull()?.message}"
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val csv = ReceiptAndExportHelper.buildGenericCsv(
                title = activeReport.title,
                headers = activeReport.headers,
                rows = activeReport.rows,
                totalsRow = activeReport.totalsRow
            )
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
            statusBanner = "${activeReport.title} exported to CSV"
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val res = ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessMeta = bizMeta,
                title = activeReport.title,
                subtitle = "${activeReport.subtitle} | $dateRange",
                kpis = activeReport.kpis,
                headers = activeReport.headers,
                rows = activeReport.rows,
                totalsRow = activeReport.totalsRow,
                rightAlignedColumns = activeReport.rightAlignedColumns,
                business = state.activeBusiness
            )
            statusBanner = if (res.isSuccess) "${activeReport.title} PDF exported" else "PDF export failed"
        }
    }

    val firestoreXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            val activeBranchFilter = branchFilter.takeIf { it != "ALL" }
            if (onExportFirestoreWorkbook != null) {
                isExportingFirestore = true
                onExportFirestoreWorkbook(uri, exportScope, activeBranchFilter) { result ->
                    isExportingFirestore = false
                    statusBanner = result.fold(
                        onSuccess = { s ->
                            val src = if (s.fetchedFromCloud) "Workspace Cloud" else "Local Workspace"
                            "Exported ${s.sheetCount} sheets from $src (${s.salesCount} sales, ${s.productsCount} SKUs, ${s.journalEntriesCount} ledgers)"
                        },
                        onFailure = { err -> "Workbook export failed: ${err.message}" }
                    )
                }
            } else {
                val snap = StoredTransactionsSnapshot(
                    business = state.activeBusiness ?: Business(name = bizName, currency = currency),
                    branchName = if (activeBranchFilter == null) "All Branches" else (state.branches.firstOrNull { it.id == activeBranchFilter }?.name ?: activeBranchFilter),
                    branchFilterId = activeBranchFilter,
                    sales = state.sales,
                    products = state.products,
                    stockMovements = state.stockMovements,
                    journalEntries = state.journalEntries,
                    ledgerAccounts = state.ledgerAccounts,
                    expenses = state.expenses,
                    customers = state.customers,
                    suppliers = state.suppliers,
                    purchases = state.purchases,
                    otherIncomes = suiteState.otherIncomes,
                    bankAccounts = suiteState.bankAccounts,
                    cashSessions = state.cashSessions,
                    fetchedFromCloud = false
                )
                val res = FinancialStatementExportModule.writeWorkbookToUri(context, uri, snap, exportScope)
                statusBanner = if (res.isSuccess) "Financial & Transaction Workbook (.xlsx) exported" else "Excel export failed: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    val financialPacketPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val activeBranchFilter = branchFilter.takeIf { it != "ALL" }
            if (onExportFinancialStatementsPdf != null) {
                isExportingFirestore = true
                onExportFinancialStatementsPdf(uri, exportScope, activeBranchFilter) { result ->
                    isExportingFirestore = false
                    statusBanner = result.fold(
                        onSuccess = { s ->
                            val src = if (s.fetchedFromCloud) "Workspace Cloud" else "Local Workspace"
                            "Exported ${s.sheetCount}-section Financial Statements PDF from $src"
                        },
                        onFailure = { err -> "Financial Statements PDF failed: ${err.message}" }
                    )
                }
            } else {
                val snap = StoredTransactionsSnapshot(
                    business = state.activeBusiness ?: Business(name = bizName, currency = currency),
                    branchName = if (activeBranchFilter == null) "All Branches" else (state.branches.firstOrNull { it.id == activeBranchFilter }?.name ?: activeBranchFilter),
                    branchFilterId = activeBranchFilter,
                    sales = state.sales,
                    products = state.products,
                    stockMovements = state.stockMovements,
                    journalEntries = state.journalEntries,
                    ledgerAccounts = state.ledgerAccounts,
                    expenses = state.expenses,
                    customers = state.customers,
                    suppliers = state.suppliers,
                    purchases = state.purchases,
                    otherIncomes = suiteState.otherIncomes,
                    bankAccounts = suiteState.bankAccounts,
                    cashSessions = state.cashSessions,
                    fetchedFromCloud = false
                )
                val res = FinancialStatementExportModule.writeFinancialStatementsPacketPdfToUri(context, uri, snap, exportScope)
                statusBanner = if (res.isSuccess) "Financial Statements Packet (.pdf) exported" else "PDF export failed: ${res.exceptionOrNull()?.message}"
            }
        }
    }

    val categories = remember { listOf("All", "Transaction", "Party", "Tax", "Stock", "Finance") }
    val reportChoices = remember(selectedCategory) {
        BusinessReportType.entries.filter { selectedCategory == "All" || it.categoryEn == selectedCategory }
    }
    val filteredReportChoices = remember(reportChoices, reportCatalogQuery) {
        val query = reportCatalogQuery.trim()
        if (query.isBlank()) reportChoices else reportChoices.filter { report ->
            report.titleEn.contains(query, ignoreCase = true) ||
                report.titleSw.contains(query, ignoreCase = true) ||
                report.name.replace('_', ' ').contains(query, ignoreCase = true)
        }
    }

    val filteredExpenses = state.expenses.filter { branchFilter == "ALL" || it.branchId == branchFilter }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PosPageHeader(
                title = state.strings.reports,
                subtitle = if (isSwahili) "${filteredSales.size} mauzo • ${filteredExpenses.size} matumizi • $currency" else "${filteredSales.size} sales • ${filteredExpenses.size} expenses • $currency"
            )
        }
        item {
            HybridExportToolbar(
                onExportExcel = { excelLauncher.launch("${selectedReportType.name.lowercase()}_report.xlsx") },
                onExportPdf = { pdfLauncher.launch("${selectedReportType.name.lowercase()}_report.pdf") },
                onExportCsv = { csvLauncher.launch("${selectedReportType.name.lowercase()}_report.csv") },
                onPrintA4 = {
                    val html = ReceiptAndExportHelper.buildTabularReportHtml(
                        businessName = bizName,
                        businessMeta = bizMeta,
                        title = activeReport.title,
                        subtitle = activeReport.subtitle,
                        kpis = activeReport.kpis,
                        headers = activeReport.headers,
                        rows = activeReport.rows,
                        totalsRow = activeReport.totalsRow,
                        rightAlignedColumns = activeReport.rightAlignedColumns,
                        business = state.activeBusiness
                    )
                    ReceiptAndExportHelper.printHtmlDocument(context, activeReport.title, html, isA4 = true)
                },
                onShare = {
                    val summary = buildString {
                        appendLine("$bizName — ${activeReport.title}")
                        activeReport.kpis.forEach { (k, v) -> appendLine("$k: $v") }
                        appendLine("----------------")
                        activeReport.printableLines.take(25).forEach { appendLine(it) }
                    }
                    ReceiptAndExportHelper.shareTextViaIntent(context, activeReport.title, summary)
                }
            )
            statusBanner?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = posColors.success)
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) "Pakua Ripoti za Wingu & Taarifa za Fedha" else "Cloud Workspace Export & Financial Statements",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ExportReportSelection.ALL to "All (7 Sheets)",
                            ExportReportSelection.FINANCIAL_STATEMENTS to "Statements",
                            ExportReportSelection.SALES to "Sales",
                            ExportReportSelection.INVENTORY to "Inventory",
                            ExportReportSelection.LEDGER to "Ledgers"
                        ).forEach { (sel, label) ->
                            FilterChip(
                                selected = exportScope == sel,
                                onClick = { exportScope = sel },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("export_scope_${sel.name}")
                            )
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                firestoreXlsxLauncher.launch("workspace_${exportScope.name.lowercase()}_workbook.xlsx")
                            },
                            enabled = !isExportingFirestore,
                            modifier = Modifier.testTag("export_firestore_xlsx_button")
                        ) {
                            if (isExportingFirestore) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Full Workbook (.xlsx)")
                        }
                        OutlinedButton(
                            onClick = {
                                financialPacketPdfLauncher.launch("financial_statements_${exportScope.name.lowercase()}.pdf")
                            },
                            enabled = !isExportingFirestore,
                            modifier = Modifier.testTag("export_financial_statements_pdf_button")
                        ) {
                            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Financial Packet (.pdf)")
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("report_category_panel"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (isSwahili) "Chagua ripoti" else "Choose a report",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isSwahili) "Chagua kundi, kisha ripoti unayotaka." else "Browse by category, then choose a report.",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                "${reportChoices.size} ${if (isSwahili) "ripoti" else "reports"}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().selectableGroup(),
                        maxItemsInEachRow = 2,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val categoryLabel = when (cat) {
                                "All" -> if (isSwahili) "Zote" else "All"
                                "Transaction" -> if (isSwahili) "Miamala" else "Transactions"
                                "Party" -> if (isSwahili) "Washirika" else "Parties"
                                "Tax" -> if (isSwahili) "Kodi" else "Tax"
                                "Stock" -> if (isSwahili) "Stoo" else "Stock"
                                else -> if (isSwahili) "Fedha" else "Finance"
                            }
                            val categoryCount = if (cat == "All") {
                                BusinessReportType.entries.size
                            } else {
                                BusinessReportType.entries.count { it.categoryEn == cat }
                            }
                            val categoryIcon = when (cat) {
                                "All" -> Icons.Filled.Assessment
                                "Transaction" -> Icons.Filled.ReceiptLong
                                "Party" -> Icons.Filled.Groups
                                "Tax" -> Icons.Filled.Receipt
                                "Stock" -> Icons.Filled.Inventory2
                                else -> Icons.Filled.AccountBalance
                            }
                            val isSelected = selectedCategory == cat
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 72.dp)
                                    .selectable(selected = isSelected, role = Role.RadioButton) {
                                        selectedCategory = cat
                                        if (cat != "All" && selectedReportType.categoryEn != cat) {
                                            selectedReportType = BusinessReportType.entries.firstOrNull { it.categoryEn == cat }
                                                ?: selectedReportType
                                        }
                                    }
                                    .testTag("report_category_$cat"),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surface
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 1.dp else 0.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(36.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Icon(categoryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            categoryLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2
                                        )
                                        Text(
                                            if (isSwahili) "$categoryCount ripoti" else "$categoryCount reports",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                                            else posColors.mutedText,
                                            maxLines = 2
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = reportCatalogQuery,
                        onValueChange = { reportCatalogQuery = it },
                        modifier = Modifier.fillMaxWidth().testTag("report_catalog_search"),
                        label = { Text(if (isSwahili) "Tafuta ripoti" else "Search reports") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isSwahili) "Ripoti zinazopatikana" else "Available reports",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${filteredReportChoices.size} ${if (isSwahili) "matokeo" else "shown"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    if (filteredReportChoices.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Search, contentDescription = null, tint = posColors.mutedText)
                                Text(
                                    if (isSwahili) "Hakuna ripoti iliyopatikana" else "No reports found",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (isSwahili) "Jaribu neno tofauti." else "Try a different search term.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().selectableGroup(),
                            maxItemsInEachRow = 2,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filteredReportChoices.forEach { rt ->
                                val isSelected = selectedReportType == rt
                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 68.dp)
                                        .selectable(selected = isSelected, role = Role.RadioButton) {
                                            selectedReportType = rt
                                        }
                                        .testTag("report_type_${rt.name}"),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surface
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 1.dp else 0.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Filled.Description,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else posColors.mutedText
                                        )
                                        Text(
                                            if (isSwahili) rt.titleSw else rt.titleEn,
                                            modifier = Modifier.weight(1f),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2
                                        )
                                        if (isSelected) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedReportType == BusinessReportType.PARTY_STATEMENT) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (isSwahili) "Chagua Mteja au Msambazaji" else "Select Party", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.customers.take(10).forEach { c ->
                            FilterChip(
                                selected = selectedCustomer?.id == c.id,
                                onClick = { selectedCustomer = c; selectedSupplier = null },
                                label = { Text("${c.name} (Cust)") }
                            )
                        }
                        state.suppliers.take(10).forEach { s ->
                            FilterChip(
                                selected = selectedSupplier?.id == s.id,
                                onClick = { selectedSupplier = s; selectedCustomer = null },
                                label = { Text("${s.name} (Sup)") }
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        label = { Text(if (isSwahili) "Tafuta ndani ya ripoti..." else "Search inside report rows...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("reports_search_input")
                    )
                    OutlinedButton(
                        onClick = { showReportFilters = !showReportFilters },
                        modifier = Modifier.testTag("reports_toggle_filters_btn")
                    ) {
                        Text(if (showReportFilters) "Hide Filters" else "Filters ($dateRange)")
                    }
                }
                if (showReportFilters) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TODAY" to "Today", "7D" to "7 Days", "MONTH" to "This Month", "ALL" to "All Time").forEach { (k, label) ->
                            FilterChip(selected = dateRange == k, onClick = { dateRange = k }, label = { Text(label) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = branchFilter == "ALL", onClick = { branchFilter = "ALL" }, label = { Text("All Branches") })
                        state.branches.forEach { br ->
                            FilterChip(selected = branchFilter == br.id, onClick = { branchFilter = br.id }, label = { Text(br.name) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL", "Cash", "M-Pesa", "Airtel", "Card", "Credit").forEach { m ->
                            FilterChip(selected = methodFilter == m, onClick = { methodFilter = m }, label = { Text(m) })
                        }
                    }
                }
                if (state.customers.isNotEmpty() || state.suppliers.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = partyFilterKey == "ALL",
                            onClick = { partyFilterKey = "ALL" },
                            label = { Text("All Parties") }
                        )
                        state.customers.take(8).forEach { c ->
                            val key = "CUST:${c.id}"
                            FilterChip(
                                selected = partyFilterKey == key,
                                onClick = { partyFilterKey = key },
                                label = { Text(c.name) }
                            )
                        }
                        state.suppliers.take(6).forEach { s ->
                            val key = "SUP:${s.id}"
                            FilterChip(
                                selected = partyFilterKey == key,
                                onClick = { partyFilterKey = key },
                                label = { Text("${s.name} (Sup)") }
                            )
                        }
                    }
                }
                val allItemCats = remember(state.products, state.expenses) {
                    (state.products.map { it.category } + state.expenses.map { it.category })
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                }
                if (state.products.isNotEmpty() || allItemCats.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = productFilterId == "ALL",
                            onClick = { productFilterId = "ALL" },
                            label = { Text("All Items") }
                        )
                        state.products.take(10).forEach { p ->
                            FilterChip(
                                selected = productFilterId == p.id,
                                onClick = { productFilterId = p.id },
                                label = { Text(p.name) }
                            )
                        }
                        if (allItemCats.isNotEmpty()) {
                            FilterChip(
                                selected = itemCategoryFilter == "ALL",
                                onClick = { itemCategoryFilter = "ALL" },
                                label = { Text("All Categories") }
                            )
                            allItemCats.take(10).forEach { cat ->
                                FilterChip(
                                    selected = itemCategoryFilter.equals(cat, ignoreCase = true),
                                    onClick = { itemCategoryFilter = cat },
                                    label = { Text(cat) }
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(activeReport.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(activeReport.subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    if (selectedReportType == BusinessReportType.BALANCE_SHEET) {
                        TabRow(selectedTabIndex = balanceSheetTab, modifier = Modifier.testTag("balance_sheet_tabs")) {
                            Tab(selected = balanceSheetTab == 0, onClick = { balanceSheetTab = 0 }, text = { Text("All") })
                            Tab(selected = balanceSheetTab == 1, onClick = { balanceSheetTab = 1 }, text = { Text("Assets") })
                            Tab(selected = balanceSheetTab == 2, onClick = { balanceSheetTab = 2 }, text = { Text("Liabilities & Equity") })
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        activeReport.kpis.forEach { (label, valStr) ->
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    Text(valStr, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    ProfessionalLedgerTable(
                        headers = activeReport.headers,
                        rows = activeReport.rows,
                        totalsRow = activeReport.totalsRow,
                        rightAlignedColumns = activeReport.rightAlignedColumns,
                        emptyMessage = if (isSwahili) "Hakuna kumbukumbu kwa kichujio hiki." else "No records match the current filter."
                    )
                }
            }
        }

        item {
            val grossSales = filteredSales.sumOf { it.totalMinor }
            val refunds = filteredSales.sumOf { it.refundedMinor }
            val cogs = filteredSales.sumOf { it.costOfGoodsMinor }
            val taxTotal = filteredSales.sumOf { it.taxMinor }
            val grossProfit = PosCalculator.grossProfit(grossSales, cogs, refunds)
            val expenseTotal = filteredExpenses.sumOf { it.amountMinor }
            val netProfit = PosCalculator.netProfit(grossProfit, expenseTotal)

            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Filtered Financial Summary (${filteredSales.size} sales)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    ProfessionalLedgerTable(
                        headers = listOf("Line Item", "Classification", "Debit / Outflow", "Credit / Inflow"),
                        rows = listOf(
                            listOf("Gross Sales", "Revenue", "-", MoneyFormatter.format(grossSales, currency)),
                            listOf("Refunds & Credit Notes", "Contra-Revenue", MoneyFormatter.format(refunds, currency), "-"),
                            listOf("Cost of Goods Sold", "Direct Cost", MoneyFormatter.format(cogs, currency), "-"),
                            listOf("Gross Profit", "Subtotal", "-", MoneyFormatter.format(grossProfit, currency)),
                            listOf("Operating Expenses", "Expense", MoneyFormatter.format(expenseTotal, currency), "-"),
                            listOf("VAT / Tax Collected", "Tax Liability", "-", MoneyFormatter.format(taxTotal, currency)),
                            listOf("Inventory Valuation", "Asset", MoneyFormatter.format(state.dashboard.inventoryValuationMinor, currency), "-")
                        ),
                        totalsRow = listOf("NET PROFIT", if (netProfit >= 0) "PROFIT" else "LOSS", MoneyFormatter.format(cogs + refunds + expenseTotal, currency), MoneyFormatter.format(netProfit, currency)),
                        rightAlignedColumns = setOf(2, 3)
                    )
                }
            }
        }

        item {
            val byCashier = filteredSales.groupBy { it.cashierName.ifBlank { "Unknown" } }
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cashier Performance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    val cashierRows = byCashier.entries.map { (cashier, list) ->
                        val gross = list.sumOf { it.totalMinor }
                        val ref = list.sumOf { it.refundedMinor }
                        listOf(cashier, "${list.size}", MoneyFormatter.format(gross, currency), MoneyFormatter.format(ref, currency), MoneyFormatter.format(gross - ref, currency))
                    }
                    ProfessionalLedgerTable(
                        headers = listOf("Cashier", "Receipts", "Gross Sales", "Refunds", "Net Sales"),
                        rows = cashierRows,
                        totalsRow = listOf(
                            "TOTAL",
                            "${filteredSales.size}",
                            MoneyFormatter.format(filteredSales.sumOf { it.totalMinor }, currency),
                            MoneyFormatter.format(filteredSales.sumOf { it.refundedMinor }, currency),
                            MoneyFormatter.format(filteredSales.sumOf { it.totalMinor - it.refundedMinor }, currency)
                        ),
                        rightAlignedColumns = setOf(1, 2, 3, 4),
                        emptyMessage = "No transactions in selected filter."
                    )
                }
            }
        }
    }
}

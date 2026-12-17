package space.altavox.ui.screens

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
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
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
import space.altavox.data.export.FirestoreExportSummary
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Supplier
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.clip
import space.altavox.domain.reports.SalesPeriodGranularity
import space.altavox.domain.reports.SalesPeriodSummary
import space.altavox.domain.reports.UniversalReportBuilder
import space.altavox.domain.reports.BusinessReportType
import space.altavox.ui.PosUiState
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.components.HybridExportToolbar
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.components.ProfessionalLedgerTable
import space.altavox.ui.export.ExcelSheetData
import space.altavox.ui.export.ExcelWorkbookExporter
import space.altavox.ui.export.ExportReportSelection
import space.altavox.ui.export.FinancialStatementExportModule
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.StoredTransactionsSnapshot
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: PosUiState,
    suiteState: BusinessSuiteUiState = BusinessSuiteUiState(),
    initialReportKey: String? = null,
    onExportFirestoreWorkbook: ((Uri, ExportReportSelection, String?, (Result<FirestoreExportSummary>) -> Unit) -> Unit)? = null,
    onExportFinancialStatementsPdf: ((Uri, ExportReportSelection, String?, (Result<FirestoreExportSummary>) -> Unit) -> Unit)? = null,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null,
    onRefresh: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    val haptic = LocalHapticFeedback.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val amountsHidden = localHideOverride ?: hideAmounts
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

    var dateRange by remember { mutableStateOf("MONTH") } // TODAY, 7D, MONTH, YEAR, ALL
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
                    "DAILY", "DAILY_SALES" -> BusinessReportType.DAILY_SALES_DETAILED
                    "MONTHLY", "MONTHLY_SALES" -> BusinessReportType.MONTHLY_SALES_DETAILED
                    "PURCHASE", "PURCHASES" -> BusinessReportType.PURCHASE_SUMMARY
                    "PROFIT_AND_LOSS", "PNL" -> BusinessReportType.PROFIT_AND_LOSS
                    "STOCK_SUMMARY" -> BusinessReportType.STOCK_VALUATION
                    "BALANCE_SHEET" -> BusinessReportType.BALANCE_SHEET
                    "TRIAL_BALANCE" -> BusinessReportType.TRIAL_BALANCE
                    else -> null
                }
            if (match != null) {
                selectedReportType = match
                if (match == BusinessReportType.MONTHLY_SALES_DETAILED && dateRange in setOf("TODAY", "7D", "MONTH")) {
                    dateRange = "YEAR"
                }
            }
        }
    }
    var selectedCustomer by remember { mutableStateOf<Customer?>(state.customers.firstOrNull()) }
    var selectedSupplier by remember { mutableStateOf<Supplier?>(null) }
    var exportScope by remember { mutableStateOf(ExportReportSelection.ALL) }
    var isExportingFirestore by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showReportFilters by remember { mutableStateOf(false) }

    val reportStartMillis = remember(dateRange) {
        when (dateRange) {
            "TODAY" -> Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            "7D" -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            "MONTH" -> Calendar.getInstance().apply {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            "YEAR" -> Calendar.getInstance().apply {
                set(Calendar.MONTH, Calendar.JANUARY)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            else -> 0L
        }
    }
    val reportEndMillis = remember(dateRange, state.sales.size) { System.currentTimeMillis() }
    val filteredSales = remember(state.sales, reportStartMillis, reportEndMillis, branchFilter, methodFilter) {
        state.sales.filter { sale ->
            val timestamp = sale.createdAt?.toDate()?.time
            val matchesDate = timestamp?.let { it >= reportStartMillis && it <= reportEndMillis }
                ?: (reportStartMillis == 0L)
            val matchesBranch = branchFilter == "ALL" || sale.branchId == branchFilter
            val matchesMethod = methodFilter == "ALL" || sale.paymentSummary.contains(methodFilter, ignoreCase = true)
            matchesDate && matchesBranch && matchesMethod
        }
    }
    val reportPeriodLabel = when (dateRange) {
        "TODAY" -> if (isSwahili) "Leo" else "Today"
        "7D" -> if (isSwahili) "Siku 7 zilizopita" else "Last 7 days"
        "MONTH" -> if (isSwahili) "Mwezi huu" else "This month"
        "YEAR" -> if (isSwahili) "Mwaka huu" else "This year"
        else -> if (isSwahili) "Muda wote" else "All time"
    }
    val reportBranchLabel = if (branchFilter == "ALL") {
        if (isSwahili) "Matawi yote" else "All branches"
    } else {
        state.branches.firstOrNull { it.id == branchFilter }?.name ?: branchFilter
    }
    val reportMethodLabel = if (methodFilter == "ALL") {
        if (isSwahili) "Njia zote" else "All methods"
    } else {
        methodFilter
    }
    val reportScopeSummary = if (isSwahili) {
        "Tawi: $reportBranchLabel • Njia ya malipo: $reportMethodLabel"
    } else {
        "Branch: $reportBranchLabel • Payment method: $reportMethodLabel"
    }
    val reportBusinessDetails = listOfNotNull(
        if (isSwahili) "Sarafu: $currency" else "Currency: $currency",
        state.activeBusiness?.tinNumber?.takeIf { it.isNotBlank() }?.let { "TIN: $it" },
        state.activeBusiness?.vatNumber?.takeIf { it.isNotBlank() }?.let { "VAT: $it" }
    ).joinToString(" • ")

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

    val activePeriodGranularity = when (selectedReportType) {
        BusinessReportType.DAILY_SALES_DETAILED -> SalesPeriodGranularity.DAILY
        BusinessReportType.MONTHLY_SALES_DETAILED -> SalesPeriodGranularity.MONTHLY
        else -> null
    }
    val periodSummaries = remember(
        activePeriodGranularity, filteredSales, state.refunds, state.products,
        partyFilterKey, productFilterId, itemCategoryFilter,
        state.activeBusiness?.timezone, state.activeBusiness?.dateFormat, isSwahili
    ) {
        if (activePeriodGranularity == null) {
            emptyList()
        } else {
            val productById = state.products.associateBy { it.id }
            val custFilterId = partyFilterKey.takeIf { it.startsWith("CUST:") }?.removePrefix("CUST:")
            val supFilterId = partyFilterKey.takeIf { it.startsWith("SUP:") }?.removePrefix("SUP:")
            val scopedSales = filteredSales.filter { s ->
                val matchParty = when {
                    custFilterId != null -> s.customerId == custFilterId
                    supFilterId != null -> false
                    else -> true
                }
                val matchItem = productFilterId == "ALL" || s.items.any { (it["productId"] as? String) == productFilterId }
                val matchCat = itemCategoryFilter == "ALL" || s.items.any { m ->
                    val pid = m["productId"] as? String
                    val cat = (m["category"] as? String) ?: productById[pid]?.category.orEmpty()
                    cat.equals(itemCategoryFilter, ignoreCase = true)
                }
                matchParty && matchItem && matchCat
            }
            UniversalReportBuilder.aggregateSalesByPeriod(
                sales = scopedSales,
                refunds = state.refunds,
                granularity = activePeriodGranularity,
                timezoneId = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam",
                dateFormat = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY",
                isSwahili = isSwahili
            )
        }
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
    val tableScopeDetails = buildList {
        searchQuery.trim().takeIf { it.isNotBlank() }?.let { query ->
            add(if (isSwahili) "Tafuta: $query" else "Search: $query")
        }
        if (selectedReportType == BusinessReportType.BALANCE_SHEET && balanceSheetTab != 0) {
            add(
                when (balanceSheetTab) {
                    1 -> if (isSwahili) "Mali pekee" else "Assets only"
                    else -> if (isSwahili) "Madeni na mtaji pekee" else "Liabilities & equity only"
                }
            )
        }
    }.joinToString(" • ")
    val hasScopedRows = displayedRows != rawActiveReport.rows
    val rowScopeNote = if (isSwahili) {
        if (rawActiveReport.totalsRow.isNotEmpty()) {
            "Jedwali limechujwa; vipimo ni vya ripoti nzima na jumla imefichwa."
        } else {
            "Jedwali limechujwa; vipimo vinaonyesha ripoti nzima."
        }
    } else {
        if (rawActiveReport.totalsRow.isNotEmpty()) {
            "Table rows are filtered; KPIs cover the full report and totals are hidden."
        } else {
            "Table rows are filtered; KPIs cover the full report."
        }
    }
    val activeReport = remember(rawActiveReport, displayedRows, hasScopedRows, tableScopeDetails, rowScopeNote) {
        rawActiveReport.copy(
            rows = displayedRows,
            totalsRow = if (hasScopedRows) emptyList() else rawActiveReport.totalsRow,
            subtitle = if (hasScopedRows) {
                listOf(rawActiveReport.subtitle, tableScopeDetails, rowScopeNote)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
            } else {
                rawActiveReport.subtitle
            }
        )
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
                        subtitle = listOf(activeReport.subtitle, reportPeriodLabel, reportScopeSummary, reportBusinessDetails)
                            .filter { it.isNotBlank() }
                            .joinToString(" | "),
                        kpis = activeReport.kpis,
                        headers = activeReport.headers,
                        rows = activeReport.rows,
                        totalsRow = activeReport.totalsRow,
                        rightAlignedColumns = activeReport.rightAlignedColumns
                    ),
                    ExcelSheetData(
                        sheetName = "KPI Summary",
                        title = "${activeReport.title} — Summary Metrics",
                        subtitle = listOf(activeReport.subtitle, bizMeta, reportPeriodLabel, reportScopeSummary, reportBusinessDetails)
                            .filter { it.isNotBlank() }
                            .joinToString(" | "),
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
                totalsRow = activeReport.totalsRow,
                metadata = listOf(bizName, activeReport.subtitle, reportPeriodLabel, reportScopeSummary, reportBusinessDetails)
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
                subtitle = listOf(activeReport.subtitle, reportPeriodLabel, reportScopeSummary, reportBusinessDetails)
                    .filter { it.isNotBlank() }
                    .joinToString(" | "),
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
                    refunds = state.refunds,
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
                    refunds = state.refunds,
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

    val filteredExpenses = remember(state.expenses, reportStartMillis, reportEndMillis, branchFilter) {
        state.expenses.filter { expense ->
            val timestamp = expense.createdAt?.toDate()?.time
            val matchesDate = timestamp?.let { it >= reportStartMillis && it <= reportEndMillis }
                ?: (reportStartMillis == 0L)
            val matchesBranch = branchFilter == "ALL" || expense.branchId == branchFilter
            matchesDate && matchesBranch
        }
    }

    PullToRefreshBox(
        isRefreshing = state.isDashboardRefreshing,
        onRefresh = { onRefresh?.invoke() },
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PosPageHeader(
                title = state.strings.reports,
                subtitle = if (isSwahili) "${filteredSales.size} mauzo • ${filteredExpenses.size} matumizi • $currency" else "${filteredSales.size} sales • ${filteredExpenses.size} expenses • $currency"
            ) {
                PrivacyBalanceToggleButton(
                    hidden = amountsHidden,
                    isSw = isSwahili,
                    onToggle = {
                        val next = !amountsHidden
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "reports_privacy_toggle_button"
                )
            }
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
                        subtitle = listOf(activeReport.subtitle, reportPeriodLabel, reportScopeSummary, reportBusinessDetails)
                            .filter { it.isNotBlank() }
                            .joinToString(" | "),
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
                        appendLine("$reportPeriodLabel • $reportScopeSummary")
                        appendLine(reportBusinessDetails)
                        appendLine(activeReport.subtitle)
                        activeReport.kpis.forEach { (k, v) -> appendLine("$k: $v") }
                        if (activeReport.headers.isNotEmpty()) {
                            appendLine(activeReport.headers.joinToString(" | "))
                        }
                        if (activeReport.rows.isEmpty()) {
                            appendLine(if (isSwahili) "Hakuna rekodi zinazolingana na kichujio." else "No rows match the current filter.")
                        } else {
                            activeReport.rows.take(25).forEach { row -> appendLine(row.joinToString(" | ")) }
                        }
                        if (activeReport.rows.size > 25) {
                            appendLine(if (isSwahili) "Inaonyesha 25 kati ya ${activeReport.rows.size} safu." else "Showing 25 of ${activeReport.rows.size} rows.")
                        }
                        if (activeReport.totalsRow.isNotEmpty()) {
                            appendLine(activeReport.totalsRow.joinToString(" | "))
                        }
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
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedReportType == BusinessReportType.DAILY_SALES_DETAILED,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCategory = "Transaction"
                                selectedReportType = BusinessReportType.DAILY_SALES_DETAILED
                                if (dateRange == "TODAY") dateRange = "MONTH"
                            },
                            leadingIcon = { Icon(Icons.Filled.Today, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (isSwahili) "Mauzo ya Kila Siku" else "Daily Sales") },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("report_quick_daily_sales")
                        )
                        FilterChip(
                            selected = selectedReportType == BusinessReportType.MONTHLY_SALES_DETAILED,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCategory = "Transaction"
                                selectedReportType = BusinessReportType.MONTHLY_SALES_DETAILED
                                if (dateRange in setOf("TODAY", "7D", "MONTH")) dateRange = "YEAR"
                            },
                            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(if (isSwahili) "Mauzo ya Kila Mwezi" else "Monthly Sales") },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("report_quick_monthly_sales")
                        )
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
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("reports_toggle_filters_btn")
                    ) {
                        Text(
                            if (showReportFilters) {
                                if (isSwahili) "Ficha" else "Hide Filters"
                            } else {
                                if (isSwahili) "Vichujio ($reportPeriodLabel)" else "Filters ($reportPeriodLabel)"
                            }
                        )
                    }
                }
                if (showReportFilters) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "TODAY" to (if (isSwahili) "Leo" else "Today"),
                            "7D" to (if (isSwahili) "Siku 7" else "7 Days"),
                            "MONTH" to (if (isSwahili) "Mwezi huu" else "This Month"),
                            "YEAR" to (if (isSwahili) "Mwaka huu" else "This Year"),
                            "ALL" to (if (isSwahili) "Muda wote" else "All Time")
                        ).forEach { (k, label) ->
                            FilterChip(
                                selected = dateRange == k,
                                onClick = { dateRange = k },
                                label = { Text(label) },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("reports_range_$k")
                            )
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
            Card(
                modifier = Modifier.fillMaxWidth().testTag("active_report_panel"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier.size(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.Assessment,
                                    contentDescription = null,
                                    modifier = Modifier.size(23.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                if (isSwahili) "RIPOTI YA BIASHARA" else "BUSINESS REPORT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                activeReport.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
                            Text(activeReport.subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = 2,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            (if (isSwahili) "Biashara" else "Business") to bizName,
                            (if (isSwahili) "Kipindi cha ripoti" else "Reporting period") to reportPeriodLabel
                        ).forEach { (label, value) ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2)
                                }
                            }
                        }
                    }
                    Text(reportScopeSummary, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    if (reportBusinessDetails.isNotBlank()) {
                        Text(reportBusinessDetails, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    if (selectedReportType == BusinessReportType.BALANCE_SHEET) {
                        SecondaryTabRow(selectedTabIndex = balanceSheetTab, modifier = Modifier.testTag("balance_sheet_tabs")) {
                            Tab(
                                selected = balanceSheetTab == 0,
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); balanceSheetTab = 0 },
                                text = { Text(if (isSwahili) "Zote" else "All") }
                            )
                            Tab(
                                selected = balanceSheetTab == 1,
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); balanceSheetTab = 1 },
                                text = { Text(if (isSwahili) "Mali" else "Assets") }
                            )
                            Tab(
                                selected = balanceSheetTab == 2,
                                onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); balanceSheetTab = 2 },
                                text = { Text(if (isSwahili) "Madeni na Mtaji" else "Liabilities & Equity") }
                            )
                        }
                    }
                    if (activeReport.kpis.isNotEmpty()) {
                        Text(
                            if (isSwahili) "Vipimo muhimu" else "Key metrics",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            maxItemsInEachRow = 2,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            activeReport.kpis.forEach { (label, value) ->
                                Surface(
                                    modifier = Modifier.weight(1f).heightIn(min = 76.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
                                ) {
                                    Column(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 2)
                                        Text(
                                            text = DashboardDisplayHelper.maskIfHidden(value, amountsHidden),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (selectedReportType == BusinessReportType.MONTHLY_SALES_DETAILED && dateRange in setOf("TODAY", "7D", "MONTH")) {
                        FilterChip(
                            selected = false,
                            onClick = { dateRange = "YEAR" },
                            leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = {
                                Text(
                                    if (isSwahili) "Onyesha mwaka mzima kulinganisha miezi"
                                    else "Switch to This Year to compare months"
                                )
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("report_expand_year_chip")
                        )
                    }
                    if (activePeriodGranularity != null && periodSummaries.isNotEmpty()) {
                        SalesPeriodBreakdownCard(
                            granularity = activePeriodGranularity,
                            summaries = periodSummaries,
                            currency = currency,
                            isSwahili = isSwahili,
                            amountsHidden = amountsHidden
                        )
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
            Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    if (isSwahili) "Muhtasari wa ziada" else "Supplementary insights",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (isSwahili) "Muhtasari huu unatumia kipindi na tawi lililochaguliwa." else "These summaries follow the selected period and branch.",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
            }
        }

        item {
            val grossSales = filteredSales.sumOf { it.totalMinor }
            val refunds = filteredSales.sumOf { it.refundedMinor }
            val cogs = filteredSales.sumOf { it.costOfGoodsMinor }
            val taxTotal = filteredSales.sumOf { it.taxMinor }
            val filteredSaleIds = filteredSales.mapTo(mutableSetOf()) { it.id }
            val cogsReturned = PosCalculator.cogsReturnedMinor(state.refunds, filteredSaleIds)
            val grossProfit = PosCalculator.grossProfit(grossSales, cogs, refunds, cogsReturned)
            val expenseTotal = filteredExpenses.sumOf { it.amountMinor }
            val netProfit = PosCalculator.netProfit(grossProfit, expenseTotal)

            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) "Muhtasari wa mauzo na matumizi (${filteredSales.size} mauzo)"
                        else "Sales & expense overview (${filteredSales.size} sales)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    ProfessionalLedgerTable(
                        headers = if (isSwahili) {
                            listOf("Kipengee", "Uainishaji", "Kiasi")
                        } else {
                            listOf("Line Item", "Classification", "Amount")
                        },
                        rows = listOf(
                            listOf(if (isSwahili) "Mauzo ghafi" else "Gross Sales", if (isSwahili) "Mapato" else "Revenue", MoneyFormatter.format(grossSales, currency)),
                            listOf(if (isSwahili) "Marejesho na noti za mkopo" else "Refunds & Credit Notes", if (isSwahili) "Mapato yaliyopunguzwa" else "Contra-Revenue", if (refunds > 0) "-${MoneyFormatter.format(refunds, currency)}" else MoneyFormatter.format(refunds, currency)),
                            listOf(if (isSwahili) "Gharama ya bidhaa zilizouzwa" else "Cost of Goods Sold", if (isSwahili) "Gharama ya moja kwa moja" else "Direct Cost", if (cogs > 0) "-${MoneyFormatter.format(cogs, currency)}" else MoneyFormatter.format(cogs, currency)),
                            listOf(if (isSwahili) "Faida ghafi" else "Gross Profit", if (isSwahili) "Jumla ndogo" else "Subtotal", MoneyFormatter.format(grossProfit, currency)),
                            listOf(if (isSwahili) "Matumizi ya uendeshaji" else "Operating Expenses", if (isSwahili) "Matumizi" else "Expense", if (expenseTotal > 0) "-${MoneyFormatter.format(expenseTotal, currency)}" else MoneyFormatter.format(expenseTotal, currency)),
                            listOf(if (isSwahili) "VAT / Kodi iliyokusanywa" else "VAT / Tax Collected", if (isSwahili) "Dhima ya kodi" else "Tax Liability", MoneyFormatter.format(taxTotal, currency)),
                            listOf(if (isSwahili) "Thamani ya stoo yote" else "Inventory Valuation (all stock)", if (isSwahili) "Mali" else "Asset", MoneyFormatter.format(state.dashboard.inventoryValuationMinor, currency))
                        ),
                        totalsRow = listOf(
                            if (isSwahili) "FAIDA HALISI" else "NET PROFIT",
                            if (netProfit >= 0) {
                                if (isSwahili) "FAIDA" else "PROFIT"
                            } else {
                                if (isSwahili) "HASARA" else "LOSS"
                            },
                            MoneyFormatter.format(netProfit, currency)
                        ),
                        rightAlignedColumns = setOf(2)
                    )
                }
            }
        }

        item {
            val byCashier = filteredSales.groupBy {
                it.cashierName.ifBlank { if (isSwahili) "Haijulikani" else "Unknown" }
            }
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSwahili) "Utendaji wa wahudumu" else "Cashier performance",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val cashierRows = byCashier.entries.map { (cashier, list) ->
                        val gross = list.sumOf { it.totalMinor }
                        val ref = list.sumOf { it.refundedMinor }
                        listOf(cashier, "${list.size}", MoneyFormatter.format(gross, currency), MoneyFormatter.format(ref, currency), MoneyFormatter.format(gross - ref, currency))
                    }
                    ProfessionalLedgerTable(
                        headers = if (isSwahili) {
                            listOf("Mhudumu", "Risiti", "Mauzo ghafi", "Marejesho", "Mauzo halisi")
                        } else {
                            listOf("Cashier", "Receipts", "Gross Sales", "Refunds", "Net Sales")
                        },
                        rows = cashierRows,
                        totalsRow = listOf(
                            if (isSwahili) "JUMLA" else "TOTAL",
                            "${filteredSales.size}",
                            MoneyFormatter.format(filteredSales.sumOf { it.totalMinor }, currency),
                            MoneyFormatter.format(filteredSales.sumOf { it.refundedMinor }, currency),
                            MoneyFormatter.format(filteredSales.sumOf { it.totalMinor - it.refundedMinor }, currency)
                        ),
                        rightAlignedColumns = setOf(1, 2, 3, 4),
                        emptyMessage = if (isSwahili) "Hakuna miamala kwenye kichujio hiki." else "No transactions in selected filter."
                    )
                }
            }
        }
    }
    }
}

@Composable
internal fun SalesPeriodBreakdownCard(
    granularity: SalesPeriodGranularity,
    summaries: List<SalesPeriodSummary>,
    currency: String,
    isSwahili: Boolean,
    amountsHidden: Boolean
) {
    val posColors = LocalPosColors.current
    val isDaily = granularity == SalesPeriodGranularity.DAILY
    val defaultLimit = if (isDaily) 10 else 12
    var showAll by remember(granularity, summaries.size) { mutableStateOf(false) }
    val visible = if (showAll) summaries else summaries.take(defaultLimit)
    val maxNetMinor = remember(visible) { visible.maxOfOrNull { it.netSalesMinor.coerceAtLeast(0L) } ?: 0L }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().testTag("sales_period_breakdown_card")
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSwahili) {
                        if (isDaily) "Mchanganuo wa Mauzo ya Kila Siku" else "Mchanganuo wa Mauzo ya Kila Mwezi"
                    } else {
                        if (isDaily) "Daily Sales Breakdown" else "Monthly Sales Breakdown"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BreakdownLegendDot(
                        color = MaterialTheme.colorScheme.primary,
                        label = if (isSwahili) "Imelipwa" else "Collected"
                    )
                    BreakdownLegendDot(
                        color = posColors.warning,
                        label = if (isSwahili) "Mkopo" else "Credit"
                    )
                }
            }
            visible.forEach { period ->
                val collectedFraction = if (maxNetMinor > 0L) {
                    (period.collectedMinor.toFloat() / maxNetMinor.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val creditFraction = if (maxNetMinor > 0L) {
                    (period.creditUnpaidMinor.toFloat() / maxNetMinor.toFloat()).coerceIn(0f, 1f - collectedFraction)
                } else 0f
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = period.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = if (isSwahili) "${period.receiptsCount} risiti" else "${period.receiptsCount} bills",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText,
                                maxLines = 1
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            period.changeBpsVsPrevious?.let { bps ->
                                val whole = kotlin.math.abs(bps) / 100
                                val trendColor = when {
                                    bps > 0 -> posColors.success
                                    bps < 0 -> posColors.danger
                                    else -> posColors.mutedText
                                }
                                Text(
                                    text = "${if (bps > 0) "+" else if (bps < 0) "-" else ""}$whole%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    color = trendColor
                                )
                            }
                            Text(
                                text = DashboardDisplayHelper.maskIfHidden(
                                    MoneyFormatter.format(period.netSalesMinor, currency),
                                    amountsHidden
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        if (collectedFraction > 0f) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(collectedFraction).fillMaxSize()
                            ) {}
                        }
                        if (creditFraction > 0f) {
                            Surface(
                                color = posColors.warning,
                                modifier = Modifier.weight(creditFraction).fillMaxSize()
                            ) {}
                        }
                        val remaining = (1f - collectedFraction - creditFraction).coerceAtLeast(0f)
                        if (remaining > 0.0001f) {
                            Surface(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                modifier = Modifier.weight(remaining).fillMaxSize()
                            ) {}
                        }
                    }
                }
            }
            if (summaries.size > defaultLimit) {
                OutlinedButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("sales_period_toggle_all_button")
                ) {
                    Text(
                        if (showAll) {
                            if (isSwahili) "Onyesha machache" else "Show fewer"
                        } else {
                            if (isSwahili) "Onyesha yote (${summaries.size})" else "Show all (${summaries.size})"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownLegendDot(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(color = color, shape = RoundedCornerShape(50), modifier = Modifier.size(8.dp)) {}
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.mutedText)
    }
}

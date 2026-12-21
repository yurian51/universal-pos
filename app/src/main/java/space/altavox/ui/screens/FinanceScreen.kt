package space.altavox.ui.screens

import java.text.SimpleDateFormat
import java.util.Date
import java.util.UUID
import java.util.Locale
import java.util.TimeZone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.AnimatedContent
import space.altavox.domain.omnia.OmniaIds
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.domain.finance.ExpenseCategoryCatalog
import space.altavox.domain.finance.ExpenseImportCandidate
import space.altavox.domain.finance.ExpenseImportValidationEngine
import space.altavox.domain.finance.ExpenseImportValidationResult
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.PosPermission
import space.altavox.domain.reports.UniversalReportBuilder
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.HybridExportToolbar
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.components.ProfessionalLedgerTable
import space.altavox.ui.export.ExcelSheetData
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.ExcelWorkbookExporter
import space.altavox.ui.export.ExportReportSelection
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors

internal fun filterExpenseRecords(expenses: List<Expense>, query: String): List<Expense> {
    val normalizedQuery = query.trim()
    if (normalizedQuery.isBlank()) return expenses
    return expenses.filter { expense ->
        sequenceOf(
            expense.expenseNumber,
            expense.title,
            expense.firmName,
            expense.category,
            expense.paymentMethod,
            expense.expenseDateIso,
            expense.notes
        ).any { it.contains(normalizedQuery, ignoreCase = true) }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FinanceScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    initialTab: Int = 0,
    initialPaymentDirection: String? = null,
    onPaymentDirectionConsumed: () -> Unit = {},
    onOpenExpenseTemplates: () -> Unit = {},
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val suiteState by viewModel.suite.state.collectAsStateWithLifecycle()
    val posColors = LocalPosColors.current
    if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Access Denied", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("ACCESS_FINANCIALS permission is required for Cash Drawer & Accounting.", color = posColors.mutedText)
        }
        return
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 10)) }
    var showOpenDrawer by remember { mutableStateOf(false) }
    var showCloseDrawer by remember { mutableStateOf(false) }
    var cashInOutMode by remember { mutableStateOf<Boolean?>(null) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var expenseSearchQuery by remember { mutableStateOf("") }
    var reconcileTarget by remember { mutableStateOf<PaymentRecord?>(null) }
    var selectedLedgerAccountCode by remember { mutableStateOf("ALL") }
    var isExportingPacket by remember { mutableStateOf(false) }
    var financeBanner by remember { mutableStateOf<String?>(null) }
    var expenseImportPreview by remember { mutableStateOf<ExpenseImportValidationResult?>(null) }
    var pendingExpenseImport by remember { mutableStateOf<List<ExpenseImportCandidate>>(emptyList()) }

    val currency = state.activeBusiness?.currency ?: "TZS"
    val isSw = state.language == "sw"
    val haptic = LocalHapticFeedback.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val amountsHidden = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), amountsHidden)
    val bizName = state.activeBusiness?.name ?: "Universal POS"
    val dateFormat = state.activeBusiness?.dateFormat ?: "DD/MM/YYYY"
    val tz = state.activeBusiness?.timezone?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id
    val bizMeta = buildString {
        append("Currency: $currency")
        state.activeBranch?.let { append(" | Branch: ${it.name}") }
        state.activeBusiness?.tinNumber?.takeIf { it.isNotBlank() }?.let { append(" | TIN: $it") }
    }
    val openSession = state.openCashSession

    val plTable = remember(state, suiteState, currency) {
        UniversalReportBuilder.buildProfitAndLossStatementTable(state, suiteState, currency)
    }
    val trialBalanceTable = remember(state.trialBalance, currency) {
        UniversalReportBuilder.buildTrialBalanceTable(state, currency)
    }
    val generalLedgerTable = remember(state.journalEntries, selectedLedgerAccountCode, currency, tz, dateFormat) {
        UniversalReportBuilder.buildGeneralLedgerTable(
            journalEntries = state.journalEntries,
            selectedAccountCode = selectedLedgerAccountCode,
            currency = currency,
            timezone = tz,
            dateFormat = dateFormat
        )
    }
    val cashInHandTable = remember(state.journalEntries, currency, tz, dateFormat, isSw) {
        UniversalReportBuilder.buildGeneralLedgerTable(state.journalEntries, "1010", currency, tz, dateFormat).copy(
            title = if (isSw) "Fedha Mkononi — Ledger Iliyopostiwa" else "Cash in Hand — Posted Ledger Only",
            subtitle = if (isSw) "Ledger ya biashara nzima • Akaunti 1010. Opening float na cash in/out za mikono za droo hazipostiwi kwenye ledger."
            else "Business-wide ledger • Account 1010. Drawer opening float and manual cash in/out are not posted to the ledger."
        )
    }
    val activeAccountingExport = when (selectedTab) {
        8 -> plTable
        10 -> cashInHandTable
        else -> generalLedgerTable
    }

    val fullFinanceExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildFinanceLedgerWorkbook(
                business = state.activeBusiness,
                banks = suiteState.bankAccounts,
                cheques = suiteState.chequeEntries,
                loans = suiteState.loanAccounts,
                expenses = state.expenses,
                otherIncomes = suiteState.otherIncomes,
                trialBalance = state.trialBalance
            )
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess { financeBanner = "Exported 6-sheet Finance Ledger (.xlsx)" }
                .onFailure { err -> financeBanner = "Finance Excel export failed: ${err.message}" }
        }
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
                        sheetName = "General Ledger",
                        title = generalLedgerTable.title,
                        subtitle = generalLedgerTable.subtitle,
                        kpis = generalLedgerTable.kpis,
                        headers = generalLedgerTable.headers,
                        rows = generalLedgerTable.rows,
                        totalsRow = generalLedgerTable.totalsRow,
                        rightAlignedColumns = generalLedgerTable.rightAlignedColumns
                    ),
                    ExcelSheetData(
                        sheetName = "Trial Balance",
                        title = trialBalanceTable.title,
                        subtitle = trialBalanceTable.subtitle,
                        kpis = trialBalanceTable.kpis,
                        headers = trialBalanceTable.headers,
                        rows = trialBalanceTable.rows,
                        totalsRow = trialBalanceTable.totalsRow,
                        rightAlignedColumns = trialBalanceTable.rightAlignedColumns
                    ),
                    ExcelSheetData(
                        sheetName = "P&L & Position",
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
            financeBanner = if (res.isSuccess) "Accounting Workbook (.xlsx) exported with 3 sheets" else "Excel export failed: ${res.exceptionOrNull()?.message}"
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val res = ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessMeta = if (selectedTab == 10) "Currency: $currency | Business-wide" else bizMeta,
                title = activeAccountingExport.title,
                subtitle = activeAccountingExport.subtitle,
                kpis = activeAccountingExport.kpis,
                headers = activeAccountingExport.headers,
                rows = activeAccountingExport.rows,
                totalsRow = activeAccountingExport.totalsRow,
                rightAlignedColumns = activeAccountingExport.rightAlignedColumns,
                business = state.activeBusiness
            )
            financeBanner = if (res.isSuccess) "${activeAccountingExport.title} PDF exported" else "PDF export failed"
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val csv = ReceiptAndExportHelper.buildGenericCsv(
                title = activeAccountingExport.title,
                headers = activeAccountingExport.headers,
                rows = activeAccountingExport.rows,
                totalsRow = activeAccountingExport.totalsRow
            )
            context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
            financeBanner = "${activeAccountingExport.title} exported to CSV"
        }
    }

    val firestoreWorkbookLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            isExportingPacket = true
            viewModel.exportFirestoreWorkbookToUri(
                context = context,
                uri = uri,
                selection = ExportReportSelection.ALL
            ) { res ->
                isExportingPacket = false
                financeBanner = res.fold(
                    onSuccess = { s ->
                        val src = if (s.fetchedFromCloud) "Firestore" else "Workspace"
                        "Exported ${s.sheetCount}-sheet Firestore Workbook (${s.salesCount} sales, ${s.journalEntriesCount} journals) from $src"
                    },
                    onFailure = { err -> "Firestore Excel export failed: ${err.message}" }
                )
            }
        }
    }

    val financialPacketPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            isExportingPacket = true
            viewModel.exportFinancialStatementsPdfToUri(
                context = context,
                uri = uri,
                selection = ExportReportSelection.FINANCIAL_STATEMENTS
            ) { res ->
                isExportingPacket = false
                financeBanner = res.fold(
                    onSuccess = { s ->
                        val src = if (s.fetchedFromCloud) "Firestore" else "Workspace"
                        "Generated ${s.sheetCount}-section Financial Statements PDF (P&L, Balance Sheet, Trial Balance, GL) from $src"
                    },
                    onFailure = { err -> "Financial Statements PDF failed: ${err.message}" }
                )
            }
        }
    }

    val expensesLedgerTable = remember(state.expenses, currency, tz, dateFormat, isSw) {
        UniversalReportBuilder.buildExpensesLedgerTable(
            expenses = state.expenses,
            currency = currency,
            timezone = tz,
            dateFormat = dateFormat,
            isSwahili = isSw
        )
    }

    val expenseTemplateXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildExpenseImportTemplateWorkbook(currency = currency, isSwahili = isSw)
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess {
                    val msg = if (isSw) "Template ya Expenses (.xlsx) imehifadhiwa" else "Expenses template (.xlsx) saved"
                    financeBanner = msg
                    viewModel.notify(msg)
                }
                .onFailure { err ->
                    financeBanner = "Template download failed: ${err.message}"
                }
        }
    }

    val expenseTemplateCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ExcelWorkbookEngine.buildExpenseImportTemplateCsv(currency = currency, isSwahili = isSw)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                    ?: error("Unable to open CSV output stream")
            }.onSuccess {
                val msg = if (isSw) "Template ya Expenses (.csv) imehifadhiwa" else "Expenses template (.csv) saved"
                financeBanner = msg
                viewModel.notify(msg)
            }.onFailure { err ->
                financeBanner = "CSV template failed: ${err.message}"
            }
        }
    }

    val expenseExportXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildExpensesWorkbook(state.activeBusiness, state.expenses, isSw)
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess {
                    val msg = if (isSw) "Matumizi yamehamishwa kwenda Excel (.xlsx)" else "Expenses exported to Excel (.xlsx)"
                    financeBanner = msg
                    viewModel.notify(msg)
                }
                .onFailure { err ->
                    financeBanner = "Expense Excel export failed: ${err.message}"
                }
        }
    }

    val expenseExportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ReceiptAndExportHelper.buildGenericCsv(
                    title = expensesLedgerTable.title,
                    headers = expensesLedgerTable.headers,
                    rows = expensesLedgerTable.rows,
                    totalsRow = expensesLedgerTable.totalsRow
                )
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                    ?: error("Unable to open CSV output stream")
            }.onSuccess {
                val msg = if (isSw) "Matumizi yamehamishwa kwenda CSV" else "Expenses exported to CSV"
                financeBanner = msg
                viewModel.notify(msg)
            }.onFailure { err ->
                financeBanner = "Expense CSV export failed: ${err.message}"
            }
        }
    }

    val expenseExportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessMeta = bizMeta,
                title = expensesLedgerTable.title,
                subtitle = expensesLedgerTable.subtitle,
                kpis = expensesLedgerTable.kpis,
                headers = expensesLedgerTable.headers,
                rows = expensesLedgerTable.rows,
                totalsRow = expensesLedgerTable.totalsRow,
                rightAlignedColumns = expensesLedgerTable.rightAlignedColumns,
                business = state.activeBusiness
            ).onSuccess {
                val msg = if (isSw) "Ripoti ya Matumizi (.pdf) imehifadhiwa" else "Expenses PDF report saved"
                financeBanner = msg
                viewModel.notify(msg)
            }.onFailure { err ->
                financeBanner = "Expense PDF export failed: ${err.message}"
            }
        }
    }

    val expenseImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val parsedResult = runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("Could not read selected file")
                require(bytes.isNotEmpty()) { "Selected spreadsheet is empty" }
                ExcelWorkbookEngine.parseExpensesFromSpreadsheetBytes(
                    bytes = bytes,
                    currency = currency,
                    defaultDateIso = todayIso
                )
            }
            parsedResult.onSuccess { parsed ->
                if (parsed.isEmpty()) {
                    val msg = if (isSw) "Hakuna safu za matumizi zilizopatikana kwenye faili." else "No expense rows found. Check spreadsheet headers and data."
                    financeBanner = msg
                    viewModel.notify(msg)
                } else {
                    pendingExpenseImport = parsed
                    expenseImportPreview = ExpenseImportValidationEngine.validate(
                        incoming = parsed,
                        existing = state.expenses
                    )
                }
            }.onFailure { err ->
                val msg = "Expense import failed: ${err.message ?: "unknown error"}"
                financeBanner = msg
                viewModel.notify(msg)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (isSw) "UDHIBITI WA BIASHARA" else "BUSINESS CONTROL",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.accentBlue,
                fontWeight = FontWeight.Bold
            )
            PosPageHeader(
                title = state.strings.finance,
                subtitle = if (isSw) "Usimamizi wa fedha, malipo na kumbukumbu za kifedha" else "Cash management, payments and financial records"
            ) {
                PrivacyBalanceToggleButton(
                    hidden = amountsHidden,
                    isSw = isSw,
                    onToggle = {
                        val next = !amountsHidden
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "finance_privacy_toggle_button"
                )
                OutlinedButton(
                    onClick = { fullFinanceExcelLauncher.launch("universal_pos_finance_ledger.xlsx") },
                    modifier = Modifier.testTag("export_finance_workbook_xlsx")
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("XLSX")
                }
                OutlinedButton(
                    onClick = { csvLauncher.launch("universal_pos_finance_ledger.csv") },
                    modifier = Modifier.testTag("export_finance_workbook_csv")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV")
                }
                OutlinedButton(
                    onClick = { financialPacketPdfLauncher.launch("universal_pos_financial_statements.pdf") },
                    modifier = Modifier.testTag("export_finance_workbook_pdf")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
            }
        }
        fun selectFinanceTab(index: Int) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            selectedTab = index
        }
        SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(selected = selectedTab == 0, onClick = { selectFinanceTab(0) }, text = { Text(state.strings.cashDrawer) })
            Tab(selected = selectedTab == 1, onClick = { selectFinanceTab(1) }, text = { Text("${state.strings.expenses} (${state.expenses.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectFinanceTab(2) }, text = { Text(if (isSw) "Malipo Ndani/Nje (${suiteState.partyPayments.size})" else "Pay In/Out (${suiteState.partyPayments.size})") })
            Tab(selected = selectedTab == 3, onClick = { selectFinanceTab(3) }, text = { Text("${state.strings.bankAndContra} (${suiteState.bankAccounts.size})") })
            Tab(selected = selectedTab == 4, onClick = { selectFinanceTab(4) }, text = { Text("${state.strings.cheques} (${suiteState.chequeEntries.size})") })
            Tab(selected = selectedTab == 5, onClick = { selectFinanceTab(5) }, text = { Text("${state.strings.otherIncome} (${suiteState.otherIncomes.size})") })
            Tab(selected = selectedTab == 6, onClick = { selectFinanceTab(6) }, text = { Text(if (isSw) "Mikopo & EMIs (${suiteState.loanAccounts.size})" else "Loans & EMIs (${suiteState.loanAccounts.size})") })
            Tab(selected = selectedTab == 7, onClick = { selectFinanceTab(7) }, text = { Text(if (isSw) "Mlango wa Malipo (${state.payments.size})" else "Gateway (${state.payments.size})") })
            Tab(selected = selectedTab == 8, onClick = { selectFinanceTab(8) }, text = { Text(if (isSw) "Faida/Hasara & Kodi" else "P&L & Tax") })
            Tab(selected = selectedTab == 9, onClick = { selectFinanceTab(9) }, text = { Text(if (isSw) "Leja (${state.journalEntries.size})" else "Ledger (${state.journalEntries.size})") })
            Tab(selected = selectedTab == 10, onClick = { selectFinanceTab(10) }, text = { Text(if (isSw) "Fedha Mkononi" else "Cash in Hand") }, modifier = Modifier.testTag("cash_in_hand_tab"))
        }

        PullToRefreshBox(
            isRefreshing = state.isDashboardRefreshing,
            onRefresh = { viewModel.refreshDashboardFromFirestore() },
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
            label = "finance_tab_content"
        ) { activeTab ->
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when (activeTab) {
            0 -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (openSession == null) {
                                    Text("No Open Cash Drawer Session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Open a shift drawer with an opening float to track cash sales, cash in/out, and closing variance.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                    Button(onClick = { showOpenDrawer = true }, modifier = Modifier.testTag("open_drawer_button")) {
                                        Icon(Icons.Filled.LockOpen, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Cash Drawer")
                                    }
                                } else {
                                    val expectedResult = runCatching {
                                        space.altavox.domain.finance.CashDrawerReconciliationEngine.calculate(
                                            openSession.openingBalanceMinor,
                                            openSession.cashSalesMinor,
                                            openSession.cashInMinor,
                                            openSession.cashOutMinor,
                                            0L
                                        )
                                    }
                                    val expected = expectedResult.getOrNull()?.expectedClosingMinor
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Active Drawer: ${openSession.terminalName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        PosStatusBadge(
                                            label = "OPEN",
                                            foreground = posColors.success,
                                            container = posColors.successContainer
                                        )
                                    }
                                    Text("Cashier: ${openSession.cashierName} • Opened ${MoneyFormatter.formatTimestamp(openSession.createdAt, tz, state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    HorizontalDivider()
                                    FinanceLine(if (isSw) "Fedha za kuanzia" else "Opening Float", displayMoney(openSession.openingBalanceMinor))
                                    FinanceLine(if (isSw) "Mauzo ya taslimu" else "Cash Sales", displayMoney(openSession.cashSalesMinor))
                                    FinanceLine(if (isSw) "Fedha zilizoingia" else "Cash In", displayMoney(openSession.cashInMinor))
                                    FinanceLine(if (isSw) "Fedha zilizotoka" else "Cash Out", if (amountsHidden) DashboardDisplayHelper.MASKED_AMOUNT else "-${MoneyFormatter.format(openSession.cashOutMinor, currency)}")
                                    if (expected != null) {
                                        FinanceLine(if (isSw) "Salio linalotarajiwa" else "Expected Drawer Balance", displayMoney(expected), bold = true)
                                    } else {
                                        Text(
                                            expectedResult.exceptionOrNull()?.message ?: "Cash movement data needs review.",
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(enabled = expected != null, onClick = { cashInOutMode = true }) { Text("Cash In") }
                                        OutlinedButton(enabled = expected != null, onClick = { cashInOutMode = false }) { Text("Cash Out") }
                                        Button(enabled = expected != null, onClick = { showCloseDrawer = true }) { Text("Close & Reconcile") }
                                    }
                                }
                            }
                        }
                    }

                    items(state.cashSessions.filter { it.status == "CLOSED" }, key = { it.id }) { cs ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${cs.terminalName} • ${cs.cashierName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = (if (isSw) "Tofauti: " else "Variance: ") + displayMoney(cs.varianceMinor),
                                        color = if (cs.varianceMinor == 0L) posColors.success else posColors.warning,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Text(
                                    if (isSw) "Inatarajiwa ${displayMoney(cs.expectedClosingMinor)} • Halisi ${displayMoney(cs.actualClosingMinor)}"
                                    else "Expected ${displayMoney(cs.expectedClosingMinor)} • Actual ${displayMoney(cs.actualClosingMinor)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                    }
                }
            }
            1 -> {
                val filteredExpenses = remember(state.expenses, expenseSearchQuery) {
                    filterExpenseRecords(state.expenses, expenseSearchQuery)
                }
                val categoryTotals = remember(filteredExpenses) {
                    filteredExpenses.groupBy { it.category.ifBlank { "Operations" } }
                        .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
                        .entries
                        .sortedByDescending { it.value }
                }
                val displayedExpenseTotal = if (expenseSearchQuery.isBlank()) {
                    state.dashboard.totalExpensesMinor
                } else {
                    filteredExpenses.sumOf { it.amountMinor }
                }
                val stamp = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (expenseSearchQuery.isBlank()) {
                            if (isSw) "Jumla ya Matumizi: ${displayMoney(displayedExpenseTotal)}"
                            else "Total Expenses: ${displayMoney(displayedExpenseTotal)}"
                        } else {
                            if (isSw) "Matumizi Yanayolingana: ${displayMoney(displayedExpenseTotal)}"
                            else "Matching Expenses: ${displayMoney(displayedExpenseTotal)}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { showExpenseDialog = true }, modifier = Modifier.testTag("record_expense_button")) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Rekodi" else "Record Expense")
                    }
                }
                OutlinedTextField(
                    value = expenseSearchQuery,
                    onValueChange = { expenseSearchQuery = it },
                    label = { Text(if (isSw) "Tafuta gharama" else "Search expenses") },
                    placeholder = { Text(if (isSw) "Namba, jina, muuzaji, kundi..." else "Number, description, vendor, category...") },
                    singleLine = true,
                    trailingIcon = {
                        if (expenseSearchQuery.isNotBlank()) {
                            TextButton(onClick = { expenseSearchQuery = "" }, modifier = Modifier.testTag("expense_search_clear")) {
                                Text(if (isSw) "Futa" else "Clear")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("expense_search_input")
                )
                Text(
                    text = if (isSw) "Inaonyesha ${filteredExpenses.size} kati ya ${state.expenses.size}" else "Showing ${filteredExpenses.size} of ${state.expenses.size} expenses",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isSw) "Studio ya Template & Kuingiza kwa Wingi" else "Bulk Expense Template Studio",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isSw) "Pakua template ya Excel/CSV, jaza safu nyingi kwa pamoja na uhakiki kabla ya kuhifadhi."
                                else "Preview columns, compose or upload bulk Excel/CSV rows, validate & export branded reports.",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        Button(
                            onClick = onOpenExpenseTemplates,
                            modifier = Modifier.testTag("open_expense_template_studio_button")
                        ) {
                            Text(if (isSw) "Fungua Studio" else "Open Studio")
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { expenseTemplateXlsxLauncher.launch("universal_pos_expenses_template.xlsx") },
                        modifier = Modifier.testTag("expense_template_xlsx_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Template (.xlsx)" else "Template (.xlsx)")
                    }
                    OutlinedButton(
                        onClick = { expenseTemplateCsvLauncher.launch("universal_pos_expenses_template.csv") },
                        modifier = Modifier.testTag("expense_template_csv_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Template (.csv)" else "Template (.csv)")
                    }
                    OutlinedButton(
                        onClick = { expenseImportLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES) },
                        modifier = Modifier.testTag("expense_import_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Import Excel/CSV" else "Import Excel/CSV")
                    }
                    OutlinedButton(
                        enabled = state.expenses.isNotEmpty(),
                        onClick = { expenseExportXlsxLauncher.launch("universal_pos_expenses_$stamp.xlsx") },
                        modifier = Modifier.testTag("expense_export_xlsx_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export XLSX")
                    }
                    OutlinedButton(
                        enabled = state.expenses.isNotEmpty(),
                        onClick = { expenseExportCsvLauncher.launch("universal_pos_expenses_$stamp.csv") },
                        modifier = Modifier.testTag("expense_export_csv_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export CSV")
                    }
                    OutlinedButton(
                        enabled = state.expenses.isNotEmpty(),
                        onClick = { expenseExportPdfLauncher.launch("universal_pos_expenses_$stamp.pdf") },
                        modifier = Modifier.testTag("expense_export_pdf_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export PDF")
                    }
                }
                financeBanner?.let { banner ->
                    Surface(
                        color = posColors.successContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("finance_status_banner")
                    ) {
                        Text(banner, style = MaterialTheme.typography.bodySmall, color = posColors.success, modifier = Modifier.padding(10.dp))
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (categoryTotals.isNotEmpty()) {
                        item {
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(if (isSw) "Muhtasari wa Makundi" else "Category Breakdown", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    HorizontalDivider()
                                    categoryTotals.forEach { (cat, sum) ->
                                        FinanceLine(ExpenseCategoryCatalog.displayLabel(cat, isSw), MoneyFormatter.format(sum, currency))
                                    }
                                }
                            }
                        }
                    }
                    if (filteredExpenses.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        if (state.expenses.isEmpty()) {
                                            if (isSw) "Bado hakuna gharama zilizorekodiwa" else "No expenses recorded yet"
                                        } else {
                                            if (isSw) "Hakuna gharama zinazolingana na utafutaji" else "No expenses match this search"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (expenseSearchQuery.isNotBlank()) {
                                        TextButton(onClick = { expenseSearchQuery = "" }, modifier = Modifier.testTag("expense_search_empty_clear")) {
                                            Text(if (isSw) "Futa utafutaji" else "Clear search")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    items(filteredExpenses, key = { it.id }) { exp ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(exp.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${ExpenseCategoryCatalog.displayLabel(exp.category, isSw)} • ${exp.paymentMethod} • ${MoneyFormatter.formatTimestamp(exp.createdAt, tz, state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(MoneyFormatter.format(exp.amountMinor, currency), style = MaterialTheme.typography.titleSmall, color = posColors.danger, fontWeight = FontWeight.Bold)
                                UniversalActionMenuButton(record = exp.toOmniaRef(currency))
                            }
                        }
                    }
                }
            }
            2 -> PartyPaymentsRegisterTab(state, suiteState, currency, tz, viewModel, initialPaymentDirection, onPaymentDirectionConsumed)
            3 -> BankAndContraTab(state, suiteState, currency, viewModel)
            4 -> ChequesRegisterTab(state, suiteState, currency, viewModel)
            5 -> OtherIncomeTab(state, suiteState, currency, tz, viewModel)
            6 -> LoansAndEmiTab(state, suiteState, currency, viewModel)
            7 -> {
                Surface(color = posColors.warningContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.warning)
                        Text(
                            text = "Mobile Money APIs (M-Pesa, Airtel Money, Mixx by Yas, HaloPesa) are NOT CONFIGURED in this build. Records await verified callback or manual reconciliation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.warning
                        )
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.payments, key = { it.id }) { pay ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${pay.method} • ${pay.receiptNumber}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (pay.status == "CONFIRMED") posColors.successContainer else if (pay.status == "FAILED") posColors.dangerContainer else posColors.warningContainer
                                    ) {
                                        Text(
                                            text = pay.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pay.status == "CONFIRMED") posColors.success else if (pay.status == "FAILED") posColors.danger else posColors.warning,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    UniversalActionMenuButton(
                                        record = pay.toOmniaRef(currency),
                                        localHandlers = mapOf(
                                            OmniaIds.PAYMENT_OPEN_RECONCILE to { reconcileTarget = pay }
                                        )
                                    )
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("Ref: ${pay.providerRef} ${if (pay.providerTxId.isNotBlank()) "| TX: ${pay.providerTxId}" else ""}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        Text(MoneyFormatter.format(pay.amountMinor, currency), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    if (pay.status != "CONFIRMED") {
                                        OutlinedButton(onClick = { reconcileTarget = pay }) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reconcile")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            8 -> {
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        HybridExportToolbar(
                            onExportExcel = { excelLauncher.launch("accounting_pl_ledger_$stamp.xlsx") },
                            onExportPdf = { pdfLauncher.launch("profit_loss_statement_$stamp.pdf") },
                            onExportCsv = { csvLauncher.launch("profit_loss_statement_$stamp.csv") },
                            onPrintA4 = {
                                val html = ReceiptAndExportHelper.buildTabularReportHtml(
                                    businessName = bizName,
                                    businessMeta = bizMeta,
                                    title = plTable.title,
                                    subtitle = plTable.subtitle,
                                    kpis = plTable.kpis,
                                    headers = plTable.headers,
                                    rows = plTable.rows,
                                    totalsRow = plTable.totalsRow,
                                    rightAlignedColumns = plTable.rightAlignedColumns,
                                    business = state.activeBusiness
                                )
                                ReceiptAndExportHelper.printHtmlDocument(context, plTable.title, html, isA4 = true)
                            },
                            onShare = {
                                val text = buildString {
                                    appendLine("$bizName — ${plTable.title}")
                                    plTable.kpis.forEach { (k, v) -> appendLine("$k: $v") }
                                    appendLine("----------------")
                                    plTable.rows.forEach { appendLine(it.joinToString(" | ")) }
                                    if (plTable.totalsRow.isNotEmpty()) appendLine(plTable.totalsRow.joinToString(" | "))
                                }
                                ReceiptAndExportHelper.shareTextViaIntent(context, plTable.title, text)
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { firestoreWorkbookLauncher.launch("firestore_accounting_workbook_$stamp.xlsx") },
                                enabled = !isExportingPacket,
                                modifier = Modifier.testTag("finance_firestore_xlsx_button")
                            ) {
                                if (isExportingPacket) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Firestore Full Workbook (.xlsx)")
                            }
                            OutlinedButton(
                                onClick = { financialPacketPdfLauncher.launch("financial_statements_$stamp.pdf") },
                                enabled = !isExportingPacket,
                                modifier = Modifier.testTag("finance_financial_statements_pdf_button")
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Financial Statements (.pdf)")
                            }
                        }
                        financeBanner?.let { banner ->
                            Surface(
                                color = posColors.successContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            ) {
                                Text(banner, style = MaterialTheme.typography.bodySmall, color = posColors.success, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(plTable.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(plTable.subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                ProfessionalLedgerTable(
                                    headers = plTable.headers,
                                    rows = plTable.rows,
                                    totalsRow = plTable.totalsRow,
                                    rightAlignedColumns = plTable.rightAlignedColumns,
                                    modifier = Modifier.testTag("finance_pl_ledger_table")
                                )
                            }
                        }
                    }
                }
            }
            10 -> {
                CashInHandPanel(
                    table = cashInHandTable,
                    openSession = openSession,
                    journalEntries = state.journalEntries,
                    currency = currency,
                    isSwahili = isSw,
                    exportMessage = financeBanner,
                    onExportPdf = { pdfLauncher.launch("cash_in_hand.pdf") },
                    onExportCsv = { csvLauncher.launch("cash_in_hand.csv") }
                )
            }
            else -> {
                val bs = state.balanceSheet
                val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
                val bsRows = listOf(
                    listOf("ASSETS", "Total Business Assets (Cash + Bank + AR + Stock)", MoneyFormatter.format(bs.totalAssetsMinor, currency)),
                    listOf("LIABILITIES", "Total Payables & Tax Obligations", MoneyFormatter.format(bs.totalLiabilitiesMinor, currency)),
                    listOf("EQUITY", "Retained Earnings (Net Profit / Loss)", MoneyFormatter.format(bs.retainedEarningsMinor, currency))
                )
                val bsTotals = listOf(
                    "POSITION",
                    if (bs.isBalanced) "ASSETS = LIAB + EQUITY (BALANCED)" else "ACCOUNTING IMBALANCE",
                    MoneyFormatter.format(bs.totalLiabilitiesAndEquityMinor, currency)
                )

                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        HybridExportToolbar(
                            onExportExcel = { excelLauncher.launch("accounting_ledger_$stamp.xlsx") },
                            onExportPdf = { pdfLauncher.launch("general_ledger_$stamp.pdf") },
                            onExportCsv = { csvLauncher.launch("general_ledger_$stamp.csv") },
                            onPrintA4 = {
                                val html = ReceiptAndExportHelper.buildTabularReportHtml(
                                    businessName = bizName,
                                    businessMeta = bizMeta,
                                    title = generalLedgerTable.title,
                                    subtitle = generalLedgerTable.subtitle,
                                    kpis = generalLedgerTable.kpis,
                                    headers = generalLedgerTable.headers,
                                    rows = generalLedgerTable.rows,
                                    totalsRow = generalLedgerTable.totalsRow,
                                    rightAlignedColumns = generalLedgerTable.rightAlignedColumns,
                                    business = state.activeBusiness
                                )
                                ReceiptAndExportHelper.printHtmlDocument(context, generalLedgerTable.title, html, isA4 = true)
                            },
                            onShare = {
                                val text = buildString {
                                    appendLine("$bizName — ${generalLedgerTable.title}")
                                    generalLedgerTable.kpis.forEach { (k, v) -> appendLine("$k: $v") }
                                    appendLine("----------------")
                                    generalLedgerTable.rows.take(25).forEach { appendLine(it.joinToString(" | ")) }
                                }
                                ReceiptAndExportHelper.shareTextViaIntent(context, generalLedgerTable.title, text)
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { firestoreWorkbookLauncher.launch("firestore_accounting_workbook_$stamp.xlsx") },
                                enabled = !isExportingPacket,
                                modifier = Modifier.testTag("finance_ledgers_firestore_xlsx_button")
                            ) {
                                if (isExportingPacket) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Firestore Full Workbook (.xlsx)")
                            }
                            OutlinedButton(
                                onClick = { financialPacketPdfLauncher.launch("financial_statements_$stamp.pdf") },
                                enabled = !isExportingPacket,
                                modifier = Modifier.testTag("finance_ledgers_financial_statements_pdf_button")
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Financial Statements (.pdf)")
                            }
                        }
                        financeBanner?.let { banner ->
                            Surface(
                                color = posColors.successContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                            ) {
                                Text(banner, style = MaterialTheme.typography.bodySmall, color = posColors.success, modifier = Modifier.padding(10.dp))
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Balance Sheet Integrity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    PosStatusBadge(
                                        label = if (bs.isBalanced) "ASSETS = LIAB + EQUITY" else "IMBALANCE",
                                        foreground = if (bs.isBalanced) posColors.success else posColors.danger,
                                        container = if (bs.isBalanced) posColors.successContainer else posColors.dangerContainer
                                    )
                                }
                                ProfessionalLedgerTable(
                                    headers = listOf("Category", "Ledger Group", "Amount"),
                                    rows = bsRows,
                                    totalsRow = bsTotals,
                                    rightAlignedColumns = setOf(2),
                                    modifier = Modifier.testTag("finance_balance_sheet_table")
                                )
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Trial Balance (${state.trialBalance.size} Accounts)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                ProfessionalLedgerTable(
                                    headers = trialBalanceTable.headers,
                                    rows = trialBalanceTable.rows,
                                    totalsRow = trialBalanceTable.totalsRow,
                                    rightAlignedColumns = trialBalanceTable.rightAlignedColumns,
                                    emptyMessage = "No chart of accounts balances posted yet.",
                                    modifier = Modifier.testTag("finance_trial_balance_table")
                                )
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(generalLedgerTable.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(generalLedgerTable.subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedLedgerAccountCode == "ALL",
                                        onClick = { selectedLedgerAccountCode = "ALL" },
                                        label = { Text("All Accounts") }
                                    )
                                    state.trialBalance.forEach { acct ->
                                        FilterChip(
                                            selected = selectedLedgerAccountCode == acct.accountCode,
                                            onClick = { selectedLedgerAccountCode = acct.accountCode },
                                            label = { Text("${acct.accountCode} ${acct.accountName}") }
                                        )
                                    }
                                }
                                ProfessionalLedgerTable(
                                    headers = generalLedgerTable.headers,
                                    rows = generalLedgerTable.rows,
                                    totalsRow = generalLedgerTable.totalsRow,
                                    rightAlignedColumns = generalLedgerTable.rightAlignedColumns,
                                    emptyMessage = "No double-entry journal postings match this account filter.",
                                    maxVisibleRows = 200,
                                    modifier = Modifier.testTag("finance_general_ledger_table")
                                )
                            }
                        }
                    }

                    item {
                        Text("Voucher Audit Trail (${state.journalEntries.size} entries)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    items(state.journalEntries.take(25), key = { it.id }) { jrn ->
                        val balanced = jrn.totalDebitMinor == jrn.totalCreditMinor && jrn.totalDebitMinor > 0L
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${jrn.entryNumber} • ${jrn.sourceType}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    PosStatusBadge(
                                        label = if (balanced) "DR=CR ${MoneyFormatter.format(jrn.totalDebitMinor, currency)}" else "UNBALANCED",
                                        foreground = if (balanced) posColors.success else posColors.danger,
                                        container = if (balanced) posColors.successContainer else posColors.dangerContainer
                                    )
                                }
                                Text("${jrn.description} • ${MoneyFormatter.formatTimestamp(jrn.createdAt, tz, dateFormat)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                        }
                    }
                }
            }
        }
        }
        }
        }
    }

    if (showOpenDrawer) {
        var terminal by remember { mutableStateOf("POS-01") }
        var openingStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showOpenDrawer = false },
            title = { Text("Open Cash Drawer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = terminal, onValueChange = { terminal = it }, label = { Text("Terminal ID") }, singleLine = true)
                    OutlinedTextField(value = openingStr, onValueChange = { openingStr = it }, label = { Text("Opening Float ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.openCashDrawer(terminal.trim().ifBlank { "POS-01" }, MoneyFormatter.parseInputToMinor(openingStr, currency))
                    showOpenDrawer = false
                }) { Text("Open") }
            },
            dismissButton = { TextButton(onClick = { showOpenDrawer = false }) { Text("Cancel") } }
        )
    }

    cashInOutMode?.let { isCashIn ->
        var amtStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cashInOutMode = null },
            title = { Text(if (isCashIn) "Cash In (Float Addition)" else "Cash Out (Petty Cash / Drop)") },
            text = {
                OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Amount ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyFormatter.parseInputToMinor(amtStr, currency)
                    if (openSession != null && amt > 0L) viewModel.cashInOut(openSession, isCashIn, amt)
                    cashInOutMode = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { cashInOutMode = null }) { Text("Cancel") } }
        )
    }

    if (showCloseDrawer && openSession != null) {
        val expectedResult = remember(
            openSession.id,
            openSession.openingBalanceMinor,
            openSession.cashSalesMinor,
            openSession.cashInMinor,
            openSession.cashOutMinor
        ) {
            runCatching {
                space.altavox.domain.finance.CashDrawerReconciliationEngine.calculate(
                    openSession.openingBalanceMinor,
                    openSession.cashSalesMinor,
                    openSession.cashInMinor,
                    openSession.cashOutMinor,
                    0L
                )
            }
        }
        val expected = expectedResult.getOrNull()?.expectedClosingMinor
        var actualStr by remember(openSession.id) { mutableStateOf("") }
        val countedCash = MoneyFormatter.parseInputToMinor(actualStr, currency)
        AlertDialog(
            onDismissRequest = { showCloseDrawer = false },
            title = { Text("Close & Reconcile Cash Drawer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Opening float: ${MoneyFormatter.format(openSession.openingBalanceMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                    Text("Cash sales: ${MoneyFormatter.format(openSession.cashSalesMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                    Text("Cash In: ${MoneyFormatter.format(openSession.cashInMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                    Text("Cash Out: ${MoneyFormatter.format(openSession.cashOutMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider()
                    if (expected != null) {
                        Text("Expected Cash: ${MoneyFormatter.format(expected, currency)}", fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(
                            expectedResult.exceptionOrNull()?.message ?: "Cash movement data is invalid. Resolve it before closing.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    OutlinedTextField(
                        value = actualStr,
                        onValueChange = { actualStr = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(24) },
                        label = { Text("Counted Cash ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    if (actualStr.isNotBlank() && countedCash >= 0L && expected != null) {
                        val preview = runCatching {
                            space.altavox.domain.finance.CashDrawerReconciliationEngine.calculate(
                                openSession.openingBalanceMinor,
                                openSession.cashSalesMinor,
                                openSession.cashInMinor,
                                openSession.cashOutMinor,
                                countedCash
                            )
                        }.getOrNull()
                        preview?.let {
                            val label = when {
                                it.isBalanced -> "Drawer balances exactly"
                                it.varianceMinor < 0L -> "Cash shortage: ${MoneyFormatter.format(it.shortageMinor, currency)}"
                                else -> "Cash overage: ${MoneyFormatter.format(it.overageMinor, currency)}"
                            }
                            Text(
                                label,
                                color = if (it.isBalanced) posColors.success else posColors.danger,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = expected != null && actualStr.isNotBlank() && countedCash >= 0L,
                    onClick = {
                        viewModel.closeCashDrawer(openSession, countedCash)
                        showCloseDrawer = false
                    }
                ) { Text("Close Shift") }
            },
            dismissButton = { TextButton(onClick = { showCloseDrawer = false }) { Text("Cancel") } }
        )
    }

    if (showExpenseDialog) {
        val expenseRequestKey = remember { UUID.randomUUID().toString() }
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(ExpenseCategoryCatalog.OPERATIONS) }
        var amountStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text(if (isSw) "Rekodi Gharama za Biashara" else "Record Business Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(if (isSw) "Jina la gharama*" else "Expense Title*") }, singleLine = true)
                    Text(if (isSw) "Chagua kundi la gharama" else "Choose expense category", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExpenseCategoryCatalog.options.forEach { option ->
                            FilterChip(
                                selected = category == option.code,
                                onClick = { category = option.code },
                                label = { Text(option.label(isSw)) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = ExpenseCategoryCatalog.displayLabel(category, isSw),
                        onValueChange = { category = it },
                        label = { Text(if (isSw) "Msimbo/jina la kundi" else "Category code or custom name") },
                        singleLine = true
                    )
                    Text(
                        if (isSw) "Chagua kundi linalofanana na gharama ya biashara yako. Bidhaa zilizonunuliwa kwa ajili ya kuuza ziwekwe Inventory/Purchases, si gharama za uendeshaji."
                        else "Choose the category that best describes the cost for your business. Goods purchased for resale belong in Inventory/Purchases, not operating expenses.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Amount ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK_TRANSFER", "MPESA").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                val amt = MoneyFormatter.parseInputToMinor(amountStr, currency)
                Button(enabled = title.isNotBlank() && amt > 0L, onClick = {
                    viewModel.recordExpense(title.trim(), category.trim(), amt, method, notes.trim(), expenseRequestKey)
                    showExpenseDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("Cancel") } }
        )
    }

    reconcileTarget?.let { pay ->
        var txId by remember { mutableStateOf(pay.providerTxId) }
        AlertDialog(
            onDismissRequest = { reconcileTarget = null },
            title = { Text("Reconcile ${pay.method}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Receipt: ${pay.receiptNumber} • Amount: ${MoneyFormatter.format(pay.amountMinor, currency)}")
                    Text("Ref: ${pay.providerRef}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = txId, onValueChange = { txId = it }, label = { Text("Provider Transaction ID*") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = txId.isNotBlank(), onClick = {
                    viewModel.reconcilePayment(pay, "CONFIRMED", txId.trim())
                    reconcileTarget = null
                }) { Text("Confirm Paid") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.reconcilePayment(pay, "FAILED", txId.trim().ifBlank { "FAILED" })
                        reconcileTarget = null
                    }) { Text("Mark Failed", color = posColors.danger) }
                    TextButton(onClick = { reconcileTarget = null }) { Text("Cancel") }
                }
            }
        )
    }

    expenseImportPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = {
                expenseImportPreview = null
                pendingExpenseImport = emptyList()
            },
            title = { Text(if (isSw) "Hakiki kabla ya kuingiza matumizi" else "Review expense import") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag("expense_import_preview"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (isSw)
                            "Jumla: ${preview.totalRows} • Zimekubaliwa: ${preview.accepted.size} • Zimekataliwa: ${preview.rejected.size}"
                        else
                            "Rows: ${preview.totalRows} • Ready: ${preview.accepted.size} • Rejected: ${preview.rejected.size}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        if (isSw) "Hakiki hii haijahifadhi bado. Unaweza kughairi au kuendelea na safu zilizokubaliwa."
                        else "Nothing has been saved yet. Cancel or confirm importing the validated expense rows.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (preview.accepted.isNotEmpty()) {
                        Text(
                            if (isSw) "Zitakazoingizwa" else "Ready to import",
                            style = MaterialTheme.typography.titleSmall
                        )
                        preview.accepted.take(8).forEach { exp ->
                            Text(
                                "• ${exp.title} | ${ExpenseCategoryCatalog.displayLabel(exp.category, isSw)} | ${MoneyFormatter.format(exp.amountMinor, currency)} (${exp.paymentMethod})",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (preview.accepted.size > 8) {
                            Text("…and ${preview.accepted.size - 8} more ready rows", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (preview.rejected.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            if (isSw) "Safu zilizokataliwa" else "Rejected rows",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        preview.rejected.take(12).forEach { rejected ->
                            Text(
                                "Row ${rejected.rowNumber}: ${rejected.candidate.title.ifBlank { "(no description)" }} — ${rejected.reasons.joinToString { it.name }}",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (preview.rejected.size > 12) {
                            Text("…and ${preview.rejected.size - 12} more rejected rows", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = preview.accepted.isNotEmpty(),
                    modifier = Modifier.testTag("confirm_expense_import"),
                    onClick = {
                        viewModel.importExpenses(pendingExpenseImport)
                        expenseImportPreview = null
                        pendingExpenseImport = emptyList()
                    }
                ) {
                    Text(
                        if (isSw) "Ingiza zilizokubaliwa (${preview.accepted.size})"
                        else "Import ready rows (${preview.accepted.size})"
                    )
                }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.testTag("cancel_expense_import"),
                    onClick = {
                        expenseImportPreview = null
                        pendingExpenseImport = emptyList()
                    }
                ) { Text(if (isSw) "Ghairi" else "Cancel") }
            }
        )
    }
}

@Composable
private fun FinanceLine(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

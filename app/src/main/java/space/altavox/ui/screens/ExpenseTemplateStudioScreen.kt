package space.altavox.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.ExpenseCategoryCatalog
import space.altavox.domain.finance.ExpenseImportCandidate
import space.altavox.domain.finance.ExpenseImportRejection
import space.altavox.domain.finance.ExpenseImportValidationEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Business
import space.altavox.domain.model.PosPermission
import space.altavox.domain.reports.UniversalReportBuilder
import space.altavox.ui.PosUiState
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.PosSectionCard
import space.altavox.ui.components.PosSectionHeading
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseTemplateStudioScreen(
    state: PosUiState,
    onImportExpenses: (List<ExpenseImportCandidate>) -> Unit,
    onBack: () -> Unit,
    onNotify: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    val biz = state.activeBusiness ?: Business(name = "Universal POS")
    val currency = biz.currency.ifBlank { "TZS" }
    val dateFormat = biz.dateFormat.ifBlank { "DD/MM/YYYY" }
    val tz = biz.timezone.ifBlank { TimeZone.getDefault().id }
    val canAccessExpenses = (state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
        state.hasPermission(PosPermission.MANAGE_ACCOUNTING)) || state.activeBusiness == null

    val brandAccentColor = remember(biz.invoiceAccentColorHex) {
        runCatching {
            Color(android.graphics.Color.parseColor(biz.invoiceAccentColorHex.ifBlank { "#1D4ED8" }))
        }.getOrElse { Color(0xFF1D4ED8) }
    }
    val bizMeta = remember(currency, state.activeBranch?.name, biz.tinNumber) {
        buildString {
            append("Currency: $currency")
            state.activeBranch?.let { append(" | Branch: ${it.name}") }
            biz.tinNumber.takeIf { it.isNotBlank() }?.let { append(" | TIN: $it") }
        }
    }
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.US).format(Date()) }
    val stamp = remember { SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) }

    val stagingRows = remember { mutableStateListOf<ExpenseImportCandidate>() }
    val stagingValidation = remember(stagingRows.toList(), state.expenses) {
        ExpenseImportValidationEngine.validate(
            incoming = stagingRows.toList(),
            existing = state.expenses
        )
    }

    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showCategoriesGuide by remember { mutableStateOf(false) }
    var exportCategoryFilter by remember { mutableStateOf("ALL") }

    // Quick row composer state
    var rowTitleInput by remember { mutableStateOf("") }
    var rowFirmInput by remember { mutableStateOf("") }
    var rowAmountInput by remember { mutableStateOf("") }
    var rowCategoryCode by remember { mutableStateOf(ExpenseCategoryCatalog.UTILITIES) }
    var rowPaymentMethod by remember { mutableStateOf("CASH") }
    var rowTaxEnabled by remember { mutableStateOf(false) }
    var rowTaxInput by remember { mutableStateOf("") }
    var rowNotesInput by remember { mutableStateOf("") }

    val filteredExportExpenses = remember(state.expenses, exportCategoryFilter) {
        if (exportCategoryFilter == "ALL") state.expenses
        else state.expenses.filter { it.category == exportCategoryFilter }
    }
    val exportLedgerTable = remember(filteredExportExpenses, currency, tz, dateFormat, isSw) {
        UniversalReportBuilder.buildExpensesLedgerTable(
            expenses = filteredExportExpenses,
            currency = currency,
            timezone = tz,
            dateFormat = dateFormat,
            isSwahili = isSw
        )
    }
    val templateWorkbook = remember(currency, isSw) {
        ExcelWorkbookEngine.buildExpenseImportTemplateWorkbook(currency = currency, isSwahili = isSw)
    }
    val templateSheet = templateWorkbook.first()

    val downloadTemplateXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, templateWorkbook, business = state.activeBusiness)
                .onSuccess {
                    val msg = if (isSw) "Template ya Expenses (.xlsx) imehifadhiwa" else "Expense Excel template (.xlsx) saved"
                    statusBanner = msg
                    onNotify(msg)
                }
                .onFailure { err ->
                    statusBanner = "Template download failed: ${err.message}"
                }
        }
    }

    val downloadTemplateCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ExcelWorkbookEngine.buildExpenseImportTemplateCsv(currency = currency, isSwahili = isSw)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                    ?: error("Unable to open CSV output stream")
            }.onSuccess {
                val msg = if (isSw) "Template ya Expenses (.csv) imehifadhiwa" else "Expense CSV template (.csv) saved"
                statusBanner = msg
                onNotify(msg)
            }.onFailure { err ->
                statusBanner = "CSV template failed: ${err.message}"
            }
        }
    }

    val uploadSpreadsheetLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val parsedResult = runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected file")
                require(bytes.isNotEmpty()) { "Selected file is empty" }
                ExcelWorkbookEngine.parseExpensesFromSpreadsheetBytes(
                    bytes = bytes,
                    currency = currency,
                    defaultDateIso = todayIso
                )
            }
            parsedResult.onSuccess { parsed ->
                if (parsed.isEmpty()) {
                    val msg = if (isSw) {
                        "Hakuna safu za matumizi zilizopatikana kwenye faili. Angalia vichwa vya safu."
                    } else {
                        "No expense rows found. Verify spreadsheet column headers and data rows."
                    }
                    statusBanner = msg
                    onNotify(msg)
                } else {
                    stagingRows.addAll(parsed)
                    val msg = if (isSw) {
                        "Safu ${parsed.size} zimepakiwa kwenye hakiki ya uingizaji."
                    } else {
                        "Loaded ${parsed.size} row(s) into bulk staging preview."
                    }
                    statusBanner = msg
                    onNotify(msg)
                }
            }.onFailure { err ->
                val msg = "Spreadsheet read failed: ${err.message ?: "unknown error"}"
                statusBanner = msg
                onNotify(msg)
            }
        }
    }

    val exportXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildExpensesWorkbook(state.activeBusiness, filteredExportExpenses, isSw)
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess {
                    val msg = if (isSw) "Matumizi yamehamishwa kwenda Excel (.xlsx)" else "Expenses exported to Excel (.xlsx)"
                    statusBanner = msg
                    onNotify(msg)
                }
                .onFailure { err -> statusBanner = "Expense Excel export failed: ${err.message}" }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val csv = ReceiptAndExportHelper.buildGenericCsv(
                    title = exportLedgerTable.title,
                    headers = exportLedgerTable.headers,
                    rows = exportLedgerTable.rows,
                    totalsRow = exportLedgerTable.totalsRow
                )
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                    ?: error("Unable to open CSV output stream")
            }.onSuccess {
                val msg = if (isSw) "Matumizi yamehamishwa kwenda CSV" else "Expenses exported to CSV"
                statusBanner = msg
                onNotify(msg)
            }.onFailure { err -> statusBanner = "Expense CSV export failed: ${err.message}" }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = biz.name,
                businessMeta = bizMeta,
                title = exportLedgerTable.title,
                subtitle = exportLedgerTable.subtitle,
                kpis = exportLedgerTable.kpis,
                headers = exportLedgerTable.headers,
                rows = exportLedgerTable.rows,
                totalsRow = exportLedgerTable.totalsRow,
                rightAlignedColumns = exportLedgerTable.rightAlignedColumns,
                business = state.activeBusiness
            ).onSuccess {
                val msg = if (isSw) "Ripoti ya Matumizi (.pdf) imehifadhiwa" else "Expenses PDF report saved"
                statusBanner = msg
                onNotify(msg)
            }.onFailure { err -> statusBanner = "Expense PDF export failed: ${err.message}" }
        }
    }

    val acceptedBatchTotalMinor = stagingValidation.accepted.sumOf { it.amountMinor + it.taxMinor }
    val loggedTotalMinor = state.expenses.sumOf { it.amountMinor }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("expense_template_studio_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Unified active business header & navigation
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, brandAccentColor.copy(alpha = 0.28f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(brandAccentColor)
                    )
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("expense_template_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isSw) "Rudi nyuma" else "Go back"
                                )
                            }
                            BusinessLogoBadge(
                                logoBase64 = biz.logoBase64,
                                businessName = biz.name,
                                logoUrl = biz.logoUrl,
                                sizeDp = 42.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isSw) "Studio ya Template za Matumizi" else "Expense Template Studio",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (isSw) {
                                        "${biz.name} • Pakua template, ingiza kwa wingi (.xlsx/.csv) na hamisha"
                                    } else {
                                        "${biz.name} • Template download, bulk CSV/Excel upload & register export"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            }
                            PosStatusBadge(
                                label = currency,
                                foreground = brandAccentColor,
                                container = brandAccentColor.copy(alpha = 0.12f)
                            )
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val itemsPerRow = if (maxWidth >= 600.dp) 4 else 2
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                maxItemsInEachRow = itemsPerRow
                            ) {
                                StudioKpiTile(
                                    label = if (isSw) "Risiti Zilizopo" else "Logged Vouchers",
                                    value = "${state.expenses.size}",
                                    accentColor = brandAccentColor,
                                    modifier = Modifier.weight(1f)
                                )
                                StudioKpiTile(
                                    label = if (isSw) "Jumla Iliyopo" else "Total Logged",
                                    value = MoneyFormatter.format(loggedTotalMinor, currency),
                                    accentColor = posColors.danger,
                                    modifier = Modifier.weight(1f)
                                )
                                StudioKpiTile(
                                    label = if (isSw) "Kwenye Foleni" else "Staged Rows",
                                    value = "${stagingRows.size}",
                                    accentColor = posColors.accentBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                StudioKpiTile(
                                    label = if (isSw) "Tayari Kuingizwa" else "Ready to Post",
                                    value = "${stagingValidation.accepted.size}",
                                    accentColor = posColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!canAccessExpenses) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = posColors.dangerContainer,
                    modifier = Modifier.fillMaxWidth().testTag("expense_studio_permission_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.danger)
                        Text(
                            text = if (isSw) {
                                "Ruhusa ya ACCESS_FINANCIALS au MANAGE_ACCOUNTING inahitajika kuchapisha matumizi."
                            } else {
                                "ACCESS_FINANCIALS or MANAGE_ACCOUNTING permission is required to post bulk expenses."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.danger
                        )
                    }
                }
            }
        }

        statusBanner?.let { banner ->
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = posColors.successContainer,
                    modifier = Modifier.fillMaxWidth().testTag("expense_studio_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = posColors.success)
                        Text(banner, style = MaterialTheme.typography.bodySmall, color = posColors.success, modifier = Modifier.weight(1f))
                        TextButton(onClick = { statusBanner = null }) {
                            Text(if (isSw) "Funga" else "Dismiss")
                        }
                    }
                }
            }
        }

        // STEP 1: Blank Fill-in Template Schema & Download
        item {
            PosSectionCard {
                PosSectionHeading(
                    title = if (isSw) "1. Template ya Kujaza (.xlsx & .csv)" else "1. Expense Fill-In Template (.xlsx & .csv)",
                    supportingText = if (isSw) {
                        "Pakua faili yenye mpangilio sahihi wa safu na mwongozo wa makundi ya matumizi."
                    } else {
                        "Download a pre-formatted sheet with currency-matched examples and category codes."
                    }
                ) {
                    PosStatusBadge(
                        label = "11 COLS",
                        foreground = brandAccentColor,
                        container = brandAccentColor.copy(alpha = 0.12f),
                        icon = Icons.Filled.TableChart
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { downloadTemplateXlsxLauncher.launch("universal_pos_expenses_template.xlsx") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_download_template_xlsx")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = if (isSw) "Pakua Excel Template" else "Download Excel Template", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Pakua Template (.xlsx)" else "Download Excel (.xlsx)")
                    }
                    OutlinedButton(
                        onClick = { downloadTemplateCsvLauncher.launch("universal_pos_expenses_template.csv") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_download_template_csv")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = if (isSw) "Pakua CSV Template" else "Download CSV Template", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Pakua Template (.csv)" else "Download CSV (.csv)")
                    }
                    OutlinedButton(
                        onClick = { showCategoriesGuide = !showCategoriesGuide },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_toggle_categories_guide")
                    ) {
                        Icon(Icons.Filled.Category, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (showCategoriesGuide) {
                                if (isSw) "Ficha Makundi" else "Hide Categories Guide"
                            } else {
                                if (isSw) "Mwongozo wa Makundi (${ExpenseCategoryCatalog.options.size})" else "Categories Guide (${ExpenseCategoryCatalog.options.size})"
                            }
                        )
                    }
                }

                // Visual Template Preview Table styled with business accent
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, posColors.border),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_template_schema_preview")
                ) {
                    Column(
                        modifier = Modifier
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(biz.name.ifBlank { "Universal POS" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(if (isSw) "MCHANGANUO WA MATUMIZI • ONYESHO HALISI" else "EXPENSE REGISTER • REAL FORMAT PREVIEW", style = MaterialTheme.typography.labelSmall, color = brandAccentColor)
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = brandAccentColor.copy(alpha = 0.12f)) {
                                Text(biz.currency.ifBlank { "TZS" }, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = brandAccentColor)
                            }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                        Row(
                            modifier = Modifier
                                .background(brandAccentColor, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            templateSheet.headers.forEach { header ->
                                Text(
                                    text = header,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.width(120.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        templateSheet.rows.forEach { sampleRow ->
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                sampleRow.forEachIndexed { colIdx, value ->
                                    Text(
                                        text = value?.toString().orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        textAlign = if (colIdx in templateSheet.numericColumns) TextAlign.End else TextAlign.Start,
                                        modifier = Modifier.width(120.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (showCategoriesGuide) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("expense_categories_guide_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isSw) {
                                    "Bofya kundi ili kulichagua kwenye fomu ya kuongeza safu (au tumia msimbo huu kwenye Excel/CSV):"
                                } else {
                                    "Tap a category below to select it in the row builder (or enter its code/name in Excel/CSV):"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExpenseCategoryCatalog.options.forEach { opt ->
                                    FilterChip(
                                        selected = rowCategoryCode == opt.code,
                                        onClick = { rowCategoryCode = opt.code },
                                        label = { Text("${opt.code} · ${opt.label(isSw)}") },
                                        modifier = Modifier.testTag("guide_cat_${opt.code}")
                                    )
                                }
                            }
                            Text(
                                text = "Accepted Payment Methods: CASH, MPESA, AIRTEL_MONEY, MIXX_BY_YAS, HALOPESA, BANK_TRANSFER, CARD",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                }
            }
        }
        }

        // STEP 2: Bulk Spreadsheet Upload + Quick Multi-Row Staging Builder
        item {
            PosSectionCard {
                PosSectionHeading(
                    title = if (isSw) "2. Pakia CSV/Excel au Jaza kwa Wingi" else "2. Upload CSV/Excel or Compose Bulk Batch",
                    supportingText = if (isSw) {
                        "Pakia faili ya Excel/CSV au jaza safu nyingi hapa hapa na uhakiki kabla ya kuhifadhi."
                    } else {
                        "Import rows from a spreadsheet or compose multiple expense lines with live validation."
                    }
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { uploadSpreadsheetLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_upload_spreadsheet_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = if (isSw) "Pakia faili" else "Upload spreadsheet", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Pakia Excel / CSV" else "Upload Excel / CSV")
                    }
                    OutlinedButton(
                        onClick = {
                            val sampleAmtOne = if (MoneyFormatter.isTwoDecimalCurrency(currency)) 5000L else 50000L
                            val sampleAmtTwo = if (MoneyFormatter.isTwoDecimalCurrency(currency)) 1500L else 15000L
                            stagingRows.add(
                                ExpenseImportCandidate(
                                    expenseDateIso = todayIso,
                                    expenseTimeLabel = nowTime,
                                    firmName = "TANESCO",
                                    title = if (isSw) "LUKU ya Duka" else "Monthly Electricity Token",
                                    category = ExpenseCategoryCatalog.UTILITIES,
                                    paymentMethod = "MPESA",
                                    amountMinor = sampleAmtOne
                                )
                            )
                            stagingRows.add(
                                ExpenseImportCandidate(
                                    expenseDateIso = todayIso,
                                    expenseTimeLabel = nowTime,
                                    firmName = "Stationery Hub",
                                    title = if (isSw) "Roli za Karatasi ya Risiti" else "Receipt Printer Paper Rolls",
                                    category = ExpenseCategoryCatalog.OFFICE_SUPPLIES,
                                    paymentMethod = "CASH",
                                    amountMinor = sampleAmtTwo
                                )
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_load_sample_rows_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isSw) "Ongeza Mfano (2)" else "Load Sample (2)")
                    }
                    if (stagingRows.isNotEmpty()) {
                        TextButton(
                            onClick = { stagingRows.clear() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("studio_clear_staging_button")
                        ) {
                            Text(if (isSw) "Futa Zote" else "Clear Staging", color = posColors.danger)
                        }
                    }
                }
            }
        }

        // STEP 2B: Quick In-App Row Builder & Live Validation Summary
        item {
            PosSectionCard {
                Text(
                    text = if (isSw) "Ongeza Safu Kwenye Foleni" else "Quick Row Builder",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 600.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rowTitleInput,
                                onValueChange = { rowTitleInput = it },
                                label = { Text(if (isSw) "Maelezo ya Gharama*" else "Expense Title / Description*") },
                                singleLine = true,
                                modifier = Modifier.weight(1.4f).testTag("staging_title_input")
                            )
                            OutlinedTextField(
                                value = rowFirmInput,
                                onValueChange = { rowFirmInput = it },
                                label = { Text(if (isSw) "Mpokeaji / Duka" else "Vendor / Firm") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("staging_firm_input")
                            )
                            OutlinedTextField(
                                value = rowAmountInput,
                                onValueChange = { rowAmountInput = it },
                                label = { Text("Amount ($currency)*") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(0.8f).testTag("staging_amount_input")
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rowTitleInput,
                                onValueChange = { rowTitleInput = it },
                                label = { Text(if (isSw) "Maelezo ya Gharama*" else "Expense Title / Description*") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("staging_title_input")
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = rowFirmInput,
                                    onValueChange = { rowFirmInput = it },
                                    label = { Text(if (isSw) "Mpokeaji / Duka" else "Vendor / Firm") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("staging_firm_input")
                                )
                                OutlinedTextField(
                                    value = rowAmountInput,
                                    onValueChange = { rowAmountInput = it },
                                    label = { Text("Amount ($currency)*") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("staging_amount_input")
                                )
                            }
                        }
                    }
                }

                // Category chips (top quick access + currently chosen if custom/beyond top 6)
                val quickCategories = remember(rowCategoryCode) {
                    val base = ExpenseCategoryCatalog.options.take(8)
                    if (base.any { it.code == rowCategoryCode }) base
                    else base + ExpenseCategoryCatalog.options.filter { it.code == rowCategoryCode }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickCategories.forEach { opt ->
                        FilterChip(
                            selected = rowCategoryCode == opt.code,
                            onClick = { rowCategoryCode = opt.code },
                            label = { Text(opt.label(isSw)) },
                            modifier = Modifier.testTag("staging_cat_${opt.code}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("CASH", "MPESA", "AIRTEL_MONEY", "BANK_TRANSFER", "CARD").forEach { method ->
                        FilterChip(
                            selected = rowPaymentMethod == method,
                            onClick = { rowPaymentMethod = method },
                            label = { Text(method) },
                            modifier = Modifier.testTag("staging_method_$method")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Switch(
                            checked = rowTaxEnabled,
                            onCheckedChange = { rowTaxEnabled = it },
                            modifier = Modifier.testTag("staging_tax_switch")
                        )
                        Text(if (isSw) "Kodi / VAT" else "Tax / VAT", style = MaterialTheme.typography.bodySmall)
                    }
                    if (rowTaxEnabled) {
                        OutlinedTextField(
                            value = rowTaxInput,
                            onValueChange = { rowTaxInput = it },
                            label = { Text("Tax ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("staging_tax_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = rowNotesInput,
                            onValueChange = { rowNotesInput = it },
                            label = { Text(if (isSw) "Maelezo ya ziada" else "Notes (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("staging_notes_input")
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val amtMinor = MoneyFormatter.parseInputToMinor(rowAmountInput, currency)
                        val taxMinor = if (rowTaxEnabled) MoneyFormatter.parseInputToMinor(rowTaxInput, currency) else 0L
                        stagingRows.add(
                            ExpenseImportCandidate(
                                expenseDateIso = todayIso,
                                expenseTimeLabel = nowTime,
                                firmName = rowFirmInput.trim(),
                                title = rowTitleInput.trim(),
                                category = rowCategoryCode,
                                paymentMethod = rowPaymentMethod,
                                amountMinor = amtMinor,
                                taxEnabled = rowTaxEnabled || taxMinor > 0L,
                                taxMinor = taxMinor,
                                notes = rowNotesInput.trim()
                            )
                        )
                        rowTitleInput = ""
                        rowFirmInput = ""
                        rowAmountInput = ""
                        rowTaxInput = ""
                        rowNotesInput = ""
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("staging_add_row_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Ongeza Safu Kwenye Foleni" else "Add Row to Batch")
                }

                // Batch validation summary bar
                if (stagingRows.isNotEmpty()) {
                    HorizontalDivider()
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PosStatusBadge(
                            label = if (isSw) "Zimekubaliwa: ${stagingValidation.accepted.size}" else "Ready: ${stagingValidation.accepted.size}",
                            foreground = posColors.success,
                            container = posColors.successContainer,
                            icon = Icons.Filled.CheckCircle
                        )
                        if (stagingValidation.rejected.isNotEmpty()) {
                            PosStatusBadge(
                                label = if (isSw) "Zimekataliwa: ${stagingValidation.rejected.size}" else "Rejected: ${stagingValidation.rejected.size}",
                                foreground = posColors.danger,
                                container = posColors.dangerContainer,
                                icon = Icons.Filled.Warning
                            )
                        }
                        PosStatusBadge(
                            label = if (isSw) {
                                "Jumla Tayari: ${MoneyFormatter.format(acceptedBatchTotalMinor, currency)}"
                            } else {
                                "Batch Total: ${MoneyFormatter.format(acceptedBatchTotalMinor, currency)}"
                            },
                            foreground = brandAccentColor,
                            container = brandAccentColor.copy(alpha = 0.12f)
                        )
                    }
                }
            }
        }

        // Staged Rows List (Rendered inside LazyColumn for responsive scrolling)
        if (stagingRows.isNotEmpty()) {
            itemsIndexed(stagingRows) { idx, candidate ->
                val rowNumber = idx + 2
                val rejection = stagingValidation.rejected.firstOrNull { it.rowNumber == rowNumber }
                val isRejected = rejection != null
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRejected) posColors.dangerContainer.copy(alpha = 0.4f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isRejected) posColors.danger.copy(alpha = 0.45f) else posColors.border
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("staging_row_card_$idx")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PosStatusBadge(
                                    label = if (isRejected) (if (isSw) "IMEKATALIWA" else "REJECTED") else (if (isSw) "TAYARI" else "READY"),
                                    foreground = if (isRejected) posColors.danger else posColors.success,
                                    container = if (isRejected) posColors.dangerContainer else posColors.successContainer
                                )
                                Text(
                                    text = candidate.title.ifBlank { if (isSw) "(Bila Maelezo)" else "(Missing Description)" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = buildString {
                                    if (candidate.firmName.isNotBlank()) append("${candidate.firmName} • ")
                                    append(ExpenseCategoryCatalog.displayLabel(candidate.category, isSw))
                                    append(" • ${ExpenseImportValidationEngine.normalizePaymentMethod(candidate.paymentMethod)}")
                                    if (candidate.expenseDateIso.isNotBlank()) append(" • ${candidate.expenseDateIso}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                            if (rejection != null) {
                                Text(
                                    text = rejection.reasons.joinToString(" • ") { formatRejectionReason(it, isSw) },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.danger,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Text(
                            text = MoneyFormatter.format(candidate.amountMinor, currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isRejected) posColors.danger else MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { stagingRows.removeAt(idx) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("staging_remove_row_$idx")
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = if (isSw) "Ondoa safu" else "Remove staged row",
                                tint = posColors.danger
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    enabled = canAccessExpenses && stagingValidation.accepted.isNotEmpty(),
                    onClick = {
                        val ready = stagingValidation.accepted.toList()
                        val remainingRejected = stagingValidation.rejected.map { it.candidate }
                        onImportExpenses(ready)
                        stagingRows.clear()
                        stagingRows.addAll(remainingRejected)
                        statusBanner = if (isSw) {
                            "Matumizi ${ready.size} yamepelekwa kuhifadhiwa."
                        } else {
                            "Submitted ${ready.size} validated expense(s) to ledger."
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("studio_post_bulk_expenses_button")
                ) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isSw) {
                            "Hifadhi Matumizi Tayari (${stagingValidation.accepted.size})"
                        } else {
                            "Post Valid Expenses (${stagingValidation.accepted.size})"
                        }
                    )
                }
            }
        }

        // STEP 3: Export Current Expense Register (.xlsx / .csv / .pdf)
        item {
            PosSectionCard {
                PosSectionHeading(
                    title = if (isSw) "3. Hamisha Orodha ya Matumizi" else "3. Export Expense Register",
                    supportingText = if (isSw) {
                        "Chuja kwa kundi kisha hamisha kwenda Excel, CSV au PDF yenye nembo ya biashara."
                    } else {
                        "Filter by category and export branded spreadsheets or PDF ledger reports."
                    }
                )

                val presentCategories = remember(state.expenses) {
                    state.expenses.map { it.category.ifBlank { ExpenseCategoryCatalog.OPERATIONS } }.distinct().sorted()
                }
                if (presentCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = exportCategoryFilter == "ALL",
                            onClick = { exportCategoryFilter = "ALL" },
                            label = { Text(if (isSw) "Zote (${state.expenses.size})" else "All (${state.expenses.size})") },
                            modifier = Modifier.testTag("export_filter_ALL")
                        )
                        presentCategories.forEach { cat ->
                            val count = state.expenses.count { it.category == cat }
                            FilterChip(
                                selected = exportCategoryFilter == cat,
                                onClick = { exportCategoryFilter = cat },
                                label = { Text("${ExpenseCategoryCatalog.displayLabel(cat, isSw)} ($count)") },
                                modifier = Modifier.testTag("export_filter_$cat")
                            )
                        }
                    }
                }

                val filteredTotal = filteredExportExpenses.sumOf { it.amountMinor }
                Text(
                    text = if (isSw) {
                        "Safu zinazohamishwa: ${filteredExportExpenses.size} • Jumla: ${MoneyFormatter.format(filteredTotal, currency)}"
                    } else {
                        "Selected records: ${filteredExportExpenses.size} • Total: ${MoneyFormatter.format(filteredTotal, currency)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = filteredExportExpenses.isNotEmpty(),
                        onClick = { exportXlsxLauncher.launch("universal_pos_expenses_$stamp.xlsx") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_export_xlsx_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = if (isSw) "Hamisha Excel" else "Export Excel", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export XLSX")
                    }
                    OutlinedButton(
                        enabled = filteredExportExpenses.isNotEmpty(),
                        onClick = { exportCsvLauncher.launch("universal_pos_expenses_$stamp.csv") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_export_csv_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = if (isSw) "Hamisha CSV" else "Export CSV", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export CSV")
                    }
                    OutlinedButton(
                        enabled = filteredExportExpenses.isNotEmpty(),
                        onClick = { exportPdfLauncher.launch("universal_pos_expenses_$stamp.pdf") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("studio_export_pdf_button")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = if (isSw) "Hamisha PDF" else "Export PDF", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF")
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioKpiTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LocalPosColors.current.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatRejectionReason(reason: ExpenseImportRejection, isSw: Boolean): String = when (reason) {
    ExpenseImportRejection.MISSING_TITLE -> if (isSw) "Maelezo yanakosekana" else "Missing description"
    ExpenseImportRejection.INVALID_TITLE_LENGTH -> if (isSw) "Urefu wa maelezo si sahihi (2–140)" else "Title must be 2–140 chars"
    ExpenseImportRejection.INVALID_CATEGORY -> if (isSw) "Kundi si sahihi" else "Invalid category"
    ExpenseImportRejection.INVALID_AMOUNT -> if (isSw) "Kiasi lazima kiwe > 0" else "Amount must be > 0"
    ExpenseImportRejection.INVALID_TAX -> if (isSw) "Kodi si sahihi" else "Invalid tax amount"
    ExpenseImportRejection.INVALID_PAYMENT_METHOD -> if (isSw) "Njia ya malipo si sahihi" else "Invalid payment method"
    ExpenseImportRejection.NOTES_TOO_LONG -> if (isSw) "Maelezo ya ziada marefu mno" else "Notes exceed 300 chars"
    ExpenseImportRejection.DUPLICATE_EXPENSE_NUMBER -> if (isSw) "Namba ya risiti imejirudia" else "Duplicate expense number"
}

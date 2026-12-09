package space.altavox.ui.screens.paper

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import space.altavox.data.local.PaperSettingsEntity
import space.altavox.domain.model.Business
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.PaperAllocationStrategy
import space.altavox.domain.paper.PaperCostReportFilter
import space.altavox.domain.paper.PaperCostingPolicy
import space.altavox.domain.paper.PaperReportType
import space.altavox.ui.components.HybridExportToolbar
import space.altavox.ui.components.ProfessionalLedgerTable
import space.altavox.ui.export.ExcelSheetData
import space.altavox.ui.export.ExcelWorkbookExporter
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.export.UniversalReportExportHelper
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaperReportsTab(
    uiState: PaperWorkspaceUiState,
    business: Business?,
    currency: String,
    canViewCosts: Boolean,
    viewModel: PaperViewModel
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    var selectedReport by remember { mutableStateOf(PaperReportType.CURRENT_INVENTORY_SUMMARY) }
    var reportMenuExpanded by remember { mutableStateOf(false) }

    var datePreset by remember { mutableStateOf("ALL") }
    var filterProductId by remember { mutableStateOf("") }
    var productExpanded by remember { mutableStateOf(false) }
    var filterDepartment by remember { mutableStateOf("") }
    var exportBanner by remember { mutableStateOf<String?>(null) }

    val startEpochMs = remember(datePreset) {
        val now = System.currentTimeMillis()
        when (datePreset) {
            "TODAY" -> now - 24L * 60L * 60L * 1000L
            "7D" -> now - 7L * 24L * 60L * 60L * 1000L
            "30D" -> now - 30L * 24L * 60L * 60L * 1000L
            else -> null
        }
    }

    val filter = remember(startEpochMs, filterProductId, filterDepartment) {
        PaperCostReportFilter(
            startEpochMs = startEpochMs,
            productId = filterProductId,
            department = filterDepartment.trim()
        )
    }

    val activeTable = remember(selectedReport, filter, uiState.products, uiState.lots, uiState.movements, uiState.consumptions, uiState.officeUsages, canViewCosts, currency) {
        viewModel.buildReport(selectedReport, filter, currency, canViewCosts)
    }

    val bizName = business?.name?.ifBlank { "Universal POS" } ?: "Universal POS"
    val bizMeta = listOfNotNull(business?.phone?.takeIf { it.isNotBlank() }, business?.address?.takeIf { it.isNotBlank() }).joinToString(" • ")

    val excelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        if (uri != null) {
            val res = ExcelWorkbookExporter.writeWorkbookToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                sheets = listOf(
                    ExcelSheetData(
                        sheetName = selectedReport.name.take(28),
                        title = activeTable.title,
                        subtitle = activeTable.subtitle,
                        kpis = activeTable.kpis,
                        headers = activeTable.headers,
                        rows = activeTable.rows,
                        totalsRow = activeTable.totalsRow,
                        rightAlignedColumns = activeTable.rightAlignedColumns
                    )
                )
            )
            exportBanner = if (res.isSuccess) "${activeTable.title} exported to Excel (.xlsx)" else "Excel export failed: ${res.exceptionOrNull()?.message}"
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            val csv = ReceiptAndExportHelper.buildGenericCsv(
                title = activeTable.title,
                headers = activeTable.headers,
                rows = activeTable.rows,
                totalsRow = activeTable.totalsRow,
                metadata = listOf(bizName, activeTable.subtitle)
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
            }.onSuccess {
                exportBanner = "${activeTable.title} exported to CSV"
            }.onFailure { err ->
                exportBanner = "CSV export failed: ${err.message}"
            }
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val res = ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessMeta = bizMeta,
                title = activeTable.title,
                subtitle = activeTable.subtitle,
                kpis = activeTable.kpis,
                headers = activeTable.headers,
                rows = activeTable.rows,
                totalsRow = activeTable.totalsRow,
                rightAlignedColumns = activeTable.rightAlignedColumns,
                business = business
            )
            exportBanner = if (res.isSuccess) "${activeTable.title} exported to PDF" else "PDF export failed"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Paper Cost, Consumption & Audit Reports", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        ExposedDropdownMenuBox(expanded = reportMenuExpanded, onExpandedChange = { reportMenuExpanded = it }) {
            OutlinedTextField(
                value = selectedReport.title,
                onValueChange = {},
                readOnly = true,
                label = { Text("Report Category (14 Reports)") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = reportMenuExpanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor().testTag("paper_report_selector")
            )
            ExposedDropdownMenu(expanded = reportMenuExpanded, onDismissRequest = { reportMenuExpanded = false }) {
                PaperReportType.entries.forEach { r ->
                    DropdownMenuItem(
                        text = { Text(r.title) },
                        onClick = {
                            selectedReport = r
                            reportMenuExpanded = false
                        }
                    )
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("TODAY" to "24h", "7D" to "7 Days", "30D" to "30 Days", "ALL" to "All Time").forEach { (k, label) ->
                FilterChip(
                    selected = datePreset == k,
                    onClick = { datePreset = k },
                    label = { Text(label) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExposedDropdownMenuBox(expanded = productExpanded, onExpandedChange = { productExpanded = it }, modifier = Modifier.weight(1f)) {
                val prodName = uiState.products.firstOrNull { it.id == filterProductId }?.name ?: "All Paper Products"
                OutlinedTextField(
                    value = prodName,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Product Filter") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor()
                )
                ExposedDropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                    DropdownMenuItem(text = { Text("All Paper Products") }, onClick = { filterProductId = ""; productExpanded = false })
                    uiState.products.forEach { p ->
                        DropdownMenuItem(text = { Text(p.name) }, onClick = { filterProductId = p.id; productExpanded = false })
                    }
                }
            }
            OutlinedTextField(
                value = filterDepartment,
                onValueChange = { filterDepartment = it },
                label = { Text("Dept Filter") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }

        HybridExportToolbar(
            onExportExcel = { excelLauncher.launch("${selectedReport.name.lowercase()}.xlsx") },
            onExportPdf = { pdfLauncher.launch("${selectedReport.name.lowercase()}.pdf") },
            onExportCsv = { csvLauncher.launch("${selectedReport.name.lowercase()}.csv") },
            onPrintA4 = {
                val html = ReceiptAndExportHelper.buildTabularReportHtml(
                    businessName = bizName,
                    businessMeta = bizMeta,
                    title = activeTable.title,
                    subtitle = activeTable.subtitle,
                    kpis = activeTable.kpis,
                    headers = activeTable.headers,
                    rows = activeTable.rows,
                    totalsRow = activeTable.totalsRow,
                    rightAlignedColumns = activeTable.rightAlignedColumns,
                    business = business
                )
                ReceiptAndExportHelper.printHtmlDocument(context, activeTable.title, html, isA4 = true)
            },
            onShare = {
                val summary = buildString {
                    appendLine("${activeTable.title} (${activeTable.subtitle})")
                    activeTable.kpis.forEach { (k, v) -> appendLine("- $k: $v") }
                    appendLine("Rows: ${activeTable.rows.size}")
                }
                UniversalReportExportHelper.shareText(context, activeTable.title, summary)
            }
        )

        exportBanner?.let { banner ->
            Surface(color = posColors.accentBlueContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text(banner, color = posColors.accentBlue, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
            }
        }

        if (activeTable.kpis.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeTable.kpis.forEach { (label, value) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        ProfessionalLedgerTable(
            headers = activeTable.headers,
            rows = activeTable.rows,
            totalsRow = activeTable.totalsRow,
            rightAlignedColumns = activeTable.rightAlignedColumns,
            emptyMessage = "No paper records match this report filter."
        )
    }
}

@Composable
fun PaperAuditTrailTab(
    uiState: PaperWorkspaceUiState,
    viewModel: PaperViewModel
) {
    val posColors = LocalPosColors.current
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.US) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(uiState.pagedAuditLogs, query) {
        val q = query.trim()
        uiState.pagedAuditLogs.filter {
            q.isBlank() ||
                it.action.contains(q, ignoreCase = true) ||
                it.actorName.contains(q, ignoreCase = true) ||
                it.afterSummary.contains(q, ignoreCase = true) ||
                it.reason.contains(q, ignoreCase = true)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Immutable Paper Movement & Audit Trail", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Filter audit events by action, actor or detail") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("paper_audit_search_input")
        )
        if (filtered.isEmpty()) {
            Text("No paper audit records recorded yet.", color = posColors.mutedText, style = MaterialTheme.typography.bodySmall)
        } else {
            filtered.forEach { entry ->
                Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(entry.action, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(dateFmt.format(Date(entry.createdEpochMs)), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                        Text("${entry.actorName} • ${entry.entityType}", style = MaterialTheme.typography.labelMedium, color = posColors.accentBlue)
                        if (entry.beforeSummary.isNotBlank()) {
                            Text("Before: ${entry.beforeSummary}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        Text("After: ${entry.afterSummary}", style = MaterialTheme.typography.bodySmall)
                        Text("Reason: ${entry.reason}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                }
            }
            if (uiState.auditLogs.size > uiState.pagedAuditLogs.size) {
                OutlinedButton(
                    onClick = { viewModel.loadMoreAuditLogs() },
                    modifier = Modifier.fillMaxWidth().testTag("paper_audit_load_more")
                ) {
                    Text("Load More Audit Entries")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaperSettingsTab(
    uiState: PaperWorkspaceUiState,
    businessId: String,
    actorUid: String,
    actorName: String,
    canManageSettings: Boolean,
    viewModel: PaperViewModel
) {
    val posColors = LocalPosColors.current
    val current = uiState.settings ?: PaperSettingsEntity(businessId = businessId)

    var sheetsPerReamText by remember(current) { mutableStateOf(current.defaultSheetsPerReam.toString()) }
    var strategy by remember(current) { mutableStateOf(PaperAllocationStrategy.fromRaw(current.defaultAllocationStrategy)) }
    var costingPolicy by remember(current) { mutableStateOf(PaperCostingPolicy.fromRaw(current.defaultCostingPolicy)) }
    var autoDeductPhotocopy by remember(current) { mutableStateOf(current.autoDeductPhotocopy) }
    var autoDeductPrinting by remember(current) { mutableStateOf(current.autoDeductPrinting) }
    var preventNegativeStock by remember(current) { mutableStateOf(current.preventNegativeStock) }
    var requireAdjApproval by remember(current) { mutableStateOf(current.requireApprovalForManualAdjustment) }
    var officeThresholdText by remember(current) { mutableStateOf(current.requireApprovalForOfficeUsageOverSheets.toString()) }
    var lowStockReamsText by remember(current) { mutableStateOf(current.lowStockAlertThresholdReams.toString()) }
    var highWastePctText by remember(current) { mutableStateOf(current.highWastageThresholdPct.toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Paper & Ream Governance Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        if (!canManageSettings) {
            Surface(color = posColors.warningContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Read-only: managing paper settings requires PAPER_SETTINGS_MANAGE.", color = posColors.warning, modifier = Modifier.padding(12.dp))
            }
        }

        Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = sheetsPerReamText,
                    onValueChange = { sheetsPerReamText = it.filter(Char::isDigit) },
                    enabled = canManageSettings,
                    label = { Text("Default Sheets per Ream (Standard = $DEFAULT_SHEETS_PER_REAM)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("paper_settings_sheets_per_ream")
                )

                Text("Default Lot Allocation Policy", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaperAllocationStrategy.entries.forEach { s ->
                        FilterChip(
                            selected = strategy == s,
                            enabled = canManageSettings,
                            onClick = { strategy = s },
                            label = { Text(s.name) }
                        )
                    }
                }

                Text("Default Costing Policy", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaperCostingPolicy.entries.forEach { p ->
                        FilterChip(
                            selected = costingPolicy == p,
                            enabled = canManageSettings,
                            onClick = { costingPolicy = p },
                            label = { Text(p.label) }
                        )
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-deduct photocopy jobs", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoDeductPhotocopy, onCheckedChange = { autoDeductPhotocopy = it }, enabled = canManageSettings)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-deduct printing jobs", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoDeductPrinting, onCheckedChange = { autoDeductPrinting = it }, enabled = canManageSettings)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Prevent negative sheet balances", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = preventNegativeStock, onCheckedChange = { preventNegativeStock = it }, enabled = canManageSettings)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Require approval for manual stock adjustments", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = requireAdjApproval, onCheckedChange = { requireAdjApproval = it }, enabled = canManageSettings)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lowStockReamsText,
                        onValueChange = { lowStockReamsText = it.filter(Char::isDigit) },
                        enabled = canManageSettings,
                        label = { Text("Low Stock Alert (Reams)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = highWastePctText,
                        onValueChange = { highWastePctText = it.filter(Char::isDigit) },
                        enabled = canManageSettings,
                        label = { Text("High Waste Alert (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = officeThresholdText,
                    onValueChange = { officeThresholdText = it.filter(Char::isDigit) },
                    enabled = canManageSettings,
                    label = { Text("Require Approval for Office Usage Over (Sheets)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                if (canManageSettings) {
                    Button(
                        enabled = !uiState.isBusy && (sheetsPerReamText.toIntOrNull() ?: 0) > 0,
                        onClick = {
                            viewModel.saveSettings(
                                settings = current.copy(
                                    defaultSheetsPerReam = (sheetsPerReamText.toIntOrNull() ?: DEFAULT_SHEETS_PER_REAM).coerceAtLeast(1),
                                    defaultAllocationStrategy = strategy.name,
                                    defaultCostingPolicy = costingPolicy.name,
                                    autoDeductPhotocopy = autoDeductPhotocopy,
                                    autoDeductPrinting = autoDeductPrinting,
                                    preventNegativeStock = preventNegativeStock,
                                    requireApprovalForManualAdjustment = requireAdjApproval,
                                    requireApprovalForOfficeUsageOverSheets = officeThresholdText.toLongOrNull() ?: 250L,
                                    lowStockAlertThresholdReams = lowStockReamsText.toIntOrNull() ?: 2,
                                    highWastageThresholdPct = (highWastePctText.toIntOrNull() ?: 10).coerceIn(1, 100)
                                ),
                                actorUid = actorUid,
                                actorName = actorName
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("paper_settings_save_button")
                    ) {
                        Text("Save Paper Settings")
                    }
                }
            }
        }
    }
}

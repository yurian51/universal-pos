package space.altavox.ui.screens.paper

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.data.local.PaperAuditEntity
import space.altavox.data.local.PaperSettingsEntity
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.PaperAllocationStrategy
import space.altavox.domain.paper.PaperCostingPolicy
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PaperAuditCategoryFilter(val label: String) {
    ALL("All"),
    PURCHASES("Purchases"),
    JOBS_AND_OFFICE("Jobs & Office"),
    STOCK_AND_PURPOSE("Adjustments & Purpose"),
    METER_AND_REVERSAL("Meters & Reversals")
}

internal fun matchesPaperAuditFilter(
    entry: PaperAuditEntity,
    category: PaperAuditCategoryFilter,
    query: String
): Boolean {
    val action = entry.action.uppercase()
    val matchesCategory = when (category) {
        PaperAuditCategoryFilter.ALL -> true
        PaperAuditCategoryFilter.PURCHASES -> action.contains("PURCHASE") || action.contains("RECEIVE")
        PaperAuditCategoryFilter.JOBS_AND_OFFICE ->
            action.contains("CONSUMPTION") || action.contains("OFFICE") || action.contains("WASTAGE")
        PaperAuditCategoryFilter.STOCK_AND_PURPOSE ->
            action.contains("ADJUST") || action.contains("PURPOSE") || action.contains("NEGATIVE") || action.contains("SETTINGS")
        PaperAuditCategoryFilter.METER_AND_REVERSAL ->
            action.contains("METER") || action.contains("REVERS")
    }
    if (!matchesCategory) return false
    val q = query.trim()
    return q.isBlank() ||
        entry.action.contains(q, ignoreCase = true) ||
        entry.actorName.contains(q, ignoreCase = true) ||
        entry.afterSummary.contains(q, ignoreCase = true) ||
        entry.beforeSummary.contains(q, ignoreCase = true) ||
        entry.reason.contains(q, ignoreCase = true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaperAuditTrailTab(
    uiState: PaperWorkspaceUiState,
    viewModel: PaperViewModel
) {
    val posColors = LocalPosColors.current
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.US) }
    var query by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf(PaperAuditCategoryFilter.ALL) }

    val filtered = remember(uiState.pagedAuditLogs, categoryFilter, query) {
        uiState.pagedAuditLogs.filter { matchesPaperAuditFilter(it, categoryFilter, query) }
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PaperAuditCategoryFilter.entries.forEach { cat ->
                FilterChip(
                    selected = categoryFilter == cat,
                    onClick = { categoryFilter = cat },
                    label = { Text(cat.label) },
                    modifier = Modifier.testTag("paper_audit_filter_${cat.name}")
                )
            }
        }
        if (filtered.isEmpty()) {
            Text(
                if (uiState.pagedAuditLogs.isEmpty()) "No paper audit records recorded yet." else "No audit entries match these filters.",
                color = posColors.mutedText,
                style = MaterialTheme.typography.bodySmall
            )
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

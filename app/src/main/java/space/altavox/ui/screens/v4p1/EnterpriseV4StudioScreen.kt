package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.data.enterprise.EnterpriseV4P1Repository
import space.altavox.data.local.AppDatabase
import space.altavox.domain.enterprise.v4.CommandPaletteEngine
import space.altavox.domain.enterprise.v4.CommandShortcut
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseV4StudioScreen(
    state: PosUiState,
    onNavigateRoute: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val repository = remember(context.applicationContext) {
        EnterpriseV4P1Repository(AppDatabase.getInstance(context.applicationContext).enterpriseV4P1Dao())
    }
    val businessId = state.activeBusiness?.id.orEmpty()
    val branchId = state.activeBranch?.id.orEmpty()
    val isSw = state.language == "sw"
    val actorUid = state.userProfile?.userId.orEmpty()
    val actorName = state.activeMember?.displayName?.ifBlank { state.userProfile?.displayName.orEmpty() }.orEmpty().ifBlank { "Staff" }
    val canInventory = state.hasPermission(PosPermission.MANAGE_INVENTORY)
    val canMarket = state.hasPermission(PosPermission.MANAGE_MARKETPLACE) || state.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canFinance = state.hasPermission(PosPermission.ACCESS_FINANCIALS) || state.hasPermission(PosPermission.MANAGE_SETTINGS)

    val grantedPerms = remember(state.activeMember) {
        PosPermission.entries.filter { state.hasPermission(it) }.toSet()
    }
    val isOwnerOrAdmin = state.activeMember?.role in setOf("BUSINESS_OWNER", "ORGANIZATION_OWNER", "ADMIN")

    LaunchedEffect(businessId) {
        if (businessId.isNotBlank()) {
            withContext(Dispatchers.IO) { repository.ensureDefaultControlsSeeded(businessId) }
        }
    }

    val bulkBatches by remember(businessId) { repository.observeBulkBatches(businessId) }.collectAsStateWithLifecycle(emptyList())
    val bulkTemplates by remember(businessId) { repository.observeBulkTemplates(businessId) }.collectAsStateWithLifecycle(emptyList())
    val importJobs by remember(businessId) { repository.observeImportJobs(businessId) }.collectAsStateWithLifecycle(emptyList())
    val importCheckpoints by remember(businessId) { repository.observeImportCheckpoints(businessId) }.collectAsStateWithLifecycle(emptyList())
    val customCmdRows by remember(businessId) { repository.observeCustomCommands(businessId) }.collectAsStateWithLifecycle(emptyList())
    val plugins by remember(businessId) { repository.observePlugins(businessId) }.collectAsStateWithLifecycle(emptyList())
    val pluginAudits by remember(businessId) { repository.observePluginAuditEvents(businessId) }.collectAsStateWithLifecycle(emptyList())
    val compliance by remember(businessId) { repository.observeCompliance(businessId) }.collectAsStateWithLifecycle(emptyList())
    val pdpcRequests by remember(businessId) { repository.observePdpcRequests(businessId) }.collectAsStateWithLifecycle(emptyList())

    val customShortcuts = remember(customCmdRows) {
        customCmdRows.map {
            CommandShortcut(
                slash = it.slash,
                titleEn = it.title,
                titleSw = it.title,
                descriptionEn = it.description,
                descriptionSw = it.description,
                targetRoute = it.targetRoute,
                v4P1TabIndex = it.v4TabIndex,
                isCustom = true
            )
        }
    }
    val favorites = remember(customCmdRows) { customCmdRows.filter { it.isFavorite }.map { it.slash }.toSet() }

    var activeTab by remember { mutableIntStateOf(0) }
    var slashQuery by remember { mutableStateOf("") }
    var showAddCmd by remember { mutableStateOf(false) }
    var pendingHighRiskCmd by remember { mutableStateOf<CommandShortcut?>(null) }

    val shortcuts = remember(slashQuery, grantedPerms, isOwnerOrAdmin, customShortcuts, favorites) {
        if (slashQuery.startsWith("/")) {
            CommandPaletteEngine.filter(slashQuery, grantedPerms, isOwnerOrAdmin, customShortcuts, favorites)
        } else emptyList()
    }

    fun executeShortcut(sc: CommandShortcut) {
        if (sc.v4P1TabIndex != null) {
            activeTab = sc.v4P1TabIndex
        } else {
            onNavigateRoute(sc.targetRoute)
        }
        slashQuery = ""
    }

    val tabs = if (isSw) {
        listOf("Bulk Ops", "Import ETL", "BI Copilot", "Plugins", "Utiifu/PDPC", "Katalogi", "Operesheni", "Akili 2.0")
    } else {
        listOf("Bulk Ops", "Import Studio", "BI Copilot", "Plugins", "Compliance", "Feature Spec", "Operations", "2.0 Intel")
    }

    Column(modifier = Modifier.fillMaxSize().testTag("enterprise_v4_studio_screen")) {
        // Command Center 2.0 Quick Slash-Command Bar + Quick Action Builder
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = slashQuery,
                    onValueChange = { slashQuery = it },
                    leadingIcon = { Icon(Icons.Filled.Terminal, contentDescription = "Command shortcut") },
                    placeholder = { Text(if (isSw) "Andika /bulk, /import, /copilot, /plugins…" else "Type /bulk, /import, /copilot, /pos…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("v4_command_palette_input")
                )
                if (canMarket) {
                    IconButton(onClick = { showAddCmd = true }, modifier = Modifier.testTag("v4_add_custom_cmd_button")) {
                        Icon(Icons.Filled.Add, contentDescription = "Create custom command shortcut")
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Ctrl+K Palette", "Alt+2 POS", "Alt+3 Items", "Alt+4 CRM", "Alt+5 Reports").forEach { hint ->
                    AssistChip(onClick = { slashQuery = "/" }, label = { Text(hint, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall) })
                }
            }
            if (shortcuts.isNotEmpty()) {
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth()) {
                        shortcuts.take(6).forEach { sc ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (sc.requiresConfirmation) pendingHighRiskCmd = sc else executeShortcut(sc)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (isSw) sc.titleSw else sc.titleEn, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Text(if (isSw) sc.descriptionSw else sc.descriptionEn, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                }
                                Text(
                                    listOfNotNull(sc.slash, sc.keyHint.takeIf { it.isNotBlank() }).joinToString(" • "),
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        SecondaryScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("v4_studio_tab_$idx")
                )
            }
        }

        when (activeTab) {
            0 -> BulkOpsStudioV4Tab(
                products = state.products,
                customers = state.customers,
                suppliers = state.suppliers,
                expenses = state.expenses,
                purchases = state.purchases,
                members = state.members,
                sales = state.sales,
                actorUid = actorUid,
                batches = bulkBatches,
                templates = bulkTemplates,
                isSw = isSw,
                canManage = canInventory,
                onSaveBatchPreview = { prev, summary ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.recordBulkBatch(businessId, branchId, prev, summary, actorUid, actorName, status = "PREVIEWED_AND_LOGGED")
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Batch logged (${it.affectedCount} diffs + rollback snapshot).") }
                                .onFailure { onNotify(it.message ?: "Failed to save batch.") }
                        }
                    }
                },
                onRollbackBatch = { batchId ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.markBulkBatchRolledBack(businessId, batchId)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Batch marked ROLLED_BACK.") }
                                .onFailure { onNotify(it.message ?: "Rollback failed.") }
                        }
                    }
                },
                onSaveTemplate = { name, op, value, filter ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.saveBulkTemplate(businessId, name, op.targetEntity, op.name, value, filter, actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Saved template: ${it.name}") }
                                .onFailure { onNotify(it.message ?: "Failed to save template.") }
                        }
                    }
                },
                onNotify = onNotify
            )
            1 -> ImportMigrationStudioV4Tab(
                products = state.products,
                customers = state.customers,
                suppliers = state.suppliers,
                jobs = importJobs,
                checkpoints = importCheckpoints,
                branchId = branchId,
                isSw = isSw,
                canManage = canInventory,
                onSaveJob = { file, pf ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.recordImportJob(
                            businessId, file, pf, "SKIP",
                            status = if (pf.rejectedCount == 0) "VALIDATED" else "PARTIAL",
                            actorUid = actorUid, actorName = actorName
                        )
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Saved migration job & checkpoint (${it.acceptedRows} ok / ${it.rejectedRows} err).") }
                                .onFailure { onNotify(it.message ?: "Failed to save job.") }
                        }
                    }
                },
                onRollbackJob = { jobId ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.rollbackImportJob(businessId, jobId)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Migration job rolled back.") }
                                .onFailure { onNotify(it.message ?: "Rollback failed.") }
                        }
                    }
                },
                onNotify = onNotify
            )
            2 -> BiCopilotV4Tab(state = state)
            3 -> PluginMarketplaceV4Tab(
                plugins = plugins,
                auditEvents = pluginAudits,
                isSw = isSw,
                canManage = canMarket,
                onInstallManifest = { json ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.installPluginManifest(businessId, json, actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Installed ${it.name} v${it.version}") }
                                .onFailure { onNotify(it.message ?: "Manifest rejected.") }
                        }
                    }
                },
                onTogglePlugin = { id, enabled ->
                    scope.launch(Dispatchers.IO) {
                        repository.togglePlugin(businessId, id, enabled, actorUid, actorName)
                    }
                },
                onUninstall = { id ->
                    scope.launch(Dispatchers.IO) {
                        repository.uninstallPlugin(businessId, id, actorUid, actorName)
                        withContext(Dispatchers.Main) { onNotify("Plugin uninstalled.") }
                    }
                }
            )
            4 -> ComplianceCenterV4Tab(
                records = compliance,
                pdpcRequests = pdpcRequests,
                isSw = isSw,
                canManage = canFinance,
                onUpdateControl = { code, status, ev, exp, note ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.updateComplianceControl(businessId, code, status, ev, exp, actorName, note, actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("$code → ${it.status}") }
                                .onFailure { onNotify(it.message ?: "Update rejected.") }
                        }
                    }
                },
                onCreatePdpcRequest = { type, subj, summary, hold ->
                    scope.launch(Dispatchers.IO) {
                        val res = repository.createPdpcRequest(businessId, type, subj, summary, hold, actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            res.onSuccess { onNotify("Logged PDPC ${it.requestType}") }
                                .onFailure { onNotify(it.message ?: "Rejected.") }
                        }
                    }
                },
                onUpdatePdpcStatus = { id, status, note ->
                    scope.launch(Dispatchers.IO) {
                        repository.updatePdpcRequestStatus(businessId, id, status, note)
                        withContext(Dispatchers.Main) { onNotify("PDPC case updated → $status") }
                    }
                }
            )
            5 -> MasterFeatureSpecTab(
                business = state.activeBusiness,
                isSw = isSw
            )
            6 -> VerticalOperationsV4Tab(
                business = state.activeBusiness,
                products = state.products,
                sales = state.sales,
                isSw = isSw,
                onNotify = onNotify
            )
            else -> UniversalPos2Tab(
                state = state,
                onNotify = onNotify
            )
        }
    }

    pendingHighRiskCmd?.let { cmd ->
        AlertDialog(
            onDismissRequest = { pendingHighRiskCmd = null },
            title = { Text(if (isSw) "Thibitisha Amri" else "Confirm Action") },
            text = { Text("Proceed to ${cmd.titleEn} (${cmd.slash})?") },
            confirmButton = {
                Button(onClick = { executeShortcut(cmd); pendingHighRiskCmd = null }) { Text(if (isSw) "Endelea" else "Continue") }
            },
            dismissButton = {
                TextButton(onClick = { pendingHighRiskCmd = null }) { Text(if (isSw) "Ghairi" else "Cancel") }
            }
        )
    }

    if (showAddCmd) {
        var slash by remember { mutableStateOf("/myaction") }
        var title by remember { mutableStateOf("") }
        var route by remember { mutableStateOf("REPORTS") }
        Dialog(onDismissRequest = { showAddCmd = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.92f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Unda Shortcut Mpya (Quick Action Builder)" else "Create Custom Command Shortcut", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = slash, onValueChange = { slash = it }, label = { Text("Slash (e.g. /tax)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = route, onValueChange = { route = it }, label = { Text("Target Route (POS, REPORTS, INVENTORY…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showAddCmd = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            scope.launch(Dispatchers.IO) {
                                val res = repository.saveCustomCommand(businessId, slash, title, "Custom shortcut → $route", route, null)
                                withContext(Dispatchers.Main) {
                                    res.onSuccess { onNotify("Added ${it.slash}"); showAddCmd = false }
                                        .onFailure { onNotify(it.message ?: "Invalid shortcut.") }
                                }
                            }
                        }) { Text(if (isSw) "Hifadhi" else "Save") }
                    }
                }
            }
        }
    }
}

package space.altavox.ui.screens.automation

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.OutboxEventEntity
import space.altavox.domain.automation.LocalAutomationEngine
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.automation.AutomationSection
import space.altavox.ui.automation.AutomationUiState
import space.altavox.ui.automation.AutomationViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationCenterScreen(
    posState: PosUiState,
    outboxEvents: List<OutboxEventEntity>,
    automationViewModel: AutomationViewModel = hiltViewModel(),
    engineState: EngineUiState? = null,
    engineDelegate: EngineViewModelDelegate? = null
) {
    val state by automationViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val orgId = posState.activeBusiness?.id.orEmpty()
    val branchId = posState.activeBranch?.id.orEmpty()
    val actor = posState.activeMember
    val canManageAutomation = RolePermissionMatrix.hasPermission(actor, PosPermission.MANAGE_MARKETPLACE)
    val canConfigureLocalRules = LocalAutomationEngine.canConfigureRules(actor)

    LaunchedEffect(orgId, branchId, outboxEvents) {
        automationViewModel.bindTenant(orgId, branchId, outboxEvents)
    }
    LaunchedEffect(orgId, state.activeSection) {
        if (orgId.isNotBlank() && state.activeSection == AutomationSection.LOCAL_RULES &&
            engineState?.automationRules?.isEmpty() == true
        ) {
            engineDelegate?.ensureAndRunLocalAutomation(context, forceManualRun = false)
        }
    }

    var importJsonInput by remember(state.exportedJsonPreview) {
        mutableStateOf(state.exportedJsonPreview)
    }
    var importCustomName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("n8n Automation Center", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${posState.activeBusiness?.name ?: "No Tenant"} • ${if (state.connectionConfig.isConnected) "n8n Online" else state.connectionConfig.lastConnectionMessage}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { automationViewModel.refreshLiveTelemetry() },
                    modifier = Modifier.testTag("n8n_refresh_button")
                ) { Text("Sync n8n") }
                Button(
                    onClick = { automationViewModel.flushOutbox(actor, posState.isOfflineMode) },
                    enabled = canManageAutomation,
                    modifier = Modifier.testTag("n8n_flush_outbox_button")
                ) { Text("Flush Outbox") }
            }
        }

        if (state.isLoading) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.statusBanner?.let { banner ->
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(banner, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { automationViewModel.clearBanner() }) { Text("Dismiss") }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AutomationSection.entries.forEach { sec ->
                FilterChip(
                    selected = state.activeSection == sec,
                    onClick = { automationViewModel.selectSection(sec) },
                    label = { Text(sec.title) },
                    modifier = Modifier.testTag("automation_tab_${sec.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (state.activeSection) {
                AutomationSection.LOCAL_RULES -> {
                    val rules = engineState?.automationRules.orEmpty()
                    val history = engineState?.automationRunHistory.orEmpty()
                    val isSw = posState.language == "sw"
                    item {
                        Card(modifier = Modifier.fillMaxWidth().testTag("automation_local_rules_header_card")) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            if (isSw) "Sheria za Kiotomatiki za Kifaa (Offline)" else "Offline-Capable Local Automation",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (isSw) "Hufanya kazi bila mtandao kwa uangalizi wa stoo, madeni, chelezo na sync." else "Runs deterministically on-device for stock, overdue debt, backup & sync health.",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    Button(
                                        onClick = { engineDelegate?.ensureAndRunLocalAutomation(context, forceManualRun = true) },
                                        enabled = engineDelegate != null,
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("automation_run_local_rules_button")
                                    ) {
                                        Text(if (isSw) "Endesha Sasa" else "Evaluate Now")
                                    }
                                }
                                if (!canConfigureLocalRules) {
                                    Text(
                                        if (isSw) "Hali ya kusoma tu: ruhusa ya Mipangilio au Usimamizi inahitajika kubadili sheria." else "Read-only view: Manager or Settings permission required to toggle rules.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                    if (rules.isEmpty()) {
                        item {
                            Text(
                                if (isSw) "Bonyeza Endesha Sasa kuanzisha sheria 7 za msingi." else "Tap Evaluate Now to initialize the 7 built-in local rules.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    items(rules, key = { it.id }) { rule ->
                        Card(modifier = Modifier.fillMaxWidth().testTag("automation_rule_card_${rule.ruleType}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(rule.title, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Status: ${rule.lastStatus} • Cooldown: ${rule.cooldownMinutes}m",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (rule.lastStatus == "TRIGGERED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(rule.lastResultSummary, style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { enabled ->
                                        engineDelegate?.toggleLocalAutomationRule(rule.id, enabled)
                                    },
                                    enabled = canConfigureLocalRules && engineDelegate != null,
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("automation_rule_switch_${rule.ruleType}")
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            if (isSw) "Historia ya Utekelezaji (${history.size})" else "Recent Local Rule Execution History (${history.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp).testTag("automation_run_history_list")
                        )
                    }
                    items(history.take(25), key = { it.id }) { entry ->
                        val ts = remember(entry.executedEpochMs) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(entry.executedEpochMs))
                        }
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${entry.ruleType} [${entry.status}] • $ts", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(entry.actionSummary, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                AutomationSection.DASHBOARD, AutomationSection.ANALYTICS -> {
                    item { AutomationKpiOverview(state) }
                    item {
                        Text(
                            if (state.connectionConfig.isConnected) "Recent Real n8n Executions" else "Connect an n8n instance in Credentials to stream live executions (zero synthetic metrics shown).",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    items(state.executions.take(10), key = { it.executionId }) { ex ->
                        ExecutionCard(ex, onRetry = { automationViewModel.retryExecution(actor, ex.executionId) })
                    }
                }

                AutomationSection.LIBRARY, AutomationSection.ACTIVE, AutomationSection.PAUSED, AutomationSection.SCHEDULES -> {
                    val filtered = when (state.activeSection) {
                        AutomationSection.ACTIVE -> state.workflows.filter { it.active }
                        AutomationSection.PAUSED -> state.workflows.filter { !it.active }
                        AutomationSection.SCHEDULES -> state.workflows.filter {
                            it.triggerType.contains("schedule", ignoreCase = true) ||
                                it.triggerType.contains("cron", ignoreCase = true)
                        }
                        else -> state.workflows
                    }
                    if (filtered.isEmpty()) {
                        item { Text("No workflows match this view. Connect n8n or deploy from Templates (22).", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(filtered, key = { it.id }) { wf ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${wf.name} (${if (wf.active) "ACTIVE" else "PAUSED"})", fontWeight = FontWeight.Bold)
                                Text("Trigger: ${wf.triggerType} • Nodes (${wf.nodesCount}): ${wf.nodeNames.joinToString(" -> ")}", style = MaterialTheme.typography.bodySmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { automationViewModel.toggleWorkflow(actor, wf.id, !wf.active) }) {
                                        Text(if (wf.active) "Pause" else "Activate")
                                    }
                                    OutlinedButton(onClick = { automationViewModel.executeWorkflow(actor, wf.id) }) {
                                        Text("Run Now")
                                    }
                                    TextButton(onClick = { automationViewModel.exportWorkflow(actor, wf.id) }) {
                                        Text("Export JSON")
                                    }
                                }
                            }
                        }
                    }
                }

                AutomationSection.EXECUTIONS, AutomationSection.FAILED -> {
                    val rows = if (state.activeSection == AutomationSection.FAILED) {
                        state.executions.filter { it.status.equals("error", ignoreCase = true) || it.status.equals("crashed", ignoreCase = true) }
                    } else state.executions
                    if (rows.isEmpty()) {
                        item { Text("No executions recorded yet from n8n.", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(rows, key = { it.executionId }) { ex ->
                        ExecutionCard(ex, onRetry = { automationViewModel.retryExecution(actor, ex.executionId) })
                    }
                }

                AutomationSection.TEMPLATES -> {
                    item {
                        AutomationTemplatesPanel(
                            templates = state.templates,
                            actor = actor,
                            viewModel = automationViewModel,
                            onPreviewJson = { json ->
                                importJsonInput = json
                                automationViewModel.selectSection(AutomationSection.IMPORT_EXPORT)
                            }
                        )
                    }
                }

                AutomationSection.WEBHOOKS -> {
                    item {
                        val connectionsCount = engineState?.integrationConnections?.size ?: 0
                        val pendingOutbox = state.analytics.pendingOutboxCount
                        val dlqOutbox = state.analytics.deadLetterCount
                        val hmacProtected = state.webhookEndpoints.count { it.requiresHmacSignature }
                        Card(modifier = Modifier.fillMaxWidth().testTag("connect_2_0_health_card")) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Universal Connect 2.0 Health", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "Connections: $connectionsCount • HMAC Endpoints: $hmacProtected/${state.webhookEndpoints.size} • Outbox: $pendingOutbox pending, $dlqOutbox DLQ",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            "Active Environment: ${state.connectionConfig.webhookEnvironment.label} (/${state.connectionConfig.webhookEnvironment.pathSegment}/<slug>)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(state.webhookEndpoints, key = { it.id }) { wh ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(wh.workflowName, fontWeight = FontWeight.SemiBold)
                                Text("/${wh.environment.pathSegment}/${wh.pathSlug} • HMAC-SHA256=${wh.requiresHmacSignature}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                AutomationSection.CREDENTIALS -> {
                    item { AutomationCredentialsPanel(state = state, actor = actor, viewModel = automationViewModel) }
                }

                AutomationSection.ERRORS -> {
                    val deadLetters = state.outboxEvents.filter {
                        it.status == "DEAD_LETTER" || it.status == OfflineSyncStates.FAILED_PERMANENT || it.status == OfflineSyncStates.FAILED_RETRYABLE
                    }
                    item {
                        Text("Dead-Letter & Failed Outbox Events (${deadLetters.size})", fontWeight = FontWeight.Bold)
                    }
                    items(deadLetters, key = { it.id }) { evt ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${evt.eventType} [${evt.status}] • Retries: ${evt.retryCount}", fontWeight = FontWeight.SemiBold)
                                Text("Correlation: ${evt.correlationId} • Error: ${evt.lastError}", style = MaterialTheme.typography.bodySmall)
                                if (canManageAutomation && OfflineSyncStates.canReplayOutbox(evt.status)) {
                                    Button(onClick = { automationViewModel.replayDeadLetter(actor, evt.id) }) {
                                        Text("Manual Replay")
                                    }
                                }
                            }
                        }
                    }
                    items(state.auditLogs.take(20), key = { it.id }) { log ->
                        Text("[${log.timestampIso}] ${log.action} ${log.targetType}:${log.targetId} -> ${log.outcome} (${log.redactedDetails})", style = MaterialTheme.typography.bodySmall)
                    }
                }

                AutomationSection.APPROVALS -> {
                    if (state.approvals.isEmpty()) {
                        item { Text("No pending workflow approvals.", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(state.approvals, key = { it.id }) { req ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${req.category} • ${req.summary} [${req.status}]", fontWeight = FontWeight.Bold)
                                Text("Requested by ${req.requestedByName} • Entity: ${req.entityId}", style = MaterialTheme.typography.bodySmall)
                                if (req.status == "PENDING") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { automationViewModel.decideApproval(actor, req.id, true) }) { Text("Approve") }
                                        OutlinedButton(onClick = { automationViewModel.decideApproval(actor, req.id, false) }) { Text("Reject") }
                                    }
                                }
                            }
                        }
                    }
                }

                AutomationSection.IMPORT_EXPORT -> {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Import / Export n8n Workflow JSON", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = importCustomName,
                                onValueChange = { importCustomName = it },
                                label = { Text("Workflow Name (optional, auto-uniqued)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("n8n_import_custom_name_input")
                            )
                            OutlinedTextField(
                                value = importJsonInput,
                                onValueChange = { importJsonInput = it },
                                label = { Text("n8n Workflow JSON") },
                                modifier = Modifier.fillMaxWidth().height(240.dp).testTag("n8n_json_editor")
                            )
                            Button(
                                onClick = {
                                    automationViewModel.importRawJson(
                                        actor = actor,
                                        json = importJsonInput,
                                        customName = importCustomName.trim().takeIf { it.isNotBlank() }
                                    )
                                },
                                modifier = Modifier.testTag("n8n_import_json_button")
                            ) { Text("Validate & Import into n8n") }
                        }
                    }
                }

                AutomationSection.VERSIONS -> {
                    if (state.versions.isEmpty()) {
                        item { Text("No workflow version snapshots recorded yet.", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(state.versions, key = { it.versionId }) { ver ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Workflow ${ver.workflowId} • v${ver.versionNumber}", fontWeight = FontWeight.Bold)
                                Text("${ver.summary} • By ${ver.changedByUid} at ${ver.createdAtIso}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                AutomationSection.LOCALIZATION -> {
                    item { LocalizationAndCountryPanel(state = state, actor = actor, viewModel = automationViewModel) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationKpiOverview(state: AutomationUiState) {
    val a = state.analytics
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KpiCard("Workflows", "${a.totalWorkflows} (${a.activeWorkflows} active)")
        KpiCard("Real Executions", "${a.totalExecutions} (${a.succeededExecutions} ok / ${a.failedExecutions} err)")
        KpiCard("Success Rate", a.successRatePct?.let { "${"%.1f".format(it)}%" } ?: "N/A")
        KpiCard("Outbox / DLQ", "${a.pendingOutboxCount} queued / ${a.deadLetterCount} DLQ")
        KpiCard("Approvals", "${a.pendingApprovalsCount} pending")
    }
}

@Composable
private fun KpiCard(title: String, value: String) {
    Card {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ExecutionCard(
    ex: space.altavox.domain.automation.N8nExecutionRecord,
    onRetry: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${ex.workflowName} • #${ex.executionId} [${ex.status.uppercase()}]", fontWeight = FontWeight.Bold)
            Text("Mode: ${ex.mode} • Started: ${ex.startedAtIso}", style = MaterialTheme.typography.bodySmall)
            if (ex.errorMessage.isNotBlank()) {
                Text("Error: ${ex.errorMessage}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = onRetry) { Text("Retry Execution") }
            }
        }
    }
}

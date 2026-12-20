package space.altavox.ui.screens.sms

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import space.altavox.ui.components.UniversalActionItem
import space.altavox.ui.components.UniversalActionMenu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.UUID
import space.altavox.data.local.SmsAutomationRuleEntity
import space.altavox.data.local.SmsRecordEntity
import space.altavox.data.local.SmsTemplateEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.sms.SmsCategory
import space.altavox.domain.sms.SmsDeliveryStatus
import space.altavox.domain.sms.SmsPartsCalculator
import space.altavox.domain.sms.SmsTemplateEngine
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun SmsHistoryPanel(
    businessId: String,
    timezone: String,
    isSwahili: Boolean,
    canSendSms: Boolean,
    state: SmsCenterUiState,
    onDrainQueue: () -> Unit,
    onRetrySameReference: (String) -> Unit,
    onResendNewReference: (String) -> Unit,
    onRefreshStatus: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    var statusFilter by remember { mutableStateOf("ALL") } // ALL, FAILED, QUEUED, SENT, DELIVERED, UNKNOWN
    var searchQuery by remember { mutableStateOf("") }
    var resendTarget by remember { mutableStateOf<SmsRecordEntity?>(null) }
    var detailRecord by remember { mutableStateOf<SmsRecordEntity?>(null) }

    val filteredRecords = remember(state.records, statusFilter, searchQuery) {
        val q = searchQuery.trim()
        state.records.filter { rec ->
            val st = SmsDeliveryStatus.fromCode(rec.status)
            val statusMatches = when (statusFilter) {
                "FAILED" -> st in setOf(SmsDeliveryStatus.FAILED, SmsDeliveryStatus.UNDELIVERED, SmsDeliveryStatus.REJECTED)
                "QUEUED" -> st in setOf(SmsDeliveryStatus.LOCALLY_QUEUED, SmsDeliveryStatus.AWAITING_RETRY, SmsDeliveryStatus.QUEUED, SmsDeliveryStatus.PROCESSING)
                "SENT" -> st == SmsDeliveryStatus.SENT
                "DELIVERED" -> st == SmsDeliveryStatus.DELIVERED
                "UNKNOWN" -> st == SmsDeliveryStatus.UNKNOWN
                else -> true
            }
            val queryMatches = q.isBlank() ||
                rec.recipientPhone.contains(q, ignoreCase = true) ||
                rec.customerName.contains(q, ignoreCase = true) ||
                rec.reference.contains(q, ignoreCase = true) ||
                rec.messageBody.contains(q, ignoreCase = true)
            statusMatches && queryMatches
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (isSwahili) "Historia & Foleni ya SMS (${filteredRecords.size})" else "SMS Logs & Failed Queue (${filteredRecords.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedButton(
                enabled = !state.isBusy && businessId.isNotBlank(),
                onClick = onDrainQueue,
                modifier = Modifier.testTag("sms_history_sync_button")
            ) {
                Icon(Icons.Filled.Sync, contentDescription = "Sync SMS queue", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSwahili) "Sawazisha" else "Sync Queue")
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text(if (isSwahili) "Tafuta namba, mteja, reference..." else "Search phone, customer, reference...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sms_history_search")
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "ALL" to (if (isSwahili) "Zote" else "All"),
                "FAILED" to (if (isSwahili) "Zilizoshindwa" else "Failed"),
                "QUEUED" to (if (isSwahili) "Kwenye Foleni" else "Queued"),
                "SENT" to (if (isSwahili) "Zimetumwa" else "Sent"),
                "DELIVERED" to (if (isSwahili) "Zimefika" else "Delivered"),
                "UNKNOWN" to "Unknown"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = statusFilter == key,
                    onClick = { statusFilter = key },
                    label = { Text(label) },
                    modifier = Modifier.testTag("sms_filter_${key.lowercase()}")
                )
            }
        }

        if (filteredRecords.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Sms, contentDescription = null, modifier = Modifier.size(32.dp), tint = posColors.mutedText)
                    Text(
                        if (isSwahili) "Hakuna rekodi za SMS kwa kichujio hiki." else "No SMS records match this filter.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = posColors.mutedText
                    )
                    if (statusFilter != "ALL" || searchQuery.isNotBlank()) {
                        TextButton(onClick = { statusFilter = "ALL"; searchQuery = "" }) {
                            Text(if (isSwahili) "Ondoa Vichujio" else "Clear Filters")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredRecords, key = { it.localId }) { rec ->
                    val status = SmsDeliveryStatus.fromCode(rec.status)
                    val badgeColor = when (status) {
                        SmsDeliveryStatus.DELIVERED -> posColors.success
                        SmsDeliveryStatus.SENT, SmsDeliveryStatus.PROCESSING, SmsDeliveryStatus.QUEUED -> MaterialTheme.colorScheme.primary
                        SmsDeliveryStatus.FAILED, SmsDeliveryStatus.UNDELIVERED, SmsDeliveryStatus.REJECTED -> posColors.danger
                        else -> posColors.warning
                    }
                    Card(
                        onClick = { detailRecord = rec },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("sms_record_${rec.localId}")
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = if (rec.customerName.isNotBlank()) "${rec.customerName} • ${rec.recipientPhone}" else rec.recipientPhone,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${SmsCategory.fromCode(rec.category).let { if (isSwahili) it.labelSw else it.labelEn }} • ${rec.partsCount} part(s) • ${MoneyFormatter.formatEpochMillis(rec.createdEpochMs, timezone.ifBlank { "Africa/Dar_es_Salaam" }, "DD/MM/YYYY")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                val clipboard = LocalClipboardManager.current
                                val retryEligibleMenu = status in setOf(
                                    SmsDeliveryStatus.LOCALLY_QUEUED,
                                    SmsDeliveryStatus.AWAITING_RETRY,
                                    SmsDeliveryStatus.FAILED
                                ) && rec.category != SmsCategory.OTP.code
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = RoundedCornerShape(50), color = badgeColor.copy(alpha = 0.14f)) {
                                        Text(
                                            text = if (isSwahili) status.labelSw else status.labelEn,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = badgeColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                    val menuActions = buildList {
                                        add(
                                            UniversalActionItem(
                                                id = "view_details",
                                                label = if (isSwahili) "Angalia Maelezo" else "View Audit Details",
                                                icon = Icons.Filled.Visibility,
                                                onClick = { detailRecord = rec }
                                            )
                                        )
                                        add(
                                            UniversalActionItem(
                                                id = "copy_ref",
                                                label = if (isSwahili) "Nakili Ref" else "Copy Reference",
                                                icon = Icons.Filled.ContentCopy,
                                                onClick = { clipboard.setText(AnnotatedString(rec.reference)) }
                                            )
                                        )
                                        add(
                                            UniversalActionItem(
                                                id = "copy_text",
                                                label = if (isSwahili) "Nakili Ujumbe" else "Copy Message",
                                                icon = Icons.Filled.ContentCopy,
                                                onClick = { clipboard.setText(AnnotatedString(rec.messageBody)) }
                                            )
                                        )
                                        if (rec.providerMessageId.isNotBlank() && !status.isTerminal) {
                                            add(
                                                UniversalActionItem(
                                                    id = "refresh_status",
                                                    label = if (isSwahili) "Kagua Hali" else "Refresh Status",
                                                    icon = Icons.Filled.Refresh,
                                                    enabled = !state.isBusy,
                                                    onClick = { onRefreshStatus(rec.localId) }
                                                )
                                            )
                                        }
                                        if (canSendSms && retryEligibleMenu) {
                                            add(
                                                UniversalActionItem(
                                                    id = "retry",
                                                    label = if (isSwahili) "Jaribu Tena (Ref Ileile)" else "Retry (Same Ref)",
                                                    icon = Icons.Filled.Replay,
                                                    enabled = !state.isBusy,
                                                    dividerBefore = true,
                                                    onClick = { onRetrySameReference(rec.localId) }
                                                )
                                            )
                                        }
                                        if (canSendSms && status in setOf(SmsDeliveryStatus.FAILED, SmsDeliveryStatus.UNDELIVERED, SmsDeliveryStatus.REJECTED)) {
                                            add(
                                                UniversalActionItem(
                                                    id = "resend",
                                                    label = if (isSwahili) "Tuma Upya (Ref Mpya)" else "Resend (New Ref)",
                                                    icon = Icons.Filled.Replay,
                                                    enabled = !state.isBusy,
                                                    onClick = { resendTarget = rec }
                                                )
                                            )
                                        }
                                    }
                                    UniversalActionMenu(
                                        actions = menuActions,
                                        contentDescription = if (isSwahili) "Vitendo vya SMS" else "SMS record actions",
                                        testTag = "sms_record_menu_${rec.localId}",
                                        isSwahili = isSwahili
                                    )
                                }
                            }
                            Text(rec.messageBody, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            if (rec.failureReason.isNotBlank()) {
                                Text(
                                    rec.failureReason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.danger
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (rec.providerMessageId.isNotBlank() && !status.isTerminal) {
                                    OutlinedButton(
                                        enabled = !state.isBusy,
                                        onClick = { onRefreshStatus(rec.localId) },
                                        modifier = Modifier.testTag("sms_refresh_status_${rec.localId}")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh status", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSwahili) "Hali" else "Status")
                                    }
                                }
                                val retryEligible = status in setOf(
                                    SmsDeliveryStatus.LOCALLY_QUEUED,
                                    SmsDeliveryStatus.AWAITING_RETRY,
                                    SmsDeliveryStatus.FAILED
                                ) && rec.category != SmsCategory.OTP.code
                                if (canSendSms && retryEligible) {
                                    OutlinedButton(
                                        enabled = !state.isBusy,
                                        onClick = { onRetrySameReference(rec.localId) },
                                        modifier = Modifier.testTag("sms_retry_${rec.localId}")
                                    ) {
                                        Icon(Icons.Filled.Replay, contentDescription = "Retry same reference", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isSwahili) "Jaribu Tena" else "Retry")
                                    }
                                }
                                if (canSendSms && status in setOf(SmsDeliveryStatus.FAILED, SmsDeliveryStatus.UNDELIVERED, SmsDeliveryStatus.REJECTED)) {
                                    TextButton(
                                        enabled = !state.isBusy,
                                        onClick = { resendTarget = rec },
                                        modifier = Modifier.testTag("sms_resend_${rec.localId}")
                                    ) {
                                        Text(if (isSwahili) "Tuma Upya (Ref Mpya)" else "Resend (New Ref)")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    resendTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { resendTarget = null },
            title = { Text(if (isSwahili) "Tuma SMS Upya?" else "Resend With New Reference?") },
            text = {
                Text(
                    if (isSwahili) {
                        "Kutuma upya kutaunda muamala mpya wa SMS kwenda ${rec.recipientPhone}. Tumia tu ikiwa ujumbe wa awali haukufika."
                    } else {
                        "Resending generates a new idempotency reference to ${rec.recipientPhone}. Only confirm if the prior dispatch definitively failed."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        resendTarget = null
                        onResendNewReference(rec.localId)
                    }
                ) { Text(if (isSwahili) "Tuma Upya" else "Resend Now") }
            },
            dismissButton = {
                TextButton(onClick = { resendTarget = null }) {
                    Text(if (isSwahili) "Ghairi" else "Cancel")
                }
            }
        )
    }

    detailRecord?.let { rec ->
        val clipboard = LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { detailRecord = null },
            title = { Text(if (isSwahili) "Maelezo ya Ukaguzi wa SMS" else "SMS Audit Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Recipient: ${rec.recipientPhone}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                    Text("Status: ${rec.status} (UPESI raw: ${rec.providerStatusRaw.ifBlank { "-" }})", style = MaterialTheme.typography.bodySmall)
                    Text("Reference: ${rec.reference}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                    if (rec.providerMessageId.isNotBlank()) {
                        Text("UPESI ID: ${rec.providerMessageId}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelSmall)
                    }
                    Text("Parts: ${rec.partsCount} • Encoding: ${rec.encoding} • Credits: ${rec.creditsUsed}", style = MaterialTheme.typography.bodySmall)
                    if (rec.errorCode.isNotBlank() || rec.httpStatus > 0) {
                        Text("Error: ${rec.errorCode} (HTTP ${rec.httpStatus})", color = posColors.danger, style = MaterialTheme.typography.bodySmall)
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(rec.messageBody, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(rec.reference)) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy reference", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Nakili Ref" else "Copy Ref")
                        }
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(rec.messageBody)) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy message", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Nakili SMS" else "Copy Text")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailRecord = null }) {
                    Text(if (isSwahili) "Funga" else "Close")
                }
            }
        )
    }
}

@Composable
fun SmsTemplatesAndAutomationPanel(
    businessId: String,
    actorUid: String,
    isSwahili: Boolean,
    canManageTemplates: Boolean,
    canManageSettings: Boolean,
    state: SmsCenterUiState,
    onSaveTemplate: (SmsTemplateEntity) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onRestoreDefaults: () -> Unit,
    onSaveAutomationRule: (SmsAutomationRuleEntity) -> Unit
) {
    val posColors = LocalPosColors.current
    val clipboard = LocalClipboardManager.current
    var editingTemplate by remember { mutableStateOf<SmsTemplateEntity?>(null) }
    var showTemplateDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<SmsAutomationRuleEntity?>(null) }
    var templateSearchQuery by remember { mutableStateOf("") }
    var onlyActiveTemplates by remember { mutableStateOf(false) }

    val filteredTemplates = remember(state.templates, templateSearchQuery, onlyActiveTemplates) {
        val q = templateSearchQuery.trim()
        state.templates.filter { tpl ->
            val activeOk = !onlyActiveTemplates || tpl.isActive
            val queryOk = q.isBlank() ||
                tpl.code.contains(q, ignoreCase = true) ||
                tpl.titleEn.contains(q, ignoreCase = true) ||
                tpl.titleSw.contains(q, ignoreCase = true) ||
                tpl.bodyEn.contains(q, ignoreCase = true) ||
                tpl.bodySw.contains(q, ignoreCase = true) ||
                tpl.category.contains(q, ignoreCase = true)
            activeOk && queryOk
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Automation Rules Section
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isSwahili) "Kanuni za SMS Moja kwa Moja" else "POS Event Automation Rules",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (isSwahili) {
                        "SMS hutumwa baada ya muamala kukamilika pekee na hazizuii mauzo wala risiti."
                    } else {
                        "Automated SMS triggers only run post-commit and follow per-customer cooldowns and East Africa quiet hours."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                state.automationRules.forEach { rule ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth().testTag("sms_rule_${rule.ruleKey}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (isSwahili) rule.titleSw else rule.titleEn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Cooldown: ${rule.cooldownMinutes}m • Quiet: ${rule.quietHoursStartEat}:00-${rule.quietHoursEndEat}:00 EAT" +
                                        if (rule.recipientOverridePhone.isNotBlank()) " • -> ${rule.recipientOverridePhone}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    enabled = canManageSettings,
                                    onClick = { editingRule = rule }
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Configure rule")
                                }
                                Switch(
                                    enabled = canManageSettings,
                                    checked = rule.enabled,
                                    onCheckedChange = { checked ->
                                        onSaveAutomationRule(
                                            rule.copy(
                                                enabled = checked,
                                                updatedByUid = actorUid,
                                                updatedEpochMs = System.currentTimeMillis()
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("sms_rule_switch_${rule.ruleKey}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Templates Section
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isSwahili) "Templeti za SMS (EN/SW)" else "SMS Templates (EN/SW)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            enabled = canManageTemplates,
                            onClick = onRestoreDefaults,
                            modifier = Modifier.testTag("sms_restore_templates_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Rejesha" else "Defaults")
                        }
                        Button(
                            enabled = canManageTemplates,
                            onClick = { editingTemplate = null; showTemplateDialog = true },
                            modifier = Modifier.testTag("sms_new_template_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Mpya" else "New")
                        }
                    }
                }

                OutlinedTextField(
                    value = templateSearchQuery,
                    onValueChange = { templateSearchQuery = it },
                    label = { Text(if (isSwahili) "Tafuta templeti..." else "Search templates by code, title, body...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sms_template_search")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = !onlyActiveTemplates,
                        onClick = { onlyActiveTemplates = false },
                        label = { Text(if (isSwahili) "Zote (${state.templates.size})" else "All (${state.templates.size})") }
                    )
                    FilterChip(
                        selected = onlyActiveTemplates,
                        onClick = { onlyActiveTemplates = true },
                        label = { Text(if (isSwahili) "Zilizo Hai" else "Active Only") }
                    )
                }

                filteredTemplates.forEach { tpl ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth().testTag("sms_template_${tpl.code}")
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (tpl.isSystemProtected) {
                                        Icon(Icons.Filled.Lock, contentDescription = "Protected template", modifier = Modifier.size(16.dp), tint = posColors.warning)
                                    }
                                    Text(
                                        "${tpl.code} — ${if (isSwahili) tpl.titleSw else tpl.titleEn}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                val tplActions = buildList {
                                    if (canManageTemplates) {
                                        add(
                                            UniversalActionItem(
                                                id = "edit",
                                                label = if (isSwahili) "Hariri" else "Edit",
                                                icon = Icons.Filled.Edit,
                                                onClick = { editingTemplate = tpl; showTemplateDialog = true }
                                            )
                                        )
                                        add(
                                            UniversalActionItem(
                                                id = "duplicate",
                                                label = if (isSwahili) "Nakili Templeti (Duplicate)" else "Duplicate Template",
                                                icon = Icons.Filled.ContentCopy,
                                                onClick = {
                                                    val copyCode = "${tpl.code}_COPY_${UUID.randomUUID().toString().take(3).uppercase()}"
                                                    onSaveTemplate(
                                                        tpl.copy(
                                                            id = "${businessId}_${copyCode}_${UUID.randomUUID().toString().take(5)}",
                                                            code = copyCode,
                                                            titleEn = "${tpl.titleEn} (Copy)",
                                                            titleSw = "${tpl.titleSw} (Nakala)",
                                                            isSystemProtected = false,
                                                            updatedByUid = actorUid,
                                                            updatedEpochMs = System.currentTimeMillis()
                                                        )
                                                    )
                                                }
                                            )
                                        )
                                        if (!tpl.isSystemProtected) {
                                            add(
                                                UniversalActionItem(
                                                    id = "toggle_active",
                                                    label = if (tpl.isActive) {
                                                        if (isSwahili) "Zima Templeti" else "Deactivate"
                                                    } else {
                                                        if (isSwahili) "Washa Templeti" else "Activate"
                                                    },
                                                    icon = Icons.Filled.Sync,
                                                    onClick = {
                                                        onSaveTemplate(
                                                            tpl.copy(
                                                                isActive = !tpl.isActive,
                                                                updatedByUid = actorUid,
                                                                updatedEpochMs = System.currentTimeMillis()
                                                            )
                                                        )
                                                    }
                                                )
                                            )
                                        }
                                    }
                                    add(
                                        UniversalActionItem(
                                            id = "copy_body",
                                            label = if (isSwahili) "Nakili Maandishi" else "Copy Template Text",
                                            icon = Icons.Filled.ContentCopy,
                                            onClick = {
                                                val body = if (isSwahili) tpl.bodySw else tpl.bodyEn
                                                clipboard.setText(AnnotatedString(body))
                                            }
                                        )
                                    )
                                    if (canManageTemplates && !tpl.isSystemProtected) {
                                        add(
                                            UniversalActionItem(
                                                id = "delete",
                                                label = if (isSwahili) "Futa Templeti" else "Delete Template",
                                                icon = Icons.Filled.DeleteOutline,
                                                isDestructive = true,
                                                dividerBefore = true,
                                                confirmTitle = if (isSwahili) "Futa Templeti?" else "Delete Template?",
                                                confirmMessage = if (isSwahili) {
                                                    "Una uhakika unataka kufuta templeti '${tpl.code}'?"
                                                } else {
                                                    "Are you sure you want to delete template '${tpl.code}'?"
                                                },
                                                onClick = { onDeleteTemplate(tpl.id) }
                                            )
                                        )
                                    }
                                }
                                UniversalActionMenu(
                                    actions = tplActions,
                                    contentDescription = if (isSwahili) "Vitendo vya templeti" else "Template actions",
                                    testTag = "sms_template_menu_${tpl.code}",
                                    isSwahili = isSwahili
                                )
                            }
                            val activeBody = if (isSwahili) tpl.bodySw else tpl.bodyEn
                            val bodyMetrics = remember(activeBody) { SmsPartsCalculator.calculate(activeBody) }
                            val catInfo = SmsCategory.fromCode(tpl.category)
                            Text(activeBody, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            Text(
                                text = "${if (isSwahili) catInfo.labelSw else catInfo.labelEn} • ${if (tpl.isActive) (if (isSwahili) "Hai" else "Active") else (if (isSwahili) "Imezimwa" else "Inactive")} • ${bodyMetrics.encoding.name} • ~${bodyMetrics.partsCount} part(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (tpl.isActive) MaterialTheme.colorScheme.primary else posColors.mutedText
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTemplateDialog) {
        val existing = editingTemplate
        var codeInput by remember(existing?.id) { mutableStateOf(existing?.code.orEmpty()) }
        var titleEnInput by remember(existing?.id) { mutableStateOf(existing?.titleEn.orEmpty()) }
        var titleSwInput by remember(existing?.id) { mutableStateOf(existing?.titleSw.orEmpty()) }
        var categoryInput by remember(existing?.id) { mutableStateOf(existing?.category ?: SmsCategory.CUSTOM.code) }
        var bodyEnInput by remember(existing?.id) { mutableStateOf(existing?.bodyEn.orEmpty()) }
        var bodySwInput by remember(existing?.id) { mutableStateOf(existing?.bodySw.orEmpty()) }
        var insertTargetSw by remember(existing?.id) { mutableStateOf(isSwahili) }

        val previewBodyRaw = if (insertTargetSw) bodySwInput.ifBlank { bodyEnInput } else bodyEnInput
        val previewRendered = remember(previewBodyRaw, insertTargetSw) {
            SmsTemplateEngine.samplePreview(previewBodyRaw, isSwahili = insertTargetSw)
        }
        val previewMetrics = remember(previewRendered) { SmsPartsCalculator.calculate(previewRendered) }
        val validationResult = remember(previewBodyRaw, existing?.isSystemProtected) {
            SmsTemplateEngine.validateTemplate(previewBodyRaw, existing?.isSystemProtected == true)
        }

        AlertDialog(
            onDismissRequest = { showTemplateDialog = false },
            title = {
                Text(
                    if (existing == null) {
                        if (isSwahili) "Unda Templeti ya SMS" else "Create SMS Template"
                    } else {
                        if (isSwahili) "Hariri ${existing.code}" else "Edit ${existing.code}"
                    }
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        enabled = existing == null,
                        value = codeInput,
                        onValueChange = { codeInput = it.uppercase().replace(' ', '_').take(32) },
                        label = { Text(if (isSwahili) "Msimbo wa Templeti" else "Template Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sms_tpl_code_input")
                    )
                    if (existing == null) {
                        Text(
                            if (isSwahili) "Aina ya Ujumbe" else "Category",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                SmsCategory.CUSTOM,
                                SmsCategory.DEBT_REMINDER,
                                SmsCategory.PAYMENT_CONFIRMATION,
                                SmsCategory.INVOICE_NOTIFICATION,
                                SmsCategory.SALES_RECEIPT,
                                SmsCategory.WELCOME
                            ).forEach { cat ->
                                FilterChip(
                                    selected = categoryInput == cat.code,
                                    onClick = { categoryInput = cat.code },
                                    label = { Text(if (isSwahili) cat.labelSw else cat.labelEn) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = titleEnInput,
                        onValueChange = { titleEnInput = it },
                        label = { Text("Title (English)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = titleSwInput,
                        onValueChange = { titleSwInput = it },
                        label = { Text("Title (Kiswahili)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isSwahili) "Ingiza alama kwenye:" else "Insert variable into:",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                        FilterChip(
                            selected = !insertTargetSw,
                            onClick = { insertTargetSw = false },
                            label = { Text("EN") }
                        )
                        FilterChip(
                            selected = insertTargetSw,
                            onClick = { insertTargetSw = true },
                            label = { Text("SW") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SmsTemplateEngine.AVAILABLE_VARIABLES.forEach { variable ->
                            AssistChip(
                                onClick = {
                                    val token = "{{$variable}}"
                                    if (insertTargetSw) {
                                        bodySwInput = if (bodySwInput.isBlank() || bodySwInput.endsWith(" ")) "$bodySwInput$token" else "$bodySwInput $token"
                                    } else {
                                        bodyEnInput = if (bodyEnInput.isBlank() || bodyEnInput.endsWith(" ")) "$bodyEnInput$token" else "$bodyEnInput $token"
                                    }
                                },
                                label = { Text("{{$variable}}", fontFamily = JetBrainsMonoFamily) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = bodyEnInput,
                        onValueChange = { bodyEnInput = it; insertTargetSw = false },
                        label = { Text("Body (English)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("sms_tpl_body_en_input")
                    )
                    OutlinedTextField(
                        value = bodySwInput,
                        onValueChange = { bodySwInput = it; insertTargetSw = true },
                        label = { Text("Body (Kiswahili)") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("sms_tpl_body_sw_input")
                    )
                    if (validationResult.errors.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = posColors.danger.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                validationResult.errors.forEach { err ->
                                    Text(err, style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                                }
                            }
                        }
                    }
                    if (validationResult.warnings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = posColors.warning.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                validationResult.warnings.forEach { warn ->
                                    Text(warn, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                }
                            }
                        }
                    }
                    if (previewBodyRaw.isNotBlank()) {
                        Text(
                            if (isSwahili) "Mfano wa mwonekano (${if (insertTargetSw) "SW" else "EN"}):" else "Sample preview (${if (insertTargetSw) "SW" else "EN"}):",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(previewRendered, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                        SmsPartsMeterCard(metrics = previewMetrics, isSwahili = isSwahili)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = codeInput.isNotBlank() && (bodyEnInput.isNotBlank() || bodySwInput.isNotBlank()) && validationResult.isValid,
                    onClick = {
                        showTemplateDialog = false
                        val safeEn = bodyEnInput.ifBlank { bodySwInput }
                        val safeSw = bodySwInput.ifBlank { bodyEnInput }
                        onSaveTemplate(
                            SmsTemplateEntity(
                                id = existing?.id ?: "${businessId}_${codeInput.trim()}_${UUID.randomUUID().toString().take(6)}",
                                businessId = businessId,
                                code = existing?.code ?: codeInput.trim(),
                                titleEn = titleEnInput.ifBlank { codeInput },
                                titleSw = titleSwInput.ifBlank { titleEnInput.ifBlank { codeInput } },
                                category = existing?.category ?: categoryInput,
                                bodyEn = safeEn,
                                bodySw = safeSw,
                                isSystemProtected = existing?.isSystemProtected ?: false,
                                isActive = true,
                                updatedByUid = actorUid,
                                updatedEpochMs = System.currentTimeMillis()
                            )
                        )
                    },
                    modifier = Modifier.testTag("sms_tpl_save_button")
                ) { Text(if (isSwahili) "Hifadhi" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showTemplateDialog = false }) { Text(if (isSwahili) "Ghairi" else "Cancel") }
            }
        )
    }

    editingRule?.let { rule ->
        var cooldownInput by remember(rule.id) { mutableStateOf(rule.cooldownMinutes.toString()) }
        var quietStartInput by remember(rule.id) { mutableStateOf(rule.quietHoursStartEat.toString()) }
        var quietEndInput by remember(rule.id) { mutableStateOf(rule.quietHoursEndEat.toString()) }
        var overridePhoneInput by remember(rule.id) { mutableStateOf(rule.recipientOverridePhone) }

        AlertDialog(
            onDismissRequest = { editingRule = null },
            title = { Text(if (isSwahili) rule.titleSw else rule.titleEn) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cooldownInput,
                        onValueChange = { cooldownInput = it.filter(Char::isDigit).take(4) },
                        label = { Text("Cooldown (minutes)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = quietStartInput,
                            onValueChange = { quietStartInput = it.filter(Char::isDigit).take(2) },
                            label = { Text("Quiet Start (EAT hr)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = quietEndInput,
                            onValueChange = { quietEndInput = it.filter(Char::isDigit).take(2) },
                            label = { Text("Quiet End (EAT hr)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = overridePhoneInput,
                        onValueChange = { overridePhoneInput = it },
                        label = { Text("Alert Recipient Phone (Manager / Owner)") },
                        placeholder = { Text("2557XXXXXXXX (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingRule = null
                        onSaveAutomationRule(
                            rule.copy(
                                cooldownMinutes = (cooldownInput.toIntOrNull() ?: rule.cooldownMinutes).coerceIn(0, 10080),
                                quietHoursStartEat = (quietStartInput.toIntOrNull() ?: rule.quietHoursStartEat).coerceIn(0, 23),
                                quietHoursEndEat = (quietEndInput.toIntOrNull() ?: rule.quietHoursEndEat).coerceIn(0, 23),
                                recipientOverridePhone = overridePhoneInput.trim(),
                                updatedByUid = actorUid,
                                updatedEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                ) { Text(if (isSwahili) "Hifadhi" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingRule = null }) { Text(if (isSwahili) "Ghairi" else "Cancel") }
            }
        )
    }
}

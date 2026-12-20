package space.altavox.ui.omnia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.data.local.OmniaActionExecutionEntity
import space.altavox.data.local.OmniaRecordVersionEntity
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.omnia.OmniaBulkExecutionSummary
import space.altavox.domain.omnia.OmniaBulkPreview
import space.altavox.domain.omnia.OmniaConfirmationPolicy
import space.altavox.domain.omnia.OmniaFieldDiffType
import space.altavox.domain.omnia.OmniaRecordAnnotation
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.domain.omnia.OmniaResolvedAction
import space.altavox.domain.omnia.OmniaVersionDiffEngine
import space.altavox.ui.screens.engines.QrMatrixCanvas
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OmniaConfirmDialog(
    request: OmniaConfirmRequest,
    isSwahili: Boolean,
    onConfirm: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val def = request.resolved.definition
    val policy = request.resolved.effectiveConfirmation
    val requiresReason = policy == OmniaConfirmationPolicy.REASON_REQUIRED ||
        policy == OmniaConfirmationPolicy.DOUBLE_CONFIRM
    var reason by remember(request) { mutableStateOf("") }
    var typedConfirm by remember(request) { mutableStateOf("") }
    val doubleWord = "CONFIRM"
    val canSubmit = (!requiresReason || reason.trim().length >= 3) &&
        (policy != OmniaConfirmationPolicy.DOUBLE_CONFIRM || typedConfirm.trim().equals(doubleWord, ignoreCase = true))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (request.resolved.requiresApproval) {
                    if (isSwahili) "Wasilisha kwa Idhini" else "Submit for Approval"
                } else def.label(isSwahili),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${request.record.entityType.label(isSwahili)}: ${request.record.title}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (request.resolved.requiresApproval) {
                    Text(
                        text = request.resolved.approvalReason.ifBlank {
                            if (isSwahili) "Sera ya biashara inahitaji idhini ya msimamizi."
                            else "Workspace policy requires supervisor approval before this runs."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.warning
                    )
                } else if (def.description(isSwahili).isNotBlank()) {
                    Text(
                        text = def.description(isSwahili),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
                if (requiresReason || request.resolved.requiresApproval) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = {
                            Text(
                                if (requiresReason) {
                                    if (isSwahili) "Sababu (lazima)" else "Reason (required)"
                                } else {
                                    if (isSwahili) "Sababu / maelezo" else "Reason / note"
                                }
                            )
                        },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("omnia_confirm_reason")
                    )
                }
                if (policy == OmniaConfirmationPolicy.DOUBLE_CONFIRM) {
                    OutlinedTextField(
                        value = typedConfirm,
                        onValueChange = { typedConfirm = it },
                        label = { Text(if (isSwahili) "Andika CONFIRM kuthibitisha" else "Type CONFIRM to proceed") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("omnia_confirm_word")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.trim()) },
                enabled = canSubmit,
                colors = if (def.isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = posColors.danger)
                } else ButtonDefaults.buttonColors(),
                modifier = Modifier.testTag("omnia_confirm_submit")
            ) {
                Text(
                    when {
                        request.resolved.requiresApproval -> if (isSwahili) "Wasilisha" else "Submit"
                        def.isDestructive -> if (isSwahili) "Thibitisha" else "Confirm"
                        else -> if (isSwahili) "Endelea" else "Proceed"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("omnia_confirm_cancel")) {
                Text(if (isSwahili) "Ghairi" else "Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OmniaRecordInspectorSheet(
    request: OmniaInspectorRequest,
    annotation: OmniaRecordAnnotation?,
    versions: List<OmniaRecordVersionEntity>,
    executions: List<OmniaActionExecutionEntity>,
    resolvedActions: List<OmniaResolvedAction>,
    isSwahili: Boolean,
    onAddNote: (String) -> Unit,
    onUpdateTags: (List<String>) -> Unit,
    onRestoreVersion: (OmniaRecordVersionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember(request) { mutableIntStateOf(request.initialTab.coerceIn(0, 3)) }
    val tabs = if (isSwahili) {
        listOf("Muhtasari", "Historia (${versions.size})", "Ruhusa", "Maelezo & Lebo")
    } else {
        listOf("Overview", "History (${versions.size})", "Permissions", "Notes & Tags")
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US) }
    var noteDraft by remember { mutableStateOf("") }
    var tagDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("omnia_inspector_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(request.record.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${request.record.entityType.label(isSwahili)} • ID: ${request.record.entityId.take(20)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("omnia_inspector_close")) {
                    Icon(Icons.Filled.Close, contentDescription = "Close inspector")
                }
            }
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            when (selectedTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (request.record.isFinalized) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = posColors.warningContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isSwahili) {
                                        "Rekodi hii imekamilika na hailindwi kuhaririwa kawaida."
                                    } else {
                                        "This financial record is finalized and protected from ordinary editing or hard deletion."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.warning,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                    items(request.record.fields.entries.toList()) { (k, v) ->
                        if (v.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(k, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText, modifier = Modifier.weight(0.42f))
                                Text(
                                    v,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    modifier = Modifier.weight(0.58f),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            HorizontalDivider(color = posColors.border.copy(alpha = 0.5f))
                        }
                    }
                }

                1 -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (versions.isEmpty() && executions.isEmpty()) {
                        item {
                            Text(
                                if (isSwahili) "Hakuna historia ya mabadiliko bado." else "No version snapshots or actions logged yet.",
                                color = posColors.mutedText,
                                modifier = Modifier.padding(vertical = 20.dp)
                            )
                        }
                    }
                    items(versions.size) { index ->
                        val v = versions[index]
                        val older = versions.getOrNull(index + 1)
                        val diff = older?.let {
                            OmniaVersionDiffEngine.diffJson(it.versionNumber, it.snapshotJson, v.versionNumber, v.snapshotJson)
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("v${v.versionNumber} • ${v.changedByName.ifBlank { "User" }}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                                    Text(dateFmt.format(Date(v.createdEpochMs)), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                if (v.reason.isNotBlank()) Text(v.reason, style = MaterialTheme.typography.bodySmall)
                                diff?.changes?.take(6)?.forEach { ch ->
                                    val line = when (ch.type) {
                                        OmniaFieldDiffType.ADDED -> "+ ${ch.field}: ${ch.afterValue}"
                                        OmniaFieldDiffType.REMOVED -> "- ${ch.field}: ${ch.beforeValue}"
                                        OmniaFieldDiffType.CHANGED -> "${ch.field}: ${ch.beforeValue} → ${ch.afterValue}"
                                    }
                                    Text(line, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.accentBlue)
                                }
                                if (!request.record.isFinalized) {
                                    OutlinedButton(
                                        onClick = { onRestoreVersion(v) },
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(if (isSwahili) " Rejesha v${v.versionNumber}" else " Restore v${v.versionNumber}")
                                    }
                                }
                            }
                        }
                    }
                    if (executions.isNotEmpty()) {
                        item {
                            Text(
                                if (isSwahili) "VITENDO VILIVYOREKODIWA" else "ACTION AUDIT LOG",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = posColors.mutedText,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                        items(executions.take(30), key = { it.id }) { ex ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("${ex.actionId} (${ex.state})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                    Text("${ex.actorName} • ${dateFmt.format(Date(ex.createdEpochMs))}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                            }
                            HorizontalDivider(color = posColors.border.copy(alpha = 0.4f))
                        }
                    }
                }

                2 -> LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(resolvedActions, key = { it.definition.actionId }) { ra ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (ra.enabled) Icons.Filled.CheckCircle else Icons.Filled.Lock,
                                contentDescription = null,
                                tint = if (ra.enabled) posColors.success else posColors.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(ra.definition.label(isSwahili), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (ra.enabled) {
                                        if (ra.requiresApproval) "Allowed (requires approval)" else "Allowed"
                                    } else ra.disabledReason,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ra.enabled) posColors.mutedText else posColors.warning
                                )
                            }
                        }
                        HorizontalDivider(color = posColors.border.copy(alpha = 0.4f))
                    }
                }

                3 -> Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val tags = annotation?.tags.orEmpty()
                    Text(if (isSwahili) "Lebo" else "Tags", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { onUpdateTags(tags - tag) },
                                label = { Text(tag) },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove $tag", modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tagDraft,
                            onValueChange = { tagDraft = it },
                            label = { Text(if (isSwahili) "Ongeza lebo" else "Add tag") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val clean = tagDraft.trim()
                                if (clean.isNotEmpty()) {
                                    onUpdateTags(tags + clean)
                                    tagDraft = ""
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add tag")
                        }
                    }
                    HorizontalDivider(color = posColors.border)
                    Text(if (isSwahili) "Maelezo ya Ndani" else "Internal Notes", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it },
                            label = { Text(if (isSwahili) "Andika maelezo..." else "Write a note...") },
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (noteDraft.isNotBlank()) {
                                    onAddNote(noteDraft)
                                    noteDraft = ""
                                }
                            }
                        ) {
                            Text(if (isSwahili) "Hifadhi" else "Save")
                        }
                    }
                    annotation?.notes.orEmpty().reversed().forEach { n ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(n.text, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${n.authorName} • ${dateFmt.format(Date(n.createdEpochMs))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun OmniaQrPreviewDialog(
    record: OmniaRecordRef,
    isSwahili: Boolean,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val payload = remember(record) {
        "UPOS:${record.entityType.name}:${record.referenceCode.ifBlank { record.entityId }}"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(record.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QrMatrixCanvas(
                    content = payload,
                    sizeDp = 210.dp,
                    modifier = Modifier.testTag("omnia_qr_preview_canvas")
                )
                Text(payload, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily)
            }
        },
        confirmButton = {
            OutlinedButton(onClick = { onCopy(payload) }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(if (isSwahili) " Nakili" else " Copy")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Funga" else "Close") }
        }
    )
}

@Composable
fun OmniaNoteAndTagDialog(
    request: OmniaNoteTagRequest,
    existingTags: List<String>,
    isSwahili: Boolean,
    onSaveNote: (String) -> Unit,
    onSaveTags: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember(request) {
        mutableStateOf(if (request.mode == NoteTagMode.TAGS) existingTags.joinToString(", ") else "")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (request.mode == NoteTagMode.NOTE) {
                    if (isSwahili) "Ongeza Maelezo" else "Add Note"
                } else {
                    if (isSwahili) "Dhibiti Lebo" else "Manage Tags"
                }
            )
        },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = {
                    Text(
                        if (request.mode == NoteTagMode.NOTE) {
                            if (isSwahili) "Maelezo" else "Note"
                        } else {
                            if (isSwahili) "Lebo (tenganisha kwa mkato)" else "Tags (comma-separated)"
                        }
                    )
                },
                minLines = if (request.mode == NoteTagMode.NOTE) 3 else 1,
                modifier = Modifier.fillMaxWidth().testTag("omnia_note_tag_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (request.mode == NoteTagMode.NOTE) {
                        onSaveNote(input)
                    } else {
                        onSaveTags(input.split(',').map { it.trim() }.filter { it.isNotBlank() })
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("omnia_note_tag_save")
            ) { Text(if (isSwahili) "Hifadhi" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") }
        }
    )
}

@Composable
fun OmniaBulkPreviewDialog(
    preview: OmniaBulkPreview,
    isSwahili: Boolean,
    isExecuting: Boolean,
    onExecute: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    var reason by remember(preview) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(preview.action.label(isSwahili), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isSwahili) {
                        "Zilizochaguliwa: ${preview.totalSelected} • Zinazostahili: ${preview.eligibleRecords.size} • Zilizorukwa: ${preview.skippedRecords.size}"
                    } else {
                        "Selected: ${preview.totalSelected} • Eligible: ${preview.eligibleRecords.size} • Skipped: ${preview.skippedRecords.size}"
                    }
                )
                if (preview.truncatedCount > 0) {
                    Text(
                        "Batch cap is ${preview.maxAllowed}; ${preview.truncatedCount} extra record(s) will not run in this batch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.warning
                    )
                }
                preview.skippedRecords.take(4).forEach { (rec, why) ->
                    Text("• ${rec.title}: $why", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                if (preview.action.isMutating) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (isSwahili) "Sababu (hiari)" else "Reason (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = preview.eligibleRecords.isNotEmpty() && !isExecuting,
                onClick = { onExecute(reason) },
                modifier = Modifier.testTag("omnia_bulk_execute")
            ) { Text(if (isSwahili) "Tekeleza (${preview.eligibleRecords.size})" else "Run (${preview.eligibleRecords.size})") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") }
        }
    )
}

@Composable
fun OmniaBulkSummaryDialog(
    summary: OmniaBulkExecutionSummary,
    isSwahili: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Muhtasari wa Kundi" else "Bulk Execution Summary") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Succeeded: ${summary.succeeded} / ${summary.totalAttempted}")
                if (summary.queuedForApproval > 0) Text("Pending approval: ${summary.queuedForApproval}")
                if (summary.failed > 0) Text("Failed: ${summary.failed}", color = LocalPosColors.current.danger)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text(if (isSwahili) "Sawa" else "OK") }
        }
    )
}

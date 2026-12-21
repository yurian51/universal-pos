package space.altavox.ui.screens.actions

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.data.local.CustomActionDefinitionEntity
import space.altavox.data.local.RecordActivityLogEntity
import space.altavox.data.local.RecordLockEntity
import space.altavox.data.local.RecordNoteEntity
import space.altavox.data.local.RecordVersionEntity
import space.altavox.domain.actions.ActionAvailabilityResolver
import space.altavox.domain.actions.ActionCommandId
import space.altavox.domain.actions.RecordActionContext
import space.altavox.domain.actions.RecordDiffEngine
import space.altavox.domain.actions.RecordNoteType
import space.altavox.domain.actions.ResolvedRecordAction
import space.altavox.domain.actions.SafeCustomOperation
import space.altavox.domain.model.PosPermission
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UniversalActionSheet(
    context: RecordActionContext,
    isSw: Boolean,
    lockEntity: RecordLockEntity?,
    versions: List<RecordVersionEntity>,
    notes: List<RecordNoteEntity>,
    activityLogs: List<RecordActivityLogEntity>,
    customActions: List<CustomActionDefinitionEntity>,
    chainVerification: HashChainVerificationResult?,
    onExecuteCommand: (ActionCommandId, ResolvedRecordAction, reason: String) -> Unit,
    onAddNote: (RecordNoteType, String) -> Unit,
    onTogglePinNote: (RecordNoteEntity) -> Unit,
    onDeleteNote: (RecordNoteEntity) -> Unit,
    onCaptureSnapshot: (reason: String) -> Unit,
    onRestoreVersion: (RecordVersionEntity, reason: String) -> Unit,
    onVerifyActivityChain: () -> Unit,
    onCreateCustomAction: (
        entityType: String,
        labelEn: String,
        labelSw: String,
        operation: SafeCustomOperation,
        permission: PosPermission,
        requiresReason: Boolean,
        noteTemplate: String
    ) -> Unit,
    onToggleCustomAction: (id: String, enabled: Boolean) -> Unit,
    onDeleteCustomAction: (id: String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val androidContext = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(0) } // 0=Actions, 1=Versions, 2=Notes, 3=History
    var showBuilder by remember { mutableStateOf(false) }
    var pendingReasonAction by remember { mutableStateOf<Pair<ActionCommandId, ResolvedRecordAction>?>(null) }
    var pendingReasonText by remember { mutableStateOf("") }
    var compareVersion by remember { mutableStateOf<RecordVersionEntity?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    var noteType by remember { mutableStateOf(RecordNoteType.INTERNAL_NOTE) }

    val effectiveContext = remember(context, lockEntity) {
        context.copy(isLocked = lockEntity?.isLocked ?: context.isLocked)
    }
    val resolvedActions = remember(effectiveContext, customActions) {
        ActionAvailabilityResolver.resolveActions(effectiveContext, customActions)
    }
    val canBuildCustomActions = PosPermission.MANAGE_SETTINGS in context.permissions
    val canRestoreVersion = !context.recordType.isFinancialImmutable &&
        !effectiveContext.isLocked &&
        PosPermission.MANAGE_INVENTORY in context.permissions

    if (showBuilder) {
        CustomActionBuilderDialog(
            isSw = isSw,
            defaultRecordType = context.recordType,
            existingActions = customActions,
            onCreateAction = onCreateCustomAction,
            onToggleEnabled = onToggleCustomAction,
            onDeleteAction = onDeleteCustomAction,
            onDismiss = { showBuilder = false }
        )
    }

    pendingReasonAction?.let { (cmdId, action) ->
        AlertDialog(
            onDismissRequest = { pendingReasonAction = null; pendingReasonText = "" },
            title = { Text(if (isSw) action.labelSw else action.labelEn, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pendingReasonText,
                    onValueChange = { pendingReasonText = it.take(240) },
                    label = { Text(if (isSw) "Sababu (inawekwa kwenye kumbukumbu)" else "Reason (recorded in audit log)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("action_reason_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onExecuteCommand(cmdId, action, pendingReasonText.trim())
                        pendingReasonAction = null
                        pendingReasonText = ""
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("action_reason_confirm_button")
                ) {
                    Text(if (isSw) "Thibitisha" else "Confirm")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingReasonAction = null; pendingReasonText = "" },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(if (isSw) "Ghairi" else "Cancel")
                }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("universal_action_sheet")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = context.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (effectiveContext.isLocked) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = posColors.warningContainer,
                                modifier = Modifier.testTag("action_sheet_locked_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(12.dp), tint = posColors.warning)
                                    Text(
                                        if (isSw) "IMEFUNGWA" else "LOCKED",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = posColors.warning
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(if (isSw) context.recordType.labelSw else context.recordType.labelEn)
                            if (context.subtitle.isNotBlank()) append(" • ${context.subtitle}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (canBuildCustomActions) {
                    OutlinedButton(
                        onClick = { showBuilder = true },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("action_open_builder_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Unda" else "Builder", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            SecondaryTabRow(selectedTabIndex = activeTab) {
                val tabs = listOf(
                    if (isSw) "Vitendo" else "Actions",
                    "${if (isSw) "Matoleo" else "Versions"} (${versions.size})",
                    "${if (isSw) "Maelezo" else "Notes"} (${notes.size})",
                    if (isSw) "Historia" else "History"
                )
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = activeTab == index,
                        onClick = { activeTab = index },
                        text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.testTag("action_sheet_tab_$index")
                    )
                }
            }

            when (activeTab) {
                0 -> {
                    if (effectiveContext.isLocked && lockEntity != null && lockEntity.lockReason.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = posColors.warningContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = (if (isSw) "Sababu ya kufungwa: " else "Locked reason: ") + lockEntity.lockReason +
                                    lockEntity.lockedByName.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.warning,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(resolvedActions, key = { "${it.id.name}_${it.customActionId.orEmpty()}" }) { action ->
                            val icon = iconForAction(action.id)
                            Surface(
                                onClick = {
                                    when (action.id) {
                                        ActionCommandId.ADD_NOTE -> activeTab = 2
                                        ActionCommandId.VIEW_VERSIONS -> activeTab = 1
                                        ActionCommandId.VIEW_HISTORY -> activeTab = 3
                                        ActionCommandId.LOCK, ActionCommandId.UNLOCK -> {
                                            pendingReasonAction = action.id to action
                                        }
                                        ActionCommandId.EXPORT_JSON -> {
                                            val json = RecordDiffEngine.buildExportEnvelopeJson(
                                                businessId = context.businessId,
                                                recordType = context.recordType,
                                                recordId = context.recordId,
                                                title = context.title,
                                                snapshotJson = context.snapshotJson,
                                                isLocked = effectiveContext.isLocked
                                            )
                                            sharePlainText(androidContext, "${context.title} (JSON)", json)
                                            onExecuteCommand(action.id, action, "Exported JSON snapshot")
                                        }
                                        ActionCommandId.SHARE_SUMMARY -> {
                                            val summary = context.shareSummaryText.ifBlank {
                                                "${context.title}\n${context.subtitle}"
                                            }
                                            sharePlainText(androidContext, context.title, summary)
                                            onExecuteCommand(action.id, action, "Shared record summary")
                                        }
                                        ActionCommandId.CUSTOM -> {
                                            val def = customActions.firstOrNull { it.id == action.customActionId }
                                            if (action.customOperation == SafeCustomOperation.EXPORT_RECORD_JSON) {
                                                val json = RecordDiffEngine.buildExportEnvelopeJson(
                                                    businessId = context.businessId,
                                                    recordType = context.recordType,
                                                    recordId = context.recordId,
                                                    title = context.title,
                                                    snapshotJson = context.snapshotJson,
                                                    isLocked = effectiveContext.isLocked
                                                )
                                                sharePlainText(androidContext, "${context.title} (JSON)", json)
                                                onExecuteCommand(action.id, action, "Custom JSON export")
                                            } else if (def?.requiresReason == true) {
                                                pendingReasonAction = action.id to action
                                            } else {
                                                onExecuteCommand(action.id, action, def?.defaultNoteTemplate.orEmpty())
                                            }
                                        }
                                        else -> onExecuteCommand(action.id, action, "")
                                    }
                                },
                                enabled = action.enabled,
                                shape = RoundedCornerShape(12.dp),
                                color = if (action.enabled) {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (action.isDestructive && action.enabled) posColors.danger.copy(alpha = 0.35f)
                                    else posColors.border
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("action_cmd_${action.id.name.lowercase()}${action.customActionId?.let { "_$it" }.orEmpty()}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = when {
                                            !action.enabled -> posColors.mutedText
                                            action.isDestructive -> posColors.danger
                                            action.id == ActionCommandId.CUSTOM -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isSw) action.labelSw else action.labelEn,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (action.enabled) MaterialTheme.colorScheme.onSurface else posColors.mutedText
                                        )
                                        if (!action.enabled && action.disabledReasonEn.isNotBlank()) {
                                            Text(
                                                text = if (isSw) action.disabledReasonSw else action.disabledReasonEn,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = posColors.warning
                                            )
                                        }
                                    }
                                    if (action.id == ActionCommandId.CUSTOM) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = if (isSw) "Maalum" else "Custom",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isSw) "Hifadhi ya matoleo ya kumbukumbu" else "Immutable record snapshots",
                            style = MaterialTheme.typography.labelMedium,
                            color = posColors.mutedText
                        )
                        OutlinedButton(
                            onClick = { onCaptureSnapshot(if (isSw) "Toleo la mkono" else "Manual snapshot") },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("action_capture_snapshot_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSw) "Hifadhi Sasa" else "Snapshot", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    compareVersion?.let { target ->
                        val diffs = remember(target.snapshotJson, context.snapshotJson) {
                            RecordDiffEngine.diffSnapshots(target.snapshotJson, context.snapshotJson)
                        }
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth().testTag("action_version_diff_card")
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isSw) "Linganisha v${target.versionNumber} na Sasa" else "Compare v${target.versionNumber} vs Current",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = { compareVersion = null }) { Text(if (isSw) "Funga" else "Close") }
                                }
                                if (diffs.isEmpty()) {
                                    Text(
                                        if (isSw) "Hakuna tofauti kati ya toleo hili na la sasa." else "No field differences from the current record.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = posColors.mutedText
                                    )
                                } else {
                                    diffs.take(12).forEach { diff ->
                                        Text(
                                            text = "${diff.field}: ${diff.beforeValue.ifBlank { "∅" }} → ${diff.afterValue.ifBlank { "∅" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily
                                        )
                                    }
                                    if (diffs.size > 12) {
                                        Text("+${diffs.size - 12} more fields", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                }
                                if (canRestoreVersion && diffs.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        if (isSw) "Kumbuka: idadi ya stoo hairejeshwi ili kulinda ledger ya stoo." else "Note: stock quantity is preserved to protect the stock movement ledger.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.accentBlue
                                    )
                                    Button(
                                        onClick = {
                                            onRestoreVersion(target, "Restored from v${target.versionNumber}")
                                            compareVersion = null
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("action_restore_version_confirm")
                                    ) {
                                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isSw) "Rejesha v${target.versionNumber}" else "Restore v${target.versionNumber}")
                                    }
                                }
                            }
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (versions.isEmpty()) {
                            item {
                                Text(
                                    if (isSw) "Bado hakuna matoleo yaliyohifadhiwa. Bonyeza 'Hifadhi Sasa'." else "No snapshots saved yet. Tap Snapshot to capture the current baseline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        items(versions, key = { it.id }) { ver ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "v${ver.versionNumber} • ${ver.changeSummary}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "${formatEpoch(ver.createdEpochMs)} • ${ver.actorName.ifBlank { "System" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    TextButton(
                                        onClick = { compareVersion = ver },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("action_compare_v${ver.versionNumber}")
                                    ) {
                                        Text(if (isSw) "Linganisha" else "Compare")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecordNoteType.entries.forEach { nt ->
                            FilterChip(
                                selected = noteType == nt,
                                onClick = { noteType = nt },
                                label = { Text(if (isSw) nt.labelSw else nt.labelEn, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = noteDraft,
                            onValueChange = { noteDraft = it.take(1000) },
                            placeholder = { Text(if (isSw) "Andika maelezo au maoni..." else "Add a comment or internal note...") },
                            maxLines = 3,
                            modifier = Modifier.weight(1f).testTag("action_note_input")
                        )
                        Button(
                            enabled = noteDraft.trim().isNotEmpty(),
                            onClick = {
                                onAddNote(noteType, noteDraft.trim())
                                noteDraft = ""
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("action_note_submit_button")
                        ) {
                            Text(if (isSw) "Weka" else "Post")
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (notes.isEmpty()) {
                            item {
                                Text(
                                    if (isSw) "Hakuna maelezo bado." else "No comments or notes on this record yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        items(notes, key = { it.id }) { note ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (note.isPinned) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            "${RecordNoteType.fromStored(note.noteType).let { if (isSw) it.labelSw else it.labelEn }} • ${note.authorName.ifBlank { "Staff" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(note.body, style = MaterialTheme.typography.bodySmall)
                                        Text(formatEpoch(note.createdEpochMs), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                    Row {
                                        IconButton(
                                            onClick = { onTogglePinNote(note) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Filled.PushPin,
                                                contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                                                tint = if (note.isPinned) MaterialTheme.colorScheme.primary else posColors.mutedText,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteNote(note) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "Remove note",
                                                tint = posColors.danger,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (chainVerification?.isValid == false) Icons.Filled.Warning else Icons.Filled.VerifiedUser,
                                contentDescription = null,
                                tint = when (chainVerification?.isValid) {
                                    true -> posColors.success
                                    false -> posColors.danger
                                    null -> posColors.mutedText
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = chainVerification?.summary
                                    ?: if (isSw) "Kumbukumbu zenye mnyororo wa SHA-256" else "SHA-256 tamper-evident log",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (chainVerification?.isValid) {
                                    true -> posColors.success
                                    false -> posColors.danger
                                    null -> posColors.mutedText
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onVerifyActivityChain,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("action_verify_chain_button")
                        ) {
                            Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSw) "Hakiki" else "Verify", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    HorizontalDivider(color = posColors.border)
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (activityLogs.isEmpty()) {
                            item {
                                Text(
                                    if (isSw) "Hakuna historia ya vitendo bado." else "No recorded activity on this item yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        items(activityLogs, key = { it.id }) { log ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            log.action.replace('_', ' '),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            log.entryHash.take(8),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = JetBrainsMonoFamily,
                                            color = posColors.accentBlue
                                        )
                                    }
                                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                                    if (log.reason.isNotBlank()) {
                                        Text(
                                            (if (isSw) "Sababu: " else "Reason: ") + log.reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    Text(
                                        "${formatEpoch(log.createdEpochMs)} • ${log.actorName.ifBlank { "System" }}",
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
}

private fun iconForAction(id: ActionCommandId): ImageVector = when (id) {
    ActionCommandId.EDIT -> Icons.Filled.Edit
    ActionCommandId.ADJUST_STOCK -> Icons.Filled.Tune
    ActionCommandId.DUPLICATE -> Icons.Filled.ContentCopy
    ActionCommandId.QUARANTINE_TOGGLE -> Icons.Filled.Warning
    ActionCommandId.ARCHIVE -> Icons.Filled.Archive
    ActionCommandId.RESTORE -> Icons.Filled.Restore
    ActionCommandId.LOCK -> Icons.Filled.Lock
    ActionCommandId.UNLOCK -> Icons.Filled.LockOpen
    ActionCommandId.ADD_NOTE -> Icons.Filled.NoteAdd
    ActionCommandId.VIEW_VERSIONS -> Icons.Filled.History
    ActionCommandId.VIEW_HISTORY -> Icons.Filled.Shield
    ActionCommandId.EXPORT_JSON -> Icons.Filled.Download
    ActionCommandId.SHARE_SUMMARY -> Icons.Filled.Share
    ActionCommandId.OPEN_QR -> Icons.Filled.QrCode2
    ActionCommandId.CUSTOM -> Icons.Filled.AutoAwesome
}

private fun formatEpoch(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date(epochMs))
}

private fun sharePlainText(context: android.content.Context, subject: String, body: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, subject))
    }
}

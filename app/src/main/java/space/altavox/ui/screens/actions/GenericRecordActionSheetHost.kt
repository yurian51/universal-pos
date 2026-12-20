package space.altavox.ui.screens.actions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.data.actions.UniversalActionRepository
import space.altavox.data.local.AppDatabase
import space.altavox.domain.actions.ActionCommandId
import space.altavox.domain.actions.ActionRecordType
import space.altavox.domain.actions.RecordActionContext
import space.altavox.domain.actions.RecordNoteType
import space.altavox.domain.actions.SafeCustomOperation
import space.altavox.domain.model.PosPermission
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.ui.PosUiState

/**
 * Reusable Action Center 2.0 host for Sales, Expenses, Customers, Suppliers, and other records.
 * Reuses the exact same Room tables, RBAC rules, lock controls, notes, SHA-256 audit chain,
 * and Admin Action Builder as Inventory products.
 */
@Composable
fun GenericRecordActionSheetHost(
    recordType: ActionRecordType,
    recordId: String,
    title: String,
    subtitle: String,
    snapshotJson: String,
    shareSummaryText: String,
    state: PosUiState,
    isSw: Boolean,
    isActive: Boolean = true,
    onEdit: (() -> Unit)? = null,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context.applicationContext) {
        UniversalActionRepository(AppDatabase.getInstance(context.applicationContext).actionEngineDao())
    }
    val businessId = state.activeBusiness?.id.orEmpty()
    val branchId = state.activeBranch?.id.orEmpty()
    val actorUid = state.userProfile?.userId.orEmpty()
    val actorName = state.activeMember?.displayName?.ifBlank { state.userProfile?.displayName.orEmpty() }.orEmpty().ifBlank { "Staff" }

    val permissions = remember(state.activeMember, state.activeBusiness, actorUid) {
        PosPermission.entries.filter { state.hasPermission(it) }.toSet()
    }

    val versions by remember(businessId, recordType, recordId) {
        repository.observeVersions(businessId, recordType, recordId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val notes by remember(businessId, recordType, recordId) {
        repository.observeNotes(businessId, recordType, recordId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val lockEntity by remember(businessId, recordType, recordId) {
        repository.observeLock(businessId, recordType, recordId)
    }.collectAsStateWithLifecycle(initialValue = null)

    val activityLogs by remember(businessId, recordType, recordId) {
        repository.observeActivity(businessId, recordType, recordId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val customActions by remember(businessId, recordType) {
        repository.observeCustomActions(businessId, recordType)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var chainVerification by remember { mutableStateOf<HashChainVerificationResult?>(null) }

    LaunchedEffect(businessId, recordType, recordId, snapshotJson) {
        if (businessId.isNotBlank() && recordId.isNotBlank()) {
            withContext(Dispatchers.IO) {
                repository.captureVersionIfChanged(
                    businessId = businessId,
                    branchId = branchId,
                    type = recordType,
                    recordId = recordId,
                    entityTitle = title,
                    snapshotJson = snapshotJson,
                    actorUid = actorUid,
                    actorName = actorName,
                    reason = "Auto-snapshot on inspection",
                    actionLabel = "SNAPSHOT_RECORDED"
                )
            }
        }
    }

    val actionContext = remember(
        businessId, recordType, recordId, title, subtitle, isActive, lockEntity, snapshotJson, shareSummaryText, permissions
    ) {
        RecordActionContext(
            businessId = businessId,
            recordType = recordType,
            recordId = recordId,
            title = title,
            subtitle = subtitle,
            isActive = isActive,
            isLocked = lockEntity?.isLocked == true,
            snapshotJson = snapshotJson,
            shareSummaryText = shareSummaryText,
            permissions = permissions,
            canUnlock = PosPermission.MANAGE_SETTINGS in permissions || PosPermission.MANAGE_EMPLOYEES in permissions
        )
    }

    UniversalActionSheet(
        context = actionContext,
        isSw = isSw,
        lockEntity = lockEntity,
        versions = versions,
        notes = notes,
        activityLogs = activityLogs,
        customActions = customActions,
        chainVerification = chainVerification,
        onExecuteCommand = { cmdId, action, reason ->
            when (cmdId) {
                ActionCommandId.EDIT -> {
                    onDismiss()
                    onEdit?.invoke()
                }
                ActionCommandId.LOCK -> {
                    scope.launch(Dispatchers.IO) {
                        repository.lockRecord(businessId, branchId, recordType, recordId, reason, actorUid, actorName)
                        withContext(Dispatchers.Main) { onNotify(if (isSw) "Kumbukumbu imefungwa." else "Record locked.") }
                    }
                }
                ActionCommandId.UNLOCK -> {
                    scope.launch(Dispatchers.IO) {
                        repository.unlockRecord(businessId, branchId, recordType, recordId, reason, actorUid, actorName)
                        withContext(Dispatchers.Main) { onNotify(if (isSw) "Kumbukumbu imefunguliwa." else "Record unlocked.") }
                    }
                }
                ActionCommandId.EXPORT_JSON, ActionCommandId.SHARE_SUMMARY -> {
                    scope.launch(Dispatchers.IO) {
                        repository.recordLifecycleEvent(
                            businessId, branchId, recordType, recordId, cmdId.name, actorUid, actorName, reason
                        )
                    }
                }
                ActionCommandId.CUSTOM -> {
                    val safeOp = action.customOperation ?: return@UniversalActionSheet
                    scope.launch(Dispatchers.IO) {
                        when (safeOp) {
                            SafeCustomOperation.ADD_INTERNAL_NOTE -> repository.addNote(
                                businessId, branchId, recordType, recordId,
                                RecordNoteType.INTERNAL_NOTE, reason.ifBlank { action.labelEn }, actorUid, actorName
                            )
                            SafeCustomOperation.FLAG_FOR_REVIEW -> {
                                repository.addNote(
                                    businessId, branchId, recordType, recordId,
                                    RecordNoteType.APPROVAL_NOTE, "[REVIEW] ${reason.ifBlank { action.labelEn }}", actorUid, actorName
                                )
                                repository.recordLifecycleEvent(
                                    businessId, branchId, recordType, recordId,
                                    "CUSTOM_FLAG_REVIEW", actorUid, actorName, action.labelEn, reason = reason
                                )
                            }
                            SafeCustomOperation.LOCK_RECORD -> repository.lockRecord(
                                businessId, branchId, recordType, recordId, reason.ifBlank { action.labelEn }, actorUid, actorName
                            )
                            SafeCustomOperation.UNLOCK_RECORD -> repository.unlockRecord(
                                businessId, branchId, recordType, recordId, reason.ifBlank { action.labelEn }, actorUid, actorName
                            )
                            SafeCustomOperation.EXPORT_RECORD_JSON -> repository.recordLifecycleEvent(
                                businessId, branchId, recordType, recordId,
                                "CUSTOM_EXPORT_JSON", actorUid, actorName, action.labelEn, reason = reason
                            )
                            SafeCustomOperation.ARCHIVE_RECORD -> Unit // Respect immutability on non-inventory records
                        }
                        withContext(Dispatchers.Main) {
                            onNotify(if (isSw) "Kitendo kimetekelezwa: ${action.labelSw}" else "Executed: ${action.labelEn}")
                        }
                    }
                }
                else -> Unit
            }
        },
        onAddNote = { type, body ->
            scope.launch(Dispatchers.IO) {
                repository.addNote(businessId, branchId, recordType, recordId, type, body, actorUid, actorName)
            }
        },
        onTogglePinNote = { note ->
            scope.launch(Dispatchers.IO) { repository.togglePinNote(businessId, note) }
        },
        onDeleteNote = { note ->
            scope.launch(Dispatchers.IO) { repository.deleteNoteSoft(businessId, branchId, recordType, recordId, note, actorUid, actorName) }
        },
        onCaptureSnapshot = { reason ->
            scope.launch(Dispatchers.IO) {
                repository.captureVersionIfChanged(
                    businessId = businessId, branchId = branchId, type = recordType,
                    recordId = recordId, entityTitle = title, snapshotJson = snapshotJson,
                    actorUid = actorUid, actorName = actorName, reason = reason,
                    actionLabel = "MANUAL_SNAPSHOT", forceCapture = true
                )
                withContext(Dispatchers.Main) { onNotify(if (isSw) "Toleo jipya limehifadhiwa." else "Snapshot saved.") }
            }
        },
        onRestoreVersion = { _, _ ->
            onNotify(
                if (isSw) "Kumbukumbu hii inalindwa — hariri kupitia fomu rasmi."
                else "Direct rollback is restricted for this record type to preserve financial/CRM integrity."
            )
        },
        onVerifyActivityChain = {
            scope.launch(Dispatchers.IO) { chainVerification = repository.verifyBusinessActivityChain(businessId) }
        },
        onCreateCustomAction = { scopeType, labelEn, labelSw, op, perm, requiresReason, noteTemplate ->
            scope.launch(Dispatchers.IO) {
                val res = repository.saveCustomAction(
                    businessId, scopeType, labelEn, labelSw, op, perm, requiresReason, noteTemplate, actorUid
                )
                withContext(Dispatchers.Main) {
                    res.onSuccess { onNotify(if (isSw) "Kitendo maalum kimeundwa." else "Custom action saved.") }
                        .onFailure { onNotify(it.message ?: "Failed to save action.") }
                }
            }
        },
        onToggleCustomAction = { id, enabled ->
            scope.launch(Dispatchers.IO) { repository.toggleCustomAction(businessId, id, enabled) }
        },
        onDeleteCustomAction = { id ->
            scope.launch(Dispatchers.IO) { repository.deleteCustomAction(businessId, id) }
        },
        onDismiss = onDismiss
    )
}

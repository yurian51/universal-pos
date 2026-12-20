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
import space.altavox.domain.actions.ProductSnapshotCodec
import space.altavox.domain.actions.RecordActionContext
import space.altavox.domain.actions.RecordNoteType
import space.altavox.domain.actions.SafeCustomOperation
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel

@Composable
fun ProductActionSheetHost(
    product: Product,
    state: PosUiState,
    viewModel: PosViewModel,
    currency: String,
    isSw: Boolean,
    onEdit: (Product) -> Unit,
    onAdjustStock: (Product) -> Unit,
    onDuplicateDraft: (Product) -> Unit,
    onOpenQr: (Product) -> Unit,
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
    val recordType = if (product.isService) ActionRecordType.SERVICE else ActionRecordType.PRODUCT
    val snapshotJson = remember(product) { ProductSnapshotCodec.toSnapshotJson(product) }

    val permissions = remember(state.activeMember, state.activeBusiness, actorUid) {
        PosPermission.entries.filter { state.hasPermission(it) }.toSet()
    }

    val versions by remember(businessId, recordType, product.id) {
        repository.observeVersions(businessId, recordType, product.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val notes by remember(businessId, recordType, product.id) {
        repository.observeNotes(businessId, recordType, product.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val lockEntity by remember(businessId, recordType, product.id) {
        repository.observeLock(businessId, recordType, product.id)
    }.collectAsStateWithLifecycle(initialValue = null)

    val activityLogs by remember(businessId, recordType, product.id) {
        repository.observeActivity(businessId, recordType, product.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val customActions by remember(businessId, recordType) {
        repository.observeCustomActions(businessId, recordType)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var chainVerification by remember { mutableStateOf<HashChainVerificationResult?>(null) }

    // Automatically capture a baseline snapshot when the product state changes or is first inspected
    LaunchedEffect(businessId, product.id, snapshotJson) {
        if (businessId.isNotBlank() && product.id.isNotBlank()) {
            withContext(Dispatchers.IO) {
                repository.captureVersionIfChanged(
                    businessId = businessId,
                    branchId = branchId,
                    type = recordType,
                    recordId = product.id,
                    entityTitle = product.name,
                    snapshotJson = snapshotJson,
                    actorUid = actorUid,
                    actorName = actorName,
                    reason = "Auto-snapshot on inspection/update",
                    actionLabel = "SNAPSHOT_RECORDED"
                )
            }
        }
    }

    val actionContext = remember(product, businessId, recordType, snapshotJson, permissions, lockEntity, currency, isSw) {
        RecordActionContext(
            businessId = businessId,
            recordType = recordType,
            recordId = product.id,
            title = product.name,
            subtitle = buildString {
                append("SKU: ${product.sku}")
                append(" • ${MoneyFormatter.format(product.sellingPriceMinor, currency)}")
                if (!product.isService) append(" • ${product.stockQty} ${product.unit}")
            },
            isActive = product.isActive,
            isLocked = lockEntity?.isLocked == true,
            isQuarantined = product.isQuarantined,
            snapshotJson = snapshotJson,
            shareSummaryText = buildString {
                appendLine(product.name)
                appendLine("SKU: ${product.sku}")
                if (product.barcode.isNotBlank()) appendLine("Barcode: ${product.barcode}")
                appendLine("Price: ${MoneyFormatter.format(product.sellingPriceMinor, currency)}")
                if (!product.isService) appendLine("Stock: ${product.stockQty} ${product.unit}")
                append("Category: ${product.category}")
            },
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
                    onEdit(product)
                }
                ActionCommandId.ADJUST_STOCK -> {
                    onDismiss()
                    onAdjustStock(product)
                }
                ActionCommandId.OPEN_QR -> {
                    onDismiss()
                    onOpenQr(product)
                }
                ActionCommandId.DUPLICATE -> {
                    val draft = product.copy(
                        id = "",
                        name = "${product.name} (Copy)",
                        sku = "${product.sku}-COPY",
                        barcode = "",
                        stockQty = 0L,
                        isActive = true
                    )
                    scope.launch(Dispatchers.IO) {
                        repository.recordLifecycleEvent(
                            businessId, branchId, recordType, product.id,
                            "DUPLICATED_DRAFT", actorUid, actorName,
                            "Opened duplicate draft from ${product.sku}"
                        )
                    }
                    onDismiss()
                    onDuplicateDraft(draft)
                }
                ActionCommandId.QUARANTINE_TOGGLE -> {
                    val nextQ = !product.isQuarantined
                    val qReason = reason.ifBlank { if (nextQ) "Manual quarantine via Action Center" else "Released via Action Center" }
                    viewModel.toggleProductQuarantine(product, nextQ, qReason)
                    scope.launch(Dispatchers.IO) {
                        repository.recordLifecycleEvent(
                            businessId, branchId, recordType, product.id,
                            if (nextQ) "QUARANTINED" else "QUARANTINE_RELEASED",
                            actorUid, actorName,
                            if (nextQ) "Placed in quarantine" else "Released from quarantine",
                            reason = qReason
                        )
                    }
                    onDismiss()
                }
                ActionCommandId.ARCHIVE -> {
                    viewModel.archiveProduct(product)
                    scope.launch(Dispatchers.IO) {
                        repository.recordLifecycleEvent(
                            businessId, branchId, recordType, product.id,
                            "ARCHIVED", actorUid, actorName,
                            "Archived to Recycle Bin",
                            beforeSummary = "ACTIVE", afterSummary = "ARCHIVED", reason = reason
                        )
                    }
                    onDismiss()
                }
                ActionCommandId.RESTORE -> {
                    viewModel.restoreProduct(product)
                    scope.launch(Dispatchers.IO) {
                        repository.recordLifecycleEvent(
                            businessId, branchId, recordType, product.id,
                            "RESTORED", actorUid, actorName,
                            "Restored from Recycle Bin",
                            beforeSummary = "ARCHIVED", afterSummary = "ACTIVE", reason = reason
                        )
                    }
                    onDismiss()
                }
                ActionCommandId.LOCK -> {
                    scope.launch(Dispatchers.IO) {
                        repository.lockRecord(businessId, branchId, recordType, product.id, reason, actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            viewModel.notify(if (isSw) "Kumbukumbu imefungwa." else "Record locked.")
                        }
                    }
                }
                ActionCommandId.UNLOCK -> {
                    scope.launch(Dispatchers.IO) {
                        repository.unlockRecord(businessId, branchId, recordType, product.id, reason, actorUid, actorName)
                        withContext(Dispatchers.Main) {
                            viewModel.notify(if (isSw) "Kumbukumbu imefunguliwa." else "Record unlocked.")
                        }
                    }
                }
                ActionCommandId.EXPORT_JSON, ActionCommandId.SHARE_SUMMARY -> {
                    scope.launch(Dispatchers.IO) {
                        repository.recordLifecycleEvent(
                            businessId, branchId, recordType, product.id,
                            cmdId.name, actorUid, actorName, reason
                        )
                    }
                }
                ActionCommandId.CUSTOM -> {
                    val safeOp = action.customOperation ?: return@UniversalActionSheet
                    scope.launch(Dispatchers.IO) {
                        when (safeOp) {
                            SafeCustomOperation.ADD_INTERNAL_NOTE -> {
                                repository.addNote(
                                    businessId, branchId, recordType, product.id,
                                    RecordNoteType.INTERNAL_NOTE,
                                    reason.ifBlank { action.labelEn },
                                    actorUid, actorName
                                )
                            }
                            SafeCustomOperation.FLAG_FOR_REVIEW -> {
                                repository.addNote(
                                    businessId, branchId, recordType, product.id,
                                    RecordNoteType.APPROVAL_NOTE,
                                    "[REVIEW] ${reason.ifBlank { action.labelEn }}",
                                    actorUid, actorName
                                )
                                repository.recordLifecycleEvent(
                                    businessId, branchId, recordType, product.id,
                                    "CUSTOM_FLAG_REVIEW", actorUid, actorName,
                                    action.labelEn, reason = reason
                                )
                            }
                            SafeCustomOperation.LOCK_RECORD -> {
                                repository.lockRecord(businessId, branchId, recordType, product.id, reason.ifBlank { action.labelEn }, actorUid, actorName)
                            }
                            SafeCustomOperation.UNLOCK_RECORD -> {
                                repository.unlockRecord(businessId, branchId, recordType, product.id, reason.ifBlank { action.labelEn }, actorUid, actorName)
                            }
                            SafeCustomOperation.ARCHIVE_RECORD -> {
                                withContext(Dispatchers.Main) { viewModel.archiveProduct(product) }
                                repository.recordLifecycleEvent(
                                    businessId, branchId, recordType, product.id,
                                    "CUSTOM_ARCHIVED", actorUid, actorName, action.labelEn, reason = reason
                                )
                            }
                            SafeCustomOperation.EXPORT_RECORD_JSON -> {
                                repository.recordLifecycleEvent(
                                    businessId, branchId, recordType, product.id,
                                    "CUSTOM_EXPORT_JSON", actorUid, actorName, action.labelEn, reason = reason
                                )
                            }
                        }
                        withContext(Dispatchers.Main) {
                            viewModel.notify(if (isSw) "Kitendo kimetekelezwa: ${action.labelSw}" else "Executed: ${action.labelEn}")
                        }
                    }
                }
                else -> Unit
            }
        },
        onAddNote = { type, body ->
            scope.launch(Dispatchers.IO) {
                repository.addNote(businessId, branchId, recordType, product.id, type, body, actorUid, actorName)
            }
        },
        onTogglePinNote = { note ->
            scope.launch(Dispatchers.IO) { repository.togglePinNote(businessId, note) }
        },
        onDeleteNote = { note ->
            scope.launch(Dispatchers.IO) { repository.deleteNoteSoft(businessId, branchId, recordType, product.id, note, actorUid, actorName) }
        },
        onCaptureSnapshot = { reason ->
            scope.launch(Dispatchers.IO) {
                repository.captureVersionIfChanged(
                    businessId = businessId, branchId = branchId, type = recordType,
                    recordId = product.id, entityTitle = product.name, snapshotJson = snapshotJson,
                    actorUid = actorUid, actorName = actorName, reason = reason,
                    actionLabel = "MANUAL_SNAPSHOT", forceCapture = true
                )
                withContext(Dispatchers.Main) {
                    viewModel.notify(if (isSw) "Toleo jipya limehifadhiwa." else "Snapshot saved.")
                }
            }
        },
        onRestoreVersion = { targetVer, reason ->
            val restored = ProductSnapshotCodec.applySnapshotToProduct(product, targetVer.snapshotJson)
            viewModel.saveProduct(restored)
            scope.launch(Dispatchers.IO) {
                repository.captureVersionIfChanged(
                    businessId = businessId, branchId = branchId, type = recordType,
                    recordId = product.id, entityTitle = restored.name,
                    snapshotJson = ProductSnapshotCodec.toSnapshotJson(restored),
                    actorUid = actorUid, actorName = actorName, reason = reason,
                    actionLabel = "VERSION_RESTORED", forceCapture = true
                )
                withContext(Dispatchers.Main) {
                    viewModel.notify(
                        if (isSw) "Imerejeshwa kutoka v${targetVer.versionNumber} (stoo haijabadilishwa)."
                        else "Restored metadata from v${targetVer.versionNumber} (stock qty preserved)."
                    )
                }
            }
        },
        onVerifyActivityChain = {
            scope.launch(Dispatchers.IO) {
                chainVerification = repository.verifyBusinessActivityChain(businessId)
            }
        },
        onCreateCustomAction = { scopeType, labelEn, labelSw, op, perm, requiresReason, noteTemplate ->
            scope.launch(Dispatchers.IO) {
                val res = repository.saveCustomAction(
                    businessId = businessId, entityType = scopeType, labelEn = labelEn,
                    labelSw = labelSw, operation = op, requiredPermission = perm,
                    requiresReason = requiresReason, defaultNoteTemplate = noteTemplate,
                    actorUid = actorUid
                )
                withContext(Dispatchers.Main) {
                    res.onSuccess {
                        viewModel.notify(if (isSw) "Kitendo maalum kimeundwa." else "Custom action saved.")
                    }.onFailure {
                        viewModel.notify(it.message ?: "Failed to save action.")
                    }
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

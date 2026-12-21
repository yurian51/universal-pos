package space.altavox.ui.omnia

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.omnia.OmniaActionDefinition
import space.altavox.domain.omnia.OmniaActionPolicyEvaluator
import space.altavox.domain.omnia.OmniaConfirmationPolicy
import space.altavox.domain.omnia.OmniaContextualAdvisor
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaRecordAnnotation
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel

@Composable
fun rememberOmniaActionController(
    posState: PosUiState,
    suiteState: BusinessSuiteUiState,
    serviceOrders: List<ServiceOrderEntity>,
    posViewModel: PosViewModel,
    omniaViewModel: OmniaViewModel,
    hasInternet: Boolean,
    hideAmounts: Boolean,
    onNavigateRoute: (String) -> Unit
): Pair<OmniaActionController, OmniaActionDispatcher> {
    val context = LocalContext.current
    val latestPos by rememberUpdatedState(posState)
    val latestSuite by rememberUpdatedState(suiteState)
    val latestOrders by rememberUpdatedState(serviceOrders)
    val latestInternet by rememberUpdatedState(hasInternet)
    val latestHide by rememberUpdatedState(hideAmounts)
    val latestNavigate by rememberUpdatedState(onNavigateRoute)
    val omniaState by omniaViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(posState.activeBusiness?.id) {
        omniaViewModel.bindBusiness(posState.activeBusiness?.id.orEmpty())
    }

    val dispatcher = remember(context, posViewModel, omniaViewModel) {
        OmniaActionDispatcher(
            context = context,
            posViewModel = posViewModel,
            omniaViewModel = omniaViewModel,
            getPosState = { latestPos },
            getSuiteState = { latestSuite },
            getServiceOrders = { latestOrders },
            hasInternet = { latestInternet },
            hideAmounts = { latestHide },
            onNavigateRoute = { latestNavigate(it) }
        )
    }

    val controller = remember(omniaState.bulkSelection, omniaState.annotationsMap, dispatcher) {
        object : OmniaActionController {
            override val isBulkMode: Boolean get() = omniaState.bulkSelection.isNotEmpty()
            override val selectedRecords: List<OmniaRecordRef> get() = omniaState.bulkSelection.values.toList()
            override fun openMenu(record: OmniaRecordRef, localHandlers: Map<String, () -> Unit>) {
                omniaViewModel.openMenu(record, localHandlers)
            }
            override fun openInspector(record: OmniaRecordRef, initialTab: Int) {
                omniaViewModel.openInspector(record, initialTab)
            }
            override fun toggleBulkSelect(record: OmniaRecordRef) = omniaViewModel.toggleBulkSelect(record)
            override fun isSelected(record: OmniaRecordRef): Boolean = record.compositeKey in omniaState.bulkSelection
            override fun clearBulkSelection() = omniaViewModel.clearBulkSelection()
            override fun previewBulkAction(action: OmniaActionDefinition) {
                val preview = dispatcher.buildBulkPreview(action, omniaState.bulkSelection.values.toList())
                omniaViewModel.openBulkPreview(preview)
            }
            override fun annotationFor(record: OmniaRecordRef): OmniaRecordAnnotation? =
                omniaState.annotationsMap[record.compositeKey]
        }
    }

    return controller to dispatcher
}

@Composable
fun OmniaActionHost(
    posState: PosUiState,
    omniaViewModel: OmniaViewModel,
    dispatcher: OmniaActionDispatcher,
    hasInternet: Boolean,
    hideAmounts: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val omniaState by omniaViewModel.uiState.collectAsStateWithLifecycle()
    val isSwahili = posState.language == "sw"
    val currency = posState.activeBusiness?.currency ?: "TZS"

    val anyOverlay = omniaViewModel.hasActiveOverlay()
    if (anyOverlay || omniaState.isBulkMode) {
        BackHandler {
            if (omniaViewModel.hasActiveOverlay()) {
                omniaViewModel.dismissTopOverlay()
            } else {
                omniaViewModel.clearBulkSelection()
            }
        }
    }

    // Floating bulk toolbar when records are selected.
    if (omniaState.isBulkMode) {
        val selected = remember(omniaState.bulkSelection) { omniaState.bulkSelection.values.toList() }
        val bulkActions = remember(selected) { omniaViewModel.bulkActionsFor(selected) }
        Box(modifier = Modifier.fillMaxSize()) {
            OmniaBulkActionToolbar(
                selectedCount = selected.size,
                actions = bulkActions,
                isSwahili = isSwahili,
                onActionClick = { def ->
                    omniaViewModel.openBulkPreview(dispatcher.buildBulkPreview(def, selected))
                },
                onClear = omniaViewModel::clearBulkSelection,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    // Contextual action menu sheet.
    omniaState.activeMenu?.let { req ->
        val dupCount = remember(req.record, posState.customers) {
            if (req.record.entityType == OmniaEntityType.CUSTOMER || req.record.entityType == OmniaEntityType.DEBTOR) {
                val targetDigits = req.record.primaryPhone.filter(Char::isDigit).takeLast(9)
                val targetName = req.record.title.trim().lowercase()
                posState.customers.count { c ->
                    c.id != req.record.entityId && (
                        (targetDigits.length >= 7 && c.phone.filter(Char::isDigit).takeLast(9) == targetDigits) ||
                            (targetName.length >= 3 && c.name.trim().lowercase() == targetName)
                        )
                }
            } else 0
        }
        val actionCtx = remember(posState, omniaState.policies, omniaState.annotationsMap, hasInternet, hideAmounts, req.record, dupCount) {
            omniaViewModel.buildContext(posState, hasInternet, hideAmounts, req.record, dupCount)
        }
        val recommendations = remember(req.record, actionCtx) {
            OmniaContextualAdvisor.recommend(req.record, actionCtx)
        }
        val definitions = remember(req.record.entityType) {
            omniaViewModel.registry.actionsFor(req.record.entityType)
        }
        val resolved = remember(definitions, req.record, actionCtx, recommendations) {
            OmniaActionPolicyEvaluator.resolveAll(definitions, req.record, actionCtx, recommendations)
        }

        UniversalActionMenuSheet(
            record = req.record,
            annotation = actionCtx.annotation,
            resolvedActions = resolved,
            recommendations = recommendations,
            recentActionIds = omniaState.recentActionIds,
            isSwahili = isSwahili,
            isBulkSelected = req.record.compositeKey in omniaState.bulkSelection,
            onToggleBulkSelect = { omniaViewModel.toggleBulkSelect(req.record) },
            onSelectAction = { chosen ->
                val needsPrompt = chosen.requiresApproval ||
                    chosen.effectiveConfirmation != OmniaConfirmationPolicy.NONE
                if (needsPrompt && !req.localHandlers.containsKey(chosen.definition.actionId)) {
                    omniaViewModel.openConfirm(OmniaConfirmRequest(chosen, req.record, req.localHandlers))
                } else {
                    scope.launch {
                        dispatcher.execute(chosen.definition, req.record, localHandlers = req.localHandlers)
                    }
                }
            },
            onDismiss = omniaViewModel::dismissMenu
        )
    }

    omniaState.activeConfirm?.let { confirmReq ->
        OmniaConfirmDialog(
            request = confirmReq,
            isSwahili = isSwahili,
            onConfirm = { reason ->
                omniaViewModel.dismissConfirm()
                scope.launch {
                    dispatcher.execute(
                        definition = confirmReq.resolved.definition,
                        record = confirmReq.record,
                        reason = reason,
                        localHandlers = confirmReq.localHandlers
                    )
                }
            },
            onDismiss = omniaViewModel::dismissConfirm
        )
    }

    omniaState.activeInspector?.let { insp ->
        val versions by remember(insp.record.compositeKey) {
            omniaViewModel.observeRecordVersions(insp.record.entityType, insp.record.entityId)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        val executions by remember(insp.record.compositeKey) {
            omniaViewModel.observeRecordExecutions(insp.record.entityType, insp.record.entityId)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        val actionCtx = remember(posState, omniaState.policies, omniaState.annotationsMap, hasInternet, hideAmounts, insp.record) {
            omniaViewModel.buildContext(posState, hasInternet, hideAmounts, insp.record)
        }
        val resolved = remember(insp.record, actionCtx) {
            OmniaActionPolicyEvaluator.resolveAll(
                omniaViewModel.registry.actionsFor(insp.record.entityType),
                insp.record,
                actionCtx
            )
        }
        OmniaRecordInspectorSheet(
            request = insp,
            annotation = actionCtx.annotation,
            versions = versions,
            executions = executions,
            resolvedActions = resolved,
            isSwahili = isSwahili,
            onAddNote = { text -> scope.launch { dispatcher.addNote(insp.record, text) } },
            onUpdateTags = { tags -> scope.launch { dispatcher.updateTags(insp.record, tags) } },
            onRestoreVersion = { v -> scope.launch { dispatcher.restoreVersion(v) } },
            onDismiss = omniaViewModel::dismissInspector
        )
    }

    omniaState.activeQuickEdit?.let { rec ->
        OmniaQuickEditDialog(
            record = rec,
            currency = currency,
            isSwahili = isSwahili,
            onSave = { fields, reason -> scope.launch { dispatcher.saveQuickEdit(rec, fields, reason) } },
            onDismiss = omniaViewModel::dismissQuickEdit
        )
    }

    omniaState.activeStockAdjust?.let { rec ->
        OmniaStockAdjustDialog(
            record = rec,
            isSwahili = isSwahili,
            onSubmit = { type, delta, reason -> dispatcher.submitStockAdjust(rec, type, delta, reason) },
            onDismiss = omniaViewModel::dismissStockAdjust
        )
    }

    omniaState.activeTransfer?.let { rec ->
        OmniaTransferDialog(
            record = rec,
            branches = posState.branches,
            isSwahili = isSwahili,
            onSubmit = { targetId, qty, reason -> dispatcher.submitTransfer(rec, targetId, qty, reason) },
            onDismiss = omniaViewModel::dismissTransfer
        )
    }

    omniaState.activeDebtPayment?.let { rec ->
        OmniaDebtPaymentDialog(
            record = rec,
            currency = currency,
            isSwahili = isSwahili,
            onSubmit = { minor -> dispatcher.submitDebtPayment(rec, minor) },
            onDismiss = omniaViewModel::dismissDebtPayment
        )
    }

    omniaState.activeQrRecord?.let { rec ->
        OmniaQrPreviewDialog(
            record = rec,
            isSwahili = isSwahili,
            onCopy = { text ->
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Universal POS QR", text))
            },
            onDismiss = omniaViewModel::dismissQr
        )
    }

    omniaState.activeNoteTag?.let { req ->
        val existingTags = omniaState.annotationsMap[req.record.compositeKey]?.tags.orEmpty()
        OmniaNoteAndTagDialog(
            request = req,
            existingTags = existingTags,
            isSwahili = isSwahili,
            onSaveNote = { text -> scope.launch { dispatcher.addNote(req.record, text) } },
            onSaveTags = { tags -> scope.launch { dispatcher.updateTags(req.record, tags) } },
            onDismiss = omniaViewModel::dismissNoteTag
        )
    }

    omniaState.activeBulkPreview?.let { preview ->
        OmniaBulkPreviewDialog(
            preview = preview,
            isSwahili = isSwahili,
            isExecuting = omniaState.isExecuting,
            onExecute = { reason ->
                omniaViewModel.dismissBulkPreview()
                scope.launch {
                    val summary = dispatcher.executeBulk(preview, reason)
                    omniaViewModel.setBulkSummary(summary)
                }
            },
            onDismiss = omniaViewModel::dismissBulkPreview
        )
    }

    omniaState.lastBulkSummary?.let { summary ->
        OmniaBulkSummaryDialog(
            summary = summary,
            isSwahili = isSwahili,
            onDismiss = { omniaViewModel.setBulkSummary(null) }
        )
    }
}

package space.altavox.ui.omnia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import space.altavox.data.local.OmniaApprovalRequestEntity
import space.altavox.domain.omnia.OmniaActionPolicyEvaluator
import space.altavox.domain.omnia.OmniaActionState
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.theme.LocalPosColors

@Composable
fun OmniaActionCenterScreen(
    posState: PosUiState,
    posViewModel: PosViewModel,
    omniaViewModel: OmniaViewModel,
    dispatcher: OmniaActionDispatcher,
    hasInternet: Boolean,
    hideAmounts: Boolean
) {
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val omniaState by omniaViewModel.uiState.collectAsStateWithLifecycle()
    val isSw = posState.language == "sw"
    val baseCtx = remember(posState, omniaState.policies, hasInternet, hideAmounts) {
        omniaViewModel.buildContext(posState, hasInternet, hideAmounts)
    }
    val canManagePolicies = remember(baseCtx) { OmniaActionPolicyEvaluator.canManagePolicies(baseCtx) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var reviewingApproval by remember { mutableStateOf<Pair<OmniaApprovalRequestEntity, Boolean>?>(null) }

    val tabs = if (isSw) {
        listOf(
            "Muhtasari",
            "Foleni (${omniaState.executions.size})",
            "Idhini (${omniaState.pendingApprovalCount})",
            "Urejeshaji",
            "Uhamisho (${posState.stockTransfers.size})",
            "Zilizohifadhiwa",
            "Ukaguzi",
            "Sera"
        )
    } else {
        listOf(
            "Overview",
            "Activity (${omniaState.executions.size})",
            "Approvals (${omniaState.pendingApprovalCount})",
            "Recovery",
            "Transfers (${posState.stockTransfers.size})",
            "Saved & Flagged",
            "Audit",
            "Policies"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("omnia_action_center_screen")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isSw) "Kituo cha Vitendo (Omnia)" else "Omnia Action Center",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isSw) {
                        "Foleni ya vitendo, idhini, urejeshaji na ukaguzi wa ndani"
                    } else {
                        "Execution queue, approvals, recovery, transfers, and local audit log"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
            }
            if (omniaState.pendingApprovalCount > 0) {
                Surface(shape = RoundedCornerShape(10.dp), color = posColors.warningContainer) {
                    Text(
                        text = "${omniaState.pendingApprovalCount} pending",
                        style = MaterialTheme.typography.labelMedium,
                        color = posColors.warning,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("omnia_center_tab_$idx")
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (selectedTab) {
            0 -> OmniaOverviewTab(
                posState = posState,
                omniaState = omniaState,
                isSw = isSw,
                onSyncNow = posViewModel::syncOfflineQueueNow,
                onVerifyChain = omniaViewModel::verifyHashChain,
                onExportAudit = { scope.launch { dispatcher.exportAuditCsv() } },
                onJumpTab = { selectedTab = it }
            )
            1 -> OmniaActivityTab(
                executions = omniaState.executions,
                isSw = isSw,
                onRetry = { ex -> scope.launch { dispatcher.retryExecution(ex) } },
                onUndo = { ex -> scope.launch { dispatcher.undoExecution(ex) } }
            )
            2 -> OmniaApprovalsTab(
                approvals = omniaState.approvals,
                currentUid = baseCtx.actorUid,
                isSw = isSw,
                onDecisionClick = { req, approve -> reviewingApproval = req to approve }
            )
            3 -> OmniaRecoveryTab(
                posState = posState,
                recentVersions = omniaState.recentVersions,
                isSw = isSw,
                onRestoreProduct = posViewModel::restoreProduct,
                onRetryOfflineSale = { posViewModel.requeueOfflineSale(it); posViewModel.syncOfflineQueueNow() },
                onRetryOfflineExpense = { posViewModel.retryOfflineExpense(it); posViewModel.syncOfflineQueueNow() },
                onRestoreVersion = { v -> scope.launch { dispatcher.restoreVersion(v) } }
            )
            4 -> OmniaTransfersTab(
                transfers = posState.stockTransfers,
                isSw = isSw,
                onApprove = { posViewModel.approveStockTransferRequest(it) },
                onDispatch = { posViewModel.dispatchStockTransfer(it) },
                onReceive = { posViewModel.receiveStockTransfer(it) }
            )
            5 -> OmniaSavedAnnotationsTab(
                annotations = omniaState.annotationEntities,
                isSw = isSw,
                onInspect = { entity ->
                    val type = OmniaEntityType.entries.firstOrNull { it.name == entity.entityType }
                    if (type != null) {
                        omniaViewModel.openInspector(
                            OmniaRecordRef(type, entity.entityId, entity.entityTitle.ifBlank { entity.entityId })
                        )
                    }
                }
            )
            6 -> OmniaAuditTab(
                omniaState = omniaState,
                isSw = isSw,
                onVerifyChain = omniaViewModel::verifyHashChain,
                onExportAudit = { scope.launch { dispatcher.exportAuditCsv() } }
            )
            7 -> OmniaPoliciesTab(
                definitions = omniaViewModel.registry.allActions(),
                policies = omniaState.policies,
                canManage = canManagePolicies,
                isSw = isSw,
                onSavePolicy = { cfg -> omniaViewModel.savePolicy(cfg, baseCtx.actorUid) },
                onResetAll = omniaViewModel::resetPolicies
            )
        }
    }

    reviewingApproval?.let { (req, approve) ->
        var comment by remember(req.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewingApproval = null },
            title = {
                Text(
                    if (approve) {
                        if (isSw) "Idhinisha Ombi" else "Approve Request"
                    } else {
                        if (isSw) "Kataa Ombi" else "Reject Request"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${req.actionLabel} • ${req.entityTitle}", fontWeight = FontWeight.SemiBold)
                    Text("Requested by ${req.requesterName}: ${req.requestReason}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(if (isSw) "Maoni ya ukaguzi" else "Review comment") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        reviewingApproval = null
                        scope.launch {
                            val policy = omniaState.policies[req.actionId]
                            val result = omniaViewModel.repository.decideApproval(
                                approvalId = req.id,
                                approve = approve,
                                reviewerContext = baseCtx,
                                comment = comment,
                                allowSelfApproval = policy?.allowSelfApproval == true
                            )
                            result.onSuccess {
                                if (approve) {
                                    val def = omniaViewModel.registry.findById(req.actionId)
                                    val type = OmniaEntityType.entries.firstOrNull { it.name == req.entityType }
                                    if (def != null && type != null) {
                                        dispatcher.execute(
                                            definition = def,
                                            record = OmniaRecordRef(type, req.entityId, req.entityTitle),
                                            reason = "Approved by ${baseCtx.actorName}: $comment",
                                            bypassApproval = true
                                        )
                                    }
                                    omniaViewModel.repository.completeExecution(
                                        businessId = req.businessId,
                                        executionId = req.executionId,
                                        state = OmniaActionState.COMPLETED,
                                        resultMessage = "Approved by ${baseCtx.actorName}"
                                    )
                                } else {
                                    omniaViewModel.repository.completeExecution(
                                        businessId = req.businessId,
                                        executionId = req.executionId,
                                        state = OmniaActionState.CANCELLED,
                                        resultMessage = "Rejected by ${baseCtx.actorName}: $comment"
                                    )
                                    posViewModel.notify("Approval request rejected.")
                                }
                            }.onFailure { err ->
                                posViewModel.notify(err.message ?: "Approval decision failed")
                            }
                        }
                    }
                ) {
                    Text(if (approve) (if (isSw) "Idhinisha" else "Approve") else (if (isSw) "Kataa" else "Reject"))
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewingApproval = null }) {
                    Text(if (isSw) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

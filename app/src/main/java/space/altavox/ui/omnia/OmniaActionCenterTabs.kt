package space.altavox.ui.omnia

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import space.altavox.data.local.OmniaActionExecutionEntity
import space.altavox.data.local.OmniaApprovalRequestEntity
import space.altavox.data.local.OmniaRecordAnnotationEntity
import space.altavox.data.local.OmniaRecordVersionEntity
import space.altavox.data.omnia.OmniaRepository
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import space.altavox.domain.omnia.OmniaActionDefinition
import space.altavox.domain.omnia.OmniaActionPolicyConfig
import space.altavox.domain.omnia.OmniaActionState
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun OmniaOverviewTab(
    posState: PosUiState,
    omniaState: OmniaUiState,
    isSw: Boolean,
    onSyncNow: () -> Unit,
    onVerifyChain: () -> Unit,
    onExportAudit: () -> Unit,
    onJumpTab: (Int) -> Unit
) {
    val posColors = LocalPosColors.current
    val archivedCount = remember(posState.products) { posState.products.count { !it.isActive } }
    val pendingOffline = posState.offlineQueue.count { it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED" } +
        posState.offlineExpenses.count { it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED" }
    val lockedOrFlagged = omniaState.annotationEntities.count { it.isLocked || it.isFlagged }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OmniaKpiCard(
                    label = if (isSw) "Vitendo" else "Logged Actions",
                    value = omniaState.executions.size.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = { onJumpTab(1) }
                )
                OmniaKpiCard(
                    label = if (isSw) "Idhini" else "Pending Approvals",
                    value = omniaState.pendingApprovalCount.toString(),
                    modifier = Modifier.weight(1f),
                    highlight = omniaState.pendingApprovalCount > 0,
                    onClick = { onJumpTab(2) }
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OmniaKpiCard(
                    label = if (isSw) "Zilizoshindikana" else "Failed / Retry",
                    value = omniaState.failedExecutionCount.toString(),
                    modifier = Modifier.weight(1f),
                    highlight = omniaState.failedExecutionCount > 0,
                    onClick = { onJumpTab(1) }
                )
                OmniaKpiCard(
                    label = if (isSw) "Urejeshaji / Sync" else "Archived / Offline",
                    value = "$archivedCount / $pendingOffline",
                    modifier = Modifier.weight(1f),
                    onClick = { onJumpTab(3) }
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OmniaKpiCard(
                    label = if (isSw) "Zilizofungwa / Alama" else "Locked / Flagged",
                    value = lockedOrFlagged.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = { onJumpTab(5) }
                )
                OmniaKpiCard(
                    label = if (isSw) "Uhamisho Hai" else "Active Transfers",
                    value = posState.stockTransfers.count { it.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES }.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = { onJumpTab(4) }
                )
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isSw) "Vitendo vya Haraka" else "Quick Operations", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSyncNow, modifier = Modifier.testTag("omnia_overview_sync")) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Sawazisha Sasa" else "Sync Now")
                        }
                        OutlinedButton(onClick = onVerifyChain, modifier = Modifier.testTag("omnia_overview_verify")) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Hakiki Ukaguzi" else "Verify Audit")
                        }
                        OutlinedButton(onClick = onExportAudit, modifier = Modifier.testTag("omnia_overview_export")) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Hamisha CSV" else "Export CSV")
                        }
                    }
                    omniaState.hashVerification?.let { res ->
                        Text(
                            text = res.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (res.isValid) posColors.success else posColors.danger
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OmniaKpiCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    onClick: () -> Unit
) {
    val posColors = LocalPosColors.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) posColors.warningContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (highlight) posColors.warning.copy(alpha = 0.4f) else posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun OmniaActivityTab(
    executions: List<OmniaActionExecutionEntity>,
    isSw: Boolean,
    onRetry: (OmniaActionExecutionEntity) -> Unit,
    onUndo: (OmniaActionExecutionEntity) -> Unit
) {
    val posColors = LocalPosColors.current
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale.US) }
    var filter by remember { mutableStateOf("ALL") }
    var query by remember { mutableStateOf("") }
    val filtered = remember(executions, filter, query) {
        val needle = query.trim().lowercase()
        executions.filter { ex ->
            val matchState = when (filter) {
                "PENDING" -> OmniaActionState.entries.firstOrNull { it.name == ex.state }?.isPending == true
                "FAILED" -> ex.state == OmniaActionState.FAILED.name || ex.state == OmniaActionState.REQUIRES_RETRY.name
                "COMPLETED" -> ex.state == OmniaActionState.COMPLETED.name
                "REVERSED" -> ex.state == OmniaActionState.REVERSED.name
                else -> true
            }
            val matchQ = needle.isEmpty() ||
                ex.actionId.lowercase().contains(needle) ||
                ex.entityTitle.lowercase().contains(needle) ||
                ex.actorName.lowercase().contains(needle)
            matchState && matchQ
        }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (isSw) "Tafuta kitendo au rekodi..." else "Filter actions or records...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL", "PENDING", "FAILED", "COMPLETED", "REVERSED").forEach { key ->
                FilterChip(selected = filter == key, onClick = { filter = key }, label = { Text(key) })
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filtered.isEmpty()) {
                item {
                    Text(if (isSw) "Hakuna vitendo vilivyorekodiwa." else "No actions recorded yet.", color = posColors.mutedText)
                }
            }
            items(filtered, key = { it.id }) { ex ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(ex.entityTitle.ifBlank { ex.entityId }, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(ex.state, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily)
                        }
                        Text("${ex.actionId} • ${ex.entityType} • ${ex.riskLevel}", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                        Text("${ex.actorName} • ${fmt.format(Date(ex.createdEpochMs))}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        if (ex.resultMessage.isNotBlank()) Text(ex.resultMessage, style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (ex.state == OmniaActionState.FAILED.name || ex.state == OmniaActionState.REQUIRES_RETRY.name) {
                                OutlinedButton(onClick = { onRetry(ex) }) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(if (isSw) " Jaribu Tena" else " Retry")
                                }
                            }
                            if (ex.reversible && ex.state == OmniaActionState.COMPLETED.name) {
                                OutlinedButton(onClick = { onUndo(ex) }) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text(if (isSw) " Tendua" else " Undo")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OmniaApprovalsTab(
    approvals: List<OmniaApprovalRequestEntity>,
    currentUid: String,
    isSw: Boolean,
    onDecisionClick: (OmniaApprovalRequestEntity, Boolean) -> Unit
) {
    val posColors = LocalPosColors.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                if (isSw) {
                    "Kumbuka: Maombi ya idhini yanahifadhiwa kwenye kifaa hiki. Mwombaji hawezi kujidhinishia (maker-checker)."
                } else {
                    "Note: Approval requests are stored locally on this device. Requesters cannot self-approve restricted actions (maker-checker)."
                },
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
        }
        if (approvals.isEmpty()) {
            item { Text(if (isSw) "Hakuna maombi ya idhini." else "No approval requests yet.", color = posColors.mutedText) }
        }
        items(approvals, key = { it.id }) { req ->
            val isPending = req.status == OmniaRepository.APPROVAL_PENDING
            val isSelf = req.requesterUid.isNotBlank() && req.requesterUid == currentUid
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${req.actionLabel}: ${req.entityTitle}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(req.status, style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily)
                    }
                    Text("By ${req.requesterName} • ${req.requestReason}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    if (isPending) {
                        if (isSelf) {
                            Text(
                                if (isSw) "Unasubiri msimamizi mwingine aidhinishe." else "Awaiting a different authorized reviewer.",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.warning
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onDecisionClick(req, true) }, enabled = !isSelf) {
                                Text(if (isSw) "Idhinisha" else "Approve")
                            }
                            OutlinedButton(onClick = { onDecisionClick(req, false) }) {
                                Text(if (isSw) "Kataa" else "Reject")
                            }
                        }
                    } else if (req.reviewerName.isNotBlank()) {
                        Text("${req.status} by ${req.reviewerName}${req.reviewComment.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                }
            }
        }
    }
}

@Composable
internal fun OmniaRecoveryTab(
    posState: PosUiState,
    recentVersions: List<OmniaRecordVersionEntity>,
    isSw: Boolean,
    onRestoreProduct: (Product) -> Unit,
    onRetryOfflineSale: (String) -> Unit,
    onRetryOfflineExpense: (String) -> Unit,
    onRestoreVersion: (OmniaRecordVersionEntity) -> Unit
) {
    val posColors = LocalPosColors.current
    val archived = remember(posState.products) { posState.products.filterNot { it.isActive } }
    val pendingSales = posState.offlineQueue.filter { it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED" }
    val pendingExpenses = posState.offlineExpenses.filter { it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED" }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(if (isSw) "BIDHAA ZILIZOHIFADHIWA (${archived.size})" else "ARCHIVED PRODUCTS (${archived.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = posColors.mutedText)
        }
        items(archived, key = { "arch_${it.id}" }) { prod ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(prod.name, fontWeight = FontWeight.SemiBold)
                        Text("SKU: ${prod.sku} • ${prod.category}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    OutlinedButton(onClick = { onRestoreProduct(prod) }) {
                        Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(if (isSw) " Rejesha" else " Restore")
                    }
                }
            }
        }
        item {
            Text(if (isSw) "FOLENI YA NJE YA MTANDAO (${pendingSales.size + pendingExpenses.size})" else "PENDING OFFLINE QUEUE (${pendingSales.size + pendingExpenses.size})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = posColors.mutedText, modifier = Modifier.padding(top = 8.dp))
        }
        items(pendingSales, key = { "os_${it.localId}" }) { sale ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${sale.receiptNumber} (${sale.syncStatus})", fontWeight = FontWeight.SemiBold)
                        if (sale.lastError.isNotBlank()) Text(sale.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                    }
                    OutlinedButton(onClick = { onRetryOfflineSale(sale.localId) }) {
                        Text(if (isSw) "Jaribu" else "Retry")
                    }
                }
            }
        }
        items(pendingExpenses, key = { "oe_${it.localId}" }) { exp ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${exp.title} (${exp.syncStatus})", fontWeight = FontWeight.SemiBold)
                        if (exp.lastError.isNotBlank()) Text(exp.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                    }
                    OutlinedButton(onClick = { onRetryOfflineExpense(exp.localId) }) {
                        Text(if (isSw) "Jaribu" else "Retry")
                    }
                }
            }
        }
        if (recentVersions.isNotEmpty()) {
            item {
                Text(if (isSw) "MATOLEO YA HIVI KARIBUNI" else "RECENT RECORD SNAPSHOTS", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = posColors.mutedText, modifier = Modifier.padding(top = 8.dp))
            }
            items(recentVersions.take(25), key = { it.id }) { v ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${v.entityType} • v${v.versionNumber}", fontWeight = FontWeight.SemiBold)
                            Text(v.diffSummary.ifBlank { v.reason }, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                        OutlinedButton(onClick = { onRestoreVersion(v) }) {
                            Text(if (isSw) "Rejesha" else "Restore")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OmniaTransfersTab(
    transfers: List<StockTransferRequest>,
    isSw: Boolean,
    onApprove: (StockTransferRequest) -> Unit,
    onDispatch: (StockTransferRequest) -> Unit,
    onReceive: (StockTransferRequest) -> Unit
) {
    val posColors = LocalPosColors.current
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (transfers.isEmpty()) {
            item { Text(if (isSw) "Hakuna uhamisho wa stoo." else "No stock transfers found.", color = posColors.mutedText) }
        }
        items(transfers, key = { it.id }) { tr ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${tr.transferNumber} • ${tr.status}", fontWeight = FontWeight.SemiBold)
                        Text("${tr.sourceBranchName} → ${tr.targetBranchName} (${tr.totalRequestedQty})", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                    when (tr.status) {
                        StockTransferStatus.REQUESTED -> OutlinedButton(onClick = { onApprove(tr) }) { Text("Approve") }
                        StockTransferStatus.APPROVED -> OutlinedButton(onClick = { onDispatch(tr) }) { Text("Dispatch") }
                        StockTransferStatus.IN_TRANSIT -> OutlinedButton(onClick = { onReceive(tr) }) { Text("Receive") }
                    }
                    UniversalActionMenuButton(record = tr.toOmniaRef())
                }
            }
        }
    }
}

@Composable
internal fun OmniaSavedAnnotationsTab(
    annotations: List<OmniaRecordAnnotationEntity>,
    isSw: Boolean,
    onInspect: (OmniaRecordAnnotationEntity) -> Unit
) {
    val posColors = LocalPosColors.current
    val relevant = remember(annotations) {
        annotations.filter { it.isPinned || it.isFavorite || it.isFlagged || it.isLocked || it.tagsJson != "[]" || it.notesJson != "[]" }
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (relevant.isEmpty()) {
            item { Text(if (isSw) "Hakuna rekodi zilizobandikwa au kuwekewa alama." else "No pinned, favorite, flagged, or locked records yet.", color = posColors.mutedText) }
        }
        items(relevant, key = { "${it.entityType}:${it.entityId}" }) { ann ->
            val labels = buildList {
                if (ann.isPinned) add("Pinned")
                if (ann.isFavorite) add("Favorite")
                if (ann.isLocked) add("Locked")
                if (ann.isFlagged) add("Flagged")
            }.joinToString(" • ")
            Surface(
                onClick = { onInspect(ann) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(ann.entityTitle.ifBlank { ann.entityId }, fontWeight = FontWeight.SemiBold)
                    Text("${ann.entityType}${if (labels.isNotBlank()) " • $labels" else ""}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
            }
        }
    }
}

@Composable
internal fun OmniaAuditTab(
    omniaState: OmniaUiState,
    isSw: Boolean,
    onVerifyChain: () -> Unit,
    onExportAudit: () -> Unit
) {
    val posColors = LocalPosColors.current
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (isSw) {
                    "Kumbukumbu hii inatumia mnyororo wa SHA-256 kuonyesha mabadiliko yasiyo halali kwenye kifaa hiki (tamper-evident). Kwa uhifadhi usioharibika kabisa, sawazisha na seva."
                } else {
                    "This log uses a SHA-256 hash chain for local tamper-evidence on this device. It is not a remote tamper-proof store unless exported or archived externally."
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onVerifyChain, enabled = !omniaState.isVerifyingChain, modifier = Modifier.testTag("omnia_audit_verify")) {
                if (omniaState.isVerifyingChain) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Hakiki Mnyororo" else "Verify Hash Chain")
            }
            OutlinedButton(onClick = onExportAudit, modifier = Modifier.testTag("omnia_audit_export")) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Hamisha CSV" else "Export CSV")
            }
        }
        omniaState.hashVerification?.let { res ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (res.isValid) posColors.successContainer else posColors.dangerContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        if (res.isValid) "CHAIN VERIFIED" else "INTEGRITY ISSUE DETECTED",
                        fontWeight = FontWeight.Bold,
                        color = if (res.isValid) posColors.success else posColors.danger
                    )
                    Text(res.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
internal fun OmniaPoliciesTab(
    definitions: List<OmniaActionDefinition>,
    policies: Map<String, OmniaActionPolicyConfig>,
    canManage: Boolean,
    isSw: Boolean,
    onSavePolicy: (OmniaActionPolicyConfig) -> Unit,
    onResetAll: () -> Unit
) {
    val posColors = LocalPosColors.current
    val configurable = remember(definitions) { definitions.filter { it.isMutating || !it.isProtectedInvariant } }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Surface(shape = RoundedCornerShape(12.dp), color = posColors.warningContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = posColors.warning)
                    Text(
                        text = if (isSw) {
                            "Kanuni kuu za usalama (kutokuhariri mauzo yaliyokamilika, ruhusa za RBAC, na ukaguzi) haziwezi kudhoofishwa na sera hizi."
                        } else {
                            "Core security invariants (immutable finalized sales/payments, RBAC checks, and inspect/history access) cannot be weakened by these policies."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.warning
                    )
                }
            }
        }
        if (canManage && policies.isNotEmpty()) {
            item {
                OutlinedButton(onClick = onResetAll, modifier = Modifier.testTag("omnia_policies_reset")) {
                    Text(if (isSw) "Rejesha Sera za Awali" else "Reset All Policies to Defaults")
                }
            }
        }
        items(configurable, key = { it.actionId }) { def ->
            val current = policies[def.actionId] ?: OmniaActionPolicyConfig(actionId = def.actionId)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(def.label(isSw), fontWeight = FontWeight.SemiBold)
                    Text("${def.actionId} • Risk: ${def.riskLevel}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isSw) "Imewashwa" else "Enabled", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = current.enabled,
                            enabled = canManage && !def.isProtectedInvariant,
                            onCheckedChange = { onSavePolicy(current.copy(enabled = it)) }
                        )
                    }
                    if (def.isMutating) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(if (isSw) "Hitaji Idhini" else "Require Approval", style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = current.requireApproval,
                                enabled = canManage,
                                onCheckedChange = { onSavePolicy(current.copy(requireApproval = it)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

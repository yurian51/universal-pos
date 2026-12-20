package space.altavox.ui.screens.v4

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.altavox.data.local.ApprovalRequestEntity
import space.altavox.data.local.OperationalExceptionEntity
import space.altavox.domain.enterprise.v4.ApprovalDecision
import space.altavox.domain.enterprise.v4.ApprovalStatus
import space.altavox.domain.enterprise.v4.ExceptionStatus
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.BusinessMember
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun ExceptionsV4Tab(
    exceptions: List<OperationalExceptionEntity>,
    isSw: Boolean,
    canManage: Boolean,
    onLogException: (module: String, severity: String, title: String, rootCause: String, retryEligible: Boolean) -> Unit,
    onTransition: (id: String, target: ExceptionStatus, note: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var showCreate by remember { mutableStateOf(false) }
    var resolveTarget by remember { mutableStateOf<Pair<OperationalExceptionEntity, ExceptionStatus>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4StatCard(if (isSw) "Wazi" else "Open", "${exceptions.count { it.status == "OPEN" || it.status == "ACKNOWLEDGED" }}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Hatari Kubwa" else "Critical", "${exceptions.count { it.severity == "CRITICAL" && it.status != "RESOLVED" && it.status != "IGNORED" }}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Zimetatuliwa" else "Resolved", "${exceptions.count { it.status == "RESOLVED" }}", Modifier.weight(1f))
            }
        }
        if (canManage) {
            item {
                Button(
                    onClick = { showCreate = true },
                    modifier = Modifier.fillMaxWidth().testTag("v4_log_exception_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Sajili Hitilafu (Exception)" else "Log Operational Exception")
                }
            }
        }

        if (exceptions.isEmpty()) {
            item {
                V4EmptyCard(
                    title = if (isSw) "Hakuna hitilafu zilizosajiliwa" else "No operational exceptions",
                    subtitle = if (isSw) {
                        "Fuatilia hitilafu za sync, malipo, stoo, au posting pamoja na chanzo na utatuzi."
                    } else {
                        "Track failed syncs, payment mismatches, posting errors, and integrity exceptions with audit resolution."
                    }
                )
            }
        } else {
            items(exceptions, key = { it.id }) { ex ->
                val status = ExceptionStatus.fromStored(ex.status)
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (ex.severity == "CRITICAL" && status != ExceptionStatus.RESOLVED) {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    )
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(ex.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${ex.sourceModule} • ${ex.severity} • ${if (isSw) status.labelSw else status.labelEn} • Retries: ${ex.retryCount}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = posColors.mutedText
                        )
                        if (ex.rootCause.isNotBlank()) {
                            Text(ex.rootCause, style = MaterialTheme.typography.bodySmall)
                        }
                        if (ex.resolutionNote.isNotBlank()) {
                            Text("Resolution: ${ex.resolutionNote}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        if (canManage && status != ExceptionStatus.RESOLVED && status != ExceptionStatus.IGNORED) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (status == ExceptionStatus.OPEN) {
                                    OutlinedButton(onClick = { onTransition(ex.id, ExceptionStatus.ACKNOWLEDGED, "Acknowledged") }) {
                                        Text(if (isSw) "Tambua" else "Acknowledge")
                                    }
                                }
                                if (ex.retryEligible) {
                                    OutlinedButton(onClick = { onTransition(ex.id, ExceptionStatus.RETRYING, "Retry queued") }) {
                                        Text(if (isSw) "Jaribu Tena" else "Retry")
                                    }
                                }
                                Button(onClick = { resolveTarget = ex to ExceptionStatus.RESOLVED }) {
                                    Text(if (isSw) "Tatua" else "Resolve")
                                }
                                TextButton(onClick = { resolveTarget = ex to ExceptionStatus.IGNORED }) {
                                    Text(if (isSw) "Puuza" else "Ignore")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        var module by remember { mutableStateOf("SYNC") }
        var severity by remember { mutableStateOf("HIGH") }
        var title by remember { mutableStateOf("") }
        var rootCause by remember { mutableStateOf("") }
        var retryEligible by remember { mutableStateOf(true) }

        Dialog(onDismissRequest = { showCreate = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Sajili Hitilafu Mpya" else "Log Operational Exception", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("SYNC", "SALES", "INVENTORY", "PAYMENT", "FINANCE", "INTEGRITY").forEach { m ->
                            FilterChip(selected = module == m, onClick = { module = m }, label = { Text(m) })
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LOW", "MEDIUM", "HIGH", "CRITICAL").forEach { s ->
                            FilterChip(selected = severity == s, onClick = { severity = s }, label = { Text(s) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = rootCause, onValueChange = { rootCause = it }, label = { Text("Root Cause / Details") }, modifier = Modifier.fillMaxWidth())
                    FilterChip(selected = retryEligible, onClick = { retryEligible = !retryEligible }, label = { Text("Retry Eligible") })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showCreate = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onLogException(module, severity, title, rootCause, retryEligible)
                            showCreate = false
                        }) { Text(if (isSw) "Hifadhi" else "Save") }
                    }
                }
            }
        }
    }

    resolveTarget?.let { (ex, target) ->
        var note by remember(ex.id) { mutableStateOf("") }
        Dialog(onDismissRequest = { resolveTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${target.labelEn}: ${ex.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Mandatory Resolution Note") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { resolveTarget = null }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onTransition(ex.id, target, note)
                            resolveTarget = null
                        }) { Text(if (isSw) "Thibitisha" else "Confirm") }
                    }
                }
            }
        }
    }
}

@Composable
fun ApprovalsV4Tab(
    requests: List<ApprovalRequestEntity>,
    members: List<BusinessMember>,
    actorUid: String,
    currency: String,
    isSw: Boolean,
    canApprove: Boolean,
    onSubmitRequest: (type: String, title: String, desc: String, amountMinor: Long) -> Unit,
    onDecision: (requestId: String, decision: ApprovalDecision, reason: String, delegateUid: String, delegateName: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var showNew by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<Pair<ApprovalRequestEntity, ApprovalDecision>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4StatCard(if (isSw) "Zinasubiri" else "Pending", "${requests.count { it.status == "PENDING" }}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Zimeidhinishwa" else "Approved", "${requests.count { it.status == "APPROVED" }}", Modifier.weight(1f))
                V4StatCard(if (isSw) "Zimekataliwa" else "Rejected", "${requests.count { it.status == "REJECTED" }}", Modifier.weight(1f))
            }
        }
        item {
            Button(
                onClick = { showNew = true },
                modifier = Modifier.fillMaxWidth().testTag("v4_submit_approval_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Omba Idhini Mpya" else "Submit Approval Request")
            }
        }

        if (requests.isEmpty()) {
            item {
                V4EmptyCard(
                    title = if (isSw) "Hakuna maombi ya idhini" else "Approval queue is clear",
                    subtitle = if (isSw) {
                        "Kanuni ya Four-Eyes inazuia muombaji kuidhinisha ombi lake mwenyewe."
                    } else {
                        "Four-eyes separation of duties blocks any requester from approving their own request."
                    }
                )
            }
        } else {
            items(requests, key = { it.id }) { req ->
                val status = ApprovalStatus.fromStored(req.status)
                val isSelf = req.requestedByUid == actorUid
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(req.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${req.requestType} • L${req.currentLevel}/${req.requiredLevels} • ${MoneyFormatter.format(req.amountMinor, currency)} • ${if (isSw) status.labelSw else status.labelEn}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = posColors.mutedText
                        )
                        Text("Requested by: ${req.requestedByName}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        if (req.assignedApproverName.isNotBlank()) {
                            Text("Delegated to: ${req.assignedApproverName}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (req.decisionReason.isNotBlank()) {
                            Text("Decision: ${req.decisionByName} — ${req.decisionReason}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        if (canApprove && status == ApprovalStatus.PENDING) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onDecision(req.id, ApprovalDecision.APPROVE, "Approved", "", "") },
                                    enabled = !isSelf,
                                    modifier = Modifier.testTag("v4_approve_${req.id}")
                                ) {
                                    Text(if (isSelf) (if (isSw) "Four-Eyes" else "Self-Blocked") else (if (isSw) "Idhinisha" else "Approve"))
                                }
                                OutlinedButton(onClick = { actionTarget = req to ApprovalDecision.REJECT }) {
                                    Text(if (isSw) "Kataa" else "Reject")
                                }
                                if (members.any { it.userId != actorUid && it.userId != req.requestedByUid }) {
                                    TextButton(onClick = { actionTarget = req to ApprovalDecision.DELEGATE }) {
                                        Text(if (isSw) "Kasimu" else "Delegate")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNew) {
        var reqType by remember { mutableStateOf("DISCOUNT_OVERRIDE") }
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("0") }

        Dialog(onDismissRequest = { showNew = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Ombi Jipya la Idhini" else "Submit Approval Request", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("DISCOUNT_OVERRIDE", "EXPENSE_APPROVAL", "PERIOD_REOPEN", "BULK_PRICE", "REFUND", "STOCK_ADJUSTMENT").forEach { t ->
                            FilterChip(selected = reqType == t, onClick = { reqType = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Request Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Justification / Details") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amountText, onValueChange = { amountText = it.filter(Char::isDigit) }, label = { Text("Amount ($currency)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showNew = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onSubmitRequest(reqType, title, desc, (amountText.toLongOrNull() ?: 0L) * 100L)
                            showNew = false
                        }) { Text(if (isSw) "Tuma" else "Submit") }
                    }
                }
            }
        }
    }

    actionTarget?.let { (req, decision) ->
        val eligibleDelegates = remember(members, req.requestedByUid, actorUid) {
            members.filter { it.userId != actorUid && it.userId != req.requestedByUid }
        }
        var reason by remember(req.id) { mutableStateOf("") }
        var selectedDelegate by remember(req.id) { mutableStateOf(eligibleDelegates.firstOrNull()) }

        Dialog(onDismissRequest = { actionTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${decision.name}: ${req.title}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (decision == ApprovalDecision.DELEGATE) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            eligibleDelegates.forEach { m ->
                                FilterChip(
                                    selected = selectedDelegate?.userId == m.userId,
                                    onClick = { selectedDelegate = m },
                                    label = { Text(m.displayName.ifBlank { m.role }) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason / Note") }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { actionTarget = null }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onDecision(
                                req.id, decision, reason,
                                selectedDelegate?.userId.orEmpty(),
                                selectedDelegate?.displayName.orEmpty()
                            )
                            actionTarget = null
                        }) { Text(if (isSw) "Thibitisha" else "Confirm") }
                    }
                }
            }
        }
    }
}

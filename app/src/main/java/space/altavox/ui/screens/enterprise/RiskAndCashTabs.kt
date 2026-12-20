package space.altavox.ui.screens.enterprise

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.data.local.CashDenominationCountEntity
import space.altavox.data.local.RiskCaseEntity
import space.altavox.domain.enterprise.CashDenominationEngine
import space.altavox.domain.enterprise.RiskCaseEngine
import space.altavox.domain.enterprise.RiskCaseStatus
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun RiskCasesTab(
    cases: List<RiskCaseEntity>,
    isSw: Boolean,
    canManage: Boolean,
    onOpenCase: (title: String, category: String, severity: String, evidence: String, action: String) -> Unit,
    onTransitionCase: (caseId: String, nextStatus: RiskCaseStatus, reviewerName: String, note: String) -> Unit
) {
    val posColors = LocalPosColors.current
    val openCount = remember(cases) { cases.count { !RiskCaseStatus.fromStored(it.status).isTerminal } }
    var showOpenDialog by remember { mutableStateOf(false) }
    var reviewTarget by remember { mutableStateOf<Pair<RiskCaseEntity, RiskCaseStatus>?>(null) }

    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EnterpriseStatCard(label = if (isSw) "Kesi Wazi" else "Open Cases", value = "$openCount", modifier = Modifier.weight(1f))
            EnterpriseStatCard(label = if (isSw) "Jumla ya Kesi" else "Total Cases", value = "${cases.size}", modifier = Modifier.weight(1f))
        }
        Text(
            if (isSw) "Tahadhari hazihukumu wafanyakazi wala kuzuia fedha bila uchunguzi na idhini ya meneja."
            else "Risk alerts never auto-accuse staff or freeze funds — human review and approval are required.",
            style = MaterialTheme.typography.labelSmall,
            color = posColors.mutedText
        )
        if (canManage) {
            Button(
                onClick = { showOpenDialog = true },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("risk_open_case_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (isSw) "Fungua Kesi ya Uchunguzi" else "Open Risk Investigation Case")
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cases.isEmpty()) {
                item {
                    EnterpriseEmptyCard(
                        title = if (isSw) "Hakuna kesi za uchunguzi" else "No risk investigation cases",
                        subtitle = if (isSw) "Fungua kesi kwa marejesho mengi, punguzo lisilo la kawaida, au tofauti ya stoo/fedha." else "Open a case to investigate unusual refunds, discounts, duplicate payments, or variances."
                    )
                }
            }
            items(cases, key = { it.id }) { item ->
                val status = RiskCaseStatus.fromStored(item.status)
                val nextStates = RiskCaseEngine.allowedTransitions(status)
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (item.severity == "HIGH" || item.severity == "CRITICAL") posColors.dangerContainer else posColors.warningContainer
                            ) {
                                Text(item.severity, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Text("${item.category.replace('_', ' ')} • ${if (isSw) status.labelSw else status.labelEn}", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                        if (item.evidenceSummary.isNotBlank()) {
                            Text(item.evidenceSummary, style = MaterialTheme.typography.bodySmall)
                        }
                        if (item.resolutionNote.isNotBlank()) {
                            Text("Resolution (${item.assignedReviewerName}): ${item.resolutionNote}", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                        }
                        if (canManage && nextStates.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                nextStates.take(3).forEach { target ->
                                    OutlinedButton(
                                        onClick = { reviewTarget = item to target },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(
                                            when (target) {
                                                RiskCaseStatus.INVESTIGATING -> if (isSw) "Chunguza" else "Investigate"
                                                RiskCaseStatus.ESCALATED -> if (isSw) "Peleka Juu" else "Escalate"
                                                RiskCaseStatus.RESOLVED_BENIGN -> if (isSw) "Salama" else "Benign"
                                                RiskCaseStatus.CONFIRMED_VIOLATION -> if (isSw) "Thibitisha" else "Confirm"
                                                else -> target.labelEn
                                            },
                                            style = MaterialTheme.typography.labelSmall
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

    if (showOpenDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("REFUND_SPIKE") }
        var severity by remember { mutableStateOf("MEDIUM") }
        var evidence by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showOpenDialog = false },
            title = { Text(if (isSw) "Kesi Mpya ya Uchunguzi" else "New Risk Case") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(if (isSw) "Kichwa cha Kesi" else "Case Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("LOW", "MEDIUM", "HIGH").forEach { sev ->
                            FilterChip(selected = severity == sev, onClick = { severity = sev }, label = { Text(sev, style = MaterialTheme.typography.labelSmall) }, modifier = Modifier.minimumInteractiveComponentSize())
                        }
                    }
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text(if (isSw) "Aina" else "Category") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = evidence, onValueChange = { evidence = it }, label = { Text(if (isSw) "Ushahidi / Rejea" else "Evidence / Reference") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 3,
                    onClick = {
                        onOpenCase(title, category, severity, evidence, "Assign manager reviewer and verify receipts.")
                        showOpenDialog = false
                    }
                ) { Text(if (isSw) "Fungua" else "Open Case") }
            },
            dismissButton = { TextButton(onClick = { showOpenDialog = false }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }

    reviewTarget?.let { (riskCase, nextStatus) ->
        var reviewer by remember { mutableStateOf(riskCase.assignedReviewerName) }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            title = { Text(if (isSw) "Badili Hali → ${nextStatus.labelSw}" else "Move to ${nextStatus.labelEn}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = reviewer, onValueChange = { reviewer = it }, label = { Text(if (isSw) "Mhakiki (Reviewer)" else "Assigned Reviewer") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(if (isSw) "Maelezo ya Uamuzi" else "Resolution / Review Note") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = !nextStatus.isTerminal || (reviewer.isNotBlank() && note.trim().length >= 5),
                    onClick = {
                        onTransitionCase(riskCase.id, nextStatus, reviewer, note)
                        reviewTarget = null
                    }
                ) { Text(if (isSw) "Thibitisha" else "Update") }
            },
            dismissButton = { TextButton(onClick = { reviewTarget = null }) { Text(if (isSw) "Ghairi" else "Cancel") } }
        )
    }
}

@Composable
fun CashCountsTab(
    counts: List<CashDenominationCountEntity>,
    currency: String,
    isSw: Boolean,
    canApprove: Boolean,
    onSaveCount: (drawerName: String, countType: String, map: Map<Long, Int>, expectedMinor: Long, note: String) -> Unit,
    onReviewCount: (countId: String, approve: Boolean, note: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var drawerName by remember { mutableStateOf("Main Register") }
    var countType by remember { mutableStateOf("CLOSING") }
    var expectedText by remember { mutableStateOf("0") }
    var noteText by remember { mutableStateOf("") }
    val denomInputs = remember { mutableStateMapOf<Long, String>() }

    val parsedMap = CashDenominationEngine.TZS_DENOMINATIONS.associateWith { d ->
        denomInputs[d]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    }
    val summary = CashDenominationEngine.calculate(parsedMap, expectedText.toLongOrNull() ?: 0L)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (isSw) "Hesabu ya Noti & Sarafu (TZS)" else "Cash Denomination Count (TZS)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("OPENING", "CASH_DROP", "CLOSING").forEach { t ->
                            FilterChip(
                                selected = countType == t,
                                onClick = { countType = t },
                                label = { Text(t.replace('_', ' '), style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = drawerName,
                            onValueChange = { drawerName = it },
                            label = { Text(if (isSw) "Droo" else "Drawer") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = expectedText,
                            onValueChange = { expectedText = it.filter(Char::isDigit) },
                            label = { Text(if (isSw) "Inayotarajiwa" else "Expected") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    CashDenominationEngine.TZS_DENOMINATIONS.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { denom ->
                                OutlinedTextField(
                                    value = denomInputs[denom].orEmpty(),
                                    onValueChange = { denomInputs[denom] = it.filter(Char::isDigit).take(5) },
                                    label = { Text(MoneyFormatter.format(denom, currency)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("cash_denom_$denom")
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Counted: ${MoneyFormatter.format(summary.countedTotalMinor, currency)}", fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                        Text(
                            "Var: ${MoneyFormatter.format(summary.varianceMinor, currency)}",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (summary.severity == "BALANCED") posColors.success else posColors.danger
                        )
                    }
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(if (isSw) "Maelezo" else "Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = drawerName.isNotBlank() && summary.countedTotalMinor >= 0L,
                        onClick = {
                            onSaveCount(drawerName, countType, parsedMap, expectedText.toLongOrNull() ?: 0L, noteText)
                            denomInputs.clear()
                            noteText = ""
                        },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("cash_save_count_btn")
                    ) {
                        Text(if (isSw) "Hifadhi Hesabu ya Fedha" else "Save Cash Count")
                    }
                }
            }
        }

        if (counts.isNotEmpty()) {
            item { Text(if (isSw) "Historia (${counts.size})" else "Recent Counts (${counts.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            items(counts, key = { it.id }) { row ->
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${row.drawerName} • ${row.countType.replace('_', ' ')}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                row.approvalStatus,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (row.approvalStatus == "APPROVED") posColors.success else if (row.approvalStatus == "FLAGGED") posColors.danger else posColors.warning
                            )
                        }
                        Text(
                            "Counted: ${MoneyFormatter.format(row.countedTotalMinor, row.currency)} • Expected: ${MoneyFormatter.format(row.expectedTotalMinor, row.currency)} • Var: ${MoneyFormatter.format(row.varianceMinor, row.currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily
                        )
                        if (canApprove && row.approvalStatus == "PENDING") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onReviewCount(row.id, true, "Approved by manager") }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSw) "Idhinisha" else "Approve")
                                }
                                OutlinedButton(onClick = { onReviewCount(row.id, false, "Variance flagged for review") }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Filled.Flag, contentDescription = null, tint = posColors.danger)
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isSw) "Weka Alama" else "Flag", color = posColors.danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

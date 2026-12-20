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
import androidx.compose.material.icons.filled.Lock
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
import space.altavox.data.local.FinancialPeriodEntity
import space.altavox.data.local.ReconciliationRunEntity
import space.altavox.domain.enterprise.v4.FinancialPeriodStatus
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun CloseAndReconV4Tab(
    periods: List<FinancialPeriodEntity>,
    reconciliations: List<ReconciliationRunEntity>,
    currency: String,
    isSw: Boolean,
    canManage: Boolean,
    onCreatePeriod: (periodKey: String, periodType: String, startMs: Long, endExclusiveMs: Long) -> Unit,
    onTransitionPeriod: (periodId: String, target: FinancialPeriodStatus, reason: String) -> Unit,
    onRecordRecon: (periodId: String, channel: String, expectedMinor: Long, actualMinor: Long, evidenceRef: String, note: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var showNewPeriod by remember { mutableStateOf(false) }
    var showNewRecon by remember { mutableStateOf(false) }
    var reopenTarget by remember { mutableStateOf<FinancialPeriodEntity?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V4StatCard(
                    if (isSw) "Vipindi Vilivyofungwa" else "Locked/Closed",
                    "${periods.count { FinancialPeriodStatus.fromStored(it.status).blocksPosting }}",
                    Modifier.weight(1f)
                )
                V4StatCard(
                    if (isSw) "Tofauti za Recon" else "Discrepancies",
                    "${reconciliations.count { it.status == "DISCREPANCY" }}",
                    Modifier.weight(1f)
                )
            }
        }

        if (canManage) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showNewPeriod = true },
                        modifier = Modifier.weight(1f).testTag("v4_new_period_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSw) "Kipindi Kipya" else "New Period", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { showNewRecon = true },
                        modifier = Modifier.weight(1f).testTag("v4_new_recon_button")
                    ) {
                        Text(if (isSw) "Weka Recon" else "Log Recon", maxLines = 1)
                    }
                }
            }
        }

        if (periods.isEmpty()) {
            item {
                V4EmptyCard(
                    title = if (isSw) "Hakuna vipindi vya kifedha" else "No financial periods configured",
                    subtitle = if (isSw) {
                        "Unda vipindi vya siku/mwezi/mwaka ili kufunga na kuzuia mabadiliko ya nyuma bila idhini."
                    } else {
                        "Create daily/monthly/annual periods to lock posting windows and track authorized reopens."
                    }
                )
            }
        } else {
            items(periods, key = { it.id }) { period ->
                val status = FinancialPeriodStatus.fromStored(period.status)
                Card(shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(period.periodKey, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFamily)
                                Text("${period.periodType} • ${if (isSw) status.labelSw else status.labelEn}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            if (status.blocksPosting) {
                                Icon(Icons.Filled.Lock, contentDescription = "Locked period", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (period.reopenReason.isNotBlank()) {
                            Text("Reopen reason: ${period.reopenReason}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        }
                        if (canManage) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (status == FinancialPeriodStatus.OPEN || status == FinancialPeriodStatus.REOPENED) {
                                    OutlinedButton(onClick = { onTransitionPeriod(period.id, FinancialPeriodStatus.UNDER_REVIEW, "Review started") }) {
                                        Text(if (isSw) "Kagua" else "Review")
                                    }
                                    Button(onClick = { onTransitionPeriod(period.id, FinancialPeriodStatus.CLOSED, "Closed") }) {
                                        Text(if (isSw) "Funga" else "Close")
                                    }
                                }
                                if (status == FinancialPeriodStatus.CLOSED || status == FinancialPeriodStatus.UNDER_REVIEW) {
                                    Button(onClick = { onTransitionPeriod(period.id, FinancialPeriodStatus.LOCKED, "Locked") }) {
                                        Text(if (isSw) "Funga Kabisa" else "Lock")
                                    }
                                }
                                if (status == FinancialPeriodStatus.CLOSED || status == FinancialPeriodStatus.LOCKED) {
                                    OutlinedButton(onClick = { reopenTarget = period }) {
                                        Text(if (isSw) "Fungua Tena" else "Reopen")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (reconciliations.isNotEmpty()) {
            item {
                Text(
                    if (isSw) "Kumbukumbu za Upatanisho (Recon)" else "Reconciliation Runs",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            items(reconciliations, key = { it.id }) { run ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (run.status == "DISCREPANCY") {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${run.channel} • ${run.status}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Expected: ${MoneyFormatter.format(run.expectedMinor, currency)} | Actual: ${MoneyFormatter.format(run.actualMinor, currency)} | Diff: ${MoneyFormatter.format(run.discrepancyMinor, currency)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFamily
                        )
                        if (run.evidenceRef.isNotBlank() || run.resolutionNote.isNotBlank()) {
                            Text(
                                listOfNotNull(run.evidenceRef.takeIf { it.isNotBlank() }, run.resolutionNote.takeIf { it.isNotBlank() }).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewPeriod) {
        val today = remember { LocalDate.now() }
        var key by remember { mutableStateOf("${today.year}-${today.monthValue.toString().padStart(2, '0')}") }
        var type by remember { mutableStateOf("MONTHLY") }

        Dialog(onDismissRequest = { showNewPeriod = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Unda Kipindi cha Kifedha" else "Create Financial Period", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Period Key (e.g. 2026-12)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("DAILY", "MONTHLY", "ANNUAL").forEach { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showNewPeriod = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            val start = today.withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                            val end = when (type) {
                                "DAILY" -> today.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                                "ANNUAL" -> today.plusYears(1).withDayOfYear(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                                else -> today.withDayOfMonth(1).plusMonths(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
                            }
                            onCreatePeriod(key, type, start, end)
                            showNewPeriod = false
                        }) { Text(if (isSw) "Hifadhi" else "Create") }
                    }
                }
            }
        }
    }

    if (showNewRecon) {
        var channel by remember { mutableStateOf("CASH_DRAWER") }
        var expectedText by remember { mutableStateOf("0") }
        var actualText by remember { mutableStateOf("0") }
        var evidence by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }

        Dialog(onDismissRequest = { showNewRecon = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Rekodi Upatanisho (Recon)" else "Log Reconciliation Run", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH_DRAWER", "MPESA", "BANK", "INVENTORY", "RECEIVABLES").forEach { c ->
                            FilterChip(selected = channel == c, onClick = { channel = c }, label = { Text(c) })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = expectedText, onValueChange = { expectedText = it.filter(Char::isDigit) }, label = { Text("Expected ($currency)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = actualText, onValueChange = { actualText = it.filter(Char::isDigit) }, label = { Text("Actual ($currency)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = evidence, onValueChange = { evidence = it }, label = { Text("Evidence Ref (statement/slip)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { showNewRecon = false }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            val expMinor = (expectedText.toLongOrNull() ?: 0L) * 100L
                            val actMinor = (actualText.toLongOrNull() ?: 0L) * 100L
                            onRecordRecon(periods.firstOrNull()?.id.orEmpty(), channel, expMinor, actMinor, evidence, note)
                            showNewRecon = false
                        }) { Text(if (isSw) "Hifadhi" else "Save Recon") }
                    }
                }
            }
        }
    }

    reopenTarget?.let { target ->
        var reason by remember(target.id) { mutableStateOf("") }
        Dialog(onDismissRequest = { reopenTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth(0.9f)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (isSw) "Fungua Tena: ${target.periodKey}" else "Reopen: ${target.periodKey}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (isSw) "Sababu ya ukaguzi (lazima)" else "Mandatory Audit Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { reopenTarget = null }) { Text(if (isSw) "Ghairi" else "Cancel") }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = {
                            onTransitionPeriod(target.id, FinancialPeriodStatus.REOPENED, reason)
                            reopenTarget = null
                        }) { Text(if (isSw) "Fungua Tena" else "Confirm Reopen") }
                    }
                }
            }
        }
    }
}

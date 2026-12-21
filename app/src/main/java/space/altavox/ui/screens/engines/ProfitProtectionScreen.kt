package space.altavox.ui.screens.engines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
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
import space.altavox.ui.components.PosPageHeader
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RiskAlert
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun ProfitProtectionScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate
) {
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current
    var filterStatus by remember { mutableStateOf("ALL") }
    var activeAlertForReview by remember { mutableStateOf<RiskAlert?>(null) }

    val persistedById = engineState.persistedRiskAlerts.associateBy { it.id }
    val combinedAlerts = remember(engineState.evaluatedRiskAlerts, engineState.persistedRiskAlerts) {
        val merged = mutableMapOf<String, RiskAlert>()
        engineState.evaluatedRiskAlerts.forEach { a ->
            val key = a.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
            merged[key] = persistedById[key] ?: a
        }
        engineState.persistedRiskAlerts.forEach { p ->
            if (!merged.containsKey(p.id)) merged[p.id] = p
        }
        merged.values.toList()
    }

    val visibleAlerts = combinedAlerts.filter { filterStatus == "ALL" || it.status == filterStatus }
    val canManage = posState.hasPermission(PosPermission.MANAGE_RISK_ALERTS)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PosPageHeader(
            title = if (posState.language == "sw") "Ulinzi wa Faida" else "Profit Protection System",
            subtitle = if (posState.language == "sw") "Ukaguzi wa tofauti, punguzo, margin na upotevu" else "Variance, discount, margin and shrinkage audit queue"
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Shield, contentDescription = null, tint = posColors.warning)
                Column {
                    Text("Risk alerts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Review flagged activity and record decisions",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
            Button(
                onClick = { engineDelegate.syncProfitProtectionAlerts() },
                modifier = Modifier.testTag("sync_risk_alerts_button")
            ) {
                Text("Persist Scan")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("ALL", "OPEN", "INVESTIGATING", "RESOLVED", "FALSE_POSITIVE").forEach { st ->
                FilterChip(
                    selected = filterStatus == st,
                    onClick = { filterStatus = st },
                    label = { Text(st) }
                )
            }
        }

        engineState.hashChainVerification?.let { hashRes ->
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (hashRes.isValid) posColors.successContainer else posColors.dangerContainer
                ),
                modifier = Modifier.fillMaxWidth().testTag("shield_hash_chain_card")
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (hashRes.isValid) {
                            "Universal Shield • Tamper-Evident Audit Chain Verified"
                        } else {
                            "Universal Shield • Audit Chain Integrity Alert"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = hashRes.summary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (visibleAlerts.isEmpty()) {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No margin or control exceptions matched filter '$filterStatus'.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visibleAlerts, key = { it.id }) { alert ->
                    val bg = when (alert.severity) {
                        "CRITICAL" -> posColors.dangerContainer
                        "WARNING" -> posColors.warningContainer
                        else -> MaterialTheme.colorScheme.surface
                    }
                    Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = bg)) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${alert.category} • ${alert.title}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surface) {
                                    Text(alert.status, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }
                            Text(alert.explanation, style = MaterialTheme.typography.bodySmall)
                            Text("Evidence: ${alert.evidenceSummary}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Est. Impact: ${MoneyFormatter.format(alert.estimatedImpactMinor, currency)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (canManage && persistedById.containsKey(alert.id)) {
                                    OutlinedButton(onClick = { activeAlertForReview = alert }) {
                                        Text("Review Case")
                                    }
                                } else if (!persistedById.containsKey(alert.id)) {
                                    Text("Tap 'Persist Scan' to log workflow", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeAlertForReview?.let { alert ->
        var nextStatus by remember(alert.id) { mutableStateOf("INVESTIGATING") }
        var note by remember(alert.id) { mutableStateOf(alert.resolutionNote) }
        AlertDialog(
            onDismissRequest = { activeAlertForReview = null },
            title = { Text("Update Verification Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(alert.title, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("INVESTIGATING", "RESOLVED", "FALSE_POSITIVE").forEach { st ->
                            FilterChip(selected = nextStatus == st, onClick = { nextStatus = st }, label = { Text(st) })
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Investigation / Verification Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    engineDelegate.updateRiskAlertStatus(alert, nextStatus, note)
                    activeAlertForReview = null
                }) { Text("Save Review") }
            },
            dismissButton = { TextButton(onClick = { activeAlertForReview = null }) { Text("Cancel") } }
        )
    }
}

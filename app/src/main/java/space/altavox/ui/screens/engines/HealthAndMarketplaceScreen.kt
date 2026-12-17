package space.altavox.ui.screens.engines

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.ui.components.PosPageHeader
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.IntegrationConnection
import space.altavox.domain.model.MarketplaceAppSpec
import space.altavox.domain.model.PosPermission
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthAndMarketplaceScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate,
    initialTab: Int = 0
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var editingApp by remember { mutableStateOf<Pair<MarketplaceAppSpec, IntegrationConnection?>?>(null) }

    val sw = posState.language == "sw"
    val haptic = LocalHapticFeedback.current
    val posColors = LocalPosColors.current
    val tz = posState.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val eval = engineState.healthEvaluation

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PosPageHeader(
            title = if (sw) "Afya ya Biashara na Soko la Programu" else "Business Health & Marketplace",
            subtitle = if (sw) "Hali ya mfumo, miunganisho na programu" else "System health, integrations and connected apps"
        )
        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 0
                },
                text = { Text(if (sw) "Afya ya Biashara" else "Business Health") },
                modifier = Modifier.testTag("tab_business_health")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 1
                },
                text = { Text(if (sw) "Soko la Programu (${engineState.marketplaceCatalog.size})" else "Marketplace (${engineState.marketplaceCatalog.size})") },
                modifier = Modifier.testTag("tab_marketplace")
            )
        }

        if (selectedTab == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Filled.Favorite, contentDescription = null, tint = posColors.accentBlue)
                                    Column {
                                        Text(
                                            text = if (eval.overallScore != null) "Health Score: ${eval.overallScore}/100" else "Insufficient Data",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${eval.gradeLabel} • Telemetry Confidence: ${eval.confidencePct}%",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                }
                                Button(
                                    onClick = { engineDelegate.saveHealthSnapshot() },
                                    modifier = Modifier.testTag("save_health_snapshot_button")
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Snapshot")
                                }
                            }
                            if (eval.overallScore != null) {
                                LinearProgressIndicator(
                                    progress = { eval.overallScore / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Surface(color = posColors.warningContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = eval.disclaimer,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.warning,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Text("10 Operational Telemetry Dimensions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }

                items(eval.dimensions, key = { it.key }) { dim ->
                    val badgeColor = when (dim.statusLabel) {
                        "STRONG", "HEALTHY" -> posColors.successContainer
                        "WATCH" -> posColors.warningContainer
                        "CRITICAL" -> posColors.dangerContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val fgColor = when (dim.statusLabel) {
                        "STRONG", "HEALTHY" -> posColors.success
                        "WATCH" -> posColors.warning
                        "CRITICAL" -> posColors.danger
                        else -> posColors.mutedText
                    }
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("${dim.title} (${dim.weightPct}%)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Surface(shape = RoundedCornerShape(6.dp), color = badgeColor) {
                                    Text(
                                        text = if (dim.score != null) "${dim.score}/100 • ${dim.statusLabel}" else "Insufficient Data",
                                        color = fgColor,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text("Formula: ${dim.formulaDescription}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text("Evidence: ${dim.evidenceSummary}", style = MaterialTheme.typography.bodySmall)
                            Text("Action: ${dim.recommendedAction}", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                        }
                    }
                }

                if (engineState.healthSnapshots.isNotEmpty()) {
                    item {
                        Text("Saved Historical Snapshots (${engineState.healthSnapshots.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    items(engineState.healthSnapshots.take(8), key = { it.id }) { snap ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text("${snap.gradeLabel} • ${snap.overallScore}/100", fontWeight = FontWeight.SemiBold)
                                    Text(snap.summary, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(MoneyFormatter.formatTimestamp(snap.createdAt, tz), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                        }
                    }
                }
            }
        } else {
            val canManageMarket = posState.hasPermission(PosPermission.MANAGE_MARKETPLACE)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Surface(color = posColors.accentBlueContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Extension, contentDescription = null, tint = posColors.accentBlue)
                            Text(
                                text = "Honest Integration Catalog: configure webhook endpoints, store masked API credentials, and run deterministic sandbox payload checks. Live third-party settlement is never fabricated.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                items(engineState.marketplaceCatalog, key = { it.appKey }) { spec ->
                    val conn = engineState.integrationConnections.firstOrNull { it.appKey == spec.appKey }
                    val status = conn?.status ?: "CATALOG_ONLY"
                    val statusBg = when (status) {
                        "SANDBOX_TESTED" -> posColors.successContainer
                        "CONFIGURED" -> posColors.accentBlueContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val statusFg = when (status) {
                        "SANDBOX_TESTED" -> posColors.success
                        "CONFIGURED" -> posColors.accentBlue
                        else -> posColors.mutedText
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, posColors.border)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(spec.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${spec.category} • Scopes: ${spec.requiredScopes.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Surface(shape = RoundedCornerShape(6.dp), color = statusBg) {
                                    Text(status, color = statusFg, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                            Text(spec.shortDescription, style = MaterialTheme.typography.bodySmall)
                            Text(spec.disclaimerNote, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                            if (conn != null && conn.lastTestResult.isNotBlank()) {
                                Text("Last status: ${conn.lastTestResult} (${conn.maskedApiKey.ifBlank { "No key" }})", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                OutlinedButton(
                                    enabled = canManageMarket,
                                    onClick = { editingApp = spec to conn },
                                    modifier = Modifier.testTag("configure_app_${spec.appKey}")
                                ) {
                                    Text(if (canManageMarket) "Configure / Sandbox Test" else "View-Only")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingApp?.let { (spec, existing) ->
        var webhookUrl by remember(spec.appKey) { mutableStateOf(existing?.webhookUrl ?: "") }
        var apiKeyInput by remember(spec.appKey) { mutableStateOf("") }
        var runSandboxTest by remember(spec.appKey) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { editingApp = null },
            title = { Text("Configure ${spec.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(spec.disclaimerNote, style = MaterialTheme.typography.bodySmall, color = posColors.warning)
                    if (!existing?.maskedApiKey.isNullOrBlank()) {
                        Text("Saved credential: ${existing?.maskedApiKey}", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedTextField(
                        value = webhookUrl,
                        onValueChange = { webhookUrl = it },
                        label = { Text("Webhook / Endpoint URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("API Key / Secret (masked before storage)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = runSandboxTest, onCheckedChange = { runSandboxTest = it })
                        Text("Run Sandbox Handshake Check", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        engineDelegate.saveIntegrationConnection(spec, webhookUrl.trim(), apiKeyInput.trim(), runSandboxTest)
                        editingApp = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingApp = null }) { Text("Cancel") }
            }
        )
    }
}

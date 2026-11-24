package com.example.ui.screens.engines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.components.PosPageHeader
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.BankAccount
import com.example.domain.model.NotificationSeverity
import com.example.ui.EngineUiState
import com.example.ui.EngineViewModelDelegate
import com.example.ui.PosUiState
import com.example.ui.theme.LocalPosColors

@Composable
fun IntelligenceScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate,
    bankAccounts: List<BankAccount> = emptyList()
) {
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val snap = engineState.biSnapshot
    val posColors = LocalPosColors.current
    var activeTab by remember { mutableIntStateOf(0) }
    var queryInput by remember { mutableStateOf("") }

    val quickPrompts = if (posState.language == "sw") {
        listOf(
            "Faida yetu na margin ni kiasi gani?",
            "Bidhaa gani zinazouzika zaidi?",
            "Bidhaa gani hazitembei stoo?",
            "Linganisha mauzo ya matawi"
        )
    } else {
        listOf(
            "What is our gross & net profit margin?",
            "Which products bring the most profit?",
            "Show slow-moving inventory tying up cash",
            "Compare branch revenue performance"
        )
    }

    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text(if (posState.language == "sw") "Akili ya Biashara" else "BI & KPIs") },
                modifier = Modifier.testTag("intelligence_tab_bi")
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text(if (posState.language == "sw") "Mchambuzi wa CSV & AI" else "CSV & AI Analyst") },
                modifier = Modifier.testTag("intelligence_tab_csv_analyst")
            )
        }

        if (activeTab == 1) {
            CsvAnalystWorkspace(
                posState = posState,
                engineState = engineState,
                engineDelegate = engineDelegate,
                bankAccounts = bankAccounts
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        item {
            PosPageHeader(
                title = if (posState.language == "sw") "Uchambuzi wa Biashara" else "Business Intelligence",
                subtitle = if (posState.language == "sw") "Uchambuzi unaotegemea ledger na takwimu halisi" else "Ledger-grounded analytics and business intelligence"
            )
        }

        // Core Financial KPI Grid
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BiKpiCard(
                    title = "Net Revenue",
                    value = MoneyFormatter.format(snap.totalRevenueMinor, currency),
                    subtitle = "${snap.completedSalesCount} sales • AOV ${MoneyFormatter.format(snap.averageOrderValueMinor, currency)}",
                    modifier = Modifier.weight(1f)
                )
                BiKpiCard(
                    title = "Net Profit",
                    value = MoneyFormatter.format(snap.netProfitMinor, currency),
                    subtitle = "Gross ${String.format("%.1f", snap.grossMarginPct)}% • Net ${String.format("%.1f", snap.netMarginPct)}%",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BiKpiCard(
                    title = "Working Capital",
                    value = MoneyFormatter.format(snap.workingCapitalEstimateMinor, currency),
                    subtitle = "Stock ${MoneyFormatter.format(snap.inventoryValuationCostMinor, currency)}",
                    modifier = Modifier.weight(1f)
                )
                BiKpiCard(
                    title = "AR / AP Exposure",
                    value = MoneyFormatter.format(snap.accountsReceivableMinor, currency),
                    subtitle = "AP Owed: ${MoneyFormatter.format(snap.accountsPayableMinor, currency)}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // NL BI Query Box (Engine 01 Conversational AI)
        item {
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = posColors.accentBlue, modifier = Modifier.size(18.dp))
                        Text("Ask Business Intelligence (EN / SW)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = queryInput,
                            onValueChange = { queryInput = it },
                            placeholder = { Text("Ask about profit, margins, slow stock, branches...") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bi_question_input")
                        )
                        IconButton(
                            enabled = queryInput.isNotBlank() && !engineState.isBiThinking,
                            onClick = {
                                engineDelegate.askBiQuestion(queryInput)
                                queryInput = ""
                            },
                            modifier = Modifier.testTag("bi_ask_button")
                        ) {
                            if (engineState.isBiThinking) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Ask BI")
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = false,
                            enabled = !engineState.isBiThinking,
                            onClick = { engineDelegate.generateAiExecutiveBrief() },
                            label = { Text(if (posState.language == "sw") "Muhtasari wa Leo" else "AI Daily Brief", maxLines = 1) },
                            modifier = Modifier.testTag("bi_daily_brief_chip")
                        )
                        quickPrompts.take(2).forEach { prompt ->
                            FilterChip(
                                selected = false,
                                enabled = !engineState.isBiThinking,
                                onClick = { engineDelegate.askBiQuestion(prompt) },
                                label = { Text(prompt, maxLines = 1) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (!engineState.lastBiError.isNullOrBlank()) {
                        Text(
                            text = "Note: ${engineState.lastBiError}",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.warning
                        )
                    }
                }
            }
        }

        // Q&A Responses with Source Citations & Calculation Notes
        items(engineState.biQueries, key = { it.id }) { msg ->
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = posColors.accentBlueContainer.copy(alpha = 0.45f))
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(msg.question, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surface) {
                            Text(
                                text = if (msg.isAiGenerated) "Gemini Grounded" else "Deterministic",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(msg.answer, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Basis: ${msg.calculationNote} • Sources: ${msg.sourceRefs.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        // Automated Explainable Insights
        if (snap.insights.isNotEmpty()) {
            item {
                Text("Automated Operational Insights", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(snap.insights, key = { it.id }) { insight ->
                val bg = when (insight.severity) {
                    NotificationSeverity.CRITICAL -> posColors.dangerContainer
                    NotificationSeverity.WARNING -> posColors.warningContainer
                    NotificationSeverity.INFO -> MaterialTheme.colorScheme.surface
                }
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = bg)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${insight.category} • ${insight.title}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                            Text(insight.metricValue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        }
                        Text(insight.summary, style = MaterialTheme.typography.bodySmall)
                        Text("Formula: ${insight.calculationNote}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                    }
                }
            }
        }

        // Top Profit SKUs & Slow Movers
        item {
            Text("Top Profit Contributors", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        items(snap.topProducts.take(5), key = { "top_${it.productId}" }) { item ->
            Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = posColors.success)
                        Column {
                            Text(item.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("${item.unitsSold} sold • Stock ${item.currentStock}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(MoneyFormatter.format(item.grossProfitMinor, currency), fontWeight = FontWeight.Bold, color = posColors.success)
                        Text("${String.format("%.1f", item.marginPct)}% margin", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        if (snap.slowMovingProducts.isNotEmpty()) {
            item {
                Text("Slow-Moving / Dead Stock Candidates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(snap.slowMovingProducts.take(5), key = { "slow_${it.productId}" }) { item ->
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.TrendingDown, contentDescription = null, tint = posColors.warning)
                            Column {
                                Text(item.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Text("SKU ${item.sku} • ${item.daysSinceMovement}d since movement", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                        }
                        Text("${item.currentStock} on hand", fontWeight = FontWeight.SemiBold, color = posColors.warning)
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
private fun BiKpiCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = posColors.mutedText)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1)
        }
    }
}

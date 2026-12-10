package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.paper.PaperAlertSeverity
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaperDashboardAndAlertsTab(
    uiState: PaperWorkspaceUiState,
    currency: String,
    canViewCosts: Boolean
) {
    val posColors = LocalPosColors.current
    val m = uiState.metrics

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Paper & Ream Overview",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )

        if (uiState.products.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth().testTag("paper_dashboard_empty_card")
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("No paper products configured yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Add a paper product (e.g., A4 80gsm Bond - 500 sheets/ream) and record your first ream purchase to track live sheet consumption, lot exhaustion, and costs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        // All 11 required KPI cards backed by actual Room data
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            maxItemsInEachRow = 2
        ) {
            PaperKpiCard("Reams Purchased", "${m.totalReamsPurchased}", "${m.totalSheetsPurchased} sheets total", Modifier.weight(1f))
            PaperKpiCard("Remaining Stock", "${m.totalRemainingSheets} sheets", m.remainingReamsEquivalentFormatted, Modifier.weight(1f))
            PaperKpiCard("Total Consumed", "${m.totalSheetsConsumed} sheets", "${m.consumptionPct}% of purchased", Modifier.weight(1f))
            PaperKpiCard("Reams Status", "${m.activeReamsCount} active", "${m.exhaustedReamsCount} exhausted ream(s)", Modifier.weight(1f))
            PaperKpiCard(
                "Photocopy Usage",
                "${m.customerPhotocopySheets} sheets",
                "Rev ${MoneyFormatter.format(m.customerPhotocopyRevenueMinor, currency)}",
                Modifier.weight(1f)
            )
            PaperKpiCard(
                "Printing Usage",
                "${m.customerPrintingSheets} sheets",
                "Rev ${MoneyFormatter.format(m.customerPrintingRevenueMinor, currency)}",
                Modifier.weight(1f)
            )
            PaperKpiCard(
                "Office Usage",
                "${m.officeSheetsConsumed} sheets",
                if (canViewCosts) "Cost ${MoneyFormatter.format(m.officeUsageCostMinor, currency)} • Zero Rev" else "Internal non-revenue",
                Modifier.weight(1f)
            )
            PaperKpiCard(
                "Wastage & Damage",
                "${m.wastedSheetsTotal} sheets",
                "${m.wastageRatePct}% wastage rate",
                Modifier.weight(1f)
            )
            if (canViewCosts) {
                PaperKpiCard(
                    "Purchase Value",
                    MoneyFormatter.format(m.totalPaperPurchaseValueMinor, currency),
                    "Remaining ${MoneyFormatter.format(m.remainingInventoryValueMinor, currency)}",
                    Modifier.weight(1f)
                )
            }
            PaperKpiCard(
                "Stock Alerts",
                "${m.lowStockAlertCount + m.criticalOutOfStockCount}",
                "${m.criticalOutOfStockCount} out of stock • ${m.lowStockAlertCount} low",
                Modifier.weight(1f)
            )
        }

        if (m.totalSheetsPurchased > 0L) {
            Card(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Overall Pool Utilization", style = MaterialTheme.typography.titleSmall)
                        Text("${m.consumptionPct}%", fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { (m.consumptionPct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Text(
                        "${m.totalRemainingSheets} sheets remaining across ${m.activeReamsCount} active lot(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        Text("Active Alerts & Integrity Checks", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (uiState.alerts.isEmpty()) {
            Surface(
                color = posColors.successContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "All paper stocks, wastage rates, and lot reconciliations are healthy.",
                    modifier = Modifier.padding(12.dp),
                    color = posColors.success,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            uiState.alerts.forEach { alert ->
                val (bg, fg, icon) = when (alert.severity) {
                    PaperAlertSeverity.CRITICAL -> Triple(posColors.dangerContainer, posColors.danger, Icons.Filled.ErrorOutline)
                    PaperAlertSeverity.WARNING -> Triple(posColors.warningContainer, posColors.warning, Icons.Filled.WarningAmber)
                    PaperAlertSeverity.INFO -> Triple(posColors.accentBlueContainer, posColors.accentBlue, Icons.Filled.Info)
                }
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("paper_alert_${alert.id}")
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(icon, contentDescription = alert.type.label, tint = fg, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(alert.title, style = MaterialTheme.typography.titleSmall, color = fg, fontWeight = FontWeight.SemiBold)
                            Text(alert.detail, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        if (uiState.forecasts.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = "AI Demand Forecast", tint = posColors.accentBlue, modifier = Modifier.size(18.dp))
                Text("Exhaustion Forecast & Reorder Insights", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            uiState.forecasts.forEach { fc ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, posColors.border),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fc.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (fc.estimatedDaysUntilExhaustion != null) "~${fc.estimatedDaysUntilExhaustion}d left" else "Gathering history",
                                color = if ((fc.estimatedDaysUntilExhaustion ?: 999) <= 5) posColors.danger else posColors.accentBlue,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(fc.rationale, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                        if (fc.recommendedReorderReams > 0L) {
                            Text(
                                "Recommended reorder: ${fc.recommendedReorderReams} ream(s)",
                                style = MaterialTheme.typography.labelMedium,
                                color = posColors.warning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaperKpiCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, posColors.border),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = posColors.mutedText)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
        }
    }
}

package space.altavox.ui.screens.engines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.ReplenishmentEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors
import java.util.Locale

@Composable
fun ReplenishmentPlannerPanel(
    posState: PosUiState,
    onCreateDraft: (ReplenishmentRecommendation) -> Unit
) {
    val isSw = posState.language == "sw"
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val businessId = posState.activeBusiness?.id
    val posColors = LocalPosColors.current
    var targetCoverDays by rememberSaveable(businessId) { mutableIntStateOf(14) }
    var urgencyFilter by rememberSaveable(businessId) { mutableStateOf("ALL") }

    val recommendations = remember(
        posState.products,
        posState.sales,
        posState.purchases,
        posState.suppliers,
        posState.branches,
        targetCoverDays
    ) {
        ReplenishmentEngine.generateRecommendations(
            products = posState.products,
            sales = posState.sales,
            purchases = posState.purchases,
            suppliers = posState.suppliers,
            branches = posState.branches,
            targetCoverDays = targetCoverDays
        ).first
    }
    val filteredRecommendations = remember(recommendations, urgencyFilter) {
        if (urgencyFilter == "ALL") recommendations
        else recommendations.filter { it.urgency == urgencyFilter }
    }
    val urgencyCounts = remember(recommendations) { recommendations.groupingBy { it.urgency }.eachCount() }
    val criticalCount = urgencyCounts["CRITICAL"] ?: 0
    val highCount = urgencyCounts["HIGH"] ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("replenishment_planner_summary"),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (isSw) "MPANGO MAHIRI WA STOO" else "SMART RESTOCK PLANNER",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Panga ununuzi kulingana na mahitaji na kiwango cha usalama." else "Plan purchase drafts around demand and safety stock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f)
                    )
                    Text(
                        if (isSw) "Mapendekezo ni rasimu tu; hakuna oda inayotumwa moja kwa moja." else "Suggestions stay as drafts—nothing is ordered automatically.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlannerSummaryStat(
                            label = if (isSw) "Bidhaa za kuagiza" else "To replenish",
                            value = recommendations.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        PlannerSummaryStat(
                            label = if (isSw) "Muhimu" else "Critical",
                            value = criticalCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        PlannerSummaryStat(
                            label = if (isSw) "Haraka" else "High priority",
                            value = highCount.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (isSw) "Horizon ya makadirio" else "Demand horizon",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (isSw) "Chagua siku za kufunika kwa agizo linalopendekezwa." else "Preview suggested quantities for a different cover period.",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 14, 30).forEach { days ->
                        FilterChip(
                            selected = targetCoverDays == days,
                            onClick = { targetCoverDays = days },
                            label = { Text(if (isSw) "$days siku" else "$days days") },
                            modifier = Modifier.testTag("replenishment_horizon_$days")
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (isSw) "Chuja kwa uharaka" else "Filter by urgency",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("ALL", "CRITICAL", "HIGH", "MEDIUM")) { urgency ->
                        val count = when (urgency) {
                            "CRITICAL" -> criticalCount
                            "HIGH" -> highCount
                            "MEDIUM" -> urgencyCounts["MEDIUM"] ?: 0
                            else -> recommendations.size
                        }
                        FilterChip(
                            selected = urgencyFilter == urgency,
                            onClick = { urgencyFilter = urgency },
                            label = { Text("${urgencyLabel(urgency, isSw)} · $count") },
                            modifier = Modifier.testTag("replenishment_filter_${urgency.lowercase(Locale.ROOT)}")
                        )
                    }
                }
            }
        }

        if (recommendations.isEmpty()) {
            item {
                PlannerMessageCard(
                    title = if (isSw) "Stoo iko salama" else "Stock is in a healthy range",
                    message = if (isSw) "Hakuna bidhaa inayohitaji agizo jipya kwa siku $targetCoverDays zijazo." else "No products need a new draft order for the next $targetCoverDays days."
                )
            }
        } else if (filteredRecommendations.isEmpty()) {
            item {
                PlannerMessageCard(
                    title = if (isSw) "Hakuna bidhaa kwenye kundi hili" else "No products in this urgency group",
                    message = if (isSw) "Badilisha kichujio cha uharaka ili kuona mapendekezo mengine." else "Choose another urgency filter to see the remaining recommendations."
                )
            }
        } else {
            items(filteredRecommendations, key = { it.productId }) { recommendation ->
                RecommendationCard(
                    recommendation = recommendation,
                    currency = currency,
                    isSw = isSw,
                    targetCoverDays = targetCoverDays,
                    unitLabel = posState.products.firstOrNull { it.id == recommendation.productId }
                        ?.unit?.takeIf { it.isNotBlank() } ?: if (isSw) "vitengo" else "units",
                    canCreateDraft = posState.hasPermission(PosPermission.APPROVE_REPLENISHMENT) &&
                        posState.products.any { it.id == recommendation.productId } &&
                        (posState.suppliers.any { it.id == recommendation.recommendedSupplierId } || posState.suppliers.isNotEmpty()),
                    onCreateDraft = { onCreateDraft(recommendation) }
                )
            }
        }
    }
}

@Composable
private fun PlannerSummaryStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
private fun PlannerMessageCard(title: String, message: String) {
    val posColors = LocalPosColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(message, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
        }
    }
}

@Composable
private fun RecommendationCard(
    recommendation: ReplenishmentRecommendation,
    currency: String,
    isSw: Boolean,
    targetCoverDays: Int,
    unitLabel: String,
    canCreateDraft: Boolean,
    onCreateDraft: () -> Unit
) {
    val posColors = LocalPosColors.current
    val (containerColor, urgencyColor) = when (recommendation.urgency) {
        "CRITICAL" -> posColors.dangerContainer to posColors.danger
        "HIGH" -> posColors.warningContainer to posColors.warning
        else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    }
    val coverageText = if (recommendation.daysOfCover >= 900.0) {
        if (isSw) "Haijulikani" else "N/A"
    } else {
        "${String.format(Locale.ROOT, "%.1f", recommendation.daysOfCover)} ${if (isSw) "siku" else "days"}"
    }
    val coverageProgress = if (recommendation.daysOfCover >= 900.0) 0f
    else (recommendation.daysOfCover / targetCoverDays).toFloat().coerceIn(0f, 1f)

    Card(
        modifier = Modifier.fillMaxWidth().testTag("replenishment_card_${recommendation.productId}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border)
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        recommendation.productName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${recommendation.sku} · ${recommendation.branchName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = RoundedCornerShape(50), color = containerColor) {
                    Text(
                        urgencyLabel(recommendation.urgency, isSw),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = urgencyColor,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlannerMetric(
                    label = if (isSw) "Iliyopo" else "On hand",
                    value = recommendation.currentStock.toString(),
                    modifier = Modifier.weight(1f)
                )
                PlannerMetric(
                    label = if (isSw) "Kiwango salama" else "Safety floor",
                    value = recommendation.safetyStock.toString(),
                    modifier = Modifier.weight(1f)
                )
                PlannerMetric(
                    label = if (isSw) "Siku za stoo" else "Cover days",
                    value = coverageText,
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { coverageProgress },
                    modifier = Modifier.fillMaxWidth().testTag("replenishment_coverage_${recommendation.productId}"),
                    color = urgencyColor,
                    trackColor = posColors.border.copy(alpha = 0.55f)
                )
                Text(
                    if (isSw) "Ufunikaji wa stoo dhidi ya lengo la siku $targetCoverDays" else "Stock cover against the $targetCoverDays-day target",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }

            Text(
                if (isSw) "Msambazaji: ${recommendation.recommendedSupplierName}" else "Supplier: ${recommendation.recommendedSupplierName}",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                if (isSw) "Hisa ya sasa ${recommendation.currentStock} iko dhidi ya kiwango salama ${recommendation.safetyStock}." else "Current stock ${recommendation.currentStock} is being compared with the safety floor of ${recommendation.safetyStock}.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )

            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (isSw) "Pendekezo la agizo" else "Suggested order",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                        Text(
                            "${recommendation.suggestedOrderQty} $unitLabel",
                            modifier = Modifier.testTag("replenishment_order_qty_${recommendation.productId}"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        MoneyFormatter.format(recommendation.estimatedTotalCostMinor, currency),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = urgencyColor
                    )
                }
            }

            if (canCreateDraft) {
                Button(
                    onClick = onCreateDraft,
                    modifier = Modifier.fillMaxWidth().testTag("replenishment_create_draft_${recommendation.productId}")
                ) {
                    Text(if (isSw) "Tengeneza oda ya rasimu" else "Create draft purchase order")
                }
            }
        }
    }
}

@Composable
private fun PlannerMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val posColors = LocalPosColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun urgencyLabel(urgency: String, isSw: Boolean): String = when (urgency) {
    "CRITICAL" -> if (isSw) "MUHIMU" else "CRITICAL"
    "HIGH" -> if (isSw) "JUU" else "HIGH"
    "MEDIUM" -> if (isSw) "WASTANI" else "MEDIUM"
    else -> if (isSw) "ZOTE" else "ALL"
}

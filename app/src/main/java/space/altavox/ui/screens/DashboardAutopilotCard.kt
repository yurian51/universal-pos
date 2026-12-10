package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.AutopilotActionKind
import space.altavox.domain.engines.AutopilotRecommendation
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun DashboardAutopilotCard(
    recommendations: List<AutopilotRecommendation>,
    posState: PosUiState,
    onNavigateRoute: (String) -> Unit,
    onCreatePurchaseOrder: (ReplenishmentRecommendation) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSw = posState.language == "sw"
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val colors = LocalPosColors.current
    var pendingRestock by remember(posState.activeBusiness?.id) {
        mutableStateOf<AutopilotRecommendation?>(null)
    }

    Card(
        modifier = modifier.fillMaxWidth().testTag("dashboard_autopilot_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (isSw) "AUTOPILOT YA BIASHARA" else "BUSINESS AUTOPILOT",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isSw) "Mapendekezo yanayotokana na rekodi halisi. Wewe unaidhinisha hatua."
                        else "Evidence-backed actions from your records. You approve every step.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (recommendations.isEmpty()) {
                Text(
                    if (isSw) "Hakuna hatua ya haraka kwa sasa. Autopilot inaendelea kufuatilia mauzo, stoo na vihatarishi."
                    else "No urgent action right now. Autopilot is monitoring sales, stock and risk alerts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("dashboard_autopilot_empty")
                )
            } else {
                recommendations.forEach { recommendation ->
                    val accent = if (recommendation.priority == "CRITICAL") colors.danger
                    else if (recommendation.priority == "HIGH" || recommendation.priority == "WARNING") colors.warning
                    else MaterialTheme.colorScheme.primary

                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("autopilot_recommendation_${recommendation.id}"),
                        shape = RoundedCornerShape(14.dp),
                        color = accent.copy(alpha = 0.07f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.2f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (recommendation.actionKind == AutopilotActionKind.CREATE_PURCHASE_ORDER) {
                                        Icons.Filled.Inventory2
                                    } else {
                                        Icons.Filled.Shield
                                    },
                                    contentDescription = null,
                                    tint = accent
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isSw) recommendation.titleSw else recommendation.title,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (isSw) priorityInSwahili(recommendation.priority) else recommendation.priority,
                                    color = accent,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                if (isSw) recommendation.explanationSw else recommendation.explanation,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                (if (isSw) "Ushahidi: " else "Evidence: ") +
                                    if (isSw) recommendation.evidenceSw else recommendation.evidence,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                (if (isSw) "Hatua inayopendekezwa: " else "Suggested next step: ") +
                                    if (isSw) recommendation.nextStepSw else recommendation.nextStep,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            val restock = recommendation.restock
                            val canCreateOrder =
                                recommendation.actionKind == AutopilotActionKind.CREATE_PURCHASE_ORDER &&
                                    restock?.recommendedSupplierId != null &&
                                    posState.products.any { it.id == restock.productId } &&
                                    posState.suppliers.any { it.id == restock.recommendedSupplierId } &&
                                    posState.branches.any { it.id == restock.branchId } &&
                                    restock.estimatedUnitCostMinor > 0L &&
                                    (posState.hasPermission(PosPermission.MANAGE_INVENTORY) ||
                                        posState.hasPermission(PosPermission.APPROVE_REPLENISHMENT))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        if (isSw) when (recommendation.valueLabel) {
                                            "Potential exposure" -> "Kiasi kinachoweza kuathirika"
                                            "Estimated order value" -> "Makadirio ya thamani ya oda"
                                            else -> recommendation.valueLabel
                                        }
                                        else recommendation.valueLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        MoneyFormatter.format(recommendation.valueMinor, currency),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (canCreateOrder) {
                                    Button(
                                        onClick = { pendingRestock = recommendation },
                                        modifier = Modifier.testTag("autopilot_create_purchase_order_${recommendation.restock?.productId}")
                                    ) {
                                        Text(if (isSw) "Unda oda" else "Create order")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { onNavigateRoute(recommendation.route) },
                                        modifier = Modifier.testTag("autopilot_review_${recommendation.id}")
                                    ) {
                                        Text(if (isSw) "Kagua" else "Review")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRestock?.let { recommendation ->
        val restock = recommendation.restock
        AlertDialog(
            onDismissRequest = { pendingRestock = null },
            title = { Text(if (isSw) "Thibitisha oda ya ununuzi" else "Confirm purchase order") },
            text = {
                Text(
                    if (isSw) {
                        "${restock?.suggestedOrderQty ?: 0} ${restock?.productName.orEmpty()} " +
                            "kutoka ${restock?.recommendedSupplierName.orEmpty()}. " +
                            "Tawi: ${restock?.branchName.orEmpty()}. " +
                            "Makadirio: ${MoneyFormatter.format(recommendation.valueMinor, currency)}. " +
                                "Oda itarekodiwa kama ORDERED. Haitatumwa kwa supplier, hakuna malipo yatakayotumwa wala bidhaa kupokelewa."
                    } else {
                        "${restock?.suggestedOrderQty ?: 0} × ${restock?.productName.orEmpty()} " +
                            "from ${restock?.recommendedSupplierName.orEmpty()}. " +
                            "Branch: ${restock?.branchName.orEmpty()}. " +
                            "Estimated value: ${MoneyFormatter.format(recommendation.valueMinor, currency)}. " +
                                "This records the purchase order as ORDERED; it is not sent to the supplier. No payment is made and no stock is received."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        restock?.let(onCreatePurchaseOrder)
                        pendingRestock = null
                    },
                    enabled = restock != null && restock.recommendedSupplierId != null,
                    modifier = Modifier.testTag("autopilot_confirm_purchase_order")
                ) {
                    Text(if (isSw) "Thibitisha oda" else "Confirm order")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestock = null }) {
                    Text(if (isSw) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

private fun priorityInSwahili(priority: String): String = when (priority) {
    "CRITICAL" -> "MUHIMU SANA"
    "HIGH" -> "JUU"
    "WARNING" -> "TAHADHARI"
    else -> "WASTANI"
}

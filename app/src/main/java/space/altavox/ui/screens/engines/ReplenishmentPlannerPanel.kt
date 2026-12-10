package space.altavox.ui.screens.engines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.engines.ReplenishmentEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors
import java.math.BigDecimal
import java.math.BigInteger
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
    var searchQuery by rememberSaveable(businessId) { mutableStateOf("") }
    var categoryFilter by rememberSaveable(businessId) { mutableStateOf("ALL") }
    var supplierFilter by rememberSaveable(businessId) { mutableStateOf("ALL") }
    var sortMode by rememberSaveable(businessId) { mutableStateOf("PRIORITY") }
    var selectedProductIds by rememberSaveable(businessId) { mutableStateOf<Set<String>>(emptySet()) }

    val recommendations = remember(
        posState.products,
        posState.sales,
        posState.purchases,
        posState.suppliers,
        posState.branches,
        posState.refunds,
        targetCoverDays
    ) {
        ReplenishmentEngine.generateRecommendations(
            products = posState.products,
            sales = posState.sales,
            purchases = posState.purchases,
            suppliers = posState.suppliers,
            branches = posState.branches,
            targetCoverDays = targetCoverDays,
            refunds = posState.refunds
        ).first
    }
    val productById = remember(posState.products) { posState.products.associateBy { it.id } }
    val categoryChoices = remember(posState.products, isSw) {
        listOf("ALL" to if (isSw) "Makundi yote" else "All categories") +
            posState.products.map { it.category.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
                .map { it to it }
    }
    val supplierChoices = remember(recommendations, isSw) {
        val choices = recommendations.mapNotNull { recommendation ->
            recommendation.recommendedSupplierId?.let { it to recommendation.recommendedSupplierName }
        }.distinctBy { it.first }.sortedBy { it.second }
        buildList {
            add("ALL" to if (isSw) "Wasambazaji wote" else "All suppliers")
            addAll(choices)
            if (recommendations.any { it.recommendedSupplierId == null }) {
                add("UNASSIGNED" to if (isSw) "Bila msambazaji" else "Unassigned supplier")
            }
        }
    }
    val matchingRecommendations = remember(
        recommendations,
        urgencyFilter,
        searchQuery,
        categoryFilter,
        supplierFilter,
        productById
    ) {
        recommendations.filter { recommendation ->
            val product = productById[recommendation.productId]
            val queryMatches = searchQuery.isBlank() ||
                recommendation.productName.contains(searchQuery, ignoreCase = true) ||
                recommendation.sku.contains(searchQuery, ignoreCase = true) ||
                recommendation.recommendedSupplierName.contains(searchQuery, ignoreCase = true)
            val categoryMatches = categoryFilter == "ALL" || product?.category?.trim() == categoryFilter
            val supplierMatches = when (supplierFilter) {
                "ALL" -> true
                "UNASSIGNED" -> recommendation.recommendedSupplierId == null
                else -> recommendation.recommendedSupplierId == supplierFilter
            }
            val urgencyMatches = urgencyFilter == "ALL" || recommendation.urgency == urgencyFilter
            queryMatches && categoryMatches && supplierMatches && urgencyMatches
        }
    }
    val filteredRecommendations = remember(matchingRecommendations, sortMode) {
        when (sortMode) {
            "LOW_COVER" -> matchingRecommendations.sortedBy { it.daysOfCover }
            "HIGH_COST" -> matchingRecommendations.sortedByDescending { it.estimatedTotalCostMinor }
            else -> matchingRecommendations
        }
    }
    val visibleProductIds = filteredRecommendations.map { it.productId }.toSet()
    val allVisibleSelected = visibleProductIds.isNotEmpty() && selectedProductIds.containsAll(visibleProductIds)
    val selectedRecommendations = remember(recommendations, selectedProductIds) {
        recommendations.filter { it.productId in selectedProductIds }
    }
    val selectedEstimate = remember(selectedRecommendations, currency, isSw) {
        formatSelectedEstimate(selectedRecommendations, currency, isSw)
    }
    val urgencyCounts = remember(recommendations) { recommendations.groupingBy { it.urgency }.eachCount() }
    val criticalCount = urgencyCounts["CRITICAL"] ?: 0
    val highCount = urgencyCounts["HIGH"] ?: 0

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("replenishment_lazy_list"),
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

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("replenishment_search_field"),
                singleLine = true,
                label = { Text(if (isSw) "Tafuta bidhaa, SKU au msambazaji" else "Search product, SKU or supplier") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("replenishment_clear_search")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = if (isSw) "Futa utafutaji" else "Clear search")
                        }
                    }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Search)
            )
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlannerChoiceDropdown(
                    label = if (isSw) "Kategoria" else "Category",
                    choices = categoryChoices,
                    selectedValue = categoryFilter,
                    onSelected = { categoryFilter = it },
                    modifier = Modifier.weight(1f),
                    testTag = "replenishment_category_filter"
                )
                PlannerChoiceDropdown(
                    label = if (isSw) "Msambazaji" else "Supplier",
                    choices = supplierChoices,
                    selectedValue = supplierFilter,
                    onSelected = { supplierFilter = it },
                    modifier = Modifier.weight(1f),
                    testTag = "replenishment_supplier_filter"
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (isSw) "Panga matokeo" else "Sort results",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("PRIORITY", "LOW_COVER", "HIGH_COST")) { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortMode = mode },
                            label = {
                                Text(
                                    when (mode) {
                                        "LOW_COVER" -> if (isSw) "Stoo inayokaribia kuisha" else "Lowest cover"
                                        "HIGH_COST" -> if (isSw) "Gharama kubwa" else "Highest cost"
                                        else -> if (isSw) "Uharaka" else "Priority"
                                    }
                                )
                            },
                            modifier = Modifier.testTag("replenishment_sort_${mode.lowercase(Locale.ROOT)}")
                        )
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isSw) "Matokeo ${filteredRecommendations.size}" else "${filteredRecommendations.size} results",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            selectedProductIds = if (allVisibleSelected) {
                                selectedProductIds - visibleProductIds
                            } else {
                                selectedProductIds + visibleProductIds
                            }
                        },
                        enabled = filteredRecommendations.isNotEmpty(),
                        modifier = Modifier.testTag("replenishment_toggle_select_visible")
                    ) {
                        Text(if (allVisibleSelected) {
                            if (isSw) "Ondoa zinazoonekana" else "Deselect visible"
                        } else {
                            if (isSw) "Chagua zinazoonekana" else "Select visible"
                        })
                    }
                    TextButton(
                        onClick = {
                            searchQuery = ""
                            categoryFilter = "ALL"
                            supplierFilter = "ALL"
                            urgencyFilter = "ALL"
                            sortMode = "PRIORITY"
                        },
                        modifier = Modifier.testTag("replenishment_reset_filters")
                    ) {
                        Text(if (isSw) "Weka upya" else "Reset")
                    }
                }
            }
        }

        if (selectedRecommendations.isNotEmpty()) {
            item {
                SelectionSummary(
                    selectedCount = selectedRecommendations.size,
                    estimatedTotal = selectedEstimate,
                    isSw = isSw,
                    onClear = { selectedProductIds = emptySet() }
                )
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
                    message = if (isSw) "Jaribu utafutaji au vichujio vingine ili kuona mapendekezo." else "Try a different search or filter to see recommendations."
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
                    isSelected = recommendation.productId in selectedProductIds,
                    onSelectionChange = { selected ->
                        selectedProductIds = if (selected) selectedProductIds + recommendation.productId
                        else selectedProductIds - recommendation.productId
                    },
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
private fun PlannerChoiceDropdown(
    label: String,
    choices: List<Pair<String, String>>,
    selectedValue: String,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    var expanded by rememberSaveable(testTag) { mutableStateOf(false) }
    val selectedLabel = choices.firstOrNull { it.first == selectedValue }?.second ?: choices.first().second

    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth().testTag("${testTag}_button")
        ) {
            Text("$label · $selectedLabel", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            choices.forEach { (value, choiceLabel) ->
                DropdownMenuItem(
                    text = { Text(choiceLabel) },
                    onClick = {
                        onSelected(value)
                        expanded = false
                    },
                    modifier = Modifier.testTag("${testTag}_option_${value.lowercase(Locale.ROOT)}")
                )
            }
        }
    }
}

@Composable
private fun SelectionSummary(
    selectedCount: Int,
    estimatedTotal: String,
    isSw: Boolean,
    onClear: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("replenishment_selection_summary"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (isSw) "Bidhaa $selectedCount zimechaguliwa" else "$selectedCount selected for comparison",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    if (isSw) "Makadirio ya jumla: $estimatedTotal" else "Estimated total: $estimatedTotal",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(onClick = onClear, modifier = Modifier.testTag("replenishment_clear_selection")) {
                Text(if (isSw) "Futa" else "Clear")
            }
        }
    }
}

private fun formatSelectedEstimate(
    recommendations: List<ReplenishmentRecommendation>,
    currency: String,
    isSw: Boolean
): String {
    val fractionDigits = MoneyFormatter.currencyFractionDigits(currency)
    val totalMinor = recommendations.fold(BigInteger.ZERO) { total, recommendation ->
        total + BigInteger.valueOf(recommendation.estimatedTotalCostMinor)
    }
    val majorAmount = BigDecimal(totalMinor, fractionDigits)
    val localeTag = if (isSw) "sw-TZ" else "en-US"
    val formattedAmount = MoneyFormatter.formatLocalizedNumber(
        value = majorAmount,
        localeTag = localeTag,
        minimumFractionDigits = fractionDigits,
        maximumFractionDigits = fractionDigits
    )
    return "${currency.uppercase(Locale.ROOT)} $formattedAmount"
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
    isSelected: Boolean,
    onSelectionChange: (Boolean) -> Unit,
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
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onSelectionChange,
                    modifier = Modifier
                        .testTag("replenishment_select_${recommendation.productId}")
                        .semantics {
                            contentDescription = if (isSelected) {
                                if (isSw) "Ondoa ${recommendation.productName} kwenye ulinganisho" else "Remove ${recommendation.productName} from comparison"
                            } else {
                                if (isSw) "Chagua ${recommendation.productName} kwa kulinganisha" else "Select ${recommendation.productName} for comparison"
                            }
                        }
                )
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

            val demandRate = MoneyFormatter.formatLocalizedNumber(
                value = BigDecimal.valueOf(recommendation.avgDailySales),
                localeTag = if (isSw) "sw-TZ" else "en-US",
                minimumFractionDigits = 1,
                maximumFractionDigits = 1
            )
            Text(
                text = if (recommendation.observedSoldUnits30d > 0L) {
                    if (isSw) "Siku 30 (baada ya marejesho): ${recommendation.observedSoldUnits30d} · wastani $demandRate kwa siku"
                    else "Last 30 days (net of returns): ${recommendation.observedSoldUnits30d} sold · $demandRate per day"
                } else {
                    if (isSw) "Hakuna mauzo yenye tarehe ndani ya siku 30; kiwango cha tahadhari cha 0.5 kwa siku kimetumika."
                    else "No dated sales in the last 30 days; a conservative 0.5 units/day baseline was used."
                },
                modifier = Modifier.testTag("replenishment_demand_signal_${recommendation.productId}"),
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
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

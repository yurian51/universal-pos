package space.altavox.ui.screens.engines

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Science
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.ui.components.PosPageHeader
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.ScenarioCaseProjection
import space.altavox.domain.model.SimulationInput
import space.altavox.domain.model.SimulationType
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@Composable
fun DigitalTwinScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    engineDelegate: EngineViewModelDelegate
) {
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current

    var scenarioName by remember { mutableStateOf("Q3 Price & Volume Scenario") }
    var simType by remember { mutableStateOf(SimulationType.PRICE_CHANGE) }
    var horizonDays by remember { mutableIntStateOf(90) }
    var priceDeltaStr by remember { mutableStateOf("5") }
    var volumeDeltaStr by remember { mutableStateOf("10") }
    var costDeltaStr by remember { mutableStateOf("3") }
    var extraOpexStr by remember { mutableStateOf("0") }
    var capexStr by remember { mutableStateOf("0") }
    var promoDiscountStr by remember { mutableStateOf("0") }

    fun currentInput(): SimulationInput = SimulationInput(
        name = scenarioName.ifBlank { simType.label },
        type = simType,
        horizonDays = horizonDays,
        priceChangePct = priceDeltaStr.toDoubleOrNull() ?: 0.0,
        demandVolumeChangePct = volumeDeltaStr.toDoubleOrNull() ?: 0.0,
        costInflationPct = costDeltaStr.toDoubleOrNull() ?: 0.0,
        extraMonthlyOpexMinor = MoneyFormatter.parseInputToMinor(extraOpexStr, currency),
        initialCapexMinor = MoneyFormatter.parseInputToMinor(capexStr, currency),
        promoDiscountPct = (promoDiscountStr.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 60.0)
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            PosPageHeader(
                title = if (posState.language == "sw") "Digital Twin" else "Digital Twin",
                subtitle = if (posState.language == "sw") "Uigaji wa hali za biashara bila kubadilisha data halisi" else "Explore business scenarios without changing live records"
            )
        }
        item {
            Surface(shape = RoundedCornerShape(10.dp), color = posColors.warningContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Science, contentDescription = null, tint = posColors.warning)
                    Text(
                        "SIMULATION SANDBOX — ESTIMATE ONLY. Projections never mutate real accounting ledgers or stock quantities.",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = posColors.warning
                    )
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Business Digital Twin Parameters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = scenarioName,
                        onValueChange = { scenarioName = it },
                        label = { Text("Scenario Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SimulationType.entries.forEach { t ->
                            FilterChip(
                                selected = simType == t,
                                onClick = { simType = t },
                                label = { Text(t.label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 90, 365).forEach { days ->
                            FilterChip(
                                selected = horizonDays == days,
                                onClick = { horizonDays = days },
                                label = { Text("${days}d") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceDeltaStr,
                            onValueChange = { priceDeltaStr = it },
                            label = { Text("Price Δ %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = volumeDeltaStr,
                            onValueChange = { volumeDeltaStr = it },
                            label = { Text("Demand Δ %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = costDeltaStr,
                            onValueChange = { costDeltaStr = it },
                            label = { Text("Cost Δ %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = extraOpexStr,
                            onValueChange = { extraOpexStr = it },
                            label = { Text("Extra Monthly Opex ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = capexStr,
                            onValueChange = { capexStr = it },
                            label = { Text("Initial Capex ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = promoDiscountStr,
                        onValueChange = { promoDiscountStr = it },
                        label = { Text("Promo Discount Rate (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { engineDelegate.runSimulation(currentInput()) },
                            modifier = Modifier.weight(1f).testTag("run_simulation_button")
                        ) { Text("Run Projection") }
                        Button(
                            onClick = { engineDelegate.saveSimulationScenario(currentInput()) },
                            modifier = Modifier.weight(1f).testTag("save_simulation_button")
                        ) { Text("Save Estimate") }
                    }
                }
            }
        }

        engineState.latestSimulationResult?.let { sim ->
            item {
                Text("Best / Base / Worst Case (${sim.horizonDays}-day Horizon)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScenarioCard(sim.bestCase, currency, Modifier.weight(1f))
                    ScenarioCard(sim.baseCase, currency, Modifier.weight(1f))
                    ScenarioCard(sim.worstCase, currency, Modifier.weight(1f))
                }
            }
        }

        if (engineState.savedSimulations.isNotEmpty()) {
            item {
                Text("Saved Scenario Versions (${engineState.savedSimulations.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            items(engineState.savedSimulations, key = { it.id }) { rec ->
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(rec.name, fontWeight = FontWeight.SemiBold)
                            Text("${rec.horizonDays}d • ESTIMATE", style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                        }
                        Text(rec.parametersSummary, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        Text(
                            "Base Net: ${MoneyFormatter.format(rec.baseProjectedNetMinor, currency)} (Best ${MoneyFormatter.format(rec.bestProjectedNetMinor, currency)})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScenarioCard(
    caseProj: ScenarioCaseProjection,
    currency: String,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val headerColor = when (caseProj.caseLabel) {
        "BEST" -> posColors.success
        "WORST" -> posColors.danger
        else -> posColors.accentBlue
    }
    Card(modifier = modifier, shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(caseProj.caseLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = headerColor)
            Text("Rev: ${MoneyFormatter.format(caseProj.projectedRevenueMinor, currency)}", style = MaterialTheme.typography.labelSmall)
            Text("Net: ${MoneyFormatter.format(caseProj.projectedNetProfitMinor, currency)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            Text("Δ Base: ${MoneyFormatter.format(caseProj.deltaVsBaselineNetMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text("Stock Risk: ${caseProj.stockoutRiskLevel}", style = MaterialTheme.typography.labelSmall)
            caseProj.estimatedPaybackMonths?.let {
                Text("Payback: ${String.format("%.1f", it)} mo", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            }
        }
    }
}

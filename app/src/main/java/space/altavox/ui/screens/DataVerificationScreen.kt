package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import space.altavox.domain.inventory.DataIntegrityEngine
import space.altavox.domain.inventory.DataIntegrityReport
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState

@Composable
fun DataVerificationScreen(state: PosUiState) {
    var report by remember(state.activeBusiness?.id) { mutableStateOf<DataIntegrityReport?>(null) }
    val allowed = state.hasPermission(PosPermission.VIEW_REPORTS) ||
        state.hasPermission(PosPermission.MANAGE_INVENTORY) ||
        state.hasPermission(PosPermission.ACCESS_FINANCIALS)

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("data_verification_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (state.language == "sw") "Uhakiki wa taarifa za biashara" else "Business Data Verification", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (state.language == "sw") "Kagua bidhaa, mauzo, manunuzi, wateja, wasambazaji na daftari kuu kwa makosa yanayoweza kuathiri taarifa." else "Scan products, sales, purchases, customers, suppliers and journal entries for integrity issues.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        if (state.language == "sw") "Ukaguzi huu hausahihishi wala kufuta data. Kagua rekodi husika kabla ya kufanya marekebisho." else "This scan is read-only. It does not edit or delete records; review each affected record before correcting it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            report = DataIntegrityEngine.inspect(
                                state.products, state.sales, state.purchases, state.customers,
                                state.suppliers, state.journalEntries
                            )
                        },
                        enabled = allowed,
                        modifier = Modifier.fillMaxWidth().testTag("run_data_verification")
                    ) { Text(if (state.language == "sw") "Anza uhakiki" else "Run data verification") }
                    if (!allowed) Text("VIEW_REPORTS, MANAGE_INVENTORY or ACCESS_FINANCIALS permission is required.", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        report?.let { result ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (result.passed) "No integrity issues detected" else "Integrity scan results", style = MaterialTheme.typography.titleMedium)
                        Text("Critical: " + result.criticalCount + "   Warnings: " + result.warningCount)
                        Text("Products " + result.productsScanned + " • Sales " + result.salesScanned + " • Purchases " + result.purchasesScanned)
                        Text("Customers " + result.customersScanned + " • Suppliers " + result.suppliersScanned + " • Journals " + result.journalsScanned)
                    }
                }
            }
            items(result.issues, key = { it.entityType + "_" + it.entityId + "_" + it.message }) { issue ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(issue.severity, color = if (issue.severity == "CRITICAL") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary)
                            Text(issue.entityType + " • " + issue.entityId, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(issue.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.FinancialYearClosingEngine
import space.altavox.domain.model.PosPermission
import space.altavox.ui.PosUiState
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun FinancialYearClosingReviewScreen(state: PosUiState) {
    val business = state.activeBusiness
    val zone = remember(business?.timezone) {
        runCatching { ZoneId.of(business?.timezone ?: "Africa/Dar_es_Salaam") }
            .getOrDefault(ZoneId.of("Africa/Dar_es_Salaam"))
    }
    val today = remember(zone) { LocalDate.now(zone) }
    var startDate by remember(business?.id) { mutableStateOf(today.year.toString() + "-01-01") }
    var endDate by remember(business?.id) { mutableStateOf(today.year.toString() + "-12-31") }
    var runReview by remember { mutableStateOf(false) }
    val parsedStart = runCatching { LocalDate.parse(startDate) }.getOrNull()
    val parsedEnd = runCatching { LocalDate.parse(endDate) }.getOrNull()
    val validRange = parsedStart != null && parsedEnd != null && !parsedEnd.isBefore(parsedStart)
    val canReview = state.hasPermission(PosPermission.ACCESS_FINANCIALS) ||
        state.hasPermission(PosPermission.MANAGE_ACCOUNTING)
    val result = if (runReview && validRange) {
        val from = parsedStart!!.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = parsedEnd!!.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        FinancialYearClosingEngine.review(from, until, state.journalEntries, state.ledgerAccounts)
    } else null

    LazyColumn(
        modifier = Modifier.fillMaxWidth().testTag("financial_year_review"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (state.language == "sw") "Mapitio ya kufunga mwaka wa fedha" else "Financial Year Closing Review",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        if (state.language == "sw") "Kagua tarehe, maingizo ya daftari, salio la Debit/Credit na mizania kabla ya kufunga mwaka."
                        else "Validate the period, journal entries, debit/credit totals and balance sheet before a year-end close.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        if (state.language == "sw") "Hii ni hatua ya ukaguzi tu. Haijafunga mwaka, haijazuia miamala ya tarehe zilizopita, wala haijaunda closing journals."
                        else "Pre-close review only: it does not close the year, block backdated transactions, or post closing journals.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = startDate,
                onValueChange = { startDate = it; runReview = false },
                label = { Text(if (state.language == "sw") "Tarehe ya mwanzo (YYYY-MM-DD)" else "Start date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("financial_year_start")
            )
            OutlinedTextField(
                value = endDate,
                onValueChange = { endDate = it; runReview = false },
                label = { Text(if (state.language == "sw") "Tarehe ya mwisho (YYYY-MM-DD)" else "End date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("financial_year_end")
            )
            Button(
                onClick = { runReview = true },
                enabled = canReview && validRange,
                modifier = Modifier.fillMaxWidth().testTag("run_financial_year_review")
            ) { Text(if (state.language == "sw") "Kagua mwaka wa fedha" else "Run year-end checks") }
            if (!canReview) Text("ACCESS_FINANCIALS or MANAGE_ACCOUNTING permission is required.", color = MaterialTheme.colorScheme.error)
            if (!validRange) Text("Enter valid dates in YYYY-MM-DD format; end date must not precede start date.", color = MaterialTheme.colorScheme.error)
        }
        if (result != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Journal entries: " + result.journalEntryCount, style = MaterialTheme.typography.titleMedium)
                        Text("Debits: " + result.debitTotalMinor + " minor units")
                        Text("Credits: " + result.creditTotalMinor + " minor units")
                        Text("Trial Balance difference: " + result.trialBalanceDifferenceMinor)
                        Text("Balance Sheet: " + if (result.balanceSheetBalanced) "BALANCED" else "NOT BALANCED")
                    }
                }
            }
            item {
                result.issues.forEach { issue ->
                    Text("• " + issue, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
            if (result.isReadyForClosing) {
                item {
                    Text(
                        if (state.language == "sw") "Ukaguzi wa msingi umepita. Kufunga rasmi bado kunahitaji ulinzi wa tarehe kwenye seva na closing journals."
                        else "Core checks passed. Formal close still requires server-side period locking and closing journals.",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

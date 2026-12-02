package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.DrawerLedgerComparisonEngine
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.reports.LedgerTableData
import space.altavox.ui.components.ProfessionalLedgerTable
import space.altavox.ui.theme.LocalPosColors

@Composable
fun CashInHandPanel(
    table: LedgerTableData,
    openSession: CashSession?,
    journalEntries: List<JournalEntry>,
    currency: String,
    isSwahili: Boolean,
    exportMessage: String?,
    onExportPdf: () -> Unit,
    onExportCsv: () -> Unit
) {
    val posColors = LocalPosColors.current
    val comparison = remember(openSession, journalEntries) {
        openSession?.let { runCatching { DrawerLedgerComparisonEngine.compare(it, journalEntries) } }
    }
    var query by remember { mutableStateOf("") }
    val visibleRows = remember(table.rows, query) {
        val term = query.trim()
        if (term.isEmpty()) table.rows else table.rows.filter { row ->
            row.any { it.contains(term, ignoreCase = true) }
        }
    }
    var page by remember(table.rows, query) { mutableIntStateOf(0) }
    val pageSize = 40
    val pageCount = ((visibleRows.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    val pageRows = visibleRows.drop(page * pageSize).take(pageSize)

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (isSwahili) "Fedha Taslimu Mkononi" else "Cash in Hand", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(if (isSwahili) "Ledger ya biashara nzima • Akaunti 1010" else "Business-wide ledger • Account 1010", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                    table.kpis.take(3).forEachIndexed { index, (_, value) ->
                        val label = when (index) {
                            0 -> if (isSwahili) "Debit zilizopostiwa" else "Posted debits"
                            1 -> if (isSwahili) "Credit zilizopostiwa" else "Posted credits"
                            else -> if (isSwahili) "Salio la ledger" else "Ledger balance"
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(
                        text = if (openSession == null) {
                            if (isSwahili) "Hakuna droo iliyo wazi kwenye tawi hili." else "No open drawer in the selected branch."
                        } else {
                            val value = MoneyFormatter.format(openSession.expectedClosingMinor, currency)
                            if (isSwahili) "Droo ${openSession.terminalName}: $value (salio linalotarajiwa)" else "Drawer ${openSession.terminalName}: $value (expected balance)"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (openSession != null) {
                        Text(if (isSwahili) "Ulinganisho wa mauzo ya droo" else "Drawer sales comparison", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        comparison?.getOrNull()?.let { result ->
                            val items = listOf(
                                (if (isSwahili) "Mauzo ya droo" else "Drawer cash sales") to openSession.cashSalesMinor,
                                (if (isSwahili) "Mauzo yaliyounganishwa na ledger" else "Linked ledger cash sales") to result.linkedSaleMinor,
                                (if (isSwahili) "Tofauti ya mauzo (droo − ledger)" else "Sales difference (drawer − ledger)") to result.salesDifferenceMinor,
                                (if (isSwahili) "Marejesho yaliyounganishwa na ledger" else "Linked ledger refunds") to result.linkedRefundMinor
                            )
                            items.forEach { (label, amount) ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Text(MoneyFormatter.format(amount, currency), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(if (isSwahili) "Journal zilizounganishwa: ${result.linkedEntries}" else "Linked journals: ${result.linkedEntries}", style = MaterialTheme.typography.bodySmall)
                        } ?: Text(if (isSwahili) "Ulinganisho haupatikani: data si sahihi au imezidi kiwango." else "Comparison unavailable: invalid or out-of-range data.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (isSwahili) "Matokeo ni ya muda na yanategemea journal zilizopakiwa. Rekodi za zamani huenda hazijaunganishwa; hakiki uunganisho na upatikanaji wa data hata tofauti ikiwa sifuri. Marejesho ni sehemu ya cash-out, si tofauti ya mauzo."
                            else "Provisional: based on loaded journals. Older records may be unlinked; verify linkage and data availability even when the difference is zero. Refunds are part of cash-out, not the sales difference.",
                            style = MaterialTheme.typography.bodySmall, color = posColors.mutedText
                        )
                    }
                    Text(
                        if (isSwahili) "Ledger ni ya biashara nzima, si hesabu ya fedha halisi. Opening float na cash in/out za mikono hazipostiwi kwenye ledger; ulinganisho huu si upatanisho kamili wa salio."
                        else "The ledger is business-wide, not a physical cash count. Opening float and manual cash in/out are not posted to the ledger; this is not a full balance reconciliation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportPdf, modifier = Modifier.testTag("cash_in_hand_export_pdf")) { Text("PDF") }
                OutlinedButton(onClick = onExportCsv, modifier = Modifier.testTag("cash_in_hand_export_csv")) { Text("CSV") }
            }
            Text(if (isSwahili) "Export inajumuisha miamala yote, hata unapotafuta." else "Exports include all postings, even when searching.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            exportMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(if (isSwahili) "Tafuta miamala" else "Search transactions") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cash_in_hand_search")
            )
            Text(
                if (isSwahili) "Inaonyesha ${visibleRows.size} kati ya ${table.rows.size}; salio linafuata miamala yote." else "Showing ${visibleRows.size} of ${table.rows.size}; running balances include all postings.",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            if (visibleRows.isEmpty()) {
                Text(if (isSwahili) "Hakuna miamala inayolingana." else "No matching cash postings.", style = MaterialTheme.typography.bodyMedium)
            } else {
                ProfessionalLedgerTable(
                    headers = table.headers,
                    rows = pageRows,
                    totalsRow = if (query.isBlank() && page == pageCount - 1) table.totalsRow else emptyList(),
                    rightAlignedColumns = table.rightAlignedColumns,
                    modifier = Modifier.testTag("cash_in_hand_table")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { page-- }, enabled = page > 0) { Text(if (isSwahili) "Nyuma" else "Previous") }
                    Text("${page + 1} / $pageCount", modifier = Modifier.padding(top = 12.dp))
                    OutlinedButton(onClick = { page++ }, enabled = page + 1 < pageCount) { Text(if (isSwahili) "Mbele" else "Next") }
                }
            }
        }
    }
}

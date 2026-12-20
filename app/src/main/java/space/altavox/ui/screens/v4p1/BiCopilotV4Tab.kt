package space.altavox.ui.screens.v4p1

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import space.altavox.domain.ai.AiBiResponse
import space.altavox.domain.ai.AiOrchestrator
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

private data class CopilotEntry(
    val question: String,
    val response: AiBiResponse? = null,
    val errorNotice: String = ""
)

/**
 * BI Copilot powered strictly by Firebase AI Logic AiOrchestrator
 * (gemini-4-hydrogen + gemini-3.5-flash-lite failover, App Check, zero client API keys, zero fake replies).
 * Displays a deterministic Local Ledger Snapshot strip computed directly from live tenant records.
 */
@Composable
fun BiCopilotV4Tab(state: PosUiState) {
    val posColors = LocalPosColors.current
    val scope = rememberCoroutineScope()
    val orchestrator = remember { AiOrchestrator() }
    val isSw = state.language == "sw"
    val currency = state.activeBusiness?.currency ?: "TZS"

    var question by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<CopilotEntry>() }

    val snapshot = remember(state.sales, state.expenses, state.products, state.customers, state.suppliers, state.branches, state.purchases) {
        val completedSales = state.sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }
        val totalRev = completedSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        val totalCogs = completedSales.sumOf { it.costOfGoodsMinor }
        val gross = totalRev - totalCogs
        val totalExp = state.expenses.sumOf { it.amountMinor }
        val netProfit = gross - totalExp
        val marginPct = if (totalRev > 0L) (gross * 100.0 / totalRev) else 0.0
        val lowStock = state.products.filter { it.isActive && !it.isService && it.stockQty <= it.minStockLevel }
        val totalAr = state.customers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val totalAp = state.suppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val expByCat = state.expenses.groupBy { it.category.ifBlank { "Other" } }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries.sortedByDescending { it.value }.take(4)
        val topDebtors = state.customers.filter { it.outstandingBalanceMinor > 0L }
            .sortedByDescending { it.outstandingBalanceMinor }.take(4)
        val byBranch = completedSales.groupBy { it.branchId.ifBlank { "Main" } }
            .mapValues { (_, list) -> list.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) } }

        object {
            val netRev = totalRev
            val netProf = netProfit
            val ar = totalAr
            val ap = totalAp
            val lowCount = lowStock.size
            val contextText = buildString {
                appendLine("Business: ${state.activeBusiness?.name.orEmpty().ifBlank { "Unknown" }}")
                appendLine("Currency: $currency")
                appendLine("Completed Sales Count: ${completedSales.size}")
                appendLine("Net Revenue: ${MoneyFormatter.format(totalRev, currency)}")
                appendLine("Cost of Goods Sold: ${MoneyFormatter.format(totalCogs, currency)}")
                appendLine("Gross Profit: ${MoneyFormatter.format(gross, currency)} (${"%.1f".format(marginPct)}% margin)")
                appendLine("Operating Expenses: ${MoneyFormatter.format(totalExp, currency)}")
                appendLine("Net Profit (Rev - COGS - Exp): ${MoneyFormatter.format(netProfit, currency)}")
                appendLine("Active Products: ${state.products.count { it.isActive }}")
                appendLine("Low Stock Products Count: ${lowStock.size}")
                appendLine("Customer Receivables (AR): ${MoneyFormatter.format(totalAr, currency)}")
                appendLine("Supplier Payables (AP): ${MoneyFormatter.format(totalAp, currency)}")
                appendLine("Purchase Orders Count: ${state.purchases.size}")
                if (lowStock.isNotEmpty()) {
                    appendLine("Low Stock Sample: ${lowStock.take(5).joinToString { "${it.name} (${it.stockQty})" }}")
                }
                if (expByCat.isNotEmpty()) {
                    appendLine("Top Expense Categories: ${expByCat.joinToString { "${it.key}: ${MoneyFormatter.format(it.value, currency)}" }}")
                }
                if (topDebtors.isNotEmpty()) {
                    appendLine("Top Debtors: ${topDebtors.joinToString { "${it.name}: ${MoneyFormatter.format(it.outstandingBalanceMinor, currency)}" }}")
                }
                if (byBranch.size > 1) {
                    appendLine("Branch Revenue Breakdown: ${byBranch.entries.joinToString { "${it.key}: ${MoneyFormatter.format(it.value, currency)}" }}")
                }
            }
        }
    }

    fun submit(promptText: String) {
        val clean = promptText.trim()
        if (clean.isEmpty() || isLoading) return
        isLoading = true
        scope.launch {
            val result = orchestrator.answerBiQuestion(
                question = clean,
                groundedDataContext = snapshot.contextText,
                language = state.language
            )
            result.onSuccess { res ->
                history.add(0, CopilotEntry(question = clean, response = res))
            }.onFailure { err ->
                history.add(
                    0,
                    CopilotEntry(
                        question = clean,
                        errorNotice = AiOrchestrator.toFriendlyUserNotice(err, state.language) +
                            if (!err.message.isNullOrBlank()) " (${err.message})" else ""
                    )
                )
            }
            isLoading = false
            question = ""
        }
    }

    val presets = if (isSw) {
        listOf(
            "Faida" to "Nimepata faida kiasi gani na margin ikoje?",
            "Stoo ndogo" to "Ni bidhaa zipi zina stock inayokaribia kuisha?",
            "Madeni AR" to "Ni wateja gani wana madeni makubwa na tufanyeje?",
            "Matumizi" to "Chambua makundi makubwa ya matumizi ya biashara."
        )
    } else {
        listOf(
            "Profit & Margin" to "Analyze net profit, COGS, and gross margin.",
            "Low Stock" to "Which products are low on stock and urgent to reorder?",
            "Top Debtors" to "Summarize customer receivables (AR) and top debtors.",
            "Expenses" to "Break down top operating expense categories."
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (isSw) "Muhtasari wa Data Halisi (Local Ledger Snapshot)" else "Local Ledger Snapshot (Verified Tenant Data)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Revenue", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(MoneyFormatter.format(snapshot.netRev, currency), fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Column {
                            Text("Net Profit", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text(MoneyFormatter.format(snapshot.netProf, currency), fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Column {
                            Text("AR / AP / Low", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            Text("${snapshot.lowCount} low", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text("AR: ${MoneyFormatter.format(snapshot.ar, currency)} • AP: ${MoneyFormatter.format(snapshot.ap, currency)}", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMonoFamily, color = posColors.mutedText)
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("BI Copilot (Firebase AI Logic)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        if (isSw) "Inatumia Gemini (gemini-4-hydrogen + fallback gemini-3.5-flash-lite) kupitia App Check bila API key. Majibu yanajengwa kutoka data halisi pekee."
                        else "Uses Gemini via Firebase AI Logic + App Check (no client API key). Numeric-claim guard blocks ungrounded numbers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { (label, prompt) ->
                            AssistChip(onClick = { submit(prompt) }, label = { Text(label) }, enabled = !isLoading)
                        }
                    }
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        label = { Text(if (isSw) "Uliza swali la biashara…" else "Ask a business question…") },
                        modifier = Modifier.fillMaxWidth().testTag("v4_copilot_question_input")
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { submit(question) },
                            enabled = !isLoading && question.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("v4_copilot_ask_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.width(18.dp))
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (isSw) "Uliza Copilot" else "Ask Copilot")
                        }
                        OutlinedButton(
                            onClick = {
                                submit(
                                    if (isSw) "Nipe muhtasari wa mapato, faida halisi, madeni, matumizi na stoo ndogo."
                                    else "Summarize revenue, net profit, receivables, expenses, and urgent low-stock items."
                                )
                            },
                            enabled = !isLoading
                        ) {
                            Text(if (isSw) "Muhtasari" else "Brief")
                        }
                    }
                }
            }
        }

        items(history) { item ->
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (item.response != null) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                )
            ) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Q: ${item.question}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (item.response != null) {
                        Text(item.response.answer, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Formula: ${item.response.calculationNote}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFamily,
                            color = posColors.mutedText
                        )
                        if (item.response.sourceRefs.isNotEmpty()) {
                            Text("Sources: ${item.response.sourceRefs.joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    } else {
                        Text(item.errorNotice, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

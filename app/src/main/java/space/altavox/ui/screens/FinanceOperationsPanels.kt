package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyPaymentsRegisterTab(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    currency: String,
    tz: String,
    viewModel: PosViewModel,
    initialPaymentDirection: String? = null,
    onPaymentDirectionConsumed: () -> Unit = {}
) {
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    var filterDir by remember { mutableStateOf("ALL") }
    var showNewPaymentDir by remember { mutableStateOf(initialPaymentDirection?.takeIf { it == "IN" || it == "OUT" }) }
    LaunchedEffect(Unit) {
        if (initialPaymentDirection != null) onPaymentDirectionConsumed()
    }

    val filtered = remember(suiteState.partyPayments, filterDir) {
        suiteState.partyPayments.filter { filterDir == "ALL" || it.direction == filterDir }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filterDir == "ALL", onClick = { filterDir = "ALL" }, label = { Text("All (${suiteState.partyPayments.size})") })
                FilterChip(selected = filterDir == "IN", onClick = { filterDir = "IN" }, label = { Text(state.strings.paymentIn) })
                FilterChip(selected = filterDir == "OUT", onClick = { filterDir = "OUT" }, label = { Text(state.strings.paymentOut) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { showNewPaymentDir = "IN" },
                modifier = Modifier.testTag("finance_new_payment_in_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(state.strings.paymentIn)
            }
            OutlinedButton(
                onClick = { showNewPaymentDir = "OUT" },
                modifier = Modifier.testTag("finance_new_payment_out_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(state.strings.paymentOut)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { pp ->
                val isIn = pp.direction == "IN"
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("${pp.receiptNumber} • ${pp.partyName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${pp.partyType} • ${pp.method} ${if (pp.referenceNo.isNotBlank()) "Ref:${pp.referenceNo}" else ""} • ${MoneyFormatter.formatTimestamp(pp.createdAt, tz)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${if (isIn) "+" else "-"}${MoneyFormatter.format(pp.amountMinor, currency)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isIn) posColors.success else posColors.danger
                            )
                            PosStatusBadge(
                                label = if (isIn) "IN" else "OUT",
                                foreground = if (isIn) posColors.success else posColors.warning,
                                container = if (isIn) posColors.successContainer else posColors.warningContainer
                            )
                        }
                    }
                }
            }
        }
    }

    showNewPaymentDir?.let { dir ->
        val customers = state.customers
        val suppliers = state.suppliers
        var selectedCust by remember { mutableStateOf<Customer?>(null) }
        var selectedSup by remember { mutableStateOf<Supplier?>(null) }
        var partyQuery by remember { mutableStateOf("") }
        var documentQuery by remember { mutableStateOf("") }
        var amtStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var bankId by remember { mutableStateOf(suiteState.bankAccounts.firstOrNull()?.id.orEmpty()) }
        var refNo by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        val selectedSaleIds = remember(selectedCust?.id, dir) { mutableStateListOf<String>() }
        val selectedPoIds = remember(selectedSup?.id, dir) { mutableStateListOf<String>() }
        val openCustSales = remember(state.sales, selectedCust?.id) {
            state.sales.filter { it.customerId == selectedCust?.id && it.dueAmountMinor > 0L }
        }
        val openSupPos = remember(state.purchases, selectedSup?.id) {
            state.purchases.filter { it.supplierId == selectedSup?.id && it.balanceMinor > 0L }
        }

        AlertDialog(
            onDismissRequest = { showNewPaymentDir = null },
            title = { Text(if (dir == "IN") state.strings.paymentIn else state.strings.paymentOut) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dir == "IN") {
                        Text(if (isSwahili) "Chagua Mteja" else "Select Customer", style = MaterialTheme.typography.labelMedium)
                        if (customers.isEmpty()) Text(if (isSwahili) "Hakuna wateja." else "No customers found.")
                        selectedCust?.let { Text("${if (isSwahili) "Aliyechaguliwa" else "Selected"}: ${it.name}", style = MaterialTheme.typography.bodySmall) }
                        OutlinedTextField(
                            value = partyQuery,
                            onValueChange = { partyQuery = it },
                            label = { Text(if (isSwahili) "Tafuta mteja" else "Search customers") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("payment_party_search")
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            customers.filter { it.name.contains(partyQuery.trim(), ignoreCase = true) }.forEach { c ->
                                FilterChip(
                                    selected = selectedCust?.id == c.id,
                                    onClick = { selectedCust = c },
                                    label = { Text("${c.name} (${MoneyFormatter.format(c.outstandingBalanceMinor, currency)})", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        if (openCustSales.isNotEmpty()) {
                            Text("Link Open Invoices", style = MaterialTheme.typography.labelMedium)
                            OutlinedTextField(
                                value = documentQuery,
                                onValueChange = { documentQuery = it },
                                label = { Text(if (isSwahili) "Tafuta ankara" else "Search invoices") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("payment_document_search")
                            )
                            openCustSales.filter { it.receiptNumber.contains(documentQuery.trim(), ignoreCase = true) }.forEach { sale ->
                                val checked = sale.id in selectedSaleIds
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChecked ->
                                                if (isChecked) selectedSaleIds.add(sale.id) else selectedSaleIds.remove(sale.id)
                                                val sum = openCustSales.filter { it.id in selectedSaleIds }.sumOf { it.dueAmountMinor.coerceAtLeast(0L) }
                                                if (sum > 0L) amtStr = MoneyFormatter.minorToPlainInput(sum, currency)
                                            }
                                        )
                                        Text(sale.receiptNumber, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(MoneyFormatter.format(sale.dueAmountMinor, currency), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    } else {
                        Text(if (isSwahili) "Chagua Msambazaji" else "Select Supplier", style = MaterialTheme.typography.labelMedium)
                        if (suppliers.isEmpty()) Text(if (isSwahili) "Hakuna wasambazaji." else "No suppliers found.")
                        selectedSup?.let { Text("${if (isSwahili) "Aliyechaguliwa" else "Selected"}: ${it.name}", style = MaterialTheme.typography.bodySmall) }
                        OutlinedTextField(
                            value = partyQuery,
                            onValueChange = { partyQuery = it },
                            label = { Text(if (isSwahili) "Tafuta msambazaji" else "Search suppliers") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("payment_party_search")
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suppliers.filter { it.name.contains(partyQuery.trim(), ignoreCase = true) }.forEach { s ->
                                FilterChip(
                                    selected = selectedSup?.id == s.id,
                                    onClick = { selectedSup = s },
                                    label = { Text("${s.name} (${MoneyFormatter.format(s.outstandingBalanceMinor, currency)})", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        if (openSupPos.isNotEmpty()) {
                            Text("Link Unpaid Purchase Bills", style = MaterialTheme.typography.labelMedium)
                            OutlinedTextField(
                                value = documentQuery,
                                onValueChange = { documentQuery = it },
                                label = { Text(if (isSwahili) "Tafuta bili" else "Search purchase bills") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("payment_document_search")
                            )
                            openSupPos.filter { it.poNumber.contains(documentQuery.trim(), ignoreCase = true) || it.invoiceNumber.contains(documentQuery.trim(), ignoreCase = true) }.forEach { po ->
                                val checked = po.id in selectedPoIds
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { isChecked ->
                                                if (isChecked) selectedPoIds.add(po.id) else selectedPoIds.remove(po.id)
                                                val sum = openSupPos.filter { it.id in selectedPoIds }.sumOf { it.balanceMinor.coerceAtLeast(0L) }
                                                if (sum > 0L) amtStr = MoneyFormatter.minorToPlainInput(sum, currency)
                                            }
                                        )
                                        Text(po.poNumber, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(MoneyFormatter.format(po.balanceMinor, currency), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amtStr,
                        onValueChange = { amtStr = it },
                        label = { Text("Amount ($currency)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK_TRANSFER", "MPESA", "CHEQUE").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    if ((method == "BANK_TRANSFER" || method == "CHEQUE") && suiteState.bankAccounts.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suiteState.bankAccounts.forEach { b ->
                                FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                            }
                        }
                    }
                    OutlinedTextField(value = refNo, onValueChange = { refNo = it }, label = { Text("Ref #") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = MoneyFormatter.parseInputToMinor(amtStr, currency)
                val ready = amt > 0L && ((dir == "IN" && selectedCust != null) || (dir == "OUT" && selectedSup != null))
                Button(
                    enabled = ready,
                    onClick = {
                        var rem = amt
                        val allocations = buildList<Map<String, Any>> {
                            if (dir == "IN") {
                                openCustSales.filter { it.id in selectedSaleIds }.forEach { sale ->
                                    if (rem <= 0L) return@forEach
                                    val alloc = minOf(rem, sale.dueAmountMinor.coerceAtLeast(0L))
                                    if (alloc > 0L) {
                                        add(mapOf("invoiceId" to sale.id, "invoiceNumber" to sale.receiptNumber, "amountMinor" to alloc))
                                        rem -= alloc
                                    }
                                }
                            } else {
                                openSupPos.filter { it.id in selectedPoIds }.forEach { po ->
                                    if (rem <= 0L) return@forEach
                                    val alloc = minOf(rem, po.balanceMinor.coerceAtLeast(0L))
                                    if (alloc > 0L) {
                                        add(mapOf("purchaseId" to po.id, "poNumber" to po.poNumber, "amountMinor" to alloc))
                                        rem -= alloc
                                    }
                                }
                            }
                        }
                        if (dir == "IN" && selectedCust != null) {
                            viewModel.suite.recordPartyPayment("IN", "CUSTOMER", selectedCust!!.id, selectedCust!!.name, amt, method, bankId, refNo.trim(), notes = notes.trim(), invoiceAllocations = allocations)
                        } else if (dir == "OUT" && selectedSup != null) {
                            viewModel.suite.recordPartyPayment("OUT", "SUPPLIER", selectedSup!!.id, selectedSup!!.name, amt, method, bankId, refNo.trim(), notes = notes.trim(), invoiceAllocations = allocations)
                        }
                        showNewPaymentDir = null
                    }
                ) { Text("Post") }
            },
            dismissButton = { TextButton(onClick = { showNewPaymentDir = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BankAndContraTab(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    currency: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    var showAddBank by remember { mutableStateOf(false) }
    var contraTarget by remember { mutableStateOf<BankAccount?>(null) }
    var manualEntryTarget by remember { mutableStateOf<BankAccount?>(null) }
    var expandedBankId by remember { mutableStateOf<String?>(null) }

    val totalBankMinor = suiteState.bankAccounts.sumOf { it.balanceMinor }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(state.strings.bankAndContra, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Total Bank Balance: ${MoneyFormatter.format(totalBankMinor, currency)}", style = MaterialTheme.typography.bodySmall, color = posColors.accentBlue)
            }
            Button(
                onClick = { showAddBank = true },
                modifier = Modifier.testTag("add_bank_account_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSwahili) "Ongeza Benki" else "Add Bank")
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (suiteState.bankAccounts.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AccountBalance, contentDescription = null, modifier = Modifier.size(32.dp), tint = posColors.accentBlue)
                            Text(if (isSwahili) "Hakuna akaunti ya benki iliyosajiliwa." else "No bank accounts yet. Add CRDB, NMB, NBC, KCB or Mobile Till bank.")
                        }
                    }
                }
            }
            items(suiteState.bankAccounts, key = { it.id }) { bank ->
                val bankTxs = suiteState.bankTransactions.filter { it.bankAccountId == bank.id }
                val reconciledCount = bankTxs.count { it.reconciled }
                val expanded = expandedBankId == bank.id
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(bank.bankName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${bank.accountName} • Acct: ${bank.accountNumber}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                Text(
                                    "Opening: ${MoneyFormatter.format(bank.openingBalanceMinor, currency)} • ${bankTxs.size} tx ($reconciledCount reconciled)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Text(MoneyFormatter.format(bank.balanceMinor, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = posColors.success)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { contraTarget = bank },
                                modifier = Modifier.testTag("contra_transfer_${bank.id}")
                            ) {
                                Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSwahili) "Hamisha (Contra)" else "Contra")
                            }
                            OutlinedButton(
                                onClick = { manualEntryTarget = bank },
                                modifier = Modifier.testTag("manual_bank_entry_${bank.id}")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Bank Entry")
                            }
                            TextButton(
                                onClick = { expandedBankId = if (expanded) null else bank.id },
                                modifier = Modifier.testTag("toggle_bank_reconcile_${bank.id}")
                            ) {
                                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Statement & Reconcile (${bankTxs.size})")
                            }
                        }
                        if (expanded) {
                            HorizontalDivider()
                            var stmtBalanceInput by remember(bank.id) {
                                mutableStateOf(MoneyFormatter.minorToPlainInput(bank.balanceMinor, currency))
                            }
                            val stmtBalanceMinor = MoneyFormatter.parseInputToMinor(stmtBalanceInput, currency)
                            val recon = AccountingEngine.summarizeBankReconciliation(
                                bookBalanceMinor = bank.balanceMinor,
                                statementBalanceMinor = stmtBalanceMinor,
                                transactions = bankTxs
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isSwahili) "Uoanishaji wa Taarifa ya Benki" else "Statement Reconciliation",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Box(modifier = Modifier.testTag("bank_reconcile_matched_badge_${bank.id}")) {
                                            PosStatusBadge(
                                                label = if (recon.isMatched) "MATCHED" else "DIFF ${MoneyFormatter.format(recon.differenceMinor, currency)}",
                                                foreground = if (recon.isMatched) posColors.success else posColors.warning,
                                                container = if (recon.isMatched) posColors.successContainer else posColors.warningContainer
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = stmtBalanceInput,
                                        onValueChange = { stmtBalanceInput = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '-' } },
                                        label = { Text(if (isSwahili) "Salio la Taarifa ya Benki ($currency)" else "Bank Statement Closing Balance ($currency)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("bank_statement_balance_input_${bank.id}")
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "Unrec. Deposits: -${MoneyFormatter.format(recon.unreconciledDepositsMinor, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                        Text(
                                            "Unrec. Withdrawals: +${MoneyFormatter.format(recon.unreconciledWithdrawalsMinor, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    Text(
                                        "Cleared Expect: ${MoneyFormatter.format(recon.expectedStatementBalanceMinor, currency)} • Variance: ${MoneyFormatter.format(recon.differenceMinor, currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (recon.isMatched) posColors.success else posColors.danger
                                    )
                                }
                            }
                            if (bankTxs.isEmpty()) {
                                Text("No bank transactions recorded yet for ${bank.bankName}.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            } else {
                                bankTxs.take(25).forEach { tx ->
                                    val isCredit = tx.type in listOf("OPENING", "DEPOSIT", "TRANSFER_IN", "PAYMENT_IN", "CHEQUE_CLEAR")
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Checkbox(
                                                checked = tx.reconciled,
                                                onCheckedChange = { checked ->
                                                    viewModel.suite.toggleBankTransactionReconciled(tx.id, checked)
                                                },
                                                modifier = Modifier.testTag("bank_tx_reconcile_checkbox_${tx.id}")
                                            )
                                            Column {
                                                Text("${tx.type} ${if (tx.referenceNo.isNotBlank()) "• ${tx.referenceNo}" else ""}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                                if (tx.description.isNotBlank()) {
                                                    Text(tx.description, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${if (isCredit) "+" else "-"}${MoneyFormatter.format(tx.amountMinor, currency)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isCredit) posColors.success else posColors.danger
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddBank) {
        var bankName by remember { mutableStateOf("") }
        var acctName by remember { mutableStateOf("") }
        var acctNum by remember { mutableStateOf("") }
        var branchName by remember { mutableStateOf("") }
        var openBalStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddBank = false },
            title = { Text("Add Bank Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name (e.g. CRDB)*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = acctName, onValueChange = { acctName = it }, label = { Text("Account Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = acctNum, onValueChange = { acctNum = it }, label = { Text("Account Number*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = branchName, onValueChange = { branchName = it }, label = { Text("Branch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = openBalStr, onValueChange = { openBalStr = it }, label = { Text("Opening Balance ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = bankName.isNotBlank() && acctName.isNotBlank() && acctNum.isNotBlank(),
                    onClick = {
                        val openingMinor = MoneyFormatter.parseInputToMinor(openBalStr, currency)
                        viewModel.suite.saveBankAccount(
                            BankAccount(
                                bankName = bankName.trim(),
                                accountName = acctName.trim(),
                                accountNumber = acctNum.trim(),
                                branchName = branchName.trim(),
                                openingBalanceMinor = openingMinor,
                                balanceMinor = openingMinor,
                                isDefault = suiteState.bankAccounts.isEmpty()
                            )
                        )
                        showAddBank = false
                    }
                ) { Text("Save Bank") }
            },
            dismissButton = { TextButton(onClick = { showAddBank = false }) { Text("Cancel") } }
        )
    }

    manualEntryTarget?.let { bank ->
        var txType by remember { mutableStateOf("DEPOSIT") }
        var amtStr by remember { mutableStateOf("") }
        var refNo by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        val amtMinor = MoneyFormatter.parseInputToMinor(amtStr, currency)
        AlertDialog(
            onDismissRequest = { manualEntryTarget = null },
            title = { Text("Bank Entry • ${bank.bankName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = txType == "DEPOSIT", onClick = { txType = "DEPOSIT" }, label = { Text("Deposit (+)") })
                        FilterChip(selected = txType == "WITHDRAWAL", onClick = { txType = "WITHDRAWAL" }, label = { Text("Withdrawal (-)") })
                    }
                    OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Amount ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = refNo, onValueChange = { refNo = it }, label = { Text("Reference / Slip #") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = amtMinor > 0L,
                    onClick = {
                        viewModel.suite.recordManualBankTransaction(bank, txType, amtMinor, refNo.trim(), desc.trim())
                        manualEntryTarget = null
                    }
                ) { Text("Post Entry") }
            },
            dismissButton = { TextButton(onClick = { manualEntryTarget = null }) { Text("Cancel") } }
        )
    }

    contraTarget?.let { bank ->
        var fromCashToBank by remember { mutableStateOf(true) }
        var amtStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { contraTarget = null },
            title = { Text("Contra Transfer • ${bank.bankName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = fromCashToBank, onClick = { fromCashToBank = true }, label = { Text("Cash Deposit -> Bank") })
                        FilterChip(selected = !fromCashToBank, onClick = { fromCashToBank = false }, label = { Text("Cash Withdrawal <- Bank") })
                    }
                    OutlinedTextField(
                        value = amtStr,
                        onValueChange = { amtStr = it },
                        label = { Text("Transfer Amount ($currency)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val amt = MoneyFormatter.parseInputToMinor(amtStr, currency)
                Button(
                    enabled = amt > 0L,
                    onClick = {
                        viewModel.suite.recordContraTransfer(bank, fromCashToBank, amt)
                        contraTarget = null
                    }
                ) { Text("Post Contra") }
            },
            dismissButton = { TextButton(onClick = { contraTarget = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChequesRegisterTab(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    currency: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    var showNewCheque by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf<ChequeEntry?>(null) }
    var statusFilter by remember { mutableStateOf("ALL") }

    val pendingTotal = remember(suiteState.chequeEntries) {
        suiteState.chequeEntries.filter { it.status == "PENDING" }.sumOf { it.amountMinor }
    }
    val clearedTotal = remember(suiteState.chequeEntries) {
        suiteState.chequeEntries.filter { it.status == "CLEARED" }.sumOf { it.amountMinor }
    }
    val filteredCheques = remember(suiteState.chequeEntries, statusFilter) {
        suiteState.chequeEntries.filter { statusFilter == "ALL" || it.status == statusFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${state.strings.cheques} (${suiteState.chequeEntries.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Pending: ${MoneyFormatter.format(pendingTotal, currency)} • Cleared: ${MoneyFormatter.format(clearedTotal, currency)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
            Button(onClick = { showNewCheque = true }, modifier = Modifier.testTag("add_cheque_button")) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSw) "Rekodi Hundi" else "Record Cheque")
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("ALL", "PENDING", "CLEARED", "BOUNCED").forEach { st ->
                val count = if (st == "ALL") suiteState.chequeEntries.size else suiteState.chequeEntries.count { it.status == st }
                FilterChip(
                    selected = statusFilter == st,
                    onClick = { statusFilter = st },
                    label = { Text("$st ($count)", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("cheque_filter_$st")
                )
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filteredCheques, key = { it.id }) { chq ->
                val badgeColors = when (chq.status) {
                    "CLEARED" -> posColors.success to posColors.successContainer
                    "BOUNCED" -> posColors.danger to posColors.dangerContainer
                    else -> posColors.warning to posColors.warningContainer
                }
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Cheque #${chq.chequeNumber} • ${chq.partyName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text("${chq.direction} • ${chq.bankName} • Due: ${chq.dueDateIso.ifBlank { "Open" }}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            PosStatusBadge(label = chq.status, foreground = badgeColors.first, container = badgeColors.second)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(MoneyFormatter.format(chq.amountMinor, currency), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (chq.status == "PENDING") {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = { clearTarget = chq }, modifier = Modifier.testTag("clear_cheque_${chq.chequeNumber}")) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear")
                                    }
                                    OutlinedButton(onClick = { viewModel.suite.updateChequeStatus(chq, "BOUNCED", chq.bankAccountId) }) {
                                        Text("Bounce", color = posColors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCheque) {
        var chqNum by remember { mutableStateOf("") }
        var direction by remember { mutableStateOf("RECEIVED") }
        var partyName by remember { mutableStateOf("") }
        var bankName by remember { mutableStateOf("") }
        var dueDate by remember { mutableStateOf("") }
        var amtStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewCheque = false },
            title = { Text("Record Cheque") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = direction == "RECEIVED", onClick = { direction = "RECEIVED" }, label = { Text("Received (Customer)") })
                        FilterChip(selected = direction == "ISSUED", onClick = { direction = "ISSUED" }, label = { Text("Issued (Supplier)") })
                    }
                    OutlinedTextField(value = chqNum, onValueChange = { chqNum = it }, label = { Text("Cheque Number*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = partyName, onValueChange = { partyName = it }, label = { Text("Party Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Drawee Bank") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Amount ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Cheque Date YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = MoneyFormatter.parseInputToMinor(amtStr, currency)
                Button(
                    enabled = chqNum.isNotBlank() && partyName.isNotBlank() && amt > 0L,
                    onClick = {
                        viewModel.suite.recordCheque(
                            ChequeEntry(
                                chequeNumber = chqNum.trim(),
                                direction = direction,
                                partyName = partyName.trim(),
                                bankName = bankName.trim(),
                                dueDateIso = dueDate.trim(),
                                amountMinor = amt
                            )
                        )
                        showNewCheque = false
                    }
                ) { Text("Save Cheque") }
            },
            dismissButton = { TextButton(onClick = { showNewCheque = false }) { Text("Cancel") } }
        )
    }

    clearTarget?.let { chq ->
        var selectedBankId by remember { mutableStateOf(suiteState.bankAccounts.firstOrNull()?.id.orEmpty()) }
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            title = { Text("Clear Cheque #${chq.chequeNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Amount: ${MoneyFormatter.format(chq.amountMinor, currency)}")
                    if (suiteState.bankAccounts.isNotEmpty()) {
                        Text("Deposit / Clear via Bank Account", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suiteState.bankAccounts.forEach { bank ->
                                FilterChip(selected = selectedBankId == bank.id, onClick = { selectedBankId = bank.id }, label = { Text(bank.bankName) })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.suite.updateChequeStatus(chq, "CLEARED", selectedBankId)
                    clearTarget = null
                }) { Text("Confirm Cleared") }
            },
            dismissButton = { TextButton(onClick = { clearTarget = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OtherIncomeTab(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    currency: String,
    tz: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    val totalOther = suiteState.otherIncomes.sumOf { it.amountMinor }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(state.strings.otherIncome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Total Non-Sales Income: ${MoneyFormatter.format(totalOther, currency)}", style = MaterialTheme.typography.bodySmall, color = posColors.success)
            }
            Button(onClick = { showAddDialog = true }, modifier = Modifier.testTag("add_other_income_button")) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Record Income")
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(suiteState.otherIncomes, key = { it.id }) { inc ->
                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(inc.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("${inc.category} • ${inc.paymentMethod} • ${MoneyFormatter.formatTimestamp(inc.createdAt, tz)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                        Text("+${MoneyFormatter.format(inc.amountMinor, currency)}", style = MaterialTheme.typography.titleSmall, color = posColors.success, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Commission") }
        var amtStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var bankId by remember { mutableStateOf(suiteState.bankAccounts.firstOrNull()?.id.orEmpty()) }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Record Other Income") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category (Rent/Commission/Interest)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Amount ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK_TRANSFER", "MPESA").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    if (method == "BANK_TRANSFER" && suiteState.bankAccounts.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suiteState.bankAccounts.forEach { b ->
                                FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                            }
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val amt = MoneyFormatter.parseInputToMinor(amtStr, currency)
                Button(
                    enabled = title.isNotBlank() && amt > 0L,
                    onClick = {
                        viewModel.suite.recordOtherIncome(
                            OtherIncome(
                                title = title.trim(),
                                category = category.trim().ifBlank { "Other" },
                                amountMinor = amt,
                                paymentMethod = method,
                                bankAccountId = if (method == "BANK_TRANSFER") bankId else "",
                                notes = notes.trim()
                            )
                        )
                        showAddDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoansAndEmiTab(
    state: PosUiState,
    suiteState: BusinessSuiteUiState,
    currency: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    var showAddLoan by remember { mutableStateOf(false) }
    var payEmiTarget by remember { mutableStateOf<Triple<LoanAccount, Int?, Pair<Long, Long>>?>(null) }
    var expandedLoanId by remember { mutableStateOf<String?>(null) }

    val activeLoans = suiteState.loanAccounts.filter { it.status == "ACTIVE" }
    val takenOutstanding = suiteState.loanAccounts.filter { it.direction != "GIVEN" }.sumOf { it.outstandingMinor }
    val givenOutstanding = suiteState.loanAccounts.filter { it.direction == "GIVEN" }.sumOf { it.outstandingMinor }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isSw) "Mikopo & Marejesho (EMI)" else "Loans & EMIs (${activeLoans.size} active)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Taken Due: ${MoneyFormatter.format(takenOutstanding, currency)} • Given Receivable: ${MoneyFormatter.format(givenOutstanding, currency)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.warning
                )
            }
            Button(onClick = { showAddLoan = true }, modifier = Modifier.testTag("add_loan_account_button")) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSw) "Mkopo Mpya" else "Add Loan")
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (suiteState.loanAccounts.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AccountBalance, contentDescription = null, modifier = Modifier.size(32.dp), tint = posColors.accentBlue)
                            Text(
                                if (isSw) "Hakuna mikopo iliyosajiliwa. Rekodi mikopo ya biashara ili kufuatilia riba na marejesho ya EMI." else "No loan accounts yet. Track loans taken or given, interest schedules, and EMI repayments directly in GL."
                            )
                        }
                    }
                }
            }
            items(suiteState.loanAccounts, key = { it.id }) { loan ->
                val isGiven = loan.direction == "GIVEN"
                val expanded = expandedLoanId == loan.id
                val badgeColors = if (loan.status == "CLOSED") {
                    posColors.success to posColors.successContainer
                } else {
                    posColors.warning to posColors.warningContainer
                }
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(loan.accountName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${if (isGiven) "Borrower" else "Lender"}: ${loan.lenderName} • ${loan.tenureMonths}m @ ${String.format("%.2f%%", loan.interestRateBps / 100.0)}" +
                                        if (loan.dueDateIso.isNotBlank()) " • Due: ${loan.dueDateIso}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PosStatusBadge(
                                    label = if (isGiven) "GIVEN" else "TAKEN",
                                    foreground = posColors.accentBlue,
                                    container = MaterialTheme.colorScheme.primaryContainer
                                )
                                PosStatusBadge(label = loan.status, foreground = badgeColors.first, container = badgeColors.second)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Principal: ${MoneyFormatter.format(loan.principalMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                "Outstanding: ${MoneyFormatter.format(loan.outstandingMinor, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = if (loan.outstandingMinor > 0L) (if (isGiven) posColors.accentBlue else posColors.danger) else posColors.success
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "EMI: ${MoneyFormatter.format(loan.emiMinor, currency)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = posColors.accentBlue
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (loan.installments.isNotEmpty()) {
                                    TextButton(onClick = { expandedLoanId = if (expanded) null else loan.id }) {
                                        Text("Schedule (${loan.installments.size})")
                                    }
                                }
                                if (loan.status == "ACTIVE" && loan.outstandingMinor > 0L) {
                                    Button(
                                        onClick = {
                                            val defaultPrincipal = loan.emiMinor.coerceAtMost(loan.outstandingMinor)
                                            payEmiTarget = Triple(loan, null, defaultPrincipal to 0L)
                                        },
                                        modifier = Modifier.testTag("pay_emi_button_${loan.id}")
                                    ) {
                                        Text(if (isGiven) "Collect EMI" else if (isSw) "Lipa EMI" else "Pay EMI")
                                    }
                                }
                            }
                        }
                        if (expanded && loan.installments.isNotEmpty()) {
                            HorizontalDivider()
                            loan.installments.forEach { inst ->
                                val num = (inst["installmentNumber"] as? Number)?.toInt() ?: 0
                                val due = inst["dueDateIso"] as? String ?: ""
                                val pMinor = (inst["principalMinor"] as? Number)?.toLong() ?: 0L
                                val iMinor = (inst["interestMinor"] as? Number)?.toLong() ?: 0L
                                val status = inst["status"] as? String ?: "PENDING"
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("#$num • Due $due • $status", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "P: ${MoneyFormatter.format(pMinor, currency)} + I: ${MoneyFormatter.format(iMinor, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText
                                        )
                                    }
                                    if (status != "PAID" && loan.status == "ACTIVE") {
                                        OutlinedButton(onClick = { payEmiTarget = Triple(loan, num, pMinor to iMinor) }) {
                                            Text(if (isGiven) "Collect" else "Pay")
                                        }
                                    } else {
                                        PosStatusBadge(label = status, foreground = posColors.success, container = posColors.successContainer)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLoan) {
        var direction by remember { mutableStateOf("TAKEN") }
        var acctName by remember { mutableStateOf("") }
        var lender by remember { mutableStateOf("") }
        var principalStr by remember { mutableStateOf("") }
        var rateStr by remember { mutableStateOf("12.0") }
        var tenureStr by remember { mutableStateOf("12") }
        var emiStr by remember { mutableStateOf("") }
        var dueDate by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLoan = false },
            title = { Text(if (isSw) "Sajili Akaunti ya Mkopo" else "Add Loan Account") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = direction == "TAKEN", onClick = { direction = "TAKEN" }, label = { Text("Loan Taken (Liability)") })
                        FilterChip(selected = direction == "GIVEN", onClick = { direction = "GIVEN" }, label = { Text("Loan Given (Asset)") })
                    }
                    OutlinedTextField(value = acctName, onValueChange = { acctName = it }, label = { Text("Loan Name (e.g. Working Capital)*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = lender, onValueChange = { lender = it }, label = { Text(if (direction == "GIVEN") "Borrower Name*" else "Lender / Bank*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = principalStr, onValueChange = { principalStr = it }, label = { Text("Principal Amount ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = rateStr, onValueChange = { rateStr = it }, label = { Text("Interest % p.a.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = tenureStr, onValueChange = { tenureStr = it.filter { ch -> ch.isDigit() } }, label = { Text("Tenure (Months)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = emiStr, onValueChange = { emiStr = it }, label = { Text("Monthly EMI (blank = auto)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Start/Due YYYY-MM-DD") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                val principal = MoneyFormatter.parseInputToMinor(principalStr, currency)
                Button(
                    enabled = acctName.isNotBlank() && lender.isNotBlank() && principal > 0L,
                    onClick = {
                        val rateBps = ((rateStr.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceAtLeast(0L)
                        val tenureMonths = (tenureStr.toLongOrNull() ?: 12L).coerceIn(1L, 360L)
                        val emi = MoneyFormatter.parseInputToMinor(emiStr, currency)
                        viewModel.suite.saveLoanAccount(
                            LoanAccount(
                                direction = direction,
                                accountName = acctName.trim(),
                                lenderName = lender.trim(),
                                principalMinor = principal,
                                outstandingMinor = principal,
                                interestRateBps = rateBps,
                                tenureMonths = tenureMonths,
                                emiMinor = emi,
                                startDateIso = dueDate.trim(),
                                dueDateIso = dueDate.trim(),
                                notes = notes.trim(),
                                status = "ACTIVE"
                            )
                        )
                        showAddLoan = false
                    },
                    modifier = Modifier.testTag("save_loan_confirm_button")
                ) { Text("Save Loan") }
            },
            dismissButton = { TextButton(onClick = { showAddLoan = false }) { Text("Cancel") } }
        )
    }

    payEmiTarget?.let { (loan, instNum, defaultSplit) ->
        var principalPaidStr by remember(loan.id, instNum) {
            mutableStateOf(
                if (defaultSplit.first > 0L) MoneyFormatter.minorToPlainInput(defaultSplit.first, currency) else ""
            )
        }
        var interestPaidStr by remember(loan.id, instNum) {
            mutableStateOf(
                if (defaultSplit.second > 0L) MoneyFormatter.minorToPlainInput(defaultSplit.second, currency) else "0"
            )
        }
        var method by remember { mutableStateOf("CASH") }
        var bankId by remember { mutableStateOf(suiteState.bankAccounts.firstOrNull()?.id.orEmpty()) }
        val isGiven = loan.direction == "GIVEN"
        AlertDialog(
            onDismissRequest = { payEmiTarget = null },
            title = { Text("${if (isGiven) "Collect EMI" else "Pay EMI"}${if (instNum != null) " #$instNum" else ""} • ${loan.accountName}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Outstanding: ${MoneyFormatter.format(loan.outstandingMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = principalPaidStr,
                        onValueChange = { principalPaidStr = it },
                        label = { Text("Principal ($currency)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = interestPaidStr,
                        onValueChange = { interestPaidStr = it },
                        label = { Text("Interest ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK_TRANSFER").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    if (method == "BANK_TRANSFER" && suiteState.bankAccounts.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suiteState.bankAccounts.forEach { b ->
                                FilterChip(selected = bankId == b.id, onClick = { bankId = b.id }, label = { Text(b.bankName) })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                val pMinor = MoneyFormatter.parseInputToMinor(principalPaidStr, currency)
                val iMinor = MoneyFormatter.parseInputToMinor(interestPaidStr, currency)
                Button(
                    enabled = (pMinor > 0L || iMinor > 0L),
                    onClick = {
                        viewModel.suite.recordLoanRepayment(
                            loan = loan,
                            principalPaidMinor = pMinor,
                            interestPaidMinor = iMinor,
                            method = method,
                            bankAccountId = if (method == "BANK_TRANSFER") bankId else "",
                            installmentNumber = instNum
                        )
                        payEmiTarget = null
                    },
                    modifier = Modifier.testTag("confirm_pay_emi_button")
                ) { Text(if (isGiven) "Post Collection" else "Post Repayment") }
            },
            dismissButton = { TextButton(onClick = { payEmiTarget = null }) { Text("Cancel") } }
        )
    }
}


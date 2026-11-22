package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.BankAccount
import com.example.domain.model.ChequeEntry
import com.example.domain.model.OtherIncome
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.VyaparUiState
import com.example.ui.components.PosStatusBadge
import com.example.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyPaymentsRegisterTab(
    state: PosUiState,
    vyaparState: VyaparUiState,
    currency: String,
    tz: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    var filterDir by remember { mutableStateOf("ALL") }
    var showNewPaymentDir by remember { mutableStateOf<String?>(null) }

    val filtered = remember(vyaparState.partyPayments, filterDir) {
        vyaparState.partyPayments.filter { filterDir == "ALL" || it.direction == filterDir }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filterDir == "ALL", onClick = { filterDir = "ALL" }, label = { Text("All (${vyaparState.partyPayments.size})") })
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
        var selectedCust by remember { mutableStateOf(customers.firstOrNull()) }
        var selectedSup by remember { mutableStateOf(suppliers.firstOrNull()) }
        var amtStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var bankId by remember { mutableStateOf(vyaparState.bankAccounts.firstOrNull()?.id.orEmpty()) }
        var refNo by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNewPaymentDir = null },
            title = { Text(if (dir == "IN") state.strings.paymentIn else state.strings.paymentOut) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dir == "IN") {
                        Text(if (isSwahili) "Chagua Mteja" else "Select Customer", style = MaterialTheme.typography.labelMedium)
                        if (customers.isEmpty()) Text("No customers found.")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            customers.take(10).forEach { c ->
                                FilterChip(
                                    selected = selectedCust?.id == c.id,
                                    onClick = { selectedCust = c },
                                    label = { Text("${c.name} (${MoneyFormatter.format(c.outstandingBalanceMinor, currency)})", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    } else {
                        Text(if (isSwahili) "Chagua Msambazaji" else "Select Supplier", style = MaterialTheme.typography.labelMedium)
                        if (suppliers.isEmpty()) Text("No suppliers found.")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            suppliers.take(10).forEach { s ->
                                FilterChip(
                                    selected = selectedSup?.id == s.id,
                                    onClick = { selectedSup = s },
                                    label = { Text("${s.name} (${MoneyFormatter.format(s.outstandingBalanceMinor, currency)})", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amtStr,
                        onValueChange = { amtStr = it },
                        label = { Text("Amount ($currency)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK_TRANSFER", "MPESA", "CHEQUE").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m, style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    if ((method == "BANK_TRANSFER" || method == "CHEQUE") && vyaparState.bankAccounts.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            vyaparState.bankAccounts.forEach { b ->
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
                        if (dir == "IN" && selectedCust != null) {
                            viewModel.vyapar.recordPartyPayment("IN", "CUSTOMER", selectedCust!!.id, selectedCust!!.name, amt, method, bankId, refNo.trim(), notes = notes.trim())
                        } else if (dir == "OUT" && selectedSup != null) {
                            viewModel.vyapar.recordPartyPayment("OUT", "SUPPLIER", selectedSup!!.id, selectedSup!!.name, amt, method, bankId, refNo.trim(), notes = notes.trim())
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
    vyaparState: VyaparUiState,
    currency: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"
    var showAddBank by remember { mutableStateOf(false) }
    var contraTarget by remember { mutableStateOf<BankAccount?>(null) }

    val totalBankMinor = vyaparState.bankAccounts.sumOf { it.balanceMinor }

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
            if (vyaparState.bankAccounts.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.AccountBalance, contentDescription = null, modifier = Modifier.size(32.dp), tint = posColors.accentBlue)
                            Text(if (isSwahili) "Hakuna akaunti ya benki iliyosajiliwa." else "No bank accounts yet. Add CRDB, NMB, NBC, KCB or Mobile Till bank.")
                        }
                    }
                }
            }
            items(vyaparState.bankAccounts, key = { it.id }) { bank ->
                Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(bank.bankName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${bank.accountName} • Acct: ${bank.accountNumber}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            Text(MoneyFormatter.format(bank.balanceMinor, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = posColors.success)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { contraTarget = bank },
                                modifier = Modifier.testTag("contra_transfer_${bank.id}")
                            ) {
                                Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSwahili) "Hamisha (Contra)" else "Cash <-> Bank Contra")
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
                    OutlinedTextField(value = openBalStr, onValueChange = { openBalStr = it }, label = { Text("Opening Balance ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = bankName.isNotBlank() && acctName.isNotBlank() && acctNum.isNotBlank(),
                    onClick = {
                        viewModel.vyapar.saveBankAccount(
                            BankAccount(
                                bankName = bankName.trim(),
                                accountName = acctName.trim(),
                                accountNumber = acctNum.trim(),
                                branchName = branchName.trim(),
                                balanceMinor = MoneyFormatter.parseInputToMinor(openBalStr, currency),
                                isDefault = vyaparState.bankAccounts.isEmpty()
                            )
                        )
                        showAddBank = false
                    }
                ) { Text("Save Bank") }
            },
            dismissButton = { TextButton(onClick = { showAddBank = false }) { Text("Cancel") } }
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
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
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
                        viewModel.vyapar.recordContraTransfer(bank, fromCashToBank, amt)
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
    vyaparState: VyaparUiState,
    currency: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    var showNewCheque by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf<ChequeEntry?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("${state.strings.cheques} (${vyaparState.chequeEntries.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(onClick = { showNewCheque = true }, modifier = Modifier.testTag("add_cheque_button")) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Record Cheque")
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(vyaparState.chequeEntries, key = { it.id }) { chq ->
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
                                    OutlinedButton(onClick = { viewModel.vyapar.updateChequeStatus(chq, "BOUNCED", chq.bankAccountId) }) {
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
                        viewModel.vyapar.recordCheque(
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
        var selectedBankId by remember { mutableStateOf(vyaparState.bankAccounts.firstOrNull()?.id.orEmpty()) }
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            title = { Text("Clear Cheque #${chq.chequeNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Amount: ${MoneyFormatter.format(chq.amountMinor, currency)}")
                    if (vyaparState.bankAccounts.isNotEmpty()) {
                        Text("Deposit / Clear via Bank Account", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            vyaparState.bankAccounts.forEach { bank ->
                                FilterChip(selected = selectedBankId == bank.id, onClick = { selectedBankId = bank.id }, label = { Text(bank.bankName) })
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.vyapar.updateChequeStatus(chq, "CLEARED", selectedBankId)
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
    vyaparState: VyaparUiState,
    currency: String,
    tz: String,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    val totalOther = vyaparState.otherIncomes.sumOf { it.amountMinor }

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
            items(vyaparState.otherIncomes, key = { it.id }) { inc ->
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
        var bankId by remember { mutableStateOf(vyaparState.bankAccounts.firstOrNull()?.id.orEmpty()) }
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
                    if (method == "BANK_TRANSFER" && vyaparState.bankAccounts.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            vyaparState.bankAccounts.forEach { b ->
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
                        viewModel.vyapar.recordOtherIncome(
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

package com.example.ui.screens

import java.util.TimeZone
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.domain.finance.MoneyFormatter
import com.example.ui.components.PosPageHeader
import com.example.ui.components.PosStatusBadge
import com.example.domain.finance.PosCalculator
import com.example.domain.model.PaymentRecord
import com.example.domain.model.PosPermission
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.theme.LocalPosColors

@Composable
fun FinanceScreen(
    state: PosUiState,
    viewModel: PosViewModel
) {
    val posColors = LocalPosColors.current
    if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Access Denied", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("ACCESS_FINANCIALS permission is required for Cash Drawer & Accounting.", color = posColors.mutedText)
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showOpenDrawer by remember { mutableStateOf(false) }
    var showCloseDrawer by remember { mutableStateOf(false) }
    var cashInOutMode by remember { mutableStateOf<Boolean?>(null) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var reconcileTarget by remember { mutableStateOf<PaymentRecord?>(null) }

    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone?.takeIf { it.isNotBlank() } ?: TimeZone.getDefault().id
    val openSession = state.openCashSession

    Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("BUSINESS CONTROL", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue, fontWeight = FontWeight.Bold)
            PosPageHeader(
                title = state.strings.finance,
                subtitle = if (state.language == "sw") "Usimamizi wa fedha, malipo na kumbukumbu za kifedha" else "Cash management, payments and financial records"
            )
        }
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text(state.strings.cashDrawer) })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("${state.strings.expenses} (${state.expenses.size})") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Payments (${state.payments.size})") })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("P&L & Tax") })
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Ledger (${state.journalEntries.size})") })
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (openSession == null) {
                                    Text("No Open Cash Drawer Session", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("Open a shift drawer with an opening float to track cash sales, cash in/out, and closing variance.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                    Button(onClick = { showOpenDrawer = true }, modifier = Modifier.testTag("open_drawer_button")) {
                                        Icon(Icons.Filled.LockOpen, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Cash Drawer")
                                    }
                                } else {
                                    val expected = openSession.openingBalanceMinor + openSession.cashSalesMinor + openSession.cashInMinor - openSession.cashOutMinor
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Active Drawer: ${openSession.terminalName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        PosStatusBadge(
                                            label = "OPEN",
                                            foreground = posColors.success,
                                            container = posColors.successContainer
                                        )
                                    }
                                    Text("Cashier: ${openSession.cashierName} • Opened ${MoneyFormatter.formatTimestamp(openSession.createdAt, tz, state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    HorizontalDivider()
                                    FinanceLine("Opening Float", MoneyFormatter.format(openSession.openingBalanceMinor, currency))
                                    FinanceLine("Cash Sales", MoneyFormatter.format(openSession.cashSalesMinor, currency))
                                    FinanceLine("Cash In", MoneyFormatter.format(openSession.cashInMinor, currency))
                                    FinanceLine("Cash Out", "-${MoneyFormatter.format(openSession.cashOutMinor, currency)}")
                                    FinanceLine("Expected Drawer Balance", MoneyFormatter.format(expected, currency), bold = true)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { cashInOutMode = true }) { Text("Cash In") }
                                        OutlinedButton(onClick = { cashInOutMode = false }) { Text("Cash Out") }
                                        Button(onClick = { showCloseDrawer = true }) { Text("Close & Reconcile") }
                                    }
                                }
                            }
                        }
                    }

                    items(state.cashSessions.filter { it.status == "CLOSED" }, key = { it.id }) { cs ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${cs.terminalName} • ${cs.cashierName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = "Variance: ${MoneyFormatter.format(cs.varianceMinor, currency)}",
                                        color = if (cs.varianceMinor == 0L) posColors.success else posColors.warning,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                Text("Expected ${MoneyFormatter.format(cs.expectedClosingMinor, currency)} • Actual ${MoneyFormatter.format(cs.actualClosingMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                        }
                    }
                }
            }
            1 -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Total Expenses: ${MoneyFormatter.format(state.dashboard.totalExpensesMinor, currency)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Button(onClick = { showExpenseDialog = true }, modifier = Modifier.testTag("record_expense_button")) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Record Expense")
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.expenses, key = { it.id }) { exp ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(exp.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${exp.category} • ${exp.paymentMethod} • ${MoneyFormatter.formatTimestamp(exp.createdAt, tz, state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(MoneyFormatter.format(exp.amountMinor, currency), style = MaterialTheme.typography.titleSmall, color = posColors.danger, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            2 -> {
                Surface(color = posColors.warningContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = posColors.warning)
                        Text(
                            text = "Mobile Money APIs (M-Pesa, Airtel Money, Mixx by Yas, HaloPesa) are NOT CONFIGURED in this build. Records await verified callback or manual reconciliation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.warning
                        )
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.payments, key = { it.id }) { pay ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${pay.method} • ${pay.receiptNumber}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (pay.status == "CONFIRMED") posColors.successContainer else if (pay.status == "FAILED") posColors.dangerContainer else posColors.warningContainer
                                    ) {
                                        Text(
                                            text = pay.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pay.status == "CONFIRMED") posColors.success else if (pay.status == "FAILED") posColors.danger else posColors.warning,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("Ref: ${pay.providerRef} ${if (pay.providerTxId.isNotBlank()) "| TX: ${pay.providerTxId}" else ""}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        Text(MoneyFormatter.format(pay.amountMinor, currency), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    if (pay.status != "CONFIRMED") {
                                        OutlinedButton(onClick = { reconcileTarget = pay }) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reconcile")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            3 -> {
                val totalRev = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.totalMinor }
                val totalRefunded = state.sales.sumOf { it.refundedMinor }
                val totalTax = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.taxMinor }
                val totalCogs = state.sales.filter { it.status != "QUOTATION" }.sumOf { it.costOfGoodsMinor }
                val grossProfit = PosCalculator.grossProfit(totalRev, totalCogs, totalRefunded)
                val netProfit = PosCalculator.netProfit(grossProfit, state.dashboard.totalExpensesMinor)
                val arTotal = state.customers.sumOf { it.outstandingBalanceMinor }
                val apTotal = state.suppliers.sumOf { it.outstandingBalanceMinor }

                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Profit & Loss & Tax Statement", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        HorizontalDivider()
                        FinanceLine("Gross Sales Revenue", MoneyFormatter.format(totalRev, currency))
                        FinanceLine("Refunds & Returns", "-${MoneyFormatter.format(totalRefunded, currency)}")
                        FinanceLine("Cost of Goods Sold (COGS)", "-${MoneyFormatter.format(totalCogs, currency)}")
                        FinanceLine("Gross Profit", MoneyFormatter.format(grossProfit, currency), bold = true)
                        FinanceLine("Operating Expenses", "-${MoneyFormatter.format(state.dashboard.totalExpensesMinor, currency)}")
                        FinanceLine("Net Profit", MoneyFormatter.format(netProfit, currency), bold = true)
                        HorizontalDivider()
                        FinanceLine("Output VAT / Tax Collected", MoneyFormatter.format(totalTax, currency))
                        FinanceLine("Accounts Receivable (Customer Credit)", MoneyFormatter.format(arTotal, currency))
                        FinanceLine("Accounts Payable (Supplier Dues)", MoneyFormatter.format(apTotal, currency))
                    }
                }
            }
            else -> {
                val bs = state.balanceSheet
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Balance Sheet Integrity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (bs.isBalanced) posColors.successContainer else posColors.dangerContainer
                                    ) {
                                        Text(
                                            text = if (bs.isBalanced) "ASSETS = LIAB + EQUITY" else "IMBALANCE",
                                            color = if (bs.isBalanced) posColors.success else posColors.danger,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                FinanceLine("Total Assets", MoneyFormatter.format(bs.totalAssetsMinor, currency), bold = true)
                                FinanceLine("Total Liabilities", MoneyFormatter.format(bs.totalLiabilitiesMinor, currency))
                                FinanceLine("Retained Earnings (Net P&L)", MoneyFormatter.format(bs.retainedEarningsMinor, currency))
                                FinanceLine("Liabilities + Equity", MoneyFormatter.format(bs.totalLiabilitiesAndEquityMinor, currency), bold = true)
                            }
                        }
                    }

                    item {
                        Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Trial Balance (${state.trialBalance.size} Accounts)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                HorizontalDivider()
                                state.trialBalance.forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${row.accountCode} • ${row.accountName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                            Text("${row.accountType} | Dr: ${MoneyFormatter.format(row.debitTotalMinor, currency)} Cr: ${MoneyFormatter.format(row.creditTotalMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Text(MoneyFormatter.format(row.netBalanceMinor, currency), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }
                    }

                    item {
                        Text("Immutable General Ledger (${state.journalEntries.size} entries)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    items(state.journalEntries.take(40), key = { it.id }) { jrn ->
                        val balanced = jrn.totalDebitMinor == jrn.totalCreditMinor && jrn.totalDebitMinor > 0L
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${jrn.entryNumber} • ${jrn.sourceType}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (balanced) posColors.successContainer else posColors.dangerContainer
                                    ) {
                                        Text(
                                            text = if (balanced) "DR=CR ${MoneyFormatter.format(jrn.totalDebitMinor, currency)}" else "UNBALANCED",
                                            color = if (balanced) posColors.success else posColors.danger,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text("${jrn.description} • ${MoneyFormatter.formatTimestamp(jrn.createdAt, tz, state.activeBusiness?.dateFormat ?: "DD/MM/YYYY")}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                jrn.lines.forEach { line ->
                                    val code = line["accountCode"] as? String ?: ""
                                    val name = line["accountName"] as? String ?: ""
                                    val dr = (line["debitMinor"] as? Number)?.toLong() ?: 0L
                                    val cr = (line["creditMinor"] as? Number)?.toLong() ?: 0L
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("  $code $name", style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            text = if (dr > 0L) "DR ${MoneyFormatter.format(dr, currency)}" else "CR ${MoneyFormatter.format(cr, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium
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

    if (showOpenDrawer) {
        var terminal by remember { mutableStateOf("POS-01") }
        var openingStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showOpenDrawer = false },
            title = { Text("Open Cash Drawer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = terminal, onValueChange = { terminal = it }, label = { Text("Terminal ID") }, singleLine = true)
                    OutlinedTextField(value = openingStr, onValueChange = { openingStr = it }, label = { Text("Opening Float ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.openCashDrawer(terminal.trim().ifBlank { "POS-01" }, MoneyFormatter.parseInputToMinor(openingStr, currency))
                    showOpenDrawer = false
                }) { Text("Open") }
            },
            dismissButton = { TextButton(onClick = { showOpenDrawer = false }) { Text("Cancel") } }
        )
    }

    cashInOutMode?.let { isCashIn ->
        var amtStr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cashInOutMode = null },
            title = { Text(if (isCashIn) "Cash In (Float Addition)" else "Cash Out (Petty Cash / Drop)") },
            text = {
                OutlinedTextField(value = amtStr, onValueChange = { amtStr = it }, label = { Text("Amount ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyFormatter.parseInputToMinor(amtStr, currency)
                    if (openSession != null && amt > 0L) viewModel.cashInOut(openSession, isCashIn, amt)
                    cashInOutMode = null
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton(onClick = { cashInOutMode = null }) { Text("Cancel") } }
        )
    }

    if (showCloseDrawer && openSession != null) {
        val expected = openSession.openingBalanceMinor + openSession.cashSalesMinor + openSession.cashInMinor - openSession.cashOutMinor
        var actualStr by remember { mutableStateOf(expected.toString()) }
        AlertDialog(
            onDismissRequest = { showCloseDrawer = false },
            title = { Text("Close & Reconcile Cash Drawer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Expected Cash: ${MoneyFormatter.format(expected, currency)}", fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = actualStr, onValueChange = { actualStr = it }, label = { Text("Counted Cash ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.closeCashDrawer(openSession, MoneyFormatter.parseInputToMinor(actualStr, currency))
                    showCloseDrawer = false
                }) { Text("Close Shift") }
            },
            dismissButton = { TextButton(onClick = { showCloseDrawer = false }) { Text("Cancel") } }
        )
    }

    if (showExpenseDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Operations") }
        var amountStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("CASH") }
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("Record Business Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Expense Title*") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category (Rent/Utilities/Wages)") }, singleLine = true)
                    OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Amount ($currency)*") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("CASH", "BANK_TRANSFER", "MPESA").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                val amt = MoneyFormatter.parseInputToMinor(amountStr, currency)
                Button(enabled = title.isNotBlank() && amt > 0L, onClick = {
                    viewModel.recordExpense(title.trim(), category.trim(), amt, method, notes.trim())
                    showExpenseDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("Cancel") } }
        )
    }

    reconcileTarget?.let { pay ->
        var txId by remember { mutableStateOf(pay.providerTxId) }
        AlertDialog(
            onDismissRequest = { reconcileTarget = null },
            title = { Text("Reconcile ${pay.method}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Receipt: ${pay.receiptNumber} • Amount: ${MoneyFormatter.format(pay.amountMinor, currency)}")
                    Text("Ref: ${pay.providerRef}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = txId, onValueChange = { txId = it }, label = { Text("Provider Transaction ID*") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = txId.isNotBlank(), onClick = {
                    viewModel.reconcilePayment(pay, "CONFIRMED", txId.trim())
                    reconcileTarget = null
                }) { Text("Confirm Paid") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.reconcilePayment(pay, "FAILED", txId.trim().ifBlank { "FAILED" })
                        reconcileTarget = null
                    }) { Text("Mark Failed", color = posColors.danger) }
                    TextButton(onClick = { reconcileTarget = null }) { Text("Cancel") }
                }
            }
        )
    }
}

@Composable
private fun FinanceLine(label: String, value: String, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

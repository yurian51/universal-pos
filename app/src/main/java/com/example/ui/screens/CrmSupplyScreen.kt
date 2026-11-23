package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.Customer
import com.example.domain.model.PurchaseOrder
import com.example.domain.model.Supplier
import com.example.domain.reports.UniversalReportBuilder
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.components.PosPageHeader
import com.example.ui.components.PosStatusBadge
import com.example.ui.export.ExcelWorkbookEngine
import com.example.ui.export.ReceiptAndExportHelper
import com.example.ui.theme.LocalPosColors

@Composable
fun CrmSupplyScreen(
    state: PosUiState,
    viewModel: PosViewModel
) {
    val suiteState by viewModel.suite.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var creditPayTarget by remember { mutableStateOf<Customer?>(null) }
    var statementTarget by remember { mutableStateOf<Customer?>(null) }

    var showSupplierDialog by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }
    var supplierPayTarget by remember { mutableStateOf<Supplier?>(null) }
    var supplierStatementTarget by remember { mutableStateOf<Supplier?>(null) }

    var showPoDialog by remember { mutableStateOf(false) }
    var returnPurchaseTarget by remember { mutableStateOf<PurchaseOrder?>(null) }
    var showRemindersDialog by remember { mutableStateOf(false) }

    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val posColors = LocalPosColors.current
    val isSwahili = state.language == "sw"

    val partiesExcelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(ExcelWorkbookEngine.MIME_XLSX)
    ) { uri ->
        if (uri != null) {
            val sheets = ExcelWorkbookEngine.buildPartiesWorkbook(
                business = state.activeBusiness,
                customers = state.customers,
                suppliers = state.suppliers,
                vouchers = suiteState.partyPayments
            )
            ExcelWorkbookEngine.writeWorkbookToUri(context, uri, sheets, business = state.activeBusiness)
                .onSuccess { viewModel.notify("Parties & vouchers exported (.xlsx)") }
                .onFailure { viewModel.notify("Excel export failed: ${it.message}") }
        }
    }

    val partiesCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            val (title, headers, rows) = when (selectedTab) {
                1 -> Triple(
                    "Suppliers Register",
                    listOf("Name", "Phone", "Email", "Address", "Payable Minor"),
                    state.suppliers.map { listOf(it.name, it.phone, it.email, it.address, it.outstandingBalanceMinor.toString()) }
                )
                2 -> Triple(
                    "Purchase Orders",
                    listOf("PO#", "Supplier", "Status", "Total Minor", "Paid Minor"),
                    state.purchases.map { listOf(it.poNumber, it.supplierName, it.status, it.totalCostMinor.toString(), it.paidAmountMinor.toString()) }
                )
                else -> Triple(
                    "Customers Register",
                    listOf("Name", "Phone", "Email", "Price Tier", "Receivable Minor"),
                    state.customers.map { listOf(it.name, it.phone, it.email, it.priceTier, it.outstandingBalanceMinor.toString()) }
                )
            }
            val csv = ReceiptAndExportHelper.buildGenericCsv(title = title, headers = headers, rows = rows)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    ?: error("Unable to open output stream")
            }.onSuccess { viewModel.notify("$title exported (.csv)") }
                .onFailure { viewModel.notify("CSV export failed: ${it.message}") }
        }
    }

    val partiesPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val bizName = state.activeBusiness?.name ?: "Universal POS"
            val bizMeta = "Currency: $currency"
            val (title, headers, rows) = when (selectedTab) {
                1 -> Triple(
                    "Suppliers Ledger Summary",
                    listOf("Supplier", "Phone", "Payable ($currency)"),
                    state.suppliers.map { listOf(it.name, it.phone.ifBlank { "-" }, MoneyFormatter.format(it.outstandingBalanceMinor, currency)) }
                )
                2 -> Triple(
                    "Purchase Orders Register",
                    listOf("PO#", "Supplier", "Status", "Total ($currency)"),
                    state.purchases.map { listOf(it.poNumber, it.supplierName, it.status, MoneyFormatter.format(it.totalCostMinor, currency)) }
                )
                else -> Triple(
                    "Customers Receivable Summary",
                    listOf("Customer", "Phone", "Receivable ($currency)"),
                    state.customers.map { listOf(it.name, it.phone.ifBlank { "-" }, MoneyFormatter.format(it.outstandingBalanceMinor, currency)) }
                )
            }
            ReceiptAndExportHelper.writeTabularReportPdfToUri(
                context = context,
                uri = uri,
                businessName = bizName,
                businessMeta = bizMeta,
                title = title,
                subtitle = "${rows.size} records",
                kpis = listOf("Records" to rows.size.toString()),
                headers = headers,
                rows = rows,
                rightAlignedColumns = setOf(headers.lastIndex),
                business = state.activeBusiness
            ).onSuccess { viewModel.notify("$title exported (.pdf)") }
                .onFailure { viewModel.notify("PDF export failed: ${it.message}") }
        }
    }

    val importPartiesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            if (selectedTab == 1) {
                val parsed = ExcelWorkbookEngine.parseSuppliersFromSpreadsheetBytes(bytes)
                if (parsed.isNotEmpty()) {
                    viewModel.importSuppliers(parsed)
                    viewModel.notify("Imported ${parsed.size} suppliers")
                } else {
                    viewModel.notify("No valid supplier rows found in file")
                }
            } else {
                val parsed = ExcelWorkbookEngine.parseCustomersFromSpreadsheetBytes(bytes)
                if (parsed.isNotEmpty()) {
                    viewModel.importCustomers(parsed)
                    viewModel.notify("Imported ${parsed.size} customers")
                } else {
                    viewModel.notify("No valid customer rows found in file")
                }
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (selectedTab) {
                        0 -> { editingCustomer = null; showCustomerDialog = true }
                        1 -> { editingSupplier = null; showSupplierDialog = true }
                        else -> showPoDialog = true
                    }
                },
                modifier = Modifier.testTag("crm_supply_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Create new record")
            }
        }
    ) { pad ->
        Column(
            modifier = Modifier.fillMaxSize().padding(pad).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PosPageHeader(
                title = state.strings.contacts,
                subtitle = if (isSwahili) "${state.customers.size} wateja • ${state.suppliers.size} wasambazaji" else "${state.customers.size} customers • ${state.suppliers.size} suppliers"
            ) {
                OutlinedButton(
                    onClick = { partiesExcelLauncher.launch("universal_pos_parties_ledger.xlsx") },
                    modifier = Modifier.testTag("crm_export_xlsx_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("XLSX")
                }
                OutlinedButton(
                    onClick = { partiesCsvLauncher.launch("universal_pos_parties.csv") },
                    modifier = Modifier.testTag("crm_export_csv_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("CSV")
                }
                OutlinedButton(
                    onClick = { partiesPdfLauncher.launch("universal_pos_parties.pdf") },
                    modifier = Modifier.testTag("crm_export_pdf_button")
                ) {
                    Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF")
                }
                if (selectedTab in 0..1) {
                    OutlinedButton(
                        onClick = { importPartiesLauncher.launch(ExcelWorkbookEngine.SPREADSHEET_IMPORT_MIMES) },
                        modifier = Modifier.testTag("crm_import_spreadsheet_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                }
            }
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("${state.strings.customers} (${state.customers.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("${state.strings.suppliers} (${state.suppliers.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("${state.strings.purchases} (${state.purchases.size})") })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text(if (isSwahili) "Tafuta jina, simu, PO#..." else "Search name, phone, PO#...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                if (selectedTab == 0) {
                    OutlinedButton(
                        onClick = { showRemindersDialog = true },
                        modifier = Modifier.testTag("open_reminders_button")
                    ) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(state.strings.reminders)
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    val filtered = state.customers.filter {
                        search.isBlank() || it.name.contains(search, true) || it.phone.contains(search, true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { cust ->
                            val ageing = remember(cust, state.sales) {
                                UniversalReportBuilder.computeCustomerAgeing(cust, state.sales)
                            }
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(cust.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text("${cust.phone.ifBlank { "No phone" }} • ${cust.category} • ${cust.priceTier} pricing", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Text("${cust.loyaltyPoints} pts", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Spent: ${MoneyFormatter.format(cust.totalSpentMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "Credit Due: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)} / ${MoneyFormatter.format(cust.creditLimitMinor, currency)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (cust.outstandingBalanceMinor > 0) posColors.warning else posColors.mutedText
                                        )
                                    }
                                    if (cust.creditLimitMinor > 0L) {
                                        val ratio = (cust.outstandingBalanceMinor.toFloat() / cust.creditLimitMinor.toFloat()).coerceIn(0f, 1f)
                                        val pct = ((cust.outstandingBalanceMinor.toDouble() / cust.creditLimitMinor.toDouble()) * 100.0).toInt()
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            LinearProgressIndicator(
                                                progress = { ratio },
                                                color = if (pct >= 90) posColors.danger else if (pct >= 70) posColors.warning else posColors.accentBlue,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            Text(
                                                text = "Credit limit utilized: $pct%",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (pct >= 90) posColors.danger else posColors.mutedText
                                            )
                                        }
                                    }
                                    if (cust.outstandingBalanceMinor > 0L) {
                                        Text(
                                            text = "Ageing: 0-30d ${MoneyFormatter.format(ageing.days0To30Minor, currency)} | 31-60d ${MoneyFormatter.format(ageing.days31To60Minor, currency)} | 61+d ${MoneyFormatter.format(ageing.days61To90Minor + ageing.days90PlusMinor, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (ageing.days61To90Minor + ageing.days90PlusMinor > 0L) posColors.danger else posColors.warning
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        IconButton(onClick = { editingCustomer = cust; showCustomerDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit customer")
                                        }
                                        OutlinedButton(onClick = { statementTarget = cust }) {
                                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isSwahili) "Taarifa" else "Statement")
                                        }
                                        if (cust.outstandingBalanceMinor > 0L) {
                                            Button(onClick = { creditPayTarget = cust }) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(state.strings.paymentIn)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val filtered = state.suppliers.filter {
                        search.isBlank() || it.name.contains(search, true) || it.contactPerson.contains(search, true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { sup ->
                            val ageing = remember(sup, state.purchases) {
                                UniversalReportBuilder.computeSupplierAgeing(sup, state.purchases)
                            }
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(sup.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text("${sup.contactPerson.ifBlank { "Contact N/A" }} • ${sup.phone}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        IconButton(onClick = { editingSupplier = sup; showSupplierDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit supplier")
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Purchased: ${MoneyFormatter.format(sup.totalPurchasedMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            text = "Payable: ${MoneyFormatter.format(sup.outstandingBalanceMinor, currency)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (sup.outstandingBalanceMinor > 0) posColors.danger else posColors.mutedText
                                        )
                                    }
                                    if (sup.outstandingBalanceMinor > 0L) {
                                        Text(
                                            text = "Ageing: 0-30d ${MoneyFormatter.format(ageing.days0To30Minor, currency)} | 31+d ${MoneyFormatter.format(ageing.days31To60Minor + ageing.days61To90Minor + ageing.days90PlusMinor, currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.warning
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { supplierStatementTarget = sup },
                                            modifier = Modifier.testTag("supplier_statement_${sup.id}")
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isSwahili) "Taarifa" else "Statement")
                                        }
                                        if (sup.outstandingBalanceMinor > 0L) {
                                            Button(
                                                onClick = { supplierPayTarget = sup },
                                                modifier = Modifier.testTag("pay_supplier_${sup.id}")
                                            ) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(state.strings.paymentOut)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                else -> {
                    val filtered = state.purchases.filter {
                        search.isBlank() || it.poNumber.contains(search, true) || it.supplierName.contains(search, true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { po ->
                            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${po.poNumber} • ${po.supplierName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Text("Invoice: ${po.invoiceNumber.ifBlank { "Pending" }} • ${po.items.size} items • ${MoneyFormatter.formatTimestamp(po.createdAt, tz)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        PosStatusBadge(
                                            label = po.status,
                                            foreground = if (po.status == "RECEIVED") posColors.success else posColors.warning,
                                            container = if (po.status == "RECEIVED") posColors.successContainer else posColors.warningContainer
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Total: ${MoneyFormatter.format(po.totalCostMinor, currency)} • Paid: ${MoneyFormatter.format(po.paidAmountMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (po.status != "RECEIVED") {
                                                Button(onClick = { viewModel.receivePendingPurchase(po) }) {
                                                    Text("Receive GRN")
                                                }
                                            } else {
                                                OutlinedButton(
                                                    onClick = { returnPurchaseTarget = po },
                                                    modifier = Modifier.testTag("debit_note_${po.poNumber}")
                                                ) {
                                                    Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(state.strings.debitNotes)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (suiteState.purchaseReturns.isNotEmpty()) {
                            item {
                                Text(
                                    text = "${state.strings.debitNotes} (${suiteState.purchaseReturns.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(suiteState.purchaseReturns, key = { it.id }) { dn ->
                                Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${dn.returnNumber} • ${dn.supplierName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                            Text("PO: ${dn.poNumber} • ${dn.reason}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Text(MoneyFormatter.format(dn.totalAmountMinor, currency), fontWeight = FontWeight.Bold, color = posColors.accentBlue)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCustomerDialog) {
        CustomerEditorDialog(
            existing = editingCustomer,
            currency = currency,
            onDismiss = { showCustomerDialog = false },
            onSave = { viewModel.saveCustomer(it); showCustomerDialog = false }
        )
    }

    creditPayTarget?.let { cust ->
        PartyPaymentDialog(
            direction = "IN",
            partyName = cust.name,
            outstandingMinor = cust.outstandingBalanceMinor,
            currency = currency,
            bankAccounts = suiteState.bankAccounts,
            isSwahili = isSwahili,
            onDismiss = { creditPayTarget = null },
            onConfirm = { amt, method, bankId, ref, notes ->
                viewModel.suite.recordPartyPayment(
                    direction = "IN",
                    partyType = "CUSTOMER",
                    partyId = cust.id,
                    partyName = cust.name,
                    amountMinor = amt,
                    method = method,
                    bankAccountId = bankId,
                    referenceNo = ref,
                    notes = notes
                )
                creditPayTarget = null
            }
        )
    }

    supplierPayTarget?.let { sup ->
        PartyPaymentDialog(
            direction = "OUT",
            partyName = sup.name,
            outstandingMinor = sup.outstandingBalanceMinor,
            currency = currency,
            bankAccounts = suiteState.bankAccounts,
            isSwahili = isSwahili,
            onDismiss = { supplierPayTarget = null },
            onConfirm = { amt, method, bankId, ref, notes ->
                viewModel.suite.recordPartyPayment(
                    direction = "OUT",
                    partyType = "SUPPLIER",
                    partyId = sup.id,
                    partyName = sup.name,
                    amountMinor = amt,
                    method = method,
                    bankAccountId = bankId,
                    referenceNo = ref,
                    notes = notes
                )
                supplierPayTarget = null
            }
        )
    }

    statementTarget?.let { cust ->
        val custSales = state.sales.filter { it.customerId == cust.id }
        val custPayments = suiteState.partyPayments.filter { it.partyId == cust.id && it.direction == "IN" }
        AlertDialog(
            onDismissRequest = { statementTarget = null },
            title = { Text("Statement: ${cust.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Credit Limit: ${MoneyFormatter.format(cust.creditLimitMinor, currency)}")
                    Text("Outstanding Balance: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}", fontWeight = FontWeight.Bold)
                    Text("Loyalty Points: ${cust.loyaltyPoints}")
                    HorizontalDivider()
                    if (custSales.isEmpty() && custPayments.isEmpty()) {
                        Text("No recorded purchases or payments for this customer yet.")
                    } else {
                        custSales.take(12).forEach { s ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${s.receiptNumber} (${s.paymentSummary})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(MoneyFormatter.format(s.totalMinor, currency), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        custPayments.take(10).forEach { pp ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Pay-In ${pp.receiptNumber} (${pp.method})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text("-${MoneyFormatter.format(pp.amountMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = posColors.success)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        val text = buildString {
                            appendLine("${state.activeBusiness?.name ?: "Universal POS"} — Customer Statement: ${cust.name}")
                            appendLine("Balance Due: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}")
                            custSales.take(10).forEach { s -> appendLine("Inv ${s.receiptNumber}: ${MoneyFormatter.format(s.totalMinor, currency)}") }
                            custPayments.take(10).forEach { pp -> appendLine("Paid ${pp.receiptNumber}: -${MoneyFormatter.format(pp.amountMinor, currency)}") }
                        }
                        ReceiptAndExportHelper.shareWhatsAppOrReminder(context, cust.phone, "Statement: ${cust.name}", text)
                    }
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
            },
            dismissButton = { TextButton(onClick = { statementTarget = null }) { Text("Close") } }
        )
    }

    supplierStatementTarget?.let { sup ->
        SupplierStatementDialog(
            supplier = sup,
            purchases = state.purchases,
            partyPayments = suiteState.partyPayments,
            purchaseReturns = suiteState.purchaseReturns,
            businessName = state.activeBusiness?.name ?: "Universal POS",
            currency = currency,
            tz = tz,
            isSwahili = isSwahili,
            onDismiss = { supplierStatementTarget = null }
        )
    }

    if (showSupplierDialog) {
        SupplierEditorDialog(
            existing = editingSupplier,
            onDismiss = { showSupplierDialog = false },
            onSave = { viewModel.saveSupplier(it); showSupplierDialog = false }
        )
    }

    if (showPoDialog) {
        MultiItemPurchaseOrderDialog(
            suppliers = state.suppliers,
            products = state.products,
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { showPoDialog = false },
            onCreate = { sup, lines, paid, inv, notes, receiveNow ->
                viewModel.suite.createMultiItemPurchase(sup, lines, paid, inv, notes, receiveNow)
                showPoDialog = false
            }
        )
    }

    returnPurchaseTarget?.let { po ->
        PurchaseReturnDialog(
            purchase = po,
            suppliers = state.suppliers,
            products = state.products,
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { returnPurchaseTarget = null },
            onSubmit = { sup, pid, pname, qty, unitCost, cashRefund, reason ->
                viewModel.suite.createPurchaseReturn(
                    purchaseId = po.id,
                    poNumber = po.poNumber,
                    supplier = sup,
                    productId = pid,
                    productName = pname,
                    returnQty = qty,
                    unitCostMinor = unitCost,
                    refundReceivedMinor = cashRefund,
                    reason = reason
                )
                returnPurchaseTarget = null
            }
        )
    }

    if (showRemindersDialog) {
        BulkPaymentRemindersDialog(
            customers = state.customers,
            sales = state.sales,
            businessName = state.activeBusiness?.name ?: "Universal POS",
            currency = currency,
            isSwahili = isSwahili,
            onDismiss = { showRemindersDialog = false }
        )
    }
}

@Composable
private fun CustomerEditorDialog(existing: Customer?, currency: String, onDismiss: () -> Unit, onSave: (Customer) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "Retail") }
    var priceTier by remember { mutableStateOf(existing?.priceTier ?: "RETAIL") }
    var creditLimit by remember { mutableStateOf(existing?.creditLimitMinor?.toString() ?: "0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Customer" else "Edit Customer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category (Retail/VIP/Corporate)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = priceTier == "RETAIL", onClick = { priceTier = "RETAIL" }, label = { Text("Retail Tier") })
                    FilterChip(selected = priceTier == "WHOLESALE", onClick = { priceTier = "WHOLESALE" }, label = { Text("Wholesale Tier") })
                }
                OutlinedTextField(value = creditLimit, onValueChange = { creditLimit = it }, label = { Text("Credit Limit ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = {
                onSave((existing ?: Customer()).copy(
                    name = name.trim(),
                    phone = phone.trim(),
                    email = email.trim(),
                    category = category.trim().ifBlank { "Retail" },
                    priceTier = priceTier,
                    creditLimitMinor = MoneyFormatter.parseInputToMinor(creditLimit, currency)
                ))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SupplierEditorDialog(existing: Supplier?, onDismiss: () -> Unit, onSave: (Supplier) -> Unit) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var contact by remember { mutableStateOf(existing?.contactPerson ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Supplier" else "Edit Supplier") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Supplier Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Contact Person") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = {
                onSave((existing ?: Supplier()).copy(
                    name = name.trim(),
                    contactPerson = contact.trim(),
                    phone = phone.trim(),
                    email = email.trim(),
                    address = address.trim()
                ))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}


package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.components.PosPageHeader
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.Customer
import com.example.domain.model.Supplier
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.theme.LocalPosColors

@Composable
fun CrmSupplyScreen(
    state: PosUiState,
    viewModel: PosViewModel
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var showCustomerDialog by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var creditPayTarget by remember { mutableStateOf<Customer?>(null) }
    var statementTarget by remember { mutableStateOf<Customer?>(null) }

    var showSupplierDialog by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }
    var showPoDialog by remember { mutableStateOf(false) }

    val currency = state.activeBusiness?.currency ?: "TZS"
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
    val posColors = LocalPosColors.current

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
                subtitle = if (state.language == "sw") "${state.customers.size} wateja • ${state.suppliers.size} wasambazaji" else "${state.customers.size} customers • ${state.suppliers.size} suppliers"
            )
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("${state.strings.customers} (${state.customers.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("${state.strings.suppliers} (${state.suppliers.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("${state.strings.purchases} (${state.purchases.size})") })
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search name, phone, PO#...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            when (selectedTab) {
                0 -> {
                    val filtered = state.customers.filter {
                        search.isBlank() || it.name.contains(search, true) || it.phone.contains(search, true)
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { cust ->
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        IconButton(onClick = { editingCustomer = cust; showCustomerDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit customer")
                                        }
                                        OutlinedButton(onClick = { statementTarget = cust }) {
                                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Statement")
                                        }
                                        if (cust.outstandingBalanceMinor > 0L) {
                                            Button(onClick = { creditPayTarget = cust }) {
                                                Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Pay Credit")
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
                                            Text("Invoice: ${po.invoiceNumber.ifBlank { "Pending" }} • ${MoneyFormatter.formatTimestamp(po.createdAt, tz)}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (po.status == "RECEIVED") posColors.successContainer else posColors.warningContainer
                                        ) {
                                            Text(
                                                text = po.status,
                                                color = if (po.status == "RECEIVED") posColors.success else posColors.warning,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Total: ${MoneyFormatter.format(po.totalCostMinor, currency)} • Paid: ${MoneyFormatter.format(po.paidAmountMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                                        if (po.status != "RECEIVED") {
                                            Button(onClick = { viewModel.receivePendingPurchase(po) }) {
                                                Text("Receive GRN")
                                            }
                                        }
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
        var amountStr by remember { mutableStateOf(cust.outstandingBalanceMinor.toString()) }
        AlertDialog(
            onDismissRequest = { creditPayTarget = null },
            title = { Text("Record Credit Payment: ${cust.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Outstanding: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}")
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = MoneyFormatter.parseInputToMinor(amountStr, currency)
                    if (amt > 0L) viewModel.recordCustomerCreditPayment(cust, amt)
                    creditPayTarget = null
                }) { Text("Record Payment") }
            },
            dismissButton = { TextButton(onClick = { creditPayTarget = null }) { Text("Cancel") } }
        )
    }

    statementTarget?.let { cust ->
        val custSales = state.sales.filter { it.customerId == cust.id }
        AlertDialog(
            onDismissRequest = { statementTarget = null },
            title = { Text("Statement: ${cust.name}") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Credit Limit: ${MoneyFormatter.format(cust.creditLimitMinor, currency)}")
                    Text("Outstanding Balance: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}", fontWeight = FontWeight.Bold)
                    Text("Loyalty Points: ${cust.loyaltyPoints}")
                    HorizontalDivider()
                    if (custSales.isEmpty()) {
                        Text("No recorded purchases for this customer yet.")
                    } else {
                        custSales.take(15).forEach { s ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${s.receiptNumber} (${s.paymentSummary})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(MoneyFormatter.format(s.totalMinor, currency), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { statementTarget = null }) { Text("Close") } }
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
        PurchaseOrderDialog(
            suppliers = state.suppliers,
            products = state.products,
            currency = currency,
            onDismiss = { showPoDialog = false },
            onCreate = { sup, prod, qty, unitCost, paid, inv, receiveNow ->
                viewModel.createPurchaseOrder(sup, prod, qty, unitCost, paid, inv, receiveNow)
                showPoDialog = false
            }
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

@Composable
private fun PurchaseOrderDialog(
    suppliers: List<Supplier>,
    products: List<com.example.domain.model.Product>,
    currency: String,
    onDismiss: () -> Unit,
    onCreate: (Supplier, com.example.domain.model.Product, Long, Long, Long, String, Boolean) -> Unit
) {
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyStr by remember { mutableStateOf("10") }
    var costStr by remember { mutableStateOf(selectedProduct?.purchasePriceMinor?.toString() ?: "0") }
    var paidStr by remember { mutableStateOf("0") }
    var invoice by remember { mutableStateOf("") }
    var receiveNow by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Purchase Order / GRN") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (suppliers.isEmpty() || products.isEmpty()) {
                    Text("Create at least one supplier and one product first.")
                } else {
                    Text("Supplier", style = MaterialTheme.typography.labelMedium)
                    suppliers.take(6).forEach { sup ->
                        FilterChip(selected = selectedSupplier?.id == sup.id, onClick = { selectedSupplier = sup }, label = { Text(sup.name) })
                    }
                    Text("Product", style = MaterialTheme.typography.labelMedium)
                    products.take(6).forEach { prod ->
                        FilterChip(
                            selected = selectedProduct?.id == prod.id,
                            onClick = {
                                selectedProduct = prod
                                costStr = prod.purchasePriceMinor.toString()
                            },
                            label = { Text("${prod.name} (${prod.stockQty})") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it.filter { c -> c.isDigit() } }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = costStr, onValueChange = { costStr = it }, label = { Text("Unit Cost ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = paidStr, onValueChange = { paidStr = it }, label = { Text("Paid ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = invoice, onValueChange = { invoice = it }, label = { Text("Supplier Invoice #") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = receiveNow, onCheckedChange = { receiveNow = it })
                        Text("Receive inventory immediately (GRN)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            val s = selectedSupplier
            val p = selectedProduct
            val q = qtyStr.toLongOrNull() ?: 0L
            Button(
                enabled = s != null && p != null && q > 0L,
                onClick = {
                    if (s != null && p != null) {
                        onCreate(
                            s,
                            p,
                            q,
                            MoneyFormatter.parseInputToMinor(costStr, currency),
                            MoneyFormatter.parseInputToMinor(paidStr, currency),
                            invoice.trim(),
                            receiveNow
                        )
                    }
                }
            ) { Text("Create PO") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

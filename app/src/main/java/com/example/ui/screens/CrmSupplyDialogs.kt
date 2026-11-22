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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.BankAccount
import com.example.domain.model.Customer
import com.example.domain.model.PartyPayment
import com.example.domain.model.Product
import com.example.domain.model.PurchaseLineInput
import com.example.domain.model.PurchaseOrder
import com.example.domain.model.PurchaseReturn
import com.example.domain.model.Sale
import com.example.domain.model.Supplier
import com.example.domain.reports.UniversalReportBuilder
import com.example.ui.export.ReceiptAndExportHelper
import com.example.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyPaymentDialog(
    direction: String, // "IN" (customer), "OUT" (supplier)
    partyName: String,
    outstandingMinor: Long,
    currency: String,
    bankAccounts: List<BankAccount>,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (amountMinor: Long, method: String, bankAccountId: String, referenceNo: String, notes: String) -> Unit
) {
    var amountInput by remember {
        mutableStateOf(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(outstandingMinor / 100.0)
            else outstandingMinor.toString()
        )
    }
    var method by remember { mutableStateOf("CASH") }
    var selectedBankId by remember { mutableStateOf(bankAccounts.firstOrNull { it.isDefault }?.id ?: bankAccounts.firstOrNull()?.id.orEmpty()) }
    var referenceNo by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val parsedAmt = MoneyFormatter.parseInputToMinor(amountInput, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (direction == "IN") {
                    if (isSwahili) "Malipo Kutoka Mteja: $partyName" else "Payment-In: $partyName"
                } else {
                    if (isSwahili) "Lipa Msambazaji: $partyName" else "Payment-Out: $partyName"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = (if (isSwahili) "Salio la sasa: " else "Current balance: ") + MoneyFormatter.format(outstandingMinor, currency),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Amount ($currency)*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("party_payment_amount_input")
                )
                Text(if (isSwahili) "Njia ya Malipo" else "Payment Method", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CASH", "BANK_TRANSFER", "MPESA", "CHEQUE").forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if ((method == "BANK_TRANSFER" || method == "CHEQUE") && bankAccounts.isNotEmpty()) {
                    Text(if (isSwahili) "Akaunti ya Benki" else "Bank Account", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        bankAccounts.forEach { bank ->
                            FilterChip(
                                selected = selectedBankId == bank.id,
                                onClick = { selectedBankId = bank.id },
                                label = { Text("${bank.bankName} (${MoneyFormatter.format(bank.balanceMinor, currency)})", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = referenceNo,
                    onValueChange = { referenceNo = it },
                    label = { Text(if (isSwahili) "Namba ya Kumbukumbu / Risiti" else "Reference / Cheque #") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(if (isSwahili) "Maelezo" else "Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parsedAmt > 0L,
                modifier = Modifier.testTag("confirm_party_payment_button"),
                onClick = {
                    val bId = if (method == "BANK_TRANSFER" || method == "CHEQUE") selectedBankId else ""
                    onConfirm(parsedAmt, method, bId, referenceNo.trim(), notes.trim())
                }
            ) {
                Text(if (isSwahili) "Hifadhi Malipo" else "Record Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") } }
    )
}

@Composable
fun SupplierStatementDialog(
    supplier: Supplier,
    purchases: List<PurchaseOrder>,
    partyPayments: List<PartyPayment>,
    purchaseReturns: List<PurchaseReturn>,
    businessName: String,
    currency: String,
    tz: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val supPos = purchases.filter { it.supplierId == supplier.id }
    val supPayments = partyPayments.filter { it.partyId == supplier.id && it.direction == "OUT" }
    val supReturns = purchaseReturns.filter { it.supplierId == supplier.id }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${supplier.name} — ${if (isSwahili) "Taarifa" else "Statement"}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Purchased: ${MoneyFormatter.format(supplier.totalPurchasedMinor, currency)}")
                Text(
                    "Outstanding Payable: ${MoneyFormatter.format(supplier.outstandingBalanceMinor, currency)}",
                    fontWeight = FontWeight.Bold
                )
                HorizontalDivider()
                if (supPos.isEmpty() && supPayments.isEmpty() && supReturns.isEmpty()) {
                    Text(if (isSwahili) "Hakuna miamala na msambazaji huyu bado." else "No recorded bills or payments yet.")
                } else {
                    supPos.take(12).forEach { po ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("PO ${po.poNumber} (${po.status})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(MoneyFormatter.format(po.totalCostMinor, currency), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    supPayments.take(12).forEach { pp ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Paid ${pp.receiptNumber} (${pp.method})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text("-${MoneyFormatter.format(pp.amountMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.success)
                        }
                    }
                    supReturns.take(10).forEach { ret ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Debit Note ${ret.returnNumber}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text("-${MoneyFormatter.format(ret.totalAmountMinor, currency)}", style = MaterialTheme.typography.labelSmall, color = LocalPosColors.current.accentBlue)
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = {
                    val summary = buildString {
                        appendLine("$businessName — Supplier Statement: ${supplier.name}")
                        appendLine("Payable Balance: ${MoneyFormatter.format(supplier.outstandingBalanceMinor, currency)}")
                        supPos.take(10).forEach { po ->
                            appendLine("${MoneyFormatter.formatTimestamp(po.createdAt, tz)} | ${po.poNumber} | ${MoneyFormatter.format(po.totalCostMinor, currency)}")
                        }
                        supPayments.take(10).forEach { pp ->
                            appendLine("${MoneyFormatter.formatTimestamp(pp.createdAt, tz)} | ${pp.receiptNumber} Paid | -${MoneyFormatter.format(pp.amountMinor, currency)}")
                        }
                    }
                    ReceiptAndExportHelper.shareWhatsAppOrReminder(
                        context = context,
                        phone = supplier.phone,
                        subject = "Statement: ${supplier.name}",
                        message = summary
                    )
                }
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isSwahili) "Tuma" else "Share")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Funga" else "Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiItemPurchaseOrderDialog(
    suppliers: List<Supplier>,
    products: List<Product>,
    currency: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onCreate: (supplier: Supplier, lines: List<PurchaseLineInput>, paidMinor: Long, invoice: String, notes: String, receiveNow: Boolean) -> Unit
) {
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var pickingProduct by remember { mutableStateOf(products.firstOrNull()) }
    var addQtyStr by remember { mutableStateOf("10") }
    var addCostStr by remember { mutableStateOf(products.firstOrNull()?.purchasePriceMinor?.toString() ?: "0") }
    val lines = remember { mutableStateListOf<PurchaseLineInput>() }
    var paidStr by remember { mutableStateOf("0") }
    var invoice by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var receiveNow by remember { mutableStateOf(true) }

    val totalCostMinor = lines.sumOf { it.orderedQty * it.unitCostMinor }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Oda ya Manunuzi (PO / GRN)" else "Multi-Item Purchase Order / Bill") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (suppliers.isEmpty() || products.isEmpty()) {
                    Text("Create at least one supplier and one product first.")
                } else {
                    Text(if (isSwahili) "Chagua Msambazaji" else "Supplier", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suppliers.take(8).forEach { sup ->
                            FilterChip(
                                selected = selectedSupplier?.id == sup.id,
                                onClick = { selectedSupplier = sup },
                                label = { Text(sup.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    HorizontalDivider()
                    Text(if (isSwahili) "Ongeza Bidhaa Kwenye Oda" else "Add Item Line", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.take(10).forEach { prod ->
                            FilterChip(
                                selected = pickingProduct?.id == prod.id,
                                onClick = {
                                    pickingProduct = prod
                                    addCostStr = if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(prod.purchasePriceMinor / 100.0)
                                    else prod.purchasePriceMinor.toString()
                                },
                                label = { Text("${prod.name} (${prod.stockQty})", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = addQtyStr,
                            onValueChange = { addQtyStr = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = addCostStr,
                            onValueChange = { addCostStr = it },
                            label = { Text("Unit Cost") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val prod = pickingProduct ?: return@OutlinedButton
                                val q = addQtyStr.toLongOrNull() ?: 0L
                                val c = MoneyFormatter.parseInputToMinor(addCostStr, currency)
                                if (q > 0L) {
                                    val idx = lines.indexOfFirst { it.product.id == prod.id }
                                    if (idx >= 0) {
                                        lines[idx] = PurchaseLineInput(prod, lines[idx].orderedQty + q, c)
                                    } else {
                                        lines.add(PurchaseLineInput(prod, q, c))
                                    }
                                }
                            },
                            modifier = Modifier.testTag("add_po_line_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add item to PO")
                        }
                    }
                    if (lines.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lines.forEachIndexed { idx, line ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "${line.product.name}: ${line.orderedQty} × ${MoneyFormatter.format(line.unitCostMinor, currency)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = { lines.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove PO item", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                HorizontalDivider()
                                Text(
                                    "Total Cost: ${MoneyFormatter.format(totalCostMinor, currency)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = paidStr,
                            onValueChange = { paidStr = it },
                            label = { Text("Paid ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = invoice,
                            onValueChange = { invoice = it },
                            label = { Text("Supplier Bill #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = receiveNow, onCheckedChange = { receiveNow = it })
                        Text("Receive inventory immediately (GRN)", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            val sup = selectedSupplier
            Button(
                enabled = sup != null && lines.isNotEmpty(),
                modifier = Modifier.testTag("confirm_create_po_button"),
                onClick = {
                    if (sup != null) {
                        onCreate(
                            sup,
                            lines.toList(),
                            MoneyFormatter.parseInputToMinor(paidStr, currency),
                            invoice.trim(),
                            notes.trim(),
                            receiveNow
                        )
                    }
                }
            ) { Text(if (isSwahili) "Hifadhi PO" else "Create PO (${lines.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurchaseReturnDialog(
    purchase: PurchaseOrder,
    suppliers: List<Supplier>,
    products: List<Product>,
    currency: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (supplier: Supplier, productId: String, productName: String, returnQty: Long, unitCostMinor: Long, refundReceivedMinor: Long, reason: String) -> Unit
) {
    val supplier = suppliers.firstOrNull { it.id == purchase.supplierId } ?: Supplier(id = purchase.supplierId, name = purchase.supplierName)
    val itemMaps = purchase.items
    val candidateIds = itemMaps.mapNotNull { it["productId"] as? String }.toSet()
    val selectableProducts = remember(purchase.id, products) {
        val fromPo = products.filter { it.id in candidateIds }
        fromPo.ifEmpty { products }
    }
    var selectedProduct by remember { mutableStateOf(selectableProducts.firstOrNull()) }
    var returnQtyStr by remember { mutableStateOf("1") }
    val matchingPoItem = itemMaps.firstOrNull { (it["productId"] as? String) == selectedProduct?.id }
    val defaultUnitCost = (matchingPoItem?.get("unitCostMinor") as? Number)?.toLong() ?: selectedProduct?.purchasePriceMinor ?: 0L
    var costStr by remember(selectedProduct?.id) {
        mutableStateOf(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(defaultUnitCost / 100.0)
            else defaultUnitCost.toString()
        )
    }
    var refundCashStr by remember { mutableStateOf("0") }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Debit Note / Rudisha Kwa ${purchase.supplierName}" else "Debit Note (Return): ${purchase.poNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Supplier: ${supplier.name}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    selectableProducts.take(10).forEach { prod ->
                        FilterChip(
                            selected = selectedProduct?.id == prod.id,
                            onClick = { selectedProduct = prod },
                            label = { Text("${prod.name} (Stock: ${prod.stockQty})", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = returnQtyStr,
                        onValueChange = { returnQtyStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Return Qty*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = costStr,
                        onValueChange = { costStr = it },
                        label = { Text("Unit Cost ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = refundCashStr,
                    onValueChange = { refundCashStr = it },
                    label = { Text("Cash Refund Received (0 = deduct Payable)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Return Reason*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("purchase_return_reason_input")
                )
            }
        },
        confirmButton = {
            val prod = selectedProduct
            val qty = returnQtyStr.toLongOrNull() ?: 0L
            Button(
                enabled = prod != null && qty > 0L && reason.trim().length >= 2,
                modifier = Modifier.testTag("confirm_debit_note_button"),
                onClick = {
                    if (prod != null) {
                        onSubmit(
                            supplier,
                            prod.id,
                            prod.name,
                            qty,
                            MoneyFormatter.parseInputToMinor(costStr, currency),
                            MoneyFormatter.parseInputToMinor(refundCashStr, currency),
                            reason.trim()
                        )
                    }
                }
            ) { Text(if (isSwahili) "Toa Debit Note" else "Post Debit Note") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BulkPaymentRemindersDialog(
    customers: List<Customer>,
    sales: List<Sale>,
    businessName: String,
    currency: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val debtors = remember(customers) {
        customers.filter { it.outstandingBalanceMinor > 0L }.sortedByDescending { it.outstandingBalanceMinor }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = posColors.warning)
                Text(if (isSwahili) "Vikumbusho vya Madeni (${debtors.size})" else "Payment Reminders (${debtors.size})")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (debtors.isEmpty()) {
                    Text(if (isSwahili) "Hakuna wateja wenye madeni kwa sasa." else "No customers with outstanding receivable balances.")
                } else {
                    debtors.forEach { cust ->
                        val ageing = UniversalReportBuilder.computeCustomerAgeing(cust, sales)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(cust.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Due: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)} • 61+d: ${MoneyFormatter.format(ageing.days61To90Minor + ageing.days90PlusMinor, currency)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ageing.days61To90Minor + ageing.days90PlusMinor > 0L) posColors.danger else posColors.warning
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val msg = if (isSwahili) {
                                            "Habari ${cust.name}, huu ni ukumbusho kutoka $businessName kuwa salio lako la deni ni ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}. Asante."
                                        } else {
                                            "Hello ${cust.name}, friendly payment reminder from $businessName: your outstanding balance is ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}. Thank you!"
                                        }
                                        ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                            context = context,
                                            phone = cust.phone,
                                            subject = "Payment Reminder - $businessName",
                                            message = msg
                                        )
                                    },
                                    modifier = Modifier.testTag("remind_customer_${cust.id}")
                                ) {
                                    Text(if (isSwahili) "Kumbusha" else "WhatsApp")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (debtors.isNotEmpty()) {
                Button(
                    onClick = {
                        val bulkText = buildString {
                            appendLine("$businessName — Accounts Receivable Reminders")
                            debtors.forEach { c ->
                                appendLine("- ${c.name} (${c.phone}): ${MoneyFormatter.format(c.outstandingBalanceMinor, currency)}")
                            }
                        }
                        ReceiptAndExportHelper.shareTextViaIntent(context, "Receivable Reminders", bulkText)
                    }
                ) {
                    Text(if (isSwahili) "Shiriki Orodha" else "Share List")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

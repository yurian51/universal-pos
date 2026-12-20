package space.altavox.ui.screens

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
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
import space.altavox.domain.finance.CostEntryMode
import space.altavox.domain.finance.AgedBill
import space.altavox.domain.finance.CreditControlEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.OpenBill
import space.altavox.domain.finance.PurchaseCostCalculator
import space.altavox.domain.finance.SupplierOrderCatalogHelper
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.SwapHoriz
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Customer
import space.altavox.domain.model.PartyItemRate
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PartyTransfer
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseLineInput
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.PurchaseReturn
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import space.altavox.ui.export.ReceiptAndExportHelper
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalDate
import java.time.ZoneId

private data class PaymentReminderRecipient(
    val customer: Customer,
    val overdueBills: List<AgedBill>,
    val overdueMinor: Long
)

private fun List<AgedBill>.overdueBalanceMinorSaturated(): Long =
    fold(0L) { total, bill ->
        if (Long.MAX_VALUE - total < bill.bill.balanceMinor) Long.MAX_VALUE
        else total + bill.bill.balanceMinor
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyPaymentDialog(
    direction: String, // "IN" (customer), "OUT" (supplier)
    partyName: String,
    outstandingMinor: Long,
    currency: String,
    bankAccounts: List<BankAccount>,
    isSwahili: Boolean,
    openSales: List<Sale> = emptyList(),
    openPurchases: List<PurchaseOrder> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (amountMinor: Long, method: String, bankAccountId: String, referenceNo: String, notes: String) -> Unit = { _, _, _, _, _ -> },
    onConfirmWithAllocations: ((amountMinor: Long, method: String, bankAccountId: String, referenceNo: String, notes: String, invoiceAllocations: List<Map<String, Any>>) -> Unit)? = null
) {
    var amountInput by remember {
        mutableStateOf(MoneyFormatter.minorToPlainInput(outstandingMinor, currency))
    }
    var method by remember { mutableStateOf("CASH") }
    var selectedBankId by remember { mutableStateOf(bankAccounts.firstOrNull { it.isDefault }?.id ?: bankAccounts.firstOrNull()?.id.orEmpty()) }
    var referenceNo by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val selectedSaleIds = remember { mutableStateListOf<String>() }
    val selectedPurchaseIds = remember { mutableStateListOf<String>() }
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
                    label = { Text(if (isSwahili) "Kiasi kilicholipwa ($currency)*" else "Amount paid ($currency)*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("party_payment_amount_input")
                )
                if (outstandingMinor > 0L && parsedAmt in 0L..outstandingMinor) {
                    val remainingAfterPay = (outstandingMinor - parsedAmt).coerceAtLeast(0L)
                    Text(
                        text = if (isSwahili) {
                            "Baki baada ya malipo (deni): ${MoneyFormatter.format(remainingAfterPay, currency)}"
                        } else {
                            "Remaining balance: ${MoneyFormatter.format(remainingAfterPay, currency)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (remainingAfterPay > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("party_payment_remaining_balance")
                    )
                }
                if (direction == "IN" && openSales.isNotEmpty()) {
                    Text("Link to Open Sales Invoices", style = MaterialTheme.typography.labelMedium)
                    openSales.take(6).forEach { sale ->
                        val due = space.altavox.domain.finance.CustomerDebtEngine.saleUnpaidMinor(sale)
                        val checked = sale.id in selectedSaleIds
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) selectedSaleIds.add(sale.id) else selectedSaleIds.remove(sale.id)
                                        val linkedSum = openSales.filter { it.id in selectedSaleIds }.sumOf { space.altavox.domain.finance.CustomerDebtEngine.saleUnpaidMinor(it) }
                                        if (linkedSum > 0L) amountInput = MoneyFormatter.minorToPlainInput(linkedSum, currency)
                                    }
                                )
                                Text("${sale.receiptNumber} (${sale.paymentStatus})", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(MoneyFormatter.format(due, currency), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                } else if (direction == "OUT" && openPurchases.isNotEmpty()) {
                    Text("Link to Unpaid Purchase Bills", style = MaterialTheme.typography.labelMedium)
                    openPurchases.take(6).forEach { po ->
                        val due = po.balanceMinor.coerceAtLeast(0L)
                        val checked = po.id in selectedPurchaseIds
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) selectedPurchaseIds.add(po.id) else selectedPurchaseIds.remove(po.id)
                                        val linkedSum = openPurchases.filter { it.id in selectedPurchaseIds }.sumOf { it.balanceMinor.coerceAtLeast(0L) }
                                        if (linkedSum > 0L) amountInput = MoneyFormatter.minorToPlainInput(linkedSum, currency)
                                    }
                                )
                                Text(po.poNumber, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(MoneyFormatter.format(due, currency), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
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
                    var rem = parsedAmt
                    val allocations = buildList<Map<String, Any>> {
                        if (direction == "IN") {
                            openSales.filter { it.id in selectedSaleIds }.forEach { sale ->
                                if (rem <= 0L) return@forEach
                                val alloc = minOf(rem, space.altavox.domain.finance.CustomerDebtEngine.saleUnpaidMinor(sale))
                                if (alloc > 0L) {
                                    add(mapOf("docId" to sale.id, "receiptNumber" to sale.receiptNumber, "allocatedMinor" to alloc))
                                    rem -= alloc
                                }
                            }
                        } else {
                            openPurchases.filter { it.id in selectedPurchaseIds }.forEach { po ->
                                if (rem <= 0L) return@forEach
                                val alloc = minOf(rem, po.balanceMinor.coerceAtLeast(0L))
                                if (alloc > 0L) {
                                    add(mapOf("purchaseId" to po.id, "poNumber" to po.poNumber, "allocatedMinor" to alloc))
                                    rem -= alloc
                                }
                            }
                        }
                    }
                    if (onConfirmWithAllocations != null) {
                        onConfirmWithAllocations(parsedAmt, method, bId, referenceNo.trim(), notes.trim(), allocations)
                    } else {
                        onConfirm(parsedAmt, method, bId, referenceNo.trim(), notes.trim())
                    }
                }
            ) {
                Text(if (isSwahili) "Hifadhi Malipo" else "Record Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SupplierStatementDialog(
    supplier: Supplier,
    purchases: List<PurchaseOrder>,
    partyPayments: List<PartyPayment>,
    purchaseReturns: List<PurchaseReturn>,
    products: List<Product> = emptyList(),
    partyItemRates: List<PartyItemRate> = emptyList(),
    businessId: String = "",
    businessName: String,
    currency: String,
    tz: String,
    isSwahili: Boolean,
    onSaveRate: (PartyItemRate) -> Unit = {},
    onDeleteRate: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val supPos = purchases.filter { it.supplierId == supplier.id }
    val supPayments = partyPayments.filter { it.partyId == supplier.id && it.direction == "OUT" }
    val supReturns = purchaseReturns.filter { it.supplierId == supplier.id }
    val supRates = partyItemRates.filter { it.partyId == supplier.id && it.partyType == "SUPPLIER" }

    val orderableProducts = remember(products) { SupplierOrderCatalogHelper.filterOrderableGoods(products) }
    var showAddRate by remember { mutableStateOf(false) }
    var rateSearchQuery by remember { mutableStateOf("") }
    var selectedRateProd by remember(orderableProducts) { mutableStateOf(orderableProducts.firstOrNull()) }
    var customRateStr by remember { mutableStateOf("") }

    data class StatementRow(val timeMs: Long, val label: String, val deltaMinor: Long, val runningMinor: Long)
    val ledgerRows = remember(supplier.id, supPos, supPayments, supReturns) {
        val raw = mutableListOf<Triple<Long, String, Long>>()
        supPos.forEach { po ->
            raw.add(Triple(po.createdAt?.toDate()?.time ?: 0L, "Bill ${po.poNumber} (${po.status})", po.totalCostMinor))
        }
        supPayments.forEach { pp ->
            raw.add(Triple(pp.createdAt?.toDate()?.time ?: 0L, "Pay-Out ${pp.receiptNumber} (${pp.method})", -pp.amountMinor))
        }
        supReturns.forEach { ret ->
            raw.add(Triple(ret.createdAt?.toDate()?.time ?: 0L, "Debit Note ${ret.returnNumber}", -ret.totalAmountMinor))
        }
        raw.sortBy { it.first }
        var running = supplier.openingBalanceMinor
        raw.map { (ts, lbl, delta) ->
            running += delta
            StatementRow(ts, lbl, delta, running)
        }.reversed()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${supplier.name} — ${if (isSwahili) "Taarifa" else "Statement"}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (supplier.gstinOrTin.isNotBlank()) {
                    Text("TIN / VAT: ${supplier.gstinOrTin}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                if (supplier.address.isNotBlank()) {
                    Text(supplier.address, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                Text("Opening Balance: ${MoneyFormatter.format(supplier.openingBalanceMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text("Purchased: ${MoneyFormatter.format(supplier.totalPurchasedMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Outstanding Payable: ${MoneyFormatter.format(supplier.outstandingBalanceMinor, currency)}",
                    fontWeight = FontWeight.Bold,
                    color = if (supplier.outstandingBalanceMinor > 0L) posColors.danger else posColors.success
                )
                HorizontalDivider()
                Text("Transaction History (Running Balance)", style = MaterialTheme.typography.labelLarge)
                if (ledgerRows.isEmpty()) {
                    Text(if (isSwahili) "Hakuna miamala na msambazaji huyu bado." else "No recorded bills or payments yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    ledgerRows.take(20).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(row.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    (if (row.deltaMinor >= 0) "+" else "") + MoneyFormatter.format(row.deltaMinor, currency),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (row.deltaMinor < 0) posColors.success else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Bal: ${MoneyFormatter.format(row.runningMinor, currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Party-Wise Item Rates (${supRates.size})", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { showAddRate = !showAddRate }) { Text(if (showAddRate) "Hide" else "+ Set Rate") }
                }
                if (showAddRate && orderableProducts.isNotEmpty()) {
                    val matchedRateProducts = remember(orderableProducts, rateSearchQuery) {
                        SupplierOrderCatalogHelper.searchOrderableGoods(orderableProducts, rateSearchQuery, limit = 12)
                    }
                    OutlinedTextField(
                        value = rateSearchQuery,
                        onValueChange = { rateSearchQuery = it },
                        label = { Text(if (isSwahili) "Tafuta bidhaa..." else "Search product...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (rateSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { rateSearchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = if (isSwahili) "Futa utafutaji" else "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("supplier_rate_search_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        matchedRateProducts.forEach { p ->
                            FilterChip(
                                selected = selectedRateProd?.id == p.id,
                                onClick = {
                                    selectedRateProd = p
                                    customRateStr = MoneyFormatter.minorToPlainInput(p.purchasePriceMinor, currency)
                                },
                                label = { Text(p.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = customRateStr,
                            onValueChange = { customRateStr = it },
                            label = { Text(if (isSwahili) "Bei Maalum ($currency)" else "Custom Buy Rate ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = selectedRateProd != null && MoneyFormatter.parseInputToMinor(customRateStr, currency) > 0L,
                            onClick = {
                                val p = selectedRateProd ?: return@Button
                                onSaveRate(
                                    PartyItemRate(
                                        businessId = businessId,
                                        partyId = supplier.id,
                                        partyType = "SUPPLIER",
                                        partyName = supplier.name,
                                        productId = p.id,
                                        productName = p.name,
                                        customRateMinor = MoneyFormatter.parseInputToMinor(customRateStr, currency)
                                    )
                                )
                                showAddRate = false
                            }
                        ) { Text(if (isSwahili) "Hifadhi" else "Save") }
                    }
                } else if (showAddRate) {
                    Text(
                        if (isSwahili) "Hakuna bidhaa za kawaida (huduma haziagizwi kwa msambazaji)." else "No physical products available (services cannot be assigned supplier buy rates).",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
                supRates.forEach { rate ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${rate.productName}: ${MoneyFormatter.format(rate.customRateMinor, currency)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteRate(rate.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete item rate", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val inviteLink = "https://universalpos.app/party/${supplier.inviteToken.ifBlank { supplier.id }}"
                        val body = "Hello ${supplier.name}, connect with $businessName on Universal POS to view statements & POs: $inviteLink"
                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:${supplier.email}")
                            putExtra(Intent.EXTRA_SUBJECT, "Vendor Portal Invite — $businessName")
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        runCatching { context.startActivity(emailIntent) }
                    }
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Invite")
                }
                OutlinedButton(
                    onClick = {
                        val inviteLink = "https://universalpos.app/party/${supplier.inviteToken.ifBlank { supplier.id }}"
                        val summary = buildString {
                            appendLine("$businessName — Supplier Statement: ${supplier.name}")
                            appendLine("Payable Balance: ${MoneyFormatter.format(supplier.outstandingBalanceMinor, currency)}")
                            ledgerRows.take(10).forEach { r ->
                                appendLine("${r.label}: ${MoneyFormatter.format(r.deltaMinor, currency)} (Bal ${MoneyFormatter.format(r.runningMinor, currency)})")
                            }
                            appendLine("Portal Link: $inviteLink")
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
                    Text(if (isSwahili) "Tuma" else "WhatsApp")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSwahili) "Funga" else "Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerStatementDialog(
    customer: Customer,
    sales: List<Sale>,
    partyPayments: List<PartyPayment>,
    products: List<Product> = emptyList(),
    partyItemRates: List<PartyItemRate> = emptyList(),
    businessId: String = "",
    businessName: String,
    currency: String,
    tz: String,
    isSwahili: Boolean,
    onSaveRate: (PartyItemRate) -> Unit = {},
    onDeleteRate: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val custSales = sales.filter { it.customerId == customer.id }
    val custPayments = partyPayments.filter { it.partyId == customer.id && it.direction == "IN" }
    val custRates = partyItemRates.filter { it.partyId == customer.id && it.partyType == "CUSTOMER" }

    var showAddRate by remember { mutableStateOf(false) }
    var selectedRateProd by remember { mutableStateOf(products.firstOrNull()) }
    var customRateStr by remember { mutableStateOf("") }

    data class StatementRow(val timeMs: Long, val label: String, val deltaMinor: Long, val runningMinor: Long)
    val ledgerRows = remember(customer.id, customer.openingBalanceMinor, custSales, custPayments, isSwahili) {
        val raw = mutableListOf<Triple<Long, String, Long>>()
        if (customer.openingBalanceMinor > 0L) {
            raw.add(
                Triple(
                    Long.MIN_VALUE,
                    if (isSwahili) "Deni la mwanzo (kabla ya mfumo)" else "Opening debt (before system)",
                    customer.openingBalanceMinor
                )
            )
        }
        custSales.forEach { s ->
            raw.add(Triple(s.createdAt?.toDate()?.time ?: 0L, "Inv ${s.receiptNumber} (${s.paymentSummary})", s.totalMinor - s.paidMinor))
        }
        custPayments.forEach { pp ->
            raw.add(Triple(pp.createdAt?.toDate()?.time ?: 0L, "Pay-In ${pp.receiptNumber} (${pp.method})", -pp.amountMinor))
        }
        raw.sortBy { it.first }
        var running = 0L
        raw.map { (ts, lbl, delta) ->
            running += delta
            StatementRow(ts, lbl, delta, running)
        }.reversed()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${customer.name} — ${if (isSwahili) "Taarifa" else "Statement"}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (customer.gstinOrTin.isNotBlank()) {
                    Text("TIN / VAT: ${customer.gstinOrTin}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                if (customer.address.isNotBlank()) {
                    Text(customer.address, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                }
                Text("Opening Balance: ${MoneyFormatter.format(customer.openingBalanceMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text("Credit Limit: ${MoneyFormatter.format(customer.creditLimitMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Outstanding Balance: ${MoneyFormatter.format(customer.outstandingBalanceMinor, currency)}",
                    fontWeight = FontWeight.Bold,
                    color = if (customer.outstandingBalanceMinor > 0L) posColors.warning else posColors.success
                )
                Text("Loyalty Points: ${customer.loyaltyPoints}", style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                HorizontalDivider()
                Text("Transaction History (Running Balance)", style = MaterialTheme.typography.labelLarge)
                if (ledgerRows.isEmpty()) {
                    Text("No recorded invoices or payments for this customer yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    ledgerRows.take(20).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(row.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    (if (row.deltaMinor >= 0) "+" else "") + MoneyFormatter.format(row.deltaMinor, currency),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (row.deltaMinor < 0) posColors.success else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Bal: ${MoneyFormatter.format(row.runningMinor, currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Party-Wise Item Rates (${custRates.size})", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { showAddRate = !showAddRate }) { Text(if (showAddRate) "Hide" else "+ Set Rate") }
                }
                if (showAddRate && products.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        products.take(8).forEach { p ->
                            FilterChip(
                                selected = selectedRateProd?.id == p.id,
                                onClick = {
                                    selectedRateProd = p
                                    customRateStr = MoneyFormatter.minorToPlainInput(p.sellingPriceMinor, currency)
                                },
                                label = { Text(p.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = customRateStr,
                            onValueChange = { customRateStr = it },
                            label = { Text("Custom Sell Rate ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = selectedRateProd != null && MoneyFormatter.parseInputToMinor(customRateStr, currency) > 0L,
                            onClick = {
                                val p = selectedRateProd ?: return@Button
                                onSaveRate(
                                    PartyItemRate(
                                        businessId = businessId,
                                        partyId = customer.id,
                                        partyType = "CUSTOMER",
                                        partyName = customer.name,
                                        productId = p.id,
                                        productName = p.name,
                                        customRateMinor = MoneyFormatter.parseInputToMinor(customRateStr, currency)
                                    )
                                )
                                showAddRate = false
                            }
                        ) { Text("Save") }
                    }
                }
                custRates.forEach { rate ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${rate.productName}: ${MoneyFormatter.format(rate.customRateMinor, currency)}", style = MaterialTheme.typography.bodySmall)
                        IconButton(onClick = { onDeleteRate(rate.id) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete item rate", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val inviteLink = "https://universalpos.app/party/${customer.inviteToken.ifBlank { customer.id }}"
                        val body = "Hello ${customer.name}, view your live statement & invoices with $businessName on Universal POS: $inviteLink"
                        val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:${customer.email}")
                            putExtra(Intent.EXTRA_SUBJECT, "Customer Statement & Portal Invite — $businessName")
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        runCatching { context.startActivity(emailIntent) }
                    }
                ) {
                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Invite")
                }
                OutlinedButton(
                    onClick = {
                        val inviteLink = "https://universalpos.app/party/${customer.inviteToken.ifBlank { customer.id }}"
                        val text = buildString {
                            appendLine("$businessName — Customer Statement: ${customer.name}")
                            appendLine("Balance Due: ${MoneyFormatter.format(customer.outstandingBalanceMinor, currency)}")
                            ledgerRows.take(10).forEach { r ->
                                appendLine("${r.label}: ${MoneyFormatter.format(r.deltaMinor, currency)} (Bal ${MoneyFormatter.format(r.runningMinor, currency)})")
                            }
                            appendLine("Statement Link: $inviteLink")
                        }
                        ReceiptAndExportHelper.shareWhatsAppOrReminder(context, customer.phone, "Statement: ${customer.name}", text)
                    }
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyTransferDialog(
    customers: List<Customer>,
    suppliers: List<Supplier>,
    recentTransfers: List<PartyTransfer>,
    currency: String,
    onDismiss: () -> Unit,
    onSubmit: (fromType: String, fromId: String, fromName: String, toType: String, toId: String, toName: String, amountMinor: Long, notes: String) -> Unit
) {
    val allParties = remember(customers, suppliers) {
        customers.map { Triple("CUSTOMER", it.id, it.name) } + suppliers.map { Triple("SUPPLIER", it.id, it.name) }
    }
    var fromParty by remember { mutableStateOf(allParties.firstOrNull()) }
    var toParty by remember { mutableStateOf(allParties.getOrNull(1) ?: allParties.firstOrNull()) }
    var amountStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("Party-to-party balance adjustment") }
    val amountMinor = MoneyFormatter.parseInputToMinor(amountStr, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Party-to-Party Journal Transfer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("From Party", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allParties.take(10).forEach { p ->
                        FilterChip(
                            selected = fromParty?.second == p.second && fromParty?.first == p.first,
                            onClick = { fromParty = p },
                            label = { Text("${p.third} (${p.first.take(4)})", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("To Party", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allParties.take(10).forEach { p ->
                        FilterChip(
                            selected = toParty?.second == p.second && toParty?.first == p.first,
                            onClick = { toParty = p },
                            label = { Text("${p.third} (${p.first.take(4)})", style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Transfer Amount ($currency)*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("party_transfer_amount_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Journal Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (recentTransfers.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Recent Transfers", style = MaterialTheme.typography.labelMedium)
                    recentTransfers.take(5).forEach { tr ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${tr.fromPartyName} -> ${tr.toPartyName}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(MoneyFormatter.format(tr.amountMinor, currency), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val from = fromParty
            val to = toParty
            Button(
                enabled = from != null && to != null && (from.first != to.first || from.second != to.second) && amountMinor > 0L,
                onClick = {
                    if (from != null && to != null) {
                        onSubmit(from.first, from.second, from.third, to.first, to.second, to.third, amountMinor, notes.trim())
                    }
                },
                modifier = Modifier.testTag("confirm_party_transfer_button")
            ) { Text("Post Transfer") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiItemPurchaseOrderDialog(
    suppliers: List<Supplier>,
    products: List<Product>,
    currency: String,
    isSwahili: Boolean,
    initialSupplier: Supplier? = null,
    onDismiss: () -> Unit,
    onCreate: (supplier: Supplier, lines: List<PurchaseLineInput>, paidMinor: Long, invoice: String, notes: String, receiveNow: Boolean) -> Unit,
    onCreateWithStage: ((supplier: Supplier, lines: List<PurchaseLineInput>, paidMinor: Long, invoice: String, notes: String, receiveNow: Boolean, initialStatus: String) -> Unit)? = null
) {
    val orderableProducts = remember(products) { SupplierOrderCatalogHelper.filterOrderableGoods(products) }
    val excludedServiceCount = remember(products) { SupplierOrderCatalogHelper.countExcludedServices(products) }

    var selectedSupplier by remember(suppliers, initialSupplier?.id) {
        mutableStateOf(suppliers.firstOrNull { it.id == initialSupplier?.id } ?: suppliers.firstOrNull())
    }
    // Dual entry mode: SELECT from physical catalog OR TYPE a new product manually
    var entryMode by remember(orderableProducts.isEmpty()) {
        mutableStateOf(if (orderableProducts.isNotEmpty()) "SELECT" else "MANUAL")
    }
    var productQuery by remember { mutableStateOf("") }
    val matchingProducts = remember(orderableProducts, productQuery) {
        SupplierOrderCatalogHelper.searchOrderableGoods(orderableProducts, productQuery, limit = 16)
    }
    var pickingProduct by remember(orderableProducts) { mutableStateOf(orderableProducts.firstOrNull()) }

    var customProductName by remember { mutableStateOf("") }
    var customProductUnit by remember { mutableStateOf("Pcs") }
    var customSellPriceStr by remember { mutableStateOf("") }
    var customCategory by remember { mutableStateOf("General") }

    var addQtyStr by remember { mutableStateOf("10") }
    var addCostMode by remember { mutableStateOf(CostEntryMode.UNIT_COST) }
    var addCostStr by remember {
        mutableStateOf(
            orderableProducts.firstOrNull()?.purchasePriceMinor?.takeIf { it > 0L }?.let {
                MoneyFormatter.minorToPlainInput(it, currency)
            } ?: "0"
        )
    }
    val lines = remember { mutableStateListOf<PurchaseLineInput>() }
    var paidStr by remember { mutableStateOf("0") }
    var invoice by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var docStage by remember { mutableStateOf("RECEIVED") } // RECEIVED, ORDERED, REQUESTED
    val receiveNow = docStage == "RECEIVED"

    val totalCostMinor = lines.sumOf { it.orderedQty * it.unitCostMinor }
    val posColors = LocalPosColors.current

    fun addOrMergeLine(prod: Product, qty: Long, unitCostMinor: Long) {
        if (qty <= 0L || prod.name.isBlank()) return
        val idx = lines.indexOfFirst {
            if (prod.id.isNotBlank()) it.product.id == prod.id
            else it.product.id.isBlank() &&
                it.product.name.equals(prod.name, ignoreCase = true) &&
                it.product.unit.equals(prod.unit, ignoreCase = true)
        }
        if (idx >= 0) {
            lines[idx] = PurchaseLineInput(prod, lines[idx].orderedQty + qty, unitCostMinor)
        } else {
            lines.add(PurchaseLineInput(prod, qty, unitCostMinor))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSwahili) "Oda ya Bidhaa (PR / PO / GRN)" else "Order Goods: PR / PO / GRN") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (suppliers.isEmpty()) {
                    Text(
                        if (isSwahili) "Sajili angalau msambazaji mmoja kwanza." else "Create at least one supplier first."
                    )
                } else {
                    Text(if (isSwahili) "Chagua Msambazaji" else "Supplier", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suppliers.take(12).forEach { sup ->
                            FilterChip(
                                selected = selectedSupplier?.id == sup.id,
                                onClick = { selectedSupplier = sup },
                                label = { Text(sup.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    HorizontalDivider()
                    Text(
                        if (isSwahili) "Ongeza Bidhaa Kwenye Oda (Bidhaa pekee)" else "Add Physical Product Line",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (excludedServiceCount > 0) {
                        Text(
                            if (isSwahili) {
                                "Huduma $excludedServiceCount zimeondolewa kwenye orodha hii — oda ya msambazaji ni kwa bidhaa pekee."
                            } else {
                                "$excludedServiceCount service item(s) hidden — supplier orders are for physical goods only."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.mutedText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = entryMode == "SELECT",
                            onClick = { entryMode = "SELECT" },
                            label = {
                                Text(
                                    if (isSwahili) "Chagua Bidhaa (${orderableProducts.size})" else "Select Product (${orderableProducts.size})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("po_entry_mode_select")
                        )
                        FilterChip(
                            selected = entryMode == "MANUAL",
                            onClick = { entryMode = "MANUAL" },
                            label = {
                                Text(
                                    if (isSwahili) "Andika Bidhaa Mpya" else "Type New Product",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            modifier = Modifier.testTag("po_entry_mode_manual")
                        )
                    }

                    if (entryMode == "SELECT") {
                        OutlinedTextField(
                            value = productQuery,
                            onValueChange = { next ->
                                productQuery = next
                                val nextMatches = SupplierOrderCatalogHelper.searchOrderableGoods(orderableProducts, next, limit = 16)
                                if (pickingProduct == null || nextMatches.none { it.id == pickingProduct?.id }) {
                                    val autoPick = nextMatches.firstOrNull()
                                    pickingProduct = autoPick
                                    if (autoPick != null) {
                                        addCostMode = CostEntryMode.UNIT_COST
                                        addCostStr = MoneyFormatter.minorToPlainInput(autoPick.purchasePriceMinor, currency)
                                    }
                                }
                            },
                            label = {
                                Text(if (isSwahili) "Andika kutafuta bidhaa, SKU, au barcode..." else "Type to search product, SKU, or barcode...")
                            },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            trailingIcon = {
                                if (productQuery.isNotEmpty()) {
                                    IconButton(onClick = { productQuery = "" }) {
                                        Icon(Icons.Filled.Close, contentDescription = if (isSwahili) "Futa utafutaji" else "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("po_product_search_input")
                        )
                        if (matchingProducts.isEmpty()) {
                            Text(
                                if (orderableProducts.isEmpty()) {
                                    if (isSwahili) "Hakuna bidhaa zilizosajiliwa bado. Tumia 'Andika Bidhaa Mpya' hapo juu."
                                    else "No physical products in catalog yet. Switch to 'Type New Product' above."
                                } else {
                                    if (isSwahili) "Hakuna bidhaa inayolingana na \"$productQuery\"."
                                    else "No product matches \"$productQuery\"."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        } else {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                matchingProducts.forEach { prod ->
                                    FilterChip(
                                        selected = pickingProduct?.id == prod.id,
                                        onClick = {
                                            pickingProduct = prod
                                            addCostMode = CostEntryMode.UNIT_COST
                                            addCostStr = MoneyFormatter.minorToPlainInput(prod.purchasePriceMinor, currency)
                                        },
                                        label = {
                                            Text(
                                                "${prod.name} (${prod.stockQty} ${prod.unit})",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier.testTag("po_pick_product_${prod.id}")
                                    )
                                }
                            }
                        }
                        if (productQuery.trim().isNotEmpty() && !SupplierOrderCatalogHelper.hasExactMatch(orderableProducts, productQuery)) {
                            OutlinedButton(
                                onClick = {
                                    customProductName = productQuery.trim()
                                    addCostMode = CostEntryMode.UNIT_COST
                                    addCostStr = "0"
                                    entryMode = "MANUAL"
                                },
                                modifier = Modifier.fillMaxWidth().testTag("po_switch_to_custom_from_search")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (isSwahili) "Andika kama bidhaa mpya: \"${productQuery.trim()}\""
                                    else "Add as new product: \"${productQuery.trim()}\""
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customProductName,
                            onValueChange = { customProductName = it.take(160) },
                            label = { Text(if (isSwahili) "Jina la Bidhaa*" else "Product Name*") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("po_custom_product_name_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = customProductUnit,
                                onValueChange = { customProductUnit = it.take(30) },
                                label = { Text(if (isSwahili) "Kipimo (Unit)" else "Unit") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("po_custom_product_unit_input")
                            )
                            OutlinedTextField(
                                value = customSellPriceStr,
                                onValueChange = { customSellPriceStr = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                                label = { Text(if (isSwahili) "Bei ya Kuuza" else "Sell Price") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("po_custom_product_sell_price_input")
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            SupplierOrderCatalogHelper.COMMON_UNITS.take(8).forEach { unitLabel ->
                                FilterChip(
                                    selected = customProductUnit.equals(unitLabel, ignoreCase = true),
                                    onClick = { customProductUnit = unitLabel },
                                    label = { Text(unitLabel, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = customCategory,
                            onValueChange = { customCategory = it.take(80) },
                            label = { Text(if (isSwahili) "Kundi la Bidhaa" else "Category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = addCostMode == CostEntryMode.UNIT_COST,
                            onClick = { addCostMode = CostEntryMode.UNIT_COST },
                            label = { Text(if (isSwahili) "Bei / Kimoja" else "Unit Cost") },
                            modifier = Modifier.testTag("po_cost_mode_unit")
                        )
                        FilterChip(
                            selected = addCostMode == CostEntryMode.TOTAL_BATCH_COST,
                            onClick = { addCostMode = CostEntryMode.TOTAL_BATCH_COST },
                            label = { Text(if (isSwahili) "Jumla ya Mstari" else "Total Line Cost") },
                            modifier = Modifier.testTag("po_cost_mode_total")
                        )
                    }
                    val draftQty = addQtyStr.toLongOrNull() ?: 0L
                    val draftRawCost = MoneyFormatter.parseInputToMinor(addCostStr, currency)
                    val draftUnitCost = PurchaseCostCalculator.resolveUnitCostMinor(draftRawCost, draftQty, addCostMode)
                    val canAddLine = draftQty > 0L && (
                        (entryMode == "SELECT" && pickingProduct != null) ||
                            (entryMode == "MANUAL" && customProductName.trim().isNotEmpty())
                        )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = addQtyStr,
                            onValueChange = { addQtyStr = it.filter { ch -> ch.isDigit() } },
                            label = { Text(if (isSwahili) "Idadi" else "Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("po_line_qty_input")
                        )
                        OutlinedTextField(
                            value = addCostStr,
                            onValueChange = { addCostStr = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                            label = {
                                Text(
                                    if (addCostMode == CostEntryMode.TOTAL_BATCH_COST)
                                        (if (isSwahili) "Jumla ($currency)" else "Total ($currency)")
                                    else
                                        (if (isSwahili) "Bei/Kimoja" else "Unit Cost")
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("po_line_cost_input")
                        )
                        OutlinedButton(
                            enabled = canAddLine,
                            onClick = {
                                val q = addQtyStr.toLongOrNull() ?: 0L
                                val c = PurchaseCostCalculator.resolveUnitCostMinor(
                                    enteredAmountMinor = MoneyFormatter.parseInputToMinor(addCostStr, currency),
                                    quantity = q,
                                    mode = addCostMode
                                )
                                if (q > 0L) {
                                    if (entryMode == "SELECT") {
                                        val prod = pickingProduct ?: return@OutlinedButton
                                        addOrMergeLine(prod, q, c)
                                    } else {
                                        val name = customProductName.trim()
                                        if (name.isNotEmpty()) {
                                            val sellMinor = MoneyFormatter.parseInputToMinor(customSellPriceStr, currency)
                                            val draft = SupplierOrderCatalogHelper.buildCustomGoodDraft(
                                                name = name,
                                                unit = customProductUnit,
                                                unitCostMinor = c,
                                                sellingPriceMinor = sellMinor,
                                                category = customCategory
                                            )
                                            addOrMergeLine(draft, q, c)
                                            customProductName = ""
                                            customSellPriceStr = ""
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.testTag("add_po_line_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = if (isSwahili) "Ongeza bidhaa kwenye oda" else "Add product to PO")
                        }
                    }
                    if (draftQty > 0L && draftRawCost > 0L) {
                        Text(
                            text = if (isSwahili)
                                "Bei/kimoja: ${MoneyFormatter.format(draftUnitCost, currency)} • Jumla: ${MoneyFormatter.format(draftUnitCost * draftQty, currency)}"
                            else
                                "Unit Cost: ${MoneyFormatter.format(draftUnitCost, currency)} • Line Total: ${MoneyFormatter.format(draftUnitCost * draftQty, currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val picked = if (entryMode == "SELECT") pickingProduct else null
                    val compareSellPrice = picked?.sellingPriceMinor
                        ?: MoneyFormatter.parseInputToMinor(customSellPriceStr, currency)
                    if (compareSellPrice > 0L && addCostMode == CostEntryMode.UNIT_COST &&
                        PurchaseCostCalculator.isSuspiciousBatchTotalCost(draftUnitCost, compareSellPrice, draftQty)
                    ) {
                        OutlinedButton(
                            onClick = { addCostMode = CostEntryMode.TOTAL_BATCH_COST },
                            modifier = Modifier.testTag("po_convert_total_cost_button")
                        ) {
                            val unitEst = PurchaseCostCalculator.suggestUnitCostFromBatchTotal(draftUnitCost, draftQty)
                            Text(
                                if (isSwahili)
                                    "Bei kubwa kuliko ya kuuza — tumia kama jumla (${MoneyFormatter.format(unitEst, currency)}/kimoja)"
                                else
                                    "Cost > sell price — switch to Total (${MoneyFormatter.format(unitEst, currency)}/unit)"
                            )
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
                                        Column(Modifier.weight(1f)) {
                                            val newTag = if (line.product.id.isBlank()) {
                                                if (isSwahili) " [MPYA]" else " [NEW]"
                                            } else ""
                                            Text(
                                                "${line.product.name}$newTag: ${line.orderedQty} ${line.product.unit} × ${MoneyFormatter.format(line.unitCostMinor, currency)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (line.product.id.isBlank()) FontWeight.SemiBold else FontWeight.Normal
                                            )
                                            if (line.product.id.isBlank()) {
                                                Text(
                                                    if (isSwahili) "Itasajiliwa stoo moja kwa moja kama bidhaa" else "Will be added to inventory as a new product",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = posColors.accentBlue
                                                )
                                            }
                                        }
                                        IconButton(onClick = { lines.removeAt(idx) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = if (isSwahili) "Ondoa bidhaa" else "Remove PO item", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                HorizontalDivider()
                                Text(
                                    (if (isSwahili) "Jumla ya Gharama: " else "Total Cost: ") + MoneyFormatter.format(totalCostMinor, currency),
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
                            label = { Text(if (isSwahili) "Imelipwa ($currency)" else "Paid ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = invoice,
                            onValueChange = { invoice = it },
                            label = { Text(if (isSwahili) "Namba ya Bili" else "Supplier Bill #") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(if (isSwahili) "Maelezo" else "Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(if (isSwahili) "Hatua ya Manunuzi" else "Procurement Stage", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "RECEIVED" to (if (isSwahili) "Pokea Sasa (GRN)" else "Receive Now (GRN)"),
                            "ORDERED" to (if (isSwahili) "Oda (PO)" else "Purchase Order"),
                            "REQUESTED" to (if (isSwahili) "Ombi (PR)" else "Purchase Request")
                        ).forEach { (stage, label) ->
                            FilterChip(
                                selected = docStage == stage,
                                onClick = { docStage = stage },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("po_stage_${stage.lowercase()}")
                            )
                        }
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
                        val paid = if (docStage == "REQUESTED") 0L else MoneyFormatter.parseInputToMinor(paidStr, currency)
                        if (onCreateWithStage != null) {
                            onCreateWithStage(sup, lines.toList(), paid, invoice.trim(), notes.trim(), receiveNow, docStage)
                        } else {
                            onCreate(sup, lines.toList(), paid, invoice.trim(), notes.trim(), receiveNow)
                        }
                    }
                }
            ) {
                val actionLabel = when (docStage) {
                    "REQUESTED" -> if (isSwahili) "Tuma PR (${lines.size})" else "Submit PR (${lines.size})"
                    "ORDERED" -> if (isSwahili) "Hifadhi PO (${lines.size})" else "Create PO (${lines.size})"
                    else -> if (isSwahili) "Pokea GRN (${lines.size})" else "Post GRN (${lines.size})"
                }
                Text(actionLabel)
            }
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
        val goods = SupplierOrderCatalogHelper.filterOrderableGoods(products)
        val fromPo = goods.filter { it.id in candidateIds }
        fromPo.ifEmpty { goods }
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
    timezone: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val posColors = LocalPosColors.current
    val today = remember(timezone) {
        runCatching { LocalDate.now(ZoneId.of(timezone)) }.getOrElse { LocalDate.now() }
    }
    var overdueOnly by remember { mutableStateOf(false) }
    val openBillsByCustomer = remember(sales) {
        sales.asSequence()
            .filter { it.status in setOf("COMPLETED", "PARTIALLY_REFUNDED") }
            .map { sale ->
                OpenBill(
                    partyId = sale.customerId,
                    partyName = sale.customerName.ifBlank { "Walk-in" },
                    reference = sale.receiptNumber,
                    dueDateIso = sale.dueDateIso,
                    balanceMinor = if (sale.balanceMinor > 0L) sale.balanceMinor else sale.dueAmountMinor
                )
            }
            .groupBy { it.partyId }
    }
    val recipients = remember(customers, openBillsByCustomer, today) {
        customers.mapNotNull { customer ->
            if (customer.outstandingBalanceMinor <= 0L) return@mapNotNull null
            val overdueBills = CreditControlEngine.overdueBills(openBillsByCustomer[customer.id].orEmpty(), today)
            PaymentReminderRecipient(
                customer = customer,
                overdueBills = overdueBills,
                overdueMinor = overdueBills.overdueBalanceMinorSaturated()
            )
        }.sortedWith(
            compareByDescending<PaymentReminderRecipient> { it.overdueMinor }
                .thenByDescending { it.customer.outstandingBalanceMinor }
        )
    }
    val debtors = remember(recipients, overdueOnly) {
        if (overdueOnly) recipients.filter { it.overdueBills.isNotEmpty() } else recipients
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !overdueOnly,
                        onClick = { overdueOnly = false },
                        label = { Text(if (isSwahili) "Madeni yote" else "All balances") },
                        modifier = Modifier.testTag("reminder_filter_all")
                    )
                    FilterChip(
                        selected = overdueOnly,
                        onClick = { overdueOnly = true },
                        label = { Text(if (isSwahili) "Yaliyochelewa" else "Overdue only") },
                        modifier = Modifier.testTag("reminder_filter_overdue")
                    )
                }
                if (debtors.isEmpty()) {
                    Text(
                        if (isSwahili) {
                            if (overdueOnly) "Hakuna ankara zilizochelewa kwa sasa." else "Hakuna wateja wenye madeni kwa sasa."
                        } else {
                            if (overdueOnly) "No overdue invoices right now." else "No customers with outstanding receivable balances."
                        }
                    )
                } else {
                    debtors.forEach { recipient ->
                        val cust = recipient.customer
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
                                        if (isSwahili) {
                                            "Jumla: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)} • Yamechelewa ${recipient.overdueBills.size}: ${MoneyFormatter.format(recipient.overdueMinor, currency)}"
                                        } else {
                                            "Outstanding: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)} • Overdue ${recipient.overdueBills.size}: ${MoneyFormatter.format(recipient.overdueMinor, currency)}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (recipient.overdueBills.isNotEmpty()) posColors.danger else posColors.warning
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        val invoiceLines = recipient.overdueBills.take(10).joinToString(separator = "\n") { agedBill ->
                                            val bill = agedBill.bill
                                            if (isSwahili) {
                                                "- ${bill.reference.ifBlank { "Ankara" }}: ${MoneyFormatter.format(bill.balanceMinor, currency)}, tarehe ${bill.dueDateIso.take(10)} (${agedBill.daysOverdue} siku)"
                                            } else {
                                                "- ${bill.reference.ifBlank { "Invoice" }}: ${MoneyFormatter.format(bill.balanceMinor, currency)}, due ${bill.dueDateIso.take(10)} (${agedBill.daysOverdue} days overdue)"
                                            }
                                        } + if (recipient.overdueBills.size > 10) {
                                            if (isSwahili) "\n...na ankara ${recipient.overdueBills.size - 10} zaidi." else "\n...and ${recipient.overdueBills.size - 10} more invoices."
                                        } else ""
                                        val msg = if (isSwahili) {
                                            buildString {
                                                append("Habari ${cust.name}, huu ni ukumbusho wa malipo kutoka $businessName. ")
                                                append("Salio lote: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}. ")
                                                append("Salio lililochelewa: ${MoneyFormatter.format(recipient.overdueMinor, currency)}.")
                                                if (invoiceLines.isNotBlank()) append("\nAnkara zilizochelewa:\n$invoiceLines")
                                                append("\nAsante.")
                                            }
                                        } else {
                                            buildString {
                                                append("Hello ${cust.name}, friendly payment reminder from $businessName. ")
                                                append("Total outstanding: ${MoneyFormatter.format(cust.outstandingBalanceMinor, currency)}. ")
                                                append("Overdue balance: ${MoneyFormatter.format(recipient.overdueMinor, currency)}.")
                                                if (invoiceLines.isNotBlank()) append("\nOverdue invoices:\n$invoiceLines")
                                                append("\nThank you!")
                                            }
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
                            debtors.forEach { recipient ->
                                val customer = recipient.customer
                                appendLine("- ${customer.name} (${customer.phone}): ${MoneyFormatter.format(customer.outstandingBalanceMinor, currency)}")
                                recipient.overdueBills.forEach { agedBill ->
                                    appendLine("  ${agedBill.bill.reference.ifBlank { "Invoice" }}: ${MoneyFormatter.format(agedBill.bill.balanceMinor, currency)} — ${agedBill.daysOverdue} days overdue")
                                }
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

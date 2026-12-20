package space.altavox.ui.omnia

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Branch
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaRecordRef

@Composable
fun OmniaQuickEditDialog(
    record: OmniaRecordRef,
    currency: String,
    isSwahili: Boolean,
    onSave: (Map<String, String>, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(record) { mutableStateOf(record.fields["name"].orEmpty().ifBlank { record.title }) }
    var category by remember(record) { mutableStateOf(record.fields["category"].orEmpty()) }
    var sku by remember(record) { mutableStateOf(record.fields["sku"].orEmpty()) }
    var sellingInput by remember(record) {
        val m = record.fields["sellingPriceMinor"]?.toLongOrNull() ?: 0L
        mutableStateOf(MoneyFormatter.minorToPlainInput(m, currency))
    }
    var costInput by remember(record) {
        val m = record.fields["purchasePriceMinor"]?.toLongOrNull() ?: 0L
        mutableStateOf(MoneyFormatter.minorToPlainInput(m, currency))
    }
    var minStock by remember(record) { mutableStateOf(record.fields["minStockLevel"] ?: "5") }
    var phone by remember(record) { mutableStateOf(record.fields["phone"].orEmpty()) }
    var secondaryPhone by remember(record) { mutableStateOf(record.fields["secondaryPhone"].orEmpty()) }
    var email by remember(record) { mutableStateOf(record.fields["email"].orEmpty()) }
    var address by remember(record) { mutableStateOf(record.fields["address"] ?: record.fields["location"].orEmpty()) }
    var contactPerson by remember(record) { mutableStateOf(record.fields["contactPerson"].orEmpty()) }
    var creditLimitInput by remember(record) {
        val m = record.fields["creditLimitMinor"]?.toLongOrNull() ?: 0L
        mutableStateOf(MoneyFormatter.minorToPlainInput(m, currency))
    }
    var code by remember(record) { mutableStateOf(record.fields["code"].orEmpty()) }
    var managerName by remember(record) { mutableStateOf(record.fields["managerName"].orEmpty()) }
    var notes by remember(record) { mutableStateOf(record.fields["notes"].orEmpty()) }
    var reason by remember(record) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "${if (isSwahili) "Hariri" else "Quick Edit"} ${record.entityType.label(isSwahili)}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isSwahili) "Jina" else "Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("omnia_qe_name")
                )
                when (record.entityType) {
                    OmniaEntityType.PRODUCT, OmniaEntityType.SERVICE -> {
                        OutlinedTextField(
                            value = category,
                            onValueChange = { category = it },
                            label = { Text(if (isSwahili) "Kategoria" else "Category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = sku,
                            onValueChange = { sku = it },
                            label = { Text("SKU") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = sellingInput,
                            onValueChange = { sellingInput = it },
                            label = { Text("${if (isSwahili) "Bei ya Kuuza" else "Selling Price"} ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("omnia_qe_sell_price")
                        )
                        OutlinedTextField(
                            value = costInput,
                            onValueChange = { costInput = it },
                            label = { Text("${if (isSwahili) "Bei ya Kununua" else "Purchase Cost"} ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (record.entityType == OmniaEntityType.PRODUCT) {
                            OutlinedTextField(
                                value = minStock,
                                onValueChange = { minStock = it.filter(Char::isDigit) },
                                label = { Text(if (isSwahili) "Kiwango cha Chini cha Stoo" else "Min Stock Level") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    OmniaEntityType.CUSTOMER, OmniaEntityType.DEBTOR -> {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(if (isSwahili) "Simu Kuu" else "Primary Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = secondaryPhone,
                            onValueChange = { secondaryPhone = it },
                            label = { Text(if (isSwahili) "Namba ya Malipo / SIM" else "Payment / SIM Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = creditLimitInput,
                            onValueChange = { creditLimitInput = it },
                            label = { Text("${if (isSwahili) "Kikomo cha Mkopo" else "Credit Limit"} ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(if (isSwahili) "Maelezo" else "Notes") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OmniaEntityType.SUPPLIER -> {
                        OutlinedTextField(
                            value = contactPerson,
                            onValueChange = { contactPerson = it },
                            label = { Text(if (isSwahili) "Mtu wa Mawasiliano" else "Contact Person") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(if (isSwahili) "Simu" else "Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(if (isSwahili) "Anuani" else "Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OmniaEntityType.WAREHOUSE -> {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(if (isSwahili) "Eneo" else "Location") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OmniaEntityType.BRANCH -> {
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it },
                            label = { Text(if (isSwahili) "Msimbo wa Tawi" else "Branch Code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(if (isSwahili) "Simu" else "Phone") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text(if (isSwahili) "Anuani" else "Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = managerName,
                            onValueChange = { managerName = it },
                            label = { Text(if (isSwahili) "Meneja" else "Manager") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    else -> Unit
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(if (isSwahili) "Sababu ya mabadiliko (hiari)" else "Change note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val map = buildMap {
                        put("name", name.trim())
                        when (record.entityType) {
                            OmniaEntityType.PRODUCT, OmniaEntityType.SERVICE -> {
                                put("category", category.trim())
                                put("sku", sku.trim())
                                put("sellingPriceMinor", MoneyFormatter.parseInputToMinor(sellingInput, currency).toString())
                                put("purchasePriceMinor", MoneyFormatter.parseInputToMinor(costInput, currency).toString())
                                put("minStockLevel", minStock.ifBlank { "0" })
                            }
                            OmniaEntityType.CUSTOMER, OmniaEntityType.DEBTOR -> {
                                put("phone", phone.trim())
                                put("secondaryPhone", secondaryPhone.trim())
                                put("email", email.trim())
                                put("creditLimitMinor", MoneyFormatter.parseInputToMinor(creditLimitInput, currency).toString())
                                put("notes", notes.trim())
                            }
                            OmniaEntityType.SUPPLIER -> {
                                put("contactPerson", contactPerson.trim())
                                put("phone", phone.trim())
                                put("email", email.trim())
                                put("address", address.trim())
                            }
                            OmniaEntityType.WAREHOUSE -> put("location", address.trim())
                            OmniaEntityType.BRANCH -> {
                                put("code", code.trim())
                                put("phone", phone.trim())
                                put("address", address.trim())
                                put("managerName", managerName.trim())
                            }
                            else -> Unit
                        }
                    }
                    onSave(map, reason.trim())
                },
                modifier = Modifier.testTag("omnia_qe_save")
            ) { Text(if (isSwahili) "Hifadhi" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") }
        }
    )
}

@Composable
fun OmniaStockAdjustDialog(
    record: OmniaRecordRef,
    isSwahili: Boolean,
    onSubmit: (type: String, delta: Long, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember { mutableStateOf("ADD") }
    var qtyText by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }
    val qty = qtyText.toLongOrNull() ?: 0L
    val currentQty = record.numericHints["stockQty"] ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${if (isSwahili) "Rekebisha Stoo" else "Adjust Stock"}: ${record.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${if (isSwahili) "Stoo ya sasa" else "Current stock"}: $currentQty")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ADD" to "Add", "REMOVE" to "Remove", "DAMAGE" to "Damaged").forEach { (key, label) ->
                        FilterChip(selected = mode == key, onClick = { mode = key }, label = { Text(label) })
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter(Char::isDigit) },
                    label = { Text(if (isSwahili) "Idadi" else "Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("omnia_adjust_qty")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(if (isSwahili) "Sababu (lazima)" else "Reason (required)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("omnia_adjust_reason")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = qty > 0L && reason.trim().length >= 2,
                onClick = {
                    val delta = if (mode == "ADD") qty else -qty
                    val type = if (mode == "DAMAGE") "DAMAGE" else "ADJUSTMENT"
                    onSubmit(type, delta, reason.trim())
                },
                modifier = Modifier.testTag("omnia_adjust_submit")
            ) { Text(if (isSwahili) "Hifadhi" else "Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") }
        }
    )
}

@Composable
fun OmniaTransferDialog(
    record: OmniaRecordRef,
    branches: List<Branch>,
    isSwahili: Boolean,
    onSubmit: (targetBranchId: String, qty: Long, reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    val candidates = remember(branches, record.branchId) { branches.filter { it.id != record.branchId } }
    var targetId by remember(candidates) { mutableStateOf(candidates.firstOrNull()?.id.orEmpty()) }
    var qtyText by remember { mutableStateOf("1") }
    var reason by remember { mutableStateOf("") }
    val qty = qtyText.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${if (isSwahili) "Hamisha" else "Transfer"}: ${record.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (candidates.isEmpty()) {
                    Text(
                        if (isSwahili) "Ongeza tawi la pili kwanza kwenye Mipangilio."
                        else "Add a second branch in Settings before requesting a stock transfer.",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(if (isSwahili) "Tawi lengwa:" else "Destination branch:", style = MaterialTheme.typography.labelLarge)
                    candidates.forEach { br ->
                        FilterChip(
                            selected = targetId == br.id,
                            onClick = { targetId = br.id },
                            label = { Text(br.name) }
                        )
                    }
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter(Char::isDigit) },
                        label = { Text(if (isSwahili) "Idadi" else "Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(if (isSwahili) "Sababu" else "Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetId.isNotBlank() && qty > 0L,
                onClick = { onSubmit(targetId, qty, reason.trim()) },
                modifier = Modifier.testTag("omnia_transfer_submit")
            ) { Text(if (isSwahili) "Tuma Ombi" else "Request Transfer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") }
        }
    )
}

@Composable
fun OmniaDebtPaymentDialog(
    record: OmniaRecordRef,
    currency: String,
    isSwahili: Boolean,
    onSubmit: (amountMinor: Long) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember(record) {
        mutableStateOf(MoneyFormatter.minorToPlainInput(record.amountMinor, currency))
    }
    val parsedMinor = MoneyFormatter.parseInputToMinor(amountText, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${if (isSwahili) "Malipo ya Deni" else "Debt Payment"}: ${record.title}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${if (isSwahili) "Salio" else "Outstanding"}: ${MoneyFormatter.format(record.amountMinor, currency)}")
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("${if (isSwahili) "Kiasi Kilicholipwa" else "Amount Paid"} ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("omnia_debt_pay_amount")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = parsedMinor > 0L,
                onClick = { onSubmit(parsedMinor) },
                modifier = Modifier.testTag("omnia_debt_pay_submit")
            ) { Text(if (isSwahili) "Rekodi" else "Record") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (isSwahili) "Ghairi" else "Cancel") }
        }
    )
}

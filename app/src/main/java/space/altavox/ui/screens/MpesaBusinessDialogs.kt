package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessVaultGoal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditLipaSettingsDialog(
    business: Business,
    currency: String,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSave: (Business) -> Unit
) {
    var lipaNumber by remember { mutableStateOf(business.lipaNumber) }
    var lipaNetwork by remember { mutableStateOf(business.lipaNetwork.ifBlank { "MPESA" }) }
    var lipaName by remember { mutableStateOf(business.lipaAccountName.ifBlank { business.name }) }
    var paybillNumber by remember { mutableStateOf(business.paybillNumber) }
    var paybillAccount by remember { mutableStateOf(business.paybillAccount) }
    val scale = MoneyFormatter.minorUnitScale(currency)
    var floatTargetInput by remember {
        mutableStateOf(if (business.mobileMoneyFloatTargetMinor > 0L) (business.mobileMoneyFloatTargetMinor / scale).toString() else "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Mipangilio ya Lipa Namba" else "Merchant Lipa & Paybill Setup") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (isSw) "Mtandao Mkuu" else "Primary Network", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("MPESA", "MIXX_BY_YAS", "AIRTEL_MONEY", "HALOPESA").forEach { net ->
                        FilterChip(
                            selected = lipaNetwork == net,
                            onClick = { lipaNetwork = net },
                            label = { Text(net.replace("_", " ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = lipaNumber,
                    onValueChange = { lipaNumber = it.take(40) },
                    label = { Text("Lipa Namba / Till No.") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("edit_lipa_number_input")
                )
                OutlinedTextField(
                    value = lipaName,
                    onValueChange = { lipaName = it.take(100) },
                    label = { Text(if (isSw) "Jina la Biashara kwenye Lipa" else "Merchant Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = paybillNumber,
                    onValueChange = { paybillNumber = it.take(40) },
                    label = { Text("Paybill Business No. (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = paybillAccount,
                    onValueChange = { paybillAccount = it.take(60) },
                    label = { Text("Paybill Account Ref (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = floatTargetInput,
                    onValueChange = { floatTargetInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (isSw) "Lengo la Wakala Float ($currency)" else "Wakala Float Target ($currency)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetMinor = MoneyFormatter.parseInputToMinor(floatTargetInput, currency)
                    onSave(
                        business.copy(
                            lipaNumber = lipaNumber.trim(),
                            lipaNetwork = lipaNetwork,
                            lipaAccountName = lipaName.trim(),
                            paybillNumber = paybillNumber.trim(),
                            paybillAccount = paybillAccount.trim(),
                            mobileMoneyFloatTargetMinor = targetMinor
                        )
                    )
                },
                modifier = Modifier.testTag("save_lipa_settings_button")
            ) {
                Text(if (isSw) "Hifadhi" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateVaultGoalDialog(
    currency: String,
    isSw: Boolean,
    defaultCategory: String,
    defaultTargetMinor: Long,
    onDismiss: () -> Unit,
    onSave: (BusinessVaultGoal) -> Unit
) {
    val scale = MoneyFormatter.minorUnitScale(currency)
    var category by remember { mutableStateOf(defaultCategory) }
    var title by remember {
        mutableStateOf(
            when (defaultCategory) {
                "TAX_RESERVE" -> if (isSw) "Kibubu cha Kodi ya TRA" else "TRA VAT & Tax Reserve"
                "RENT" -> if (isSw) "Kodi ya Pango ya Duka" else "Shop Rent Vault"
                "RESTOCK" -> if (isSw) "Mtaji wa Kujaza Stoo" else "Inventory Restock Fund"
                else -> ""
            }
        )
    }
    var targetInput by remember {
        mutableStateOf(if (defaultTargetMinor > 0L) (defaultTargetMinor / scale).toString() else "500000")
    }
    var unlockDateIso by remember { mutableStateOf("") }
    var lockUntilTarget by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Unda Kibubu cha Biashara" else "New Business Vault Goal") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TAX_RESERVE", "RESTOCK", "RENT", "PAYROLL", "EMERGENCY").forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = {
                                category = cat
                                if (title.isBlank()) {
                                    title = cat.replace("_", " ")
                                }
                            },
                            label = { Text(cat.replace("_", " ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text(if (isSw) "Jina la Kibubu" else "Vault Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_goal_title_input")
                )
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (isSw) "Lengo ($currency)" else "Target Amount ($currency)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("vault_goal_target_input")
                )
                OutlinedTextField(
                    value = unlockDateIso,
                    onValueChange = { unlockDateIso = it.take(20) },
                    label = { Text("Unlock Date YYYY-MM-DD (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = lockUntilTarget, onCheckedChange = { lockUntilTarget = it })
                    Text(
                        if (isSw) "Funga kutoa fedha hadi lengo lifikiwe" else "Lock withdrawals until target is reached",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            val targetMinor = MoneyFormatter.parseInputToMinor(targetInput, currency)
            Button(
                enabled = title.trim().length >= 2 && targetMinor > 0L,
                onClick = {
                    onSave(
                        BusinessVaultGoal(
                            title = title.trim(),
                            category = category,
                            targetAmountMinor = targetMinor,
                            unlockDateIso = unlockDateIso.trim(),
                            lockedUntilGoal = lockUntilTarget
                        )
                    )
                },
                modifier = Modifier.testTag("save_vault_goal_button")
            ) {
                Text(if (isSw) "Hifadhi" else "Create Vault")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

@Composable
fun VaultBalanceActionDialog(
    goal: BusinessVaultGoal,
    isWithdraw: Boolean,
    currency: String,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (amountMinor: Long, method: String, forceUnlock: Boolean) -> Unit
) {
    var amountInput by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("MPESA") }
    var confirmEarlyBreak by remember { mutableStateOf(false) }
    val needsEarlyUnlock = isWithdraw && goal.lockedUntilGoal && goal.targetAmountMinor > 0L && goal.savedAmountMinor < goal.targetAmountMinor

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isWithdraw) {
                    if (isSw) "Toa kwenye ${goal.title}" else "Withdraw from ${goal.title}"
                } else {
                    if (isSw) "Weka kwenye ${goal.title}" else "Deposit to ${goal.title}"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    (if (isSw) "Salio la sasa: " else "Current vault balance: ") +
                        MoneyFormatter.format(goal.savedAmountMinor, currency),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (isSw) "Kiasi ($currency)" else "Amount ($currency)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("vault_action_amount_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("MPESA", "CASH", "BANK").forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                    }
                }
                if (needsEarlyUnlock) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = confirmEarlyBreak, onCheckedChange = { confirmEarlyBreak = it })
                        Text(
                            if (isSw) "Vunja lock ya kibubu kabla ya lengo" else "Unlock vault early before target reached",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            val amountMinor = MoneyFormatter.parseInputToMinor(amountInput, currency)
            val validWithdraw = !isWithdraw || (amountMinor <= goal.savedAmountMinor && (!needsEarlyUnlock || confirmEarlyBreak))
            Button(
                enabled = amountMinor > 0L && validWithdraw,
                onClick = { onSubmit(amountMinor, method, confirmEarlyBreak) },
                modifier = Modifier.testTag("confirm_vault_action_button")
            ) {
                Text(if (isWithdraw) (if (isSw) "Toa" else "Withdraw") else (if (isSw) "Weka" else "Deposit"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MpesaContraTransferDialog(
    accounts: List<BankAccount>,
    currency: String,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onTransfer: (BankAccount, Boolean, Long) -> Unit
) {
    var selectedAcc by remember { mutableStateOf(accounts.first()) }
    var fromCashToFloat by remember { mutableStateOf(true) }
    var amountInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Hamisha Fedha: Cash <-> Float" else "Contra Transfer: Cash <-> Mobile Float") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = selectedAcc.id == acc.id,
                            onClick = { selectedAcc = acc },
                            label = { Text(acc.accountName.ifBlank { acc.bankName }) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = fromCashToFloat,
                        onClick = { fromCashToFloat = true },
                        label = { Text(if (isSw) "Droo -> Float" else "Cash -> Float") }
                    )
                    FilterChip(
                        selected = !fromCashToFloat,
                        onClick = { fromCashToFloat = false },
                        label = { Text(if (isSw) "Float -> Droo" else "Float -> Cash") }
                    )
                }
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (isSw) "Kiasi ($currency)" else "Transfer Amount ($currency)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("contra_transfer_amount_input")
                )
            }
        },
        confirmButton = {
            val amountMinor = MoneyFormatter.parseInputToMinor(amountInput, currency)
            Button(
                enabled = amountMinor > 0L,
                onClick = { onTransfer(selectedAcc, fromCashToFloat, amountMinor) },
                modifier = Modifier.testTag("confirm_contra_transfer_button")
            ) {
                Text(if (isSw) "Hamisha" else "Transfer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

@Composable
fun AddFloatTillAccountDialog(
    currency: String,
    isSw: Boolean,
    onDismiss: () -> Unit,
    onSave: (BankAccount) -> Unit
) {
    var providerName by remember { mutableStateOf("M-Pesa Wakala Float") }
    var tillNumber by remember { mutableStateOf("") }
    var openingInput by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Ongeza Akaunti ya Mobile Float" else "Add Mobile Money Float / Till Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = providerName,
                    onValueChange = { providerName = it.take(80) },
                    label = { Text(if (isSw) "Jina (Mf. M-Pesa Float / Till)" else "Account Label (e.g. M-Pesa Float)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = tillNumber,
                    onValueChange = { tillNumber = it.take(40) },
                    label = { Text(if (isSw) "Namba ya Wakala / Lipa" else "Till / Wakala Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openingInput,
                    onValueChange = { openingInput = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(if (isSw) "Salio la Kuanzia ($currency)" else "Opening Float Balance ($currency)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val openingMinor = MoneyFormatter.parseInputToMinor(openingInput, currency)
            Button(
                enabled = providerName.trim().length >= 2,
                onClick = {
                    onSave(
                        BankAccount(
                            bankName = providerName.trim(),
                            accountName = providerName.trim(),
                            accountNumber = tillNumber.trim().ifBlank { "MOBILE_FLOAT" },
                            branchName = "Mobile Money Float",
                            openingBalanceMinor = openingMinor,
                            balanceMinor = openingMinor
                        )
                    )
                },
                modifier = Modifier.testTag("save_float_account_button")
            ) {
                Text(if (isSw) "Hifadhi" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isSw) "Ghairi" else "Cancel") } }
    )
}

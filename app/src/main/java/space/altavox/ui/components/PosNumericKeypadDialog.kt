package space.altavox.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Product
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.math.BigDecimal

/**
 * Custom 48dp+ touch-target numeric keypad to avoid triggering the system keyboard
 * during fast 360dp cashier checkout, quantity entry, and PIN override flows.
 */
@Composable
fun PosNumericKeypad(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    allowDecimal: Boolean = false,
    maxLength: Int = 12,
    showDoubleZeroWhenNoDecimal: Boolean = true
) {
    val rows = remember(allowDecimal, showDoubleZeroWhenNoDecimal) {
        val bottomLeft = when {
            allowDecimal -> "."
            showDoubleZeroWhenNoDecimal -> "00"
            else -> "C"
        }
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(bottomLeft, "0", "⌫")
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                row.forEach { key ->
                    val tagSuffix = when (key) {
                        "." -> "dot"
                        "⌫" -> "backspace"
                        "C" -> "clear"
                        else -> key
                    }
                    val desc = when (key) {
                        "." -> "Decimal point"
                        "⌫" -> "Backspace"
                        "C" -> "Clear"
                        "00" -> "Double zero"
                        else -> "Digit $key"
                    }
                    FilledTonalButton(
                        onClick = {
                            when (key) {
                                "C" -> onValueChange("")
                                "⌫" -> if (value.isNotEmpty()) onValueChange(value.dropLast(1))
                                "." -> if (allowDecimal && !value.contains(".") && value.length < maxLength) {
                                    onValueChange(if (value.isEmpty()) "0." else "$value.")
                                }
                                "00" -> if (value.isNotEmpty() && value != "0" && value.length + 2 <= maxLength) {
                                    onValueChange("${value}00")
                                } else if (value.isEmpty()) {
                                    onValueChange("0")
                                }
                                else -> if (value.length < maxLength) {
                                    val next = if (value == "0") key else "$value$key"
                                    onValueChange(next)
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .minimumInteractiveComponentSize()
                            .semantics { contentDescription = desc }
                            .testTag("keypad_btn_$tagSuffix")
                    ) {
                        if (key == "⌫") {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Backspace",
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = { onValueChange("") },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("keypad_btn_clear")
            ) {
                Text("Clear", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun PosQuantityKeypadDialog(
    itemName: String,
    unitLabel: String,
    initialQty: BigDecimal,
    decimalPlaces: Int,
    availableStock: Long,
    isService: Boolean,
    allowNegativeStock: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal) -> Unit
) {
    val posColors = LocalPosColors.current
    val initialText = remember(itemName, decimalPlaces, initialQty) {
        if (decimalPlaces > 0) initialQty.stripTrailingZeros().toPlainString()
        else initialQty.toLong().coerceAtLeast(1L).toString()
    }
    var qtyInput by remember { mutableStateOf(initialText) }
    val parsed = qtyInput.toBigDecimalOrNull()
    val stockExceeded = !isService &&
        !allowNegativeStock &&
        parsed != null &&
        parsed > BigDecimal.valueOf(availableStock)
    val isValid = parsed != null && parsed > BigDecimal.ZERO && !stockExceeded

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Set Quantity", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("$itemName ($unitLabel)", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (stockExceeded) posColors.danger else posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = qtyInput.ifBlank { "0" },
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("qty_keypad_display")
                    )
                }
                if (!isService) {
                    Text(
                        text = if (allowNegativeStock) {
                            "In stock: $availableStock $unitLabel (negative stock allowed)"
                        } else {
                            "Available stock: $availableStock $unitLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (stockExceeded) posColors.danger else posColors.mutedText
                    )
                }
                if (stockExceeded) {
                    Text(
                        text = "Blocked: cannot exceed $availableStock $unitLabel. Turn on 'Allow selling without stock' in Settings to override.",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.danger,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("qty_keypad_stock_blocked_reason")
                    )
                }
                PosNumericKeypad(
                    value = qtyInput,
                    onValueChange = { raw ->
                        val dotIdx = raw.indexOf('.')
                        val filtered = if (decimalPlaces <= 0) {
                            raw.replace(".", "")
                        } else if (dotIdx >= 0 && raw.length - dotIdx - 1 > decimalPlaces) {
                            raw.substring(0, dotIdx + 1 + decimalPlaces)
                        } else {
                            raw
                        }
                        qtyInput = filtered
                    },
                    allowDecimal = decimalPlaces > 0,
                    showDoubleZeroWhenNoDecimal = false
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = { parsed?.let(onConfirm) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("qty_keypad_confirm_button")
            ) {
                Text("Apply Qty")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun PosPriceOverrideKeypadDialog(
    itemName: String,
    currency: String,
    currentPriceMinor: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val posColors = LocalPosColors.current
    val twoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
    var priceInput by remember(currentPriceMinor) {
        mutableStateOf(if (currentPriceMinor > 0L) MoneyFormatter.minorToPlainInput(currentPriceMinor, currency) else "")
    }
    val parsedMinor = MoneyFormatter.parseInputToMinor(priceInput, currency)
    val isValid = parsedMinor > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Edit Unit Price", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(itemName, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$currency ${priceInput.ifBlank { "0" }}",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("price_keypad_display")
                    )
                }
                PosNumericKeypad(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    allowDecimal = twoDec,
                    showDoubleZeroWhenNoDecimal = !twoDec
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = { onConfirm(parsedMinor) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("price_keypad_confirm_button")
            ) {
                Text("Update Price")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ManagerPinOverrideDialog(
    reason: String,
    onVerifyPin: (String, (Boolean) -> Unit) -> Unit,
    onApproved: () -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = posColors.warning)
        },
        title = {
            Text("Manager PIN Override", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (errorMsg != null) posColors.danger else posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (pinInput.isEmpty()) "Enter PIN" else "•".repeat(pinInput.length),
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .testTag("manager_pin_display")
                    )
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.danger,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("manager_pin_error")
                    )
                }
                PosNumericKeypad(
                    value = pinInput,
                    onValueChange = {
                        errorMsg = null
                        pinInput = it.filter(Char::isDigit).take(8)
                    },
                    allowDecimal = false,
                    maxLength = 8,
                    showDoubleZeroWhenNoDecimal = false
                )
            }
        },
        confirmButton = {
            Button(
                enabled = pinInput.length >= 4 && !isVerifying,
                onClick = {
                    isVerifying = true
                    onVerifyPin(pinInput) { approved ->
                        isVerifying = false
                        if (approved) {
                            onApproved()
                        } else {
                            errorMsg = "Incorrect Manager PIN. Check Settings > POS Terminal Policy."
                            pinInput = ""
                        }
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("manager_pin_confirm_button")
            ) {
                Text("Authorize")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ZeroPriceQuickSetDialog(
    product: Product,
    currency: String,
    canEditPriceDirectly: Boolean,
    onOpenInventory: () -> Unit,
    onRequestManagerPin: ((Long) -> Unit),
    onSaveAndAdd: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val twoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
    var priceInput by remember(product.id) { mutableStateOf("") }
    val parsedMinor = MoneyFormatter.parseInputToMinor(priceInput, currency)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = posColors.warning)
        },
        title = {
            Text("Set selling price first", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${product.name} (SKU: ${product.sku}) has a zero selling price and cannot be added to cart yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$currency ${priceInput.ifBlank { "0" }}",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("zero_price_input_display")
                    )
                }
                PosNumericKeypad(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    allowDecimal = twoDec,
                    showDoubleZeroWhenNoDecimal = !twoDec
                )
                OutlinedButton(
                    onClick = onOpenInventory,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("zero_price_open_inventory_button")
                ) {
                    Text("Open Item in Inventory")
                }
            }
        },
        confirmButton = {
            Button(
                enabled = parsedMinor > 0L,
                onClick = {
                    if (canEditPriceDirectly) {
                        onSaveAndAdd(parsedMinor)
                    } else {
                        onRequestManagerPin(parsedMinor)
                    }
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("zero_price_save_and_add_button")
            ) {
                Text(if (canEditPriceDirectly) "Set Price & Add" else "PIN & Set Price")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("zero_price_dismiss_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

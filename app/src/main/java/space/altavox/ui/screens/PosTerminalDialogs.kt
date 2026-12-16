package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.altavox.data.local.ParkedCartEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.DiningTable
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Sale
import space.altavox.ui.PosUiState
import space.altavox.ui.components.ManagerPinOverrideDialog
import space.altavox.ui.components.PosNumericKeypad
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PosDiscountDialog(
    title: String,
    currency: String,
    maxAllowedPct: Int,
    hasApplyDiscountPermission: Boolean,
    baseSubtotalMinor: Long,
    initialDiscountMinor: Long,
    initialDiscountPercent: Int,
    onVerifyManagerPin: (String, (Boolean) -> Unit) -> Unit,
    onApply: (discountMinor: Long, discountPercent: Int, pinOverrideAuthorized: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val haptic = LocalHapticFeedback.current
    val twoDec = MoneyFormatter.isTwoDecimalCurrency(currency)
    var isPercentMode by remember { mutableStateOf(initialDiscountMinor <= 0L) }
    var pctInput by remember {
        mutableStateOf(if (initialDiscountPercent > 0) initialDiscountPercent.toString() else "")
    }
    var fixedInput by remember {
        mutableStateOf(if (initialDiscountMinor > 0L) MoneyFormatter.minorToPlainInput(initialDiscountMinor, currency) else "")
    }
    var showPinDialog by remember { mutableStateOf(false) }

    val parsedPct = (pctInput.toIntOrNull() ?: 0).coerceIn(0, 100)
    val parsedFixedMinor = MoneyFormatter.parseInputToMinor(fixedInput, currency).coerceAtLeast(0L)
    val effectivePct = if (isPercentMode) parsedPct.toLong()
    else if (baseSubtotalMinor > 0L) (parsedFixedMinor * 100L) / baseSubtotalMinor else 0L
    val computedSavingMinor = if (isPercentMode) {
        (baseSubtotalMinor * parsedPct) / 100L
    } else {
        parsedFixedMinor.coerceAtMost(baseSubtotalMinor)
    }
    val exceedsRoleCap = !hasApplyDiscountPermission || effectivePct > maxAllowedPct

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isPercentMode,
                        onClick = { isPercentMode = true },
                        label = { Text("Percentage (%)") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("discount_mode_pct")
                    )
                    FilterChip(
                        selected = !isPercentMode,
                        onClick = { isPercentMode = false },
                        label = { Text("Fixed ($currency)") },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("discount_mode_fixed")
                    )
                }

                if (isPercentMode) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(5, 10, 15, 20).forEach { preset ->
                            val needsPin = !hasApplyDiscountPermission || preset > maxAllowedPct
                            FilterChip(
                                selected = parsedPct == preset && pctInput.isNotBlank(),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pctInput = preset.toString()
                                },
                                leadingIcon = if (needsPin) {
                                    { Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                } else null,
                                label = { Text("$preset%", fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("discount_preset_$preset")
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (exceedsRoleCap) posColors.warning else posColors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = if (isPercentMode) "${pctInput.ifBlank { "0" }}%" else "$currency ${fixedInput.ifBlank { "0" }}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth().testTag("discount_keypad_display")
                        )
                        Text(
                            text = "Estimated savings: ${MoneyFormatter.format(computedSavingMinor, currency)} (on ${MoneyFormatter.format(baseSubtotalMinor, currency)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.success
                        )
                    }
                }

                if (exceedsRoleCap) {
                    Surface(
                        color = posColors.warningContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("discount_cap_warning")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (!hasApplyDiscountPermission) {
                                    "Your role cannot apply discounts. Manager PIN required."
                                } else {
                                    "Exceeds your role limit ($maxAllowedPct%). Manager PIN required."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.warning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Role discount allowance: up to $maxAllowedPct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }

                PosNumericKeypad(
                    value = if (isPercentMode) pctInput else fixedInput,
                    onValueChange = { raw ->
                        if (isPercentMode) {
                            pctInput = raw.filter(Char::isDigit).take(3)
                        } else {
                            fixedInput = raw
                        }
                    },
                    allowDecimal = !isPercentMode && twoDec,
                    showDoubleZeroWhenNoDecimal = !isPercentMode && !twoDec
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val outMinor = if (isPercentMode) 0L else parsedFixedMinor
                    val outPct = if (isPercentMode) parsedPct else 0
                    if (exceedsRoleCap) {
                        showPinDialog = true
                    } else {
                        onApply(outMinor, outPct, false)
                    }
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("discount_apply_button")
            ) {
                Text(if (exceedsRoleCap) "PIN & Apply" else "Apply")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = { onApply(0L, 0, false) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("discount_clear_button")
                ) { Text("Clear") }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text("Cancel") }
            }
        }
    )

    if (showPinDialog) {
        ManagerPinOverrideDialog(
            reason = "Authorize discount ($effectivePct% / ${MoneyFormatter.format(computedSavingMinor, currency)})",
            onVerifyPin = onVerifyManagerPin,
            onApproved = {
                val outMinor = if (isPercentMode) 0L else parsedFixedMinor
                val outPct = if (isPercentMode) parsedPct else 0
                showPinDialog = false
                onApply(outMinor, outPct, true)
            },
            onDismiss = { showPinDialog = false }
        )
    }
}

@Composable
internal fun HoldBillNameDialog(
    defaultLabel: String,
    reserveStock: Boolean,
    onConfirmHold: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    var labelInput by remember(defaultLabel) { mutableStateOf(defaultLabel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Park / Hold Current Bill", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = labelInput,
                    onValueChange = { labelInput = it.take(50) },
                    label = { Text("Bill Label or Customer Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("hold_bill_name_input")
                )
                Surface(
                    color = if (reserveStock) posColors.successContainer else posColors.warningContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (reserveStock) {
                            "Stock IS reserved for held bills per business settings."
                        } else {
                            "Stock is NOT reserved for parked bills until payment."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reserveStock) posColors.success else posColors.warning,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmHold(labelInput.trim().ifBlank { "Held sale" }) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("hold_bill_confirm_button")
            ) {
                Text("Hold Bill")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParkedBillsDialog(
    parkedCarts: List<ParkedCartEntity>,
    currency: String,
    timezone: String,
    dateFormat: String,
    staleHours: Long,
    reserveStockSetting: Boolean,
    canResume: Boolean,
    canDelete: Boolean,
    onResume: (ParkedCartEntity) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val nowMs = remember(parkedCarts.size) { System.currentTimeMillis() }
    val staleThresholdMs = staleHours.coerceAtLeast(1L) * 3_600_000L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Parked / Held Bills (${parkedCarts.size})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = if (reserveStockSetting) posColors.successContainer else posColors.warningContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("parked_stock_policy_banner")
                ) {
                    Text(
                        text = if (reserveStockSetting) {
                            "Inventory policy: Parked bills reserve stock."
                        } else {
                            "Inventory policy: Parked bills do NOT reserve stock. Prices recalculate to live catalog on resume."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reserveStockSetting) posColors.success else posColors.warning,
                        modifier = Modifier.padding(8.dp)
                    )
                }

                if (parkedCarts.isEmpty()) {
                    Text("No held bills at this register.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                } else {
                    parkedCarts.forEach { parked ->
                        val isStale = (nowMs - parked.createdEpochMs) > staleThresholdMs
                        val timeText = MoneyFormatter.formatEpochMillis(parked.createdEpochMs, timezone, dateFormat)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (isStale) posColors.warning else posColors.border),
                            modifier = Modifier.fillMaxWidth().testTag("parked_bill_card_${parked.localId}")
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = parked.note.ifBlank { parked.customerName },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${parked.customerName} • ${parked.itemCount} items • ${MoneyFormatter.format(parked.totalMinor, currency)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (isStale) {
                                        Surface(
                                            color = posColors.warningContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Filled.WarningAmber, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(14.dp))
                                                Text("Stale >${staleHours}h", style = MaterialTheme.typography.labelSmall, color = posColors.warning, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = "Parked $timeText by ${parked.cashierName.ifBlank { "Cashier" }} • ${if (parked.stockReserved) "Stock reserved" else "Stock NOT reserved"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (canResume) {
                                        Button(
                                            onClick = { onResume(parked) },
                                            modifier = Modifier.minimumInteractiveComponentSize().testTag("parked_resume_${parked.localId}")
                                        ) { Text("Resume") }
                                    }
                                    if (canDelete) {
                                        OutlinedButton(
                                            onClick = { onDelete(parked.localId) },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .semantics { contentDescription = "Delete parked bill ${parked.note}" }
                                                .testTag("parked_delete_${parked.localId}")
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete held bill", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Discard")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Close") }
        }
    )
}

@Composable
internal fun SalesHistoryAndVoidDialog(
    state: PosUiState,
    currency: String,
    onScanReceiptQr: () -> Unit,
    onOpenReceipt: (Sale) -> Unit,
    onStartRefund: (Sale) -> Unit,
    onVoidSale: (Sale, String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    var voidTargetSale by remember { mutableStateOf<Sale?>(null) }
    var voidReason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sales History", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = onScanReceiptQr,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("history_scan_receipt_qr_button")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = "Scan receipt QR", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Scan QR")
                }
            }
        },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.sales.take(25), key = { it.id }) { sale ->
                    val isVoided = sale.status == "CANCELLED" || sale.status == "VOIDED"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("${sale.receiptNumber} • ${MoneyFormatter.format(sale.totalMinor, currency)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("${sale.customerName} • ${sale.status}", style = MaterialTheme.typography.labelSmall, color = if (isVoided) posColors.danger else posColors.mutedText)
                                    if (isVoided && sale.voidReason.isNotBlank()) {
                                        Text("Voided by ${sale.voidedByName}: ${sale.voidReason}", style = MaterialTheme.typography.labelSmall, color = posColors.danger)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    onClick = { onOpenReceipt(sale) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) { Text("Receipt") }
                                if (!isVoided &&
                                    PosCalculator.maxRefundableAmount(sale.totalMinor, sale.refundedMinor) > 0L &&
                                    state.hasPermission(PosPermission.PROCESS_REFUNDS)
                                ) {
                                    TextButton(
                                        onClick = { onStartRefund(sale) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Text("Refund") }
                                }
                                if (!isVoided &&
                                    sale.status != "REFUNDED" &&
                                    state.hasPermission(PosPermission.VOID_SALE)
                                ) {
                                    TextButton(
                                        onClick = {
                                            voidReason = ""
                                            voidTargetSale = sale
                                        },
                                        colors = ButtonDefaults.textButtonColors(contentColor = posColors.danger),
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("void_sale_btn_${sale.id}")
                                    ) {
                                        Icon(Icons.Filled.Block, contentDescription = "Void sale ${sale.receiptNumber}", modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Void")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Close") }
        }
    )

    voidTargetSale?.let { target ->
        AlertDialog(
            onDismissRequest = { voidTargetSale = null },
            title = { Text("Void ${target.receiptNumber}?", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Voiding reverses stock and records an immutable audit trail entry (who, when, previous total ${MoneyFormatter.format(target.totalMinor, currency)}, reason).",
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("Void Reason (required)") },
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().testTag("void_sale_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = voidReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = posColors.danger),
                    onClick = {
                        onVoidSale(target, voidReason.trim())
                        voidTargetSale = null
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("void_sale_confirm_button")
                ) { Text("Confirm Void") }
            },
            dismissButton = {
                TextButton(onClick = { voidTargetSale = null }, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Cancel") }
            }
        )
    }
}

@Composable
internal fun QuotationsDialog(
    quotations: List<Sale>,
    currency: String,
    canSaveCurrent: Boolean,
    onSaveCurrentAsQuote: (String) -> Unit,
    onConvertToSale: (Sale) -> Unit,
    onDismiss: () -> Unit
) {
    var quoteNote by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quotations (${quotations.size})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canSaveCurrent) {
                    OutlinedTextField(
                        value = quoteNote,
                        onValueChange = { quoteNote = it },
                        label = { Text("Quote Note / Validity") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveCurrentAsQuote(quoteNote.trim()) },
                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_quotation_button")
                    ) {
                        Text("Save Current Cart as Quotation")
                    }
                    HorizontalDivider()
                }
                if (quotations.isEmpty()) {
                    Text("No open quotations.", style = MaterialTheme.typography.bodySmall)
                } else {
                    quotations.forEach { quote ->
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
                                Column(Modifier.weight(1f)) {
                                    Text("${quote.receiptNumber} • ${MoneyFormatter.format(quote.totalMinor, currency)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text(quote.customerName, style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick = { onConvertToSale(quote) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Text("Convert")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TablesAndKdsDialog(
    tables: List<DiningTable>,
    onSaveTable: (DiningTable) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newSeats by remember { mutableStateOf("4") }
    val posColors = LocalPosColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dining Tables & KDS (${tables.size})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Table Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = newSeats,
                        onValueChange = { newSeats = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Seats") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.width(80.dp)
                    )
                }
                Button(
                    enabled = newName.trim().isNotEmpty(),
                    onClick = {
                        onSaveTable(
                            DiningTable(
                                name = newName.trim(),
                                seats = (newSeats.toLongOrNull() ?: 4L).coerceIn(1L, 40L),
                                status = "AVAILABLE",
                                kitchenStatus = "SERVED"
                            )
                        )
                        newName = ""
                    },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("add_dining_table_button")
                ) {
                    Text("Add Dining Table")
                }

                HorizontalDivider()
                if (tables.isEmpty()) {
                    Text("No dining tables configured yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    tables.forEach { tbl ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${tbl.name} (${tbl.seats} seats)", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${tbl.status} • KDS: ${tbl.kitchenStatus}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (tbl.kitchenStatus == "READY") posColors.success else MaterialTheme.colorScheme.primary
                                    )
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("AVAILABLE", "OCCUPIED", "RESERVED").forEach { st ->
                                        FilterChip(
                                            selected = tbl.status == st,
                                            onClick = { onSaveTable(tbl.copy(status = st)) },
                                            label = { Text(st, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                    val nextKds = when (tbl.kitchenStatus) {
                                        "QUEUED" -> "PREPARING"
                                        "PREPARING" -> "READY"
                                        "READY" -> "SERVED"
                                        else -> "QUEUED"
                                    }
                                    OutlinedButton(onClick = { onSaveTable(tbl.copy(kitchenStatus = nextKds)) }) {
                                        Text("KDS -> $nextKds", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InvoiceOptionsDialog(
    state: PosUiState,
    currency: String,
    onDismiss: () -> Unit,
    onApply: (
        taxEnabled: Boolean,
        prefixOverride: String,
        dueDateIso: String,
        chargeLabel: String,
        chargeMinor: Long,
        roundOffStepMinor: Long?
    ) -> Unit
) {
    var taxEnabled by remember { mutableStateOf(state.taxEnabled) }
    var prefix by remember { mutableStateOf(state.invoicePrefixOverride.ifBlank { state.activeBusiness?.prefixFor("SALE") ?: "INV" }) }
    var dueDate by remember { mutableStateOf(state.selectedDueDateIso) }
    var chargeLabel by remember { mutableStateOf(state.selectedAdditionalChargeLabel.ifBlank { "Delivery / Packaging" }) }
    var chargeAmountInput by remember {
        mutableStateOf(
            if (state.selectedAdditionalChargeMinor > 0L) {
                MoneyFormatter.minorToPlainInput(state.selectedAdditionalChargeMinor, currency)
            } else ""
        )
    }
    var roundStep by remember {
        mutableStateOf(state.selectedRoundOffStepMinor ?: state.activeBusiness?.roundOffStepMinor ?: 0L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invoice Billing Options") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Apply Tax on Invoice", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = taxEnabled,
                        onCheckedChange = { taxEnabled = it },
                        modifier = Modifier.testTag("invoice_opt_tax_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it.uppercase().take(10) },
                        label = { Text("Invoice Prefix") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("invoice_opt_prefix_input")
                    )
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Due Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f).testTag("invoice_opt_due_date_input")
                    )
                }
                OutlinedTextField(
                    value = chargeLabel,
                    onValueChange = { chargeLabel = it },
                    label = { Text("Additional Charge Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = chargeAmountInput,
                    onValueChange = { chargeAmountInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Additional Charge Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invoice_opt_charge_input")
                )
                Text("Round-Off Step ($currency)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0L to "Off", 1L to "1", 10L to "10", 50L to "50", 100L to "100").forEach { (step, label) ->
                        FilterChip(
                            selected = roundStep == step,
                            onClick = { roundStep = step },
                            label = { Text(label) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chgMinor = MoneyFormatter.parseInputToMinor(chargeAmountInput, currency)
                    onApply(taxEnabled, prefix.trim(), dueDate.trim(), chargeLabel.trim(), chgMinor, roundStep)
                },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("invoice_opt_apply_button")
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) { Text("Cancel") }
        }
    )
}

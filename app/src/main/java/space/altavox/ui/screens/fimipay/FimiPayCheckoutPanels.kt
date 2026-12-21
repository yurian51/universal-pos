package space.altavox.ui.screens.fimipay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.data.local.FimiPayTransactionEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayChannel
import space.altavox.domain.finance.fimipay.FimiPayPurpose
import space.altavox.domain.finance.fimipay.FimiPayRoutingAndRecoveryEngine
import space.altavox.domain.finance.fimipay.FimiPayTransactionStatus
import space.altavox.domain.finance.fimipay.TzPhoneHelper
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@Composable
fun FimiPayStatusBadge(status: FimiPayTransactionStatus, modifier: Modifier = Modifier) {
    val colorScheme = MaterialTheme.colorScheme
    val (bg, fg) = when (status) {
        FimiPayTransactionStatus.SUCCEEDED -> colorScheme.primaryContainer to colorScheme.onPrimaryContainer
        FimiPayTransactionStatus.FAILED,
        FimiPayTransactionStatus.CANCELLED,
        FimiPayTransactionStatus.EXPIRED -> colorScheme.errorContainer to colorScheme.onErrorContainer
        FimiPayTransactionStatus.REQUIRES_REVIEW,
        FimiPayTransactionStatus.PARTIALLY_REFUNDED -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        FimiPayTransactionStatus.REFUNDED -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        else -> colorScheme.surfaceVariant to colorScheme.onSurfaceVariant
    }
    Surface(color = bg, shape = RoundedCornerShape(999.dp), modifier = modifier) {
        Text(
            text = status.displayLabel,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun FimiPayPaymentMethodSelector(
    selectedChannel: FimiPayChannel,
    onChannelSelected: (FimiPayChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FimiPayChannel.entries.forEach { channel ->
            FilterChip(
                selected = selectedChannel == channel,
                onClick = { onChannelSelected(channel) },
                label = { Text(channel.displayLabel) },
                modifier = Modifier.testTag("fimipay_channel_${channel.name.lowercase()}")
            )
        }
    }
}

@Composable
fun FimiPayPhoneInput(
    phone: String,
    onPhoneChange: (String) -> Unit,
    onOperatorDetected: ((FimiPayChannel) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val detected = remember(phone) { TzPhoneHelper.normalizeAndDetectOperator(phone) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = phone,
            onValueChange = { raw ->
                onPhoneChange(raw)
                TzPhoneHelper.normalizeAndDetectOperator(raw)?.let { info ->
                    onOperatorDetected?.invoke(info.suggestedChannel)
                }
            },
            label = { Text("Customer Mobile Money Number (TZ)") },
            placeholder = { Text("0754123456 or 255754123456") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth().testTag("fimipay_phone_input")
        )
        if (detected != null) {
            Text(
                text = "Detected: ${detected.operatorName} (${detected.normalizedMsisdn})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun FimiPayNewPaymentPanel(
    currency: String,
    isBusy: Boolean,
    canInitiate: Boolean,
    prefillAmountMinor: Long? = null,
    prefillSaleId: String? = null,
    prefillCustomerName: String = "",
    prefillPhone: String = "",
    isSwahili: Boolean = false,
    gatewayEnabled: Boolean = true,
    capabilities: FimiPayCapabilityMatrix? = null,
    onInitiate: (
        purpose: FimiPayPurpose,
        channel: FimiPayChannel,
        amountMinor: Long,
        phone: String,
        customerName: String,
        description: String,
        saleId: String?
    ) -> Unit
) {
    var purpose by remember { mutableStateOf(FimiPayPurpose.SALE_PAYMENT) }
    var channel by remember { mutableStateOf(FimiPayChannel.MPESA) }
    var amountText by remember(prefillAmountMinor) { mutableStateOf(prefillAmountMinor?.toString().orEmpty()) }
    var phone by remember(prefillPhone) { mutableStateOf(prefillPhone) }
    var customerName by remember(prefillCustomerName) { mutableStateOf(prefillCustomerName) }
    var description by remember { mutableStateOf("POS payment") }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    if (isSwahili) "Anzisha Ombi la Malipo (FimiPay)" else "Initiate FimiPay Request",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                if (isSwahili) {
                    "Maombi huanza kwenye hali ya kusubiri na hayawi 'Yamethibitishwa' hadi server ithibitishe."
                } else {
                    "Initiated requests start in PENDING_INITIATION / INITIATED and are NEVER marked paid until verified server-side."
                },
                style = MaterialTheme.typography.bodySmall,
                color = LocalPosColors.current.mutedText
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FimiPayPurpose.entries.forEach { item ->
                    FilterChip(
                        selected = purpose == item,
                        onClick = { purpose = item },
                        label = { Text(item.displayLabel) }
                    )
                }
            }
            FimiPayPaymentMethodSelector(
                selectedChannel = channel,
                onChannelSelected = { channel = it }
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { if (it.all(Char::isDigit)) amountText = it },
                label = { Text("Amount ($currency)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("fimipay_amount_input")
            )
            if (channel.requiresPhone) {
                FimiPayPhoneInput(
                    phone = phone,
                    onPhoneChange = { phone = it },
                    onOperatorDetected = { channel = it }
                )
            }
            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = it },
                label = { Text("Customer Name (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            val parsedAmount = amountText.toLongOrNull() ?: 0L
            val routeDecision = remember(gatewayEnabled, capabilities, channel, parsedAmount, currency, phone) {
                capabilities?.let { caps ->
                    FimiPayRoutingAndRecoveryEngine.evaluateRoute(
                        gatewayEnabled = gatewayEnabled,
                        capabilities = caps,
                        requestedChannel = channel,
                        amountMinor = parsedAmount,
                        currency = currency,
                        customerPhone = phone
                    )
                }
            }
            if (routeDecision != null && parsedAmount > 0L) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (routeDecision.allowed) {
                        LocalPosColors.current.success.copy(alpha = 0.12f)
                    } else {
                        LocalPosColors.current.warning.copy(alpha = 0.14f)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("fimipay_route_guard_banner")
                ) {
                    Text(
                        text = if (isSwahili) routeDecision.reasonSw else routeDecision.reasonEn,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (routeDecision.allowed) LocalPosColors.current.success else LocalPosColors.current.warning,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Button(
                enabled = canInitiate && !isBusy && parsedAmount > 0L && (!channel.requiresPhone || phone.isNotBlank()),
                onClick = {
                    onInitiate(purpose, channel, parsedAmount, phone.trim(), customerName.trim(), description.trim(), prefillSaleId)
                },
                modifier = Modifier.fillMaxWidth().testTag("fimipay_initiate_button")
            ) {
                Text(
                    if (isBusy) {
                        if (isSwahili) "Inaanzisha..." else "Initiating..."
                    } else {
                        if (isSwahili) "Tuma Ombi la FimiPay" else "Send FimiPay Request"
                    }
                )
            }
        }
    }
}

@Composable
fun FimiPayTransactionDetailsDialog(
    tx: FimiPayTransactionEntity,
    canVerify: Boolean,
    canRefund: Boolean,
    isSwahili: Boolean = false,
    onVerify: () -> Unit,
    onRequestManualRefund: (amountMinor: Long, reason: String, evidenceRef: String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val status = FimiPayTransactionStatus.fromWire(tx.status)
    var showRefundForm by remember { mutableStateOf(false) }
    var refundAmountText by remember { mutableStateOf((tx.amountMinor - tx.refundedMinor).coerceAtLeast(0L).toString()) }
    var refundReason by remember { mutableStateOf("") }
    var evidenceRef by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Payment Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FimiPayStatusBadge(status)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tx.internalReference, fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.labelMedium)
                Text("Amount: ${MoneyFormatter.format(tx.amountMinor, tx.currency)}", fontWeight = FontWeight.SemiBold)
                Text("Fee: ${MoneyFormatter.format(tx.feeMinor, tx.currency)}  |  Refunded: ${MoneyFormatter.format(tx.refundedMinor, tx.currency)}", style = MaterialTheme.typography.bodySmall)
                Text("Channel: ${tx.channel}  |  Purpose: ${tx.purpose}", style = MaterialTheme.typography.bodySmall)
                if (tx.providerReference.isNotBlank()) {
                    Text("Provider Ref: ${tx.providerReference}", fontFamily = JetBrainsMonoFamily, style = MaterialTheme.typography.bodySmall)
                }
                if (tx.checkoutUrl.isNotBlank()) {
                    Text("Checkout URL: ${tx.checkoutUrl}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(tx.checkoutUrl)) },
                        modifier = Modifier.testTag("fimipay_copy_checkout_url_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy checkout URL", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Nakili Link ya Malipo" else "Copy Payment Link")
                    }
                }
                if (tx.failureReason.isNotBlank()) {
                    Text("Note: ${tx.failureReason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Text("Env: ${tx.environment.uppercase()}  |  Journal Posted: ${if (tx.journalPosted) "Yes" else "No"}", style = MaterialTheme.typography.labelSmall)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { clipboard.setText(AnnotatedString(tx.internalReference)) }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy reference", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSwahili) "Nakili Ref" else "Copy Ref")
                    }
                    if (canVerify) {
                        Button(onClick = onVerify, modifier = Modifier.testTag("fimipay_verify_tx_button")) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Verify status", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSwahili) "Thibitisha" else "Verify")
                        }
                    }
                }
                if (canRefund && status.isRefundable) {
                    TextButton(onClick = { showRefundForm = !showRefundForm }) {
                        Icon(Icons.Filled.Undo, contentDescription = "Manual refund", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Record Manual Refund")
                    }
                }
                if (showRefundForm) {
                    OutlinedTextField(
                        value = refundAmountText,
                        onValueChange = { if (it.all(Char::isDigit)) refundAmountText = it },
                        label = { Text("Refund Amount (${tx.currency})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = refundReason,
                        onValueChange = { refundReason = it },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = evidenceRef,
                        onValueChange = { evidenceRef = it },
                        label = { Text("Evidence Reference *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = (refundAmountText.toLongOrNull() ?: 0L) > 0L && refundReason.isNotBlank() && evidenceRef.isNotBlank(),
                        onClick = {
                            onRequestManualRefund(refundAmountText.toLong(), refundReason.trim(), evidenceRef.trim())
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Post Evidence-Backed Refund")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

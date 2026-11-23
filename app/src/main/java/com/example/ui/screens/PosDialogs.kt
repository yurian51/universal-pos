package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.engines.CommerceIdentityEngine
import com.example.domain.finance.MoneyFormatter
import com.example.domain.finance.PaymentGatewayRegistry
import com.example.domain.finance.PaymentMethod
import com.example.domain.finance.PosCalculator
import com.example.domain.finance.SplitPaymentEntry
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Customer
import com.example.domain.model.ReturnLineItem
import com.example.domain.model.Sale
import com.example.ui.components.BusinessLogoBadge
import com.example.ui.components.BusinessLogoUtils
import com.example.ui.export.ReceiptAndExportHelper
import com.example.ui.export.UniversalInvoiceTemplateStyle
import com.example.ui.export.NumberToWordsConverter
import com.example.ui.hardware.ThermalPrinterManager
import com.example.ui.screens.engines.QrMatrixCanvas
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPosColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CheckoutDialog(
    currency: String,
    totalMinor: Long,
    isOfflineMode: Boolean,
    hasCustomer: Boolean,
    requiresPrescription: Boolean = false,
    tableNames: List<String> = emptyList(),
    selectedCustomer: Customer? = null,
    loyaltyPointsRedeemed: Long = 0L,
    currentCartDiscountMinor: Long = 0L,
    onRedeemLoyaltyPoints: (points: Long, discountMinor: Long) -> Unit = { _, _ -> },
    onApplyPromoDiscount: (discountMinor: Long, discountPercent: Int, codeLabel: String) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onConfirmSaleSaveOnly: ((payments: List<SplitPaymentEntry>, note: String, prescriptionRef: String, tableName: String) -> Unit)? = null,
    onConfirmSale: (payments: List<SplitPaymentEntry>, note: String, prescriptionRef: String, tableName: String) -> Unit
) {
    var selectedMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var amountEditedManually by remember { mutableStateOf(false) }
    var amountInput by remember {
        mutableStateOf(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(totalMinor / 100.0)
            else totalMinor.toString()
        )
    }
    var refInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var promoInput by remember { mutableStateOf("") }
    var promoStatus by remember { mutableStateOf<String?>(null) }
    var pointsToRedeemInput by remember { mutableStateOf(if (loyaltyPointsRedeemed > 0L) loyaltyPointsRedeemed.toString() else "") }
    var prescriptionRef by remember { mutableStateOf("") }
    var selectedTable by remember { mutableStateOf("") }
    val splitEntries = remember { mutableStateListOf<SplitPaymentEntry>() }

    LaunchedEffect(totalMinor) {
        if (!amountEditedManually && splitEntries.isEmpty()) {
            amountInput = if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(totalMinor / 100.0)
            else totalMinor.toString()
        }
    }

    val activeTotalPaid = if (splitEntries.isEmpty()) {
        MoneyFormatter.parseInputToMinor(amountInput, currency)
    } else {
        splitEntries.sumOf { it.amountMinor }
    }
    val calcResult = PosCalculator.calculatePayments(
        totalDueMinor = totalMinor,
        payments = if (splitEntries.isEmpty()) {
            listOf(SplitPaymentEntry(selectedMethod, activeTotalPaid, refInput))
        } else {
            splitEntries.toList()
        }
    )

    val adapterPreview = remember(selectedMethod) { PaymentGatewayRegistry.adapterFor(selectedMethod) }
    val posColors = LocalPosColors.current
    val rxSatisfied = !requiresPrescription || prescriptionRef.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Complete Payment (${MoneyFormatter.format(totalMinor, currency)})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMethod.entries.forEach { method ->
                        val enabled = method != PaymentMethod.CUSTOMER_CREDIT || hasCustomer
                        FilterChip(
                            selected = selectedMethod == method,
                            onClick = { if (enabled) selectedMethod = method },
                            enabled = enabled,
                            label = { Text(method.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                if (selectedMethod.isMobileMoney) {
                    Surface(
                        color = posColors.warningContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isOfflineMode) {
                                "${selectedMethod.label}: Offline mode — payment will be marked RECONCILIATION_REQUIRED."
                            } else {
                                "${selectedMethod.label} API gateway: ${adapterPreview.configStatus.name}. Transaction will require verification/reconciliation."
                            },
                            color = posColors.warning,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (requiresPrescription) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Controlled pharmacy item in cart: Prescription / Pharmacist dispensing reference is required.",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    OutlinedTextField(
                        value = prescriptionRef,
                        onValueChange = { prescriptionRef = it },
                        label = { Text("Prescription Ref / Rx No. *") },
                        singleLine = true,
                        isError = prescriptionRef.isBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("checkout_prescription_input")
                    )
                }

                if (tableNames.isNotEmpty()) {
                    Text("Dining Table (optional)", style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedTable.isBlank(),
                            onClick = { selectedTable = "" },
                            label = { Text("Takeaway / Counter") }
                        )
                        tableNames.forEach { tName ->
                            FilterChip(
                                selected = selectedTable == tName,
                                onClick = { selectedTable = tName },
                                label = { Text(tName) }
                            )
                        }
                    }
                }

                if (selectedCustomer != null && selectedCustomer.loyaltyPoints > 0L) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${selectedCustomer.name} • Loyalty: ${selectedCustomer.loyaltyPoints} pts (1 pt = ${MoneyFormatter.format(100L, currency)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = pointsToRedeemInput,
                                    onValueChange = { pointsToRedeemInput = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Redeem pts") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("checkout_loyalty_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        val pts = (pointsToRedeemInput.toLongOrNull() ?: 0L)
                                            .coerceIn(0L, selectedCustomer.loyaltyPoints)
                                        val discValue = pts * 100L
                                        amountEditedManually = false
                                        onRedeemLoyaltyPoints(pts, currentCartDiscountMinor + discValue)
                                    },
                                    modifier = Modifier.testTag("checkout_apply_loyalty_button")
                                ) {
                                    Text("Redeem")
                                }
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = promoInput,
                        onValueChange = { promoInput = it.uppercase() },
                        label = { Text("Promo / Coupon (SAVE5, VIP10)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("checkout_promo_input")
                    )
                    OutlinedButton(
                        enabled = promoInput.isNotBlank(),
                        onClick = {
                            val code = promoInput.trim().uppercase()
                            amountEditedManually = false
                            when (code) {
                                "SAVE5" -> {
                                    onApplyPromoDiscount(currentCartDiscountMinor, 5, code)
                                    promoStatus = "5% promo applied"
                                }
                                "VIP10" -> {
                                    onApplyPromoDiscount(currentCartDiscountMinor, 10, code)
                                    promoStatus = "10% VIP discount applied"
                                }
                                "FLAT1000" -> {
                                    onApplyPromoDiscount(currentCartDiscountMinor + 1000L, 0, code)
                                    promoStatus = "Flat ${MoneyFormatter.format(1000L, currency)} applied"
                                }
                                else -> {
                                    promoStatus = "Unknown code ($code). Try SAVE5, VIP10, FLAT1000."
                                }
                            }
                        },
                        modifier = Modifier.testTag("checkout_apply_promo_button")
                    ) {
                        Text("Apply")
                    }
                }
                promoStatus?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                }

                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountEditedManually = true
                        amountInput = it
                    },
                    label = { Text("Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectedMethod != PaymentMethod.CASH) {
                    OutlinedTextField(
                        value = refInput,
                        onValueChange = { refInput = it },
                        label = { Text("Provider / Receipt Reference") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            val amt = MoneyFormatter.parseInputToMinor(amountInput, currency)
                            if (amt > 0L) {
                                splitEntries.add(SplitPaymentEntry(selectedMethod, amt, refInput.trim()))
                                val remaining = (totalMinor - splitEntries.sumOf { it.amountMinor }).coerceAtLeast(0L)
                                amountInput = if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(remaining / 100.0) else remaining.toString()
                                refInput = ""
                            }
                        }
                    ) {
                        Text("+ Add Split Payment")
                    }
                    if (splitEntries.isNotEmpty()) {
                        TextButton(onClick = { splitEntries.clear() }) { Text("Clear Splits") }
                    }
                }

                if (splitEntries.isNotEmpty()) {
                    splitEntries.forEach { entry ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${entry.method.label} ${entry.reference}", style = MaterialTheme.typography.bodySmall)
                            Text(MoneyFormatter.format(entry.amountMinor, currency), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Paid:", style = MaterialTheme.typography.bodyMedium)
                    Text(MoneyFormatter.format(calcResult.paidMinor, currency), fontWeight = FontWeight.Bold)
                }
                if (calcResult.balanceDueMinor > 0L) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Balance Due:", color = posColors.danger)
                        Text(MoneyFormatter.format(calcResult.balanceDueMinor, currency), color = posColors.danger, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Change Due:", color = posColors.success)
                        Text(MoneyFormatter.format(calcResult.changeDueMinor, currency), color = posColors.success, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Order Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val buildFinalPayments: () -> List<SplitPaymentEntry> = {
                if (splitEntries.isNotEmpty()) {
                    splitEntries.toList()
                } else {
                    listOf(SplitPaymentEntry(selectedMethod, activeTotalPaid, refInput.trim()))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onConfirmSaleSaveOnly != null) {
                    OutlinedButton(
                        enabled = calcResult.isFullyCovered && rxSatisfied,
                        modifier = Modifier.testTag("confirm_save_new_sale_button"),
                        onClick = {
                            onConfirmSaleSaveOnly(buildFinalPayments(), noteInput.trim(), prescriptionRef.trim(), selectedTable)
                        }
                    ) {
                        Text("Save & New")
                    }
                }
                Button(
                    enabled = calcResult.isFullyCovered && rxSatisfied,
                    modifier = Modifier.testTag("confirm_complete_sale_button"),
                    onClick = {
                        onConfirmSale(buildFinalPayments(), noteInput.trim(), prescriptionRef.trim(), selectedTable)
                    }
                ) {
                    Text(if (onConfirmSaleSaveOnly != null) "Save & Print" else "Complete Sale (F9)")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel (ESC)") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceiptPreviewDialog(
    business: Business?,
    branch: Branch?,
    sale: Sale,
    preferredPrinterAddress: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val biz = business ?: Business(name = "Universal POS")
    val receiptText = remember(biz, branch, sale) {
        ReceiptAndExportHelper.buildThermalReceiptText(biz, branch, sale)
    }
    var hardwareStatus by remember { mutableStateOf<String?>(null) }
    var selectedTemplate by remember(biz.id, biz.invoiceTemplateStyle) {
        mutableStateOf(UniversalInvoiceTemplateStyle.fromCode(biz.invoiceTemplateStyle))
    }

    val qrPayload = remember(biz, sale) {
        CommerceIdentityEngine.buildReceiptVerificationPayload(sale, biz.currency)
    }
    val upiCode = remember(biz, sale) {
        CommerceIdentityEngine.generateUpiCode(
            "REC",
            sale.businessId.ifBlank { biz.id },
            sale.id.ifBlank { sale.receiptNumber }
        )
    }

    val pdfInvoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val styledBiz = biz.copy(invoiceTemplateStyle = selectedTemplate.code)
            val res = ReceiptAndExportHelper.writeInvoicePdfToUri(
                context = context,
                uri = uri,
                business = styledBiz,
                branch = branch,
                sale = sale,
                overrideStyle = selectedTemplate
            )
            hardwareStatus = if (res.isSuccess) "PDF invoice (${selectedTemplate.displayName}) saved." else "PDF save failed: ${res.exceptionOrNull()?.message}"
        }
    }

    fun triggerEscPosPrint() {
        val target = preferredPrinterAddress.ifBlank {
            ThermalPrinterManager.listAvailablePrinters(context).firstOrNull()?.id.orEmpty()
        }
        if (target.isBlank()) {
            hardwareStatus = "No paired Bluetooth/USB ESC/POS printer found. Configure printer in Settings."
            return
        }
        scope.launch {
            val bytes = ThermalPrinterManager.buildEscPosBytes(biz, branch, sale)
            val res = ThermalPrinterManager.printEscPos(context, target, bytes)
            hardwareStatus = res.getOrElse { "Print error: ${it.message}" }
        }
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) triggerEscPosPrint()
        else hardwareStatus = "Bluetooth permission denied. Pair or grant permission in Settings."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Receipt ${sale.receiptNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (biz.showLogoOnReceipt || biz.receiptHeaderNote.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (biz.showLogoOnReceipt && biz.logoBase64.isNotBlank()) {
                            BusinessLogoBadge(
                                logoBase64 = biz.logoBase64,
                                businessName = biz.name,
                                sizeDp = 38.dp,
                                cornerRadius = 8.dp,
                                modifier = Modifier.testTag("receipt_logo_badge")
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(horizontalAlignment = if (biz.showLogoOnReceipt && biz.logoBase64.isNotBlank()) Alignment.Start else Alignment.CenterHorizontally) {
                            Text(
                                text = biz.name.ifBlank { "Universal POS" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (biz.receiptHeaderNote.isNotBlank()) {
                                Text(
                                    text = biz.receiptHeaderNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalPosColors.current.mutedText
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = receiptText,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                if (biz.showQrOnReceipt) {
                    val qrSizeDp = BusinessLogoUtils.resolveReceiptQrSizeDp(biz.receiptQrSize)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            QrMatrixCanvas(
                                content = qrPayload,
                                sizeDp = qrSizeDp,
                                modifier = Modifier.testTag("receipt_qr_canvas")
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "Scan to Verify Receipt",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LocalPosColors.current.accentBlue
                                )
                                Text(
                                    text = "UPI: $upiCode",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    text = "Ref: ${sale.idempotencyKey.take(14)}",
                                    fontFamily = JetBrainsMonoFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LocalPosColors.current.mutedText,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Text(
                    "Template: ${selectedTemplate.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalPosColors.current.accentBlue,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    UniversalInvoiceTemplateStyle.entries.forEach { tpl ->
                        FilterChip(
                            selected = selectedTemplate == tpl,
                            onClick = { selectedTemplate = tpl },
                            label = { Text(tpl.displayName.substringBefore(" "), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("receipt_tpl_${tpl.code}")
                        )
                    }
                }
                if (biz.invoiceShowAmountInWords) {
                    Text(
                        "Words: ${NumberToWordsConverter.toCurrencyWords(sale.totalMinor, biz.currency.ifBlank { "TZS" })}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPosColors.current.mutedText
                    )
                }
                hardwareStatus?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalPosColors.current.accentBlue
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { pdfInvoiceLauncher.launch("invoice_${sale.receiptNumber}.pdf") },
                        modifier = Modifier.testTag("receipt_save_pdf_button")
                    ) { Text("Save PDF (${selectedTemplate.paperLabel})") }
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(qrPayload))
                            hardwareStatus = "QR verification payload copied."
                        },
                        modifier = Modifier.testTag("receipt_copy_qr_button")
                    ) { Text("Copy QR Data") }
                    OutlinedButton(
                        onClick = {
                            if (!ThermalPrinterManager.hasBluetoothPermission(context) &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            ) {
                                btPermLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                            } else {
                                triggerEscPosPrint()
                            }
                        },
                        modifier = Modifier.testTag("receipt_escpos_print_button")
                    ) { Text("BT/USB ESC-POS") }
                    OutlinedButton(
                        onClick = {
                            ReceiptAndExportHelper.shareWhatsAppOrReminder(
                                context = context,
                                phone = "",
                                subject = "Receipt ${sale.receiptNumber}",
                                message = receiptText
                            )
                        },
                        modifier = Modifier.testTag("receipt_share_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        ReceiptAndExportHelper.printReceiptHtml(
                            context, biz, branch, sale,
                            isA4Invoice = false,
                            overrideStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM
                        )
                    }
                ) { Text("${biz.printerWidthMm}mm Print") }
                Button(
                    onClick = {
                        ReceiptAndExportHelper.printReceiptHtml(
                            context, biz, branch, sale,
                            isA4Invoice = true,
                            overrideStyle = if (selectedTemplate == UniversalInvoiceTemplateStyle.THERMAL_80MM) {
                                UniversalInvoiceTemplateStyle.MODERN_ACCENT
                            } else selectedTemplate
                        )
                    }
                ) { Text("Print A4 Invoice") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun CustomerPickerDialog(
    customers: List<Customer>,
    onSelect: (Customer?) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Customer (F2)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search name or phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onSelect(null) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Walk-in Customer (Retail)") }
                customers.filter {
                    query.isBlank() || it.name.contains(query, true) || it.phone.contains(query, true)
                }.take(15).forEach { cust ->
                    Surface(
                        onClick = { onSelect(cust) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(cust.name, fontWeight = FontWeight.SemiBold)
                            Text("${cust.phone} • ${cust.priceTier} • Pts: ${cust.loyaltyPoints}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private data class EditableReturnRow(
    val productId: String,
    val name: String,
    val sku: String,
    val soldQty: Long,
    val unitPriceMinor: Long,
    val unitCostMinor: Long,
    val returnedQty: Long = 0L,
    val disposition: String = "SELLABLE"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RefundDialog(
    sale: Sale,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (Long, String, Boolean, Boolean, List<ReturnLineItem>) -> Unit
) {
    val maxRefundable = PosCalculator.maxRefundableAmount(sale.totalMinor, sale.refundedMinor)
    val initialLines = remember(sale.id) {
        sale.items.mapNotNull { m ->
            val pid = m["productId"] as? String ?: return@mapNotNull null
            val name = m["name"] as? String ?: "Item"
            val sku = m["sku"] as? String ?: ""
            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
            val price = (m["unitPriceMinor"] as? Number)?.toLong() ?: 0L
            val cost = (m["unitCostMinor"] as? Number)?.toLong() ?: 0L
            EditableReturnRow(pid, name, sku, qty, price, cost, returnedQty = 0L, disposition = "SELLABLE")
        }
    }
    var returnRows by remember(sale.id) { mutableStateOf(initialLines) }
    var amountEditedManually by remember { mutableStateOf(false) }
    var amountInput by remember {
        mutableStateOf(
            if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(maxRefundable / 100.0)
            else maxRefundable.toString()
        )
    }
    var reason by remember { mutableStateOf("") }
    var isExchange by remember { mutableStateOf(false) }
    var restoreInventory by remember { mutableStateOf(true) }

    val selectedReturnLines = remember(returnRows) {
        returnRows.filter { it.returnedQty > 0L }.map {
            ReturnLineItem(
                productId = it.productId,
                name = it.name,
                sku = it.sku,
                soldQty = it.soldQty,
                returnedQty = it.returnedQty,
                unitPriceMinor = it.unitPriceMinor,
                unitCostMinor = it.unitCostMinor,
                disposition = it.disposition
            )
        }
    }
    val lineComputedTotal = remember(selectedReturnLines, maxRefundable) {
        selectedReturnLines.sumOf { it.lineRefundMinor }.coerceAtMost(maxRefundable)
    }
    LaunchedEffect(lineComputedTotal, selectedReturnLines.size) {
        if (!amountEditedManually && selectedReturnLines.isNotEmpty()) {
            amountInput = if (MoneyFormatter.isTwoDecimalCurrency(currency)) "%.2f".format(lineComputedTotal / 100.0)
            else lineComputedTotal.toString()
        }
    }

    val parsedAmt = MoneyFormatter.parseInputToMinor(amountInput, currency)
    val isValid = PosCalculator.isRefundValid(parsedAmt, sale.totalMinor, sale.refundedMinor) && reason.trim().length >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Credit Note / Return ${sale.receiptNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Max refundable: ${MoneyFormatter.format(maxRefundable, currency)}", style = MaterialTheme.typography.bodySmall)
                if (returnRows.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Item-level Partial Return", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = {
                            amountEditedManually = false
                            val allSelected = returnRows.all { it.returnedQty == it.soldQty }
                            returnRows = returnRows.map { r ->
                                r.copy(returnedQty = if (allSelected) 0L else r.soldQty)
                            }
                        }) {
                            Text(if (returnRows.all { it.returnedQty == it.soldQty }) "Clear All" else "Select All")
                        }
                    }
                    returnRows.forEachIndexed { idx, row ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(row.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        Text("Sold: ${row.soldQty} × ${MoneyFormatter.format(row.unitPriceMinor, currency)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (row.returnedQty > 0L) {
                                                    amountEditedManually = false
                                                    returnRows = returnRows.toMutableList().also {
                                                        it[idx] = row.copy(returnedQty = row.returnedQty - 1L)
                                                    }
                                                }
                                            }
                                        ) { Icon(Icons.Filled.Remove, contentDescription = "Decrease return qty") }
                                        Text("${row.returnedQty}", fontWeight = FontWeight.Bold)
                                        IconButton(
                                            onClick = {
                                                if (row.returnedQty < row.soldQty) {
                                                    amountEditedManually = false
                                                    returnRows = returnRows.toMutableList().also {
                                                        it[idx] = row.copy(returnedQty = row.returnedQty + 1L)
                                                    }
                                                }
                                            }
                                        ) { Icon(Icons.Filled.Add, contentDescription = "Increase return qty") }
                                    }
                                }
                                if (row.returnedQty > 0L) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf("SELLABLE", "DAMAGED", "EXPIRED", "NO_RESTOCK").forEach { disp ->
                                            FilterChip(
                                                selected = row.disposition == disp,
                                                onClick = {
                                                    returnRows = returnRows.toMutableList().also {
                                                        it[idx] = row.copy(disposition = disp)
                                                    }
                                                },
                                                label = { Text(disp, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = {
                        amountEditedManually = true
                        amountInput = it
                    },
                    label = { Text("Refund Amount ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("refund_amount_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (required)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("refund_reason_input")
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mark as Exchange")
                    Switch(checked = isExchange, onCheckedChange = { isExchange = it })
                }
                if (selectedReturnLines.isEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Restore Stock to Inventory")
                        Switch(checked = restoreInventory, onCheckedChange = { restoreInventory = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                modifier = Modifier.testTag("confirm_refund_button"),
                onClick = { onConfirm(parsedAmt, reason.trim(), isExchange, restoreInventory, selectedReturnLines) }
            ) { Text("Process Credit Note") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

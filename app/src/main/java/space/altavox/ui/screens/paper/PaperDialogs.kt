package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.data.local.PaperAllocationEntity
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.PaperCalculationEngine
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperStockAccounting
import space.altavox.domain.paper.PaperStockPurpose
import space.altavox.domain.paper.PaperUnit
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun PaperProductDialog(
    defaultSheetsPerReam: Int,
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String, String, String, String, String, Int, Int, Long, Long) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("A4") }
    var gsm by remember { mutableStateOf("80") }
    var type by remember { mutableStateOf("Bond") }
    var brand by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("White") }
    var sku by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var sheetsPerReam by remember { mutableStateOf(defaultSheetsPerReam.toString()) }
    var sheetsPerBox by remember { mutableStateOf((defaultSheetsPerReam * 5).toString()) }
    var reorderSheets by remember { mutableStateOf((defaultSheetsPerReam * 2).toString()) }
    var criticalSheets by remember { mutableStateOf((defaultSheetsPerReam / 2).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Paper Product") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Product Name (e.g. A4 80gsm Copy Paper)") }, modifier = Modifier.fillMaxWidth().testTag("paper_product_name_input"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(size, { size = it }, label = { Text("Size") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(gsm, { gsm = it.filter(Char::isDigit) }, label = { Text("GSM") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(type, { type = it }, label = { Text("Type") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(color, { color = it }, label = { Text("Color") }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(brand, { brand = it }, label = { Text("Brand") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(sku, { sku = it }, label = { Text("SKU") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(barcode, { barcode = it }, label = { Text("Barcode (Opt)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(sheetsPerReam, { sheetsPerReam = it.filter(Char::isDigit) }, label = { Text("Sheets/Ream") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f).testTag("paper_product_sheets_per_ream_input"))
                    OutlinedTextField(sheetsPerBox, { sheetsPerBox = it.filter(Char::isDigit) }, label = { Text("Sheets/Box") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(reorderSheets, { reorderSheets = it.filter(Char::isDigit) }, label = { Text("Low Stock (Sh)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(criticalSheets, { criticalSheets = it.filter(Char::isDigit) }, label = { Text("Critical (Sh)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && (sheetsPerReam.toIntOrNull() ?: 0) > 0,
                onClick = {
                    onSave(
                        name, size, gsm.toIntOrNull() ?: 80, type, brand, color, sku, barcode,
                        sheetsPerReam.toIntOrNull() ?: DEFAULT_SHEETS_PER_REAM,
                        sheetsPerBox.toIntOrNull() ?: 2500,
                        reorderSheets.toLongOrNull() ?: 1000L,
                        criticalSheets.toLongOrNull() ?: 250L
                    )
                },
                modifier = Modifier.testTag("paper_product_save_button")
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PaperPurchaseDialog(
    products: List<PaperProductEntity>,
    initialProduct: PaperProductEntity,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (String, Long, PaperUnit, Long, String, String, String, String, String, Boolean, PaperStockPurpose) -> Unit
) {
    var selectedProduct by remember { mutableStateOf(initialProduct) }
    var productExpanded by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(PaperUnit.REAM) }
    var unitExpanded by remember { mutableStateOf(false) }
    var stockPurpose by remember { mutableStateOf(PaperStockPurpose.BUSINESS_OPERATION) }
    var qtyText by remember { mutableStateOf("5") }
    var totalCostText by remember { mutableStateOf("") }
    var supplier by remember { mutableStateOf("") }
    var invoice by remember { mutableStateOf("") }
    var lotNum by remember { mutableStateOf("") }
    var storageLoc by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var paidOnCredit by remember { mutableStateOf(false) }

    val parsedQty = (qtyText.toLongOrNull() ?: 0L).coerceAtLeast(0L)
    val previewSheets = remember(parsedQty, unit, selectedProduct) {
        if (parsedQty <= 0L) 0L else PaperCalculationEngine.toSheets(parsedQty, unit, selectedProduct.sheetsPerReam, selectedProduct.sheetsPerBox)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Purchase Paper / Reams") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(expanded = productExpanded, onExpandedChange = { productExpanded = it }) {
                    OutlinedTextField(
                        value = selectedProduct.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Paper Product") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                        products.forEach { p ->
                            DropdownMenuItem(text = { Text("${p.name} (${p.sheetsPerReam}/ream)") }, onClick = { selectedProduct = p; productExpanded = false })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qtyText, { qtyText = it.filter(Char::isDigit) }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f).testTag("paper_purchase_qty_input"))
                    ExposedDropdownMenuBox(expanded = unitExpanded, onExpandedChange = { unitExpanded = it }, modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = unit.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Unit") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = unitExpanded, onDismissRequest = { unitExpanded = false }) {
                            PaperUnit.entries.forEach { u ->
                                DropdownMenuItem(text = { Text(u.label) }, onClick = { unit = u; unitExpanded = false })
                            }
                        }
                    }
                }
                Text("Converts to $previewSheets physical sheets", style = MaterialTheme.typography.labelMedium, color = LocalPosColors.current.accentBlue)

                Text("Stock Purpose", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        PaperStockPurpose.BUSINESS_OPERATION,
                        PaperStockPurpose.SALE_STOCK,
                        PaperStockPurpose.MIXED
                    ).forEach { purpose ->
                        FilterChip(
                            selected = stockPurpose == purpose,
                            onClick = { stockPurpose = purpose },
                            label = { Text(purpose.label) },
                            modifier = Modifier.testTag("paper_purchase_purpose_${purpose.name}")
                        )
                    }
                }

                OutlinedTextField(totalCostText, { totalCostText = it }, label = { Text("Total Purchase Cost ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth().testTag("paper_purchase_cost_input"))
                OutlinedTextField(supplier, { supplier = it }, label = { Text("Supplier Name") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(invoice, { invoice = it }, label = { Text("Invoice #") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(lotNum, { lotNum = it }, label = { Text("Lot # (Auto if blank)") }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(storageLoc, { storageLoc = it }, label = { Text("Storage Shelf / Cabinet") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Purchased on Supplier Credit")
                    Switch(checked = paidOnCredit, onCheckedChange = { paidOnCredit = it })
                }
            }
        },
        confirmButton = {
            val totalMinor = MoneyFormatter.parseInputToMinor(totalCostText, currency)
            Button(
                enabled = parsedQty > 0L && totalMinor >= 0L,
                onClick = { onSave(selectedProduct.id, parsedQty, unit, totalMinor, supplier, invoice, lotNum, storageLoc, notes, paidOnCredit, stockPurpose) },
                modifier = Modifier.testTag("paper_purchase_save_button")
            ) { Text("Record Purchase") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun PaperLotDetailDialog(
    lot: PaperLotEntity,
    product: PaperProductEntity?,
    allocations: List<PaperAllocationEntity>,
    currency: String,
    canViewCosts: Boolean,
    canAdjust: Boolean,
    canExhaust: Boolean,
    onDismiss: () -> Unit,
    onAdjust: () -> Unit,
    onClassifyPurpose: () -> Unit,
    onMarkExhausted: () -> Unit
) {
    val posColors = LocalPosColors.current
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US) }
    val purpose = PaperStockPurpose.fromRaw(lot.stockPurpose)
    val sheetsPerReam = product?.sheetsPerReam ?: DEFAULT_SHEETS_PER_REAM
    val qtyDisplay = PaperStockAccounting.quantity(lot.remainingSheets.coerceAtLeast(0L), sheetsPerReam)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lot ${lot.lotNumber}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${product?.name ?: "Paper"} • Status: ${lot.status}", fontWeight = FontWeight.Bold)
                Surface(
                    color = if (purpose == PaperStockPurpose.LEGACY_UNCLASSIFIED) posColors.warningContainer else posColors.accentBlueContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        "Purpose: ${purpose.label}",
                        color = if (purpose == PaperStockPurpose.LEGACY_UNCLASSIFIED) posColors.warning else posColors.accentBlue,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text("Supplier: ${lot.supplierName} • Purchased: ${dateFmt.format(Date(lot.purchaseDateEpochMs))}", style = MaterialTheme.typography.bodySmall)
                Text("Original: ${lot.purchasedSheets} sheets (${lot.purchasedReams} reams)", style = MaterialTheme.typography.bodySmall)
                Text("Remaining: ${qtyDisplay.label}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("Consumed: ${lot.consumedSheets} • Wasted: ${lot.wastedSheets}", style = MaterialTheme.typography.bodySmall)
                if (canViewCosts) {
                    val unitCost = PaperCalculationEngine.informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets)
                    Text("Lot Cost: ${MoneyFormatter.format(lot.totalCostMinor, currency)} (~${MoneyFormatter.format(unitCost, currency)}/sheet)", style = MaterialTheme.typography.bodySmall)
                }
                lot.exhaustedEpochMs?.let { Text("Exhausted at: ${dateFmt.format(Date(it))}", color = posColors.danger, style = MaterialTheme.typography.bodySmall) }
                Text("Recent Consumption Slices (${allocations.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                if (allocations.isEmpty()) {
                    Text("No consumptions deducted from this lot yet.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                } else {
                    allocations.take(15).forEach { alloc ->
                        Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "-${alloc.sheetsAllocated} sheets (left: ${alloc.lotRemainingAfterSheets}) • ${dateFmt.format(Date(alloc.createdEpochMs))}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
                if (canAdjust && lot.status != PaperLotStatus.ARCHIVED.name) {
                    OutlinedButton(
                        onClick = onClassifyPurpose,
                        modifier = Modifier.fillMaxWidth().testTag("paper_lot_classify_button")
                    ) {
                        Text(if (purpose == PaperStockPurpose.LEGACY_UNCLASSIFIED) "Classify Stock Purpose" else "Reclassify Purpose")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onAdjust, modifier = Modifier.weight(1f)) { Text("Adjust Stock") }
                        if (canExhaust && lot.status != PaperLotStatus.EXHAUSTED.name) {
                            OutlinedButton(onClick = onMarkExhausted, modifier = Modifier.weight(1f)) { Text("Exhaust Lot") }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaperClassifyPurposeDialog(
    lot: PaperLotEntity,
    onDismiss: () -> Unit,
    onConfirm: (PaperStockPurpose, String) -> Unit
) {
    val initial = PaperStockPurpose.fromRaw(lot.stockPurpose).let {
        if (it == PaperStockPurpose.LEGACY_UNCLASSIFIED) PaperStockPurpose.BUSINESS_OPERATION else it
    }
    var selectedPurpose by remember { mutableStateOf(initial) }
    var reason by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Classify Lot ${lot.lotNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Choose whether this ream lot is kept for internal print/copy operations, direct resale, or mixed use.",
                    style = MaterialTheme.typography.bodySmall
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        PaperStockPurpose.BUSINESS_OPERATION,
                        PaperStockPurpose.SALE_STOCK,
                        PaperStockPurpose.MIXED
                    ).forEach { purpose ->
                        FilterChip(
                            selected = selectedPurpose == purpose,
                            onClick = { selectedPurpose = purpose },
                            label = { Text(purpose.label) },
                            modifier = Modifier.testTag("paper_classify_${purpose.name}")
                        )
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Mandatory Audit Reason") },
                    modifier = Modifier.fillMaxWidth().testTag("paper_classify_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reason.isNotBlank(),
                onClick = { onConfirm(selectedPurpose, reason) },
                modifier = Modifier.testTag("paper_classify_confirm_button")
            ) { Text("Save Classification") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun PaperStockAdjustmentDialog(
    lot: PaperLotEntity,
    onDismiss: () -> Unit,
    onConfirm: (Long, String) -> Unit
) {
    var deltaText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    val parsedDelta = deltaText.trim().toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust ${lot.lotNumber} (${lot.remainingSheets} sh)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(deltaText, { deltaText = it }, label = { Text("Sheet Delta (+add or -deduct)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(reason, { reason = it }, label = { Text("Mandatory Audit Reason") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = parsedDelta != 0L && reason.isNotBlank(), onClick = { onConfirm(parsedDelta, reason) }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun PaperReasonConfirmationDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(reason, { reason = it }, label = { Text("Mandatory Reason") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = reason.isNotBlank(), onClick = { onConfirm(reason) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

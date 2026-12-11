package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.paper.PaperAllocationStrategy
import space.altavox.domain.paper.PaperCalculationEngine
import space.altavox.domain.paper.PaperConsumptionType
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperStockPurpose
import space.altavox.domain.paper.PrintSides
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PaperOperationsTab(
    uiState: PaperWorkspaceUiState,
    businessId: String,
    branchId: String,
    actorUid: String,
    actorName: String,
    currency: String,
    canRecordConsumption: Boolean,
    canAdjustOrWaste: Boolean,
    canViewCosts: Boolean,
    viewModel: PaperViewModel,
    onRequestReverse: (PaperConsumptionEntity) -> Unit
) {
    val posColors = LocalPosColors.current
    val activeProducts = remember(uiState.products) { uiState.products.filter { it.isActive } }
    var selectedProduct by remember(activeProducts) { mutableStateOf(activeProducts.firstOrNull()) }
    var productExpanded by remember { mutableStateOf(false) }

    var mode by remember { mutableStateOf(PaperConsumptionType.CUSTOMER_PHOTOCOPY) }
    var strategy by remember(uiState.settings) {
        mutableStateOf(PaperAllocationStrategy.fromRaw(uiState.settings?.defaultAllocationStrategy ?: "FIFO"))
    }
    var specificLotId by remember { mutableStateOf("") }
    var lotExpanded by remember { mutableStateOf(false) }

    var originalPagesText by remember { mutableStateOf("10") }
    var copyCountText by remember { mutableStateOf("1") }
    var printSides by remember { mutableStateOf(PrintSides.SINGLE) }
    var pagesPerSheetText by remember { mutableStateOf("1") }
    var wastedSheetsText by remember { mutableStateOf("0") }
    var confirmedActualText by remember { mutableStateOf("") }
    var revenueText by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val availableLotsForProduct = remember(uiState.lots, selectedProduct) {
        uiState.lots.filter {
            it.productId == selectedProduct?.id &&
                it.remainingSheets > 0L &&
                it.status in setOf(PaperLotStatus.AVAILABLE.name, PaperLotStatus.IN_USE.name)
        }
    }

    val parsedPages = (originalPagesText.toLongOrNull() ?: 0L).coerceAtLeast(0L)
    val parsedCopies = (copyCountText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
    val parsedPagesPerSheet = (pagesPerSheetText.toIntOrNull() ?: 1).coerceIn(1, 16)
    val parsedWaste = (wastedSheetsText.toLongOrNull() ?: 0L).coerceAtLeast(0L)
    val parsedConfirmed = confirmedActualText.trim().toLongOrNull()

    val previewCalc = remember(parsedPages, parsedCopies, printSides, parsedPagesPerSheet, parsedWaste, parsedConfirmed, mode) {
        if (mode == PaperConsumptionType.WASTAGE || mode == PaperConsumptionType.DAMAGED_STOCK) {
            val w = parsedWaste.coerceAtLeast(1L)
            PaperCalculationEngine.calculatePhysicalSheets(w, 1L, PrintSides.SINGLE, 1, 0L, null)
        } else {
            PaperCalculationEngine.calculatePhysicalSheets(parsedPages, parsedCopies, printSides, parsedPagesPerSheet, parsedWaste, parsedConfirmed)
        }
    }

    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.US) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Photocopy, Printing & Wastage Consumption", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                PaperConsumptionType.CUSTOMER_PHOTOCOPY to "Photocopy",
                PaperConsumptionType.CUSTOMER_PRINTING to "Printing",
                PaperConsumptionType.WASTAGE to "Wastage",
                PaperConsumptionType.DAMAGED_STOCK to "Damaged"
            ).forEach { (t, label) ->
                FilterChip(
                    selected = mode == t,
                    onClick = { mode = t },
                    label = { Text(label) },
                    modifier = Modifier.testTag("paper_mode_${t.name}")
                )
            }
        }

        val allowed = if (mode == PaperConsumptionType.WASTAGE || mode == PaperConsumptionType.DAMAGED_STOCK) {
            canAdjustOrWaste
        } else canRecordConsumption

        if (!allowed) {
            Surface(color = posColors.warningContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Your role does not allow recording ${mode.label.lowercase()}.",
                    color = posColors.warning,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else if (activeProducts.isEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Add a paper product and purchase reams in the Inventory tab first.",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            Card(shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(expanded = productExpanded, onExpandedChange = { productExpanded = it }) {
                        OutlinedTextField(
                            value = selectedProduct?.let { "${it.name} (${it.paperSize} ${it.gsmWeight}gsm)" }.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Paper Product") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor().testTag("paper_op_product_dropdown")
                        )
                        ExposedDropdownMenu(expanded = productExpanded, onDismissRequest = { productExpanded = false }) {
                            activeProducts.forEach { prod ->
                                DropdownMenuItem(
                                    text = { Text("${prod.name} (${prod.paperSize} ${prod.gsmWeight}gsm)") },
                                    onClick = {
                                        selectedProduct = prod
                                        specificLotId = ""
                                        productExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (mode == PaperConsumptionType.CUSTOMER_PHOTOCOPY || mode == PaperConsumptionType.CUSTOMER_PRINTING) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = originalPagesText,
                                onValueChange = { originalPagesText = it.filter(Char::isDigit) },
                                label = { Text("Doc Pages") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("paper_op_pages_input")
                            )
                            OutlinedTextField(
                                value = copyCountText,
                                onValueChange = { copyCountText = it.filter(Char::isDigit) },
                                label = { Text("Copies") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("paper_op_copies_input")
                            )
                            OutlinedTextField(
                                value = pagesPerSheetText,
                                onValueChange = { pagesPerSheetText = it.filter(Char::isDigit) },
                                label = { Text("Pages/Side") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrintSides.entries.forEach { side ->
                                FilterChip(
                                    selected = printSides == side,
                                    onClick = { printSides = side },
                                    label = { Text(side.label) },
                                    modifier = Modifier.testTag("paper_op_sides_${side.name}")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = wastedSheetsText,
                                onValueChange = { wastedSheetsText = it.filter(Char::isDigit) },
                                label = { Text("Spoiled/Jammed Sheets") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("paper_op_wasted_input")
                            )
                            OutlinedTextField(
                                value = confirmedActualText,
                                onValueChange = { confirmedActualText = it.filter(Char::isDigit) },
                                label = { Text("Actual Override (Opt)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f).testTag("paper_op_confirmed_input")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = revenueText,
                                onValueChange = { revenueText = it },
                                label = { Text("Job Revenue ($currency)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("paper_op_revenue_input")
                            )
                            OutlinedTextField(
                                value = customerName,
                                onValueChange = { customerName = it },
                                label = { Text("Customer (Opt)") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        OutlinedTextField(
                            value = wastedSheetsText,
                            onValueChange = { wastedSheetsText = it.filter(Char::isDigit) },
                            label = { Text("Wasted / Damaged Sheets") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("paper_op_wasted_input")
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(PaperAllocationStrategy.FIFO, PaperAllocationStrategy.FEFO, PaperAllocationStrategy.SPECIFIC_LOT).forEach { s ->
                            FilterChip(
                                selected = strategy == s,
                                onClick = { strategy = s },
                                label = { Text(s.name) }
                            )
                        }
                    }

                    if (strategy == PaperAllocationStrategy.SPECIFIC_LOT) {
                        val selectedLot = availableLotsForProduct.firstOrNull { it.id == specificLotId } ?: availableLotsForProduct.firstOrNull()
                        val selectedPurpose = selectedLot?.let { PaperStockPurpose.fromRaw(it.stockPurpose) }
                        ExposedDropdownMenuBox(expanded = lotExpanded, onExpandedChange = { lotExpanded = it }) {
                            OutlinedTextField(
                                value = selectedLot?.let { "${it.lotNumber} (${it.remainingSheets} sh • ${PaperStockPurpose.fromRaw(it.stockPurpose).label})" } ?: "No open lots",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Specific Ream Lot") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = lotExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor()
                            )
                            ExposedDropdownMenu(expanded = lotExpanded, onDismissRequest = { lotExpanded = false }) {
                                availableLotsForProduct.forEach { lot ->
                                    DropdownMenuItem(
                                        text = { Text("${lot.lotNumber} • ${lot.remainingSheets} sheets (${PaperStockPurpose.fromRaw(lot.stockPurpose).label})") },
                                        onClick = {
                                            specificLotId = lot.id
                                            lotExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        if (selectedPurpose == PaperStockPurpose.SALE_STOCK) {
                            Surface(
                                color = posColors.warningContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("paper_op_sale_stock_warning")
                            ) {
                                Text(
                                    "Notice: This lot is marked 'For sale'. Confirm before deducting retail resale stock for a job.",
                                    color = posColors.warning,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Job notes / reason") },
                        modifier = Modifier.fillMaxWidth().testTag("paper_op_notes_input")
                    )

                    Surface(color = posColors.accentBlueContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Physical Sheets to Deduct: ${previewCalc.actualSheetsConsumed} sheets",
                                fontWeight = FontWeight.Bold,
                                color = posColors.accentBlue
                            )
                            if (mode == PaperConsumptionType.CUSTOMER_PHOTOCOPY || mode == PaperConsumptionType.CUSTOMER_PRINTING) {
                                Text(
                                    "Formula: ${previewCalc.theoreticalBaseSheets} theoretical (${previewCalc.originalPages}p x ${previewCalc.copyCount} copies, ${previewCalc.printSides.name}) + ${previewCalc.wastedSheets} waste",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (previewCalc.operatorConfirmedActual && previewCalc.discrepancySheets != 0L) {
                                    val sign = if (previewCalc.discrepancySheets > 0L) "+" else ""
                                    Text(
                                        "Confirmed override variance vs theoretical: $sign${previewCalc.discrepancySheets} sheets",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = posColors.warning,
                                        modifier = Modifier.testTag("paper_op_variance_label")
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        enabled = !uiState.isBusy && selectedProduct != null && previewCalc.actualSheetsConsumed > 0L,
                        onClick = {
                            val prod = selectedProduct ?: return@Button
                            val revMinor = if (mode.isRevenueBearing) MoneyFormatter.parseInputToMinor(revenueText, currency) else 0L
                            val effectivePages = if (mode == PaperConsumptionType.WASTAGE || mode == PaperConsumptionType.DAMAGED_STOCK) {
                                previewCalc.actualSheetsConsumed
                            } else parsedPages
                            val effectiveCopies = if (mode == PaperConsumptionType.WASTAGE || mode == PaperConsumptionType.DAMAGED_STOCK) 1L else parsedCopies
                            val effectiveWaste = if (mode == PaperConsumptionType.WASTAGE || mode == PaperConsumptionType.DAMAGED_STOCK) 0L else parsedWaste
                            val chosenLot = if (strategy == PaperAllocationStrategy.SPECIFIC_LOT) {
                                specificLotId.ifBlank { availableLotsForProduct.firstOrNull()?.id.orEmpty() }
                            } else ""

                            viewModel.recordConsumption(
                                businessId = businessId,
                                branchId = branchId,
                                productId = prod.id,
                                consumptionType = mode,
                                originalPages = effectivePages,
                                copyCount = effectiveCopies,
                                printSides = if (mode.isRevenueBearing) printSides else PrintSides.SINGLE,
                                pagesPerSheet = if (mode.isRevenueBearing) parsedPagesPerSheet else 1,
                                wastedSheets = effectiveWaste,
                                operatorConfirmedActualSheets = if (mode.isRevenueBearing) parsedConfirmed else null,
                                revenueMinor = revMinor,
                                allocationStrategy = strategy,
                                specificLotId = chosenLot,
                                customerName = customerName,
                                notes = notes,
                                actorUid = actorUid,
                                actorName = actorName
                            ) {
                                revenueText = ""
                                wastedSheetsText = "0"
                                confirmedActualText = ""
                                notes = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("paper_op_submit_button")
                    ) {
                        Text("Record ${mode.label}")
                    }
                }
            }
        }

        Text("Recent Paper Consumption Jobs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        val productMap = uiState.products.associateBy { it.id }
        val nonOfficeConsumptions = remember(uiState.consumptions) {
            uiState.consumptions.filter {
                it.consumptionType !in setOf(PaperConsumptionType.OFFICE_USAGE.name, PaperConsumptionType.ADMINISTRATIVE_USAGE.name)
            }.take(30)
        }
        if (nonOfficeConsumptions.isEmpty()) {
            Text("No photocopy, printing, or wastage entries yet.", color = posColors.mutedText, style = MaterialTheme.typography.bodySmall)
        } else {
            nonOfficeConsumptions.forEach { cons ->
                Card(shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, posColors.border), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${cons.jobNumber} • ${productMap[cons.productId]?.name ?: "Paper"}", fontWeight = FontWeight.Bold)
                            Text(cons.status, color = if (cons.status == "REVERSED") posColors.danger else posColors.success, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(
                            "${PaperConsumptionType.fromRaw(cons.consumptionType).label} • ${cons.actualSheetsConsumed} sheets (${cons.originalPages}p x ${cons.copyCount}, ${cons.printSides}) • ${dateFmt.format(Date(cons.createdEpochMs))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                buildString {
                                    if (cons.revenueMinor > 0L) append("Rev ${MoneyFormatter.format(cons.revenueMinor, currency)}")
                                    if (canViewCosts) {
                                        if (isNotEmpty()) append(" • ")
                                        append("Cost ${MoneyFormatter.format(cons.paperCostMinor, currency)}")
                                        if (cons.revenueMinor > 0L) append(" • Margin ${MoneyFormatter.format(cons.grossMarginMinor, currency)}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (cons.status == "RECORDED" && canAdjustOrWaste) {
                                TextButton(
                                    onClick = { onRequestReverse(cons) },
                                    modifier = Modifier.testTag("paper_reverse_${cons.id}")
                                ) {
                                    Text("Reverse")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

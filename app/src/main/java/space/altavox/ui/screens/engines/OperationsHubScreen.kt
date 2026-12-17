package space.altavox.ui.screens.engines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.erp.ErpOperationsEngine
import space.altavox.domain.erp.QualityInspectionRecord
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.ProductionOrder
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferStatus
import space.altavox.ui.EngineUiState
import space.altavox.ui.EngineViewModelDelegate
import space.altavox.ui.ErpUiState
import space.altavox.ui.ErpViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperationsHubScreen(
    posState: PosUiState,
    engineState: EngineUiState,
    erpState: ErpUiState,
    viewModel: PosViewModel,
    engineDelegate: EngineViewModelDelegate,
    erpDelegate: ErpViewModelDelegate
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateBom by remember { mutableStateOf(false) }
    var showAddQc by remember { mutableStateOf(false) }
    var completingOrder by remember { mutableStateOf<ProductionOrder?>(null) }
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current
    val sw = posState.language == "sw"
    val haptic = LocalHapticFeedback.current

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PosPageHeader(
            title = if (sw) "Uendeshaji, Uzalishaji & QC" else "Operations, Production & QC",
            subtitle = if (sw) "Ujazaji stoo, uhamishaji, kazi za uzalishaji (WIP) & ukaguzi" else "Replenishment, rebalancing, BOM WIP & quality control"
        )
        SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 0
                },
                modifier = Modifier.testTag("ops_tab_restock"),
                text = { Text(if (sw) "Jaza stoo" else "Restock") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 1
                },
                modifier = Modifier.testTag("ops_tab_transfers"),
                text = { Text(if (sw) "Hamisha" else "Transfers") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = {
                    if (selectedTab != 2) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 2
                },
                modifier = Modifier.testTag("ops_tab_production"),
                text = { Text(if (sw) "Uzalishaji" else "Production WIP") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = {
                    if (selectedTab != 3) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 3
                },
                modifier = Modifier.testTag("ops_tab_qc"),
                text = { Text(if (sw) "Ubora (${erpState.qualityInspections.size})" else "Quality QC (${erpState.qualityInspections.size})") }
            )
        }

        when (selectedTab) {
            0 -> ReplenishmentPlannerPanel(
                posState = posState,
                onCreateDraft = { recommendation ->
                    val supplier = posState.suppliers.firstOrNull { it.id == recommendation.recommendedSupplierId }
                        ?: posState.suppliers.firstOrNull()
                    val product = posState.products.firstOrNull { it.id == recommendation.productId }
                    if (supplier != null && product != null) {
                        viewModel.createPurchaseOrder(
                            supplier = supplier,
                            product = product,
                            qty = recommendation.suggestedOrderQty,
                            unitCostMinor = recommendation.estimatedUnitCostMinor,
                            paidMinor = 0L,
                            invoiceNumber = "AUTO-${recommendation.sku.take(6)}",
                            receiveImmediately = false
                        )
                    }
                }
            )
            1 -> {
                val activeTransferCount = posState.stockTransfers.count {
                    it.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES
                }
                val inTransitCount = posState.stockTransfers.count {
                    it.status == StockTransferStatus.IN_TRANSIT
                }
                if (activeTransferCount > 0) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth().testTag("ops_active_transfers_banner")
                    ) {
                        Text(
                            text = if (sw) {
                                "Maombi $activeTransferCount ya uhamisho yanaendelea ($inTransitCount njiani). Fungua Stoo -> Usawazishaji kusimamia."
                            } else {
                                "$activeTransferCount active branch transfer(s) ($inTransitCount in transit). Manage approvals, dispatch & receiving in Inventory -> Branch Sync."
                            },
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (engineState.transferSuggestions.isEmpty()) {
                    Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(
                            if (sw) "Hakuna mapendekezo ya uhamisho wa matawi sasa." else "No cross-branch surplus/deficit rebalancing transfers suggested right now.",
                            modifier = Modifier.padding(20.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(engineState.transferSuggestions, key = { "${it.fromProductId}_${it.toProductId}" }) { tr ->
                            Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${tr.productName} (${tr.sku})", fontWeight = FontWeight.Bold)
                                    Text("Transfer ${tr.suggestedTransferQty} units: ${tr.fromBranchName} (${tr.fromAvailableQty}) -> ${tr.toBranchName} (${tr.toCurrentQty})", style = MaterialTheme.typography.bodySmall)
                                    val srcProd = posState.products.firstOrNull { it.id == tr.fromProductId }
                                    if (srcProd != null && posState.hasPermission(PosPermission.MANAGE_INVENTORY)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.createStockTransferRequest(
                                                        sourceBranchId = tr.fromBranchId,
                                                        targetBranchId = tr.toBranchId,
                                                        lines = listOf(
                                                            StockTransferLine(
                                                                sourceProductId = srcProd.id,
                                                                targetProductId = tr.toProductId,
                                                                sku = srcProd.sku,
                                                                productName = srcProd.name,
                                                                unit = srcProd.unit,
                                                                requestedQty = tr.suggestedTransferQty,
                                                                unitCostMinor = srcProd.purchasePriceMinor
                                                            )
                                                        ),
                                                        reason = "Autonomous branch rebalancing",
                                                        notes = "Suggested due to low stock at ${tr.toBranchName}"
                                                    )
                                                },
                                                modifier = Modifier.testTag("ops_request_transfer_${tr.sku}")
                                            ) { Text(if (sw) "Omba Uhamisho" else "Request Transfer") }
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.transferStock(srcProd, tr.toBranchId, tr.suggestedTransferQty, "Autonomous rebalancing")
                                                },
                                                modifier = Modifier.testTag("ops_instant_transfer_${tr.sku}")
                                            ) { Text(if (sw) "Hamisha Papo Hapo" else "Instant Transfer") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (sw) "BOM & Oda za Uzalishaji" else "Manufacturing BOMs & WIP Orders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (posState.hasPermission(PosPermission.MANAGE_PRODUCTION) && posState.products.size >= 2) {
                        Button(onClick = { showCreateBom = true }, modifier = Modifier.testTag("create_bom_button")) { Text("+ BOM") }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(engineState.boms, key = { it.id }) { bom ->
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(bom.finishedProductName, fontWeight = FontWeight.Bold)
                                Text(
                                    "Yield: ${bom.outputQtyPerBatch} units/batch • Est Unit Cost ${MoneyFormatter.format(bom.unitProductionCostMinor, currency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText
                                )
                                if (posState.hasPermission(PosPermission.MANAGE_PRODUCTION)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { engineDelegate.startWorkOrder(bom, 1L) },
                                            modifier = Modifier.testTag("start_wip_${bom.id}")
                                        ) { Text(if (sw) "Anza WIP" else "Start WIP Batch") }
                                        Button(
                                            onClick = { engineDelegate.runProductionOrder(bom, 1L) },
                                            modifier = Modifier.testTag("quick_produce_${bom.id}")
                                        ) { Text(if (sw) "Kamilisha Moja" else "Instant Produce") }
                                    }
                                }
                            }
                        }
                    }
                    if (engineState.productionOrders.isNotEmpty()) {
                        item {
                            Text(
                                if (sw) "Oda za Uzalishaji (${engineState.productionOrders.size})" else "Production & WIP Orders (${engineState.productionOrders.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(engineState.productionOrders, key = { it.id }) { ord ->
                            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${ord.orderNumber} • ${ord.finishedProductName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                        val detail = if (ord.status == "IN_PROGRESS") {
                                            "Planned: ${ord.plannedQty} • Raw materials issued (WIP)"
                                        } else {
                                            "Produced: +${ord.producedQty} • Waste: ${ord.wasteQty} • ${ord.status}"
                                        }
                                        Text(detail, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    }
                                    if (ord.status == "IN_PROGRESS" && posState.hasPermission(PosPermission.MANAGE_PRODUCTION)) {
                                        Button(
                                            onClick = { completingOrder = ord },
                                            modifier = Modifier.testTag("complete_wip_${ord.id}")
                                        ) { Text(if (sw) "Kamilisha" else "Complete WIP") }
                                    } else {
                                        Text(
                                            ord.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (ord.status == "COMPLETED") posColors.success else posColors.warning
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> QualityControlTab(
                sw = sw,
                qcList = erpState.qualityInspections,
                canEdit = posState.hasPermission(PosPermission.MANAGE_PRODUCTION) ||
                    posState.hasPermission(PosPermission.MANAGE_INVENTORY) ||
                    posState.hasPermission(PosPermission.MANAGE_SETTINGS),
                onAddQc = { showAddQc = true }
            )
        }
    }

    completingOrder?.let { ord ->
        var producedStr by remember(ord.id) { mutableStateOf(ord.plannedQty.toString()) }
        var wasteStr by remember(ord.id) { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { completingOrder = null },
            title = { Text(if (sw) "Kamilisha ${ord.orderNumber}" else "Complete WIP ${ord.orderNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${ord.finishedProductName} (Planned: ${ord.plannedQty})", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = producedStr,
                        onValueChange = { producedStr = it },
                        label = { Text(if (sw) "Idadi Bora Zilizozalishwa" else "Good Finished Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wip_produced_input")
                    )
                    OutlinedTextField(
                        value = wasteStr,
                        onValueChange = { wasteStr = it },
                        label = { Text(if (sw) "Hasara / Mabaki" else "Scrap / Waste Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wip_waste_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        engineDelegate.completeWorkOrder(
                            order = ord,
                            producedQty = (producedStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
                            wasteQty = (wasteStr.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                        )
                        completingOrder = null
                    },
                    modifier = Modifier.testTag("confirm_complete_wip_button")
                ) { Text(if (sw) "Ongeza Stoo & Funga" else "Finish & Stock") }
            },
            dismissButton = { TextButton(onClick = { completingOrder = null }) { Text(if (sw) "Ghairi" else "Cancel") } }
        )
    }

    if (showAddQc) {
        var qcType by remember { mutableStateOf("PRODUCTION_WIP") }
        var refNumber by remember { mutableStateOf("") }
        var productName by remember { mutableStateOf(posState.products.firstOrNull()?.name.orEmpty()) }
        var inspectedStr by remember { mutableStateOf("10") }
        var defectStr by remember { mutableStateOf("0") }
        var qcStatus by remember { mutableStateOf("PASSED") }
        var findings by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddQc = false },
            title = { Text(if (sw) "Rekodi Ukaguzi wa Ubora (QC)" else "Log Quality Inspection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("INCOMING_GRN", "PRODUCTION_WIP", "FINISHED_GOODS").forEach { t ->
                            FilterChip(selected = qcType == t, onClick = { qcType = t }, label = { Text(t.substringAfter('_')) })
                        }
                    }
                    OutlinedTextField(value = refNumber, onValueChange = { refNumber = it }, label = { Text("Batch / GRN / Ref #") }, singleLine = true)
                    OutlinedTextField(value = productName, onValueChange = { productName = it }, label = { Text("Item / Product Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = inspectedStr,
                            onValueChange = { inspectedStr = it },
                            label = { Text("Sample Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = defectStr,
                            onValueChange = { defectStr = it },
                            label = { Text("Defects") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PASSED", "HOLD", "FAILED").forEach { st ->
                            FilterChip(selected = qcStatus == st, onClick = { qcStatus = st }, label = { Text(st) })
                        }
                    }
                    OutlinedTextField(value = findings, onValueChange = { findings = it }, label = { Text("Inspector Findings") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        erpDelegate.saveQualityInspection(
                            QualityInspectionRecord(
                                inspectionType = qcType,
                                referenceNumber = refNumber.ifBlank { "QC-${System.currentTimeMillis() % 10000}" },
                                productName = productName.ifBlank { "Batch Item" },
                                inspectorName = posState.activeMember?.displayName ?: posState.userProfile?.displayName ?: "Inspector",
                                inspectedQty = (inspectedStr.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                                defectQty = (defectStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
                                status = qcStatus,
                                findings = findings
                            )
                        )
                        showAddQc = false
                    },
                    modifier = Modifier.testTag("save_qc_button")
                ) { Text(if (sw) "Hifadhi QC" else "Save Inspection") }
            },
            dismissButton = { TextButton(onClick = { showAddQc = false }) { Text(if (sw) "Ghairi" else "Cancel") } }
        )
    }

    if (showCreateBom && posState.products.size >= 2) {
        var finishedProduct by remember { mutableStateOf<Product>(posState.products.first()) }
        var componentProduct by remember { mutableStateOf<Product>(posState.products.last()) }
        var compQtyStr by remember { mutableStateOf("2") }
        var batchYieldStr by remember { mutableStateOf("10") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateBom = false },
            title = { Text("Define Bill of Materials (BOM)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Finished Good: ${finishedProduct.name}", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        posState.products.take(3).forEach { p ->
                            FilterChip(selected = finishedProduct.id == p.id, onClick = { finishedProduct = p }, label = { Text(p.name.take(12)) })
                        }
                    }
                    Text("Raw Component: ${componentProduct.name}", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        posState.products.filter { it.id != finishedProduct.id }.take(3).forEach { p ->
                            FilterChip(selected = componentProduct.id == p.id, onClick = { componentProduct = p }, label = { Text(p.name.take(12)) })
                        }
                    }
                    OutlinedTextField(value = compQtyStr, onValueChange = { compQtyStr = it }, label = { Text("Component Qty / Batch") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = batchYieldStr, onValueChange = { batchYieldStr = it }, label = { Text("Output Yield Units / Batch") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Recipe / Production Notes") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    engineDelegate.saveBom(
                        finishedProduct = finishedProduct,
                        componentProduct = componentProduct,
                        componentQty = (compQtyStr.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                        outputQtyPerBatch = (batchYieldStr.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                        notes = notes
                    )
                    showCreateBom = false
                }) { Text("Save BOM") }
            },
            dismissButton = { TextButton(onClick = { showCreateBom = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun QualityControlTab(
    sw: Boolean,
    qcList: List<QualityInspectionRecord>,
    canEdit: Boolean,
    onAddQc: () -> Unit
) {
    val summary = remember(qcList) { ErpOperationsEngine.summarizeQuality(qcList) }
    val posColors = LocalPosColors.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(if (sw) "Ukaguzi wa Ubora (QC)" else "Quality Control Register", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Pass rate: ${"%.1f".format(summary.passRatePct)}% • Defect rate: ${"%.2f".format(summary.defectRatePct)}% • Hold: ${summary.holdCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
            if (canEdit) {
                Button(onClick = onAddQc, modifier = Modifier.testTag("add_qc_inspection_button")) {
                    Text(if (sw) "+ Kagua" else "+ Inspect")
                }
            }
        }
        if (qcList.isEmpty()) {
            Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Text(
                    if (sw) "Hakuna ukaguzi wa ubora ulioandikwa bado." else "No quality control inspections logged yet.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = posColors.mutedText
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(qcList, key = { it.id }) { qc ->
                    val statusColor = when (qc.status) {
                        "PASSED" -> posColors.success
                        "FAILED" -> posColors.danger
                        else -> posColors.warning
                    }
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${qc.referenceNumber} • ${qc.productName}", fontWeight = FontWeight.Bold)
                                Text(qc.status, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = statusColor)
                            }
                            Text(
                                "${qc.inspectionType} • Inspected: ${qc.inspectedQty}, Defects: ${qc.defectQty} • By ${qc.inspectorName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                            if (qc.findings.isNotBlank()) {
                                Text(qc.findings, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

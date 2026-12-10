package space.altavox.ui.screens.paper

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.PaperCalculationEngine
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperUnit
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PaperManagementScreen(
    posState: PosUiState,
    viewModel: PaperViewModel = hiltViewModel()
) {
    val businessId = posState.activeBusiness?.id.orEmpty()
    val branchId = posState.activeBranch?.id.orEmpty()
    val actorUid = posState.userProfile?.userId.orEmpty()
    val actorName = posState.userProfile?.displayName?.ifBlank { "Operator" } ?: "Operator"
    val currency = posState.activeBusiness?.currency?.ifBlank { "TZS" } ?: "TZS"

    LaunchedEffect(businessId) {
        if (businessId.isNotBlank()) viewModel.bindBusiness(businessId)
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val posColors = LocalPosColors.current

    val canViewInventory = posState.hasPermission(PosPermission.PAPER_INVENTORY_VIEW)
    val canPurchase = posState.hasPermission(PosPermission.PAPER_PURCHASE_CREATE)
    val canRecordConsumption = posState.hasPermission(PosPermission.PAPER_CONSUMPTION_RECORD)
    val canCreateOffice = posState.hasPermission(PosPermission.PAPER_OFFICE_USAGE_CREATE)
    val canAdjustOrWaste = posState.hasPermission(PosPermission.PAPER_ADJUSTMENT_CREATE)
    val canApproveAdj = posState.hasPermission(PosPermission.PAPER_ADJUSTMENT_APPROVE)
    val canViewCosts = posState.hasPermission(PosPermission.PAPER_COST_VIEW)
    val canViewReports = posState.hasPermission(PosPermission.PAPER_REPORTS_VIEW)
    val canViewAudit = posState.hasPermission(PosPermission.PAPER_AUDIT_VIEW)
    val canManageSettings = posState.hasPermission(PosPermission.PAPER_SETTINGS_MANAGE)

    var activeTab by remember { mutableIntStateOf(0) }
    var showNewProductDialog by remember { mutableStateOf(false) }
    var purchaseProduct by remember { mutableStateOf<PaperProductEntity?>(null) }
    var showPurchaseDialog by remember { mutableStateOf(false) }
    var detailLot by remember { mutableStateOf<PaperLotEntity?>(null) }
    var adjustLot by remember { mutableStateOf<PaperLotEntity?>(null) }
    var exhaustConfirmLot by remember { mutableStateOf<PaperLotEntity?>(null) }
    var reverseConfirmConsumption by remember { mutableStateOf<PaperConsumptionEntity?>(null) }

    val tabs = listOf("Dashboard", "Inventory & Lots", "Photocopy & Print", "Office Usage", "Reports", "Audit Trail", "Settings")

    if (!canViewInventory) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Paper & Ream Access Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Ask an owner or manager to grant PAPER_INVENTORY_VIEW.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Description, contentDescription = "Paper and Ream Management", tint = posColors.accentBlue)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Paper & Ream Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${posState.activeBusiness?.name ?: "Workspace"} • ${uiState.metrics.totalRemainingSheets} sheets remaining",
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                    if (posState.isOfflineMode) {
                        Surface(color = posColors.warningContainer, shape = RoundedCornerShape(8.dp)) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CloudOff, contentDescription = "Offline Mode", tint = posColors.warning)
                                Spacer(Modifier.width(4.dp))
                                Text("Offline Local", style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                            }
                        }
                    }
                }

                uiState.feedbackMessage?.let { msg ->
                    Surface(
                        color = if (uiState.isErrorFeedback) posColors.dangerContainer else posColors.successContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("paper_feedback_banner")
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                msg,
                                color = if (uiState.isErrorFeedback) posColors.danger else posColors.success,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearFeedback() }) { Text("Dismiss") }
                        }
                    }
                }
            }
        }

        ScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 8.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("paper_tab_$idx")
                )
            }
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                0 -> PaperDashboardAndAlertsTab(uiState, currency, canViewCosts)
                1 -> PaperInventoryAndLotsTab(
                    uiState = uiState,
                    currency = currency,
                    canPurchase = canPurchase,
                    canViewCosts = canViewCosts,
                    onOpenNewProductDialog = { showNewProductDialog = true },
                    onOpenPurchaseDialog = { prod ->
                        purchaseProduct = prod
                        showPurchaseDialog = true
                    },
                    onOpenLotDetails = { lot -> detailLot = lot }
                )
                2 -> PaperOperationsTab(
                    uiState = uiState,
                    businessId = businessId,
                    branchId = branchId,
                    actorUid = actorUid,
                    actorName = actorName,
                    currency = currency,
                    canRecordConsumption = canRecordConsumption,
                    canAdjustOrWaste = canAdjustOrWaste,
                    canViewCosts = canViewCosts,
                    viewModel = viewModel,
                    onRequestReverse = { cons -> reverseConfirmConsumption = cons }
                )
                3 -> PaperOfficeUsageTab(
                    uiState = uiState,
                    businessId = businessId,
                    branchId = branchId,
                    actorUid = actorUid,
                    actorName = actorName,
                    currency = currency,
                    canCreateOfficeUsage = canCreateOffice,
                    canApproveOfficeUsage = canApproveAdj,
                    canViewCosts = canViewCosts,
                    viewModel = viewModel
                )
                4 -> if (canViewReports) {
                    PaperReportsTab(uiState, posState.activeBusiness, currency, canViewCosts, viewModel)
                } else {
                    Text("Reports permission (PAPER_REPORTS_VIEW) required.", color = posColors.warning)
                }
                5 -> if (canViewAudit) {
                    PaperAuditTrailTab(uiState, viewModel)
                } else {
                    Text("Audit permission (PAPER_AUDIT_VIEW) required.", color = posColors.warning)
                }
                6 -> PaperSettingsTab(uiState, businessId, actorUid, actorName, canManageSettings, viewModel)
            }
        }
    }

    if (showNewProductDialog) {
        PaperProductDialog(
            defaultSheetsPerReam = uiState.settings?.defaultSheetsPerReam ?: DEFAULT_SHEETS_PER_REAM,
            onDismiss = { showNewProductDialog = false },
            onSave = { name, size, gsm, type, brand, color, sku, barcode, sheetsPerReam, sheetsPerBox, reorderSheets, criticalSheets ->
                viewModel.upsertProduct(
                    businessId = businessId,
                    branchId = branchId,
                    existingId = null,
                    name = name,
                    paperSize = size,
                    gsmWeight = gsm,
                    paperType = type,
                    brand = brand,
                    color = color,
                    sku = sku,
                    barcode = barcode,
                    sheetsPerReam = sheetsPerReam,
                    sheetsPerBox = sheetsPerBox,
                    defaultUnit = PaperUnit.REAM,
                    reorderThresholdSheets = reorderSheets,
                    criticalThresholdSheets = criticalSheets,
                    actorUid = actorUid,
                    actorName = actorName
                ) { showNewProductDialog = false }
            }
        )
    }

    if (showPurchaseDialog && uiState.products.isNotEmpty()) {
        PaperPurchaseDialog(
            products = uiState.products.filter { it.isActive },
            initialProduct = purchaseProduct ?: uiState.products.first(),
            currency = currency,
            onDismiss = { showPurchaseDialog = false },
            onSave = { prodId, qty, unit, totalCostMinor, supplier, invoice, lotNum, loc, notes, paidOnCredit ->
                viewModel.recordPurchase(
                    businessId = businessId,
                    branchId = branchId,
                    productId = prodId,
                    quantity = qty,
                    unit = unit,
                    totalCostMinor = totalCostMinor,
                    supplierName = supplier,
                    invoiceNumber = invoice,
                    lotNumberInput = lotNum,
                    storageLocation = loc,
                    notes = notes,
                    paidOnCredit = paidOnCredit,
                    actorUid = actorUid,
                    actorName = actorName
                ) { showPurchaseDialog = false }
            }
        )
    }

    detailLot?.let { lot ->
        PaperLotDetailDialog(
            lot = lot,
            product = uiState.products.firstOrNull { it.id == lot.productId },
            allocations = uiState.allocations.filter { it.lotId == lot.id },
            currency = currency,
            canViewCosts = canViewCosts,
            canAdjust = canApproveAdj || canAdjustOrWaste,
            canExhaust = canApproveAdj,
            onDismiss = { detailLot = null },
            onAdjust = {
                detailLot = null
                adjustLot = lot
            },
            onMarkExhausted = {
                detailLot = null
                exhaustConfirmLot = lot
            }
        )
    }

    adjustLot?.let { lot ->
        PaperStockAdjustmentDialog(
            lot = lot,
            onDismiss = { adjustLot = null },
            onConfirm = { delta, reason ->
                viewModel.adjustLotStock(
                    businessId = businessId,
                    branchId = branchId,
                    lotId = lot.id,
                    sheetDelta = delta,
                    reason = reason,
                    actorUid = actorUid,
                    actorName = actorName
                ) { adjustLot = null }
            }
        )
    }

    exhaustConfirmLot?.let { lot ->
        PaperReasonConfirmationDialog(
            title = "Mark Lot ${lot.lotNumber} Exhausted?",
            body = "Remaining ${lot.remainingSheets} sheet(s) will be written off to 0 and this ream lot will move to Exhausted Reams History.",
            confirmLabel = "Mark Exhausted",
            onDismiss = { exhaustConfirmLot = null },
            onConfirm = { reason ->
                viewModel.markLotExhausted(businessId, branchId, lot.id, reason, actorUid, actorName) {
                    exhaustConfirmLot = null
                }
            }
        )
    }

    reverseConfirmConsumption?.let { cons ->
        PaperReasonConfirmationDialog(
            title = "Reverse ${cons.jobNumber}?",
            body = "A compensating REVERSAL movement will restore ${cons.actualSheetsConsumed} sheets back into their source lot(s). The original ledger entry remains visible for audit.",
            confirmLabel = "Reverse Consumption",
            onDismiss = { reverseConfirmConsumption = null },
            onConfirm = { reason ->
                viewModel.reverseConsumption(businessId, branchId, cons.id, reason, actorUid, actorName) {
                    reverseConfirmConsumption = null
                }
            }
        )
    }
}

@Composable
private fun PaperProductDialog(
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaperPurchaseDialog(
    products: List<PaperProductEntity>,
    initialProduct: PaperProductEntity,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (String, Long, PaperUnit, Long, String, String, String, String, String, Boolean) -> Unit
) {
    var selectedProduct by remember { mutableStateOf(initialProduct) }
    var productExpanded by remember { mutableStateOf(false) }
    var unit by remember { mutableStateOf(PaperUnit.REAM) }
    var unitExpanded by remember { mutableStateOf(false) }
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
                onClick = { onSave(selectedProduct.id, parsedQty, unit, totalMinor, supplier, invoice, lotNum, storageLoc, notes, paidOnCredit) },
                modifier = Modifier.testTag("paper_purchase_save_button")
            ) { Text("Record Purchase") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PaperLotDetailDialog(
    lot: PaperLotEntity,
    product: PaperProductEntity?,
    allocations: List<space.altavox.data.local.PaperAllocationEntity>,
    currency: String,
    canViewCosts: Boolean,
    canAdjust: Boolean,
    canExhaust: Boolean,
    onDismiss: () -> Unit,
    onAdjust: () -> Unit,
    onMarkExhausted: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lot ${lot.lotNumber}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${product?.name ?: "Paper"} • Status: ${lot.status}", fontWeight = FontWeight.Bold)
                Text("Supplier: ${lot.supplierName} • Purchased: ${dateFmt.format(Date(lot.purchaseDateEpochMs))}", style = MaterialTheme.typography.bodySmall)
                Text("Original: ${lot.purchasedSheets} sheets (${lot.purchasedReams} reams)", style = MaterialTheme.typography.bodySmall)
                Text("Consumed: ${lot.consumedSheets} • Wasted: ${lot.wastedSheets} • Remaining: ${lot.remainingSheets}", style = MaterialTheme.typography.bodySmall)
                if (canViewCosts) {
                    val unitCost = PaperCalculationEngine.informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets)
                    Text("Lot Cost: ${MoneyFormatter.format(lot.totalCostMinor, currency)} (~${MoneyFormatter.format(unitCost, currency)}/sheet)", style = MaterialTheme.typography.bodySmall)
                }
                lot.exhaustedEpochMs?.let { Text("Exhausted at: ${dateFmt.format(Date(it))}", color = LocalPosColors.current.danger, style = MaterialTheme.typography.bodySmall) }
                Text("Recent Consumption Slices (${allocations.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                if (allocations.isEmpty()) {
                    Text("No consumptions deducted from this lot yet.", style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
                } else {
                    allocations.take(15).forEach { alloc ->
                        Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, LocalPosColors.current.border), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "-${alloc.sheetsAllocated} sheets (left: ${alloc.lotRemainingAfterSheets}) • ${dateFmt.format(Date(alloc.createdEpochMs))}",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
                if (canAdjust && lot.status != PaperLotStatus.ARCHIVED.name) {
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

@Composable
private fun PaperStockAdjustmentDialog(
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
private fun PaperReasonConfirmationDialog(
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

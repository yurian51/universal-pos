package space.altavox.ui.screens.paper

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.domain.model.PosPermission
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.PaperUnit
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperManagementScreen(
    posState: PosUiState,
    viewModel: PaperViewModel = hiltViewModel()
) {
    val isSw = posState.language == "sw"
    val haptic = LocalHapticFeedback.current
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
    var classifyPurposeLot by remember { mutableStateOf<PaperLotEntity?>(null) }
    var exhaustConfirmLot by remember { mutableStateOf<PaperLotEntity?>(null) }
    var reverseConfirmConsumption by remember { mutableStateOf<PaperConsumptionEntity?>(null) }

    val tabs = if (isSw) {
        listOf("Muhtasari", "Stoo & Rimu", "Fotokopi & Print", "Matumizi Ofisi", "Ripoti", "Ukaguzi", "Mipangilio")
    } else {
        listOf("Dashboard", "Inventory & Lots", "Photocopy & Print", "Office Usage", "Reports", "Audit Trail", "Settings")
    }

    if (!canViewInventory) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (isSw) "Ufikiaji wa Karatasi & Rimu Umezuiwa" else "Paper & Ream Access Restricted",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isSw) "Muombe mmiliki au meneja akupe ruhusa ya PAPER_INVENTORY_VIEW." else "Ask an owner or manager to grant PAPER_INVENTORY_VIEW.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText
            )
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Description, contentDescription = if (isSw) "Usimamizi wa Karatasi na Rimu" else "Paper and Ream Management", tint = posColors.accentBlue)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                if (isSw) "Usimamizi wa Karatasi & Rimu" else "Paper & Ream Management",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                if (isSw) {
                                    "${posState.activeBusiness?.name ?: "Biashara"} • karatasi ${uiState.metrics.totalRemainingSheets} zilizobaki"
                                } else {
                                    "${posState.activeBusiness?.name ?: "Workspace"} • ${uiState.metrics.totalRemainingSheets} sheets remaining"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = posColors.mutedText
                            )
                        }
                    }
                    if (posState.isOfflineMode) {
                        Surface(color = posColors.warningContainer, shape = RoundedCornerShape(8.dp)) {
                            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CloudOff, contentDescription = if (isSw) "Hali ya Nje ya Mtandao" else "Offline Mode", tint = posColors.warning)
                                Spacer(Modifier.width(4.dp))
                                Text(if (isSw) "Nje ya Mtandao" else "Offline Local", style = MaterialTheme.typography.labelSmall, color = posColors.warning)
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
                            TextButton(onClick = { viewModel.clearFeedback() }) { Text(if (isSw) "Funga" else "Dismiss") }
                        }
                    }
                }
            }
        }

        SecondaryScrollableTabRow(selectedTabIndex = activeTab, edgePadding = 8.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = activeTab == idx,
                    onClick = {
                        if (activeTab != idx) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activeTab = idx
                    },
                    text = { Text(label) },
                    modifier = Modifier.testTag("paper_tab_$idx")
                )
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
            label = "paper_management_tab",
            modifier = Modifier.fillMaxSize()
        ) { currentTab ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (currentTab) {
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
                    Text(
                        if (isSw) "Ruhusa ya ripoti (PAPER_REPORTS_VIEW) inahitajika." else "Reports permission (PAPER_REPORTS_VIEW) required.",
                        color = posColors.warning
                    )
                }
                5 -> if (canViewAudit) {
                    PaperAuditTrailTab(uiState, viewModel)
                } else {
                    Text(
                        if (isSw) "Ruhusa ya ukaguzi (PAPER_AUDIT_VIEW) inahitajika." else "Audit permission (PAPER_AUDIT_VIEW) required.",
                        color = posColors.warning
                    )
                }
                6 -> PaperSettingsTab(uiState, businessId, actorUid, actorName, canManageSettings, viewModel)
            }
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
            onSave = { prodId, qty, unit, totalCostMinor, supplier, invoice, lotNum, loc, notes, paidOnCredit, stockPurpose ->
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
                    actorName = actorName,
                    stockPurpose = stockPurpose.name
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
            onClassifyPurpose = {
                detailLot = null
                classifyPurposeLot = lot
            },
            onMarkExhausted = {
                detailLot = null
                exhaustConfirmLot = lot
            }
        )
    }

    classifyPurposeLot?.let { lot ->
        PaperClassifyPurposeDialog(
            lot = lot,
            onDismiss = { classifyPurposeLot = null },
            onConfirm = { newPurpose, reason ->
                viewModel.reclassifyLotPurpose(
                    businessId = businessId,
                    branchId = branchId,
                    lotId = lot.id,
                    newPurpose = newPurpose,
                    reason = reason,
                    actorUid = actorUid,
                    actorName = actorName
                ) { classifyPurposeLot = null }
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

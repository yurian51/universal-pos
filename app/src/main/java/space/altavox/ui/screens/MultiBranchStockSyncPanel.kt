package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import space.altavox.ui.omnia.UniversalActionMenuButton
import space.altavox.ui.omnia.toOmniaRef
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.altavox.domain.engines.BranchSkuHealth
import space.altavox.domain.engines.BranchStockSyncEngine
import space.altavox.domain.engines.MultiBranchSkuSyncRow
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Branch
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiBranchStockSyncPanel(
    state: PosUiState,
    currency: String,
    formatQuantity: (Long) -> String,
    onCreateTransferRequest: (
        sourceBranchId: String,
        targetBranchId: String,
        lines: List<StockTransferLine>,
        reason: String,
        notes: String
    ) -> Unit,
    onInstantTransfer: (sourceProduct: Product, targetBranchId: String, qty: Long, reason: String) -> Unit,
    onApproveTransfer: (StockTransferRequest) -> Unit,
    onDispatchTransfer: (StockTransferRequest, Map<String, Long>, String) -> Unit,
    onReceiveTransfer: (StockTransferRequest, Map<String, Long>, String) -> Unit,
    onRejectOrCancelTransfer: (StockTransferRequest, String, String) -> Unit,
    onSyncCatalogToBranches: (Product, List<String>) -> Unit,
    onSyncQueuedNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val sw = state.language == "sw"
    val canManage = state.hasPermission(PosPermission.MANAGE_INVENTORY)
    val activeBranchId = state.activeBranch?.id.orEmpty()

    val matrix = remember(state.branches, state.products, state.stockTransfers, activeBranchId) {
        BranchStockSyncEngine.buildMatrix(
            branches = state.branches,
            products = state.products,
            transfers = state.stockTransfers,
            activeBranchId = activeBranchId
        )
    }

    var subView by remember { mutableIntStateOf(0) } // 0 = Transfers Queue, 1 = Branch Stock Matrix
    var transferFilter by remember { mutableStateOf("ACTIVE") } // ACTIVE, INCOMING, OUTGOING, IN_TRANSIT, COMPLETED
    var matrixFilter by remember { mutableStateOf("ALL") } // ALL, ATTENTION, DRIFT, MISSING
    var matrixSearch by remember { mutableStateOf("") }

    var showCreateDialog by remember { mutableStateOf(false) }
    var prefillSourceBranchId by remember { mutableStateOf("") }
    var prefillTargetBranchId by remember { mutableStateOf("") }
    var prefillProduct by remember { mutableStateOf<Product?>(null) }

    var dispatchTarget by remember { mutableStateOf<StockTransferRequest?>(null) }
    var receiveTarget by remember { mutableStateOf<StockTransferRequest?>(null) }
    var rejectTarget by remember { mutableStateOf<Pair<StockTransferRequest, String>?>(null) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.branches.size < 2) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                border = BorderStroke(1.dp, posColors.border),
                modifier = Modifier.fillMaxWidth().testTag("branch_sync_single_branch_notice")
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (sw) "Ongeza Tawi la Pili Kuwezesha Usawazishaji" else "Add a Second Branch to Sync Remote Stores",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (sw) {
                            "Fungua Mipangilio -> Matawi kuongeza tawi lingine ili uombe, utume, na kupokea stoo kati ya matawi."
                        } else {
                            "Create another branch in Settings -> Branches to request, dispatch, track in-transit stock, and synchronize SKUs across locations."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText
                    )
                }
            }
        }

        // KPI Summary Strip
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BranchSyncKpiChip(
                label = if (sw) "MAOMBI WAZI" else "OPEN REQUESTS",
                value = matrix.pendingApprovalCount.toString(),
                accentColor = posColors.accentBlue,
                modifier = Modifier.testTag("branch_sync_kpi_pending")
            )
            BranchSyncKpiChip(
                label = if (sw) "NJIANI (IN TRANSIT)" else "IN TRANSIT",
                value = "${matrix.inTransitCount} (${formatQuantity(matrix.totalInTransitUnits)})",
                accentColor = posColors.warning,
                modifier = Modifier.testTag("branch_sync_kpi_transit")
            )
            BranchSyncKpiChip(
                label = if (sw) "STOO CHINI/IMEISHA" else "LOW / OUT SKUS",
                value = matrix.skusWithLowOrOutBranch.toString(),
                accentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("branch_sync_kpi_low")
            )
            BranchSyncKpiChip(
                label = if (sw) "TOFAUTI YA BEI/SKU" else "SYNC ALERTS",
                value = (matrix.skusWithPriceOrMetaDrift + matrix.skusMissingInSomeBranches).toString(),
                accentColor = posColors.success,
                modifier = Modifier.testTag("branch_sync_kpi_alerts")
            )
        }

        if (state.pendingOfflineTransferCount > 0) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = posColors.warningContainer,
                border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("branch_sync_offline_banner")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(18.dp))
                        Text(
                            text = if (sw) "${state.pendingOfflineTransferCount} maombi yanasubiri mtandao kusawazishwa"
                            else "${state.pendingOfflineTransferCount} transfer request(s) queued offline for sync",
                            style = MaterialTheme.typography.labelMedium,
                            color = posColors.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (!state.isOfflineMode) {
                        TextButton(
                            onClick = onSyncQueuedNow,
                            modifier = Modifier.testTag("branch_sync_flush_offline_button")
                        ) {
                            Text(if (sw) "Sawazisha" else "Sync Now")
                        }
                    }
                }
            }
        }

        // Sub-view Switcher + Primary CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = subView == 0,
                onClick = { subView = 0 },
                label = {
                    Text(
                        if (sw) "Maombi (${state.stockTransfers.size})" else "Transfers (${state.stockTransfers.size})",
                        maxLines = 1
                    )
                },
                leadingIcon = { Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("branch_sync_subview_transfers")
            )
            FilterChip(
                selected = subView == 1,
                onClick = { subView = 1 },
                label = {
                    Text(
                        if (sw) "Jedwali (${matrix.totalUniqueSkus})" else "Stock Matrix (${matrix.totalUniqueSkus})",
                        maxLines = 1
                    )
                },
                leadingIcon = { Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.testTag("branch_sync_subview_matrix")
            )
            Spacer(Modifier.weight(1f))
            if (canManage && state.branches.size >= 2) {
                FilledTonalButton(
                    onClick = {
                        prefillSourceBranchId = ""
                        prefillTargetBranchId = ""
                        prefillProduct = null
                        showCreateDialog = true
                    },
                    modifier = Modifier.testTag("branch_transfer_create_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (sw) "Omba / Hamisha" else "New Transfer", maxLines = 1)
                }
            }
        }

        if (subView == 0) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ACTIVE" to (if (sw) "Zinazoendelea" else "Active"),
                    "INCOMING" to (if (sw) "Zinazokuja (${matrix.incomingToActiveBranchCount})" else "Incoming (${matrix.incomingToActiveBranchCount})"),
                    "OUTGOING" to (if (sw) "Zinazotoka (${matrix.outgoingFromActiveBranchCount})" else "Outgoing (${matrix.outgoingFromActiveBranchCount})"),
                    "IN_TRANSIT" to (if (sw) "Njiani (${matrix.inTransitCount})" else "In Transit (${matrix.inTransitCount})"),
                    "COMPLETED" to (if (sw) "Zilizokamilika" else "History")
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = transferFilter == key,
                        onClick = { transferFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.testTag("transfer_filter_${key.lowercase()}")
                    )
                }
            }

            val visibleTransfers = remember(state.stockTransfers, transferFilter, activeBranchId) {
                state.stockTransfers.filter { tr ->
                    when (transferFilter) {
                        "INCOMING" -> tr.targetBranchId == activeBranchId && tr.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES
                        "OUTGOING" -> tr.sourceBranchId == activeBranchId && tr.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES
                        "IN_TRANSIT" -> tr.status == StockTransferStatus.IN_TRANSIT
                        "COMPLETED" -> tr.status in StockTransferStatus.TERMINAL_STATUSES
                        else -> tr.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (visibleTransfers.isEmpty()) {
                    item(key = "transfers_empty_state") {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, posColors.border),
                            modifier = Modifier.fillMaxWidth().testTag("branch_transfers_empty_state")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.LocalShipping, contentDescription = null, tint = posColors.accentBlue, modifier = Modifier.size(30.dp))
                                Text(
                                    text = if (sw) "Hakuna maombi ya uhamisho katika kichujio hiki" else "No transfer requests in this view",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (sw) {
                                        "Unda ombi la kuhamisha stoo kutoka tawi lenye ziada kwenda tawi lenye uhaba."
                                    } else {
                                        "Create a transfer request to pull stock from another branch, dispatch shipments in transit, and verify receipts at destination."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = posColors.mutedText
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = visibleTransfers,
                        key = { it.id },
                        contentType = { "stock_transfer_card" }
                    ) { transfer ->
                        StockTransferCard(
                            transfer = transfer,
                            activeBranchId = activeBranchId,
                            canManage = canManage,
                            sw = sw,
                            formatQuantity = formatQuantity,
                            onApprove = { onApproveTransfer(transfer) },
                            onDispatch = { dispatchTarget = transfer },
                            onReceive = { receiveTarget = transfer },
                            onRejectOrCancel = { targetStatus -> rejectTarget = transfer to targetStatus }
                        )
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = matrixSearch,
                onValueChange = { matrixSearch = it },
                label = { Text(if (sw) "Tafuta SKU au jina la bidhaa" else "Search SKU or product across branches") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("branch_matrix_search")
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to (if (sw) "Zote (${matrix.totalUniqueSkus})" else "All SKUs (${matrix.totalUniqueSkus})"),
                    "ATTENTION" to (if (sw) "Uhaba (${matrix.skusWithLowOrOutBranch})" else "Low/Out (${matrix.skusWithLowOrOutBranch})"),
                    "DRIFT" to (if (sw) "Bei tofauti (${matrix.skusWithPriceOrMetaDrift})" else "Price Drift (${matrix.skusWithPriceOrMetaDrift})"),
                    "MISSING" to (if (sw) "Hazipo matawini (${matrix.skusMissingInSomeBranches})" else "Unlisted (${matrix.skusMissingInSomeBranches})")
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = matrixFilter == key,
                        onClick = { matrixFilter = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.testTag("matrix_filter_${key.lowercase()}")
                    )
                }
            }

            val filteredRows = remember(matrix.skuRows, matrixSearch, matrixFilter) {
                val query = matrixSearch.trim()
                matrix.skuRows.filter { row ->
                    val matchesQuery = query.isEmpty() ||
                        row.productName.contains(query, ignoreCase = true) ||
                        row.displaySku.contains(query, ignoreCase = true) ||
                        row.category.contains(query, ignoreCase = true)
                    val matchesFilter = when (matrixFilter) {
                        "ATTENTION" -> row.branchCells.values.any {
                            it.healthStatus == BranchSkuHealth.OUT || it.healthStatus == BranchSkuHealth.LOW
                        }
                        "DRIFT" -> row.hasMetadataDrift
                        "MISSING" -> row.missingBranchIds.isNotEmpty()
                        else -> true
                    }
                    matchesQuery && matchesFilter
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredRows.isEmpty()) {
                    item(key = "matrix_empty") {
                        Text(
                            text = if (sw) "Hakuna bidhaa zilizopatikana." else "No matching SKUs across branches.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = posColors.mutedText,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(
                        items = filteredRows,
                        key = { it.skuKey },
                        contentType = { "branch_matrix_row" }
                    ) { row ->
                        MultiBranchSkuMatrixCard(
                            row = row,
                            branches = matrix.branches,
                            currency = currency,
                            sw = sw,
                            canManage = canManage,
                            formatQuantity = formatQuantity,
                            onRequestRebalance = { donorBranchId, recipientBranchId, donorProduct ->
                                prefillSourceBranchId = donorBranchId
                                prefillTargetBranchId = recipientBranchId
                                prefillProduct = donorProduct
                                showCreateDialog = true
                            },
                            onSyncCatalog = {
                                val targetIds = matrix.branches
                                    .map { it.id }
                                    .filter { it != row.canonicalSourceProduct.branchId }
                                onSyncCatalogToBranches(row.canonicalSourceProduct, targetIds)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateBranchTransferDialog(
            branches = state.branches,
            products = state.products.filter { !it.isService && it.isActive },
            activeBranchId = activeBranchId,
            initialSourceBranchId = prefillSourceBranchId,
            initialTargetBranchId = prefillTargetBranchId,
            initialProduct = prefillProduct,
            sw = sw,
            formatQuantity = formatQuantity,
            onDismiss = { showCreateDialog = false },
            onSubmitRequest = { srcId, dstId, lines, reason, notes ->
                onCreateTransferRequest(srcId, dstId, lines, reason, notes)
                showCreateDialog = false
            },
            onInstantTransfer = { srcProduct, dstId, qty, reason ->
                onInstantTransfer(srcProduct, dstId, qty, reason)
                showCreateDialog = false
            }
        )
    }

    dispatchTarget?.let { tr ->
        DispatchTransferDialog(
            transfer = tr,
            products = state.products,
            sw = sw,
            formatQuantity = formatQuantity,
            onDismiss = { dispatchTarget = null },
            onConfirmDispatch = { qtyMap, notes ->
                onDispatchTransfer(tr, qtyMap, notes)
                dispatchTarget = null
            }
        )
    }

    receiveTarget?.let { tr ->
        ReceiveTransferDialog(
            transfer = tr,
            sw = sw,
            formatQuantity = formatQuantity,
            onDismiss = { receiveTarget = null },
            onConfirmReceive = { qtyMap, discrepancy ->
                onReceiveTransfer(tr, qtyMap, discrepancy)
                receiveTarget = null
            }
        )
    }

    rejectTarget?.let { (tr, targetStatus) ->
        RejectOrCancelTransferDialog(
            transfer = tr,
            targetStatus = targetStatus,
            sw = sw,
            onDismiss = { rejectTarget = null },
            onConfirm = { note ->
                onRejectOrCancelTransfer(tr, targetStatus, note)
                rejectTarget = null
            }
        )
    }
}

@Composable
private fun BranchSyncKpiChip(
    label: String,
    value: String,
    accentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, posColors.border),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockTransferCard(
    transfer: StockTransferRequest,
    activeBranchId: String,
    canManage: Boolean,
    sw: Boolean,
    formatQuantity: (Long) -> String,
    onApprove: () -> Unit,
    onDispatch: () -> Unit,
    onReceive: () -> Unit,
    onRejectOrCancel: (String) -> Unit
) {
    val posColors = LocalPosColors.current
    val (fg, bg) = when (transfer.status) {
        StockTransferStatus.REQUESTED -> posColors.accentBlue to posColors.accentBlue.copy(alpha = 0.12f)
        StockTransferStatus.APPROVED -> posColors.accentBlue to posColors.accentBlue.copy(alpha = 0.16f)
        StockTransferStatus.IN_TRANSIT -> posColors.warning to posColors.warningContainer
        StockTransferStatus.RECEIVED -> posColors.success to posColors.successContainer
        else -> posColors.danger to posColors.dangerContainer
    }
    val directionTag = when {
        transfer.targetBranchId == activeBranchId -> if (sw) "INAKUJA HAPA" else "INCOMING HERE"
        transfer.sourceBranchId == activeBranchId -> if (sw) "INATOKA HAPA" else "OUTGOING FROM HERE"
        else -> ""
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border),
        modifier = Modifier.fillMaxWidth().testTag("transfer_card_${transfer.id}")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            transfer.transferNumber,
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold
                        )
                        if (directionTag.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    directionTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        "${transfer.sourceBranchName} -> ${transfer.targetBranchName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                PosStatusBadge(
                    label = transfer.status.replace('_', ' '),
                    foreground = fg,
                    container = bg
                )
                UniversalActionMenuButton(record = transfer.toOmniaRef())
            }

            if (transfer.reason.isNotBlank()) {
                Text(transfer.reason, style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    transfer.items.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(line.productName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(line.sku, style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            Text(
                                text = buildString {
                                    append("Req ${formatQuantity(line.requestedQty)}")
                                    if (line.dispatchedQty > 0L) append(" • Ship ${formatQuantity(line.dispatchedQty)}")
                                    if (line.receivedQty > 0L) append(" • Rec ${formatQuantity(line.receivedQty)}")
                                    append(" ${line.unit}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }
                    }
                }
            }

            val auditLines = buildList {
                if (transfer.requestedByName.isNotBlank()) add("Requested by ${transfer.requestedByName}")
                if (transfer.approvedByName.isNotBlank()) add("Approved by ${transfer.approvedByName}")
                if (transfer.dispatchedByName.isNotBlank()) add("Dispatched by ${transfer.dispatchedByName}")
                if (transfer.receivedByName.isNotBlank()) add("Received by ${transfer.receivedByName}")
                if (transfer.cancelledOrRejectedByName.isNotBlank()) add("Closed by ${transfer.cancelledOrRejectedByName}")
            }
            if (auditLines.isNotEmpty()) {
                Text(
                    auditLines.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
            }
            if (transfer.discrepancyNote.isNotBlank()) {
                Text(
                    text = "Note: ${transfer.discrepancyNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (transfer.status == StockTransferStatus.RECEIVED) posColors.warning else posColors.danger
                )
            }

            if (canManage && transfer.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (transfer.status == StockTransferStatus.REQUESTED) {
                        OutlinedButton(
                            onClick = onApprove,
                            modifier = Modifier.testTag("transfer_approve_${transfer.id}")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (sw) "Idhinisha" else "Approve")
                        }
                    }
                    if (transfer.status == StockTransferStatus.REQUESTED || transfer.status == StockTransferStatus.APPROVED) {
                        Button(
                            onClick = onDispatch,
                            modifier = Modifier.testTag("transfer_dispatch_${transfer.id}")
                        ) {
                            Icon(Icons.Filled.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (sw) "Tuma Stoo" else "Dispatch Stock")
                        }
                        TextButton(
                            onClick = { onRejectOrCancel(StockTransferStatus.REJECTED) },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("transfer_reject_${transfer.id}")
                        ) {
                            Text(if (sw) "Kataa" else "Reject")
                        }
                    }
                    if (transfer.status == StockTransferStatus.IN_TRANSIT) {
                        Button(
                            onClick = onReceive,
                            modifier = Modifier.testTag("transfer_receive_${transfer.id}")
                        ) {
                            Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (sw) "Thibitisha Kupokea" else "Confirm Receipt")
                        }
                        OutlinedButton(
                            onClick = { onRejectOrCancel(StockTransferStatus.CANCELLED) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.testTag("transfer_cancel_return_${transfer.id}")
                        ) {
                            Text(if (sw) "Rudisha Stoo" else "Return / Cancel")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiBranchSkuMatrixCard(
    row: MultiBranchSkuSyncRow,
    branches: List<Branch>,
    currency: String,
    sw: Boolean,
    canManage: Boolean,
    formatQuantity: (Long) -> String,
    onRequestRebalance: (donorBranchId: String, recipientBranchId: String, donorProduct: Product) -> Unit,
    onSyncCatalog: () -> Unit
) {
    val posColors = LocalPosColors.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border),
        modifier = Modifier.fillMaxWidth().testTag("branch_matrix_card_${row.skuKey}")
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(row.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${row.displaySku} • ${row.category} • ${MoneyFormatter.format(row.sellingPriceMinor, currency)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${formatQuantity(row.totalOnHandAllBranches)} ${row.unit}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    )
                    if (row.totalInTransitAllBranches > 0L) {
                        Text(
                            "+${formatQuantity(row.totalInTransitAllBranches)} in transit",
                            style = MaterialTheme.typography.labelSmall,
                            color = posColors.warning
                        )
                    }
                }
            }

            if (row.hasMetadataDrift || row.missingBranchIds.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (row.hasMetadataDrift) {
                        PosStatusBadge(
                            label = if (sw) "BEI/TAARIFA TOFAUTI" else "PRICE / META DRIFT",
                            foreground = posColors.warning,
                            container = posColors.warningContainer
                        )
                    }
                    if (row.missingBranchIds.isNotEmpty()) {
                        PosStatusBadge(
                            label = if (sw) "HAIJASAJILIWA MATAWI ${row.missingBranchIds.size}" else "UNLISTED IN ${row.missingBranchIds.size} BRANCH(ES)",
                            foreground = posColors.accentBlue,
                            container = posColors.accentBlue.copy(alpha = 0.12f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                branches.forEach { branch ->
                    val cell = row.branchCells[branch.id]
                    val health = cell?.healthStatus ?: BranchSkuHealth.UNLISTED
                    val (fg, bg) = when (health) {
                        BranchSkuHealth.HEALTHY -> posColors.success to posColors.successContainer
                        BranchSkuHealth.LOW -> posColors.warning to posColors.warningContainer
                        BranchSkuHealth.OUT -> MaterialTheme.colorScheme.error to posColors.dangerContainer
                        BranchSkuHealth.IN_TRANSIT -> posColors.accentBlue to posColors.accentBlue.copy(alpha = 0.12f)
                        BranchSkuHealth.UNLISTED -> posColors.mutedText to MaterialTheme.colorScheme.surfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = bg.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
                    ) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                branch.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (cell?.product == null) {
                                    if (sw) "Haijasajiliwa" else "Unlisted"
                                } else {
                                    "${formatQuantity(cell.onHandQty)} ${row.unit}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                color = fg
                            )
                            if ((cell?.inTransitIncomingQty ?: 0L) > 0L) {
                                Text(
                                    "+${formatQuantity(cell!!.inTransitIncomingQty)} arriving",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.accentBlue
                                )
                            }
                            if ((cell?.inTransitOutgoingQty ?: 0L) > 0L) {
                                Text(
                                    "-${formatQuantity(cell!!.inTransitOutgoingQty)} outgoing",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.warning
                                )
                            }
                        }
                    }
                }
            }

            if (canManage && (
                    (row.suggestedDonorBranchId != null && row.suggestedRecipientBranchId != null) ||
                        row.hasMetadataDrift ||
                        row.missingBranchIds.isNotEmpty()
                    )
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val donorId = row.suggestedDonorBranchId
                    val recipientId = row.suggestedRecipientBranchId
                    val donorProduct = donorId?.let { row.branchCells[it]?.product }
                    if (donorId != null && recipientId != null && donorProduct != null) {
                        FilledTonalButton(
                            onClick = { onRequestRebalance(donorId, recipientId, donorProduct) },
                            modifier = Modifier.testTag("matrix_rebalance_${row.skuKey}")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (sw) "Omba Kuhamisha" else "Transfer Rebalance")
                        }
                    }
                    if ((row.hasMetadataDrift || row.missingBranchIds.isNotEmpty()) && branches.size >= 2) {
                        OutlinedButton(
                            onClick = onSyncCatalog,
                            modifier = Modifier.testTag("sync_sku_branches_${row.skuKey}")
                        ) {
                            Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (sw) "Sawazisha Bei/SKU Matawini" else "Sync SKU & Price to Branches")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateBranchTransferDialog(
    branches: List<Branch>,
    products: List<Product>,
    activeBranchId: String,
    initialSourceBranchId: String,
    initialTargetBranchId: String,
    initialProduct: Product?,
    sw: Boolean,
    formatQuantity: (Long) -> String,
    onDismiss: () -> Unit,
    onSubmitRequest: (
        sourceBranchId: String,
        targetBranchId: String,
        lines: List<StockTransferLine>,
        reason: String,
        notes: String
    ) -> Unit,
    onInstantTransfer: (sourceProduct: Product, targetBranchId: String, qty: Long, reason: String) -> Unit
) {
    val defaultTarget = initialTargetBranchId.ifBlank {
        activeBranchId.takeIf { id -> branches.any { it.id == id } } ?: branches.lastOrNull()?.id.orEmpty()
    }
    val defaultSource = initialSourceBranchId.ifBlank {
        branches.firstOrNull { it.id != defaultTarget }?.id.orEmpty()
    }

    var sourceBranchId by remember { mutableStateOf(defaultSource) }
    var targetBranchId by remember { mutableStateOf(defaultTarget) }
    var useTrackedWorkflow by remember { mutableStateOf(true) }
    var skuSearch by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("Branch stock replenishment") }
    var notes by remember { mutableStateOf("") }

    val selectedQuantities = remember(sourceBranchId) {
        mutableStateMapOf<String, Long>().apply {
            if (initialProduct != null && initialProduct.branchId == sourceBranchId) {
                put(initialProduct.id, 1L)
            }
        }
    }

    val sourceProducts = remember(products, sourceBranchId, skuSearch) {
        val q = skuSearch.trim()
        products.filter { prod ->
            (prod.branchId == sourceBranchId || (sourceBranchId == branches.firstOrNull { it.isMain }?.id && prod.branchId.isBlank())) &&
                prod.stockQty > 0L &&
                (q.isEmpty() || prod.name.contains(q, true) || prod.sku.contains(q, true))
        }.sortedBy { it.name }
    }

    val targetStockBySku = remember(products, targetBranchId) {
        products.filter { it.branchId == targetBranchId }.associate { it.sku.trim().uppercase() to it.stockQty }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (sw) "Ombi la Uhamisho wa Matawi" else "Multi-Branch Stock Transfer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                Text(if (sw) "Kutoka Tawi (Source)" else "From Branch (Source)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    branches.forEach { br ->
                        FilterChip(
                            selected = sourceBranchId == br.id,
                            onClick = {
                                sourceBranchId = br.id
                                if (targetBranchId == br.id) {
                                    targetBranchId = branches.firstOrNull { it.id != br.id }?.id.orEmpty()
                                }
                            },
                            label = { Text(br.name, maxLines = 1) },
                            modifier = Modifier.testTag("create_transfer_source_${br.id}")
                        )
                    }
                }

                Text(if (sw) "Kwenda Tawi (Destination)" else "To Branch (Destination)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    branches.filter { it.id != sourceBranchId }.forEach { br ->
                        FilterChip(
                            selected = targetBranchId == br.id,
                            onClick = { targetBranchId = br.id },
                            label = { Text(br.name, maxLines = 1) },
                            modifier = Modifier.testTag("create_transfer_target_${br.id}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = useTrackedWorkflow,
                        onClick = { useTrackedWorkflow = true },
                        label = { Text(if (sw) "Ombi + Ufuatiliaji" else "Tracked Request") },
                        modifier = Modifier.testTag("transfer_mode_tracked")
                    )
                    FilterChip(
                        selected = !useTrackedWorkflow,
                        onClick = { useTrackedWorkflow = false },
                        label = { Text(if (sw) "Hamisha Papo Hapo" else "Instant 1-Step") },
                        modifier = Modifier.testTag("transfer_mode_instant")
                    )
                }

                OutlinedTextField(
                    value = skuSearch,
                    onValueChange = { skuSearch = it },
                    label = { Text(if (sw) "Chagua bidhaa kutoka tawi chanzo" else "Filter products in source branch") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_transfer_sku_search")
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (sourceProducts.isEmpty()) {
                            Text(
                                text = if (sw) "Hakuna bidhaa zenye stoo kwenye tawi hili." else "No products with available stock in the source branch.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            sourceProducts.take(25).forEach { prod ->
                                val qty = selectedQuantities[prod.id] ?: 0L
                                val destQty = targetStockBySku[prod.sku.trim().uppercase()]
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(prod.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "Src: ${formatQuantity(prod.stockQty)} • Dst: ${destQty?.let(formatQuantity) ?: "Unlisted"}",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                val next = (qty - 1L).coerceAtLeast(0L)
                                                if (next == 0L) selectedQuantities.remove(prod.id) else selectedQuantities[prod.id] = next
                                            },
                                            enabled = qty > 0L
                                        ) { Icon(Icons.Filled.Close, contentDescription = "Decrease ${prod.name}", modifier = Modifier.size(16.dp)) }
                                        Text(
                                            qty.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = {
                                                val next = (qty + 1L).coerceAtMost(prod.stockQty)
                                                selectedQuantities[prod.id] = next
                                            },
                                            enabled = qty < prod.stockQty,
                                            modifier = Modifier.testTag("create_transfer_add_${prod.sku}")
                                        ) { Icon(Icons.Filled.Add, contentDescription = "Increase ${prod.name}", modifier = Modifier.size(16.dp)) }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(if (sw) "Sababu" else "Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("create_transfer_reason_input")
                )
                if (useTrackedWorkflow) {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(if (sw) "Maelezo ya ziada (hiari)" else "Dispatch / delivery notes (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("create_transfer_notes_input")
                    )
                }
                }
                val selectedLines = selectedQuantities.entries
                    .filter { it.value > 0L }
                    .mapNotNull { (prodId, qty) ->
                        val prod = products.firstOrNull { it.id == prodId } ?: return@mapNotNull null
                        StockTransferLine(
                            sourceProductId = prod.id,
                            sku = prod.sku,
                            productName = prod.name,
                            unit = prod.unit,
                            requestedQty = qty,
                            unitCostMinor = prod.purchasePriceMinor
                        )
                    }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(onClick = onDismiss) { Text(if (sw) "Ghairi" else "Cancel") }
                    Button(
                        enabled = sourceBranchId.isNotBlank() &&
                            targetBranchId.isNotBlank() &&
                            sourceBranchId != targetBranchId &&
                            selectedLines.isNotEmpty() &&
                            (useTrackedWorkflow || selectedLines.size == 1),
                        onClick = {
                            if (useTrackedWorkflow) {
                                onSubmitRequest(sourceBranchId, targetBranchId, selectedLines, reason, notes)
                            } else {
                                val firstLine = selectedLines.first()
                                val srcProd = products.first { it.id == firstLine.sourceProductId }
                                onInstantTransfer(srcProd, targetBranchId, firstLine.requestedQty, reason)
                            }
                        },
                        modifier = Modifier.testTag("create_transfer_submit_button")
                    ) {
                        Text(
                            if (useTrackedWorkflow) {
                                if (sw) "Wasilisha Ombi" else "Submit Request"
                            } else {
                                if (sw) "Hamisha Sasa" else "Transfer Now"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DispatchTransferDialog(
    transfer: StockTransferRequest,
    products: List<Product>,
    sw: Boolean,
    formatQuantity: (Long) -> String,
    onDismiss: () -> Unit,
    onConfirmDispatch: (Map<String, Long>, String) -> Unit
) {
    val qtyInputs = remember(transfer.id) {
        mutableStateMapOf<String, String>().apply {
            transfer.items.forEach { put(it.sourceProductId, it.requestedQty.toString()) }
        }
    }
    var notes by remember { mutableStateOf(transfer.notes) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (sw) "Tuma ${transfer.transferNumber}" else "Dispatch ${transfer.transferNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "${transfer.sourceBranchName} -> ${transfer.targetBranchName}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    transfer.items.forEach { line ->
                        val srcAvailable = products.firstOrNull { it.id == line.sourceProductId }?.stockQty
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(line.productName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Req: ${formatQuantity(line.requestedQty)}" +
                                    (srcAvailable?.let { " • Avail: ${formatQuantity(it)}" } ?: ""),
                                style = MaterialTheme.typography.labelSmall
                            )
                            OutlinedTextField(
                                value = qtyInputs[line.sourceProductId].orEmpty(),
                                onValueChange = { raw -> qtyInputs[line.sourceProductId] = raw.filter { it.isDigit() } },
                                label = { Text(if (sw) "Idadi" else "Ship Qty") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("dispatch_qty_${line.sku}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(if (sw) "Maelezo ya usafirishaji" else "Courier / dispatch note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val parsed = transfer.items.associate { it.sourceProductId to (qtyInputs[it.sourceProductId]?.toLongOrNull() ?: 0L) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(onClick = onDismiss) { Text(if (sw) "Ghairi" else "Cancel") }
                    Button(
                        enabled = parsed.values.any { it > 0L },
                        onClick = { onConfirmDispatch(parsed, notes) },
                        modifier = Modifier.testTag("confirm_dispatch_button")
                    ) {
                        Text(if (sw) "Tuma (In Transit)" else "Confirm Dispatch")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiveTransferDialog(
    transfer: StockTransferRequest,
    sw: Boolean,
    formatQuantity: (Long) -> String,
    onDismiss: () -> Unit,
    onConfirmReceive: (Map<String, Long>, String) -> Unit
) {
    val qtyInputs = remember(transfer.id) {
        mutableStateMapOf<String, String>().apply {
            transfer.items.forEach { put(it.sourceProductId, it.dispatchedQty.toString()) }
        }
    }
    var discrepancyNote by remember { mutableStateOf("") }

    val parsed = transfer.items.associate { it.sourceProductId to (qtyInputs[it.sourceProductId]?.toLongOrNull() ?: 0L) }
    val hasShortage = transfer.items.any { (parsed[it.sourceProductId] ?: 0L) < it.dispatchedQty }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (sw) "Pokea ${transfer.transferNumber}" else "Receive ${transfer.transferNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (sw) "Thibitisha idadi iliyofika ${transfer.targetBranchName}"
                        else "Confirm quantities arriving at ${transfer.targetBranchName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    transfer.items.forEach { line ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(line.productName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("Shipped: ${formatQuantity(line.dispatchedQty)} ${line.unit}", style = MaterialTheme.typography.labelSmall)
                            OutlinedTextField(
                                value = qtyInputs[line.sourceProductId].orEmpty(),
                                onValueChange = { raw -> qtyInputs[line.sourceProductId] = raw.filter { it.isDigit() } },
                                label = { Text(if (sw) "Zilizofika" else "Rec Qty") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("receive_qty_${line.sku}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = discrepancyNote,
                        onValueChange = { discrepancyNote = it },
                        label = {
                            Text(
                                if (hasShortage) (if (sw) "Sababu ya upungufu*" else "Shortage / discrepancy reason*")
                                else (if (sw) "Maelezo ya mapokezi (hiari)" else "Receiving note (optional)")
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("receive_discrepancy_input")
                    )
                }
                val validBounds = transfer.items.all { line ->
                    val rec = parsed[line.sourceProductId] ?: 0L
                    rec in 0L..line.dispatchedQty
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    TextButton(onClick = onDismiss) { Text(if (sw) "Ghairi" else "Cancel") }
                    Button(
                        enabled = validBounds && (!hasShortage || discrepancyNote.trim().length >= 3),
                        onClick = { onConfirmReceive(parsed, discrepancyNote) },
                        modifier = Modifier.testTag("confirm_receive_button")
                    ) {
                        Text(if (sw) "Kamilisha Mapokezi" else "Post to Stock")
                    }
                }
            }
        }
    }
}

@Composable
private fun RejectOrCancelTransferDialog(
    transfer: StockTransferRequest,
    targetStatus: String,
    sw: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var note by remember { mutableStateOf("") }
    val returningTransit = transfer.status == StockTransferStatus.IN_TRANSIT

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (returningTransit) {
                    if (sw) "Rudisha Stoo ya ${transfer.transferNumber}?" else "Cancel & Return Stock?"
                } else {
                    if (sw) "Kataa ${transfer.transferNumber}?" else "Reject Transfer Request?"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (returningTransit) {
                    Text(
                        text = if (sw) {
                            "Vitengo ${transfer.totalDispatchedQty} vilivyokuwa njiani vitarudishwa kwenye stoo ya ${transfer.sourceBranchName}."
                        } else {
                            "${transfer.totalDispatchedQty} in-transit unit(s) will be atomically restored to ${transfer.sourceBranchName}."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(if (sw) "Sababu*" else "Reason*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reject_transfer_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = note.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                onClick = { onConfirm(note) },
                modifier = Modifier.testTag("confirm_reject_transfer_button")
            ) {
                Text(if (sw) "Thibitisha" else "Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(if (sw) "Funga" else "Back") }
        }
    )
}

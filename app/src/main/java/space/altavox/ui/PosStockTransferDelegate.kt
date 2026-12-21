package space.altavox.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import space.altavox.data.local.CachedStockTransferEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.remote.PosRepository
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus

/**
 * Handles warehouse/branch stock transfers, branch catalog syncing, and offline transfer merging
 * extracted from [PosViewModel].
 */
internal class PosStockTransferDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    private val uiStateFlow: StateFlow<PosUiState>,
    private val userDisplayName: String,
    private val notifyFn: (String) -> Unit
) {

    fun transferWarehouseStock(sourceProduct: Product, targetWarehouseId: String, qty: Long, reason: String) {
        val state = uiStateFlow.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.transferWarehouseStockAtomic(
                business,
                sourceProduct,
                targetWarehouseId,
                qty,
                reason,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("Stock transferred between warehouses") }
                .onFailure { notifyFn(it.message ?: "Warehouse transfer failed") }
        }
    }

    fun transferStock(sourceProduct: Product, targetBranchId: String, qty: Long, reason: String) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.transferStockAtomic(
                biz,
                sourceProduct,
                targetBranchId,
                qty,
                reason,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("Stock transferred") }
                .onFailure { notifyFn(it.message ?: "Transfer failed") }
        }
    }

    fun createStockTransferRequest(
        sourceBranchId: String,
        targetBranchId: String,
        lines: List<StockTransferLine>,
        reason: String,
        notes: String = "",
        onComplete: (Boolean) -> Unit = {}
    ) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            onComplete(false)
            return
        }
        val sourceBranch = state.branches.firstOrNull { it.id == sourceBranchId }
        val targetBranch = state.branches.firstOrNull { it.id == targetBranchId }
        if (sourceBranch == null || targetBranch == null) {
            notifyFn("Select valid source and destination branches")
            onComplete(false)
            return
        }
        scope.launch {
            repository.createStockTransferRequest(
                business = biz,
                sourceBranch = sourceBranch,
                targetBranch = targetBranch,
                lines = lines,
                reason = reason,
                notes = notes,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name,
                isOfflineMode = state.isOfflineMode,
                existingTransferCount = state.stockTransfers.size
            ).onSuccess {
                notifyFn(
                    if (state.isOfflineMode) "Transfer request queued offline for branch sync"
                    else "Transfer request submitted to ${sourceBranch.name}"
                )
                onComplete(true)
            }.onFailure {
                notifyFn(it.message ?: "Failed to create transfer request")
                onComplete(false)
            }
        }
    }

    fun approveStockTransferRequest(transfer: StockTransferRequest, notes: String = transfer.notes) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.approveStockTransferRequest(
                business = biz,
                transfer = transfer,
                notes = notes,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("Transfer ${transfer.transferNumber} approved") }
                .onFailure { notifyFn(it.message ?: "Approval failed") }
        }
    }

    fun dispatchStockTransfer(
        transfer: StockTransferRequest,
        dispatchedByProductId: Map<String, Long> = emptyMap(),
        notes: String = transfer.notes
    ) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.dispatchStockTransferAtomic(
                business = biz,
                transfer = transfer,
                dispatchedQuantitiesBySourceProductId = dispatchedByProductId,
                notes = notes,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("${transfer.transferNumber} dispatched — stock now in transit") }
                .onFailure { notifyFn(it.message ?: "Dispatch failed") }
        }
    }

    fun receiveStockTransfer(
        transfer: StockTransferRequest,
        receivedByProductId: Map<String, Long> = emptyMap(),
        discrepancyNote: String = ""
    ) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.receiveStockTransferAtomic(
                business = biz,
                transfer = transfer,
                receivedQuantitiesBySourceProductId = receivedByProductId,
                discrepancyNote = discrepancyNote,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notifyFn("${transfer.transferNumber} received at ${transfer.targetBranchName}") }
                .onFailure { notifyFn(it.message ?: "Receiving transfer failed") }
        }
    }

    fun rejectOrCancelStockTransfer(
        transfer: StockTransferRequest,
        targetStatus: String,
        reasonNote: String
    ) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.rejectOrCancelStockTransferAtomic(
                business = biz,
                transfer = transfer,
                targetStatus = targetStatus,
                reasonNote = reasonNote,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess {
                val returnedMsg = if (transfer.status == StockTransferStatus.IN_TRANSIT) " and source stock restored" else ""
                notifyFn("${transfer.transferNumber} marked $targetStatus$returnedMsg")
            }.onFailure { notifyFn(it.message ?: "Action failed") }
        }
    }

    fun syncProductCatalogToBranches(
        sourceProduct: Product,
        targetBranchIds: List<String>
    ) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notifyFn("Permission denied")
            return
        }
        scope.launch {
            repository.syncProductCatalogToBranches(
                business = biz,
                sourceProduct = sourceProduct,
                targetBranchIds = targetBranchIds,
                existingProducts = state.products,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { count ->
                notifyFn("Synced ${sourceProduct.sku} across $count remote branch(es)")
            }.onFailure {
                notifyFn(it.message ?: "Branch catalog sync failed")
            }
        }
    }

    companion object {
        internal fun mergeTransfers(
            remote: List<StockTransferRequest>?,
            cached: List<CachedStockTransferEntity>,
            isOfflineMode: Boolean
        ): List<StockTransferRequest> {
            val queuedLocal = cached
                .filter { it.syncStatus in listOf(OfflineSyncStates.QUEUED, OfflineSyncStates.FAILED, OfflineSyncStates.FAILED_RETRYABLE) }
                .map { cachedEntityToTransfer(it) }
            val base = when {
                remote != null && (!isOfflineMode || remote.isNotEmpty()) -> remote
                remote != null && remote.isNotEmpty() -> remote
                else -> cached.filter { it.syncStatus == OfflineSyncStates.SYNCHRONIZED }.map { cachedEntityToTransfer(it) }
            }
            val remoteIds = base.mapTo(HashSet()) { it.id }
            val merged = queuedLocal.filter { it.id !in remoteIds } + base
            return merged.sortedByDescending {
                it.requestedEpochMs.takeIf { ts -> ts > 0L } ?: (it.createdAt?.seconds?.times(1000L) ?: 0L)
            }
        }

        internal fun cachedEntityToTransfer(entity: CachedStockTransferEntity): StockTransferRequest {
            val parsedItems = runCatching {
                val arr = JSONArray(entity.itemsJson)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        add(
                            StockTransferLine(
                                sourceProductId = obj.optString("sourceProductId"),
                                targetProductId = obj.optString("targetProductId"),
                                sku = obj.optString("sku"),
                                productName = obj.optString("productName"),
                                unit = obj.optString("unit", "Pcs"),
                                requestedQty = obj.optLong("requestedQty", 0L),
                                dispatchedQty = obj.optLong("dispatchedQty", 0L),
                                receivedQty = obj.optLong("receivedQty", 0L),
                                unitCostMinor = obj.optLong("unitCostMinor", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
            return StockTransferRequest(
                id = entity.id,
                businessId = entity.businessId,
                ownerId = entity.ownerId,
                transferNumber = entity.transferNumber,
                sourceBranchId = entity.sourceBranchId,
                sourceBranchName = entity.sourceBranchName,
                sourceWarehouseId = entity.sourceWarehouseId,
                targetBranchId = entity.targetBranchId,
                targetBranchName = entity.targetBranchName,
                targetWarehouseId = entity.targetWarehouseId,
                status = entity.status,
                items = parsedItems,
                totalRequestedQty = entity.totalRequestedQty,
                totalDispatchedQty = entity.totalDispatchedQty,
                totalReceivedQty = entity.totalReceivedQty,
                reason = entity.reason,
                notes = entity.notes,
                discrepancyNote = entity.discrepancyNote,
                requestedByUid = entity.requestedByUid,
                requestedByName = entity.requestedByName,
                approvedByUid = entity.approvedByUid,
                approvedByName = entity.approvedByName,
                dispatchedByUid = entity.dispatchedByUid,
                dispatchedByName = entity.dispatchedByName,
                receivedByUid = entity.receivedByUid,
                receivedByName = entity.receivedByName,
                cancelledOrRejectedByUid = entity.cancelledOrRejectedByUid,
                cancelledOrRejectedByName = entity.cancelledOrRejectedByName,
                requestedEpochMs = entity.requestedEpochMs,
                dispatchedEpochMs = entity.dispatchedEpochMs,
                receivedEpochMs = entity.receivedEpochMs
            )
        }
    }
}

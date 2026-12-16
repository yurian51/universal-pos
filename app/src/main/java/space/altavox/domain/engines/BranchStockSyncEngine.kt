package space.altavox.domain.engines

import com.google.firebase.firestore.FieldValue
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Product
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import java.util.Calendar
import java.util.Locale

enum class BranchSkuHealth {
    HEALTHY,
    LOW,
    OUT,
    IN_TRANSIT,
    UNLISTED
}

data class BranchSkuCell(
    val branchId: String,
    val branchName: String,
    val product: Product? = null,
    val onHandQty: Long = 0L,
    val inTransitIncomingQty: Long = 0L,
    val inTransitOutgoingQty: Long = 0L,
    val pendingRequestedIncomingQty: Long = 0L,
    val minStockLevel: Long = 0L,
    val healthStatus: BranchSkuHealth = BranchSkuHealth.UNLISTED
)

data class MultiBranchSkuSyncRow(
    val skuKey: String,
    val displaySku: String,
    val productName: String,
    val category: String,
    val unit: String,
    val sellingPriceMinor: Long,
    val wholesalePriceMinor: Long,
    val purchasePriceMinor: Long,
    val canonicalSourceProduct: Product,
    val branchCells: Map<String, BranchSkuCell>,
    val hasMetadataDrift: Boolean,
    val missingBranchIds: List<String>,
    val totalOnHandAllBranches: Long,
    val totalInTransitAllBranches: Long,
    val suggestedDonorBranchId: String?,
    val suggestedRecipientBranchId: String?
)

data class MultiBranchStockMatrix(
    val branches: List<Branch> = emptyList(),
    val skuRows: List<MultiBranchSkuSyncRow> = emptyList(),
    val totalUniqueSkus: Int = 0,
    val skusWithLowOrOutBranch: Int = 0,
    val skusWithPriceOrMetaDrift: Int = 0,
    val skusMissingInSomeBranches: Int = 0,
    val totalInTransitUnits: Long = 0L,
    val pendingApprovalCount: Int = 0,
    val inTransitCount: Int = 0,
    val incomingToActiveBranchCount: Int = 0,
    val outgoingFromActiveBranchCount: Int = 0
)

object StockTransferEngine {

    private val ALLOWED_TRANSITIONS: Map<String, Set<String>> = mapOf(
        StockTransferStatus.REQUESTED to setOf(
            StockTransferStatus.APPROVED,
            StockTransferStatus.IN_TRANSIT,
            StockTransferStatus.REJECTED,
            StockTransferStatus.CANCELLED
        ),
        StockTransferStatus.APPROVED to setOf(
            StockTransferStatus.IN_TRANSIT,
            StockTransferStatus.REJECTED,
            StockTransferStatus.CANCELLED
        ),
        StockTransferStatus.IN_TRANSIT to setOf(
            StockTransferStatus.RECEIVED,
            StockTransferStatus.REJECTED,
            StockTransferStatus.CANCELLED
        ),
        StockTransferStatus.RECEIVED to emptySet(),
        StockTransferStatus.REJECTED to emptySet(),
        StockTransferStatus.CANCELLED to emptySet()
    )

    fun canTransition(fromStatus: String, toStatus: String): Boolean =
        ALLOWED_TRANSITIONS[fromStatus]?.contains(toStatus) == true

    fun validateCreateRequest(
        sourceBranchId: String,
        targetBranchId: String,
        lines: List<StockTransferLine>
    ): String? {
        if (sourceBranchId.isBlank()) return "Source branch is required."
        if (targetBranchId.isBlank()) return "Destination branch is required."
        if (sourceBranchId == targetBranchId) return "Source and destination branches must be different."
        if (lines.isEmpty()) return "Add at least one SKU to transfer."
        if (lines.size > 50) return "A single transfer request supports up to 50 line items."
        val seenKeys = mutableSetOf<String>()
        for (line in lines) {
            if (line.sourceProductId.isBlank() || line.sku.isBlank() || line.productName.isBlank()) {
                return "Each transfer item must reference a valid source product and SKU."
            }
            if (line.requestedQty <= 0L) {
                return "Requested quantity for ${line.productName} must be greater than zero."
            }
            val key = "${line.sourceProductId}|${line.sku.trim().uppercase(Locale.ROOT)}"
            if (!seenKeys.add(key)) {
                return "Duplicate SKU ${line.sku} in transfer request."
            }
        }
        return null
    }

    fun resolveDispatchLines(
        request: StockTransferRequest,
        dispatchedQuantitiesBySourceProductId: Map<String, Long> = emptyMap()
    ): Result<List<StockTransferLine>> = runCatching {
        require(canTransition(request.status, StockTransferStatus.IN_TRANSIT)) {
            "Transfer ${request.transferNumber} cannot be dispatched from status ${request.status}."
        }
        require(request.items.isNotEmpty()) { "Transfer request has no line items." }
        val resolved = request.items.map { line ->
            val requested = line.requestedQty.coerceAtLeast(0L)
            val qty = dispatchedQuantitiesBySourceProductId[line.sourceProductId] ?: requested
            require(qty in 0L..requested) {
                "Dispatched quantity ($qty) for ${line.productName} cannot exceed requested ($requested)."
            }
            line.copy(dispatchedQty = qty)
        }
        require(resolved.any { it.dispatchedQty > 0L }) {
            "At least one item must have a dispatched quantity greater than zero."
        }
        resolved
    }

    fun resolveReceiveLines(
        request: StockTransferRequest,
        receivedQuantitiesBySourceProductId: Map<String, Long> = emptyMap(),
        discrepancyNote: String = ""
    ): Result<List<StockTransferLine>> = runCatching {
        require(canTransition(request.status, StockTransferStatus.RECEIVED)) {
            "Transfer ${request.transferNumber} cannot be received from status ${request.status}."
        }
        require(request.items.isNotEmpty()) { "Transfer request has no line items." }
        var hasShortage = false
        val resolved = request.items.map { line ->
            val dispatched = line.dispatchedQty.coerceAtLeast(0L)
            val received = receivedQuantitiesBySourceProductId[line.sourceProductId] ?: dispatched
            require(received in 0L..dispatched) {
                "Received quantity ($received) for ${line.productName} cannot exceed dispatched ($dispatched)."
            }
            if (received < dispatched) {
                hasShortage = true
            }
            line.copy(receivedQty = received)
        }
        if (hasShortage && discrepancyNote.trim().length < 3) {
            throw IllegalArgumentException("Please enter a discrepancy reason when received quantity is less than dispatched.")
        }
        resolved
    }

    fun generateTransferNumber(existingCount: Int, nowEpochMs: Long = System.currentTimeMillis()): String {
        val year = Calendar.getInstance().apply { timeInMillis = nowEpochMs }.get(Calendar.YEAR)
        val seq = (existingCount + 1).coerceAtLeast(1)
        val suffix = ((nowEpochMs / 1000L) % 1000L).toString().padStart(3, '0')
        return "TRF-$year-${seq.toString().padStart(4, '0')}-$suffix"
    }
}

object BranchStockSyncEngine {

    fun buildMatrix(
        branches: List<Branch>,
        products: List<Product>,
        transfers: List<StockTransferRequest>,
        activeBranchId: String = ""
    ): MultiBranchStockMatrix {
        val activeBranches = branches.filter { it.isActive }.ifEmpty { branches }
        val activeProducts = products.filter { !it.isService && it.isActive }
        if (activeBranches.isEmpty()) {
            return MultiBranchStockMatrix(
                pendingApprovalCount = transfers.count {
                    it.status == StockTransferStatus.REQUESTED || it.status == StockTransferStatus.APPROVED
                },
                inTransitCount = transfers.count { it.status == StockTransferStatus.IN_TRANSIT }
            )
        }

        // Accumulate transfer quantities by (branchId, skuKey)
        val incomingTransitMap = mutableMapOf<Pair<String, String>, Long>()
        val outgoingTransitMap = mutableMapOf<Pair<String, String>, Long>()
        val requestedIncomingMap = mutableMapOf<Pair<String, String>, Long>()

        for (transfer in transfers) {
            when (transfer.status) {
                StockTransferStatus.IN_TRANSIT -> {
                    for (line in transfer.items) {
                        val skuKey = line.sku.trim().uppercase(Locale.ROOT)
                        if (skuKey.isBlank() || line.dispatchedQty <= 0L) continue
                        val inKey = transfer.targetBranchId to skuKey
                        val outKey = transfer.sourceBranchId to skuKey
                        incomingTransitMap[inKey] = (incomingTransitMap[inKey] ?: 0L) + line.dispatchedQty
                        outgoingTransitMap[outKey] = (outgoingTransitMap[outKey] ?: 0L) + line.dispatchedQty
                    }
                }
                StockTransferStatus.REQUESTED, StockTransferStatus.APPROVED -> {
                    for (line in transfer.items) {
                        val skuKey = line.sku.trim().uppercase(Locale.ROOT)
                        if (skuKey.isBlank() || line.requestedQty <= 0L) continue
                        val reqKey = transfer.targetBranchId to skuKey
                        requestedIncomingMap[reqKey] = (requestedIncomingMap[reqKey] ?: 0L) + line.requestedQty
                    }
                }
            }
        }

        val groupedBySku = activeProducts
            .filter { it.sku.isNotBlank() }
            .groupBy { it.sku.trim().uppercase(Locale.ROOT) }

        val mainBranchId = activeBranches.firstOrNull { it.isMain }?.id
            ?: activeBranchId.ifBlank { activeBranches.first().id }

        val rows = groupedBySku.entries.map { (skuKey, skuProducts) ->
            val byBranch = skuProducts.groupBy { it.branchId.ifBlank { mainBranchId } }
            val canonical = byBranch[activeBranchId]?.firstOrNull()
                ?: byBranch[mainBranchId]?.firstOrNull()
                ?: skuProducts.first()

            val cells = linkedMapOf<String, BranchSkuCell>()
            val missingBranches = mutableListOf<String>()
            var totalOnHand = 0L
            var totalInTransit = 0L

            for (branch in activeBranches) {
                val prod = byBranch[branch.id]?.maxByOrNull { it.stockQty }
                val incoming = incomingTransitMap[branch.id to skuKey] ?: 0L
                val outgoing = outgoingTransitMap[branch.id to skuKey] ?: 0L
                val requested = requestedIncomingMap[branch.id to skuKey] ?: 0L
                totalInTransit += incoming

                if (prod == null) {
                    missingBranches += branch.id
                    cells[branch.id] = BranchSkuCell(
                        branchId = branch.id,
                        branchName = branch.name,
                        product = null,
                        onHandQty = 0L,
                        inTransitIncomingQty = incoming,
                        inTransitOutgoingQty = outgoing,
                        pendingRequestedIncomingQty = requested,
                        minStockLevel = canonical.minStockLevel,
                        healthStatus = if (incoming > 0L) BranchSkuHealth.IN_TRANSIT else BranchSkuHealth.UNLISTED
                    )
                } else {
                    totalOnHand += prod.stockQty.coerceAtLeast(0L)
                    val health = when {
                        prod.stockQty <= 0L && incoming > 0L -> BranchSkuHealth.IN_TRANSIT
                        prod.stockQty <= 0L -> BranchSkuHealth.OUT
                        prod.stockQty <= prod.minStockLevel -> BranchSkuHealth.LOW
                        else -> BranchSkuHealth.HEALTHY
                    }
                    cells[branch.id] = BranchSkuCell(
                        branchId = branch.id,
                        branchName = branch.name,
                        product = prod,
                        onHandQty = prod.stockQty,
                        inTransitIncomingQty = incoming,
                        inTransitOutgoingQty = outgoing,
                        pendingRequestedIncomingQty = requested,
                        minStockLevel = prod.minStockLevel,
                        healthStatus = health
                    )
                }
            }

            val listedProducts = cells.values.mapNotNull { it.product }
            val hasDrift = listedProducts.size >= 2 && (
                listedProducts.map { it.sellingPriceMinor }.distinct().size > 1 ||
                    listedProducts.map { it.wholesalePriceMinor }.distinct().size > 1 ||
                    listedProducts.map { it.name.trim() }.distinct().size > 1 ||
                    listedProducts.map { it.taxRateBps }.distinct().size > 1
                )

            val donorCell = cells.values
                .filter { it.product != null && it.onHandQty > it.minStockLevel.coerceAtLeast(1L) }
                .maxByOrNull { it.onHandQty - it.minStockLevel }

            val recipientCell = cells.values
                .filter { cell ->
                    cell.branchId != donorCell?.branchId &&
                        (cell.healthStatus == BranchSkuHealth.OUT ||
                            cell.healthStatus == BranchSkuHealth.LOW ||
                            cell.healthStatus == BranchSkuHealth.UNLISTED)
                }
                .minByOrNull { it.onHandQty + it.inTransitIncomingQty }

            MultiBranchSkuSyncRow(
                skuKey = skuKey,
                displaySku = canonical.sku,
                productName = canonical.name,
                category = canonical.category,
                unit = canonical.unit,
                sellingPriceMinor = canonical.sellingPriceMinor,
                wholesalePriceMinor = canonical.wholesalePriceMinor,
                purchasePriceMinor = canonical.purchasePriceMinor,
                canonicalSourceProduct = canonical,
                branchCells = cells,
                hasMetadataDrift = hasDrift,
                missingBranchIds = missingBranches,
                totalOnHandAllBranches = totalOnHand,
                totalInTransitAllBranches = totalInTransit,
                suggestedDonorBranchId = donorCell?.branchId,
                suggestedRecipientBranchId = recipientCell?.branchId
            )
        }.sortedWith(
            compareByDescending<MultiBranchSkuSyncRow> { it.totalInTransitAllBranches > 0L }
                .thenByDescending { row ->
                    row.branchCells.values.any {
                        it.healthStatus == BranchSkuHealth.OUT || it.healthStatus == BranchSkuHealth.LOW
                    }
                }
                .thenByDescending { it.hasMetadataDrift || it.missingBranchIds.isNotEmpty() }
                .thenBy { it.productName.lowercase(Locale.ROOT) }
        )

        val pendingCount = transfers.count {
            it.status == StockTransferStatus.REQUESTED || it.status == StockTransferStatus.APPROVED
        }
        val inTransitCount = transfers.count { it.status == StockTransferStatus.IN_TRANSIT }
        val incomingToActive = if (activeBranchId.isBlank()) 0 else transfers.count {
            it.targetBranchId == activeBranchId && it.status in StockTransferStatus.ACTIVE_WORKFLOW_STATUSES
        }
        val outgoingFromActive = if (activeBranchId.isBlank()) 0 else transfers.count {
            it.sourceBranchId == activeBranchId &&
                (it.status == StockTransferStatus.REQUESTED || it.status == StockTransferStatus.APPROVED)
        }

        return MultiBranchStockMatrix(
            branches = activeBranches,
            skuRows = rows,
            totalUniqueSkus = rows.size,
            skusWithLowOrOutBranch = rows.count { row ->
                row.branchCells.values.any {
                    it.healthStatus == BranchSkuHealth.OUT || it.healthStatus == BranchSkuHealth.LOW
                }
            },
            skusWithPriceOrMetaDrift = rows.count { it.hasMetadataDrift },
            skusMissingInSomeBranches = rows.count { it.missingBranchIds.isNotEmpty() },
            totalInTransitUnits = rows.sumOf { it.totalInTransitAllBranches },
            pendingApprovalCount = pendingCount,
            inTransitCount = inTransitCount,
            incomingToActiveBranchCount = incomingToActive,
            outgoingFromActiveBranchCount = outgoingFromActive
        )
    }

    fun buildSyncedCatalogPatch(source: Product): Map<String, Any> {
        val patch = linkedMapOf<String, Any>(
            "name" to source.name.trim().take(160),
            "barcode" to source.barcode.trim().take(64),
            "category" to source.category.trim().ifBlank { "General" }.take(80),
            "brand" to source.brand.trim().take(80),
            "variantName" to source.variantName.trim().take(80),
            "unit" to source.unit.trim().ifBlank { "Pcs" }.take(32),
            "purchasePriceMinor" to source.purchasePriceMinor.coerceAtLeast(0L),
            "sellingPriceMinor" to source.sellingPriceMinor.coerceAtLeast(0L),
            "wholesalePriceMinor" to source.wholesalePriceMinor.coerceAtLeast(0L),
            "taxRateBps" to source.taxRateBps.coerceIn(0L, 10000L),
            "taxCalculationType" to source.taxCalculationType.ifBlank { "PERCENTAGE" },
            "fixedTaxMinorPerUnit" to source.fixedTaxMinorPerUnit.coerceAtLeast(0L),
            "minStockLevel" to source.minStockLevel.coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (source.imageUrl.isNotBlank()) {
            patch["imageUrl"] = source.imageUrl
            patch["imageStoragePath"] = source.imageStoragePath
            patch["imageStatus"] = source.imageStatus.ifBlank { "SYNCED" }
            patch["imageUpdatedEpochMs"] = source.imageUpdatedEpochMs.coerceAtLeast(0L)
        }
        return patch
    }

    fun buildNewBranchProductMap(
        business: Business,
        source: Product,
        targetBranchId: String,
        initialStockQty: Long
    ): Map<String, Any> {
        val map = linkedMapOf<String, Any>(
            "businessId" to business.id,
            "ownerId" to business.ownerId,
            "memberUids" to business.memberUids,
            "branchId" to targetBranchId,
            "warehouseId" to "",
            "name" to source.name.trim().take(160),
            "itemType" to source.itemType.ifBlank { "PRODUCT" },
            "description" to source.description.trim().take(500),
            "sku" to source.sku.trim().take(64),
            "barcode" to source.barcode.trim().take(64),
            "category" to source.category.trim().ifBlank { "General" }.take(80),
            "brand" to source.brand.trim().take(80),
            "variantName" to source.variantName.trim().take(80),
            "unit" to source.unit.trim().ifBlank { "Pcs" }.take(32),
            "purchasePriceMinor" to source.purchasePriceMinor.coerceAtLeast(0L),
            "sellingPriceMinor" to source.sellingPriceMinor.coerceAtLeast(0L),
            "wholesalePriceMinor" to source.wholesalePriceMinor.coerceAtLeast(0L),
            "taxRateBps" to source.taxRateBps.coerceIn(0L, 10000L),
            "taxCalculationType" to source.taxCalculationType.ifBlank { "PERCENTAGE" },
            "fixedTaxMinorPerUnit" to source.fixedTaxMinorPerUnit.coerceAtLeast(0L),
            "stockQty" to initialStockQty.coerceAtLeast(0L),
            "minStockLevel" to source.minStockLevel.coerceAtLeast(0L),
            "damagedQty" to 0L,
            "expiredQty" to 0L,
            "batchNumber" to source.batchNumber.trim().take(64),
            "serialNumber" to source.serialNumber.trim().take(80),
            "expiryDateIso" to source.expiryDateIso.trim().take(32),
            "requiresPrescription" to source.requiresPrescription,
            "manufacturer" to source.manufacturer.trim().take(120),
            "registrationRef" to source.registrationRef.trim().take(80),
            "isQuarantined" to false,
            "imageUrl" to source.imageUrl,
            "imageStoragePath" to source.imageStoragePath,
            "imageStatus" to source.imageStatus,
            "imageUpdatedEpochMs" to source.imageUpdatedEpochMs.coerceAtLeast(0L),
            "isActive" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return map
    }
}

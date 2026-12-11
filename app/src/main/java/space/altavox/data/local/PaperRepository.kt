package space.altavox.data.local

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.paper.DEFAULT_SHEETS_PER_REAM
import space.altavox.domain.paper.InsufficientPaperStockException
import space.altavox.domain.paper.MachineMeterReconciliation
import space.altavox.domain.paper.OfficeUsageCategory
import space.altavox.domain.paper.PaperAllocationStrategy
import space.altavox.domain.paper.PaperCalculationEngine
import space.altavox.domain.paper.PaperConsumptionType
import space.altavox.domain.paper.PaperCostingPolicy
import space.altavox.domain.paper.PaperLotSnapshot
import space.altavox.domain.paper.PaperLotStatus
import space.altavox.domain.paper.PaperMovementType
import space.altavox.domain.paper.PaperStockPurpose
import space.altavox.domain.paper.PaperUnit
import space.altavox.domain.paper.PrintSides
import space.altavox.domain.paper.StockPurposeAllocationNotice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class PaperConsumptionOutcome(
    val consumption: PaperConsumptionEntity,
    val allocations: List<PaperAllocationEntity>,
    val deduplicated: Boolean,
    val purposeNotice: StockPurposeAllocationNotice? = null
)

@Singleton
class PaperRepository @Inject constructor(
    private val appDatabase: AppDatabase,
    private val paperDao: PaperDao,
    private val offlineExpenseQueueDao: OfflineExpenseQueueDao,
    private val outboxEventDao: OutboxEventDao
) {
    private val businessLocks = ConcurrentHashMap<String, Mutex>()

    private fun lockFor(businessId: String): Mutex =
        businessLocks.getOrPut(businessId) { Mutex() }

    fun observeProducts(businessId: String): Flow<List<PaperProductEntity>> =
        paperDao.observeProducts(businessId)

    fun observeLots(businessId: String): Flow<List<PaperLotEntity>> =
        paperDao.observeLots(businessId)

    fun observeRecentMovements(businessId: String): Flow<List<PaperMovementEntity>> =
        paperDao.observeRecentMovements(businessId)

    fun observeRecentConsumptions(businessId: String): Flow<List<PaperConsumptionEntity>> =
        paperDao.observeRecentConsumptions(businessId)

    fun observeRecentAllocations(businessId: String): Flow<List<PaperAllocationEntity>> =
        paperDao.observeRecentAllocations(businessId)

    fun observeOfficeUsage(businessId: String): Flow<List<OfficeUsageEntity>> =
        paperDao.observeOfficeUsage(businessId)

    fun observeRecentAuditLogs(businessId: String): Flow<List<PaperAuditEntity>> =
        paperDao.observeRecentAuditLogs(businessId)

    fun observeSettings(businessId: String): Flow<PaperSettingsEntity?> =
        paperDao.observeSettings(businessId)

    suspend fun getMovementsPaged(businessId: String, limit: Int, offset: Int): List<PaperMovementEntity> =
        paperDao.getMovementsPaged(businessId, limit, offset)

    suspend fun getAuditLogsPaged(businessId: String, limit: Int, offset: Int): List<PaperAuditEntity> =
        paperDao.getAuditLogsPaged(businessId, limit, offset)

    suspend fun upsertProduct(
        businessId: String,
        branchId: String,
        existingId: String? = null,
        name: String,
        paperSize: String,
        gsmWeight: Int,
        paperType: String,
        brand: String,
        color: String,
        sku: String,
        barcode: String,
        sheetsPerReam: Int = DEFAULT_SHEETS_PER_REAM,
        sheetsPerBox: Int = 2500,
        defaultUnit: PaperUnit = PaperUnit.REAM,
        reorderThresholdSheets: Long = 1000L,
        criticalThresholdSheets: Long = 250L,
        actorUid: String,
        actorName: String
    ): Result<PaperProductEntity> = runCatching {
        require(businessId.isNotBlank()) { "Active business is required." }
        require(name.isNotBlank()) { "Paper product name is required." }
        require(sheetsPerReam > 0) { "Sheets per ream must be greater than zero." }
        require(sheetsPerBox > 0) { "Sheets per box must be greater than zero." }
        require(reorderThresholdSheets >= 0L && criticalThresholdSheets >= 0L) {
            "Thresholds cannot be negative."
        }

        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val now = System.currentTimeMillis()
                val existing = existingId?.let { paperDao.getProductById(it, businessId) }
                val entity = PaperProductEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    businessId = businessId,
                    branchId = branchId,
                    name = name.trim(),
                    paperSize = paperSize.trim().ifBlank { "A4" },
                    gsmWeight = gsmWeight.coerceIn(30, 500),
                    paperType = paperType.trim().ifBlank { "Bond" },
                    brand = brand.trim(),
                    color = color.trim().ifBlank { "White" },
                    sku = sku.trim(),
                    barcode = barcode.trim(),
                    sheetsPerReam = sheetsPerReam,
                    sheetsPerBox = sheetsPerBox,
                    defaultUnit = defaultUnit.name,
                    reorderThresholdSheets = reorderThresholdSheets,
                    criticalThresholdSheets = criticalThresholdSheets,
                    defaultLotId = existing?.defaultLotId.orEmpty(),
                    isActive = true,
                    createdEpochMs = existing?.createdEpochMs ?: now,
                    updatedEpochMs = now
                )
                paperDao.upsertProduct(entity)
                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = if (existing == null) "PRODUCT_CREATED" else "PRODUCT_UPDATED",
                        entityType = "PAPER_PRODUCT",
                        entityId = entity.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = existing?.let { "${it.name} (${it.sheetsPerReam} sheets/ream)" }.orEmpty(),
                        afterSummary = "${entity.name} • ${entity.paperSize} ${entity.gsmWeight}gsm (${entity.sheetsPerReam} sheets/ream)",
                        reason = if (existing == null) "Product setup" else "Product configuration updated",
                        createdEpochMs = now
                    )
                )
                entity
            }
        }
    }

    suspend fun recordPurchase(
        businessId: String,
        branchId: String,
        productId: String,
        quantity: Long,
        unit: PaperUnit,
        totalCostMinor: Long,
        supplierName: String,
        supplierId: String = "",
        purchaseOrderRef: String = "",
        invoiceNumber: String = "",
        lotNumberInput: String = "",
        stockPurpose: String = "LEGACY_UNCLASSIFIED",
        storageLocation: String = "",
        notes: String = "",
        paidOnCredit: Boolean = false,
        purchaseDateEpochMs: Long = System.currentTimeMillis(),
        expiryOrReviewEpochMs: Long? = null,
        actorUid: String,
        actorName: String,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<PaperLotEntity> = runCatching {
        require(quantity > 0L) { "Purchase quantity must be greater than zero." }
        require(totalCostMinor >= 0L) { "Purchase cost cannot be negative." }
        require(PaperStockPurpose.entries.any { it.name == stockPurpose }) {
            "Unknown stock purpose. Select SALE_STOCK, BUSINESS_OPERATION, MIXED, or LEGACY_UNCLASSIFIED."
        }

        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val product = paperDao.getProductById(productId, businessId)
                    ?: error("Paper product not found.")
                val purchasedSheets = PaperCalculationEngine.toSheets(
                    quantity = quantity,
                    unit = unit,
                    sheetsPerReam = product.sheetsPerReam,
                    sheetsPerBox = product.sheetsPerBox
                )
                val reamsEquivalent = (purchasedSheets + product.sheetsPerReam - 1L) / product.sheetsPerReam.coerceAtLeast(1)
                val now = System.currentTimeMillis()
                val lotId = UUID.randomUUID().toString()
                val lotNumber = lotNumberInput.trim().ifBlank {
                    "LOT-${SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now))}-${lotId.take(4).uppercase(Locale.US)}"
                }
                val lot = PaperLotEntity(
                    id = lotId,
                    businessId = businessId,
                    branchId = branchId,
                    productId = product.id,
                    lotNumber = lotNumber,
                    supplierId = supplierId.trim(),
                    supplierName = supplierName.trim().ifBlank { "Walk-in / Cash Supplier" },
                    purchaseOrderRef = purchaseOrderRef.trim(),
                    invoiceNumber = invoiceNumber.trim(),
                    stockPurpose = stockPurpose,
                    purchasedReams = reamsEquivalent,
                    purchasedSheets = purchasedSheets,
                    remainingSheets = purchasedSheets,
                    consumedSheets = 0L,
                    wastedSheets = 0L,
                    totalCostMinor = totalCostMinor,
                    purchaseDateEpochMs = purchaseDateEpochMs,
                    expiryOrReviewEpochMs = expiryOrReviewEpochMs,
                    status = PaperLotStatus.AVAILABLE.name,
                    exhaustedEpochMs = null,
                    storageLocation = storageLocation.trim(),
                    notes = notes.trim(),
                    createdEpochMs = now,
                    updatedEpochMs = now
                )
                paperDao.upsertLot(lot)

                val unitCostDisplay = PaperCalculationEngine.informationalUnitCostMinor(totalCostMinor, purchasedSheets)
                paperDao.insertMovement(
                    PaperMovementEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        productId = product.id,
                        lotId = lot.id,
                        movementType = PaperMovementType.PURCHASE.name,
                        sheetDelta = purchasedSheets,
                        balanceBeforeSheets = 0L,
                        balanceAfterSheets = purchasedSheets,
                        unitCostMinor = unitCostDisplay,
                        totalCostMinor = totalCostMinor,
                        referenceType = "PURCHASE",
                        referenceId = lot.id,
                        idempotencyKey = "${idempotencyKey}_$lotId",
                        performerUid = actorUid,
                        performerName = actorName,
                        notes = buildString {
                            append("Purchased $quantity ${unit.label}(s) = $purchasedSheets sheets")
                            if (supplierName.isNotBlank()) append(" • Supplier: $supplierName")
                            if (invoiceNumber.isNotBlank()) append(" • Inv: $invoiceNumber")
                        },
                        createdEpochMs = now
                    )
                )

                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "PAPER_PURCHASED",
                        entityType = "PAPER_LOT",
                        entityId = lot.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "0 sheets",
                        afterSummary = "$lotNumber: +$purchasedSheets sheets (cost $totalCostMinor minor)",
                        reason = notes.ifBlank { "Paper purchase entry" },
                        createdEpochMs = now
                    )
                )

                val journal = PaperCalculationEngine.buildProcurementJournal(
                    lotId = lot.id,
                    lotNumber = lot.lotNumber,
                    totalCostMinor = totalCostMinor,
                    creditMode = paidOnCredit
                )
                if (journal != null) {
                    queuePaperOutbox(
                        businessId = businessId,
                        branchId = branchId,
                        eventType = "PAPER_PURCHASE",
                        correlationId = lot.id,
                        payload = JSONObject().apply {
                            put("lotId", lot.id)
                            put("lotNumber", lot.lotNumber)
                            put("productId", product.id)
                            put("purchasedSheets", purchasedSheets)
                            put("totalCostMinor", totalCostMinor)
                            put("journalEntryNumber", journal.entryNumber)
                        },
                        now = now
                    )
                }
                lot
            }
        }
    }

    suspend fun recordConsumption(
        businessId: String,
        branchId: String,
        productId: String,
        consumptionType: PaperConsumptionType,
        originalPages: Long,
        copyCount: Long,
        printSides: PrintSides,
        pagesPerSheet: Int = 1,
        wastedSheets: Long = 0L,
        operatorConfirmedActualSheets: Long? = null,
        revenueMinor: Long = 0L,
        allocationStrategyOverride: PaperAllocationStrategy? = null,
        costingPolicyOverride: PaperCostingPolicy? = null,
        specificLotId: String = "",
        manualSplits: Map<String, Long> = emptyMap(),
        serviceOrderId: String = "",
        jobNumberInput: String = "",
        customerName: String = "",
        department: String = "",
        notes: String = "",
        actorUid: String,
        actorName: String,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<PaperConsumptionOutcome> = runCatching {
        require(consumptionType != PaperConsumptionType.OFFICE_USAGE && consumptionType != PaperConsumptionType.ADMINISTRATIVE_USAGE) {
            "Use recordOfficeUsage for internal office consumption."
        }
        val effectiveRevenue = if (consumptionType.isRevenueBearing) revenueMinor.coerceAtLeast(0L) else 0L
        val calc = PaperCalculationEngine.calculatePhysicalSheets(
            originalPages = originalPages,
            copyCount = copyCount,
            printSides = printSides,
            pagesPerSheet = pagesPerSheet,
            wastedSheets = wastedSheets,
            operatorConfirmedActualSheets = operatorConfirmedActualSheets
        )
        require(calc.actualSheetsConsumed > 0L) { "Calculated sheets consumed must be greater than zero." }

        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                paperDao.findConsumptionByIdempotencyKey(businessId, idempotencyKey)?.let { existing ->
                    val existingAllocs = paperDao.getAllocationsForConsumption(existing.id, businessId)
                    return@withTransaction PaperConsumptionOutcome(existing, existingAllocs, deduplicated = true)
                }

                val product = paperDao.getProductById(productId, businessId)
                    ?: error("Paper product not found.")
                val settings = paperDao.getSettings(businessId)
                val strategy = allocationStrategyOverride
                    ?: PaperAllocationStrategy.fromRaw(settings?.defaultAllocationStrategy ?: "FIFO")
                val costingPolicy = costingPolicyOverride
                    ?: PaperCostingPolicy.fromRaw(settings?.defaultCostingPolicy ?: "FIFO_LOT_ACTUAL")

                val lots = paperDao.getLotsForProductFifo(businessId, product.id)
                val snapshots = lots.map { it.toSnapshot() }
                val planResult = PaperCalculationEngine.planLotAllocation(
                    lots = snapshots,
                    sheetsNeeded = calc.actualSheetsConsumed,
                    strategy = strategy,
                    specificLotId = specificLotId.ifBlank { product.defaultLotId },
                    manualSplits = manualSplits,
                    costingPolicy = costingPolicy,
                    preventNegativeStock = true
                )
                if (planResult.isFailure) {
                    val err = planResult.exceptionOrNull()!!
                    if (err is InsufficientPaperStockException) {
                        paperDao.insertAuditLog(
                            PaperAuditEntity(
                                id = UUID.randomUUID().toString(),
                                businessId = businessId,
                                branchId = branchId,
                                action = "NEGATIVE_STOCK_PREVENTED",
                                entityType = "PAPER_PRODUCT",
                                entityId = product.id,
                                actorUid = actorUid,
                                actorName = actorName,
                                beforeSummary = "Available ${err.availableSheets} sheets",
                                afterSummary = "Blocked deduction of ${err.requestedSheets} sheets",
                                reason = err.message ?: "Insufficient stock",
                                createdEpochMs = System.currentTimeMillis()
                            )
                        )
                    }
                    throw err
                }

                val plan = planResult.getOrThrow()
                val now = System.currentTimeMillis()
                val consumptionId = UUID.randomUUID().toString()
                val jobNumber = jobNumberInput.trim().ifBlank {
                    val prefix = when (consumptionType) {
                        PaperConsumptionType.CUSTOMER_PHOTOCOPY -> "CPY"
                        PaperConsumptionType.CUSTOMER_PRINTING -> "PRT"
                        PaperConsumptionType.WASTAGE -> "WST"
                        PaperConsumptionType.DAMAGED_STOCK -> "DMG"
                        else -> "PAP"
                    }
                    "$prefix-${now % 1000000L}"
                }

                val consumption = PaperConsumptionEntity(
                    id = consumptionId,
                    businessId = businessId,
                    branchId = branchId,
                    productId = product.id,
                    consumptionType = consumptionType.name,
                    jobNumber = jobNumber,
                    serviceOrderId = serviceOrderId,
                    originalPages = calc.originalPages,
                    copyCount = calc.copyCount,
                    printSides = calc.printSides.name,
                    pagesPerSheet = calc.pagesPerSheet,
                    theoreticalSheets = calc.theoreticalTotalSheets,
                    wastedSheets = calc.wastedSheets,
                    actualSheetsConsumed = calc.actualSheetsConsumed,
                    operatorConfirmedActual = calc.operatorConfirmedActual,
                    revenueMinor = effectiveRevenue,
                    paperCostMinor = plan.totalAllocatedCostMinor,
                    grossMarginMinor = effectiveRevenue - plan.totalAllocatedCostMinor,
                    allocationStrategy = strategy.name,
                    costingPolicy = costingPolicy.name,
                    idempotencyKey = idempotencyKey,
                    status = "RECORDED",
                    reversedByConsumptionId = "",
                    operatorUid = actorUid,
                    operatorName = actorName,
                    customerName = customerName.trim(),
                    department = department.trim(),
                    notes = notes.trim(),
                    createdEpochMs = now
                )
                paperDao.insertConsumption(consumption)

                val allocations = mutableListOf<PaperAllocationEntity>()
                var wastedRemainingToAssign = if (consumptionType in setOf(PaperConsumptionType.WASTAGE, PaperConsumptionType.DAMAGED_STOCK)) {
                    calc.actualSheetsConsumed
                } else {
                    calc.wastedSheets.coerceAtMost(calc.actualSheetsConsumed)
                }

                for (slice in plan.slices) {
                    val wasteForSlice = minOf(slice.sheetsTaken, wastedRemainingToAssign)
                    wastedRemainingToAssign -= wasteForSlice
                    val consumedForSlice = slice.sheetsTaken - wasteForSlice

                    val updated = paperDao.atomicDeductLot(
                        lotId = slice.lotId,
                        businessId = businessId,
                        sheets = slice.sheetsTaken,
                        consumedDelta = consumedForSlice,
                        wastedDelta = wasteForSlice,
                        nowEpochMs = now
                    )
                    if (updated != 1) {
                        throw InsufficientPaperStockException(
                            slice.sheetsTaken,
                            slice.remainingBefore,
                            "Concurrent stock change on lot ${slice.lotNumber}."
                        )
                    }

                    allocations.add(
                        PaperAllocationEntity(
                            id = UUID.randomUUID().toString(),
                            businessId = businessId,
                            consumptionId = consumption.id,
                            productId = product.id,
                            lotId = slice.lotId,
                            lotNumber = slice.lotNumber,
                            sheetsAllocated = slice.sheetsTaken,
                            lotRemainingAfterSheets = slice.remainingAfter,
                            allocatedCostMinor = slice.allocatedCostMinor,
                            createdEpochMs = now
                        )
                    )

                    paperDao.insertMovement(
                        PaperMovementEntity(
                            id = UUID.randomUUID().toString(),
                            businessId = businessId,
                            branchId = branchId,
                            productId = product.id,
                            lotId = slice.lotId,
                            movementType = consumptionType.movementType.name,
                            sheetDelta = -slice.sheetsTaken,
                            balanceBeforeSheets = slice.remainingBefore,
                            balanceAfterSheets = slice.remainingAfter,
                            unitCostMinor = slice.unitCostMinorDisplay,
                            totalCostMinor = slice.allocatedCostMinor,
                            referenceType = if (serviceOrderId.isNotBlank()) "SERVICE_ORDER" else consumptionType.name,
                            referenceId = serviceOrderId.ifBlank { consumption.id },
                            idempotencyKey = "${idempotencyKey}_${slice.lotId}",
                            performerUid = actorUid,
                            performerName = actorName,
                            notes = buildString {
                                append("$jobNumber: -${slice.sheetsTaken} sheets from ${slice.lotNumber}")
                                if (slice.exhaustedNow) append(" [LOT EXHAUSTED]")
                                if (notes.isNotBlank()) append(" • $notes")
                            },
                            createdEpochMs = now
                        )
                    )
                }
                paperDao.insertAllocations(allocations)

                if (consumptionType in setOf(PaperConsumptionType.WASTAGE, PaperConsumptionType.DAMAGED_STOCK) &&
                    plan.totalAllocatedCostMinor > 0L
                ) {
                    val expLocalId = "paper_waste_${consumption.id}"
                    offlineExpenseQueueDao.upsert(
                        OfflineExpenseQueueEntity(
                            localId = expLocalId,
                            businessId = businessId,
                            branchId = branchId,
                            expenseNumber = jobNumber,
                            expenseDateIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now)),
                            expenseTimeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date(now)),
                            firmName = "Internal Stock Wastage",
                            title = "Paper wastage: ${product.name} (${calc.actualSheetsConsumed} sheets)",
                            category = "Paper Wastage",
                            taxEnabled = false,
                            taxMinor = 0L,
                            amountMinor = plan.totalAllocatedCostMinor,
                            paymentMethod = "INVENTORY_WRITE_OFF",
                            notes = notes.ifBlank { jobNumber },
                            recordedByUid = actorUid,
                            syncStatus = OfflineSyncStates.QUEUED,
                            createdEpochMs = now
                        )
                    )
                }

                val purposeNotice = PaperCalculationEngine.evaluateStockPurposeGuard(
                    slices = plan.slices,
                    lotsById = snapshots.associateBy { it.id }
                )

                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "${consumptionType.name}_RECORDED",
                        entityType = "PAPER_CONSUMPTION",
                        entityId = consumption.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "${calc.theoreticalTotalSheets} theoretical sheets",
                        afterSummary = buildString {
                            append("$jobNumber: -${calc.actualSheetsConsumed} sheets, cost ${plan.totalAllocatedCostMinor}, rev $effectiveRevenue across ${allocations.size} lot(s)")
                            if (purposeNotice.summary.isNotBlank()) append(" [${purposeNotice.summary}]")
                        },
                        reason = notes.ifBlank { consumptionType.label },
                        createdEpochMs = now
                    )
                )

                val journal = if (consumptionType.isRevenueBearing) {
                    PaperCalculationEngine.buildCustomerJobPaperCostJournal(consumption.id, jobNumber, plan.totalAllocatedCostMinor)
                } else {
                    PaperCalculationEngine.buildOfficeUsageOrWastageJournal(consumption.id, jobNumber, isOfficeUsage = false, costMinor = plan.totalAllocatedCostMinor)
                }
                if (journal != null) {
                    queuePaperOutbox(
                        businessId = businessId,
                        branchId = branchId,
                        eventType = "PAPER_CONSUMPTION",
                        correlationId = consumption.id,
                        payload = JSONObject().apply {
                            put("consumptionId", consumption.id)
                            put("type", consumptionType.name)
                            put("sheets", calc.actualSheetsConsumed)
                            put("paperCostMinor", plan.totalAllocatedCostMinor)
                            put("revenueMinor", effectiveRevenue)
                            put("journalEntryNumber", journal.entryNumber)
                            put("stockPurposeSummary", purposeNotice.summary)
                        },
                        now = now
                    )
                }
                PaperConsumptionOutcome(consumption, allocations, deduplicated = false, purposeNotice = purposeNotice)
            }
        }
    }

    suspend fun recordOfficeUsage(
        businessId: String,
        branchId: String,
        productId: String,
        sheetsUsed: Long,
        category: OfficeUsageCategory,
        department: String,
        employeeUid: String,
        employeeName: String,
        reason: String,
        notes: String = "",
        allocationStrategyOverride: PaperAllocationStrategy? = null,
        specificLotId: String = "",
        canApproveDirectly: Boolean = true,
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<OfficeUsageEntity> = runCatching {
        require(sheetsUsed > 0L) { "Sheets used must be greater than zero." }
        require(reason.isNotBlank()) { "Reason for internal office usage is required." }

        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                paperDao.findConsumptionByIdempotencyKey(businessId, idempotencyKey)?.let { existing ->
                    val usages = paperDao.getAllOfficeUsageSnapshot(businessId)
                    usages.firstOrNull { it.consumptionId == existing.id }?.let { return@withTransaction it }
                }

                val product = paperDao.getProductById(productId, businessId)
                    ?: error("Paper product not found.")
                val settings = paperDao.getSettings(businessId)
                val strategy = allocationStrategyOverride
                    ?: PaperAllocationStrategy.fromRaw(settings?.defaultAllocationStrategy ?: "FIFO")
                val costingPolicy = PaperCostingPolicy.fromRaw(settings?.defaultCostingPolicy ?: "FIFO_LOT_ACTUAL")
                val approvalThreshold = settings?.requireApprovalForOfficeUsageOverSheets ?: 250L
                val requiresManagerApproval = !canApproveDirectly && sheetsUsed > approvalThreshold
                val approvalStatus = if (requiresManagerApproval) "PENDING_APPROVAL" else "APPROVED"

                val lots = paperDao.getLotsForProductFifo(businessId, product.id)
                val plan = PaperCalculationEngine.planLotAllocation(
                    lots = lots.map { it.toSnapshot() },
                    sheetsNeeded = sheetsUsed,
                    strategy = strategy,
                    specificLotId = specificLotId.ifBlank { product.defaultLotId },
                    costingPolicy = costingPolicy,
                    preventNegativeStock = true
                ).getOrThrow()

                val now = System.currentTimeMillis()
                val consumptionId = UUID.randomUUID().toString()
                val usageId = UUID.randomUUID().toString()
                val jobNumber = "OFF-${now % 1000000L}"
                val movementType = if (category == OfficeUsageCategory.SCHOOL_ADMINISTRATION) {
                    PaperConsumptionType.ADMINISTRATIVE_USAGE
                } else {
                    PaperConsumptionType.OFFICE_USAGE
                }

                // Office consumption strictly records ZERO customer revenue.
                val consumption = PaperConsumptionEntity(
                    id = consumptionId,
                    businessId = businessId,
                    branchId = branchId,
                    productId = product.id,
                    consumptionType = movementType.name,
                    jobNumber = jobNumber,
                    serviceOrderId = "",
                    originalPages = sheetsUsed,
                    copyCount = 1L,
                    printSides = PrintSides.SINGLE.name,
                    pagesPerSheet = 1,
                    theoreticalSheets = sheetsUsed,
                    wastedSheets = 0L,
                    actualSheetsConsumed = sheetsUsed,
                    operatorConfirmedActual = true,
                    revenueMinor = 0L,
                    paperCostMinor = plan.totalAllocatedCostMinor,
                    grossMarginMinor = -plan.totalAllocatedCostMinor,
                    allocationStrategy = strategy.name,
                    costingPolicy = costingPolicy.name,
                    idempotencyKey = idempotencyKey,
                    status = "RECORDED",
                    reversedByConsumptionId = "",
                    operatorUid = employeeUid,
                    operatorName = employeeName,
                    customerName = "",
                    department = department.trim().ifBlank { "Administration" },
                    notes = "$reason ${if (notes.isNotBlank()) "($notes)" else ""}".trim(),
                    createdEpochMs = now
                )
                paperDao.insertConsumption(consumption)

                val allocations = mutableListOf<PaperAllocationEntity>()
                for (slice in plan.slices) {
                    val updated = paperDao.atomicDeductLot(
                        lotId = slice.lotId,
                        businessId = businessId,
                        sheets = slice.sheetsTaken,
                        consumedDelta = slice.sheetsTaken,
                        wastedDelta = 0L,
                        nowEpochMs = now
                    )
                    if (updated != 1) {
                        throw InsufficientPaperStockException(slice.sheetsTaken, slice.remainingBefore)
                    }
                    allocations.add(
                        PaperAllocationEntity(
                            id = UUID.randomUUID().toString(),
                            businessId = businessId,
                            consumptionId = consumption.id,
                            productId = product.id,
                            lotId = slice.lotId,
                            lotNumber = slice.lotNumber,
                            sheetsAllocated = slice.sheetsTaken,
                            lotRemainingAfterSheets = slice.remainingAfter,
                            allocatedCostMinor = slice.allocatedCostMinor,
                            createdEpochMs = now
                        )
                    )
                    paperDao.insertMovement(
                        PaperMovementEntity(
                            id = UUID.randomUUID().toString(),
                            businessId = businessId,
                            branchId = branchId,
                            productId = product.id,
                            lotId = slice.lotId,
                            movementType = movementType.movementType.name,
                            sheetDelta = -slice.sheetsTaken,
                            balanceBeforeSheets = slice.remainingBefore,
                            balanceAfterSheets = slice.remainingAfter,
                            unitCostMinor = slice.unitCostMinorDisplay,
                            totalCostMinor = slice.allocatedCostMinor,
                            referenceType = "OFFICE_USAGE",
                            referenceId = usageId,
                            idempotencyKey = "${idempotencyKey}_${slice.lotId}",
                            performerUid = employeeUid,
                            performerName = employeeName,
                            approverUid = if (approvalStatus == "APPROVED") employeeUid else "",
                            approverName = if (approvalStatus == "APPROVED") employeeName else "",
                            notes = "Office usage (${category.label}) • $department • $reason",
                            createdEpochMs = now
                        )
                    )
                }
                paperDao.insertAllocations(allocations)

                val expLocalId = if (plan.totalAllocatedCostMinor > 0L) "paper_office_$usageId" else ""
                if (expLocalId.isNotBlank()) {
                    offlineExpenseQueueDao.upsert(
                        OfflineExpenseQueueEntity(
                            localId = expLocalId,
                            businessId = businessId,
                            branchId = branchId,
                            expenseNumber = jobNumber,
                            expenseDateIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now)),
                            expenseTimeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date(now)),
                            firmName = department.ifBlank { "Internal Office" },
                            title = "Office paper: ${product.name} ($sheetsUsed sheets • ${category.label})",
                            category = "Office Paper Usage",
                            taxEnabled = false,
                            taxMinor = 0L,
                            amountMinor = plan.totalAllocatedCostMinor,
                            paymentMethod = "INTERNAL_CONSUMPTION",
                            notes = "$reason ${if (notes.isNotBlank()) "• $notes" else ""}".trim(),
                            recordedByUid = employeeUid,
                            syncStatus = OfflineSyncStates.QUEUED,
                            createdEpochMs = now
                        )
                    )
                }

                val officeEntity = OfficeUsageEntity(
                    id = usageId,
                    businessId = businessId,
                    branchId = branchId,
                    productId = product.id,
                    consumptionId = consumption.id,
                    category = category.name,
                    department = department.trim().ifBlank { "Administration" },
                    employeeUid = employeeUid,
                    employeeName = employeeName,
                    sheetsUsed = sheetsUsed,
                    costMinor = plan.totalAllocatedCostMinor,
                    reason = reason.trim(),
                    notes = notes.trim(),
                    approvalStatus = approvalStatus,
                    approvedByUid = if (approvalStatus == "APPROVED") employeeUid else "",
                    approvedByName = if (approvalStatus == "APPROVED") employeeName else "",
                    expenseQueueLocalId = expLocalId,
                    usageEpochMs = now
                )
                paperDao.insertOfficeUsage(officeEntity)

                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "OFFICE_USAGE_RECORDED",
                        entityType = "OFFICE_USAGE",
                        entityId = usageId,
                        actorUid = employeeUid,
                        actorName = employeeName,
                        beforeSummary = "Department: ${officeEntity.department}",
                        afterSummary = "$jobNumber: -$sheetsUsed sheets, expense ${plan.totalAllocatedCostMinor} minor, revenue 0 ($approvalStatus)",
                        reason = reason,
                        createdEpochMs = now
                    )
                )

                val journal = PaperCalculationEngine.buildOfficeUsageOrWastageJournal(
                    consumptionId = consumption.id,
                    referenceNumber = jobNumber,
                    isOfficeUsage = true,
                    costMinor = plan.totalAllocatedCostMinor
                )
                if (journal != null) {
                    queuePaperOutbox(
                        businessId = businessId,
                        branchId = branchId,
                        eventType = "PAPER_OFFICE_USAGE",
                        correlationId = usageId,
                        payload = JSONObject().apply {
                            put("usageId", usageId)
                            put("consumptionId", consumption.id)
                            put("category", category.name)
                            put("department", officeEntity.department)
                            put("sheetsUsed", sheetsUsed)
                            put("costMinor", plan.totalAllocatedCostMinor)
                            put("revenueMinor", 0L)
                            put("journalEntryNumber", journal.entryNumber)
                        },
                        now = now
                    )
                }
                officeEntity
            }
        }
    }

    suspend fun approveOfficeUsage(
        businessId: String,
        branchId: String,
        usageId: String,
        approverUid: String,
        approverName: String
    ): Result<Unit> = runCatching {
        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val updated = paperDao.updateOfficeUsageApproval(
                    usageId = usageId,
                    businessId = businessId,
                    status = "APPROVED",
                    approverUid = approverUid,
                    approverName = approverName
                )
                require(updated == 1) { "Office usage record not found." }
                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "OFFICE_USAGE_APPROVED",
                        entityType = "OFFICE_USAGE",
                        entityId = usageId,
                        actorUid = approverUid,
                        actorName = approverName,
                        beforeSummary = "PENDING_APPROVAL",
                        afterSummary = "APPROVED",
                        reason = "Manager approval",
                        createdEpochMs = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun adjustLotStock(
        businessId: String,
        branchId: String,
        lotId: String,
        sheetDelta: Long,
        reason: String,
        actorUid: String,
        actorName: String,
        approverUid: String = "",
        approverName: String = "",
        idempotencyKey: String = UUID.randomUUID().toString()
    ): Result<PaperLotEntity> = runCatching {
        require(sheetDelta != 0L) { "Stock adjustment delta cannot be zero." }
        require(reason.isNotBlank()) { "Adjustment reason is mandatory." }

        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val lot = paperDao.getLotById(lotId, businessId) ?: error("Paper lot not found.")
                val now = System.currentTimeMillis()
                val newRemaining = lot.remainingSheets + sheetDelta
                if (newRemaining < 0L) {
                    throw InsufficientPaperStockException(-sheetDelta, lot.remainingSheets)
                }
                val newStatus = when {
                    newRemaining == 0L -> PaperLotStatus.EXHAUSTED.name
                    newRemaining >= lot.purchasedSheets -> PaperLotStatus.AVAILABLE.name
                    else -> PaperLotStatus.IN_USE.name
                }
                val updatedLot = lot.copy(
                    purchasedSheets = maxOf(lot.purchasedSheets, newRemaining),
                    remainingSheets = newRemaining,
                    status = newStatus,
                    exhaustedEpochMs = if (newRemaining == 0L) lot.exhaustedEpochMs ?: now else null,
                    updatedEpochMs = now
                )
                paperDao.upsertLot(updatedLot)

                val unitCost = PaperCalculationEngine.informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets)
                val costImpact = if (sheetDelta < 0L) {
                    PaperCalculationEngine.allocateCostForLotSlice(
                        lot.purchasedSheets,
                        lot.totalCostMinor,
                        (lot.purchasedSheets - lot.remainingSheets).coerceAtLeast(0L),
                        -sheetDelta
                    )
                } else 0L

                paperDao.insertMovement(
                    PaperMovementEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        productId = lot.productId,
                        lotId = lot.id,
                        movementType = PaperMovementType.STOCK_ADJUSTMENT.name,
                        sheetDelta = sheetDelta,
                        balanceBeforeSheets = lot.remainingSheets,
                        balanceAfterSheets = newRemaining,
                        unitCostMinor = unitCost,
                        totalCostMinor = costImpact,
                        referenceType = "ADJUSTMENT",
                        referenceId = lot.id,
                        idempotencyKey = idempotencyKey,
                        performerUid = actorUid,
                        performerName = actorName,
                        approverUid = approverUid.ifBlank { actorUid },
                        approverName = approverName.ifBlank { actorName },
                        notes = reason.trim(),
                        createdEpochMs = now
                    )
                )

                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "STOCK_ADJUSTMENT",
                        entityType = "PAPER_LOT",
                        entityId = lot.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "${lot.lotNumber}: ${lot.remainingSheets} sheets (${lot.status})",
                        afterSummary = "${lot.lotNumber}: $newRemaining sheets ($newStatus)",
                        reason = reason.trim(),
                        createdEpochMs = now
                    )
                )
                updatedLot
            }
        }
    }

    suspend fun markLotExhaustedManually(
        businessId: String,
        branchId: String,
        lotId: String,
        reason: String,
        actorUid: String,
        actorName: String
    ): Result<Unit> = runCatching {
        require(reason.isNotBlank()) { "Reason for manually marking lot exhausted is required." }
        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val lot = paperDao.getLotById(lotId, businessId) ?: error("Paper lot not found.")
                val now = System.currentTimeMillis()
                if (lot.remainingSheets > 0L) {
                    val unitCost = PaperCalculationEngine.informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets)
                    val writeOffCost = PaperCalculationEngine.allocateCostForLotSlice(
                        lot.purchasedSheets,
                        lot.totalCostMinor,
                        (lot.purchasedSheets - lot.remainingSheets).coerceAtLeast(0L),
                        lot.remainingSheets
                    )
                    paperDao.insertMovement(
                        PaperMovementEntity(
                            id = UUID.randomUUID().toString(),
                            businessId = businessId,
                            branchId = branchId,
                            productId = lot.productId,
                            lotId = lot.id,
                            movementType = PaperMovementType.STOCK_ADJUSTMENT.name,
                            sheetDelta = -lot.remainingSheets,
                            balanceBeforeSheets = lot.remainingSheets,
                            balanceAfterSheets = 0L,
                            unitCostMinor = unitCost,
                            totalCostMinor = writeOffCost,
                            referenceType = "MANUAL_EXHAUSTION",
                            referenceId = lot.id,
                            idempotencyKey = "exhaust_${lot.id}_$now",
                            performerUid = actorUid,
                            performerName = actorName,
                            approverUid = actorUid,
                            approverName = actorName,
                            notes = "Manual lot exhaustion: $reason",
                            createdEpochMs = now
                        )
                    )
                }
                val exhaustedLot = lot.copy(
                    remainingSheets = 0L,
                    wastedSheets = lot.wastedSheets + lot.remainingSheets,
                    status = PaperLotStatus.EXHAUSTED.name,
                    exhaustedEpochMs = lot.exhaustedEpochMs ?: now,
                    updatedEpochMs = now
                )
                paperDao.upsertLot(exhaustedLot)
                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "LOT_MARKED_EXHAUSTED",
                        entityType = "PAPER_LOT",
                        entityId = lot.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "${lot.lotNumber}: ${lot.remainingSheets} sheets (${lot.status})",
                        afterSummary = "${lot.lotNumber}: 0 sheets (EXHAUSTED)",
                        reason = reason.trim(),
                        createdEpochMs = now
                    )
                )
            }
        }
    }

    suspend fun reclassifyLotPurpose(
        businessId: String,
        branchId: String,
        lotId: String,
        newPurpose: PaperStockPurpose,
        reason: String,
        actorUid: String,
        actorName: String
    ): Result<PaperLotEntity> = runCatching {
        require(reason.isNotBlank()) { "Classification reason is mandatory." }
        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val lot = paperDao.getLotById(lotId, businessId) ?: error("Paper lot not found.")
                val previous = PaperStockPurpose.fromRaw(lot.stockPurpose)
                val now = System.currentTimeMillis()
                val updatedCount = paperDao.updateLotStockPurpose(
                    lotId = lot.id,
                    businessId = businessId,
                    stockPurpose = newPurpose.name,
                    nowEpochMs = now
                )
                require(updatedCount == 1) { "Failed to update lot purpose." }
                val updatedLot = lot.copy(stockPurpose = newPurpose.name, updatedEpochMs = now)
                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "LOT_PURPOSE_CLASSIFIED",
                        entityType = "PAPER_LOT",
                        entityId = lot.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "${lot.lotNumber}: ${previous.label} (${previous.name})",
                        afterSummary = "${lot.lotNumber}: ${newPurpose.label} (${newPurpose.name})",
                        reason = reason.trim(),
                        createdEpochMs = now
                    )
                )
                queuePaperOutbox(
                    businessId = businessId,
                    branchId = branchId,
                    eventType = "PAPER_LOT_PURPOSE_UPDATED",
                    correlationId = lot.id,
                    payload = JSONObject().apply {
                        put("lotId", lot.id)
                        put("lotNumber", lot.lotNumber)
                        put("previousPurpose", previous.name)
                        put("stockPurpose", newPurpose.name)
                        put("reason", reason.trim())
                    },
                    now = now
                )
                updatedLot
            }
        }
    }

    suspend fun reverseConsumption(
        businessId: String,
        branchId: String,
        consumptionId: String,
        reason: String,
        actorUid: String,
        actorName: String
    ): Result<Unit> = runCatching {
        require(reason.isNotBlank()) { "Reversal reason is mandatory." }
        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val original = paperDao.getConsumptionById(consumptionId, businessId)
                    ?: error("Consumption entry not found.")
                if (original.status != "RECORDED") {
                    error("This consumption entry has already been reversed.")
                }
                val allocations = paperDao.getAllocationsForConsumption(consumptionId, businessId)
                require(allocations.isNotEmpty()) { "No lot allocations found to reverse." }

                val now = System.currentTimeMillis()
                val reversalRefId = UUID.randomUUID().toString()
                var wastedToRestore = if (original.consumptionType in setOf(PaperConsumptionType.WASTAGE.name, PaperConsumptionType.DAMAGED_STOCK.name)) {
                    original.actualSheetsConsumed
                } else {
                    original.wastedSheets
                }

                for (alloc in allocations) {
                    val lot = paperDao.getLotById(alloc.lotId, businessId)
                        ?: error("Lot ${alloc.lotNumber} not found.")
                    val wasteSlice = minOf(alloc.sheetsAllocated, wastedToRestore)
                    wastedToRestore -= wasteSlice
                    val consumedSlice = alloc.sheetsAllocated - wasteSlice

                    paperDao.atomicRestoreLot(
                        lotId = alloc.lotId,
                        businessId = businessId,
                        sheets = alloc.sheetsAllocated,
                        consumedDelta = consumedSlice,
                        wastedDelta = wasteSlice,
                        nowEpochMs = now
                    )
                    val unitCost = PaperCalculationEngine.informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets)
                    paperDao.insertMovement(
                        PaperMovementEntity(
                            id = UUID.randomUUID().toString(),
                            businessId = businessId,
                            branchId = branchId,
                            productId = original.productId,
                            lotId = alloc.lotId,
                            movementType = PaperMovementType.REVERSAL.name,
                            sheetDelta = alloc.sheetsAllocated,
                            balanceBeforeSheets = lot.remainingSheets,
                            balanceAfterSheets = lot.remainingSheets + alloc.sheetsAllocated,
                            unitCostMinor = unitCost,
                            totalCostMinor = alloc.allocatedCostMinor,
                            referenceType = "REVERSAL",
                            referenceId = original.id,
                            idempotencyKey = "rev_${reversalRefId}_${alloc.lotId}",
                            performerUid = actorUid,
                            performerName = actorName,
                            approverUid = actorUid,
                            approverName = actorName,
                            notes = "Reversal of ${original.jobNumber}: $reason",
                            createdEpochMs = now
                        )
                    )
                }

                val marked = paperDao.markConsumptionReversed(original.id, businessId, reversalRefId)
                require(marked == 1) { "Failed to mark original consumption as reversed." }

                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = businessId,
                        branchId = branchId,
                        action = "CONSUMPTION_REVERSED",
                        entityType = "PAPER_CONSUMPTION",
                        entityId = original.id,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "${original.jobNumber}: -${original.actualSheetsConsumed} sheets",
                        afterSummary = "REVERSED (+${original.actualSheetsConsumed} sheets restored)",
                        reason = reason.trim(),
                        createdEpochMs = now
                    )
                )

                val originalType = PaperConsumptionType.fromRaw(original.consumptionType)
                val journal = PaperCalculationEngine.buildReversalJournal(
                    reversalId = reversalRefId,
                    originalJobNumber = original.jobNumber,
                    originalType = originalType,
                    costMinor = original.paperCostMinor
                )
                if (journal != null) {
                    queuePaperOutbox(
                        businessId = businessId,
                        branchId = branchId,
                        eventType = "PAPER_REVERSAL",
                        correlationId = reversalRefId,
                        payload = JSONObject().apply {
                            put("originalConsumptionId", original.id)
                            put("reversalId", reversalRefId)
                            put("sheetsRestored", original.actualSheetsConsumed)
                            put("costReversedMinor", original.paperCostMinor)
                            put("journalEntryNumber", journal.entryNumber)
                        },
                        now = now
                    )
                }
            }
        }
    }

    suspend fun saveSettings(
        settings: PaperSettingsEntity,
        actorUid: String,
        actorName: String
    ): Result<PaperSettingsEntity> = runCatching {
        require(settings.defaultSheetsPerReam > 0) { "Sheets per ream must be positive." }
        require(settings.lowStockAlertThresholdReams >= 0) { "Low stock alert ream threshold cannot be negative." }
        lockFor(settings.businessId).withLock {
            appDatabase.withTransaction {
                val now = System.currentTimeMillis()
                val updated = settings.copy(updatedByUid = actorUid, updatedEpochMs = now)
                paperDao.upsertSettings(updated)
                paperDao.insertAuditLog(
                    PaperAuditEntity(
                        id = UUID.randomUUID().toString(),
                        businessId = settings.businessId,
                        branchId = "",
                        action = "SETTINGS_UPDATED",
                        entityType = "PAPER_SETTINGS",
                        entityId = settings.businessId,
                        actorUid = actorUid,
                        actorName = actorName,
                        beforeSummary = "Paper configuration",
                        afterSummary = "Ream=${updated.defaultSheetsPerReam}, Strategy=${updated.defaultAllocationStrategy}, Costing=${updated.defaultCostingPolicy}",
                        reason = "Settings updated",
                        createdEpochMs = now
                    )
                )
                updated
            }
        }
    }

    suspend fun recordMachineMeterCheck(
        businessId: String,
        branchId: String,
        machineName: String,
        reconciliation: MachineMeterReconciliation,
        notes: String,
        actorUid: String,
        actorName: String
    ): Result<PaperAuditEntity> = runCatching {
        require(businessId.isNotBlank()) { "Business ID is required." }
        lockFor(businessId).withLock {
            appDatabase.withTransaction {
                val now = System.currentTimeMillis()
                val auditId = UUID.randomUUID().toString()
                val cleanMachine = machineName.trim().ifBlank { reconciliation.machineName }
                val audit = PaperAuditEntity(
                    id = auditId,
                    businessId = businessId,
                    branchId = branchId,
                    action = "MACHINE_METER_CHECK",
                    entityType = "STATIONERY_MACHINE",
                    entityId = cleanMachine,
                    actorUid = actorUid,
                    actorName = actorName,
                    beforeSummary = "$cleanMachine meter ${reconciliation.startCounter} -> ${reconciliation.endCounter} (jam/test=${reconciliation.testOrJamSheets})",
                    afterSummary = "Net=${reconciliation.netExpectedImpressions}, Cashier=${reconciliation.cashierRecordedImpressions}, Variance=${reconciliation.varianceImpressions}, LeakageMinor=${reconciliation.estimatedLeakageMinor}, Status=${reconciliation.status.name}",
                    reason = notes.trim().ifBlank { reconciliation.status.labelEn },
                    createdEpochMs = now
                )
                paperDao.insertAuditLog(audit)
                queuePaperOutbox(
                    businessId = businessId,
                    branchId = branchId,
                    eventType = "PAPER_METER_RECONCILED",
                    correlationId = auditId,
                    payload = JSONObject().apply {
                        put("auditId", auditId)
                        put("machineName", cleanMachine)
                        put("startCounter", reconciliation.startCounter)
                        put("endCounter", reconciliation.endCounter)
                        put("testOrJamSheets", reconciliation.testOrJamSheets)
                        put("netExpectedImpressions", reconciliation.netExpectedImpressions)
                        put("cashierRecordedImpressions", reconciliation.cashierRecordedImpressions)
                        put("varianceImpressions", reconciliation.varianceImpressions)
                        put("chargePerImpressionMinor", reconciliation.chargePerImpressionMinor)
                        put("estimatedLeakageMinor", reconciliation.estimatedLeakageMinor)
                        put("status", reconciliation.status.name)
                        put("notes", notes.trim())
                    },
                    now = now
                )
                audit
            }
        }
    }

    private suspend fun queuePaperOutbox(
        businessId: String,
        branchId: String,
        eventType: String,
        correlationId: String,
        payload: JSONObject,
        now: Long
    ) {
        outboxEventDao.upsert(
            OutboxEventEntity(
                id = UUID.randomUUID().toString(),
                businessId = businessId,
                branchId = branchId,
                eventType = eventType,
                correlationId = correlationId,
                payloadVersion = 1,
                payloadJson = payload.toString(),
                status = OfflineSyncStates.QUEUED,
                retryCount = 0,
                lastError = "",
                createdEpochMs = now,
                nextAttemptEpochMs = now
            )
        )
    }

    private fun PaperLotEntity.toSnapshot() = PaperLotSnapshot(
        id = id,
        productId = productId,
        lotNumber = lotNumber,
        purchasedSheets = purchasedSheets,
        remainingSheets = remainingSheets,
        consumedSheets = consumedSheets,
        wastedSheets = wastedSheets,
        totalCostMinor = totalCostMinor,
        purchaseDateEpochMs = purchaseDateEpochMs,
        expiryOrReviewEpochMs = expiryOrReviewEpochMs,
        status = PaperLotStatus.fromRaw(status),
        stockPurpose = PaperStockPurpose.fromRaw(stockPurpose)
    )
}

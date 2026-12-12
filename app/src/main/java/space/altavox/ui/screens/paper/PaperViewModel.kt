package space.altavox.ui.screens.paper

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.local.OfficeUsageEntity
import space.altavox.data.local.PaperAllocationEntity
import space.altavox.data.local.PaperAuditEntity
import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperMovementEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.PaperRepository
import space.altavox.data.local.PaperSettingsEntity
import space.altavox.domain.paper.MachineMeterReconciliation
import space.altavox.domain.paper.OfficeUsageCategory
import space.altavox.domain.paper.PaperAlert
import space.altavox.domain.paper.PaperAllocationStrategy
import space.altavox.domain.paper.PaperAnalyticsEngine
import space.altavox.domain.paper.PaperConsumptionType
import space.altavox.domain.paper.PaperCostReportFilter
import space.altavox.domain.paper.PaperCostingPolicy
import space.altavox.domain.paper.PaperDashboardMetrics
import space.altavox.domain.paper.PaperExhaustionForecast
import space.altavox.domain.paper.PaperReportEngine
import space.altavox.domain.paper.PaperReportTable
import space.altavox.domain.paper.PaperReportType
import space.altavox.domain.paper.PaperStockPurpose
import space.altavox.domain.paper.PaperUnit
import space.altavox.domain.paper.PrintSides
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

data class PaperWorkspaceUiState(
    val businessId: String = "",
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val products: List<PaperProductEntity> = emptyList(),
    val lots: List<PaperLotEntity> = emptyList(),
    val movements: List<PaperMovementEntity> = emptyList(),
    val consumptions: List<PaperConsumptionEntity> = emptyList(),
    val allocations: List<PaperAllocationEntity> = emptyList(),
    val officeUsages: List<OfficeUsageEntity> = emptyList(),
    val auditLogs: List<PaperAuditEntity> = emptyList(),
    val settings: PaperSettingsEntity? = null,
    val metrics: PaperDashboardMetrics = PaperDashboardMetrics(),
    val alerts: List<PaperAlert> = emptyList(),
    val forecasts: List<PaperExhaustionForecast> = emptyList(),
    val pagedMovements: List<PaperMovementEntity> = emptyList(),
    val pagedAuditLogs: List<PaperAuditEntity> = emptyList(),
    val movementsLimit: Int = 50,
    val auditLimit: Int = 50,
    val feedbackMessage: String? = null,
    val isErrorFeedback: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PaperViewModel @Inject constructor(
    private val paperRepository: PaperRepository
) : ViewModel() {

    private val activeBusinessId = MutableStateFlow("")
    private val actionState = MutableStateFlow(PaperActionMeta())
    /** Synchronous admission gate: rapid double taps must not launch two stock mutations. */
    private val mutationInFlight = AtomicBoolean(false)

    private data class PaperActionMeta(
        val isBusy: Boolean = false,
        val movementsLimit: Int = 50,
        val auditLimit: Int = 50,
        val feedbackMessage: String? = null,
        val isErrorFeedback: Boolean = false
    )

    private data class CorePaperStreams(
        val products: List<PaperProductEntity> = emptyList(),
        val lots: List<PaperLotEntity> = emptyList(),
        val movements: List<PaperMovementEntity> = emptyList(),
        val consumptions: List<PaperConsumptionEntity> = emptyList(),
        val allocations: List<PaperAllocationEntity> = emptyList()
    )

    private data class SecondaryPaperStreams(
        val officeUsages: List<OfficeUsageEntity> = emptyList(),
        val auditLogs: List<PaperAuditEntity> = emptyList(),
        val settings: PaperSettingsEntity? = null
    )

    private fun <T> safePaperFlow(fallback: T, block: () -> Flow<T>): Flow<T> =
        block().catch { error ->
            if (error is CancellationException) throw error
            Log.w("PaperViewModel", "Paper Room stream error", error)
            emit(fallback)
        }

    val uiState: StateFlow<PaperWorkspaceUiState> = activeBusinessId.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(PaperWorkspaceUiState())
        } else {
            val coreFlow = combine(
                safePaperFlow(emptyList()) { paperRepository.observeProducts(bizId) },
                safePaperFlow(emptyList()) { paperRepository.observeLots(bizId) },
                safePaperFlow(emptyList()) { paperRepository.observeRecentMovements(bizId) },
                safePaperFlow(emptyList()) { paperRepository.observeRecentConsumptions(bizId) },
                safePaperFlow(emptyList()) { paperRepository.observeRecentAllocations(bizId) }
            ) { products, lots, movements, consumptions, allocations ->
                CorePaperStreams(products, lots, movements, consumptions, allocations)
            }
            val secFlow = combine(
                safePaperFlow(emptyList()) { paperRepository.observeOfficeUsage(bizId) },
                safePaperFlow(emptyList()) { paperRepository.observeRecentAuditLogs(bizId) },
                safePaperFlow<PaperSettingsEntity?>(null) { paperRepository.observeSettings(bizId) }
            ) { office, audits, settings ->
                SecondaryPaperStreams(office, audits, settings)
            }
            combine(coreFlow, secFlow, actionState) { core, sec, meta ->
                val metrics = PaperReportEngine.computeDashboardMetrics(
                    products = core.products,
                    lots = core.lots,
                    consumptions = core.consumptions,
                    settings = sec.settings
                )
                val alerts = PaperReportEngine.evaluateAlerts(
                    products = core.products,
                    lots = core.lots,
                    consumptions = core.consumptions,
                    auditLogs = sec.auditLogs,
                    settings = sec.settings
                )
                val forecasts = core.products.filter { it.isActive }.map { product ->
                    PaperAnalyticsEngine.buildForecastForProduct(
                        product = product,
                        lots = core.lots.filter { it.productId == product.id },
                        consumptions = core.consumptions.filter { it.productId == product.id }
                    )
                }
                PaperWorkspaceUiState(
                    businessId = bizId,
                    isLoading = false,
                    isBusy = meta.isBusy,
                    products = core.products,
                    lots = core.lots,
                    movements = core.movements,
                    consumptions = core.consumptions,
                    allocations = core.allocations,
                    officeUsages = sec.officeUsages,
                    auditLogs = sec.auditLogs,
                    settings = sec.settings ?: PaperSettingsEntity(businessId = bizId),
                    metrics = metrics,
                    alerts = alerts,
                    forecasts = forecasts,
                    pagedMovements = core.movements.take(meta.movementsLimit),
                    pagedAuditLogs = sec.auditLogs.take(meta.auditLimit),
                    movementsLimit = meta.movementsLimit,
                    auditLimit = meta.auditLimit,
                    feedbackMessage = meta.feedbackMessage,
                    isErrorFeedback = meta.isErrorFeedback
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), PaperWorkspaceUiState(isLoading = true))

    fun bindBusiness(businessId: String) {
        if (businessId.isNotBlank() && activeBusinessId.value != businessId) {
            activeBusinessId.value = businessId
        }
    }

    fun clearFeedback() {
        actionState.update { it.copy(feedbackMessage = null, isErrorFeedback = false) }
    }

    fun loadMoreMovements() {
        actionState.update { it.copy(movementsLimit = it.movementsLimit + 50) }
    }

    fun loadMoreAuditLogs() {
        actionState.update { it.copy(auditLimit = it.auditLimit + 50) }
    }

    fun buildReport(
        reportType: PaperReportType,
        filter: PaperCostReportFilter,
        currency: String,
        canViewCosts: Boolean
    ): PaperReportTable {
        val s = uiState.value
        return PaperReportEngine.buildReport(
            reportType = reportType,
            products = s.products,
            lots = s.lots,
            movements = s.movements,
            consumptions = s.consumptions,
            officeUsages = s.officeUsages,
            filter = filter,
            currency = currency,
            canViewCosts = canViewCosts
        )
    }

    fun upsertProduct(
        businessId: String,
        branchId: String,
        existingId: String?,
        name: String,
        paperSize: String,
        gsmWeight: Int,
        paperType: String,
        brand: String,
        color: String,
        sku: String,
        barcode: String,
        sheetsPerReam: Int,
        sheetsPerBox: Int,
        defaultUnit: PaperUnit,
        reorderThresholdSheets: Long,
        criticalThresholdSheets: Long,
        actorUid: String,
        actorName: String,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Paper product saved.") {
            paperRepository.upsertProduct(
                businessId = businessId,
                branchId = branchId,
                existingId = existingId,
                name = name,
                paperSize = paperSize,
                gsmWeight = gsmWeight,
                paperType = paperType,
                brand = brand,
                color = color,
                sku = sku,
                barcode = barcode,
                sheetsPerReam = sheetsPerReam,
                sheetsPerBox = sheetsPerBox,
                defaultUnit = defaultUnit,
                reorderThresholdSheets = reorderThresholdSheets,
                criticalThresholdSheets = criticalThresholdSheets,
                actorUid = actorUid,
                actorName = actorName
            ).getOrThrow()
            onSuccess()
        }
    }

    fun recordPurchase(
        businessId: String,
        branchId: String,
        productId: String,
        quantity: Long,
        unit: PaperUnit,
        totalCostMinor: Long,
        supplierName: String,
        invoiceNumber: String,
        lotNumberInput: String,
        storageLocation: String,
        notes: String,
        paidOnCredit: Boolean,
        actorUid: String,
        actorName: String,
        stockPurpose: String = "LEGACY_UNCLASSIFIED",
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Paper purchase recorded & lot created.") {
            paperRepository.recordPurchase(
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                quantity = quantity,
                unit = unit,
                totalCostMinor = totalCostMinor,
                supplierName = supplierName,
                invoiceNumber = invoiceNumber,
                lotNumberInput = lotNumberInput,
                stockPurpose = stockPurpose,
                storageLocation = storageLocation,
                notes = notes,
                paidOnCredit = paidOnCredit,
                actorUid = actorUid,
                actorName = actorName
            ).getOrThrow()
            onSuccess()
        }
    }

    fun recordConsumption(
        businessId: String,
        branchId: String,
        productId: String,
        consumptionType: PaperConsumptionType,
        originalPages: Long,
        copyCount: Long,
        printSides: PrintSides,
        pagesPerSheet: Int,
        wastedSheets: Long,
        operatorConfirmedActualSheets: Long?,
        revenueMinor: Long,
        allocationStrategy: PaperAllocationStrategy?,
        specificLotId: String,
        customerName: String,
        notes: String,
        actorUid: String,
        actorName: String,
        serviceOrderId: String = "",
        jobNumberInput: String = "",
        idempotencyKey: String = UUID.randomUUID().toString(),
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Paper consumption recorded.") {
            val outcome = paperRepository.recordConsumption(
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                consumptionType = consumptionType,
                originalPages = originalPages,
                copyCount = copyCount,
                printSides = printSides,
                pagesPerSheet = pagesPerSheet,
                wastedSheets = wastedSheets,
                operatorConfirmedActualSheets = operatorConfirmedActualSheets,
                revenueMinor = revenueMinor,
                allocationStrategyOverride = allocationStrategy,
                specificLotId = specificLotId,
                serviceOrderId = serviceOrderId,
                jobNumberInput = jobNumberInput,
                idempotencyKey = idempotencyKey,
                customerName = customerName,
                notes = notes,
                actorUid = actorUid,
                actorName = actorName
            ).getOrThrow()
            onSuccess()
            if (outcome.deduplicated) {
                "This paper job was already recorded; no additional stock was deducted."
            } else {
                val base = "Deducted ${outcome.consumption.actualSheetsConsumed} sheets (${outcome.allocations.size} lot(s))."
                val notice = outcome.purposeNotice
                if (notice != null && notice.warnsSaleStockUsed) {
                    "$base Note: ${notice.saleStockSheets} sheet(s) came from For Sale stock."
                } else {
                    base
                }
            }
        }
    }

    fun recordOfficeUsage(
        businessId: String,
        branchId: String,
        productId: String,
        sheetsUsed: Long,
        category: OfficeUsageCategory,
        department: String,
        employeeUid: String,
        employeeName: String,
        reason: String,
        notes: String,
        specificLotId: String,
        canApproveDirectly: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Internal office paper usage recorded (zero revenue).") {
            val usage = paperRepository.recordOfficeUsage(
                businessId = businessId,
                branchId = branchId,
                productId = productId,
                sheetsUsed = sheetsUsed,
                category = category,
                department = department,
                employeeUid = employeeUid,
                employeeName = employeeName,
                reason = reason,
                notes = notes,
                specificLotId = specificLotId,
                canApproveDirectly = canApproveDirectly
            ).getOrThrow()
            onSuccess()
            "Office usage logged: ${usage.sheetsUsed} sheets (${usage.approvalStatus})."
        }
    }

    fun approveOfficeUsage(
        businessId: String,
        branchId: String,
        usageId: String,
        approverUid: String,
        approverName: String
    ) {
        runMutation("Office paper usage approved.") {
            paperRepository.approveOfficeUsage(businessId, branchId, usageId, approverUid, approverName).getOrThrow()
        }
    }

    fun adjustLotStock(
        businessId: String,
        branchId: String,
        lotId: String,
        sheetDelta: Long,
        reason: String,
        actorUid: String,
        actorName: String,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Paper stock adjusted.") {
            paperRepository.adjustLotStock(
                businessId = businessId,
                branchId = branchId,
                lotId = lotId,
                sheetDelta = sheetDelta,
                reason = reason,
                actorUid = actorUid,
                actorName = actorName
            ).getOrThrow()
            onSuccess()
        }
    }

    fun markLotExhausted(
        businessId: String,
        branchId: String,
        lotId: String,
        reason: String,
        actorUid: String,
        actorName: String,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Lot marked exhausted.") {
            paperRepository.markLotExhaustedManually(businessId, branchId, lotId, reason, actorUid, actorName).getOrThrow()
            onSuccess()
        }
    }

    fun reclassifyLotPurpose(
        businessId: String,
        branchId: String,
        lotId: String,
        newPurpose: PaperStockPurpose,
        reason: String,
        actorUid: String,
        actorName: String,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Lot stock purpose updated to ${newPurpose.label}.") {
            paperRepository.reclassifyLotPurpose(
                businessId = businessId,
                branchId = branchId,
                lotId = lotId,
                newPurpose = newPurpose,
                reason = reason,
                actorUid = actorUid,
                actorName = actorName
            ).getOrThrow()
            onSuccess()
            "Lot classified as ${newPurpose.label}."
        }
    }

    fun reverseConsumption(
        businessId: String,
        branchId: String,
        consumptionId: String,
        reason: String,
        actorUid: String,
        actorName: String,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Consumption reversed and lot balance restored.") {
            paperRepository.reverseConsumption(businessId, branchId, consumptionId, reason, actorUid, actorName).getOrThrow()
            onSuccess()
        }
    }

    fun saveSettings(
        settings: PaperSettingsEntity,
        actorUid: String,
        actorName: String
    ) {
        runMutation("Paper & ream settings saved.") {
            paperRepository.saveSettings(settings, actorUid, actorName).getOrThrow()
        }
    }

    fun recordMachineMeterCheck(
        businessId: String,
        branchId: String,
        machineName: String,
        reconciliation: MachineMeterReconciliation,
        notes: String,
        actorUid: String,
        actorName: String,
        onSuccess: () -> Unit = {}
    ) {
        runMutation("Machine meter reconciliation logged.") {
            paperRepository.recordMachineMeterCheck(
                businessId = businessId,
                branchId = branchId,
                machineName = machineName,
                reconciliation = reconciliation,
                notes = notes,
                actorUid = actorUid,
                actorName = actorName
            ).getOrThrow()
            onSuccess()
            "Meter logged: ${reconciliation.machineName} (variance ${reconciliation.varianceImpressions})"
        }
    }

    private fun runMutation(defaultSuccessMessage: String, block: suspend () -> Any?) {
        if (!mutationInFlight.compareAndSet(false, true)) {
            actionState.update {
                it.copy(
                    feedbackMessage = "Another paper operation is already running. Wait for it to finish.",
                    isErrorFeedback = true
                )
            }
            return
        }
        viewModelScope.launch {
            actionState.update { it.copy(isBusy = true, feedbackMessage = null, isErrorFeedback = false) }
            try {
                runCatching { block() }
                    .onSuccess { res ->
                        val msg = (res as? String)?.takeIf { it.isNotBlank() } ?: defaultSuccessMessage
                        actionState.update { it.copy(isBusy = false, feedbackMessage = msg, isErrorFeedback = false) }
                    }
                    .onFailure { err ->
                        actionState.update {
                            it.copy(
                                isBusy = false,
                                feedbackMessage = err.message ?: "Operation failed.",
                                isErrorFeedback = true
                            )
                        }
                    }
            } finally {
                mutationInFlight.set(false)
                actionState.update { it.copy(isBusy = false) }
            }
        }
    }
}

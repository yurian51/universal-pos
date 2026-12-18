package space.altavox.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import space.altavox.data.catalog.CatalogImageProcessor
import space.altavox.data.export.FirestoreDataExportService
import space.altavox.data.export.FirestoreExportSummary
import space.altavox.data.backup.BackupEntityModule
import space.altavox.data.backup.WorkspaceBackupPreview
import space.altavox.data.local.CachedCustomerEntity
import space.altavox.data.local.CachedProductEntity
import space.altavox.data.local.CachedStockTransferEntity
import space.altavox.data.local.CatalogImageJobEntity
import space.altavox.data.local.CatalogImageJobTypes
import space.altavox.data.local.OfflineExpenseQueueEntity
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.ParkedCartEntity
import space.altavox.data.local.ServiceOrderDao
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.data.local.PaperRepository
import space.altavox.data.local.Product as LocalProduct
import space.altavox.data.local.ProductDao
import space.altavox.data.remote.PosRepository
import space.altavox.data.remote.SaleSubmissionResult
import space.altavox.data.remote.TenantDiagnosticsSummary
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.catalog.CatalogImageDiagnostic
import space.altavox.domain.catalog.CatalogImageDiagnosticException
import space.altavox.domain.catalog.CatalogImageErrorCode
import space.altavox.domain.catalog.CatalogImageSaveOutcome
import space.altavox.domain.catalog.ProductImageState
import space.altavox.domain.catalog.StagedCatalogImage
import space.altavox.ui.components.CatalogImageUtils
import space.altavox.ui.export.ExportReportSelection
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import space.altavox.domain.engines.CommerceIdentityEngine
import space.altavox.domain.ai.AiOrchestrator
import space.altavox.domain.engines.ScannedCodeKind
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BulkPriceAdjustmentEngine
import space.altavox.domain.finance.ExpenseImportCandidate
import space.altavox.domain.finance.ExpenseImportValidationEngine
import space.altavox.domain.inventory.ProductImportValidationEngine
import space.altavox.domain.finance.BalanceSheetSummary
import space.altavox.domain.finance.CartItem
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.finance.PhoneNormalizer
import space.altavox.domain.finance.PromoCodeValidation
import space.altavox.domain.finance.SaleTotals
import space.altavox.domain.finance.TrialBalanceRow
import space.altavox.domain.finance.SplitPaymentEntry
import space.altavox.domain.finance.TaxCalculationType
import space.altavox.domain.model.AppReleaseInfo
import space.altavox.domain.model.AuditLog
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessInvitation
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.RepeatVisitCoupon
import space.altavox.domain.model.DiningTable
import space.altavox.domain.model.Expense
import space.altavox.domain.model.GlobalAnnouncement
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.PosLocalization
import space.altavox.domain.model.PosNotification
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.PosStrings
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.ReturnLineItem
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.StockTransferLine
import space.altavox.domain.model.StockTransferRequest
import space.altavox.domain.model.StockTransferStatus
import space.altavox.domain.model.StoreOrder
import space.altavox.domain.model.ServiceOrder
import space.altavox.domain.inventory.ServiceOrderEngine
import space.altavox.domain.paper.PaperConsumptionType
import space.altavox.domain.paper.PrintSides
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.UserDirectoryEntry
import space.altavox.domain.model.UserProfile
import space.altavox.domain.model.Warehouse
import space.altavox.domain.settings.InvoiceTemplateDefinition
import space.altavox.domain.settings.IntegrationConnection
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.remote.PlatformAdminSession
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.TimeZone

data class DailyChartPoint(
    val label: String,
    val salesMinor: Long,
    val profitMinor: Long,
    val txCount: Int = 0,
    val fullDateLabel: String = label
)
data class BranchMetric(val branchId: String, val branchName: String, val salesMinor: Long, val txCount: Int)
data class TopProductMetric(val name: String, val qtySold: Long, val revenueMinor: Long)

object DashboardTrendCalculator {
    private val VALID_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED")

    fun buildDailyTrend(
        sales: List<Sale>,
        days: Int,
        tz: TimeZone,
        nowMillis: Long = System.currentTimeMillis(),
        refunds: List<RefundRecord> = emptyList()
    ): List<DailyChartPoint> {
        val safeDays = days.coerceIn(1, 90)
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val shortFmt = SimpleDateFormat("dd/MM", Locale.US).apply { timeZone = tz }
        val fullFmt = SimpleDateFormat("EEE, dd MMM", Locale.US).apply { timeZone = tz }

        data class Bucket(val shortLabel: String, val fullLabel: String, var sales: Long = 0L, var profit: Long = 0L, var count: Int = 0)
        val buckets = linkedMapOf<String, Bucket>()
        for (offset in (safeDays - 1) downTo 0) {
            val cal = Calendar.getInstance(tz).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val dt = cal.time
            buckets[keyFmt.format(dt)] = Bucket(
                shortLabel = shortFmt.format(dt),
                fullLabel = fullFmt.format(dt)
            )
        }

        for (sale in sales) {
            if (sale.status !in VALID_STATUSES) continue
            val saleDate = sale.createdAt?.toDate() ?: continue
            val bucket = buckets[keyFmt.format(saleDate)] ?: continue
            val netSale = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            val profitGain = PosCalculator.grossProfit(
                sale.totalMinor,
                sale.costOfGoodsMinor,
                sale.refundedMinor,
                PosCalculator.cogsReturnedMinor(refunds, setOf(sale.id))
            )
            bucket.sales += netSale
            bucket.profit += profitGain
            bucket.count += 1
        }

        return buckets.values.map { b ->
            DailyChartPoint(
                label = b.shortLabel,
                salesMinor = b.sales,
                profitMinor = b.profit,
                txCount = b.count,
                fullDateLabel = b.fullLabel
            )
        }
    }
}

data class DashboardMetrics(
    val todaySalesMinor: Long = 0L,
    val monthSalesMinor: Long = 0L,
    val prevMonthSalesMinor: Long = 0L,
    val momGrowthPercent: Double = 0.0,
    val grossProfitMinor: Long = 0L,
    val netProfitMinor: Long = 0L,
    val totalExpensesMinor: Long = 0L,
    val monthExpensesTotalMinor: Long = 0L,
    val monthExpensesByCategory: List<Pair<String, Long>> = emptyList(),
    val receivablesMinor: Long = 0L,
    val payablesMinor: Long = 0L,
    val transactionCount: Int = 0,
    val todayTransactionCount: Int = 0,
    val inventoryValuationMinor: Long = 0L,
    val lowStockProducts: List<Product> = emptyList(),
    val outOfStockProducts: List<Product> = emptyList(),
    val topProducts: List<TopProductMetric> = emptyList(),
    val branchPerformance: List<BranchMetric> = emptyList(),
  val sevenDayTrend: List<DailyChartPoint> = emptyList(),
  val thirtyDayTrend: List<DailyChartPoint> = emptyList(),
  val yesterdaySalesMinor: Long = 0L,
  val yesterdayTransactionCount: Int = 0,
  val todayAverageBasketMinor: Long = 0L,
  val hourlySalesToday: List<Long> = List(24) { 0L },
  val peakHourToday: Int = -1,
  val paymentMixThisMonth: List<Pair<String, Int>> = emptyList(),
  val topCustomersThisMonth: List<Pair<String, Long>> = emptyList(),
  val overdueCreditSalesCount: Int = 0,
  val thisWeekSalesMinor: Long = 0L,
  val prevWeekSalesMinor: Long = 0L,
  val thisWeekTransactionCount: Int = 0,
  val prevWeekTransactionCount: Int = 0,
  val slowMovingProducts: List<Product> = emptyList(),
  val slowMovingValueMinor: Long = 0L,
  val slowMovingCount: Int = 0
  )

data class PosLocalState(
    val isBootstrapping: Boolean = true,
    val isPlatformAdmin: Boolean = false,
    val isAdminCopilotBusy: Boolean = false,
    val adminCopilotResponse: String = "",
    val adminCopilotError: String? = null,
    val userProfile: UserProfile? = null,
    val personalBusinessId: String = "",
    val activeBusinessId: String = "",
    val activeBranchId: String = "",
    val tenantDiagnostics: Map<String, TenantDiagnosticsSummary> = emptyMap(),
    val inspectingDiagnosticsBusinessId: String? = null,
    val language: String = "en",
    val isOfflineMode: Boolean = false,
    val isDashboardRefreshing: Boolean = false,
    val isSyncingQueue: Boolean = false,
    val lastDashboardSyncEpochMs: Long? = null,
    val lastSyncSuccessEpochMs: Long? = null,
    val syncErrorMessage: String? = null,
    val cartItems: List<CartItem> = emptyList(),
    val selectedCustomer: Customer? = null,
    val cartDiscountMinor: Long = 0L,
    val cartDiscountPercent: Int = 0,
    val loyaltyPointsRedeemed: Long = 0L,
    val taxEnabled: Boolean = true,
    val invoicePrefixOverride: String = "",
    val selectedDueDateIso: String = "",
    val selectedAdditionalChargeLabel: String = "",
    val selectedAdditionalChargeMinor: Long = 0L,
    val selectedRoundOffStepMinor: Long? = null,
    val loadedQuotationId: String? = null,
    val sourceSaleDocId: String? = null,
    val sourceStoreOrderId: String? = null,
    val lastCompletedSale: Sale? = null,
    val zeroPriceEditProduct: Product? = null,
    val discountAppliedBy: String = "",
    val appliedPromoCode: String = "",
    val discountSource: String = "NONE",
    val managerPinOverrideAuthorized: Boolean = false,
    val snackbarMessage: String? = null,
    val errorMessage: String? = null
)

data class PosUiState(
    val isBootstrapping: Boolean = true,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val userProfile: UserProfile? = null,
    val isPlatformAdmin: Boolean = false,
    val isAdminCopilotBusy: Boolean = false,
    val adminCopilotResponse: String = "",
    val adminCopilotError: String? = null,
    val crossTenantRulesPending: Boolean = false,
    val personalBusinessId: String = "",
    val tenantDiagnostics: Map<String, TenantDiagnosticsSummary> = emptyMap(),
    val inspectingDiagnosticsBusinessId: String? = null,
    val globalAnnouncements: List<GlobalAnnouncement> = emptyList(),
    val globalAnnouncementReadIds: Set<String> = emptySet(),
    val androidRelease: AppReleaseInfo? = null,
    val platformReleases: List<AppReleaseInfo> = emptyList(),
    val businesses: List<Business> = emptyList(),
    val activeBusiness: Business? = null,
    val branches: List<Branch> = emptyList(),
    val activeBranch: Branch? = null,
    val warehouses: List<Warehouse> = emptyList(),
    val invoiceTemplates: List<InvoiceTemplateDefinition> = emptyList(),
    val integrationConnections: List<IntegrationConnection> = emptyList(),
    val members: List<BusinessMember> = emptyList(),
    val activeMember: BusinessMember? = null,
    val products: List<Product> = emptyList(),
    val cachedProducts: List<CachedProductEntity> = emptyList(),
    val catalogImageJobs: List<CatalogImageJobEntity> = emptyList(),
    val pendingImagePathsByProductId: Map<String, String> = emptyMap(),
    val stockMovements: List<StockMovement> = emptyList(),
    val stockTransfers: List<StockTransferRequest> = emptyList(),
    val pendingOfflineTransferCount: Int = 0,
    val customers: List<Customer> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val purchases: List<PurchaseOrder> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val refunds: List<RefundRecord> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val cashSessions: List<CashSession> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val ledgerAccounts: List<LedgerAccount> = emptyList(),
    val journalEntries: List<JournalEntry> = emptyList(),
    val trialBalance: List<TrialBalanceRow> = emptyList(),
    val balanceSheet: BalanceSheetSummary = AccountingEngine.computeBalanceSheet(emptyList()),
    val diningTables: List<DiningTable> = emptyList(),
    val notifications: List<PosNotification> = emptyList(),
    val offlineQueue: List<OfflineSaleQueueEntity> = emptyList(),
    val offlineExpenses: List<OfflineExpenseQueueEntity> = emptyList(),
    val parkedCarts: List<ParkedCartEntity> = emptyList(),
    val isOfflineMode: Boolean = false,
    val isDashboardRefreshing: Boolean = false,
    val isSyncingQueue: Boolean = false,
    val lastDashboardSyncEpochMs: Long? = null,
    val lastSyncSuccessEpochMs: Long? = null,
    val syncErrorMessage: String? = null,
    val language: String = "en",
    val strings: PosStrings = PosLocalization.english,
    val cartItems: List<CartItem> = emptyList(),
    val selectedCustomer: Customer? = null,
    val cartDiscountMinor: Long = 0L,
    val cartDiscountPercent: Int = 0,
    val loyaltyPointsRedeemed: Long = 0L,
    val taxEnabled: Boolean = true,
    val invoicePrefixOverride: String = "",
    val selectedDueDateIso: String = "",
    val selectedAdditionalChargeLabel: String = "",
    val selectedAdditionalChargeMinor: Long = 0L,
    val selectedRoundOffStepMinor: Long? = null,
    val sourceSaleDocId: String? = null,
    val sourceStoreOrderId: String? = null,
    val cartTotals: SaleTotals = PosCalculator.calculateSaleTotals(emptyList()),
    val lastCompletedSale: Sale? = null,
    val zeroPriceEditProduct: Product? = null,
    val discountAppliedBy: String = "",
    val appliedPromoCode: String = "",
    val discountSource: String = "NONE",
    val managerPinOverrideAuthorized: Boolean = false,
    val incomingInvitations: List<BusinessInvitation> = emptyList(),
    val dashboard: DashboardMetrics = DashboardMetrics()
) {
    fun hasPermission(permission: PosPermission): Boolean {
        if (isPlatformAdmin) return true
        if (activeMember != null) return RolePermissionMatrix.hasPermission(activeMember, permission)
        if (activeBusiness != null && activeBusiness.ownerId == userProfile?.userId) {
            return permission != PosPermission.SMS_MANAGE_RESELLER
        }
        return false
    }

    val openCashSession: CashSession?
        get() = cashSessions.firstOrNull {
            it.status == "OPEN" && (activeBranch == null || it.branchId == activeBranch.id)
        }

    val quotations: List<Sale>
        get() = sales.filter { it.status == "QUOTATION" }

    val isInspectingExternalTenant: Boolean
        get() {
            val uid = userProfile?.userId.orEmpty()
            val biz = activeBusiness ?: return false
            if (!isPlatformAdmin || uid.isBlank()) return false
            return biz.ownerId != uid && uid !in biz.memberUids
        }
}

private data class CoreBusinessData(
    val branches: List<Branch> = emptyList(),
    val warehouses: List<Warehouse> = emptyList(),
    val invoiceTemplates: List<InvoiceTemplateDefinition> = emptyList(),
    val integrationConnections: List<IntegrationConnection> = emptyList(),
    val members: List<BusinessMember> = emptyList(),
    val products: List<Product> = emptyList(),
    val remoteProductsLoaded: Boolean = false,
    val cachedProducts: List<CachedProductEntity> = emptyList(),
    val catalogImageJobs: List<CatalogImageJobEntity> = emptyList()
)

private data class PlatformUiData(
    val businesses: List<Business> = emptyList(),
    val announcements: List<GlobalAnnouncement> = emptyList(),
    val readAnnouncementIds: Set<String> = emptySet(),
    val crossTenantRulesPending: Boolean = false,
    val androidRelease: AppReleaseInfo? = null,
    val platformReleases: List<AppReleaseInfo> = emptyList(),
    val incomingInvitations: List<BusinessInvitation> = emptyList()
)

private data class LedgerBusinessData(
    val stockMovements: List<StockMovement> = emptyList(),
    val stockTransfers: List<StockTransferRequest>? = null,
    val cachedStockTransfers: List<CachedStockTransferEntity> = emptyList(),
    val customers: List<Customer> = emptyList(),
    val cachedCustomers: List<CachedCustomerEntity> = emptyList(),
    val suppliers: List<Supplier> = emptyList(),
    val purchases: List<PurchaseOrder> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val payments: List<PaymentRecord> = emptyList(),
    val refunds: List<RefundRecord> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val cashSessions: List<CashSession> = emptyList(),
    val auditLogs: List<AuditLog> = emptyList(),
    val ledgerAccounts: List<LedgerAccount> = emptyList(),
    val journalEntries: List<JournalEntry> = emptyList(),
    val diningTables: List<DiningTable> = emptyList(),
    val offlineQueue: List<OfflineSaleQueueEntity> = emptyList(),
    val offlineExpenses: List<OfflineExpenseQueueEntity> = emptyList(),
    val parkedCarts: List<ParkedCartEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = PosViewModel.Factory::class)
class PosViewModel @AssistedInject constructor(
    private val repository: PosRepository,
    private val productDao: ProductDao,
    private val serviceOrderDao: ServiceOrderDao,
    private val paperRepository: PaperRepository,
    private val firestoreExportService: FirestoreDataExportService,
    @ApplicationContext private val appContext: Context,
    @Assisted("currentUserId") private val currentUserId: String,
    @Assisted("userDisplayName") private val userDisplayName: String,
    @Assisted("userEmail") private val userEmail: String
) : ViewModel() {

    private val adminAiOrchestrator = AiOrchestrator()

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("currentUserId") currentUserId: String,
            @Assisted("userDisplayName") userDisplayName: String,
            @Assisted("userEmail") userEmail: String
        ): PosViewModel
    }

    val localProducts: StateFlow<List<LocalProduct>> = productDao.observeAll()
        .catch { error ->
            Log.w(TAG, "Local product Room stream error", error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val localState = MutableStateFlow(PosLocalState())
    private val activeBizIdFlow = MutableStateFlow("")
    private val platformAnnouncementsAndInvitesFlow = combine(
        safeRepoFlow(emptyList()) { repository.observeGlobalAnnouncements() },
        safeRepoFlow(emptyList()) { repository.observeGlobalAnnouncementReadIds() },
        repository.crossTenantRulesPending,
        safeRepoFlow<AppReleaseInfo?>(null) { repository.observeAndroidReleaseManifest() },
        safeRepoFlow(emptyList()) { repository.staffGovernanceRepo.observeIncomingInvitations(userEmail) }
    ) { announcements, readIds, rulesPending, androidRelease, incomingInvites ->
        PlatformUiData(
            announcements = announcements,
            readAnnouncementIds = readIds.toSet(),
            crossTenantRulesPending = rulesPending,
            androidRelease = androidRelease,
            incomingInvitations = incomingInvites.filter { it.status == "PENDING" }
        )
    }
    private val platformUiDataFlow = combine(
        safeRepoFlow(emptyList(), reportToGlobalError = true) { repository.observeBusinesses() },
        safeRepoFlow(emptyList()) { repository.observePlatformReleases() },
        platformAnnouncementsAndInvitesFlow
    ) { businesses, platformReleases, rest ->
        rest.copy(businesses = businesses, platformReleases = platformReleases)
    }
    val serviceOrders: StateFlow<List<ServiceOrderEntity>> = activeBizIdFlow
        .flatMapLatest { businessId ->
            if (businessId.isBlank()) flowOf(emptyList())
            else serviceOrderDao.observeForBusiness(businessId).catch { error ->
                Log.w(TAG, "Service order Room stream error", error)
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    fun createServiceOrder(
        serviceProductId: String,
        serviceName: String,
        serviceCategory: String,
        customerName: String,
        customerPhone: String,
        quantity: Long,
        unit: String,
        paperSize: String,
        paperType: String,
        printSides: String,
        colourMode: String,
        pageCount: Long,
        copyCount: Long,
        finishing: String,
        dueDateIso: String,
        eventDateIso: String,
        designNotes: String,
        customerInstructions: String,
        quotedAmountMinor: Long,
        depositAmountMinor: Long
    ) {
        val business = uiState.value.activeBusiness ?: return
        val order = ServiceOrder(
            id = UUID.randomUUID().toString(),
            businessId = business.id,
            branchId = uiState.value.activeBranch?.id?.takeIf { it.isNotBlank() }
                ?: uiState.value.branches.firstOrNull()?.id
                ?: "main",
            orderNumber = "JOB-${System.currentTimeMillis()}",
            customerName = customerName.trim(),
            customerPhone = customerPhone.trim(),
            serviceProductId = serviceProductId,
            serviceName = serviceName,
            serviceCategory = serviceCategory,
            quantity = quantity,
            unit = unit,
            paperSize = paperSize,
            paperType = paperType,
            printSides = printSides,
            colourMode = colourMode,
            pageCount = pageCount,
            copyCount = copyCount,
            finishing = finishing.split(",").map { it.trim() }.filter { it.isNotBlank() },
            dueDateIso = dueDateIso,
            eventDateIso = eventDateIso,
            designNotes = designNotes,
            customerInstructions = customerInstructions,
            quotedAmountMinor = quotedAmountMinor,
            depositAmountMinor = depositAmountMinor,
            balanceAmountMinor = quotedAmountMinor - depositAmountMinor
        )
        val validation = ServiceOrderEngine.validate(order)
        if (!validation.isValid) {
            notify(validation.errors.joinToString("; "))
            return
        }
        viewModelScope.launch {
            serviceOrderDao.upsert(
                ServiceOrderEntity(
                    id = order.id, businessId = order.businessId, branchId = order.branchId,
                    orderNumber = order.orderNumber, customerId = order.customerId,
                    customerName = order.customerName, customerPhone = order.customerPhone,
                    serviceProductId = order.serviceProductId, serviceName = order.serviceName,
                    serviceCategory = order.serviceCategory, quantity = order.quantity, unit = order.unit,
                    paperSize = order.paperSize, paperType = order.paperType, printSides = order.printSides,
                    colourMode = order.colourMode, pageCount = order.pageCount, copyCount = order.copyCount,
                    finishingJson = JSONArray(order.finishing).toString(), eventDateIso = order.eventDateIso,
                    dueDateIso = order.dueDateIso, designNotes = order.designNotes,
                    customerInstructions = order.customerInstructions, quotedAmountMinor = order.quotedAmountMinor,
                    depositAmountMinor = order.depositAmountMinor, balanceAmountMinor = order.balanceAmountMinor,
                    status = order.status, statusNote = order.statusNote,
                    createdEpochMs = order.createdEpochMs, updatedEpochMs = order.updatedEpochMs
                )
            )
            notify("Service order ${order.orderNumber} saved locally")
            repository.saveServiceOrder(business, order).onFailure { error ->
                Log.w("PosViewModel", "Service order cloud sync deferred/failed: ${error.message}")
                notify("Order is saved locally; cloud sync needs attention")
            }
        }
    }

    fun updateServiceOrderStatus(order: ServiceOrderEntity, nextStatus: String, note: String = "") {
        val domain = ServiceOrder(
            id = order.id, businessId = order.businessId, branchId = order.branchId,
            orderNumber = order.orderNumber, customerId = order.customerId,
            customerName = order.customerName, customerPhone = order.customerPhone,
            serviceProductId = order.serviceProductId, serviceName = order.serviceName,
            serviceCategory = order.serviceCategory, quantity = order.quantity, unit = order.unit,
            paperSize = order.paperSize, paperType = order.paperType, printSides = order.printSides,
            colourMode = order.colourMode, pageCount = order.pageCount, copyCount = order.copyCount,
            finishing = runCatching { JSONArray(order.finishingJson).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrDefault(emptyList()),
            eventDateIso = order.eventDateIso, dueDateIso = order.dueDateIso,
            designNotes = order.designNotes, customerInstructions = order.customerInstructions,
            quotedAmountMinor = order.quotedAmountMinor, depositAmountMinor = order.depositAmountMinor,
            balanceAmountMinor = order.balanceAmountMinor, status = order.status,
            statusNote = order.statusNote, createdEpochMs = order.createdEpochMs, updatedEpochMs = order.updatedEpochMs
        )
        val next = ServiceOrderEngine.transition(domain, nextStatus, note)
        if (next.isFailure) {
            notify(next.exceptionOrNull()?.message ?: "Invalid status change")
            return
        }
        viewModelScope.launch {
            val updatedAt = System.currentTimeMillis()
            val changed = serviceOrderDao.updateStatus(
                order.id, order.businessId, nextStatus, note, updatedAt
            )
            if (changed == 0) {
                notify("Service order was not found in this business workspace")
                return@launch
            }
            val remoteResult = repository.updateServiceOrderStatus(
                businessId = order.businessId,
                orderId = order.id,
                nextStatus = nextStatus,
                note = note,
                updatedEpochMs = updatedAt
            )
            remoteResult.onFailure { error ->
                Log.w("PosViewModel", "Service order status sync deferred/failed: ${error.message}")
                notify("Status is saved locally; cloud sync needs attention")
            }
        }
    }

    fun recordPaperForServiceOrder(
        order: ServiceOrderEntity,
        paperProductId: String,
        wastedSheets: Long = 0L,
        confirmedSheets: Long? = null
    ) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.PAPER_CONSUMPTION_RECORD)) {
            notify("Permission denied: PAPER_CONSUMPTION_RECORD required")
            return
        }
        val actorUid = state.userProfile?.userId.orEmpty()
        val actorName = state.activeMember?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
        val consumptionType = if (order.serviceCategory.contains("photocopy", ignoreCase = true)) {
            PaperConsumptionType.CUSTOMER_PHOTOCOPY
        } else {
            PaperConsumptionType.CUSTOMER_PRINTING
        }
        viewModelScope.launch {
            paperRepository.recordConsumption(
                businessId = business.id,
                branchId = order.branchId.ifBlank { state.activeBranch?.id ?: "main" },
                productId = paperProductId,
                consumptionType = consumptionType,
                originalPages = order.pageCount.coerceAtLeast(1L),
                copyCount = order.copyCount.coerceAtLeast(1L),
                printSides = PrintSides.fromRaw(order.printSides),
                pagesPerSheet = 1,
                wastedSheets = wastedSheets.coerceAtLeast(0L),
                operatorConfirmedActualSheets = confirmedSheets,
                revenueMinor = order.quotedAmountMinor.coerceAtLeast(0L),
                serviceOrderId = order.id,
                jobNumberInput = order.orderNumber,
                customerName = order.customerName,
                notes = "Linked service order ${order.orderNumber} (${order.serviceName})",
                actorUid = actorUid,
                actorName = actorName,
                idempotencyKey = "SO_${order.id}_$paperProductId"
            ).onSuccess { outcome ->
                if (outcome.deduplicated) {
                    notify("Paper already deducted for order ${order.orderNumber}")
                } else {
                    val base = "Deducted ${outcome.consumption.actualSheetsConsumed} sheets for ${order.orderNumber}."
                    val notice = outcome.purposeNotice
                    if (notice != null && notice.warnsSaleStockUsed) {
                        notify("$base Note: ${notice.saleStockSheets} sheet(s) came from For Sale stock.")
                    } else {
                        notify(base)
                    }
                }
            }.onFailure { err ->
                notify(err.message ?: "Failed to deduct paper for ${order.orderNumber}")
            }
        }
    }

    fun addServiceOrderToPosCart(
        order: ServiceOrderEntity,
        amountOverrideMinor: Long? = null
    ) {
        if (order.status.equals("CANCELLED", ignoreCase = true)) {
            notify("Cancelled order ${order.orderNumber} cannot be added to POS cart.")
            return
        }
        val payableMinor = (amountOverrideMinor ?: order.balanceAmountMinor.takeIf { it > 0L } ?: order.quotedAmountMinor)
            .coerceAtLeast(0L)
        if (payableMinor <= 0L) {
            notify("Order ${order.orderNumber} has no remaining balance to collect.")
            return
        }
        val lineProductId = "SVCORDER_${order.id}"
        localState.update { cur ->
            val alreadyInCart = cur.cartItems.any { it.productId == lineProductId }
            if (alreadyInCart) {
                return@update cur.copy(
                    snackbarMessage = "Order ${order.orderNumber} is already in the POS cart."
                )
            }
            cur.copy(
                cartItems = cur.cartItems + CartItem(
                    productId = lineProductId,
                    name = "${order.orderNumber} • ${order.serviceName} (${order.customerName})",
                    sku = order.orderNumber,
                    unit = order.unit.ifBlank { "Job" },
                    qty = 1L,
                    availableStock = 999_999L,
                    unitCostMinor = 0L,
                    unitPriceMinor = payableMinor,
                    taxRateBps = 0L,
                    taxEnabled = cur.taxEnabled,
                    isService = true,
                    originalUnitPriceMinor = payableMinor,
                    lineId = "svcorder_${order.id}_${UUID.randomUUID().toString().take(6)}"
                ),
                snackbarMessage = "Loaded ${order.orderNumber} into POS cart for payment."
            )
        }
    }

    private val activeRefundSaleIds = mutableSetOf<String>()
    private val refundRequestKeys = mutableMapOf<String, String>()
    private val activeCheckoutFingerprints = mutableSetOf<String>()
    private val checkoutRequestKeys = mutableMapOf<String, String>()

    fun retryWorkspaceBootstrap() {
        localState.update { it.copy(isBootstrapping = true, errorMessage = null) }
        bootstrapWorkspace()
    }

    private suspend fun resolvePlatformAdminBounded(): Boolean {
        val timeoutMs = 5_000L
        val resolved = try {
            withTimeoutOrNull(timeoutMs) {
                repository.resolvePlatformAdminUser(forceRefresh = true)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w(TAG, "Platform admin check failed; continuing as non-admin", error)
            null
        }
        if (resolved == null) {
            Log.w(TAG, "Platform admin check did not finish within ${timeoutMs}ms; continuing as non-admin")
        }
        return resolved ?: false
    }

    private val bootstrapJobs = ReplaceableCoroutineJob(viewModelScope)
    private val adminResolveJobs = ReplaceableCoroutineJob(viewModelScope)

    private fun bootstrapWorkspace() {
        bootstrapJobs.launch {
            val res = withTimeoutOrNull(15_000L) {
                withContext(Dispatchers.IO) {
                    repository.ensureWorkspaceBootstrapped(userDisplayName, userEmail)
                }
            } ?: Result.failure(IllegalStateException("Workspace initialization timed out. Check your internet connection and retry."))
            res.onSuccess { profile ->
                val cachedAdmin = PlatformAdminSession.isPlatformAdminFor(currentUserId)
                val initialBusinessId = profile.activeBusinessId
                activeBizIdFlow.value = initialBusinessId
                val deviceLanguage = runCatching {
                    PosPreferencesStore(appContext).preferencesFlow.first().preferredLanguage
                }.getOrDefault("")
                val preferredLanguage = deviceLanguage.ifBlank { profile.language.ifBlank { "en" } }
                MoneyFormatter.setLocaleTag(preferredLanguage)
                if (preferredLanguage !in setOf("en", "sw")) {
                    runCatching { PosPreferencesStore(appContext).loadDeviceLocalizationPack(preferredLanguage) }
                        .onSuccess { pack -> if (pack.isNotEmpty()) PosLocalization.registerDeviceTranslationPack(preferredLanguage, pack) }
                        .onFailure { error -> Log.w(TAG, "Could not load the device translation pack", error) }
                }
                localState.update {
                    it.copy(
                        isBootstrapping = false,
                        isPlatformAdmin = cachedAdmin,
                        userProfile = profile,
                        personalBusinessId = initialBusinessId,
                        activeBusinessId = initialBusinessId,
                        activeBranchId = profile.activeBranchId,
                        language = preferredLanguage,
                        errorMessage = null
                    )
                }
                // Verify admin claims asynchronously so cold startup never blocks up to 5s on token refresh.
                adminResolveJobs.launch {
                    val resolvedAdmin = withContext(Dispatchers.IO) {
                        resolvePlatformAdminBounded()
                    }
                    if (resolvedAdmin != localState.value.isPlatformAdmin) {
                        localState.update { it.copy(isPlatformAdmin = resolvedAdmin) }
                    }
                }
                awaitActiveBusinessOrReportTimeout()
            }.onFailure { err ->
                Log.e(TAG, "Bootstrap failed", err)
                localState.update {
                    it.copy(
                        isBootstrapping = false,
                        errorMessage = err.localizedMessage ?: "Failed to initialize POS workspace"
                    )
                }
            }
        }
    }

    private suspend fun awaitActiveBusinessOrReportTimeout() {
        val businessLoadTimeoutMs = 10_000L
        val loaded = withTimeoutOrNull(businessLoadTimeoutMs) {
            uiState.first { it.activeBusiness != null }
        }
        if (loaded == null) {
            Log.w(TAG, "Active business did not load within ${businessLoadTimeoutMs}ms")
            localState.update {
                it.copy(errorMessage = "Business data did not load. Check internet access and retry.")
            }
        }
    }

    private fun <T> safeRepoFlow(
        defaultValue: T,
        reportToGlobalError: Boolean = false,
        factory: () -> Flow<T>
    ): Flow<T> =
        factory().catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            val isPermissionDenied = fsError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (isPermissionDenied) {
                Log.w(TAG, "Firestore subcollection permission skipped (${root.message})")
            } else {
                Log.w(TAG, "Firestore stream error", root)
                if (reportToGlobalError) {
                    localState.update { it.copy(errorMessage = root.message ?: "Data sync error") }
                }
            }
            emit(defaultValue)
        }

    private val coreDataFlow: Flow<CoreBusinessData> = activeBizIdFlow.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(CoreBusinessData())
        } else {
            combine(
                safeRepoFlow(emptyList()) { repository.observeBranches(bizId) },
                safeRepoFlow(emptyList()) { repository.observeWarehouses(bizId) },
                safeRepoFlow(emptyList()) { repository.observeInvoiceTemplates(bizId) },
                safeRepoFlow(emptyList()) { repository.observeIntegrationConnections(bizId) },
                safeRepoFlow(emptyList()) { repository.observeMembers(bizId) },
                safeRepoFlow<List<Product>?>(null) { repository.observeProducts(bizId).map { it } },
                safeRepoFlow(emptyList()) { repository.observeCachedProducts(bizId) },
                safeRepoFlow(emptyList()) { repository.observeCatalogImageJobs(bizId) }
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val remoteProducts = values[5] as List<Product>?
                CoreBusinessData(
                    branches = values[0] as List<Branch>,
                    warehouses = values[1] as List<Warehouse>,
                    invoiceTemplates = values[2] as List<InvoiceTemplateDefinition>,
                    integrationConnections = values[3] as List<IntegrationConnection>,
                    members = values[4] as List<BusinessMember>,
                    products = remoteProducts ?: emptyList(),
                    remoteProductsLoaded = remoteProducts != null,
                    cachedProducts = values[6] as List<CachedProductEntity>,
                    catalogImageJobs = values[7] as List<CatalogImageJobEntity>
                )
            }
        }
    }

    private val ledgerDataFlow: Flow<LedgerBusinessData> = activeBizIdFlow.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(LedgerBusinessData())
        } else {
            val partA = combine(
                safeRepoFlow(emptyList()) { repository.observeStockMovements(bizId) },
                safeRepoFlow(emptyList()) { repository.observeCustomers(bizId) },
                safeRepoFlow(emptyList()) { repository.observeSuppliers(bizId) },
                safeRepoFlow(emptyList()) { repository.observePurchases(bizId) },
                safeRepoFlow(emptyList()) { repository.observeSales(bizId) },
                safeRepoFlow(emptyList()) { repository.observePayments(bizId) }
            ) { arr -> arr }
            val partB = combine(
                safeRepoFlow(emptyList()) { repository.observeRefunds(bizId) },
                safeRepoFlow(emptyList()) { repository.observeExpenses(bizId) },
                safeRepoFlow(emptyList()) { repository.observeCashSessions(bizId) },
                safeRepoFlow(emptyList()) { repository.observeAuditLogs(bizId) },
                safeRepoFlow(emptyList()) { repository.observeOfflineQueue(bizId) },
                safeRepoFlow(emptyList()) { repository.observeParkedCarts(bizId) }
            ) { arr -> arr }
            val partC = combine(
                safeRepoFlow(emptyList()) { repository.observeLedgerAccounts(bizId) },
                safeRepoFlow(emptyList()) { repository.observeJournalEntries(bizId) },
                safeRepoFlow(emptyList()) { repository.observeDiningTables(bizId) },
                safeRepoFlow(emptyList()) { repository.observeOfflineExpenses(bizId) },
                safeRepoFlow<List<StockTransferRequest>?>(null) { repository.observeStockTransfers(bizId).map { it } }
            ) { accounts, journals, tables, offlineExps, transfers ->
                listOf<Any?>(accounts, journals, tables, offlineExps, transfers)
            }
            val cachedTransfersFlow = safeRepoFlow(emptyList()) { repository.observeCachedStockTransfers(bizId) }
            val cachedCustomersFlow = safeRepoFlow(emptyList()) { repository.observeCachedCustomers(bizId) }

            combine(partA, partB, partC, cachedTransfersFlow, cachedCustomersFlow) { a, b, c, cachedTransfers, cachedCustomers ->
                @Suppress("UNCHECKED_CAST")
                LedgerBusinessData(
                    stockMovements = (a[0] as List<StockMovement>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    stockTransfers = c[4] as List<StockTransferRequest>?,
                    cachedStockTransfers = cachedTransfers,
                    customers = a[1] as List<Customer>,
                    cachedCustomers = cachedCustomers,
                    suppliers = a[2] as List<Supplier>,
                    purchases = (a[3] as List<PurchaseOrder>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    sales = (a[4] as List<Sale>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    payments = (a[5] as List<PaymentRecord>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    refunds = b[0] as List<RefundRecord>,
                    expenses = (b[1] as List<Expense>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    cashSessions = (b[2] as List<CashSession>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    auditLogs = (b[3] as List<AuditLog>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    ledgerAccounts = (c[0] as List<LedgerAccount>).sortedBy { it.code },
                    journalEntries = (c[1] as List<JournalEntry>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    diningTables = (c[2] as List<DiningTable>).sortedBy { it.name },
                    offlineQueue = b[4] as List<OfflineSaleQueueEntity>,
                    offlineExpenses = c[3] as List<OfflineExpenseQueueEntity>,
                    parkedCarts = b[5] as List<ParkedCartEntity>
                )
            }
        }
    }

    // Derived data is expensive to rebuild over the full sales history, while cart taps and search typing
    // only change localState. These caches skip recomputation until the underlying data actually changes.
    private val effectiveProductsMemo = InputMemo<List<Product>>()
    private val dashboardMetricsMemo = InputMemo<DashboardMetrics>()
    private val trialBalanceMemo = InputMemo<Pair<List<TrialBalanceRow>, BalanceSheetSummary>>()
    private val notificationsMemo = InputMemo<List<PosNotification>>()

    val uiState: StateFlow<PosUiState> = combine(
        localState,
        coreDataFlow,
        ledgerDataFlow,
        platformUiDataFlow
    ) { local, core, ledger, platform ->
        val activeBiz = platform.businesses.firstOrNull { it.id == local.activeBusinessId }
            ?: platform.businesses.firstOrNull()
        val activeBranch = core.branches.firstOrNull { it.id == local.activeBranchId }
            ?: core.branches.firstOrNull { it.isMain }
            ?: core.branches.firstOrNull()
        val activeMember = core.members.firstOrNull { it.userId == currentUserId }
        val effectiveProducts = effectiveProductsMemo.get(
            core.products,
            core.cachedProducts,
            core.remoteProductsLoaded,
            local.isOfflineMode
        ) {
            if (core.remoteProductsLoaded && (!local.isOfflineMode || core.products.isNotEmpty())) {
                core.products.filter { it.isActive }
            } else if (core.products.isNotEmpty()) {
                core.products.filter { it.isActive }
            } else {
                core.cachedProducts.filter { it.isActive }.map { cp ->
                    Product(
                        id = cp.id,
                        businessId = cp.businessId,
                        branchId = cp.branchId,
                        name = cp.name,
                        sku = cp.sku,
                        barcode = cp.barcode,
                        category = cp.category,
                        brand = cp.brand,
                        variantName = cp.variantName,
                        unit = cp.unit,
                        purchasePriceMinor = cp.purchasePriceMinor,
                        sellingPriceMinor = cp.sellingPriceMinor,
                        wholesalePriceMinor = cp.wholesalePriceMinor,
                        taxRateBps = cp.taxRateBps,
                        taxCalculationType = cp.taxCalculationType,
                        fixedTaxMinorPerUnit = cp.fixedTaxMinorPerUnit,
                        stockQty = cp.stockQty,
                        minStockLevel = cp.minStockLevel,
                        damagedQty = cp.damagedQty,
                        expiredQty = cp.expiredQty,
                        batchNumber = cp.batchNumber,
                        expiryDateIso = cp.expiryDateIso,
                        requiresPrescription = cp.requiresPrescription,
                        manufacturer = cp.manufacturer,
                        registrationRef = cp.registrationRef,
                        isQuarantined = cp.isQuarantined,
                        itemType = cp.itemType,
                        description = cp.description,
                        secondaryUnit = cp.secondaryUnit,
                        unitConversionFactor = cp.unitConversionFactor,
                        secondaryStockRemainder = cp.secondaryStockRemainder,
                        size = cp.size,
                        color = cp.color,
                        weightOrMeasure = cp.weightOrMeasure,
                        warrantyMonths = cp.warrantyMonths,
                        imageUrl = cp.imageUrl,
                        imageStoragePath = cp.imageStoragePath,
                        imageStatus = cp.imageStatus,
                        imageUpdatedEpochMs = cp.imageUpdatedEpochMs,
                        isActive = cp.isActive
                    )
                }
            }
        }
        val pendingImagePathsByProductId = buildMap<String, String> {
            core.cachedProducts.forEach { cp ->
                if (cp.localStagedImagePath.isNotBlank()) put(cp.id, cp.localStagedImagePath)
            }
            core.catalogImageJobs.forEach { job ->
                if (job.jobType == CatalogImageJobTypes.UPLOAD && job.stagedFilePath.isNotBlank()) {
                    put(job.productId, job.stagedFilePath)
                }
            }
        }
        val effectiveCartItems = if (local.taxEnabled) {
            local.cartItems
        } else {
            local.cartItems.map { it.copy(taxEnabled = false) }
        }
        val activeRoundStep = local.selectedRoundOffStepMinor ?: activeBiz?.roundOffStepMinor ?: 0L
        val totals = PosCalculator.calculateSaleTotals(
            items = effectiveCartItems,
            cartDiscountMinor = local.cartDiscountMinor,
            cartDiscountPercent = local.cartDiscountPercent,
            taxInclusivePricing = activeBiz?.taxInclusivePricing ?: false,
            additionalChargeMinor = local.selectedAdditionalChargeMinor,
            additionalChargeLabel = local.selectedAdditionalChargeLabel,
            roundOffStep = activeRoundStep
        )
        val minuteBucket = System.currentTimeMillis() / 60_000L
        val metrics = dashboardMetricsMemo.get(
            activeBiz, core.branches, effectiveProducts, ledger.sales, ledger.expenses,
            ledger.customers, ledger.suppliers, ledger.purchases, ledger.refunds, minuteBucket
        ) {
            computeDashboardMetrics(
                business = activeBiz,
                branches = core.branches,
                products = effectiveProducts,
                sales = ledger.sales,
                refunds = ledger.refunds,
                expenses = ledger.expenses,
                customers = ledger.customers,
                suppliers = ledger.suppliers,
                purchases = ledger.purchases
            )
        }
        val (trialBalance, balanceSheet) = trialBalanceMemo.get(ledger.ledgerAccounts, ledger.journalEntries) {
            val rows = AccountingEngine.computeTrialBalance(ledger.ledgerAccounts, ledger.journalEntries)
            rows to AccountingEngine.computeBalanceSheet(rows)
        }
        val notifications = notificationsMemo.get(
            effectiveProducts, ledger.offlineQueue, ledger.payments, ledger.cashSessions, minuteBucket
        ) {
            computeNotifications(
                products = effectiveProducts,
                offlineQueue = ledger.offlineQueue,
                payments = ledger.payments,
                cashSessions = ledger.cashSessions
            )
        }
        val resolvedPersonalBusinessId = platform.businesses
            .firstOrNull { it.ownerId == currentUserId || currentUserId in it.memberUids }
            ?.id
            ?: local.personalBusinessId
        PosUiState(
            isBootstrapping = local.isBootstrapping,
            errorMessage = local.errorMessage,
            snackbarMessage = local.snackbarMessage,
            userProfile = local.userProfile,
            isPlatformAdmin = local.isPlatformAdmin,
            isAdminCopilotBusy = local.isAdminCopilotBusy,
            adminCopilotResponse = local.adminCopilotResponse,
            adminCopilotError = local.adminCopilotError,
            crossTenantRulesPending = platform.crossTenantRulesPending,
            personalBusinessId = resolvedPersonalBusinessId,
            tenantDiagnostics = local.tenantDiagnostics,
            inspectingDiagnosticsBusinessId = local.inspectingDiagnosticsBusinessId,
            globalAnnouncements = platform.announcements,
            globalAnnouncementReadIds = platform.readAnnouncementIds,
            androidRelease = platform.androidRelease,
            platformReleases = platform.platformReleases,
            incomingInvitations = platform.incomingInvitations,
            businesses = platform.businesses,
            activeBusiness = activeBiz,
            branches = core.branches,
            activeBranch = activeBranch,
            warehouses = core.warehouses,
            invoiceTemplates = core.invoiceTemplates,
            integrationConnections = core.integrationConnections,
            members = core.members,
            activeMember = activeMember,
            products = effectiveProducts,
            cachedProducts = core.cachedProducts,
            catalogImageJobs = core.catalogImageJobs,
            pendingImagePathsByProductId = pendingImagePathsByProductId,
            stockMovements = ledger.stockMovements,
            stockTransfers = mergeTransfers(ledger.stockTransfers, ledger.cachedStockTransfers, local.isOfflineMode),
            pendingOfflineTransferCount = ledger.cachedStockTransfers.count {
                it.syncStatus in listOf(OfflineSyncStates.QUEUED, OfflineSyncStates.FAILED, OfflineSyncStates.FAILED_RETRYABLE)
            },
            customers = mergeCustomers(ledger.customers, ledger.cachedCustomers, local.isOfflineMode),
            suppliers = ledger.suppliers,
            purchases = ledger.purchases,
            sales = ledger.sales,
            payments = ledger.payments,
            refunds = ledger.refunds,
            expenses = ledger.expenses,
            cashSessions = ledger.cashSessions,
            auditLogs = ledger.auditLogs,
            ledgerAccounts = ledger.ledgerAccounts,
            journalEntries = ledger.journalEntries,
            trialBalance = trialBalance,
            balanceSheet = balanceSheet,
            diningTables = ledger.diningTables,
            notifications = notifications,
            offlineQueue = ledger.offlineQueue,
            offlineExpenses = ledger.offlineExpenses,
            parkedCarts = ledger.parkedCarts,
            isOfflineMode = local.isOfflineMode,
            isDashboardRefreshing = local.isDashboardRefreshing,
            isSyncingQueue = local.isSyncingQueue,
            lastDashboardSyncEpochMs = local.lastDashboardSyncEpochMs,
            lastSyncSuccessEpochMs = local.lastSyncSuccessEpochMs,
            syncErrorMessage = local.syncErrorMessage,
            language = local.language,
            strings = PosLocalization.forLanguage(local.language),
            cartItems = local.cartItems,
            selectedCustomer = local.selectedCustomer,
            cartDiscountMinor = local.cartDiscountMinor,
            cartDiscountPercent = local.cartDiscountPercent,
            loyaltyPointsRedeemed = local.loyaltyPointsRedeemed,
            taxEnabled = local.taxEnabled,
            invoicePrefixOverride = local.invoicePrefixOverride,
            selectedDueDateIso = local.selectedDueDateIso,
            selectedAdditionalChargeLabel = local.selectedAdditionalChargeLabel,
            selectedAdditionalChargeMinor = local.selectedAdditionalChargeMinor,
            selectedRoundOffStepMinor = local.selectedRoundOffStepMinor,
            sourceSaleDocId = local.sourceSaleDocId,
            sourceStoreOrderId = local.sourceStoreOrderId,
            cartTotals = totals,
            lastCompletedSale = local.lastCompletedSale,
            zeroPriceEditProduct = local.zeroPriceEditProduct,
            discountAppliedBy = local.discountAppliedBy,
            appliedPromoCode = local.appliedPromoCode,
            discountSource = local.discountSource,
            managerPinOverrideAuthorized = local.managerPinOverrideAuthorized,
            dashboard = metrics
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = PosUiState()
    )

    val engines = EngineViewModelDelegate(
        scope = viewModelScope,
        repository = repository,
        activeBizIdFlow = activeBizIdFlow,
        baseStateFlow = uiState,
        notifyFn = { notify(it) }
    )

    val erp = ErpViewModelDelegate(
        scope = viewModelScope,
        repository = repository,
        activeBizIdFlow = activeBizIdFlow,
        baseStateFlow = uiState,
        notifyFn = { notify(it) }
    )

    val suite = BusinessSuiteViewModelDelegate(
        scope = viewModelScope,
        repository = repository,
        activeBizIdFlow = activeBizIdFlow,
        baseStateFlow = uiState,
        notifyFn = { notify(it) },
        appContext = appContext
    )

    init {
        viewModelScope.launch {
            activeBizIdFlow.flatMapLatest { businessId ->
                if (businessId.isBlank()) flowOf(emptyList())
                else repository.observeServiceOrders(businessId).catch { error ->
                    Log.w("PosViewModel", "Service order listener failed: ${error.message}")
                }
            }.collect { remoteOrders ->
                // Never clear local orders from an empty/stale remote snapshot.
                // Remote records are merged by stable document ID into the tenant's Room cache.
                if (remoteOrders.isNotEmpty()) {
                    runCatching { serviceOrderDao.upsertAll(remoteOrders) }
                        .onFailure { error -> Log.w(TAG, "Service order cache upsert failed", error) }
                }
            }
        }
        bootstrapWorkspace()
    }

    // -------------------------------------------------------------------------
    // Dashboard Cloud Firestore Refresh
    // -------------------------------------------------------------------------
    fun refreshDashboardFromFirestore() {
        val bizId = uiState.value.activeBusiness?.id ?: localState.value.activeBusinessId
        if (bizId.isBlank()) {
            notify("No active business workspace selected")
            return
        }
        viewModelScope.launch {
            localState.update { it.copy(isDashboardRefreshing = true) }
            val result = withContext(Dispatchers.IO) {
                repository.refreshDashboardData(bizId)
            }
            result.onSuccess {
                localState.update {
                    it.copy(
                        isDashboardRefreshing = false,
                        lastDashboardSyncEpochMs = System.currentTimeMillis(),
                        snackbarMessage = if (it.language == "sw") "Dashibodi imesasishwa kutoka Firestore" else "Dashboard synced from Firestore"
                    )
                }
            }.onFailure { err ->
                localState.update {
                    it.copy(
                        isDashboardRefreshing = false,
                        snackbarMessage = err.message ?: "Unable to sync dashboard from Firestore"
                    )
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Firestore Collection -> Excel (.xlsx) & Financial Statements (.pdf) Export
    // -------------------------------------------------------------------------
    fun exportFirestoreWorkbookToUri(
        context: Context,
        uri: Uri,
        selection: ExportReportSelection = ExportReportSelection.ALL,
        branchFilterId: String? = null,
        onComplete: (Result<FirestoreExportSummary>) -> Unit
    ) {
        val current = uiState.value
        val businessId = current.activeBusiness?.id ?: localState.value.activeBusinessId
        if (businessId.isBlank()) {
            onComplete(Result.failure(IllegalStateException("No active business workspace selected.")))
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                firestoreExportService.exportFirestoreToXlsxUri(
                    context = context,
                    uri = uri,
                    businessId = businessId,
                    branchFilterId = branchFilterId,
                    selection = selection,
                    fallbackState = current,
                    fallbackSuite = suite.state.value
                )
            }
            result.onSuccess { summary ->
                val src = if (summary.fetchedFromCloud) "Firestore cloud" else "synced workspace"
                notify("Exported ${summary.sheetCount} Excel sheets from $src (${summary.salesCount} sales, ${summary.productsCount} SKUs)")
            }.onFailure { err ->
                notify("Firestore Excel export failed: ${err.message}")
            }
            onComplete(result)
        }
    }

    fun exportFinancialStatementsPdfToUri(
        context: Context,
        uri: Uri,
        selection: ExportReportSelection = ExportReportSelection.ALL,
        branchFilterId: String? = null,
        onComplete: (Result<FirestoreExportSummary>) -> Unit
    ) {
        val current = uiState.value
        val businessId = current.activeBusiness?.id ?: localState.value.activeBusinessId
        if (businessId.isBlank()) {
            onComplete(Result.failure(IllegalStateException("No active business workspace selected.")))
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                firestoreExportService.exportFirestoreToPdfUri(
                    context = context,
                    uri = uri,
                    businessId = businessId,
                    branchFilterId = branchFilterId,
                    selection = selection,
                    fallbackState = current,
                    fallbackSuite = suite.state.value
                )
            }
            result.onSuccess { summary ->
                val src = if (summary.fetchedFromCloud) "Firestore cloud" else "synced workspace"
                notify("Generated ${summary.sheetCount}-section Financial Statements PDF from $src")
            }.onFailure { err ->
                notify("Financial Statements PDF export failed: ${err.message}")
            }
            onComplete(result)
        }
    }

    // -------------------------------------------------------------------------
    // Local Room Product Catalog Actions (via Hilt-injected ProductDao)
    // -------------------------------------------------------------------------
    fun saveLocalProduct(product: LocalProduct) {
        viewModelScope.launch {
            if (product.id == 0) {
                productDao.insert(product)
            } else {
                productDao.update(product)
            }
        }
    }

    fun deleteLocalProduct(product: LocalProduct) {
        viewModelScope.launch {
            productDao.delete(product)
        }
    }

    suspend fun findLocalProductByBarcode(barcode: String): LocalProduct? {
        return productDao.findByBarcode(barcode)
    }

    suspend fun getLocalProductById(id: Int): LocalProduct? {
        return productDao.getById(id)
    }

    // -------------------------------------------------------------------------
    // Cart & POS Actions
    // -------------------------------------------------------------------------
    private val managerPinThrottle = ManagerPinThrottle()

    fun verifyManagerPin(pin: String, onResult: (Boolean) -> Unit) {
        val state = uiState.value
        val businessId = state.activeBusiness?.id
        if (businessId.isNullOrBlank()) {
            onResult(false)
            return
        }
        val actorName = state.activeMember?.displayName ?: state.userProfile?.displayName ?: "Terminal User"
        val branchId = state.activeBranch?.id.orEmpty()
        val lockoutSec = managerPinThrottle.remainingLockoutSeconds()
        if (lockoutSec > 0) {
            notify("Too many wrong PIN attempts. Try again in ${lockoutSec}s")
            onResult(false)
            return
        }
        viewModelScope.launch {
            val result = repository.verifyManagerOverridePin(businessId, pin.trim())
            val matched = result.getOrDefault(false)
            val attempt = managerPinThrottle.recordOutcome(matched)
            if (!matched && result.isSuccess) {
                repository.recordSecurityEvent(
                    businessId = businessId,
                    branchId = branchId,
                    eventType = if (attempt.justLockedOut) "PIN_LOCKOUT" else "PIN_FAILED",
                    severity = if (attempt.justLockedOut) "CRITICAL" else "WARNING",
                    actorName = actorName,
                    entityType = "MANAGER_PIN",
                    entityId = branchId.ifBlank { businessId },
                    summary = if (attempt.justLockedOut) {
                        "Manager PIN locked for ${attempt.lockedRemainingSeconds}s after repeated failed attempts by $actorName"
                    } else {
                        "Failed Manager Override PIN attempt (${attempt.failureCountInWindow}) by $actorName"
                    }
                )
            }
            if (attempt.lockedRemainingSeconds > 0) {
                notify("Too many wrong PIN attempts. Locked for ${attempt.lockedRemainingSeconds}s")
            } else {
                result.onFailure { notify(it.message ?: "Manager PIN check failed") }
            }
            onResult(attempt.matched)
        }
    }

    fun clearZeroPriceEditPrompt() {
        localState.update { it.copy(zeroPriceEditProduct = null) }
    }

    fun quickUpdateProductSellingPriceAndAdd(
        product: Product,
        newSellingPriceMinor: Long,
        pinOverrideAuthorized: Boolean = false
    ) {
        if (newSellingPriceMinor <= 0L) {
            notify("Selling price must be greater than zero")
            return
        }
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY) &&
            !state.hasPermission(PosPermission.EDIT_POS_PRICE) &&
            !pinOverrideAuthorized
        ) {
            notify("Permission denied: MANAGE_INVENTORY or EDIT_POS_PRICE required")
            return
        }
        val updated = product.copy(sellingPriceMinor = newSellingPriceMinor)
        viewModelScope.launch {
            if (state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
                repository.saveProduct(
                    business = biz,
                    product = updated,
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                ).onFailure { notify(it.message ?: "Failed to save selling price") }
            }
            localState.update { it.copy(zeroPriceEditProduct = null) }
            addProductToCart(updated)
        }
    }

    fun addProductToCart(product: Product) {
        if (product.isQuarantined) {
            notify("${product.name} is quarantined and blocked from sale")
            return
        }
        val state = uiState.value
        val allowNeg = state.activeBusiness?.allowNegativeStock == true
        val useWholesale = state.selectedCustomer?.priceTier == "WHOLESALE" && product.wholesalePriceMinor > 0L
        val unitPrice = if (useWholesale) product.wholesalePriceMinor else product.sellingPriceMinor
        if (unitPrice <= 0L) {
            localState.update {
                it.copy(
                    zeroPriceEditProduct = product,
                    snackbarMessage = "Set selling price first for ${product.name}"
                )
            }
            return
        }
        val maxStock = if (product.isService) 999_999L else product.stockQty
        localState.update { cur ->
            val existing = cur.cartItems.firstOrNull { it.productId == product.id }
            val nextCart = if (existing != null) {
                if (!product.isService && !allowNeg && existing.effectiveStockUnitsForDeduction + 1L > existing.availableStock) {
                    return@update cur.copy(
                        snackbarMessage = "Only ${existing.availableStock} ${product.unit} in stock for ${product.name}. Enable 'Allow selling without stock' in Settings to sell more."
                    )
                }
                val newFrac = existing.fractionalQty?.add(java.math.BigDecimal.ONE)
                cur.cartItems.map {
                    if (it.lineId == existing.lineId) {
                        it.copy(qty = it.qty + 1L, fractionalQty = newFrac)
                    } else it
                }
            } else {
                if (!product.isService && !allowNeg && product.stockQty <= 0L) {
                    return@update cur.copy(
                        snackbarMessage = "${product.name} is out of stock (0 ${product.unit} available)."
                    )
                }
                cur.cartItems + CartItem(
                    productId = product.id,
                    name = product.name,
                    sku = product.sku,
                    unit = product.unit,
                    qty = 1L,
                    availableStock = if (allowNeg) maxStock else maxStock.coerceAtLeast(1L),
                    unitCostMinor = product.purchasePriceMinor,
                    unitPriceMinor = unitPrice,
                    taxRateBps = product.taxRateBps,
                    taxCalculationType = runCatching { TaxCalculationType.valueOf(product.taxCalculationType.uppercase()) }.getOrDefault(TaxCalculationType.PERCENTAGE),
                    fixedTaxMinorPerUnit = product.fixedTaxMinorPerUnit,
                    taxEnabled = cur.taxEnabled,
                    unitConversionFactor = product.unitConversionFactor.coerceAtLeast(1L),
                    secondaryUnitName = product.secondaryUnit,
                    isService = product.isService,
                    requiresPrescription = product.requiresPrescription,
                    expiryDateIso = product.expiryDateIso,
                    barcode = product.barcode,
                    originalUnitPriceMinor = unitPrice,
                    lineId = "${product.id}_${UUID.randomUUID().toString().take(6)}"
                )
            }
            cur.copy(cartItems = nextCart, zeroPriceEditProduct = null)
        }
    }

    fun addProductQtyToCart(product: Product, qtyToAdd: Long) {
        if (qtyToAdd <= 0L) return
        if (product.isQuarantined) {
            notify("${product.name} is quarantined and blocked from sale")
            return
        }
        val state = uiState.value
        val allowNeg = state.activeBusiness?.allowNegativeStock == true
        val useWholesale = state.selectedCustomer?.priceTier == "WHOLESALE" && product.wholesalePriceMinor > 0L
        val unitPrice = if (useWholesale) product.wholesalePriceMinor else product.sellingPriceMinor
        if (unitPrice <= 0L) {
            localState.update {
                it.copy(
                    zeroPriceEditProduct = product,
                    snackbarMessage = "Set selling price first for ${product.name}"
                )
            }
            return
        }
        val maxStock = if (product.isService) 999_999L else product.stockQty
        localState.update { cur ->
            val existing = cur.cartItems.firstOrNull { it.productId == product.id }
            val desiredQty = (existing?.qty ?: 0L) + qtyToAdd
            val nextQty = if (allowNeg || product.isService) desiredQty else desiredQty.coerceAtMost(maxStock.coerceAtLeast(1L))
            val nextCart = if (existing != null) {
                cur.cartItems.map { if (it.lineId == existing.lineId) it.copy(qty = nextQty, fractionalQty = null) else it }
            } else {
                if (!product.isService && !allowNeg && product.stockQty <= 0L) {
                    return@update cur.copy(snackbarMessage = "${product.name} is out of stock")
                }
                cur.cartItems + CartItem(
                    productId = product.id,
                    name = product.name,
                    sku = product.sku,
                    unit = product.unit,
                    qty = nextQty,
                    availableStock = if (allowNeg) maxStock else maxStock.coerceAtLeast(1L),
                    unitCostMinor = product.purchasePriceMinor,
                    unitPriceMinor = unitPrice,
                    taxRateBps = product.taxRateBps,
                    taxCalculationType = runCatching { TaxCalculationType.valueOf(product.taxCalculationType.uppercase()) }.getOrDefault(TaxCalculationType.PERCENTAGE),
                    fixedTaxMinorPerUnit = product.fixedTaxMinorPerUnit,
                    taxEnabled = cur.taxEnabled,
                    unitConversionFactor = product.unitConversionFactor.coerceAtLeast(1L),
                    secondaryUnitName = product.secondaryUnit,
                    isService = product.isService,
                    requiresPrescription = product.requiresPrescription,
                    expiryDateIso = product.expiryDateIso,
                    barcode = product.barcode,
                    originalUnitPriceMinor = unitPrice,
                    lineId = "${product.id}_${UUID.randomUUID().toString().take(6)}"
                )
            }
            cur.copy(cartItems = nextCart, zeroPriceEditProduct = null)
        }
    }

    fun removeProductFromCart(lineIdOrProductId: String) {
        localState.update { cur ->
            cur.copy(cartItems = cur.cartItems.filterNot { it.lineId == lineIdOrProductId || it.productId == lineIdOrProductId })
        }
    }

    fun duplicateCartLine(lineId: String) {
        val allowNeg = uiState.value.activeBusiness?.allowNegativeStock == true
        localState.update { cur ->
            val src = cur.cartItems.firstOrNull { it.lineId == lineId || it.productId == lineId }
                ?: return@update cur
            val currentTotalUnitsForProd = cur.cartItems
                .filter { it.productId == src.productId }
                .sumOf { it.effectiveStockUnitsForDeduction }
            if (!src.isService && !allowNeg && currentTotalUnitsForProd + src.effectiveStockUnitsForDeduction > src.availableStock) {
                return@update cur.copy(
                    snackbarMessage = "Cannot duplicate ${src.name}: only ${src.availableStock} ${src.unit} in stock."
                )
            }
            val cloned = src.copy(lineId = "${src.productId}_${UUID.randomUUID().toString().take(6)}")
            val idx = cur.cartItems.indexOfFirst { it.lineId == src.lineId }
            val mutable = cur.cartItems.toMutableList()
            mutable.add(idx + 1, cloned)
            cur.copy(cartItems = mutable, snackbarMessage = "Duplicated ${src.name} line")
        }
    }

    fun selectCustomerById(customerId: String) {
        val customer = uiState.value.customers.firstOrNull { it.id == customerId } ?: return
        selectCustomer(customer)
    }

    fun findSaleByScannedCode(rawCode: String): Sale? {
        val clean = rawCode.trim()
        if (clean.isEmpty()) return null
        val parsed = ScannedCodeParser.parse(clean)
        val recNo = parsed.receiptNumber.ifBlank { clean }
        val upi = parsed.upiCode.ifBlank { clean }
        return uiState.value.sales.firstOrNull { sale ->
            sale.receiptNumber.equals(recNo, ignoreCase = true) ||
                sale.id == recNo ||
                CommerceIdentityEngine.generateUpiCode("REC", sale.businessId, sale.id.ifBlank { sale.receiptNumber })
                    .equals(upi, ignoreCase = true)
        }
    }

    fun findProductByScannedCode(rawCode: String): Product? {
        val clean = rawCode.trim()
        if (clean.isEmpty()) return null
        val parsed = ScannedCodeParser.parse(clean)
        val candidateBarcode = parsed.barcode.ifBlank { clean }
        val candidateSku = parsed.sku.ifBlank { candidateBarcode }
        val state = uiState.value
        val branchId = state.activeBranch?.id
        val candidates = state.products.filter { branchId == null || it.branchId == branchId || it.branchId.isBlank() }
        fun List<Product>.findMatches(): List<Product> = filter { p ->
            p.barcode.equals(clean, ignoreCase = true) ||
                p.sku.equals(clean, ignoreCase = true) ||
                p.barcode.equals(candidateBarcode, ignoreCase = true) ||
                p.sku.equals(candidateSku, ignoreCase = true) ||
                (parsed.serialNumber.isNotBlank() && p.serialNumber.equals(parsed.serialNumber, ignoreCase = true))
        }
        fun chooseWarehouseStock(matches: List<Product>): Product? {
            if (matches.isEmpty()) return null
            matches.firstOrNull { it.isService }?.let { return it }
            val defaultWarehouseId = state.warehouses.firstOrNull {
                it.branchId == branchId && it.isDefault
            }?.id.orEmpty()
            val inStock = matches.filter { it.stockQty > 0L }
            return inStock.firstOrNull {
                it.warehouseId == defaultWarehouseId || (it.warehouseId.isBlank() && defaultWarehouseId.isNotBlank())
            } ?: inStock.maxByOrNull { it.stockQty } ?: matches.firstOrNull()
        }
        return chooseWarehouseStock(candidates.findMatches()) ?: chooseWarehouseStock(state.products.findMatches())
    }

    fun findLocalProductByScannedCode(rawCode: String): LocalProduct? {
        val clean = rawCode.trim()
        if (clean.isEmpty()) return null
        val parsed = ScannedCodeParser.parse(clean)
        val candidateBarcode = parsed.barcode.ifBlank { clean }
        val candidateSku = parsed.sku.ifBlank { candidateBarcode }
        return localProducts.value.firstOrNull { lp ->
            lp.barcode.equals(clean, ignoreCase = true) ||
                (lp.sku.isNotBlank() && lp.sku.equals(clean, ignoreCase = true)) ||
                lp.barcode.equals(candidateBarcode, ignoreCase = true) ||
                (lp.sku.isNotBlank() && lp.sku.equals(candidateSku, ignoreCase = true))
        }
    }

    fun addLocalRoomProductToCart(localProduct: LocalProduct) {
        val currency = uiState.value.activeBusiness?.currency ?: "TZS"
        val unitPriceMinor = space.altavox.domain.finance.MoneyFormatter.parseInputToMinor(
            localProduct.price.toString(),
            currency
        )
        val taxBps = uiState.value.activeBusiness?.taxRateBps ?: 1800L
        val cartProductId = "local_room_${localProduct.id}"
        localState.update { cur ->
            val existing = cur.cartItems.firstOrNull { it.productId == cartProductId }
            val available = localProduct.stockQuantity.toLong()
            val nextCart = if (existing != null) {
                if (existing.qty + 1L > available) {
                    return@update cur.copy(snackbarMessage = "Only $available in stock for ${localProduct.name}")
                }
                cur.cartItems.map {
                    if (it.productId == cartProductId) it.copy(qty = it.qty + 1L) else it
                }
            } else {
                if (available <= 0L) {
                    return@update cur.copy(snackbarMessage = "${localProduct.name} is out of stock")
                }
                cur.cartItems + CartItem(
                    productId = cartProductId,
                    name = localProduct.name,
                    sku = localProduct.sku.ifBlank { localProduct.barcode.takeLast(8).uppercase() },
                    unit = "Pcs",
                    qty = 1L,
                    availableStock = available,
                    unitCostMinor = 0L,
                    unitPriceMinor = unitPriceMinor,
                    taxRateBps = taxBps
                )
            }
            cur.copy(cartItems = nextCart, snackbarMessage = "Added ${localProduct.name} to transaction")
        }
    }

    fun quickSaveRoomProductAndAddToCart(
        name: String,
        sku: String,
        barcode: String,
        priceText: String,
        stockQty: Int,
        minStockLevel: Int = 5
    ) {
        val cleanName = name.trim()
        val cleanBarcode = barcode.trim()
        val cleanSku = sku.trim().ifBlank { cleanBarcode.takeLast(8).uppercase() }
        val price = priceText.trim().toDoubleOrNull()
        if (cleanName.isBlank() || cleanBarcode.isBlank() || price == null || price < 0.0 || stockQty <= 0) {
            notify("Enter valid product name, barcode, price, and positive stock.")
            return
        }
        viewModelScope.launch {
            val newProduct = LocalProduct(
                name = cleanName,
                sku = cleanSku,
                price = price,
                barcode = cleanBarcode,
                stockQuantity = stockQty,
                minStockLevel = minStockLevel.coerceAtLeast(0)
            )
            val rowId = productDao.insert(newProduct).toInt()
            val saved = productDao.getById(rowId) ?: newProduct.copy(id = rowId)
            addLocalRoomProductToCart(saved)
        }
    }

    fun scanBarcodeOrSku(code: String): Boolean {
        val clean = code.trim()
        if (clean.isEmpty()) return false
        val parsed = ScannedCodeParser.parse(clean)

        if (parsed.kind == ScannedCodeKind.RECEIPT_QR) {
            val matchedSale = findSaleByScannedCode(clean)
            return if (matchedSale != null) {
                showReceiptPreview(matchedSale)
                notify("Loaded receipt ${matchedSale.receiptNumber}")
                true
            } else {
                notify("No receipt matching '${parsed.receiptNumber.ifBlank { parsed.upiCode }}'")
                false
            }
        }

        val match = findProductByScannedCode(clean)
        if (match != null) {
            addProductToCart(match)
            notify("Added ${match.name} to cart")
            return true
        }

        val localMatch = findLocalProductByScannedCode(clean)
        if (localMatch != null) {
            addLocalRoomProductToCart(localMatch)
            return true
        }

        notify("No product matching '${parsed.primaryLookupCode}'")
        return false
    }

    fun updateCartQuantity(lineIdOrProductId: String, delta: Long) {
        val allowNeg = uiState.value.activeBusiness?.allowNegativeStock == true
        localState.update { cur ->
            var blockMessage: String? = null
            val updated = cur.cartItems.mapNotNull { item ->
                if (item.lineId != lineIdOrProductId && item.productId != lineIdOrProductId) item
                else {
                    val curQtyBd = item.effectiveQty
                    val nextBd = curQtyBd.add(java.math.BigDecimal.valueOf(delta))
                    if (nextBd.compareTo(java.math.BigDecimal.ZERO) <= 0) {
                        null
                    } else {
                        val nextWholeCeiling = nextBd.setScale(0, java.math.RoundingMode.CEILING).toLong()
                        if (!item.isService && !allowNeg && nextWholeCeiling > item.availableStock) {
                            blockMessage = "Only ${item.availableStock} ${item.unit} in stock for ${item.name}."
                            item
                        } else {
                            item.copy(
                                qty = nextWholeCeiling.coerceAtLeast(1L),
                                fractionalQty = if (item.fractionalQty != null) nextBd else null
                            )
                        }
                    }
                }
            }
            cur.copy(cartItems = updated, snackbarMessage = blockMessage ?: cur.snackbarMessage)
        }
    }

    fun setCartQuantity(lineIdOrProductId: String, newQty: java.math.BigDecimal) {
        val state = uiState.value
        val allowNeg = state.activeBusiness?.allowNegativeStock == true
        val decimals = (state.activeBusiness?.quantityDecimalPlaces ?: 0L).toInt().coerceIn(0, 4)
        val scaled = newQty.setScale(decimals, java.math.RoundingMode.HALF_UP)
        localState.update { cur ->
            if (scaled.compareTo(java.math.BigDecimal.ZERO) <= 0) {
                return@update cur.copy(
                    cartItems = cur.cartItems.filterNot { it.lineId == lineIdOrProductId || it.productId == lineIdOrProductId }
                )
            }
            var blockMessage: String? = null
            val updated = cur.cartItems.map { item ->
                if (item.lineId != lineIdOrProductId && item.productId != lineIdOrProductId) item
                else {
                    if (!item.isService && !allowNeg && scaled > java.math.BigDecimal.valueOf(item.availableStock)) {
                        blockMessage = "Cannot exceed stock (${item.availableStock} ${item.unit}) for ${item.name}. Enable 'Allow selling without stock' in Settings."
                        item
                    } else {
                        val intUnits = scaled.setScale(0, java.math.RoundingMode.CEILING).toLong().coerceAtLeast(1L)
                        item.copy(
                            qty = intUnits,
                            fractionalQty = if (decimals > 0 || scaled.stripTrailingZeros().scale() > 0) scaled else null
                        )
                    }
                }
            }
            cur.copy(cartItems = updated, snackbarMessage = blockMessage ?: cur.snackbarMessage)
        }
    }

    fun overrideCartItemPrice(
        lineIdOrProductId: String,
        newPriceMinor: Long,
        pinOverrideAuthorized: Boolean = false,
        authorizedBy: String = ""
    ) {
        if (newPriceMinor <= 0L) {
            notify("Selling price must be greater than zero")
            return
        }
        val state = uiState.value
        if (!state.hasPermission(PosPermission.EDIT_POS_PRICE) && !pinOverrideAuthorized) {
            notify("Permission denied: EDIT_POS_PRICE or Manager PIN override required")
            return
        }
        val actor = authorizedBy.ifBlank { state.activeMember?.displayName ?: userDisplayName }
        localState.update { cur ->
            cur.copy(
                managerPinOverrideAuthorized = cur.managerPinOverrideAuthorized || pinOverrideAuthorized,
                cartItems = cur.cartItems.map { item ->
                    if (item.lineId == lineIdOrProductId || item.productId == lineIdOrProductId) {
                        item.copy(
                            unitPriceMinor = newPriceMinor,
                            isPriceOverridden = newPriceMinor != item.originalUnitPriceMinor
                        )
                    } else item
                },
                snackbarMessage = "Updated item price ($actor)"
            )
        }
    }

    fun applyLineDiscount(
        lineIdOrProductId: String,
        discountMinor: Long,
        discountPercent: Int = 0,
        pinOverrideAuthorized: Boolean = false,
        authorizedBy: String = ""
    ) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.APPLY_DISCOUNTS) && !pinOverrideAuthorized) {
            notify("Permission denied: APPLY_DISCOUNTS or Manager PIN override required")
            return
        }
        val actorName = authorizedBy.ifBlank { state.activeMember?.displayName ?: userDisplayName }
        val maxCap = RolePermissionMatrix.maxDiscountPctFor(state.activeMember, state.activeBusiness, currentUserId)
        localState.update { cur ->
            val target = cur.cartItems.firstOrNull { it.lineId == lineIdOrProductId || it.productId == lineIdOrProductId }
            val gross = target?.grossLineMinor ?: 0L
            val effectivePct = if (discountPercent > 0) discountPercent.toLong()
            else if (gross > 0L) (discountMinor.coerceAtLeast(0L) * 100L) / gross else 0L
            if (!pinOverrideAuthorized && (effectivePct > maxCap || discountPercent > maxCap)) {
                return@update cur.copy(
                    snackbarMessage = "Line discount exceeds your role limit ($maxCap%). Enter Manager PIN to override."
                )
            }
            cur.copy(
                discountAppliedBy = actorName,
                managerPinOverrideAuthorized = cur.managerPinOverrideAuthorized || pinOverrideAuthorized,
                cartItems = cur.cartItems.map {
                    if (it.lineId == lineIdOrProductId || it.productId == lineIdOrProductId) {
                        it.copy(
                            lineDiscountMinor = discountMinor.coerceAtLeast(0L),
                            lineDiscountPercent = discountPercent.coerceIn(0, 100),
                            discountAppliedBy = actorName
                        )
                    } else it
                }
            )
        }
    }

    fun applyCartDiscount(
        discountMinor: Long,
        discountPercent: Int,
        pinOverrideAuthorized: Boolean = false,
        authorizedBy: String = ""
    ) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.APPLY_DISCOUNTS) && !pinOverrideAuthorized) {
            notify("Permission denied: APPLY_DISCOUNTS or Manager PIN override required")
            return
        }
        val actorName = authorizedBy.ifBlank { state.activeMember?.displayName ?: userDisplayName }
        val maxCap = RolePermissionMatrix.maxDiscountPctFor(state.activeMember, state.activeBusiness, currentUserId)
        val afterLines = state.cartItems.sumOf { it.netLineMinor }
        val fixedPct = if (afterLines > 0L) (discountMinor.coerceAtLeast(0L) * 100L) / afterLines else 0L
        if (!pinOverrideAuthorized && (discountPercent > maxCap || fixedPct > maxCap)) {
            notify("Bill discount exceeds your role limit ($maxCap%). Enter Manager PIN to override.")
            return
        }
        localState.update {
            it.copy(
                cartDiscountMinor = discountMinor.coerceAtLeast(0L),
                cartDiscountPercent = discountPercent.coerceIn(0, 100),
                loyaltyPointsRedeemed = 0L,
                appliedPromoCode = "",
                discountSource = if (discountMinor > 0L || discountPercent > 0) "MANUAL" else "NONE",
                discountAppliedBy = actorName,
                managerPinOverrideAuthorized = it.managerPinOverrideAuthorized || pinOverrideAuthorized
            )
        }
    }

    fun applyPromoDiscount(discountMinor: Long, discountPercent: Int, code: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        val normalizedCode = code.trim().uppercase()
        val promo = business.promoCodes.firstOrNull { it.code.trim().equals(normalizedCode, ignoreCase = true) }
        if (promo == null || !PromoCodeValidation.isActiveToday(promo, business.timezone)) {
            notify("Promo code is invalid or outside its active dates.")
            return
        }
        if (state.isOfflineMode && promo.maxUses > 0L) {
            notify("Capped promo codes can only be used while online.")
            return
        }
        val maxCap = RolePermissionMatrix.maxDiscountPctFor(state.activeMember, business, currentUserId)
        val effectivePercent = if (discountPercent > 0) discountPercent.toLong()
            else if (state.cartTotals.subtotalMinor > 0L) (discountMinor.coerceAtLeast(0L) * 100L) / state.cartTotals.subtotalMinor else 0L
        if (!state.hasPermission(PosPermission.APPLY_DISCOUNTS) || effectivePercent > maxCap) {
            notify("Promo discount exceeds your role limit ($maxCap%).")
            return
        }
        localState.update {
            it.copy(
                cartDiscountMinor = discountMinor.coerceAtLeast(0L),
                cartDiscountPercent = discountPercent.coerceIn(0, 100),
                appliedPromoCode = normalizedCode,
                discountSource = "PROMO",
                discountAppliedBy = it.discountAppliedBy.ifBlank { state.activeMember?.displayName ?: userDisplayName }
            )
        }
    }

    suspend fun lookupRepeatVisitCoupon(code: String, customerId: String): Result<RepeatVisitCoupon> {
        val state = uiState.value
        val business = state.activeBusiness
            ?: return Result.failure(IllegalStateException("No active business is selected."))
        if (state.isOfflineMode) {
            return Result.failure(IllegalStateException("Repeat-visit coupons require an online connection."))
        }
        return repository.findRepeatVisitCoupon(business, code, customerId)
    }

    fun applyRepeatVisitCouponDiscount(discountMinor: Long, discountPercent: Int, code: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (state.isOfflineMode || state.selectedCustomer == null) {
            notify(if (state.language == "sw") "Chagua mteja aliyesajiliwa na uunganishe intaneti kutumia kuponi." else "Select the registered customer and connect online to redeem this coupon.")
            return
        }
        val maxCap = RolePermissionMatrix.maxDiscountPctFor(state.activeMember, business, currentUserId)
        val effectivePercent = discountPercent.coerceIn(0, 100).toLong()
        if (!state.hasPermission(PosPermission.APPLY_DISCOUNTS) || effectivePercent > maxCap) {
            notify(if (state.language == "sw") "Kuponi inazidi kikomo cha punguzo cha jukumu lako ($maxCap%)." else "Repeat-visit coupon exceeds your role discount limit ($maxCap%).")
            return
        }
        localState.update {
            it.copy(
                cartDiscountMinor = discountMinor.coerceAtLeast(0L),
                cartDiscountPercent = discountPercent.coerceIn(1, 100),
                appliedPromoCode = code.trim().uppercase(),
                discountSource = "REPEAT_COUPON",
                discountAppliedBy = it.discountAppliedBy.ifBlank { state.activeMember?.displayName ?: userDisplayName }
            )
        }
    }

    fun applyLoyaltyDiscount(points: Long, discountMinor: Long) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.APPLY_DISCOUNTS)) {
            notify("Permission denied: APPLY_DISCOUNTS required")
            return
        }
        val cappedPoints = points.coerceIn(0L, state.selectedCustomer?.loyaltyPoints ?: 0L)
        val afterLines = state.cartItems.sumOf { it.netLineMinor }
        val effectivePercent = if (afterLines > 0L) (discountMinor.coerceAtLeast(0L) * 100L) / afterLines else 0L
        val maxCap = RolePermissionMatrix.maxDiscountPctFor(state.activeMember, state.activeBusiness, currentUserId)
        if (effectivePercent > maxCap) {
            notify("Loyalty discount exceeds your role limit ($maxCap%).")
            return
        }
        localState.update {
            it.copy(
                loyaltyPointsRedeemed = cappedPoints,
                cartDiscountMinor = discountMinor.coerceAtLeast(0L),
                cartDiscountPercent = 0,
                appliedPromoCode = "",
                discountSource = if (cappedPoints > 0L) "LOYALTY" else "NONE"
            )
        }
    }

    fun selectCustomer(customer: Customer?) {
        localState.update { it.copy(selectedCustomer = customer, loyaltyPointsRedeemed = 0L) }
    }

    fun selectRecognizedCustomer(customer: Customer) {
        localState.update { it.copy(selectedCustomer = customer, loyaltyPointsRedeemed = 0L) }
        notify(if (uiState.value.language == "sw") "Mteja ${customer.name} ametambuliwa kwa simu." else "Recognized returning customer ${customer.name} by phone.")
    }

    fun setLoyaltyPointsRedeemed(points: Long) {
        val state = uiState.value
        val available = state.selectedCustomer?.loyaltyPoints ?: 0L
        val capped = points.coerceIn(0L, available)
        localState.update { it.copy(loyaltyPointsRedeemed = capped) }
    }

    fun setTaxEnabled(enabled: Boolean) {
        localState.update { cur ->
            cur.copy(
                taxEnabled = enabled,
                cartItems = cur.cartItems.map { it.copy(taxEnabled = enabled) }
            )
        }
    }

    fun setInvoicePrefixOverride(prefix: String) {
        localState.update { it.copy(invoicePrefixOverride = prefix.trim().uppercase().take(12)) }
    }

    fun setDueDateIso(dueDateIso: String) {
        localState.update { it.copy(selectedDueDateIso = dueDateIso.trim().take(20)) }
    }

    fun setAdditionalCharges(label: String, amountMinor: Long) {
        localState.update {
            it.copy(
                selectedAdditionalChargeLabel = label.trim().take(40),
                selectedAdditionalChargeMinor = amountMinor.coerceAtLeast(0L)
            )
        }
    }

    fun setRoundOffStep(stepMinor: Long?) {
        localState.update { it.copy(selectedRoundOffStepMinor = stepMinor?.coerceIn(0L, 1000L)) }
    }

    fun toggleCartItemUnit(lineIdOrProductId: String) {
        val state = uiState.value
        val targetItem = state.cartItems.firstOrNull { it.lineId == lineIdOrProductId || it.productId == lineIdOrProductId }
        val prod = targetItem?.let { item -> state.products.firstOrNull { it.id == item.productId } }
        localState.update { cur ->
            val updated = cur.cartItems.map { item ->
                if ((item.lineId != lineIdOrProductId && item.productId != lineIdOrProductId) ||
                    item.secondaryUnitName.isBlank() ||
                    item.unitConversionFactor <= 1L
                ) {
                    item
                } else {
                    val factor = item.unitConversionFactor.coerceAtLeast(1L)
                    val nextSecondary = !item.isSecondaryUnit
                    val nextPrice = if (nextSecondary) {
                        (item.unitPriceMinor / factor).coerceAtLeast(0L)
                    } else {
                        item.unitPriceMinor * factor
                    }
                    val nextAvail = if (item.isService) {
                        999_999L
                    } else if (nextSecondary) {
                        prod?.totalAvailableSecondaryUnits() ?: (item.availableStock * factor)
                    } else {
                        prod?.stockQty ?: (item.availableStock / factor).coerceAtLeast(1L)
                    }
                    item.copy(
                        isSecondaryUnit = nextSecondary,
                        unitPriceMinor = nextPrice,
                        availableStock = nextAvail.coerceAtLeast(1L),
                        qty = item.qty.coerceIn(1L, nextAvail.coerceAtLeast(1L)),
                        fractionalQty = null
                    )
                }
            }
            cur.copy(cartItems = updated)
        }
    }

    fun clearCart() {
        localState.update {
            it.copy(
                cartItems = emptyList(),
                selectedCustomer = null,
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                loyaltyPointsRedeemed = 0L,
                appliedPromoCode = "",
                discountSource = "NONE",
                invoicePrefixOverride = "",
                selectedDueDateIso = "",
                selectedAdditionalChargeLabel = "",
                selectedAdditionalChargeMinor = 0L,
                selectedRoundOffStepMinor = null,
                loadedQuotationId = null,
                sourceSaleDocId = null,
                sourceStoreOrderId = null,
                zeroPriceEditProduct = null,
                discountAppliedBy = "",
                managerPinOverrideAuthorized = false
            )
        }
    }

    fun holdCurrentSale(note: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        if (state.cartItems.isEmpty()) return
        val actorName = state.activeMember?.displayName ?: userDisplayName
        val label = note.trim().ifBlank { state.selectedCustomer?.name ?: "Held sale" }
        viewModelScope.launch {
            repository.parkCartLocally(
                businessId = biz.id,
                branchId = branch.id,
                customer = state.selectedCustomer,
                cartItems = state.cartItems,
                discountMinor = state.cartDiscountMinor,
                discountPercent = state.cartDiscountPercent,
                note = label,
                cashierUid = currentUserId,
                cashierName = actorName,
                taxEnabled = state.taxEnabled,
                additionalChargeLabel = state.selectedAdditionalChargeLabel,
                additionalChargeMinor = state.selectedAdditionalChargeMinor,
                roundOffStepMinor = state.selectedRoundOffStepMinor ?: biz.roundOffStepMinor,
                totalMinor = state.cartTotals.totalMinor,
                stockReserved = biz.reserveStockForParkedBills
            )
            clearCart()
            notify(
                if (biz.reserveStockForParkedBills) "Sale '$label' parked (stock reserved)"
                else "Sale '$label' parked (stock not reserved)"
            )
        }
    }

    fun resumeParkedCart(parked: ParkedCartEntity) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.REOPEN_HELD_BILL) &&
            !state.hasPermission(PosPermission.EDIT_TRANSACTIONS) &&
            !state.hasPermission(PosPermission.CREATE_SALES)
        ) {
            notify("Permission denied: REOPEN_HELD_BILL required")
            return
        }
        val parsedItems = repository.parseCartItemsJson(parked.itemsJson)
        val customer = state.customers.firstOrNull { it.id == parked.customerId }
        val useWholesale = customer?.priceTier == "WHOLESALE"
        var repricedCount = 0
        val recalculatedItems = parsedItems.map { item ->
            val liveProd = state.products.firstOrNull { it.id == item.productId }
            if (liveProd == null) {
                item
            } else {
                val basePrice = if (useWholesale && liveProd.wholesalePriceMinor > 0L) {
                    liveProd.wholesalePriceMinor
                } else {
                    liveProd.sellingPriceMinor
                }
                val livePrice = if (item.isSecondaryUnit && item.unitConversionFactor > 1L) {
                    (basePrice / item.unitConversionFactor.coerceAtLeast(1L)).coerceAtLeast(0L)
                } else {
                    basePrice
                }
                val updatedAvail = if (item.isService) 999_999L else liveProd.stockQty
                if (!item.isPriceOverridden && livePrice > 0L && livePrice != item.unitPriceMinor) {
                    repricedCount++
                    item.copy(
                        unitPriceMinor = livePrice,
                        originalUnitPriceMinor = livePrice,
                        availableStock = updatedAvail,
                        taxRateBps = liveProd.taxRateBps,
                        unitCostMinor = liveProd.purchasePriceMinor
                    )
                } else {
                    item.copy(availableStock = updatedAvail)
                }
            }
        }
        localState.update {
            it.copy(
                cartItems = recalculatedItems,
                selectedCustomer = customer,
                cartDiscountMinor = parked.discountMinor,
                cartDiscountPercent = parked.discountPercent,
                loyaltyPointsRedeemed = 0L,
                appliedPromoCode = "",
                discountSource = if (parked.discountMinor > 0L || parked.discountPercent > 0) "MANUAL" else "NONE",
                taxEnabled = parked.taxEnabled,
                selectedAdditionalChargeLabel = parked.additionalChargeLabel,
                selectedAdditionalChargeMinor = parked.additionalChargeMinor,
                selectedRoundOffStepMinor = if (parked.roundOffStepMinor > 0L) parked.roundOffStepMinor else null
            )
        }
        viewModelScope.launch {
            repository.removeParkedCart(parked.localId)
            notify(
                if (repricedCount > 0) "Resumed parked bill · $repricedCount item price(s) updated to current catalog"
                else "Resumed parked bill"
            )
        }
    }

    fun deleteParkedCart(localId: String) {
        if (!uiState.value.hasPermission(PosPermission.REOPEN_HELD_BILL) &&
            !uiState.value.hasPermission(PosPermission.EDIT_TRANSACTIONS)
        ) {
            notify("Permission denied: REOPEN_HELD_BILL or EDIT_TRANSACTIONS required")
            return
        }
        viewModelScope.launch {
            repository.removeParkedCart(localId)
            notify("Parked transaction cancelled")
        }
    }

    private fun checkoutRequestFingerprint(
        businessId: String,
        branchId: String,
        cashierUid: String,
        customerId: String,
        cartItems: List<CartItem>,
        cartDiscountMinor: Long,
        cartDiscountPercent: Int,
        payments: List<SplitPaymentEntry>,
        notes: String,
        prescriptionRef: String,
        tableName: String,
        sourceQuotationId: String?,
        cashSessionId: String?,
        promoCode: String,
        discountSource: String,
        walkInCustomerName: String = "",
        walkInCustomerPhone: String = ""
    ): String = JSONObject().apply {
        put("businessId", businessId)
        put("branchId", branchId)
        put("cashierUid", cashierUid)
        put("customerId", customerId)
        put("customerName", walkInCustomerName.trim())
        put("customerPhone", walkInCustomerPhone.trim())
        put("cartDiscountMinor", cartDiscountMinor)
        put("cartDiscountPercent", cartDiscountPercent)
        put("promoCode", promoCode.trim().uppercase())
        put("discountSource", discountSource)
        put("sourceQuotationId", sourceQuotationId.orEmpty())
        put("cashSessionId", cashSessionId.orEmpty())
        put("items", JSONArray().apply {
            cartItems.forEach { item ->
                put(
                    JSONObject().apply {
                        put("productId", item.productId)
                        put("sku", item.sku)
                        put("qty", item.qty)
                        put("unitPriceMinor", item.unitPriceMinor)
                        put("unitCostMinor", item.unitCostMinor)
                        put("lineDiscountMinor", item.lineDiscountMinor)
                        put("taxRateBps", item.taxRateBps)
                        put("taxCalculationType", item.taxCalculationType.name)
                        put("fixedTaxMinorPerUnit", item.fixedTaxMinorPerUnit)
                        put("netLineMinor", item.netLineMinor)
                    }
                )
            }
        })
        put("payments", JSONArray().apply {
            payments.forEach { payment ->
                put(
                    JSONObject().apply {
                        put("method", payment.method.name)
                        put("amountMinor", payment.amountMinor)
                        put("reference", payment.reference.trim())
                    }
                )
            }
        })
        put("notes", notes.take(300))
        put("prescriptionRef", prescriptionRef.take(120))
        put("tableName", tableName.take(80))
    }.toString()

    fun submitSale(
        payments: List<SplitPaymentEntry>,
        notes: String = "",
        prescriptionRef: String = "",
        tableName: String = "",
        openReceipt: Boolean = true,
        managerPinOverrideAuthorized: Boolean = false,
        walkInCustomerName: String = "",
        walkInCustomerPhone: String = "",
        marketingConsent: Boolean = false,
        reminderAtEpochMs: Long = 0L,
        allowSeparateProfileOnSharedPhone: Boolean = false
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        val normalizedWalkInPhone = if (walkInCustomerPhone.isBlank()) "" else {
            PhoneNormalizer.toE164Tz(walkInCustomerPhone) ?: run {
                notify(if (state.language == "sw") "Weka namba halali ya Tanzania." else "Enter a valid Tanzanian phone number.")
                return
            }
        }
        val effectivePinOverride = managerPinOverrideAuthorized || state.managerPinOverrideAuthorized
        val needsRx = state.cartItems.any { it.requiresPrescription }
        if (needsRx && biz.enablePharmacyModule) {
            if (!state.hasPermission(PosPermission.DISPENSE_PRESCRIPTION)) {
                notify("Permission denied: DISPENSE_PRESCRIPTION required for controlled medication")
                return
            }
            if (prescriptionRef.isBlank()) {
                notify("Prescription reference is required for controlled products")
                return
            }
        }
        val actorName = state.activeMember?.displayName ?: userDisplayName
        val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
        val sourceQuoteId = localState.value.loadedQuotationId
        val sourceDocId = localState.value.sourceSaleDocId
        val sourceStoreId = localState.value.sourceStoreOrderId
        val redeemPts = localState.value.loyaltyPointsRedeemed
        val requestFingerprint = checkoutRequestFingerprint(
            businessId = biz.id,
            branchId = branch.id,
            cashierUid = currentUserId,
            customerId = state.selectedCustomer?.id.orEmpty(),
            cartItems = state.cartItems,
            cartDiscountMinor = state.cartDiscountMinor,
            cartDiscountPercent = state.cartDiscountPercent,
            payments = payments,
            notes = notes,
            prescriptionRef = prescriptionRef,
            tableName = tableName,
            sourceQuotationId = sourceQuoteId ?: sourceDocId ?: sourceStoreId,
            cashSessionId = state.openCashSession?.id,
            promoCode = state.appliedPromoCode,
            discountSource = state.discountSource,
            walkInCustomerName = walkInCustomerName,
            walkInCustomerPhone = normalizedWalkInPhone
        )
        val idempotencyKey = checkoutRequestKeys.getOrPut(requestFingerprint) {
            "idem_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        }
        if (activeCheckoutFingerprints.isNotEmpty()) {
            notify("Another checkout is already being processed. Wait for its result before starting another sale.")
            return
        }
        activeCheckoutFingerprints.add(requestFingerprint)

        viewModelScope.launch {
            try {
                var saleCustomer = state.selectedCustomer
                if (saleCustomer == null && (normalizedWalkInPhone.isNotBlank() || walkInCustomerName.isNotBlank())) {
                    if (!allowSeparateProfileOnSharedPhone && normalizedWalkInPhone.isNotBlank()) {
                        saleCustomer = state.customers.firstOrNull {
                            (it.normalizedPhone.ifBlank { PhoneNormalizer.toE164Tz(it.phone).orEmpty() }) == normalizedWalkInPhone
                        }
                    }
                    if (saleCustomer == null) {
                        val customerToCreate = Customer(
                            businessId = biz.id,
                            ownerId = biz.ownerId,
                            memberUids = biz.memberUids,
                            name = walkInCustomerName.trim().ifBlank { "Walk-in Customer" }.take(120),
                            phone = normalizedWalkInPhone,
                            normalizedPhone = normalizedWalkInPhone,
                            category = "Retail",
                            priceTier = "RETAIL",
                            visitCountInitialized = true,
                            source = if (allowSeparateProfileOnSharedPhone) "CRM" else "POS_WALKIN",
                            marketingConsent = marketingConsent
                        )
                        val createResult = if (allowSeparateProfileOnSharedPhone || normalizedWalkInPhone.isBlank()) {
                            repository.saveCustomer(biz, customerToCreate, forceCreate = true)
                        } else {
                            repository.savePosWalkInCustomer(biz, customerToCreate)
                        }
                        val customerId = createResult.getOrElse { error ->
                            notify(if (state.language == "sw") "Haikuwezekana kuhifadhi taarifa za mteja." else error.message ?: "Could not save customer profile")
                            return@launch
                        }
                        saleCustomer = customerToCreate.copy(id = customerId)
                    }
                }
                val saleCustomerPhone = normalizedWalkInPhone.ifBlank {
                    PhoneNormalizer.toE164Tz(saleCustomer?.phone.orEmpty()).orEmpty()
                }
                val saleCustomerName = walkInCustomerName.trim().ifBlank {
                    saleCustomer?.name.orEmpty()
                }
                val roundStep = state.selectedRoundOffStepMinor ?: biz.roundOffStepMinor
                val res = repository.completeSaleAtomic(
                    business = biz,
                    branchId = branch.id,
                    cashierName = actorName,
                    cashierRole = actorRole,
                    customer = saleCustomer,
                    walkInCustomerName = saleCustomerName,
                    walkInCustomerPhone = saleCustomerPhone,
                    cartItems = state.cartItems,
                    cartDiscountMinor = state.cartDiscountMinor,
                    cartDiscountPercent = state.cartDiscountPercent,
                    payments = payments,
                    activeCashSessionId = state.openCashSession?.id,
                    idempotencyKey = idempotencyKey,
                    notes = notes,
                    isOfflineMode = state.isOfflineMode,
                    prescriptionRef = prescriptionRef,
                    tableName = tableName,
                    sourceQuotationId = sourceQuoteId,
                    loyaltyPointsRedeemed = redeemPts,
                    sourceSaleDocId = sourceDocId,
                    sourceStoreOrderId = sourceStoreId,
                    promoCode = state.appliedPromoCode,
                    discountSource = state.discountSource,
                    taxEnabled = state.taxEnabled,
                    invoicePrefixOverride = state.invoicePrefixOverride,
                    dueDateIso = state.selectedDueDateIso,
                    reminderAtEpochMs = reminderAtEpochMs,
                    additionalChargeLabel = state.selectedAdditionalChargeLabel,
                    additionalChargeMinor = state.selectedAdditionalChargeMinor,
                    roundOffStepMinor = roundStep,
                    discountAppliedBy = state.discountAppliedBy.ifBlank { if (state.cartTotals.totalDiscountMinor > 0L) actorName else "" },
                    managerPinOverrideAuthorized = effectivePinOverride,
                    actorMember = state.activeMember
                )
                res.onSuccess { sub ->
                    checkoutRequestKeys.remove(requestFingerprint)
                    val shouldApplyLegacyLocalStock = when (sub) {
                        is SaleSubmissionResult.Synchronized -> !sub.isReplay
                        is SaleSubmissionResult.QueuedOffline -> !sub.isReplay
                    }
                    if (shouldApplyLegacyLocalStock) {
                        state.cartItems.filter { it.productId.startsWith("local_room_") }.forEach { item ->
                            val roomId = item.productId.removePrefix("local_room_").toIntOrNull()
                            if (roomId != null) {
                                productDao.decrementStock(roomId, item.effectiveStockUnitsForDeduction.toInt())
                            }
                        }
                    }

                    val totals = state.cartTotals
                    val paymentResult = PosCalculator.calculatePayments(totals.totalMinor, payments)
                    val actualPaid = paymentResult.settledCashAndNonCashMinor
                    val creditDue = paymentResult.creditChargeMinor
                    val resolvedPayStatus = CustomerDebtEngine.resolvePaymentStatus(
                        totalMinor = totals.totalMinor,
                        paidMinor = actualPaid,
                        dueAmountMinor = creditDue
                    )
                    val receiptNum = when (sub) {
                        is SaleSubmissionResult.Synchronized -> sub.receiptNumber
                        is SaleSubmissionResult.QueuedOffline -> sub.receiptNumber
                    }
                    val saleDocId = when (sub) {
                        is SaleSubmissionResult.Synchronized -> sub.saleId
                        is SaleSubmissionResult.QueuedOffline -> sub.localId
                    }
                    if (reminderAtEpochMs > 0L && creditDue > 0L && saleCustomer != null && sub is SaleSubmissionResult.Synchronized) {
                        val reminderMsg = CustomerDebtEngine.renderReminderMessage(
                            business = biz,
                            customer = saleCustomer,
                            amountDueMinor = creditDue,
                            dueDateIso = state.selectedDueDateIso,
                            invoiceRef = receiptNum,
                            isSwahili = state.language == "sw"
                        )
                        repository.suiteRepo.saveDebtReminder(
                            business = biz,
                            reminder = DebtReminder(
                                businessId = biz.id,
                                customerId = saleCustomer.id,
                                customerName = saleCustomerName.ifBlank { saleCustomer.name },
                                customerPhone = saleCustomerPhone.ifBlank { saleCustomer.phone },
                                saleId = saleDocId,
                                receiptNumber = receiptNum,
                                title = "Payment Reminder: $receiptNum",
                                message = reminderMsg,
                                channel = saleCustomer.preferredContactMethod.takeIf { it in setOf("WHATSAPP", "SMS", "CALL") } ?: "PUSH",
                                scheduledEpochMs = reminderAtEpochMs,
                                dueDateIso = state.selectedDueDateIso,
                                amountDueMinor = creditDue,
                                status = "SCHEDULED"
                            ),
                            actorName = actorName
                        )
                    }
                    if (saleCustomerPhone.isNotBlank() && totals.totalMinor > 0L) {
                        val smsLangSw = state.language == "sw"
                        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                val smsRepo = space.altavox.data.sms.SmsRepository.createStandalone(appContext)
                                smsRepo.dispatchAutomatedEventIfEligible(
                                    businessId = biz.id,
                                    branchId = branch.id,
                                    category = space.altavox.domain.sms.SmsCategory.SALES_RECEIPT,
                                    rawPhone = saleCustomerPhone,
                                    customerId = saleCustomer?.id.orEmpty(),
                                    customerName = saleCustomerName.ifBlank { "Customer" },
                                    sourceEntityType = "SALE",
                                    sourceEntityId = saleDocId,
                                    variables = mapOf(
                                        "business_name" to biz.name,
                                        "customer_name" to saleCustomerName.ifBlank { "Customer" },
                                        "receipt_number" to receiptNum,
                                        "currency" to biz.currency,
                                        "amount" to MoneyFormatter.formatAmountOnly(totals.totalMinor, biz.currency)
                                    ),
                                    isSwahili = smsLangSw,
                                    respectQuietHours = false
                                )
                            }
                        }
                    }

                    val receiptSale = Sale(
                        id = saleDocId,
                        businessId = biz.id,
                        branchId = branch.id,
                        receiptNumber = receiptNum,
                        invoicePrefix = state.invoicePrefixOverride.ifBlank { biz.prefixFor("SALE") },
                        idempotencyKey = idempotencyKey,
                        cashierUid = currentUserId,
                        cashierName = actorName,
                        customerId = saleCustomer?.id.orEmpty(),
                        customerName = saleCustomerName.ifBlank { "Walk-in Customer" },
                        customerPhone = saleCustomerPhone,
                        repeatVisitCouponCode = (sub as? SaleSubmissionResult.Synchronized)?.repeatVisitCouponCode.orEmpty(),
                        status = when (sub) {
                            is SaleSubmissionResult.Synchronized -> "COMPLETED"
                            is SaleSubmissionResult.QueuedOffline -> "QUEUED_OFFLINE"
                        },
                        paymentStatus = resolvedPayStatus,
                        dueDateIso = state.selectedDueDateIso,
                        reminderAtEpochMs = reminderAtEpochMs,
                        taxEnabled = state.taxEnabled,
                        subtotalMinor = totals.subtotalMinor,
                        discountMinor = totals.totalDiscountMinor,
                        discountAppliedBy = state.discountAppliedBy.ifBlank { if (totals.totalDiscountMinor > 0L) actorName else "" },
                        promoCode = state.appliedPromoCode,
                        discountSource = state.discountSource,
                        taxMinor = totals.taxMinor,
                        additionalChargeLabel = totals.additionalChargeLabel,
                        additionalChargeMinor = totals.additionalChargeMinor,
                        roundOffMinor = totals.roundOffMinor,
                        totalMinor = totals.totalMinor,
                        paidMinor = actualPaid,
                        balanceMinor = creditDue,
                        balanceDueMinor = creditDue,
                        dueAmountMinor = creditDue,
                        changeDueMinor = paymentResult.changeDueMinor,
                        paymentSummary = payments.joinToString(" + ") { it.method.label },
                        syncStatus = when (sub) {
                            is SaleSubmissionResult.Synchronized -> "SYNCHRONIZED"
                            is SaleSubmissionResult.QueuedOffline -> "PENDING"
                        },
                        prescriptionRef = prescriptionRef,
                        tableName = tableName,
                        items = state.cartItems.map { item ->
                            mapOf(
                                "productId" to item.productId,
                                "name" to item.name,
                                "sku" to item.sku,
                                "barcode" to item.barcode,
                                "qty" to item.effectiveStockUnitsForDeduction,
                                "qtyDecimal" to item.effectiveQty.stripTrailingZeros().toPlainString(),
                                "unitPriceMinor" to item.unitPriceMinor,
                                "unitCostMinor" to item.unitCostMinor,
                                "lineDiscountMinor" to item.effectiveLineDiscountMinor,
                                "lineDiscountPercent" to item.lineDiscountPercent,
                                "taxRateBps" to item.taxRateBps,
                                "taxCalculationType" to item.taxCalculationType.name,
                                "fixedTaxMinorPerUnit" to item.fixedTaxMinorPerUnit,
                                "netLineMinor" to item.netLineMinor
                            )
                        }
                    )
                    localState.update { current ->
                        val cartUnchanged =
                            current.cartItems == state.cartItems &&
                                current.selectedCustomer?.id == state.selectedCustomer?.id &&
                                current.cartDiscountMinor == state.cartDiscountMinor &&
                                current.cartDiscountPercent == state.cartDiscountPercent &&
                                current.loadedQuotationId == sourceQuoteId
                        current.copy(
                            cartItems = if (cartUnchanged) emptyList() else current.cartItems,
                            selectedCustomer = if (cartUnchanged) null else current.selectedCustomer,
                            cartDiscountMinor = if (cartUnchanged) 0L else current.cartDiscountMinor,
                            cartDiscountPercent = if (cartUnchanged) 0 else current.cartDiscountPercent,
                            loyaltyPointsRedeemed = if (cartUnchanged) 0L else current.loyaltyPointsRedeemed,
                            appliedPromoCode = if (cartUnchanged) "" else current.appliedPromoCode,
                            discountSource = if (cartUnchanged) "NONE" else current.discountSource,
                            invoicePrefixOverride = if (cartUnchanged) "" else current.invoicePrefixOverride,
                            selectedDueDateIso = if (cartUnchanged) "" else current.selectedDueDateIso,
                            selectedAdditionalChargeLabel = if (cartUnchanged) "" else current.selectedAdditionalChargeLabel,
                            selectedAdditionalChargeMinor = if (cartUnchanged) 0L else current.selectedAdditionalChargeMinor,
                            selectedRoundOffStepMinor = if (cartUnchanged) null else current.selectedRoundOffStepMinor,
                            loadedQuotationId = if (cartUnchanged) null else current.loadedQuotationId,
                            sourceSaleDocId = if (cartUnchanged) null else current.sourceSaleDocId,
                            sourceStoreOrderId = if (cartUnchanged) null else current.sourceStoreOrderId,
                            discountAppliedBy = if (cartUnchanged) "" else current.discountAppliedBy,
                            managerPinOverrideAuthorized = if (cartUnchanged) false else current.managerPinOverrideAuthorized,
                            lastCompletedSale = if (openReceipt) receiptSale else current.lastCompletedSale,
                            lastSyncSuccessEpochMs = if (sub is SaleSubmissionResult.Synchronized) System.currentTimeMillis() else current.lastSyncSuccessEpochMs,
                            snackbarMessage = when (sub) {
                                is SaleSubmissionResult.Synchronized -> "Sale ${sub.receiptNumber} completed"
                                is SaleSubmissionResult.QueuedOffline -> "Saved offline (${sub.receiptNumber}), will sync when online"
                            }
                        )
                    }
                    if (shouldApplyLegacyLocalStock) {
                        val deductedByProduct = state.cartItems
                            .filterNot { it.isService }
                            .groupBy { it.productId }
                            .mapValues { (_, items) -> items.sumOf { it.effectiveStockUnitsForDeduction } }
                        if (deductedByProduct.isNotEmpty()) {
                            val projected = state.products.map { product ->
                                val dec = deductedByProduct[product.id] ?: 0L
                                if (dec > 0L) product.copy(stockQty = (product.stockQty - dec).coerceAtLeast(0L)) else product
                            }
                            evaluateLowStockAlertsAfterChange(
                                businessId = biz.id,
                                businessName = biz.name,
                                language = state.language,
                                products = projected
                            )
                        }
                    }
                }.onFailure { err ->
                    // Keep the same key and cart so a retry cannot create a second sale.
                    notify(err.message ?: "Checkout failed")
                }
            } finally {
                activeCheckoutFingerprints.remove(requestFingerprint)
            }
        }
    }

    fun saveAsQuotation(notes: String = "") {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        if (state.cartItems.isEmpty()) return
        viewModelScope.launch {
            repository.saveQuotation(
                business = biz,
                branchId = branch.id,
                cashierName = state.activeMember?.displayName ?: userDisplayName,
                customer = state.selectedCustomer,
                cartItems = state.cartItems,
                cartDiscountMinor = state.cartDiscountMinor,
                cartDiscountPercent = state.cartDiscountPercent,
                notes = notes
            ).onSuccess { quoteNum ->
                clearCart()
                notify("Quotation $quoteNum saved")
            }.onFailure { err ->
                notify(err.message ?: "Failed to save quotation")
            }
        }
    }

    fun convertQuotationToCart(quote: Sale) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        val loadedItems = quote.items.mapNotNull { m ->
            val pid = m["productId"] as? String ?: return@mapNotNull null
            val prod = state.products.firstOrNull { it.id == pid }
            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
            val price = (m["unitPriceMinor"] as? Number)?.toLong() ?: (prod?.sellingPriceMinor ?: 0L)
            CartItem(
                productId = pid,
                name = m["name"] as? String ?: prod?.name ?: "Item",
                sku = m["sku"] as? String ?: prod?.sku ?: "",
                unit = prod?.unit ?: "Pcs",
                qty = qty,
                availableStock = prod?.stockQty ?: qty,
                unitCostMinor = (m["unitCostMinor"] as? Number)?.toLong() ?: prod?.purchasePriceMinor ?: 0L,
                unitPriceMinor = price,
                lineDiscountMinor = (m["lineDiscountMinor"] as? Number)?.toLong() ?: 0L,
                taxRateBps = (m["taxRateBps"] as? Number)?.toLong() ?: prod?.taxRateBps ?: 1800L,
                taxCalculationType = runCatching { TaxCalculationType.valueOf((m["taxCalculationType"] as? String) ?: prod?.taxCalculationType ?: "PERCENTAGE") }.getOrDefault(TaxCalculationType.PERCENTAGE),
                fixedTaxMinorPerUnit = (m["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: prod?.fixedTaxMinorPerUnit ?: 0L,
                requiresPrescription = prod?.requiresPrescription ?: false,
                expiryDateIso = prod?.expiryDateIso ?: ""
            )
        }
        val customer = state.customers.firstOrNull { it.id == quote.customerId }
        val lineDiscSum = loadedItems.sumOf { it.lineDiscountMinor }
        val remainingCartDiscount = (quote.discountMinor - lineDiscSum).coerceAtLeast(0L)
        localState.update {
            it.copy(
                cartItems = loadedItems,
                selectedCustomer = customer,
                cartDiscountMinor = remainingCartDiscount,
                cartDiscountPercent = 0,
                loadedQuotationId = quote.id,
                sourceSaleDocId = null,
                sourceStoreOrderId = null,
                snackbarMessage = "Loaded quotation ${quote.receiptNumber} into POS cart"
            )
        }
    }

    fun loadSaleDocumentToCart(doc: SaleDocument) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        val loadedItems = doc.items.mapNotNull { m ->
            val pid = m["productId"] as? String ?: return@mapNotNull null
            val prod = state.products.firstOrNull { it.id == pid }
            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
            val price = (m["unitPriceMinor"] as? Number)?.toLong() ?: (prod?.sellingPriceMinor ?: 0L)
            CartItem(
                productId = pid,
                name = m["name"] as? String ?: prod?.name ?: "Item",
                sku = m["sku"] as? String ?: prod?.sku ?: "",
                unit = prod?.unit ?: "Pcs",
                qty = qty,
                availableStock = prod?.stockQty ?: qty,
                unitCostMinor = (m["unitCostMinor"] as? Number)?.toLong() ?: prod?.purchasePriceMinor ?: 0L,
                unitPriceMinor = price,
                lineDiscountMinor = (m["lineDiscountMinor"] as? Number)?.toLong() ?: 0L,
                taxRateBps = (m["taxRateBps"] as? Number)?.toLong() ?: prod?.taxRateBps ?: 1800L,
                taxCalculationType = runCatching { TaxCalculationType.valueOf((m["taxCalculationType"] as? String) ?: prod?.taxCalculationType ?: "PERCENTAGE") }.getOrDefault(TaxCalculationType.PERCENTAGE),
                fixedTaxMinorPerUnit = (m["fixedTaxMinorPerUnit"] as? Number)?.toLong() ?: prod?.fixedTaxMinorPerUnit ?: 0L,
                requiresPrescription = prod?.requiresPrescription ?: false,
                expiryDateIso = prod?.expiryDateIso ?: ""
            )
        }
        val customer = state.customers.firstOrNull { it.id == doc.customerId }
        localState.update {
            it.copy(
                cartItems = loadedItems,
                selectedCustomer = customer,
                cartDiscountMinor = doc.discountMinor.coerceAtLeast(0L),
                cartDiscountPercent = 0,
                loyaltyPointsRedeemed = 0L,
                appliedPromoCode = "",
                discountSource = if (doc.discountMinor > 0L) "MANUAL" else "NONE",
                loadedQuotationId = null,
                sourceSaleDocId = doc.id,
                sourceStoreOrderId = null,
                snackbarMessage = "Loaded ${doc.docNumber} into POS cart"
            )
        }
    }

    fun loadStoreOrderToCart(order: StoreOrder) {
        val state = uiState.value
        if (!state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        val loadedItems = order.items.mapNotNull { m ->
            val pid = m["productId"] as? String ?: return@mapNotNull null
            val prod = state.products.firstOrNull { it.id == pid }
            val qty = (m["qty"] as? Number)?.toLong() ?: 1L
            val price = (m["unitPriceMinor"] as? Number)?.toLong() ?: (prod?.sellingPriceMinor ?: 0L)
            CartItem(
                productId = pid,
                name = m["name"] as? String ?: prod?.name ?: "Item",
                sku = m["sku"] as? String ?: prod?.sku ?: "",
                unit = prod?.unit ?: "Pcs",
                qty = qty,
                availableStock = prod?.stockQty ?: qty,
                unitCostMinor = prod?.purchasePriceMinor ?: 0L,
                unitPriceMinor = price,
                taxRateBps = prod?.taxRateBps ?: 1800L,
                requiresPrescription = prod?.requiresPrescription ?: false,
                expiryDateIso = prod?.expiryDateIso ?: ""
            )
        }
        val customer = state.customers.firstOrNull {
            it.phone.isNotBlank() && it.phone == order.customerPhone
        }
        localState.update {
            it.copy(
                cartItems = loadedItems,
                selectedCustomer = customer,
                cartDiscountMinor = 0L,
                cartDiscountPercent = 0,
                loyaltyPointsRedeemed = 0L,
                appliedPromoCode = "",
                discountSource = "NONE",
                loadedQuotationId = null,
                sourceSaleDocId = null,
                sourceStoreOrderId = order.id,
                snackbarMessage = "Loaded online order ${order.orderNumber} into POS cart"
            )
        }
    }

    fun saveDiningTable(table: DiningTable) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES) && !state.hasPermission(PosPermission.EDIT_TRANSACTIONS)) {
            notify("Permission denied: CREATE_SALES or EDIT_TRANSACTIONS required")
            return
        }
        viewModelScope.launch {
            repository.saveDiningTable(biz, branch.id, table)
                .onSuccess { notify("Table ${table.name} updated") }
                .onFailure { notify(it.message ?: "Failed to update table") }
        }
    }

    fun toggleProductQuarantine(product: Product, quarantine: Boolean, reason: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        viewModelScope.launch {
            repository.toggleProductQuarantine(
                business = biz,
                product = product,
                quarantine = quarantine,
                reason = reason,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess {
                notify(if (quarantine) "${product.name} quarantined" else "${product.name} released")
            }.onFailure {
                notify(it.message ?: "Quarantine update failed")
            }
        }
    }

    fun dismissLastReceipt() {
        localState.update { it.copy(lastCompletedSale = null) }
    }

    fun showReceiptPreview(sale: Sale) {
        localState.update { it.copy(lastCompletedSale = sale) }
    }

    fun processRefund(
        sale: Sale,
        amountMinor: Long,
        reason: String,
        isExchange: Boolean,
        restoreInventory: Boolean,
        returnedItems: List<ReturnLineItem> = emptyList()
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.PROCESS_REFUNDS)) {
            notify("Permission denied: PROCESS_REFUNDS required")
            return
        }

        val itemSig = returnedItems.filter { it.returnedQty > 0L }
            .joinToString(",") { "${it.productId}:${it.returnedQty}:${it.disposition}" }
        val requestFingerprint = listOf(
            sale.id,
            amountMinor.toString(),
            reason.trim(),
            isExchange.toString(),
            restoreInventory.toString(),
            itemSig
        ).joinToString("|")
        val requestIdempotencyKey = refundRequestKeys.getOrPut(requestFingerprint) {
            UUID.randomUUID().toString()
        }

        if (!activeRefundSaleIds.add(sale.id)) {
            notify("A refund for this sale is already being processed.")
            return
        }

        viewModelScope.launch {
            try {
                repository.processRefundAtomic(
                    business = biz,
                    sale = sale,
                    refundAmountMinor = amountMinor,
                    reason = reason,
                    isExchange = isExchange,
                    restoreInventory = restoreInventory,
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name,
                    activeCashSessionId = state.openCashSession?.id,
                    idempotencyKey = requestIdempotencyKey,
                    returnedItems = returnedItems
                ).onSuccess {
                    refundRequestKeys.remove(requestFingerprint)
                    notify(if (isExchange) "Exchange / Credit Note processed" else "Credit Note / Refund processed")
                }.onFailure {
                    // Keep the same request key so a retry after a lost response cannot duplicate a refund.
                    notify(it.message ?: "Refund failed")
                }
            } finally {
                activeRefundSaleIds.remove(sale.id)
            }
        }
    }

    fun voidSale(sale: Sale, reason: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.VOID_SALE)) {
            notify("Permission denied: VOID_SALE required")
            return
        }
        viewModelScope.launch {
            repository.voidSaleAtomic(
                business = biz,
                sale = sale,
                reason = reason,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name,
                actorMember = state.activeMember
            ).onSuccess {
                notify("Sale ${sale.receiptNumber} voided & audited")
            }.onFailure {
                notify(it.message ?: "Failed to void sale")
            }
        }
    }

    // -------------------------------------------------------------------------
    // Offline Sync, Workspace, Inventory, CRM, Finance & Admin Actions
    // -------------------------------------------------------------------------
    fun toggleOfflineMode(enabled: Boolean) {
        localState.update {
            it.copy(
                isOfflineMode = enabled,
                snackbarMessage = if (enabled) "Switched to Offline Mode — sales queue locally" else "Online Mode active"
            )
        }
        if (!enabled) {
            syncOfflineQueueNow()
        }
    }

    fun syncOfflineQueueNow() {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (state.isOfflineMode) {
            notify("Disable Offline Mode to sync queued transactions")
            return
        }
        viewModelScope.launch {
            localState.update { it.copy(isSyncingQueue = true, syncErrorMessage = null) }
            try {
                val actorName = state.activeMember?.displayName ?: userDisplayName
                val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                val summary = repository.syncPendingOfflineSales(
                    business = biz,
                    cashierName = actorName,
                    cashierRole = actorRole
                )
                val expenseSync = repository.syncPendingOfflineExpenses(
                    business = biz,
                    actorName = actorName,
                    actorRole = actorRole
                )
                val imageSync = repository.catalogImageLifecycleRepository.syncPendingJobs(
                    business = biz,
                    forceImmediate = true
                )
                val transferSynced = repository.syncQueuedStockTransfers(
                    business = biz,
                    actorName = actorName,
                    actorRole = actorRole
                ).getOrDefault(0)
                val debtPaymentsSynced = repository.suiteRepo.syncPendingDebtPayments(
                    business = biz,
                    actorName = actorName,
                    actorRole = actorRole
                ).getOrDefault(0)
                val hasPartialIssues =
                    summary.failedCount > 0 ||
                        summary.reconciliationCount > 0 ||
                        expenseSync.failedCount > 0 ||
                        imageSync.failedRetryableCount > 0 ||
                        imageSync.failedPermanentCount > 0
                localState.update {
                    it.copy(
                        isSyncingQueue = false,
                        lastSyncSuccessEpochMs = System.currentTimeMillis(),
                        syncErrorMessage = if (hasPartialIssues) {
                            buildList {
                                if (summary.failedCount > 0) add("${summary.failedCount} sales failed")
                                if (summary.reconciliationCount > 0) add("${summary.reconciliationCount} need review")
                                if (expenseSync.failedCount > 0) add("${expenseSync.failedCount} expenses failed")
                                val imgFail = imageSync.failedRetryableCount + imageSync.failedPermanentCount
                                if (imgFail > 0) add("$imgFail images failed")
                            }.joinToString(", ")
                        } else null,
                        snackbarMessage = buildString {
                            append("Sync complete: ${summary.syncedCount} sales, ${expenseSync.syncedCount} expenses, ${imageSync.uploadedCount} images")
                            if (transferSynced > 0) append(", $transferSynced transfers")
                            if (debtPaymentsSynced > 0) append(", $debtPaymentsSynced debt payments")
                            append(" synced")
                            if (hasPartialIssues) {
                                append(" (${summary.failedCount} sales failed, ${summary.reconciliationCount} review, ")
                                append("${expenseSync.failedCount} expenses failed, ")
                                append("${imageSync.failedRetryableCount + imageSync.failedPermanentCount} images failed)")
                            }
                        }
                    )
                }
            } catch (err: Exception) {
                localState.update {
                    it.copy(
                        isSyncingQueue = false,
                        syncErrorMessage = err.message ?: "Synchronization failed",
                        snackbarMessage = err.message ?: "Synchronization failed"
                    )
                }
            }
        }
    }

    fun requeueOfflineSale(localId: String) {
        val businessId = uiState.value.activeBusiness?.id.orEmpty()
        if (businessId.isBlank()) {
            notify("Select an active business before retrying an offline sale.")
            return
        }
        viewModelScope.launch {
            repository.requeueOfflineSale(localId, businessId)
                .onSuccess {
                    notify("Transaction re-queued for sync")
                    if (!uiState.value.isOfflineMode) syncOfflineQueueNow()
                }
                .onFailure { notify(it.message ?: "Failed to re-queue transaction") }
        }
    }

    fun dismissOfflineQueueItem(localId: String) {
        val businessId = uiState.value.activeBusiness?.id.orEmpty()
        if (businessId.isBlank()) {
            notify("Select an active business before clearing an offline sale.")
            return
        }
        viewModelScope.launch {
            repository.dismissOfflineQueueItem(localId, businessId)
                .onSuccess { notify("Offline queue entry cleared") }
                .onFailure { notify(it.message ?: "Failed to clear offline entry") }
        }
    }

    fun retryOfflineExpense(localId: String) {
        val state = uiState.value
        val business = state.activeBusiness
        if (business == null) {
            notify("Select an active business before retrying an expense.")
            return
        }
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notify("Permission denied: ACCESS_FINANCIALS required to retry expenses.")
            return
        }
        if (state.isOfflineMode) {
            notify("Connect and switch to Online Mode before retrying an expense.")
            return
        }
        val actorName = state.activeMember?.displayName ?: userDisplayName
        val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
        viewModelScope.launch {
            repository.retryOfflineExpense(business, localId, actorName, actorRole)
                .onSuccess { notify("Offline expense synchronized") }
                .onFailure { notify(it.message ?: "Failed to retry offline expense") }
        }
    }

    fun switchBranch(branchId: String) {
        val state = uiState.value
        val bizId = state.activeBusiness?.id ?: return
        localState.update { it.copy(activeBranchId = branchId) }
        viewModelScope.launch {
            repository.updateUserWorkspaceSelection(bizId, branchId, state.language)
        }
    }

    fun switchLanguage(lang: String) {
        val state = uiState.value
        MoneyFormatter.setLocaleTag(lang)
        localState.update { it.copy(language = lang) }
        val businessId = state.activeBusiness?.id ?: return
        val branchId = state.activeBranch?.id.orEmpty()
        viewModelScope.launch {
            PosPreferencesStore(appContext).setPreferredLanguage(lang)
            if (businessId.isNotBlank()) {
                repository.updateUserWorkspaceSelection(businessId, branchId, lang)
            }
        }
    }

    private fun isDeviceNetworkConnected(): Boolean {
        if (uiState.value.isOfflineMode) return false
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun stageCatalogImage(
        uri: Uri,
        previousStagedPath: String? = null
    ): Result<StagedCatalogImage> = withContext(Dispatchers.IO) {
        CatalogImageProcessor.stageSelectedUri(
            context = appContext,
            uri = uri,
            previousStagedPath = previousStagedPath
        )
    }

    fun discardStagedCatalogImage(stagedPath: String?) {
        val path = stagedPath?.trim().orEmpty()
        if (path.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            CatalogImageProcessor.deleteStagedFileSafely(
                CatalogImageProcessor.stagingDirectory(appContext),
                path
            )
        }
    }

    suspend fun verifyExistingCatalogImage(
        imageUrl: String,
        storagePath: String
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!isDeviceNetworkConnected()) return@withContext Result.success(true)
        val target = storagePath.trim().ifBlank { imageUrl.trim() }
        if (target.isBlank() || target.startsWith("data:image/", ignoreCase = true)) {
            return@withContext Result.success(true)
        }
        repository.catalogImageStorageGateway.verifyObjectExists(target)
    }

    suspend fun saveProductWithImageLifecycle(
        product: Product,
        imageState: ProductImageState,
        previousImageUrl: String = "",
        previousUpdatedEpochMs: Long = 0L,
        queuePendingOnUploadFailure: Boolean = false,
        useCompactInlineFallback: Boolean = false,
        onUploadProgress: (Float) -> Unit = {}
    ): Result<CatalogImageSaveOutcome> {
        val state = uiState.value
        val biz = state.activeBusiness
            ?: return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = "Select an active business before saving a product.",
                        stage = "business_check",
                        retryable = false
                    )
                )
            )
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = "Permission denied: MANAGE_INVENTORY required",
                        stage = "permission_check",
                        retryable = false
                    )
                )
            )
        }
        val sku = product.sku.trim()
        val barcode = product.barcode.trim()
        if (product.name.isBlank() || sku.isBlank()) {
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = if (product.isService) "Service name and service code are required" else "Product name and SKU are required",
                        stage = "validation",
                        retryable = false
                    )
                )
            )
        }
        val identityConflict = state.products.firstOrNull { current ->
            current.id != product.id && (
                current.sku.trim().equals(sku, ignoreCase = true) ||
                    (barcode.isNotBlank() && current.barcode.trim().equals(barcode, ignoreCase = true))
                )
        }
        if (identityConflict != null) {
            val conflictMsg = if (identityConflict.sku.trim().equals(sku, ignoreCase = true)) {
                "SKU already belongs to ${identityConflict.name}"
            } else {
                "Barcode already belongs to ${identityConflict.name}"
            }
            return Result.failure(
                CatalogImageDiagnosticException(
                    CatalogImageDiagnostic(
                        errorCode = CatalogImageErrorCode.PRODUCT_SAVE_FAILED,
                        userMessage = conflictMsg,
                        stage = "validation",
                        retryable = false
                    )
                )
            )
        }

        val normalizedProduct = product.copy(
            name = product.name.trim(),
            sku = sku,
            barcode = barcode,
            category = product.category.trim().ifBlank { "General" },
            unit = product.unit.trim().ifBlank { "Pcs" }
        )
        val result = withContext(Dispatchers.IO) {
            repository.catalogImageLifecycleRepository.saveProductWithImageLifecycle(
                business = biz,
                product = normalizedProduct,
                imageState = imageState,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name,
                isOnline = isDeviceNetworkConnected(),
                queuePendingOnUploadFailure = queuePendingOnUploadFailure,
                useCompactInlineFallback = useCompactInlineFallback,
                autoCompactInlineWhenStorageUnavailable = !queuePendingOnUploadFailure,
                onUploadProgress = onUploadProgress
            )
        }
        result.onSuccess { outcome ->
            val savedId = when (outcome) {
                is CatalogImageSaveOutcome.SavedWithoutImage -> outcome.productId
                is CatalogImageSaveOutcome.SavedSynced -> outcome.productId
                is CatalogImageSaveOutcome.SavedPendingUpload -> outcome.productId
            }
            if (previousImageUrl.isNotBlank() &&
                (imageState is ProductImageState.NewImageSelected || imageState is ProductImageState.ImageRemoved)
            ) {
                CatalogImageUtils.evictCatalogImageCache(
                    context = appContext,
                    productId = savedId,
                    rawUrl = previousImageUrl,
                    updatedEpochMs = previousUpdatedEpochMs
                )
            }
            when (outcome) {
                is CatalogImageSaveOutcome.SavedPendingUpload -> {
                    notify(
                        if (outcome.diagnostic != null) {
                            "Product saved locally — image queued for retry when connection improves"
                        } else {
                            "Product saved offline — image will upload automatically when online"
                        }
                    )
                }
                is CatalogImageSaveOutcome.SavedSynced -> {
                    val savedCompactInline = outcome.storagePath.isBlank() &&
                        outcome.imageUrl.startsWith("data:image/", ignoreCase = true)
                    notify(
                        when {
                            product.isService && savedCompactInline -> "Service saved with compact cloud photo"
                            savedCompactInline -> "Product saved with compact cloud photo"
                            product.isService -> "Service saved"
                            else -> "Product saved"
                        }
                    )
                }
                else -> notify(if (product.isService) "Service saved" else "Product saved")
            }
        }
        return result
    }

    fun saveProduct(product: Product) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val sku = product.sku.trim()
        val barcode = product.barcode.trim()
        if (product.name.isBlank() || sku.isBlank()) {
            notify(if (product.isService) "Service name and service code are required" else "Product name and SKU are required")
            return
        }
        val identityConflict = state.products.firstOrNull { current ->
            current.id != product.id && (
                current.sku.trim().equals(sku, ignoreCase = true) ||
                    (barcode.isNotBlank() && current.barcode.trim().equals(barcode, ignoreCase = true))
                )
        }
        if (identityConflict != null) {
            notify(
                if (identityConflict.sku.trim().equals(sku, ignoreCase = true)) {
                    "SKU already belongs to ${identityConflict.name}"
                } else {
                    "Barcode already belongs to ${identityConflict.name}"
                }
            )
            return
        }
        viewModelScope.launch {
            repository.saveProduct(
                business = biz,
                product = product.copy(
                    name = product.name.trim(),
                    sku = sku,
                    barcode = barcode,
                    category = product.category.trim().ifBlank { "General" },
                    unit = product.unit.trim().ifBlank { "Pcs" }
                ),
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify(if (product.isService) "Service saved" else "Product saved") }
                .onFailure { notify(it.message ?: "Failed to save product") }
        }
    }

    /**
     * Applies a percentage price adjustment to a reviewed set of active products.
     * A positive percentage increases prices; a negative percentage reduces them.
     * Each product is persisted through the normal audited repository path.
     */
    fun bulkAdjustProductPrices(products: List<Product>, percentageChange: Double) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (products.isEmpty()) {
            notify("Select at least one active product")
            return
        }
        if (!percentageChange.isFinite() || percentageChange !in -99.0..500.0) {
            notify("Price adjustment must be between -99% and +500%")
            return
        }
        viewModelScope.launch {
            var updated = 0
            var failed = 0
            products.distinctBy { it.id }.filter { it.isActive }.forEach { product ->
                val adjustedProduct = BulkPriceAdjustmentEngine.adjustProduct(product, percentageChange)
                val result = repository.saveProduct(
                    business = biz,
                    product = adjustedProduct,
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) updated++ else failed++
            }
            notify("Bulk price update: $updated updated, $failed failed")
        }
    }

    /**
     * Reassigns the category for a reviewed set of active inventory items.
     * Updates use the regular repository write path so tenant checks and audit logs remain active.
     */
    fun bulkAssignProductCategory(products: List<Product>, categoryName: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        val normalizedCategory = categoryName.trim().replace(Regex("\\s+"), " ")
        if (normalizedCategory.isBlank() || normalizedCategory.length > 80) {
            notify("Category name must contain 1–80 characters")
            return
        }
        val targets = products.distinctBy { it.id }.filter { it.isActive }
        if (targets.isEmpty()) {
            notify("No active products match the current filters")
            return
        }
        viewModelScope.launch {
            var updated = 0
            var failed = 0
            targets.forEach { product ->
                val result = repository.saveProduct(
                    business = biz,
                    product = product.copy(category = normalizedCategory),
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) updated++ else failed++
            }
            notify("Bulk category update: $updated updated, $failed failed")
        }
    }

    /**
     * Applies one low-stock alert threshold to a filtered set of active products.
     */
    fun bulkSetMinimumStockLevel(products: List<Product>, minimumStockLevel: Long) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (minimumStockLevel !in 0L..1_000_000_000L) {
            notify("Minimum stock level must be between 0 and 1,000,000,000")
            return
        }
        val targets = products.distinctBy { it.id }.filter { it.isActive }
        if (targets.isEmpty()) {
            notify("No active products match the current filters")
            return
        }
        viewModelScope.launch {
            var updated = 0
            var failed = 0
            targets.forEach { product ->
                val result = repository.saveProduct(
                    business = biz,
                    product = product.copy(minStockLevel = minimumStockLevel),
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) updated++ else failed++
            }
            notify("Bulk stock alert update: $updated updated, $failed failed")
        }
    }

    fun importProducts(products: List<Product>) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (products.isEmpty()) {
            notify("No product rows to import")
            return
        }
        viewModelScope.launch {
            val preflight = ProductImportValidationEngine.validate(
                incoming = products,
                existing = state.products,
                defaultBranchId = state.activeBranch?.id.orEmpty()
            )
            var imported = 0
            var failed = preflight.rejected.size
            preflight.accepted.forEach { candidate ->
                val result = repository.saveProduct(
                    business = biz,
                    product = candidate,
                    actorName = state.activeMember?.displayName ?: userDisplayName,
                    actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                )
                if (result.isSuccess) imported++ else failed++
            }
            notify("Import complete: $imported added, $failed skipped. Preflight rejected ${preflight.rejected.size} rows.")
        }
    }

    fun archiveProduct(product: Product) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.archiveProductWithAudit(
                biz,
                product,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Product archived with audit log") }
        }
    }

    fun restoreProduct(product: Product) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        if (product.isActive) {
            notify("Product is not in the recycle bin")
            return
        }
        viewModelScope.launch {
            repository.restoreProductWithAudit(
                biz,
                product,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Product restored to active inventory") }
                .onFailure { notify(it.message ?: "Could not restore product") }
        }
    }

    fun adjustStock(productId: String, type: String, delta: Long, reason: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.adjustStockAtomic(
                biz,
                productId,
                type,
                delta,
                reason,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess {
                notify("Stock adjusted ($type)")
                val projected = state.products.map { product ->
                    if (product.id == productId) {
                        product.copy(stockQty = (product.stockQty + delta).coerceAtLeast(0L))
                    } else {
                        product
                    }
                }
                evaluateLowStockAlertsAfterChange(
                    businessId = biz.id,
                    businessName = biz.name,
                    language = state.language,
                    products = projected
                )
            }
                .onFailure { notify(it.message ?: "Adjustment failed") }
        }
    }

    private fun evaluateLowStockAlertsAfterChange(
        businessId: String,
        businessName: String,
        language: String,
        products: List<Product>
    ) {
        if (businessId.isBlank() || products.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val prefs = PosPreferencesStore(appContext).preferencesFlow.first()
                if (!prefs.lowStockNotificationsEnabled) return@launch
                space.altavox.nativebridge.services.InventoryThresholdMonitorWorker.evaluateAndNotifyLocal(
                    context = appContext,
                    businessId = businessId,
                    businessName = businessName,
                    products = products,
                    thresholdOverride = prefs.lowStockThresholdOverride,
                    language = language,
                    force = false
                )
                val activeBizPhone = uiState.value.activeBusiness?.phone.orEmpty()
                val lowItem = products.filter {
                    !it.isService && it.isActive && it.stockQty <= it.minStockLevel.coerceAtLeast(1L)
                }.minByOrNull { it.stockQty }
                if (lowItem != null) {
                    space.altavox.data.sms.SmsRepository.createStandalone(appContext)
                        .dispatchAutomatedEventIfEligible(
                            businessId = businessId,
                            branchId = lowItem.branchId,
                            category = space.altavox.domain.sms.SmsCategory.LOW_STOCK_ALERT,
                            rawPhone = activeBizPhone,
                            sourceEntityType = "PRODUCT",
                            sourceEntityId = lowItem.id,
                            variables = mapOf(
                                "business_name" to businessName,
                                "product_name" to lowItem.name,
                                "qty" to lowItem.stockQty.toString(),
                                "min_qty" to lowItem.minStockLevel.coerceAtLeast(1L).toString()
                            ),
                            isSwahili = language == "sw",
                            respectQuietHours = true
                        )
                }
            }
        }
    }

    fun sendCloudDebtReminderSms(
        customer: Customer,
        phone: String,
        message: String,
        saleId: String = ""
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch
        if (!state.hasPermission(PosPermission.SMS_SEND)) {
            notify("Permission denied: SMS_SEND required")
            return
        }
        val actorName = state.activeMember?.displayName?.ifBlank { userDisplayName } ?: userDisplayName
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val smsRepo = space.altavox.data.sms.SmsRepository.createStandalone(appContext)
            smsRepo.ensureDefaultsSeeded(biz.id)
            val result = smsRepo.enqueueAndAttemptSend(
                businessId = biz.id,
                branchId = branch?.id.orEmpty(),
                rawPhone = phone,
                message = message,
                category = space.altavox.domain.sms.SmsCategory.DEBT_REMINDER,
                templateCode = "DEBT_REMINDER",
                customerId = customer.id,
                customerName = customer.name,
                sourceEntityType = "DEBT_REMINDER",
                sourceEntityId = saleId.ifBlank { customer.id },
                queuedByUid = currentUserId,
                queuedByName = actorName
            )
            result.onSuccess { outcome ->
                suite.logDebtFollowUp(
                    space.altavox.domain.model.DebtFollowUpAction(
                        businessId = biz.id,
                        customerId = customer.id,
                        customerName = customer.name,
                        saleId = saleId,
                        channel = "UPESI_SMS",
                        outcome = if (outcome.sentImmediately) "REMINDER_SENT" else "QUEUED_OFFLINE",
                        messagePreview = message,
                        note = outcome.userMessage,
                        actionEpochMs = System.currentTimeMillis()
                    )
                )
                if (!outcome.sentImmediately) {
                    space.altavox.nativebridge.services.SmsSyncScheduler(appContext).enqueueImmediateDrain(biz.id)
                }
                notify(outcome.userMessage)
            }.onFailure { err ->
                notify(err.message ?: "Failed to queue UPESI SMS reminder")
            }
        }
    }

    fun transferWarehouseStock(sourceProduct: Product, targetWarehouseId: String, qty: Long, reason: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.transferWarehouseStockAtomic(
                business,
                sourceProduct,
                targetWarehouseId,
                qty,
                reason,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Stock transferred between warehouses") }
                .onFailure { notify(it.message ?: "Warehouse transfer failed") }
        }
    }

    fun transferStock(sourceProduct: Product, targetBranchId: String, qty: Long, reason: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.transferStockAtomic(
                biz,
                sourceProduct,
                targetBranchId,
                qty,
                reason,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Stock transferred") }
                .onFailure { notify(it.message ?: "Transfer failed") }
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
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            onComplete(false)
            return
        }
        val sourceBranch = state.branches.firstOrNull { it.id == sourceBranchId }
        val targetBranch = state.branches.firstOrNull { it.id == targetBranchId }
        if (sourceBranch == null || targetBranch == null) {
            notify("Select valid source and destination branches")
            onComplete(false)
            return
        }
        viewModelScope.launch {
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
                notify(
                    if (state.isOfflineMode) "Transfer request queued offline for branch sync"
                    else "Transfer request submitted to ${sourceBranch.name}"
                )
                onComplete(true)
            }.onFailure {
                notify(it.message ?: "Failed to create transfer request")
                onComplete(false)
            }
        }
    }

    fun approveStockTransferRequest(transfer: StockTransferRequest, notes: String = transfer.notes) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.approveStockTransferRequest(
                business = biz,
                transfer = transfer,
                notes = notes,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Transfer ${transfer.transferNumber} approved") }
                .onFailure { notify(it.message ?: "Approval failed") }
        }
    }

    fun dispatchStockTransfer(
        transfer: StockTransferRequest,
        dispatchedByProductId: Map<String, Long> = emptyMap(),
        notes: String = transfer.notes
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.dispatchStockTransferAtomic(
                business = biz,
                transfer = transfer,
                dispatchedQuantitiesBySourceProductId = dispatchedByProductId,
                notes = notes,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("${transfer.transferNumber} dispatched — stock now in transit") }
                .onFailure { notify(it.message ?: "Dispatch failed") }
        }
    }

    fun receiveStockTransfer(
        transfer: StockTransferRequest,
        receivedByProductId: Map<String, Long> = emptyMap(),
        discrepancyNote: String = ""
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.receiveStockTransferAtomic(
                business = biz,
                transfer = transfer,
                receivedQuantitiesBySourceProductId = receivedByProductId,
                discrepancyNote = discrepancyNote,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("${transfer.transferNumber} received at ${transfer.targetBranchName}") }
                .onFailure { notify(it.message ?: "Receiving transfer failed") }
        }
    }

    fun rejectOrCancelStockTransfer(
        transfer: StockTransferRequest,
        targetStatus: String,
        reasonNote: String
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.rejectOrCancelStockTransferAtomic(
                business = biz,
                transfer = transfer,
                targetStatus = targetStatus,
                reasonNote = reasonNote,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess {
                val returnedMsg = if (transfer.status == StockTransferStatus.IN_TRANSIT) " and source stock restored" else ""
                notify("${transfer.transferNumber} marked $targetStatus$returnedMsg")
            }.onFailure { notify(it.message ?: "Action failed") }
        }
    }

    fun syncProductCatalogToBranches(
        sourceProduct: Product,
        targetBranchIds: List<String>
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied")
            return
        }
        viewModelScope.launch {
            repository.syncProductCatalogToBranches(
                business = biz,
                sourceProduct = sourceProduct,
                targetBranchIds = targetBranchIds,
                existingProducts = state.products,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { count ->
                notify("Synced ${sourceProduct.sku} across $count remote branch(es)")
            }.onFailure {
                notify(it.message ?: "Branch catalog sync failed")
            }
        }
    }

    private fun mergeTransfers(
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

    private fun cachedEntityToTransfer(entity: CachedStockTransferEntity): StockTransferRequest {
        val parsedItems = runCatching {
            val arr = org.json.JSONArray(entity.itemsJson)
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

    private fun mergeCustomers(
        remote: List<Customer>,
        cached: List<CachedCustomerEntity>,
        isOfflineMode: Boolean
    ): List<Customer> {
        if (remote.isNotEmpty() && !isOfflineMode) return remote
        if (remote.isNotEmpty()) return remote
        return cached.map { c ->
            Customer(
                id = c.id,
                businessId = c.businessId,
                name = c.name,
                phone = c.phone,
                normalizedPhone = c.normalizedPhone,
                secondaryPhone = c.secondaryPhone,
                category = c.category,
                customerType = c.customerType,
                priceTier = c.priceTier,
                creditEligible = c.creditEligible,
                creditLimitMinor = c.creditLimitMinor,
                outstandingBalanceMinor = c.outstandingBalanceMinor,
                loyaltyPoints = c.loyaltyPoints,
                totalPaymentsMinor = c.totalPaymentsMinor,
                lastPaymentEpochMs = c.lastPaymentEpochMs,
                lastPurchaseEpochMs = c.lastPurchaseEpochMs,
                preferredContactMethod = c.preferredContactMethod,
                status = c.status,
                recoveryStage = c.recoveryStage
            )
        }
    }

    fun saveCustomer(customer: Customer, forceCreate: Boolean = false) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES) && !state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: CREATE_SALES required to manage customers")
            return
        }
        viewModelScope.launch {
            repository.saveCustomer(biz, customer, forceCreate = forceCreate)
                .onSuccess { notify("Customer saved") }
                .onFailure { notify(it.message ?: "Failed to save customer") }
        }
    }

    fun updateCustomerRecoveryState(
        customerId: String,
        recoveryStage: String,
        status: String? = null,
        isDisputed: Boolean? = null,
        notes: String? = null
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val canManage = state.hasPermission(PosPermission.MANAGE_DEBT_RECOVERY) ||
            state.hasPermission(PosPermission.MANAGE_CREDIT_LIMITS) ||
            state.hasPermission(PosPermission.MANAGE_SETTINGS)
        if (!canManage) {
            notify("Permission denied: MANAGE_DEBT_RECOVERY required")
            return
        }
        val actorName = state.activeMember?.displayName ?: userDisplayName
        val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
        viewModelScope.launch {
            repository.updateCustomerRecoveryState(
                business = biz,
                customerId = customerId,
                recoveryStage = recoveryStage,
                status = status,
                isDisputed = isDisputed,
                notes = notes,
                actorName = actorName,
                actorRole = actorRole
            ).onSuccess { notify("Customer recovery stage updated") }
                .onFailure { notify(it.message ?: "Failed to update recovery stage") }
        }
    }

    fun deleteCustomer(customerId: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES) && !state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: CREATE_SALES or MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.deleteCustomer(
                business = biz,
                customerId = customerId,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Customer deleted") }
                .onFailure { notify(it.message ?: "Failed to delete customer") }
        }
    }

    fun importCustomers(customers: List<Customer>) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.CREATE_SALES) && !state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: CREATE_SALES required")
            return
        }
        viewModelScope.launch {
            var count = 0
            customers.forEach { c ->
                val res = repository.saveCustomer(biz, c)
                if (res.isSuccess) count++
            }
            notify("Imported $count customers")
        }
    }

    fun recordCustomerCreditPayment(customer: Customer, amountMinor: Long) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS) && !state.hasPermission(PosPermission.CREATE_SALES)) {
            notify("Permission denied: ACCESS_FINANCIALS or CREATE_SALES required")
            return
        }
        viewModelScope.launch {
            repository.recordCustomerCreditPayment(
                biz,
                customer,
                amountMinor,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Credit payment recorded") }
                .onFailure { notify(it.message ?: "Payment failed") }
        }
    }

    fun saveSupplier(supplier: Supplier) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY) && !state.hasPermission(PosPermission.APPROVE_REPLENISHMENT)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        viewModelScope.launch {
            repository.saveSupplier(biz, supplier)
                .onSuccess { notify("Supplier saved") }
                .onFailure { notify(it.message ?: "Failed to save supplier") }
        }
    }

    fun deleteSupplier(supplierId: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY) && !state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        viewModelScope.launch {
            repository.deleteSupplier(
                business = biz,
                supplierId = supplierId,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Supplier deleted") }
                .onFailure { notify(it.message ?: "Failed to delete supplier") }
        }
    }

    fun importSuppliers(suppliers: List<Supplier>) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY) && !state.hasPermission(PosPermission.APPROVE_REPLENISHMENT)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        viewModelScope.launch {
            var count = 0
            suppliers.forEach { s ->
                val res = repository.saveSupplier(biz, s)
                if (res.isSuccess) count++
            }
            notify("Imported $count suppliers")
        }
    }

    fun createPurchaseOrder(
        supplier: Supplier,
        product: Product,
        qty: Long,
        unitCostMinor: Long,
        paidMinor: Long,
        invoiceNumber: String,
        receiveImmediately: Boolean,
        targetBranchId: String? = null
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = if (targetBranchId == null) {
            state.activeBranch
        } else {
            state.branches.firstOrNull { it.id == targetBranchId }
        }
        if (branch == null) {
            notify("Selected branch is unavailable for this purchase order")
            return
        }
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY) && !state.hasPermission(PosPermission.APPROVE_REPLENISHMENT)) {
            notify("Permission denied: MANAGE_INVENTORY or APPROVE_REPLENISHMENT required")
            return
        }
        viewModelScope.launch {
            repository.createPurchaseOrder(
                business = biz,
                supplier = supplier,
                branchId = branch.id,
                product = product,
                orderedQty = qty,
                unitCostMinor = unitCostMinor,
                paidMinor = paidMinor,
                invoiceNumber = invoiceNumber,
                receiveImmediately = receiveImmediately,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify(if (receiveImmediately) "Stock received & PO recorded" else "Purchase order created") }
                .onFailure { notify(it.message ?: "Purchase order failed") }
        }
    }

    fun receivePendingPurchase(po: PurchaseOrder) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_INVENTORY)) {
            notify("Permission denied: MANAGE_INVENTORY required")
            return
        }
        viewModelScope.launch {
            repository.receivePendingPurchaseAtomic(
                biz,
                po,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Goods received for ${po.poNumber}") }
                .onFailure { notify(it.message ?: "GRN failed") }
        }
    }

    fun addExpenseCategory(categoryName: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS) && !state.hasPermission(PosPermission.MANAGE_ACCOUNTING)) {
            notify("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        viewModelScope.launch {
            repository.addExpenseCategory(biz, categoryName)
                .onSuccess { notify("Added expense category '${categoryName.trim()}'") }
                .onFailure { notify(it.message ?: "Failed to add expense category") }
        }
    }

    fun recordExpense(
        title: String,
        category: String,
        amountMinor: Long,
        method: String,
        notes: String,
        idempotencyKey: String? = null,
        expenseNumber: String = "",
        expenseDateIso: String = "",
        expenseTimeLabel: String = "",
        firmName: String = "",
        taxEnabled: Boolean = false,
        taxMinor: Long = 0L,
        billedItems: List<Map<String, Any>> = emptyList()
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS) && !state.hasPermission(PosPermission.MANAGE_ACCOUNTING)) {
            notify("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        viewModelScope.launch {
            repository.recordExpense(
                business = biz,
                branchId = branch.id,
                title = title,
                category = category,
                amountMinor = amountMinor,
                paymentMethod = method,
                notes = notes,
                actorName = state.activeMember?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name,
                idempotencyKey = idempotencyKey,
                expenseNumber = expenseNumber,
                expenseDateIso = expenseDateIso,
                expenseTimeLabel = expenseTimeLabel,
                firmName = firmName,
                taxEnabled = taxEnabled,
                taxMinor = taxMinor,
                billedItems = billedItems,
                isOfflineMode = state.isOfflineMode
            ).onSuccess {
                notify(if (state.isOfflineMode) "Offline expense queued for sync" else "Expense recorded")
            }.onFailure { notify(it.message ?: "Failed to record expense") }
        }
    }

    fun importExpenses(candidates: List<ExpenseImportCandidate>) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS) && !state.hasPermission(PosPermission.MANAGE_ACCOUNTING)) {
            notify("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        if (candidates.isEmpty()) {
            notify("No expense rows to import")
            return
        }
        viewModelScope.launch {
            val preflight = ExpenseImportValidationEngine.validate(
                incoming = candidates,
                existing = state.expenses
            )
            var imported = 0
            var failed = preflight.rejected.size
            val actorName = state.activeMember?.displayName ?: userDisplayName
            val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            val prefix = biz.prefixFor("EXPENSE")
            preflight.accepted.forEachIndexed { idx, row ->
                val expNum = row.expenseNumber.ifBlank { "$prefix-${1001 + state.expenses.size + idx}" }
                val res = repository.recordExpense(
                    business = biz,
                    branchId = branch.id,
                    title = row.title,
                    category = row.category,
                    amountMinor = row.amountMinor,
                    paymentMethod = row.paymentMethod,
                    notes = row.notes,
                    actorName = actorName,
                    actorRole = actorRole,
                    idempotencyKey = UUID.randomUUID().toString(),
                    expenseNumber = expNum,
                    expenseDateIso = row.expenseDateIso,
                    expenseTimeLabel = row.expenseTimeLabel,
                    firmName = row.firmName,
                    taxEnabled = row.taxEnabled,
                    taxMinor = row.taxMinor,
                    billedItems = emptyList(),
                    isOfflineMode = state.isOfflineMode
                )
                if (res.isSuccess) imported++ else failed++
            }
            val queuedLabel = if (state.isOfflineMode) "queued offline" else "imported"
            notify("Expenses $queuedLabel: $imported added, $failed skipped.")
        }
    }

    fun openCashDrawer(terminalName: String, openingBalanceMinor: Long) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        val branch = state.activeBranch ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notify("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        viewModelScope.launch {
            repository.openCashSession(
                biz,
                branch.id,
                terminalName,
                state.activeMember?.displayName ?: userDisplayName,
                openingBalanceMinor,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Cash drawer opened") }
                .onFailure { notify(it.message ?: "Failed to open drawer") }
        }
    }

    fun cashInOut(session: CashSession, isCashIn: Boolean, amountMinor: Long) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notify("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        viewModelScope.launch {
            repository.cashInOutSession(
                biz,
                session,
                isCashIn,
                amountMinor,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify(if (isCashIn) "Cash In recorded" else "Cash Out recorded") }
                .onFailure { notify(it.message ?: "Failed to update cash drawer") }
        }
    }

    fun closeCashDrawer(session: CashSession, actualClosingMinor: Long) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notify("Permission denied: ACCESS_FINANCIALS required")
            return
        }
        viewModelScope.launch {
            repository.closeCashSession(
                biz,
                session,
                actualClosingMinor,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Cash drawer reconciled & closed") }
                .onFailure { notify(it.message ?: "Failed to close drawer") }
        }
    }

    fun reconcilePayment(payment: PaymentRecord, newStatus: String, providerTxId: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS) && !state.hasPermission(PosPermission.MANAGE_ACCOUNTING)) {
            notify("Permission denied: ACCESS_FINANCIALS or MANAGE_ACCOUNTING required")
            return
        }
        viewModelScope.launch {
            repository.verifyPaymentReconciliation(
                biz,
                payment,
                newStatus,
                providerTxId,
                state.activeMember?.displayName ?: userDisplayName,
                state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Payment ${payment.method} marked $newStatus") }
                .onFailure { notify(it.message ?: "Reconciliation failed") }
        }
    }

    @Deprecated("Personal profile photo uploads are disabled; the avatar uses the Google account photo.")
    fun uploadUserProfilePhoto(
        bytes: ByteArray,
        onResult: (Result<String>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.uploadUserProfilePhoto(bytes) }
            result.onSuccess { photoPath ->
                localState.update { current ->
                    current.copy(userProfile = current.userProfile?.copy(photoPath = photoPath))
                }
                notify(if (uiState.value.language == "sw") "Picha ya wasifu imesasishwa." else "Profile photo updated.")
            }.onFailure { error ->
                notify(error.message ?: if (uiState.value.language == "sw") "Picha haikupakiwa." else "Profile photo upload failed.")
            }
            onResult(result)
        }
    }

    @Deprecated("Personal profile photo removal is disabled; legacy photoPath data is retained for a future cleanup migration.")
    fun removeUserProfilePhoto(onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.removeUserProfilePhoto() }
            result.onSuccess {
                localState.update { current ->
                    current.copy(userProfile = current.userProfile?.copy(photoPath = ""))
                }
                notify(if (uiState.value.language == "sw") "Picha ya wasifu imeondolewa." else "Profile photo removed.")
            }.onFailure { error ->
                notify(error.message ?: if (uiState.value.language == "sw") "Picha haikuondolewa." else "Profile photo could not be removed.")
            }
            onResult(result)
        }
    }

    fun updateBusinessSettings(
        business: Business,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!uiState.value.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            val result = Result.failure<Unit>(IllegalStateException("Permission denied: MANAGE_SETTINGS required"))
            notify(result.exceptionOrNull()?.message ?: "Permission denied")
            onResult(result)
            return
        }
        viewModelScope.launch {
            val newPin = business.managerOverridePin.trim()
            val currentPin = uiState.value.activeBusiness?.managerOverridePin?.trim()
            if (newPin.isNotEmpty() && newPin != currentPin) {
                val pinResult = repository.setManagerOverridePin(business.id, newPin)
                if (pinResult.isFailure) {
                    val failure = pinResult.exceptionOrNull() ?: IllegalStateException("Manager PIN update failed")
                    notify(failure.message ?: "Manager PIN update failed")
                    onResult(Result.failure(failure))
                    return@launch
                }
            }
            val result = repository.updateBusinessSettings(business)
            result.onSuccess { notify("Business settings updated") }
                .onFailure { notify(it.message ?: "Update failed") }
            onResult(result)
        }
    }

    fun updateBusinessProfile(
        business: Business,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!uiState.value.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            val result = Result.failure<Unit>(IllegalStateException("Permission denied: MANAGE_SETTINGS required"))
            notify(result.exceptionOrNull()?.message ?: "Permission denied")
            onResult(result)
            return
        }
        viewModelScope.launch {
            val result = repository.updateBusinessProfile(business)
            result.onSuccess { notify("Business profile saved") }
                .onFailure { notify(it.message ?: "Failed to save business profile") }
            onResult(result)
        }
    }

    fun ensureWorkspaceSyncCode(onResult: (Result<String>) -> Unit = {}) {
        val state = uiState.value
        val biz = state.activeBusiness ?: run {
            onResult(Result.failure(IllegalStateException("No active business workspace selected.")))
            return
        }
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            val err = IllegalStateException("Permission denied: MANAGE_SETTINGS required")
            notify(err.message ?: "Permission denied")
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val res = repository.ensureWorkspaceSyncCode(biz)
            res.onSuccess { code -> notify("Workspace Sync ID updated: $code") }
                .onFailure { err -> notify(err.message ?: "Failed to generate Sync ID") }
            onResult(res)
        }
    }

    fun joinWorkspaceBySyncCode(code: String, onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.joinWorkspaceBySyncCode(code)
            res.onSuccess { matchedBizId ->
                activeBizIdFlow.value = matchedBizId
                localState.update {
                    it.copy(
                        activeBusinessId = matchedBizId,
                        activeBranchId = "",
                        cartItems = emptyList(),
                        selectedCustomer = null,
                        snackbarMessage = "Connected to workspace!"
                    )
                }
            }.onFailure { err ->
                notify(err.message ?: "Sync ID not found")
            }
            onResult(res)
        }
    }

    fun deleteUserAccount(
        onDeleted: () -> Unit,
        onRequiresRecentAuth: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.deleteUserAccountCascade()
                .onSuccess {
                    onDeleted()
                }
                .onFailure { err ->
                    if (err is com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
                        onRequiresRecentAuth(
                            err.localizedMessage ?: "Recent security verification required before account deletion."
                        )
                    } else {
                        onError(err.localizedMessage ?: "Account deletion failed")
                    }
                }
        }
    }

    fun createBranch(name: String, code: String, address: String, phone: String, manager: String, latitude: Double? = null, longitude: Double? = null, locationAccuracyMeters: Double? = null) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.createBranch(biz, name, code, address, phone, manager, latitude, longitude, locationAccuracyMeters)
                .onSuccess { notify("Branch $name created") }
                .onFailure { notify(it.message ?: "Failed to create branch") }
        }
    }

    fun updateBranch(branchId: String, name: String, code: String, address: String, phone: String, manager: String, latitude: Double? = null, longitude: Double? = null, locationAccuracyMeters: Double? = null) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.updateBranch(
                business = business,
                branchId = branchId,
                name = name,
                code = code,
                address = address,
                phone = phone,
                managerName = manager,
                latitude = latitude,
                longitude = longitude,
                locationAccuracyMeters = locationAccuracyMeters,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Branch settings saved") }
                .onFailure { notify(it.message ?: "Failed to save branch settings") }
        }
    }

    fun saveIntegrationConnection(connection: IntegrationConnection) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.saveIntegrationConnection(
                business = business,
                connection = connection,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Integration configuration saved; provider verification is still required") }
                .onFailure { notify(it.message ?: "Failed to save integration configuration") }
        }
    }

    fun deleteIntegrationConnection(connectionId: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.deleteIntegrationConnection(
                business = business,
                connectionId = connectionId,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Integration removed") }
                .onFailure { notify(it.message ?: "Failed to remove integration") }
        }
    }

    fun saveInvoiceTemplate(template: InvoiceTemplateDefinition) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.saveInvoiceTemplate(
                business = business,
                template = template,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Invoice template saved") }
                .onFailure { notify(it.message ?: "Failed to save invoice template") }
        }
    }

    fun deleteInvoiceTemplate(templateId: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.deleteInvoiceTemplate(
                business = business,
                templateId = templateId,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Invoice template deleted") }
                .onFailure { notify(it.message ?: "Failed to delete invoice template") }
        }
    }

    fun createWarehouse(branchId: String, name: String, location: String, makeDefault: Boolean, latitude: Double? = null, longitude: Double? = null, locationAccuracyMeters: Double? = null) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.createWarehouse(
                business = biz,
                branchId = branchId,
                name = name,
                location = location,
                makeDefault = makeDefault,
                latitude = latitude,
                longitude = longitude,
                locationAccuracyMeters = locationAccuracyMeters,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Warehouse $name created") }
                .onFailure { notify(it.message ?: "Failed to create warehouse") }
        }
    }

    fun updateWarehouse(
        warehouseId: String,
        branchId: String,
        name: String,
        location: String,
        makeDefault: Boolean,
        latitude: Double? = null,
        longitude: Double? = null,
        locationAccuracyMeters: Double? = null
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notify("Permission denied: MANAGE_SETTINGS required")
            return
        }
        viewModelScope.launch {
            repository.updateWarehouse(
                business = biz,
                warehouseId = warehouseId,
                branchId = branchId,
                name = name,
                location = location,
                makeDefault = makeDefault,
                latitude = latitude,
                longitude = longitude,
                locationAccuracyMeters = locationAccuracyMeters,
                actorName = state.userProfile?.displayName ?: userDisplayName,
                actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
            ).onSuccess { notify("Warehouse $name updated") }
                .onFailure { notify(it.message ?: "Failed to update warehouse") }
        }
    }

    fun switchBusiness(businessId: String) {
        if (businessId.isBlank() || businessId == localState.value.activeBusinessId) return
        activeBizIdFlow.value = businessId
        localState.update {
            it.copy(
                activeBusinessId = businessId,
                activeBranchId = "",
                cartItems = emptyList(),
                selectedCustomer = null
            )
        }
        viewModelScope.launch {
            repository.updateUserWorkspaceSelection(businessId, "", localState.value.language)
            notify("Switched active business workspace")
        }
    }

    fun createAdditionalBusiness(
        name: String,
        businessType: String,
        industryProfiles: List<String>,
        currency: String,
        country: String
    ) {
        viewModelScope.launch {
            repository.engineRepo.createAdditionalBusiness(
                name = name,
                businessType = businessType,
                industryProfiles = industryProfiles,
                currency = currency,
                country = country,
                ownerDisplayName = userDisplayName,
                ownerEmail = userEmail
            ).onSuccess { (bizId, brId) ->
                activeBizIdFlow.value = bizId
                localState.update {
                    it.copy(
                        activeBusinessId = bizId,
                        activeBranchId = brId,
                        cartItems = emptyList(),
                        selectedCustomer = null
                    )
                }
                repository.updateUserWorkspaceSelection(bizId, brId, localState.value.language)
                notify("Created workspace '$name'")
            }.onFailure {
                notify(it.message ?: "Failed to create business")
            }
        }
    }

    fun lookupUserByEmail(
        email: String,
        onResult: (Result<UserDirectoryEntry?>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.lookupUserByEmail(email)
            onResult(res)
        }
    }

    fun saveStaffMember(
        staffUid: String,
        name: String,
        email: String,
        role: PosRole,
        branchId: String,
        permissions: List<String>,
        isActive: Boolean
    ) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        viewModelScope.launch {
            repository.saveStaffMember(biz, staffUid, name, email, role, branchId, permissions, isActive)
                .onSuccess { notify("Staff role saved") }
                .onFailure { notify(it.message ?: "Failed to save staff") }
        }
    }

    fun sendStaffInvitation(
        email: String,
        name: String,
        role: PosRole,
        branchId: String,
        permissions: List<String>
    ) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        viewModelScope.launch {
            repository.staffGovernanceRepo.sendStaffInvitation(
                business = business,
                inviteeEmail = email,
                inviteeName = name,
                role = role,
                branchId = branchId,
                permissions = permissions,
                inviterName = state.activeMember?.displayName.orEmpty().ifBlank { "Owner" }
            ).onSuccess { notify("Invitation sent") }
                .onFailure { notify(it.message ?: "Failed to send invitation") }
        }
    }

    fun revokeInvitation(invitation: BusinessInvitation) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        viewModelScope.launch {
            repository.staffGovernanceRepo.revokeInvitation(business, invitation)
                .onSuccess { notify("Invitation revoked") }
                .onFailure { notify(it.message ?: "Failed to revoke invitation") }
        }
    }

    fun acceptIncomingInvitation(invitation: BusinessInvitation) {
        viewModelScope.launch {
            val resolvedName = uiState.value.userProfile?.displayName.orEmpty().ifBlank { userDisplayName }
            val resolvedEmail = uiState.value.userProfile?.email.orEmpty().ifBlank { userEmail }
            repository.staffGovernanceRepo.acceptInvitation(
                invite = invitation,
                displayName = resolvedName,
                userEmail = resolvedEmail
            ).onSuccess {
                activeBizIdFlow.value = invitation.businessId
                localState.update {
                    it.copy(
                        activeBusinessId = invitation.businessId,
                        activeBranchId = invitation.branchId.ifBlank { it.activeBranchId }
                    )
                }
                notify("Joined ${invitation.businessName.ifBlank { "workspace" }}")
            }.onFailure { error ->
                notify(error.message ?: "Failed to accept invitation")
            }
        }
    }

    fun declineIncomingInvitation(invitation: BusinessInvitation) {
        viewModelScope.launch {
            repository.staffGovernanceRepo.declineInvitation(invitation)
                .onSuccess { notify("Invitation declined") }
                .onFailure { error -> notify(error.message ?: "Failed to decline invitation") }
        }
    }

    fun saveRoleTemplate(
        templateId: String,
        name: String,
        description: String,
        baseRole: PosRole,
        permissions: List<String>
    ) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        viewModelScope.launch {
            repository.staffGovernanceRepo.saveRoleTemplate(
                business, templateId, name, description, baseRole, permissions
            ).onSuccess { notify("Role template saved") }
                .onFailure { notify(it.message ?: "Failed to save role template") }
        }
    }

    fun deleteRoleTemplate(templateId: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        viewModelScope.launch {
            repository.staffGovernanceRepo.deleteRoleTemplate(business, templateId)
                .onSuccess { notify("Role template deleted") }
                .onFailure { notify(it.message ?: "Failed to delete role template") }
        }
    }

    fun askAdminCopilot(question: String) {
        val state = uiState.value
        if (!state.isPlatformAdmin) {
            notify("Verified platform administrator access is required")
            return
        }
        if (question.isBlank()) {
            localState.update { it.copy(adminCopilotError = "Enter a question to continue.") }
            return
        }
        val tenantContext = buildString {
            appendLine("tenantCount=${state.businesses.size}")
            appendLine("suspendedTenantCount=${state.businesses.count { it.isSuspended }}")
            appendLine("enterpriseErpUnlockedForAll=true")
            appendLine("setupCompletedCount=${state.businesses.count { it.initialSetupComplete }}")
        }
        localState.update {
            it.copy(isAdminCopilotBusy = true, adminCopilotResponse = "", adminCopilotError = null)
        }
        viewModelScope.launch {
            adminAiOrchestrator.askPlatformAdminCopilot(
                question = question,
                platformContext = tenantContext,
                language = state.language
            ).onSuccess { response ->
                localState.update {
                    it.copy(isAdminCopilotBusy = false, adminCopilotResponse = response)
                }
            }.onFailure { error ->
                val message = space.altavox.domain.ai.AiOrchestrator.toFriendlyUserNotice(error, state.language)
                localState.update { it.copy(isAdminCopilotBusy = false, adminCopilotError = message) }
                notify(message)
            }
        }
    }

    fun updateTenantEntitlements(
        businessId: String,
        subscriptionTier: String,
        isSuspended: Boolean,
        enableHrPayroll: Boolean,
        enableAssets: Boolean,
        enableFleet: Boolean,
        enableProjects: Boolean,
        enableQuality: Boolean,
        enableManufacturingBom: Boolean
    ) {
        val state = uiState.value
        if (!state.isPlatformAdmin) {
            notify("Verified platform administrator access is required")
            return
        }
        if (state.businesses.none { it.id == businessId }) {
            notify("Workspace is not present in the verified tenant directory")
            return
        }
        viewModelScope.launch {
            repository.updatePlatformTenantEntitlements(
                businessId = businessId,
                subscriptionTier = subscriptionTier,
                isSuspended = isSuspended,
                enableHrPayroll = enableHrPayroll,
                enableAssets = enableAssets,
                enableFleet = enableFleet,
                enableProjects = enableProjects,
                enableQuality = enableQuality,
                enableManufacturingBom = enableManufacturingBom
            ).onSuccess { notify("Tenant entitlements updated") }
                .onFailure { notify(it.message ?: "Failed to update tenant entitlements") }
        }
    }

    fun quickToggleTenantSuspension(business: Business) {
        updateTenantEntitlements(
            businessId = business.id,
            subscriptionTier = business.subscriptionTier.trim().uppercase()
                .takeIf { it in setOf("FREE", "STANDARD", "ENTERPRISE") } ?: "ENTERPRISE",
            isSuspended = !business.isSuspended,
            enableHrPayroll = business.enableHrPayroll,
            enableAssets = business.enableAssets,
            enableFleet = business.enableFleet,
            enableProjects = business.enableProjects,
            enableQuality = business.enableQuality,
            enableManufacturingBom = business.enableManufacturingBom
        )
    }

    fun publishPlatformRelease(
        platformId: String,
        latestVersionCode: Long,
        latestVersionName: String,
        minSupportedVersionCode: Long,
        releaseChannel: String,
        releaseNotes: String,
        downloadUrl: String,
        playStoreUrl: String
    ) {
        val state = uiState.value
        if (!state.isPlatformAdmin) {
            notify("Verified platform administrator access is required")
            return
        }
        viewModelScope.launch {
            repository.publishPlatformRelease(
                platformId = platformId,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                minSupportedVersionCode = minSupportedVersionCode,
                releaseChannel = releaseChannel,
                releaseNotes = releaseNotes,
                downloadUrl = downloadUrl,
                playStoreUrl = playStoreUrl
            ).onSuccess { notify("Published release manifest for $platformId") }
                .onFailure { notify(it.message ?: "Failed to publish release manifest") }
        }
    }

    fun logBackupExport(exportType: String, summary: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS) &&
            !state.hasPermission(PosPermission.ACCESS_FINANCIALS) &&
            !state.hasPermission(PosPermission.MANAGE_ACCOUNTING)
        ) {
            notify("Permission denied: backup export audit requires financial or settings access")
            return
        }
        viewModelScope.launch {
            repository.recordBackupExport(business, exportType, summary)
                .onFailure { notify(it.message ?: "Failed to record backup export") }
        }
    }

    fun restoreWorkspaceBackup(
        preview: WorkspaceBackupPreview,
        selectedModules: Set<BackupEntityModule>,
        onComplete: (Result<String>) -> Unit
    ) {
        val state = uiState.value
        val business = state.activeBusiness
        if (business == null) {
            onComplete(Result.failure(IllegalStateException("Select a workspace before restoring a backup.")))
            return
        }
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            onComplete(Result.failure(SecurityException("MANAGE_SETTINGS permission is required to restore workspace data.")))
            return
        }
        if (preview.businessId != business.id) {
            onComplete(Result.failure(IllegalArgumentException("This backup belongs to a different workspace.")))
            return
        }
        if (state.isInspectingExternalTenant) {
            onComplete(Result.failure(SecurityException("Workspace restore is unavailable while inspecting another tenant.")))
            return
        }
        if (selectedModules.isEmpty() || !preview.availableModules.containsAll(selectedModules)) {
            onComplete(Result.failure(IllegalArgumentException("Choose one or more modules available in this backup.")))
            return
        }
        val expenseIdsAlreadyPresent = if (BackupEntityModule.EXPENSES in selectedModules) {
            val existingIds = state.expenses.map { it.id }.toSet()
            preview.parsedSnapshot.expenses
                .filter { it.id.isNotBlank() && it.id in existingIds }
                .map { it.id }
        } else {
            emptyList()
        }
        if (expenseIdsAlreadyPresent.isNotEmpty()) {
            onComplete(
                Result.failure(
                    IllegalStateException(
                        "Expense restore would duplicate ${expenseIdsAlreadyPresent.size} existing record(s); " +
                            "the current ledger does not support safe in-place expense restore."
                    )
                )
            )
            return
        }
        viewModelScope.launch {
            var completedWrites = 0
            try {
                val actorName = state.activeMember?.displayName.orEmpty().ifBlank { userDisplayName }
                val actorRole = state.activeMember?.role.orEmpty().ifBlank {
                    if (business.ownerId == state.userProfile?.userId) PosRole.BUSINESS_OWNER.name else PosRole.CASHIER.name
                }
                val snapshot = preview.parsedSnapshot
                if (BackupEntityModule.PRODUCTS in selectedModules) {
                    snapshot.products.forEach { product ->
                        repository.saveProduct(business, product, actorName, actorRole).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.CUSTOMERS in selectedModules) {
                    snapshot.customers.forEach { customer ->
                        repository.saveCustomer(business, customer).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.SUPPLIERS in selectedModules) {
                    snapshot.suppliers.forEach { supplier ->
                        repository.saveSupplier(business, supplier).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.EXPENSES in selectedModules) {
                    snapshot.expenses.forEachIndexed { index, expense ->
                        repository.recordExpense(
                            business = business,
                            branchId = expense.branchId.ifBlank { state.activeBranch?.id.orEmpty() },
                            title = expense.title,
                            category = expense.category,
                            amountMinor = expense.amountMinor,
                            paymentMethod = expense.paymentMethod,
                            notes = expense.notes,
                            actorName = actorName,
                            actorRole = actorRole,
                            idempotencyKey = "workspace_backup_${preview.sha256Checksum}_${expense.id.ifBlank { index.toString() }}",
                            taxEnabled = expense.taxEnabled,
                            taxMinor = expense.taxMinor
                        ).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.BANK_ACCOUNTS in selectedModules) {
                    snapshot.bankAccounts.forEach { account ->
                        repository.suiteRepo.saveBankAccount(business, account).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.SETTINGS in selectedModules) {
                    val patch = snapshot.settings
                        ?: throw IllegalArgumentException("The selected backup does not contain business settings.")
                    repository.updateBusinessSettings(
                        business.copy(
                            taxRateBps = patch.taxRateBps,
                            receiptFooter = patch.receiptFooter,
                            allowNegativeStock = patch.allowNegativeStock,
                            requireMobileMoneyRef = patch.requireMobileMoneyRef
                        )
                    ).getOrThrow()
                    completedWrites++
                }
                onComplete(Result.success("Restored $completedWrites record(s) across ${selectedModules.size} selected module(s)."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onComplete(
                    Result.failure(
                        IllegalStateException(
                            "Restore stopped after $completedWrites write(s); earlier changes remain applied. ${e.message}",
                            e
                        )
                    )
                )
            }
        }
    }

    fun updateDeviceSessionId(deviceSessionId: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        val cleanId = deviceSessionId.trim()
        if (cleanId.isBlank()) {
            notify("Device session ID is required")
            return
        }
        viewModelScope.launch {
            repository.staffGovernanceRepo.registerOrHeartbeatDevice(
                business = business,
                deviceId = cleanId,
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120),
                osVersion = Build.VERSION.RELEASE.orEmpty().take(80),
                appVersion = "",
                userName = state.activeMember?.displayName.orEmpty(),
                branchId = state.activeBranch?.id.orEmpty()
            ).onSuccess { notify("Device session registered") }
                .onFailure { notify(it.message ?: "Failed to register device session") }
        }
    }

    fun revokeDevice(deviceId: String, reason: String) {
        setDeviceRevocation(deviceId, revoke = true, reason = reason)
    }

    fun restoreDevice(deviceId: String) {
        setDeviceRevocation(deviceId, revoke = false, reason = "")
    }

    private fun setDeviceRevocation(deviceId: String, revoke: Boolean, reason: String) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES) &&
            !state.hasPermission(PosPermission.MANAGE_SETTINGS)
        ) {
            notify("Permission denied: device management permission required")
            return
        }
        viewModelScope.launch {
            repository.staffGovernanceRepo.setDeviceRevocation(business, deviceId, revoke, reason)
                .onSuccess {
                    notify(if (revoke) "Device revoked" else "Device restored")
                }
                .onFailure { notify(it.message ?: "Failed to update device") }
        }
    }

    fun toggleStaffMemberActive(member: BusinessMember) {
        val state = uiState.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        if (member.userId == business.ownerId) {
            notify("Workspace owner cannot be deactivated")
            return
        }
        viewModelScope.launch {
            repository.setStaffMemberActive(business, member.userId, !member.isActive)
                .onSuccess { notify(if (member.isActive) "Staff member suspended" else "Staff member restored") }
                .onFailure { notify(it.message ?: "Failed to update staff status") }
        }
    }

    fun deleteStaffMember(staffUid: String) {
        val state = uiState.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notify("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        viewModelScope.launch {
            repository.deleteStaffMember(biz, staffUid)
                .onSuccess { notify("Staff member removed from workspace") }
                .onFailure { notify(it.message ?: "Failed to remove staff member") }
        }
    }

    fun clearSnackbar() {
        localState.update { it.copy(snackbarMessage = null, errorMessage = null) }
    }

    fun notify(message: String) {
        localState.update { it.copy(snackbarMessage = message) }
    }

    private fun computeDashboardMetrics(
        business: Business?,
        branches: List<Branch>,
        products: List<Product>,
        sales: List<Sale>,
        refunds: List<RefundRecord> = emptyList(),
        expenses: List<Expense>,
        customers: List<Customer> = emptyList(),
        suppliers: List<Supplier> = emptyList(),
        purchases: List<PurchaseOrder> = emptyList()
    ): DashboardMetrics {
        val tz = business?.timezone
            ?.takeIf { it.isNotBlank() }
            ?.let { configuredZone -> runCatching { TimeZone.getTimeZone(ZoneId.of(configuredZone)) }.getOrNull() }
            ?: TimeZone.getDefault()
        val nowCal = Calendar.getInstance(tz)
        val todayYear = nowCal.get(Calendar.YEAR)
        val todayDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val todayMonth = nowCal.get(Calendar.MONTH)

        val prevCal = (nowCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)
        val currentMonthIsoPrefix = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = tz }.format(nowCal.time)

        val validSales = sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" || it.status == "REFUNDED" }

        var todaySales = 0L
        var todayTxCount = 0
        var monthSales = 0L
        var prevMonthSales = 0L
        var totalRevenue = 0L
        var totalRefunded = 0L
        var totalCogs = 0L

        val productAgg = mutableMapOf<String, Pair<Long, Long>>()
        val branchAgg = mutableMapOf<String, Pair<Long, Int>>()

        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayYear = yesterdayCal.get(Calendar.YEAR)
        val yesterdayDay = yesterdayCal.get(Calendar.DAY_OF_YEAR)
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(nowCal.time)
        var yesterdaySales = 0L
        var yesterdayTxCount = 0
        val hourlyToday = LongArray(24)
        val paymentMixAgg = mutableMapOf<String, Int>()
        val customerAgg = mutableMapOf<String, Long>()
        var overdueCreditCount = 0
        var thisWeekSales = 0L
        var prevWeekSales = 0L
        var thisWeekTxCount = 0
        var prevWeekTxCount = 0
        val recentlySoldProductIds = mutableSetOf<String>()
        val recentlySoldProductNames = mutableSetOf<String>()
        val dayMillis = 24L * 60L * 60L * 1000L
        val startOfTodayMillis = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        for (sale in validSales) {
            val netSale = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            totalRevenue += sale.totalMinor
            totalRefunded += sale.refundedMinor
            totalCogs += sale.costOfGoodsMinor

            if (sale.dueAmountMinor > 0L && sale.dueDateIso.length >= 10 && sale.dueDateIso.take(10) < todayIso) {
                overdueCreditCount += 1
            }

            // Missing timestamps must not be silently treated as sales from today.
            // Keep the sale in lifetime totals, but only dated sales belong in period metrics.
            sale.createdAt?.toDate()?.let { saleDate ->
                val saleCal = Calendar.getInstance(tz).apply { time = saleDate }
                val saleMillis = saleDate.time
                val daysAgo = if (saleMillis >= startOfTodayMillis) 0L
                else Math.floorDiv(startOfTodayMillis - saleMillis + dayMillis - 1L, dayMillis)
                if (daysAgo in 0L..6L) {
                    thisWeekSales += netSale
                    thisWeekTxCount += 1
                } else if (daysAgo in 7L..13L) {
                    prevWeekSales += netSale
                    prevWeekTxCount += 1
                }
                if (daysAgo in 0L..29L) {
                    for (item in sale.items) {
                        (item["productId"] as? String)?.takeIf { it.isNotBlank() }?.let { recentlySoldProductIds.add(it) }
                        (item["name"] as? String)?.takeIf { it.isNotBlank() }?.let { recentlySoldProductNames.add(it) }
                    }
                }
                if (saleCal.get(Calendar.YEAR) == todayYear && saleCal.get(Calendar.DAY_OF_YEAR) == todayDay) {
                    todaySales += netSale
                    todayTxCount += 1
                    hourlyToday[saleCal.get(Calendar.HOUR_OF_DAY)] += netSale
                }
                if (saleCal.get(Calendar.YEAR) == yesterdayYear && saleCal.get(Calendar.DAY_OF_YEAR) == yesterdayDay) {
                    yesterdaySales += netSale
                    yesterdayTxCount += 1
                }
                if (saleCal.get(Calendar.YEAR) == todayYear && saleCal.get(Calendar.MONTH) == todayMonth) {
                    monthSales += netSale
                    sale.paymentSummary.split("+")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .forEach { method -> paymentMixAgg[method] = (paymentMixAgg[method] ?: 0) + 1 }
                    val customerLabel = sale.customerName.trim()
                    if (customerLabel.isNotBlank() && !customerLabel.equals("Walk-in Customer", ignoreCase = true)) {
                        customerAgg[customerLabel] = (customerAgg[customerLabel] ?: 0L) + netSale
                    }
                }
                if (saleCal.get(Calendar.YEAR) == prevYear && saleCal.get(Calendar.MONTH) == prevMonth) {
                    prevMonthSales += netSale
                }
            }

            val curBr = branchAgg[sale.branchId] ?: (0L to 0)
            branchAgg[sale.branchId] = (curBr.first + netSale) to (curBr.second + 1)

            for (item in sale.items) {
                val pName = item["name"] as? String ?: continue
                val qty = (item["qty"] as? Number)?.toLong() ?: 0L
                val line = (item["netLineMinor"] as? Number)?.toLong() ?: 0L
                val cur = productAgg[pName] ?: (0L to 0L)
                productAgg[pName] = (cur.first + qty) to (cur.second + line)
            }
        }

        val momGrowth = when {
            prevMonthSales > 0L -> ((monthSales - prevMonthSales).toDouble() / prevMonthSales.toDouble()) * 100.0
            monthSales > 0L -> 100.0
            else -> 0.0
        }

        val totalExpenses = expenses.sumOf { it.amountMinor }
        val monthExpenses = expenses.filter { exp ->
            val createdDate = exp.createdAt?.toDate()
            if (createdDate != null) {
                val expCal = Calendar.getInstance(tz).apply { time = createdDate }
                expCal.get(Calendar.YEAR) == todayYear && expCal.get(Calendar.MONTH) == todayMonth
            } else {
                exp.expenseDateIso.startsWith(currentMonthIsoPrefix)
            }
        }
        val monthExpensesTotal = monthExpenses.sumOf { it.amountMinor }
        val monthExpByCategory = monthExpenses
            .groupBy { it.category.ifBlank { "Operations" } }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        val cogsReturned = PosCalculator.cogsReturnedMinor(refunds, validSales.mapTo(mutableSetOf()) { it.id })
        val grossProfit = PosCalculator.grossProfit(totalRevenue, totalCogs, totalRefunded, cogsReturned)
        val netProfit = PosCalculator.netProfit(grossProfit, totalExpenses)

        val receivablesMinor = customers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val payablesMinor = suppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) } +
            purchases.filter { it.supplierId.isBlank() }.sumOf { it.balanceMinor.coerceAtLeast(0L) }

        val activeProducts = products.filter { it.isActive && !it.isService }
        val inventoryValuation = activeProducts.sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor }
        val lowStock = activeProducts.filter { it.stockQty in 1..it.minStockLevel }
        val outOfStock = activeProducts.filter { it.stockQty <= 0L }

        // Products stocked for 30+ days with no sale in the last 30 days. Skipped entirely when there is
        // no recent sales history, otherwise every product of a brand-new business would look "slow".
        val hasRecentSalesHistory = recentlySoldProductIds.isNotEmpty() || recentlySoldProductNames.isNotEmpty()
        val thirtyDaysAgoMillis = nowCal.timeInMillis - 30L * dayMillis
        val slowMoving = if (!hasRecentSalesHistory) emptyList() else activeProducts.filter { product ->
            val stockedLongEnough = product.createdAt?.toDate()?.time?.let { it <= thirtyDaysAgoMillis } ?: true
            product.stockQty > 0L &&
                stockedLongEnough &&
                product.id !in recentlySoldProductIds &&
                product.name !in recentlySoldProductNames
        }
        val slowMovingSorted = slowMoving.sortedByDescending { it.stockQty * it.purchasePriceMinor }

        val topProducts = productAgg.entries
            .sortedByDescending { it.value.second }
            .take(5)
            .map { TopProductMetric(it.key, it.value.first, it.value.second) }

        val branchPerf = branches.map { br ->
            val agg = branchAgg[br.id] ?: (0L to 0)
            BranchMetric(br.id, br.name, agg.first, agg.second)
        }

        val thirtyDayTrend = DashboardTrendCalculator.buildDailyTrend(
            sales = validSales,
            days = 30,
            tz = tz,
            nowMillis = nowCal.timeInMillis,
            refunds = refunds
        )
        val trend = thirtyDayTrend.takeLast(7)

        return DashboardMetrics(
            todaySalesMinor = todaySales,
            monthSalesMinor = monthSales,
            prevMonthSalesMinor = prevMonthSales,
            momGrowthPercent = momGrowth,
            grossProfitMinor = grossProfit,
            netProfitMinor = netProfit,
            totalExpensesMinor = totalExpenses,
            monthExpensesTotalMinor = monthExpensesTotal,
            monthExpensesByCategory = monthExpByCategory,
            receivablesMinor = receivablesMinor,
            payablesMinor = payablesMinor,
            transactionCount = validSales.size,
            todayTransactionCount = todayTxCount,
            inventoryValuationMinor = inventoryValuation,
            lowStockProducts = lowStock,
            outOfStockProducts = outOfStock,
            topProducts = topProducts,
            branchPerformance = branchPerf,
            sevenDayTrend = trend,
            thirtyDayTrend = thirtyDayTrend,
            yesterdaySalesMinor = yesterdaySales,
            yesterdayTransactionCount = yesterdayTxCount,
            todayAverageBasketMinor = if (todayTxCount > 0) todaySales / todayTxCount else 0L,
            hourlySalesToday = hourlyToday.toList(),
            peakHourToday = hourlyToday.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0L }?.index ?: -1,
            paymentMixThisMonth = paymentMixAgg.entries.sortedByDescending { it.value }.map { it.key to it.value },
            topCustomersThisMonth = customerAgg.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            overdueCreditSalesCount = overdueCreditCount,
            thisWeekSalesMinor = thisWeekSales,
            prevWeekSalesMinor = prevWeekSales,
            thisWeekTransactionCount = thisWeekTxCount,
            prevWeekTransactionCount = prevWeekTxCount,
            slowMovingProducts = slowMovingSorted.take(5),
            slowMovingValueMinor = slowMovingSorted.sumOf { it.stockQty * it.purchasePriceMinor },
            slowMovingCount = slowMovingSorted.size
        )
    }

    private fun computeNotifications(
        products: List<Product>,
        offlineQueue: List<OfflineSaleQueueEntity>,
        payments: List<PaymentRecord>,
        cashSessions: List<CashSession>
    ): List<PosNotification> {
        val list = mutableListOf<PosNotification>()
        val stockTrackedProducts = products.filter { it.isActive && !it.isService }
        val outCount = stockTrackedProducts.count { it.stockQty <= 0L }
        if (outCount > 0) {
            list.add(
                PosNotification(
                    id = "notif_out_stock",
                    severity = NotificationSeverity.CRITICAL,
                    category = "Inventory",
                    title = "$outCount Out-of-Stock SKU(s)",
                    message = "Replenish stock or raise a Purchase Order in CRM & Supply."
                )
            )
        }
        val lowCount = stockTrackedProducts.count { it.stockQty in 1..it.minStockLevel }
        if (lowCount > 0) {
            list.add(
                PosNotification(
                    id = "notif_low_stock",
                    severity = NotificationSeverity.WARNING,
                    category = "Inventory",
                    title = "$lowCount Low-Stock Alert(s)",
                    message = "Items at or below configured minimum reorder levels."
                )
            )
        }
        val cutoffIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 90) }.time
        )
        val quarantined = stockTrackedProducts.count { it.isQuarantined }
        val expiring = stockTrackedProducts.count { it.expiryDateIso.isNotBlank() && it.expiryDateIso <= cutoffIso }
        if (quarantined > 0 || expiring > 0) {
            list.add(
                PosNotification(
                    id = "notif_expiry",
                    severity = NotificationSeverity.WARNING,
                    category = "FEFO / Expiry",
                    title = "$quarantined Quarantined • $expiring Expiring Batch(es)",
                    message = "Review batch expiry dates and quarantine status in Inventory."
                )
            )
        }
        val pendingSync = offlineQueue.count { it.syncStatus != "SYNCHRONIZED" }
        if (pendingSync > 0) {
            list.add(
                PosNotification(
                    id = "notif_offline_sync",
                    severity = NotificationSeverity.INFO,
                    category = "Offline Sync",
                    title = "$pendingSync Queued Offline Sale(s)",
                    message = "Go online and tap Sync Now to commit pending transactions."
                )
            )
        }
        val unverifiedPay = payments.count { it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED" }
        if (unverifiedPay > 0) {
            list.add(
                PosNotification(
                    id = "notif_pay_recon",
                    severity = NotificationSeverity.WARNING,
                    category = "Payments",
                    title = "$unverifiedPay Payment(s) Need Reconciliation",
                    message = "Mobile Money / unverified callbacks awaiting manual confirmation in Finance."
                )
            )
        }
        val varianceSessions = cashSessions.count { it.status == "CLOSED" && it.varianceMinor != 0L }
        if (varianceSessions > 0) {
            list.add(
                PosNotification(
                    id = "notif_cash_variance",
                    severity = NotificationSeverity.INFO,
                    category = "Cash Drawer",
                    title = "$varianceSessions Shift(s) Closed with Variance",
                    message = "Inspect cash drawer reconciliation history in Finance."
                )
            )
        }
        return list
    }

    // -------------------------------------------------------------------------
    // Platform Super Admin & Global Broadcast Actions
    // -------------------------------------------------------------------------
    fun returnToOwnWorkspace() {
        val current = uiState.value
        val ownBizId = current.businesses
            .firstOrNull { it.ownerId == currentUserId || currentUserId in it.memberUids }
            ?.id
            ?: current.personalBusinessId
        if (ownBizId.isBlank()) {
            notify(if (current.language == "sw") "Biashara yako haikupatikana" else "Own workspace not found")
            return
        }
        switchBusiness(ownBizId)
    }

    fun inspectTenantDiagnostics(businessId: String) {
        if (!uiState.value.isPlatformAdmin) return
        viewModelScope.launch {
            localState.update { it.copy(inspectingDiagnosticsBusinessId = businessId) }
            val result = withContext(Dispatchers.IO) {
                repository.fetchPlatformTenantSnapshot(businessId)
            }
            result.onSuccess { summary ->
                localState.update { cur ->
                    cur.copy(
                        inspectingDiagnosticsBusinessId = null,
                        tenantDiagnostics = cur.tenantDiagnostics + (businessId to summary)
                    )
                }
            }.onFailure { err ->
                localState.update { it.copy(inspectingDiagnosticsBusinessId = null) }
                notify(err.message ?: "Failed to inspect tenant telemetry")
            }
        }
    }

    fun publishGlobalAnnouncement(
        title: String,
        message: String,
        swahiliTitle: String = "",
        swahiliMessage: String = "",
        severity: String,
        targetRoute: String
    ) {
        if (!uiState.value.isPlatformAdmin) {
            notify("Platform super-admin privileges required")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.publishGlobalAnnouncement(
                    title = title,
                    message = message,
                    swahiliTitle = swahiliTitle,
                    swahiliMessage = swahiliMessage,
                    severity = severity,
                    targetRoute = targetRoute
                )
            }
            result.onSuccess {
                notify(if (localState.value.language == "sw") "Tangazo limechapishwa kwa watumiaji wote" else "Global announcement published to all workspaces")
            }.onFailure { err ->
                notify(err.message ?: "Failed to publish announcement")
            }
        }
    }

    fun toggleGlobalAnnouncementStatus(announcementId: String, currentStatus: String) {
        if (!uiState.value.isPlatformAdmin) return
        val nextStatus = if (currentStatus == "PUBLISHED") "ARCHIVED" else "PUBLISHED"
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.updateGlobalAnnouncementStatus(announcementId, nextStatus)
            }.onSuccess {
                notify("Announcement marked $nextStatus")
            }.onFailure { err ->
                notify(err.message ?: "Failed to update announcement status")
            }
        }
    }

    fun deleteGlobalAnnouncement(announcementId: String) {
        if (!uiState.value.isPlatformAdmin) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.deleteGlobalAnnouncement(announcementId)
            }.onSuccess {
                notify("Announcement deleted")
            }.onFailure { err ->
                notify(err.message ?: "Failed to delete announcement")
            }
        }
    }

    fun markGlobalAnnouncementRead(announcementId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.markGlobalAnnouncementRead(announcementId)
            }
        }
    }

    private companion object {
        const val TAG = "PosViewModel"
    }
}

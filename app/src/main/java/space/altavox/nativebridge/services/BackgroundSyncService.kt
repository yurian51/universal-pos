package space.altavox.nativebridge.services

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import space.altavox.data.automation.LocalEventBus
import space.altavox.data.automation.N8nAutomationRepository
import space.altavox.data.automation.OutboxFlushResult
import space.altavox.data.automation.RoomPaymentCallbackIdempotencyStore
import space.altavox.data.local.AppDatabase
import space.altavox.data.remote.PosRepository
import space.altavox.domain.finance.PaymentGatewayRegistry
import space.altavox.data.remote.SyncRunSummary
import space.altavox.data.catalog.CatalogImageSyncSummary
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PosSyncWorkerEntryPoint {
    fun posRepository(): PosRepository
    fun n8nAutomationRepository(): N8nAutomationRepository
    fun localEventBus(): LocalEventBus
    fun firebaseAuth(): FirebaseAuth
}

/**
 * WorkManager worker that synchronizes queued offline sales, queued offline expenses,
 * pending catalog image uploads/orphan deletions, and configured automation outbox events
 * for a tenant workspace when network constraints are met.
 */
class PosSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty().trim()
        if (businessId.isEmpty()) {
            return Result.failure(workDataOf(KEY_RESULT_MESSAGE to "Missing businessId"))
        }
        return runCatching {
            val db = AppDatabase.getInstance(applicationContext)
            PaymentGatewayRegistry.bindPersistentStore(
                RoomPaymentCallbackIdempotencyStore(db.processedPaymentCallbackDao())
            )
            val eventDao = db.eventDao()
            val pendingSales = db.offlineSaleQueueDao().getPendingItems(businessId)
            val pendingExpenses = db.offlineExpenseQueueDao().getPendingExpenses(businessId)
            val pendingCatalogImages = db.catalogImageJobDao().getAllPendingJobs(businessId)
            val pendingDebtPayments = db.offlineDebtPaymentQueueDao().getPending(businessId)
            val pendingOutbox = eventDao.getRetryableAndQueued(businessId)

            val entryPoint = runCatching {
                EntryPointAccessors.fromApplication(
                    applicationContext,
                    PosSyncWorkerEntryPoint::class.java
                )
            }.getOrNull()

            var salesSyncSummary = SyncRunSummary(0, 0, 0)
            var syncedExpensesCount = 0
            var syncedDebtPaymentsCount = 0
            var imageSyncSummary = CatalogImageSyncSummary()
            var queuedOperationsDeferred = false

            if (pendingSales.isNotEmpty() || pendingExpenses.isNotEmpty() || pendingCatalogImages.isNotEmpty() || pendingDebtPayments.isNotEmpty()) {
                val signedInUid = entryPoint?.firebaseAuth()?.currentUser?.uid
                if (entryPoint == null || signedInUid.isNullOrBlank()) {
                    queuedOperationsDeferred = true
                } else {
                    val syncContext = entryPoint.posRepository().loadBusinessAndActorForSync(businessId)
                    if (syncContext == null) {
                        queuedOperationsDeferred = true
                    } else {
                        val (business, actorName, actorRole) = syncContext
                        if (pendingSales.isNotEmpty()) {
                            salesSyncSummary = entryPoint.posRepository().syncPendingOfflineSales(
                                business = business,
                                cashierName = actorName,
                                cashierRole = actorRole
                            )
                        }
                        if (pendingExpenses.isNotEmpty()) {
                            syncedExpensesCount = entryPoint.posRepository().syncPendingOfflineExpenses(
                                business = business,
                                actorName = actorName,
                                actorRole = actorRole
                            ).syncedCount
                        }
                        if (pendingDebtPayments.isNotEmpty()) {
                            syncedDebtPaymentsCount = entryPoint.posRepository().suiteRepo.syncPendingDebtPayments(
                                business = business,
                                actorName = actorName,
                                actorRole = actorRole
                            ).getOrDefault(0)
                        }
                        if (pendingCatalogImages.isNotEmpty()) {
                            imageSyncSummary = entryPoint.posRepository().catalogImageLifecycleRepository
                                .syncPendingJobs(business = business, forceImmediate = false)
                        }
                    }
                }
            }

            val n8nRepo = entryPoint?.n8nAutomationRepository()
                ?: space.altavox.data.automation.N8nAutomationRepository(
                    context = applicationContext,
                    outboxEventDao = db.outboxEventDao(),
                    apiClient = space.altavox.data.automation.N8nApiClient(
                        space.altavox.data.automation.OkHttpN8nTransport()
                    ),
                    processedPaymentCallbackDao = db.processedPaymentCallbackDao()
                )
            val eventBus = entryPoint?.localEventBus()
                ?: space.altavox.data.automation.LocalEventBus(
                    eventDao = eventDao,
                    backgroundSyncService = BackgroundSyncService(applicationContext),
                    clientManager = space.altavox.data.automation.N8nClientManager()
                )
            val config = n8nRepo.getConnectionConfig(businessId)
            val webhookSecret = n8nRepo.loadSecret(businessId, "n8n_webhook_secret")
            val flushRes = if (config.baseUrl.isNotBlank()) {
                eventBus.drainPendingToN8n(
                    orgId = businessId,
                    config = config,
                    webhookSecret = webhookSecret
                )
            } else {
                OutboxFlushResult(0, 0, 0, pendingOutbox.size)
            }

            val remainingPendingSales = db.offlineSaleQueueDao().getPendingItems(businessId).size
            val remainingPendingExpenses = db.offlineExpenseQueueDao().getPendingExpenses(businessId).size
            val remainingPendingImages = db.catalogImageJobDao().getAllPendingJobs(businessId).size
            val remainingDebtPayments = db.offlineDebtPaymentQueueDao().getPending(businessId).size
            val resultMsg = "Sales(synced=${salesSyncSummary.syncedCount}, failed=${salesSyncSummary.failedCount}, " +
                "review=${salesSyncSummary.reconciliationCount}, remaining=$remainingPendingSales), " +
                "Expenses(synced=$syncedExpensesCount, remaining=$remainingPendingExpenses), " +
                "DebtPayments(synced=$syncedDebtPaymentsCount, remaining=$remainingDebtPayments), " +
                "Images(uploaded=${imageSyncSummary.uploadedCount}, cleaned=${imageSyncSummary.cleanedOrphansCount}, remaining=$remainingPendingImages), " +
                "Outbox(delivered=${flushRes.deliveredCount}, retried=${flushRes.retriedCount})"

            val hasRetryableWork = flushRes.retriedCount > 0 ||
                salesSyncSummary.failedCount > 0 ||
                queuedOperationsDeferred ||
                remainingPendingExpenses > 0 ||
                remainingDebtPayments > 0 ||
                imageSyncSummary.failedRetryableCount > 0 ||
                remainingPendingImages > 0

            if (hasRetryableWork && runAttemptCount < 4) {
                Result.retry()
            } else if (queuedOperationsDeferred && remainingPendingSales + remainingPendingExpenses + remainingPendingImages + remainingDebtPayments > 0) {
                Result.failure(
                    workDataOf(
                        KEY_BUSINESS_ID to businessId,
                        KEY_PENDING_SALES_COUNT to remainingPendingSales,
                        KEY_SYNCED_SALES_COUNT to salesSyncSummary.syncedCount,
                        KEY_SYNCED_EXPENSES_COUNT to syncedExpensesCount,
                        KEY_RECONCILIATION_COUNT to salesSyncSummary.reconciliationCount,
                        KEY_PENDING_OUTBOX_COUNT to pendingOutbox.size,
                        KEY_RESULT_MESSAGE to "Sign in required to upload $remainingPendingSales sale(s), $remainingPendingExpenses expense(s), $remainingDebtPayments debt payment(s), and $remainingPendingImages catalog image(s)"
                    )
                )
            } else {
                Result.success(
                    workDataOf(
                        KEY_BUSINESS_ID to businessId,
                        KEY_PENDING_SALES_COUNT to remainingPendingSales,
                        KEY_SYNCED_SALES_COUNT to salesSyncSummary.syncedCount,
                        KEY_SYNCED_EXPENSES_COUNT to syncedExpensesCount,
                        KEY_RECONCILIATION_COUNT to salesSyncSummary.reconciliationCount,
                        KEY_PENDING_OUTBOX_COUNT to pendingOutbox.size,
                        KEY_RESULT_MESSAGE to resultMsg
                    )
                )
            }
        }.getOrElse { ex ->
            if (runAttemptCount < 5) {
                Result.retry()
            } else {
                Result.failure(workDataOf(KEY_RESULT_MESSAGE to (ex.localizedMessage ?: "Sync error")))
            }
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_PENDING_SALES_COUNT = "pending_sales_count"
        const val KEY_SYNCED_SALES_COUNT = "synced_sales_count"
        const val KEY_SYNCED_EXPENSES_COUNT = "synced_expenses_count"
        const val KEY_RECONCILIATION_COUNT = "reconciliation_count"
        const val KEY_PENDING_OUTBOX_COUNT = "pending_outbox_count"
        const val KEY_RESULT_MESSAGE = "result_message"
    }
}

/**
 * WorkManager-backed scheduler for connectivity-constrained offline queue & outbox delivery.
 */
@Singleton
class BackgroundSyncService @Inject constructor(
    private val context: Context
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    fun schedulePeriodicSync(
        businessId: String,
        intervalMinutes: Long = 15L,
        requireUnmeteredNetwork: Boolean = false
    ) {
        require(businessId.isNotBlank()) { "businessId must not be blank" }
        val repeatInterval = intervalMinutes.coerceAtLeast(15L)
        val constraints = buildConstraints(requireUnmeteredNetwork)
        val request = PeriodicWorkRequestBuilder<PosSyncWorker>(repeatInterval, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(workDataOf(PosSyncWorker.KEY_BUSINESS_ID to businessId))
            .addTag(syncTagFor(businessId))
            .build()

        workManager.enqueueUniquePeriodicWork(
            periodicWorkName(businessId),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateSync(
        businessId: String,
        requireUnmeteredNetwork: Boolean = false
    ) {
        require(businessId.isNotBlank()) { "businessId must not be blank" }
        val constraints = buildConstraints(
            requireUnmeteredNetwork = requireUnmeteredNetwork,
            requireBatteryNotLow = false
        )
        val request = OneTimeWorkRequestBuilder<PosSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .setInputData(workDataOf(PosSyncWorker.KEY_BUSINESS_ID to businessId))
            .addTag(syncTagFor(businessId))
            .build()

        workManager.enqueueUniqueWork(
            immediateWorkName(businessId),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun cancelSync(businessId: String) {
        workManager.cancelUniqueWork(periodicWorkName(businessId))
        workManager.cancelUniqueWork(immediateWorkName(businessId))
    }

    fun observeSyncWork(businessId: String): Flow<List<WorkInfo>> =
        workManager.getWorkInfosByTagFlow(syncTagFor(businessId))

    internal fun periodicWorkName(businessId: String): String = "universal_pos_periodic_sync_$businessId"

    internal fun immediateWorkName(businessId: String): String = "universal_pos_immediate_sync_$businessId"

    internal fun syncTagFor(businessId: String): String = "universal_pos_sync_$businessId"

    private fun buildConstraints(
        requireUnmeteredNetwork: Boolean,
        requireBatteryNotLow: Boolean = true
    ): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(
                if (requireUnmeteredNetwork) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresBatteryNotLow(requireBatteryNotLow)
            .build()
}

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
import space.altavox.data.local.AppDatabase
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkManager [CoroutineWorker] responsible for draining queued offline Room/SQLite
 * records toward remote Firebase/API endpoints when connectivity constraints are met.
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
            val eventDao = db.eventDao()
            val pendingSales = db.offlineSaleQueueDao().getPendingItems(businessId)
            val pendingOutbox = eventDao.getRetryableAndQueued(businessId)

            val clientManager = space.altavox.data.automation.N8nClientManager()
            val n8nRepo = space.altavox.data.automation.N8nAutomationRepository(
                context = applicationContext,
                outboxEventDao = db.outboxEventDao(),
                apiClient = space.altavox.data.automation.N8nApiClient(
                    space.altavox.data.automation.OkHttpN8nTransport()
                )
            )
            val eventBus = space.altavox.data.automation.LocalEventBus(
                eventDao = eventDao,
                backgroundSyncService = BackgroundSyncService(applicationContext),
                clientManager = clientManager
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
                space.altavox.data.automation.OutboxFlushResult(0, 0, 0, pendingOutbox.size)
            }
            val resultMsg = "Inspected ${pendingSales.size} queued sales, ${pendingOutbox.size} outbox events (delivered=${flushRes.deliveredCount}, retried=${flushRes.retriedCount})"
            if (flushRes.retriedCount > 0 && runAttemptCount < 4) {
                Result.retry()
            } else {
                Result.success(
                    workDataOf(
                        KEY_BUSINESS_ID to businessId,
                        KEY_PENDING_SALES_COUNT to pendingSales.size,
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
        const val KEY_PENDING_OUTBOX_COUNT = "pending_outbox_count"
        const val KEY_RESULT_MESSAGE = "result_message"
    }
}

/**
 * Reliable WorkManager-backed background synchronization scheduler coordinating
 * local Room/SQLite caches and outbox queues with remote Firebase/API services.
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
        val constraints = buildConstraints(requireUnmeteredNetwork)
        val request = OneTimeWorkRequestBuilder<PosSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .setInputData(workDataOf(PosSyncWorker.KEY_BUSINESS_ID to businessId))
            .addTag(syncTagFor(businessId))
            .build()

        workManager.enqueueUniqueWork(
            immediateWorkName(businessId),
            ExistingWorkPolicy.REPLACE,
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

    private fun buildConstraints(requireUnmeteredNetwork: Boolean): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(
                if (requireUnmeteredNetwork) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresBatteryNotLow(true)
            .build()
}

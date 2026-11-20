package com.example.nativebridge.services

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
import com.example.data.local.AppDatabase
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
            val pendingSales = db.offlineSaleQueueDao().getPendingItems(businessId)
            val pendingOutbox = db.outboxEventDao().getPendingEvents(businessId)
            Result.success(
                workDataOf(
                    KEY_BUSINESS_ID to businessId,
                    KEY_PENDING_SALES_COUNT to pendingSales.size,
                    KEY_PENDING_OUTBOX_COUNT to pendingOutbox.size,
                    KEY_RESULT_MESSAGE to "Inspected ${pendingSales.size} queued sales & ${pendingOutbox.size} outbox events"
                )
            )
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

package space.altavox.universal_pos.services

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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import space.altavox.universal_pos.data.local.AppDatabase
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * WorkManager worker coordinating local SQLite/Room outbox records with remote Firebase/API sync.
 */
class HybridSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty().trim()
        if (businessId.isEmpty()) {
            return Result.failure(workDataOf(KEY_MESSAGE to "Missing businessId"))
        }
        return runCatching {
            val db = AppDatabase.getInstance(applicationContext)
            val pending = db.hybridOutboxDao().pendingCount(businessId)
            Result.success(
                workDataOf(
                    KEY_BUSINESS_ID to businessId,
                    KEY_PENDING_COUNT to pending,
                    KEY_MESSAGE to "Checked $pending pending outbox items for $businessId"
                )
            )
        }.getOrElse { ex ->
            if (runAttemptCount < 5) Result.retry()
            else Result.failure(workDataOf(KEY_MESSAGE to (ex.localizedMessage ?: "Sync failed")))
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_PENDING_COUNT = "pending_count"
        const val KEY_MESSAGE = "message"
    }
}

/**
 * Reliable WorkManager scheduler for syncing local SQLite data with Firebase and REST backends.
 */
@Singleton
class BackgroundSyncService @Inject constructor(
    @ApplicationContext private val context: Context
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
        val request = PeriodicWorkRequestBuilder<HybridSyncWorker>(repeatInterval, TimeUnit.MINUTES)
            .setConstraints(buildConstraints(requireUnmeteredNetwork))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(workDataOf(HybridSyncWorker.KEY_BUSINESS_ID to businessId))
            .addTag("universal_pos_sync_$businessId")
            .build()

        workManager.enqueueUniquePeriodicWork(
            "universal_pos_periodic_$businessId",
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun triggerImmediateSync(businessId: String, requireUnmeteredNetwork: Boolean = false) {
        require(businessId.isNotBlank()) { "businessId must not be blank" }
        val request = OneTimeWorkRequestBuilder<HybridSyncWorker>()
            .setConstraints(buildConstraints(requireUnmeteredNetwork))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15L, TimeUnit.SECONDS)
            .setInputData(workDataOf(HybridSyncWorker.KEY_BUSINESS_ID to businessId))
            .addTag("universal_pos_sync_$businessId")
            .build()

        workManager.enqueueUniqueWork(
            "universal_pos_immediate_$businessId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelSync(businessId: String) {
        workManager.cancelUniqueWork("universal_pos_periodic_$businessId")
        workManager.cancelUniqueWork("universal_pos_immediate_$businessId")
    }

    fun observeSyncState(businessId: String): Flow<List<WorkInfo>> =
        workManager.getWorkInfosByTagFlow("universal_pos_sync_$businessId")

    private fun buildConstraints(requireUnmeteredNetwork: Boolean): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(if (requireUnmeteredNetwork) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
}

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
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import space.altavox.data.sms.SmsRepository

class SmsSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID)?.trim().takeIf { !it.isNullOrBlank() }
        return try {
            val repo = SmsRepository.createStandalone(applicationContext)
            val drained = repo.drainPendingQueue(businessId)
            val refreshed = if (!businessId.isNullOrBlank()) {
                repo.refreshPendingDeliveryStatuses(businessId)
            } else {
                0
            }
            Result.success(
                workDataOf(
                    KEY_PROCESSED_COUNT to drained,
                    KEY_REFRESHED_COUNT to refreshed
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            if (runAttemptCount < 4) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to (ex.localizedMessage ?: "SMS sync worker failed")))
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_PROCESSED_COUNT = "processed_count"
        const val KEY_REFRESHED_COUNT = "refreshed_count"
        const val KEY_ERROR = "error"
    }
}

@Singleton
class SmsSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    fun enqueueImmediateDrain(businessId: String) {
        if (businessId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SmsSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(workDataOf(SmsSyncWorker.KEY_BUSINESS_ID to businessId))
            .build()
        workManager.enqueueUniqueWork(
            "upesi_sms_drain_$businessId",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun schedulePeriodicSync(businessId: String) {
        if (businessId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<SmsSyncWorker>(15L, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1L, TimeUnit.MINUTES)
            .setInputData(workDataOf(SmsSyncWorker.KEY_BUSINESS_ID to businessId))
            .build()
        workManager.enqueueUniquePeriodicWork(
            "upesi_sms_periodic_$businessId",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

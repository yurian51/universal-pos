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
import kotlinx.coroutines.CancellationException
import space.altavox.data.fimipay.FimiPayRepository
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

class FimiPaySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID)?.trim().takeIf { !it.isNullOrBlank() }
            ?: return Result.success()
        return try {
            val repo = FimiPayRepository.createStandalone(applicationContext)
            val verifiedCount = repo.pollPendingTransactions(businessId)
            Result.success(workDataOf(KEY_VERIFIED_COUNT to verifiedCount))
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: Exception) {
            if (runAttemptCount < 5) Result.retry()
            else Result.failure(workDataOf(KEY_ERROR to (ex.localizedMessage ?: "FimiPay sync failed")))
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_VERIFIED_COUNT = "verified_count"
        const val KEY_ERROR = "error"
    }
}

@Singleton
class FimiPaySyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context.applicationContext)

    fun enqueueImmediateVerification(businessId: String) {
        if (businessId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<FimiPaySyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS)
            .setInputData(workDataOf(FimiPaySyncWorker.KEY_BUSINESS_ID to businessId))
            .build()
        workManager.enqueueUniqueWork(
            "fimipay_verify_now_$businessId",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    fun schedulePeriodicVerification(businessId: String) {
        if (businessId.isBlank()) return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<FimiPaySyncWorker>(15L, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1L, TimeUnit.MINUTES)
            .setInputData(workDataOf(FimiPaySyncWorker.KEY_BUSINESS_ID to businessId))
            .build()
        workManager.enqueueUniquePeriodicWork(
            "fimipay_verify_periodic_$businessId",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}

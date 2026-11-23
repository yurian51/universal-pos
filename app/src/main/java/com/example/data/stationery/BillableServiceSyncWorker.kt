package com.example.data.stationery

import android.content.Context
import android.util.Log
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
import com.example.data.local.AppDatabase
import com.example.data.local.BillableServiceEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Durable cloud synchronization for the local-first billable-service catalogue.
 * Work is scoped to one business and branch and survives the service screen lifecycle.
 */
class BillableServiceSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty()
        val branchId = inputData.getString(KEY_BRANCH_ID).orEmpty()
        if (businessId.isBlank()) return Result.failure()
        val uid = Firebase.auth.currentUser?.uid ?: return Result.retry()
        val dao = AppDatabase.getInstance(applicationContext).billableServiceDao()
        val firestore = Firebase.firestore

        return try {
            val businessRef = firestore.collection("businesses").document(businessId)
            val business = businessRef.get().await()
            if (!business.exists()) return Result.failure()
            val ownerId = business.getString("ownerId").orEmpty()
            val members = (business.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (uid != ownerId && uid !in members) return Result.failure()

            // Push the durable local outbox before applying remote snapshots.
            dao.getPendingSync(businessId).forEach { service ->
                pushService(service, businessRef, uid, ownerId, members)
                dao.updateSyncStatus(service.id, businessId, SYNCED)
            }

            val scopes = listOf("", branchId).distinct()
            for (scope in scopes) {
                val snapshot = businessRef.collection("billable_services")
                    .whereEqualTo("branchId", scope)
                    .get()
                    .await()
                for (document in snapshot.documents) {
                    val local = dao.getByIdForSync(document.id, businessId)
                    if (local?.syncStatus == PENDING) continue
                    val createdAt = document.getTimestamp("createdAt")?.toDate()?.time
                        ?: System.currentTimeMillis()
                    val updatedAt = document.getTimestamp("updatedAt")?.toDate()?.time ?: createdAt
                    val remote = BillableServiceEntity(
                        id = document.id,
                        businessId = businessId,
                        branchId = document.getString("branchId").orEmpty(),
                        name = document.getString("name").orEmpty(),
                        category = document.getString("category").orEmpty(),
                        unit = document.getString("unit").orEmpty(),
                        sellingRateMinor = document.getLong("sellingRateMinor") ?: 0L,
                        estimatedCostMinor = document.getLong("estimatedCostMinor") ?: 0L,
                        active = document.getBoolean("active") ?: true,
                        createdAtEpochMs = createdAt,
                        updatedAtEpochMs = updatedAt,
                        syncStatus = SYNCED
                    )
                    dao.upsert(remote)
                }
            }
            Result.success()
        } catch (error: Exception) {
            Log.w(TAG, "Billable service sync will retry.", error)
            if (runAttemptCount >= MAX_ATTEMPTS) Result.failure() else Result.retry()
        }
    }

    private suspend fun pushService(
        service: BillableServiceEntity,
        businessRef: com.google.firebase.firestore.DocumentReference,
        uid: String,
        ownerId: String,
        members: List<String>
    ) {
        require(uid == ownerId || uid in members) { "Business membership changed" }
        val ref = businessRef.collection("billable_services").document(service.id)
        val existing = ref.get().await()
        val fields = mapOf(
            "branchId" to service.branchId,
            "name" to service.name.take(120),
            "category" to service.category,
            "unit" to service.unit,
            "sellingRateMinor" to service.sellingRateMinor,
            "estimatedCostMinor" to service.estimatedCostMinor,
            "active" to service.active,
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (existing.exists()) {
            require(existing.getString("businessId") == service.businessId) {
                "Service belongs to another business"
            }
            ref.update(fields).await()
        } else {
            ref.set(fields + mapOf(
                "businessId" to service.businessId,
                "ownerId" to ownerId,
                "memberUids" to members,
                "createdByUid" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )).await()
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_BRANCH_ID = "branch_id"
        private const val TAG = "BillableServiceSync"
        private const val SYNCED = "SYNCED"
        private const val PENDING = "PENDING"
        private const val MAX_ATTEMPTS = 8
    }
}

object BillableServiceSyncScheduler {
    private const val PERIODIC_PREFIX = "billable-services-periodic-"
    private const val IMMEDIATE_PREFIX = "billable-services-now-"

    private fun constraints() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    private fun key(value: String): String = value.hashCode().toUInt().toString(16)

    fun enqueueNow(context: Context, businessId: String, branchId: String) {
        if (businessId.isBlank()) return
        val request = OneTimeWorkRequestBuilder<BillableServiceSyncWorker>()
            .setConstraints(constraints())
            .setInputData(workDataOf(
                BillableServiceSyncWorker.KEY_BUSINESS_ID to businessId,
                BillableServiceSyncWorker.KEY_BRANCH_ID to branchId
            ))
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                30,
                TimeUnit.SECONDS
            )
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            IMMEDIATE_PREFIX + key("$businessId:$branchId"),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun schedulePeriodic(context: Context, businessId: String, branchId: String) {
        if (businessId.isBlank()) return
        val request = PeriodicWorkRequestBuilder<BillableServiceSyncWorker>(
            6, TimeUnit.HOURS,
            1, TimeUnit.HOURS
        )
            .setConstraints(constraints())
            .setInputData(workDataOf(
                BillableServiceSyncWorker.KEY_BUSINESS_ID to businessId,
                BillableServiceSyncWorker.KEY_BRANCH_ID to branchId
            ))
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_PREFIX + key("$businessId:$branchId"),
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        enqueueNow(context, businessId, branchId)
    }
}

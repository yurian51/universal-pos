package space.altavox.nativebridge.services

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import space.altavox.R
import space.altavox.data.local.AppDatabase
import space.altavox.domain.trust.TrustDraftSyncState
import java.io.File
import java.util.concurrent.TimeUnit

class UniversalTrustSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val businessId = inputData.getString(KEY_BUSINESS_ID).orEmpty().trim()
        val ownerId = inputData.getString(KEY_OWNER_ID).orEmpty().trim()
        if (businessId.isBlank()) return Result.success()

        val uid = Firebase.auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return Result.retry()

        return try {
            val db = AppDatabase.getInstance(applicationContext)
            val dao = db.universalTrustDao()
            val firestore = FirebaseFirestore.getInstance(
                applicationContext.getString(R.string.firestore_database_id)
            )
            val storage = FirebaseStorage.getInstance()
            val bizRef = firestore.collection("businesses").document(businessId)

            val pendingKyc = dao.getPendingSyncKycCases(businessId)
            for (kyc in pendingKyc) {
                val docRef = bizRef.collection("trust_kyc_cases").document(kyc.id)
                val remoteSnap = docRef.get().await()
                val remoteStatus = remoteSnap.getString("status").orEmpty()
                if (remoteSnap.exists() && remoteStatus in setOf("VERIFIED", "REJECTED", "EXPIRED")) {
                    dao.upsertKycCase(
                        kyc.copy(
                            status = remoteStatus,
                            decidedByUid = remoteSnap.getString("decidedByUid").orEmpty(),
                            decisionReason = remoteSnap.getString("decisionReason").orEmpty(),
                            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name,
                            serverAuthoritativeEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    docRef.set(
                        hashMapOf(
                            "businessId" to businessId,
                            "ownerId" to ownerId.ifBlank { uid },
                            "memberUids" to listOfNotNull(ownerId.ifBlank { null }, uid).distinct(),
                            "individualProfileId" to kyc.individualProfileId,
                            "subjectDisplayName" to kyc.subjectDisplayName,
                            "subjectScope" to kyc.subjectScope,
                            "status" to if (kyc.status == "VERIFIED") "PENDING_VERIFICATION" else kyc.status,
                            "verificationMethod" to kyc.verificationMethod,
                            "riskScore" to kyc.riskScore,
                            "riskLevel" to kyc.riskLevel,
                            "submittedByUid" to kyc.submittedByUid,
                            "idempotencyKey" to kyc.idempotencyKey,
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "createdAt" to (remoteSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                        ),
                        SetOptions.merge()
                    ).await()
                    dao.upsertKycCase(kyc.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name))
                }

                dao.getIdentityDocsForCase(businessId, kyc.id).forEach { doc ->
                    if (doc.encryptedFilePath.isNotBlank() &&
                        doc.syncState != TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name
                    ) {
                        val encFile = File(doc.encryptedFilePath)
                        if (encFile.exists() && doc.storageObjectPath.isNotBlank()) {
                            storage.reference.child(doc.storageObjectPath).putBytes(encFile.readBytes()).await()
                            dao.upsertIdentityDocument(
                                doc.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name)
                            )
                        }
                    }
                }
            }

            val pendingKyb = dao.getPendingSyncKybCases(businessId)
            for (kyb in pendingKyb) {
                val docRef = bizRef.collection("trust_kyb_cases").document(kyb.id)
                val remoteSnap = docRef.get().await()
                val remoteStatus = remoteSnap.getString("status").orEmpty()
                if (remoteSnap.exists() && remoteStatus in setOf("VERIFIED", "REJECTED", "EXPIRED")) {
                    dao.upsertKybCase(
                        kyb.copy(
                            status = remoteStatus,
                            decidedByUid = remoteSnap.getString("decidedByUid").orEmpty(),
                            decisionReason = remoteSnap.getString("decisionReason").orEmpty(),
                            syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name,
                            serverAuthoritativeEpochMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    docRef.set(
                        hashMapOf(
                            "businessId" to businessId,
                            "ownerId" to ownerId.ifBlank { uid },
                            "memberUids" to listOfNotNull(ownerId.ifBlank { null }, uid).distinct(),
                            "businessProfileId" to kyb.businessProfileId,
                            "businessDisplayName" to kyb.businessDisplayName,
                            "entityStructure" to kyb.entityStructure,
                            "status" to if (kyb.status == "VERIFIED") "PENDING_VERIFICATION" else kyb.status,
                            "verificationMethod" to kyb.verificationMethod,
                            "riskScore" to kyb.riskScore,
                            "riskLevel" to kyb.riskLevel,
                            "submittedByUid" to kyb.submittedByUid,
                            "idempotencyKey" to kyb.idempotencyKey,
                            "updatedAt" to FieldValue.serverTimestamp(),
                            "createdAt" to (remoteSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                        ),
                        SetOptions.merge()
                    ).await()
                    dao.upsertKybCase(kyb.copy(syncState = TrustDraftSyncState.SYNCED_SERVER_CONFIRMED.name))
                }
            }

            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("UniversalTrustSyncWorker", "Sync attempt deferred", e)
            Result.retry()
        }
    }

    companion object {
        const val KEY_BUSINESS_ID = "business_id"
        const val KEY_OWNER_ID = "owner_id"

        fun enqueueOneTimeSync(context: Context, businessId: String, ownerId: String) {
            if (businessId.isBlank()) return
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<UniversalTrustSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .setInputData(workDataOf(KEY_BUSINESS_ID to businessId, KEY_OWNER_ID to ownerId))
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork("universal_trust_sync_$businessId", ExistingWorkPolicy.KEEP, req)
        }
    }
}

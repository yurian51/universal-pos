package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BillableServiceDao
import com.example.data.local.BillableServiceEntity
import com.example.data.stationery.BillableServiceSyncScheduler
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collect
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Room remains the source of truth for the UI. Cloud writes are queued locally
 * by syncStatus=PENDING and retried by the active Firestore listener when connectivity returns.
 */
@HiltViewModel
class StationeryServicesViewModel @Inject constructor(
    private val serviceDao: BillableServiceDao,
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth,
    @ApplicationContext private val appContext: Context
) : ViewModel() {
    private var syncJob: Job? = null

    fun observeServices(businessId: String, branchId: String): Flow<List<BillableServiceEntity>> =
        serviceDao.observeAll(businessId, branchId)

    fun syncNow(businessId: String, branchId: String) {
        if (businessId.isBlank() || auth.currentUser == null) return
        BillableServiceSyncScheduler.schedulePeriodic(appContext, businessId, branchId)
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            val uid = auth.currentUser?.uid ?: return@launch
            while (isActive && auth.currentUser?.uid == uid) {
                try {
                    val businessRef = firestore.collection("businesses").document(businessId)
                    val business = businessRef.get().await()
                    check(business.exists()) { "Business workspace not found" }
                    val ownerId = business.getString("ownerId").orEmpty()
                    val memberUids = (business.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    check(uid == ownerId || uid in memberUids) { "You are not a member of this business" }
                    val serviceCollection = businessRef.collection("billable_services")
                    val branchScopes = listOfNotNull("", branchId.takeIf { it.isNotBlank() }).distinct()

                    // Snapshot listeners keep other signed-in devices' catalogues current.
                    // Pending local writes are retried after connectivity returns or a remote change arrives.
                    coroutineScope {
                        branchScopes.forEach { scopeBranch ->
                            launch {
                                serviceCollection
                                    .whereEqualTo("branchId", scopeBranch)
                                    .snapshots()
                                    .collect { snapshot ->
                                        serviceDao.getPendingSync(businessId).forEach { pending ->
                                            runCatching { pushService(pending, ownerId, memberUids) }
                                                .onSuccess { serviceDao.updateSyncStatus(pending.id, businessId, "SYNCED") }
                                        }
                                        snapshot.documents.forEach { doc ->
                                            val current = serviceDao.getByIdForSync(doc.id, businessId)
                                            if (current?.syncStatus != "PENDING") {
                                                val createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                                                val updatedAt = doc.getTimestamp("updatedAt")?.toDate()?.time ?: createdAt
                                                val service = BillableServiceEntity(
                                                    id = doc.id,
                                                    businessId = businessId,
                                                    branchId = doc.getString("branchId").orEmpty(),
                                                    name = doc.getString("name").orEmpty(),
                                                    category = doc.getString("category").orEmpty(),
                                                    unit = doc.getString("unit").orEmpty(),
                                                    sellingRateMinor = doc.getLong("sellingRateMinor") ?: 0L,
                                                    estimatedCostMinor = doc.getLong("estimatedCostMinor") ?: 0L,
                                                    active = doc.getBoolean("active") ?: true,
                                                    createdAtEpochMs = createdAt,
                                                    updatedAtEpochMs = updatedAt,
                                                    syncStatus = "SYNCED"
                                                )
                                                serviceDao.upsert(service)
                                            }
                                        }
                                    }
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the Room catalogue usable offline and retry the cloud session.
                    delay(10_000L)
                }
            }
        }
    }

    private suspend fun pushService(
        service: BillableServiceEntity,
        ownerId: String,
        memberUids: List<String>
    ) {
        val uid = auth.currentUser?.uid ?: error("Authentication required")
        require(uid == ownerId || uid in memberUids) { "Business membership changed" }
        val ref = firestore.collection("businesses")
            .document(service.businessId)
            .collection("billable_services")
            .document(service.id)
        val existing = ref.get().await()
        val mutableFields = mapOf(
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
            require(existing.getString("businessId") == service.businessId) { "Service belongs to another business" }
            ref.update(mutableFields).await()
        } else {
            ref.set(
                mutableFields + mapOf(
                    "businessId" to service.businessId,
                    "ownerId" to ownerId,
                    "memberUids" to memberUids,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun saveService(
        businessId: String,
        branchId: String,
        existing: BillableServiceEntity?,
        name: String,
        category: String,
        unit: String,
        sellingRateMinor: Long,
        estimatedCostMinor: Long,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                require(businessId.isNotBlank()) { "Select a business workspace first" }
                val cleanName = name.trim()
                require(cleanName.isNotEmpty()) { "Service name is required" }
                require(category in BillableServiceEntity.CATEGORIES) { "Select a valid service category" }
                require(unit in BillableServiceEntity.UNITS) { "Select a valid billing unit" }
                require(sellingRateMinor > 0L) { "Selling price must be greater than zero" }
                require(estimatedCostMinor >= 0L) { "Estimated cost cannot be negative" }
                val targetBranchId = existing?.branchId ?: branchId
                val excludedId = existing?.id.orEmpty()
                require(
                    serviceDao.countActiveNameConflicts(
                        businessId = businessId,
                        branchId = targetBranchId,
                        name = cleanName,
                        excludingId = excludedId
                    ) == 0
                ) { "A service with this name already exists in the selected business/branch" }
                if (existing != null) {
                    val stored = serviceDao.getById(existing.id, businessId)
                        ?: error("This service no longer belongs to the active business")
                    require(stored.branchId == existing.branchId) {
                        "Service branch changed. Reload the catalogue before editing."
                    }
                }
                val now = System.currentTimeMillis()
                val service = BillableServiceEntity(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    businessId = businessId,
                    branchId = targetBranchId,
                    name = cleanName,
                    category = category,
                    unit = unit,
                    sellingRateMinor = sellingRateMinor,
                    estimatedCostMinor = estimatedCostMinor,
                    active = true,
                    createdAtEpochMs = existing?.createdAtEpochMs ?: now,
                    updatedAtEpochMs = now,
                    syncStatus = "PENDING"
                )
                serviceDao.upsert(service)
                BillableServiceSyncScheduler.enqueueNow(appContext, businessId, targetBranchId)
                runCatching {
                    val business = firestore.collection("businesses").document(businessId).get().await()
                    check(business.exists()) { "Business workspace not found" }
                    val ownerId = business.getString("ownerId").orEmpty()
                    val members = (business.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    pushService(service, ownerId, members)
                    serviceDao.updateSyncStatus(service.id, businessId, "SYNCED")
                }
                // Local save succeeds even while offline; syncNow retries the pending cloud write.
            }
            onComplete(result)
        }
    }

    fun archiveService(service: BillableServiceEntity, onComplete: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val result = runCatching {
                serviceDao.archive(service.id, service.businessId, System.currentTimeMillis())
                BillableServiceSyncScheduler.enqueueNow(appContext, service.businessId, service.branchId)
                runCatching {
                    val business = firestore.collection("businesses").document(service.businessId).get().await()
                    check(business.exists()) { "Business workspace not found" }
                    val ownerId = business.getString("ownerId").orEmpty()
                    val members = (business.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val archived = serviceDao.getByIdForSync(service.id, service.businessId)
                        ?: error("Service not found")
                    pushService(archived, ownerId, members)
                    serviceDao.updateSyncStatus(service.id, service.businessId, "SYNCED")
                }
            }
            onComplete(result)
        }
    }
}

package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.BillableServiceDao
import com.example.data.local.BillableServiceEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.UUID

@HiltViewModel
class StationeryServicesViewModel @Inject constructor(
    private val serviceDao: BillableServiceDao
) : ViewModel() {
    fun observeServices(businessId: String, branchId: String): Flow<List<BillableServiceEntity>> =
        serviceDao.observeAll(businessId, branchId)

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
                serviceDao.upsert(
                    BillableServiceEntity(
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
                        updatedAtEpochMs = now
                    )
                )
            }
            onComplete(result)
        }
    }

    fun archiveService(service: BillableServiceEntity, onComplete: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onComplete(runCatching {
                serviceDao.archive(service.id, service.businessId, System.currentTimeMillis())
                Unit
            })
        }
    }
}

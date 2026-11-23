package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BillableServiceDao {
    @Query("""
        SELECT * FROM billable_services
        WHERE businessId = :businessId
          AND (branchId = '' OR branchId = :branchId)
          AND active = 1
        ORDER BY category ASC, name COLLATE NOCASE ASC
    """)
    fun observeActive(businessId: String, branchId: String): Flow<List<BillableServiceEntity>>

    @Query("""
        SELECT * FROM billable_services
        WHERE businessId = :businessId
          AND (branchId = '' OR branchId = :branchId)
        ORDER BY active DESC, category ASC, name COLLATE NOCASE ASC
    """)
    fun observeAll(businessId: String, branchId: String): Flow<List<BillableServiceEntity>>

    @Query("SELECT * FROM billable_services WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getById(id: String, businessId: String): BillableServiceEntity?

    /** Counts case-insensitive active-name collisions in the branch-visible catalogue. */
    @Query("""
        SELECT COUNT(*) FROM billable_services
        WHERE businessId = :businessId
          AND (:branchId = '' OR branchId = '' OR branchId = :branchId)
          AND active = 1
          AND lower(trim(name)) = lower(trim(:name))
          AND id != :excludingId
    """)
    suspend fun countActiveNameConflicts(
        businessId: String,
        branchId: String,
        name: String,
        excludingId: String
    ): Int

    @Query("SELECT * FROM billable_services WHERE businessId = :businessId AND syncStatus = 'PENDING' ORDER BY updatedAtEpochMs ASC")
    suspend fun getPendingSync(businessId: String): List<BillableServiceEntity>

    @Query("SELECT * FROM billable_services WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getByIdForSync(id: String, businessId: String): BillableServiceEntity?

    @Query("UPDATE billable_services SET syncStatus = :status WHERE id = :id AND businessId = :businessId")
    suspend fun updateSyncStatus(id: String, businessId: String, status: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(services: List<BillableServiceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(service: BillableServiceEntity)

    @Query("""
        UPDATE billable_services
        SET active = 0, updatedAtEpochMs = :updatedAtEpochMs, syncStatus = 'PENDING'
        WHERE id = :id AND businessId = :businessId
    """)
    suspend fun archive(id: String, businessId: String, updatedAtEpochMs: Long): Int

    @Query("DELETE FROM billable_services WHERE id = :id AND businessId = :businessId")
    suspend fun deletePermanently(id: String, businessId: String): Int

    @Query("SELECT COUNT(*) FROM billable_services WHERE businessId = :businessId AND active = 1")
    suspend fun countActive(businessId: String): Int
}

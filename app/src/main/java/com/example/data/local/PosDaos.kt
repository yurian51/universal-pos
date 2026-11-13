package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductCacheDao {
    @Query("SELECT * FROM cached_products WHERE businessId = :businessId AND isActive = 1 ORDER BY name ASC")
    fun observeProducts(businessId: String): Flow<List<CachedProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(products: List<CachedProductEntity>)

    @Query("UPDATE cached_products SET stockQty = MAX(0, stockQty - :qty) WHERE id = :productId")
    suspend fun decrementLocalStock(productId: String, qty: Long)

    @Query("DELETE FROM cached_products WHERE businessId = :businessId")
    suspend fun clearForBusiness(businessId: String)
}

@Dao
interface CustomerCacheDao {
    @Query("SELECT * FROM cached_customers WHERE businessId = :businessId ORDER BY name ASC")
    fun observeCustomers(businessId: String): Flow<List<CachedCustomerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(customers: List<CachedCustomerEntity>)
}

@Dao
interface OfflineSaleQueueDao {
    @Query("SELECT * FROM offline_sale_queue WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeQueue(businessId: String): Flow<List<OfflineSaleQueueEntity>>

    @Query("SELECT * FROM offline_sale_queue WHERE businessId = :businessId AND syncStatus IN ('PENDING', 'FAILED') ORDER BY createdEpochMs ASC")
    suspend fun getPendingItems(businessId: String): List<OfflineSaleQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineSaleQueueEntity)

    @Query("UPDATE offline_sale_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error WHERE localId = :localId")
    suspend fun updateSyncState(localId: String, status: String, retryCount: Int, error: String)

    @Query("DELETE FROM offline_sale_queue WHERE localId = :localId")
    suspend fun deleteById(localId: String)
}

@Dao
interface ParkedCartDao {
    @Query("SELECT * FROM parked_carts WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeParkedCarts(businessId: String): Flow<List<ParkedCartEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(cart: ParkedCartEntity)

    @Query("DELETE FROM parked_carts WHERE localId = :localId")
    suspend fun deleteById(localId: String)
}

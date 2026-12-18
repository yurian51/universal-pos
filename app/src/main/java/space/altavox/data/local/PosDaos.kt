package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductCacheDao {
    @Query("SELECT * FROM cached_products WHERE businessId = :businessId AND isActive = 1 ORDER BY name ASC")
    fun observeProducts(businessId: String): Flow<List<CachedProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(products: List<CachedProductEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: CachedProductEntity)

    @Query("SELECT id FROM cached_products WHERE businessId = :businessId")
    suspend fun getAllIdsForBusiness(businessId: String): List<String>

    @Query("DELETE FROM cached_products WHERE businessId = :businessId AND id IN (:productIds)")
    suspend fun deleteByIds(businessId: String, productIds: List<String>)

    @Query(
        "UPDATE cached_products SET imageUrl = :imageUrl, imageStoragePath = :imageStoragePath, " +
            "imageStatus = :imageStatus, imageUpdatedEpochMs = :imageUpdatedEpochMs, " +
            "localStagedImagePath = :localStagedImagePath, updatedEpochMs = :updatedEpochMs " +
            "WHERE id = :productId AND businessId = :businessId"
    )
    suspend fun updateImageMetadata(
        businessId: String,
        productId: String,
        imageUrl: String,
        imageStoragePath: String,
        imageStatus: String,
        imageUpdatedEpochMs: Long,
        localStagedImagePath: String,
        updatedEpochMs: Long = System.currentTimeMillis()
    ): Int

    @Query(
        "SELECT COUNT(*) FROM cached_products WHERE businessId = :businessId AND id != :excludeProductId " +
            "AND isActive = 1 AND (" +
            "(:storagePath != '' AND (imageStoragePath = :storagePath OR imageUrl LIKE '%' || :storagePath || '%')) " +
            "OR (:imageUrl != '' AND imageUrl = :imageUrl))"
    )
    suspend fun countOtherActiveProductsReferencingImage(
        businessId: String,
        excludeProductId: String,
        storagePath: String,
        imageUrl: String
    ): Int

    @Query(
        "UPDATE cached_products SET stockQty = stockQty - :qty " +
            "WHERE id = :productId AND businessId = :businessId AND branchId = :branchId " +
            "AND isActive = 1 AND isQuarantined = 0 AND :qty > 0 AND stockQty >= :qty"
    )
    suspend fun decrementLocalStock(
        businessId: String,
        branchId: String,
        productId: String,
        qty: Long
    ): Int

    @Query(
        "UPDATE cached_products SET stockQty = stockQty - :qty " +
            "WHERE id = :productId AND businessId = :businessId AND branchId = :branchId " +
            "AND isActive = 1 AND isQuarantined = 0 AND :qty > 0"
    )
    suspend fun decrementLocalStockAllowNegative(
        businessId: String,
        branchId: String,
        productId: String,
        qty: Long
    ): Int

    @Query("DELETE FROM cached_products WHERE businessId = :businessId")
    suspend fun clearForBusiness(businessId: String)
}

@Dao
interface CustomerCacheDao {
    @Query("SELECT * FROM cached_customers WHERE businessId = :businessId ORDER BY name ASC")
    fun observeCustomers(businessId: String): Flow<List<CachedCustomerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(customers: List<CachedCustomerEntity>)

    @Query(
        "UPDATE cached_customers SET outstandingBalanceMinor = MAX(0, outstandingBalanceMinor + :deltaMinor), " +
            "totalPaymentsMinor = CASE WHEN :deltaMinor < 0 THEN totalPaymentsMinor + (-:deltaMinor) ELSE totalPaymentsMinor END " +
            "WHERE businessId = :businessId AND id = :customerId"
    )
    suspend fun adjustLocalBalance(businessId: String, customerId: String, deltaMinor: Long): Int
}

@Dao
interface OfflineSaleQueueDao {
    @Query("SELECT * FROM offline_sale_queue WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeQueue(businessId: String): Flow<List<OfflineSaleQueueEntity>>

    @Query(
        "SELECT * FROM offline_sale_queue WHERE businessId = :businessId " +
            "AND syncStatus IN ('PENDING', 'FAILED', 'QUEUED', 'FAILED_RETRYABLE', 'UPLOADING') " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getPendingItems(businessId: String): List<OfflineSaleQueueEntity>

    @Query(
        "SELECT * FROM offline_sale_queue WHERE businessId = :businessId " +
            "AND syncStatus IN ('PENDING', 'FAILED', 'QUEUED', 'FAILED_RETRYABLE', 'UPLOADING') " +
            "AND nextAttemptEpochMs <= :nowEpochMs " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getDuePendingItems(businessId: String, nowEpochMs: Long): List<OfflineSaleQueueEntity>

    @Query(
        "SELECT * FROM offline_sale_queue WHERE businessId = :businessId " +
            "AND idempotencyKey = :idempotencyKey LIMIT 1"
    )
    suspend fun findByIdempotencyKey(
        businessId: String,
        idempotencyKey: String
    ): OfflineSaleQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineSaleQueueEntity)

    @Query("UPDATE offline_sale_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error WHERE localId = :localId")
    suspend fun updateSyncState(localId: String, status: String, retryCount: Int, error: String)

    @Query("UPDATE offline_sale_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error, nextAttemptEpochMs = :nextAttemptEpochMs WHERE localId = :localId AND businessId = :businessId")
    suspend fun updateSyncStateWithBackoff(localId: String, businessId: String, status: String, retryCount: Int, error: String, nextAttemptEpochMs: Long)

    @Query("UPDATE offline_sale_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error WHERE localId = :localId AND businessId = :businessId")
    suspend fun updateSyncState(localId: String, businessId: String, status: String, retryCount: Int, error: String)

    @Query("UPDATE offline_sale_queue SET syncStatus = 'SYNCHRONIZED', receiptNumber = :serverReceiptNumber, retryCount = :retryCount, lastError = '' WHERE localId = :localId")
    suspend fun markSynchronized(localId: String, serverReceiptNumber: String, retryCount: Int)

    @Query("UPDATE offline_sale_queue SET syncStatus = 'SYNCHRONIZED', receiptNumber = :serverReceiptNumber, retryCount = :retryCount, lastError = '' WHERE localId = :localId AND businessId = :businessId")
    suspend fun markSynchronized(localId: String, businessId: String, serverReceiptNumber: String, retryCount: Int)

    @Query(
        "UPDATE offline_sale_queue SET syncStatus = 'QUEUED', retryCount = 0, nextAttemptEpochMs = 0, lastError = 'Queued manually for retry' " +
            "WHERE localId = :localId AND businessId = :businessId " +
            "AND syncStatus IN ('QUEUED', 'PENDING', 'FAILED', 'FAILED_RETRYABLE')"
    )
    suspend fun requeueForRetry(localId: String, businessId: String): Int

    @Query(
        "DELETE FROM offline_sale_queue WHERE localId = :localId AND businessId = :businessId " +
            "AND syncStatus IN ('SYNCHRONIZED', 'VERIFIED', 'FAILED')"
    )
    suspend fun dismissResolvedItem(localId: String, businessId: String): Int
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

@Dao
interface OutboxEventDao {
    @Query("SELECT * FROM outbox_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 200")
    fun observeOutbox(businessId: String): Flow<List<OutboxEventEntity>>

    @Query(
        "SELECT * FROM outbox_events WHERE businessId = :businessId " +
            "AND status IN ('QUEUED', 'FAILED_RETRYABLE') AND nextAttemptEpochMs <= :nowEpochMs " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getPendingEvents(businessId: String, nowEpochMs: Long = Long.MAX_VALUE): List<OutboxEventEntity>

    @Query(
        "SELECT * FROM outbox_events WHERE businessId = :businessId " +
            "AND status IN ('FAILED_PERMANENT', 'DEAD_LETTER') ORDER BY createdEpochMs DESC"
    )
    suspend fun getDeadLetterEvents(businessId: String): List<OutboxEventEntity>

    @Query("SELECT COUNT(*) FROM outbox_events WHERE businessId = :businessId AND correlationId = :correlationId AND status IN ('ACKED', 'QUEUED', 'UPLOADING')")
    suspend fun countActiveOrAckedByCorrelation(businessId: String, correlationId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: OutboxEventEntity)

    @Query("UPDATE outbox_events SET status = :status, retryCount = :retryCount, lastError = :error WHERE id = :id AND businessId = :businessId")
    suspend fun updateStatus(id: String, businessId: String, status: String, retryCount: Int, error: String)

    @Query(
        "UPDATE outbox_events SET status = 'QUEUED', retryCount = 0, lastError = '', nextAttemptEpochMs = 0 " +
            "WHERE id = :id AND businessId = :businessId " +
            "AND status IN ('DEAD_LETTER', 'FAILED_PERMANENT')"
    )
    suspend fun replayForTenant(id: String, businessId: String): Int

    @Query("DELETE FROM outbox_events WHERE businessId = :businessId AND status = 'ACKED' AND createdEpochMs < :cutoffEpochMs")
    suspend fun pruneAckedBefore(businessId: String, cutoffEpochMs: Long): Int
}

@Dao
interface SimulationScenarioDao {
    @Query("SELECT * FROM simulation_scenarios WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeScenarios(businessId: String): Flow<List<SimulationScenarioEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(scenario: SimulationScenarioEntity)

    @Query("DELETE FROM simulation_scenarios WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface OfflineExpenseQueueDao {
    @Query("SELECT * FROM offline_expense_queue WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeExpenses(businessId: String): Flow<List<OfflineExpenseQueueEntity>>

    @Query(
        "SELECT * FROM offline_expense_queue WHERE businessId = :businessId " +
            "AND syncStatus IN ('QUEUED', 'FAILED', 'FAILED_RETRYABLE', 'PENDING') " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getPendingExpenses(businessId: String): List<OfflineExpenseQueueEntity>

    @Query("SELECT * FROM offline_expense_queue WHERE localId = :localId AND businessId = :businessId LIMIT 1")
    suspend fun findForBusiness(localId: String, businessId: String): OfflineExpenseQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineExpenseQueueEntity)

    @Query(
        "UPDATE offline_expense_queue SET syncStatus = 'UPLOADING' " +
            "WHERE localId = :localId AND businessId = :businessId " +
            "AND syncStatus IN ('QUEUED', 'PENDING', 'FAILED', 'FAILED_RETRYABLE')"
    )
    suspend fun markSyncing(localId: String, businessId: String): Int

    @Query(
        "UPDATE offline_expense_queue SET syncStatus = 'FAILED_RETRYABLE', " +
            "lastError = 'Previous expense sync was interrupted; safe retry is available.' " +
            "WHERE businessId = :businessId AND syncStatus = 'UPLOADING'"
    )
    suspend fun recoverInterruptedUploads(businessId: String): Int

    @Query(
        "UPDATE offline_expense_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error " +
            "WHERE localId = :localId AND businessId = :businessId"
    )
    suspend fun updateSyncState(
        localId: String,
        businessId: String,
        status: String,
        retryCount: Int,
        error: String
    ): Int

    @Query("DELETE FROM offline_expense_queue WHERE localId = :localId")
    suspend fun deleteById(localId: String)
}


@Dao
interface CsvDatasetDao {
    @Query("SELECT * FROM bi_csv_datasets WHERE businessId = :businessId LIMIT 1")
    suspend fun getForBusiness(businessId: String): CsvDatasetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(dataset: CsvDatasetEntity)

    @Query("DELETE FROM bi_csv_datasets WHERE businessId = :businessId")
    suspend fun deleteForBusiness(businessId: String): Int
}


@Dao
interface ServiceOrderDao {
    @Query("SELECT * FROM service_orders WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeForBusiness(businessId: String): Flow<List<ServiceOrderEntity>>

    @Query("SELECT * FROM service_orders WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): ServiceOrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(order: ServiceOrderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(orders: List<ServiceOrderEntity>)

    @Query("UPDATE service_orders SET status = :status, statusNote = :note, updatedEpochMs = :updatedEpochMs WHERE id = :id AND businessId = :businessId")
    suspend fun updateStatus(id: String, businessId: String, status: String, note: String, updatedEpochMs: Long): Int

    @Query("DELETE FROM service_orders WHERE id = :id AND businessId = :businessId")
    suspend fun delete(id: String, businessId: String): Int
}

@Dao
interface ProcessedPaymentCallbackDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ProcessedPaymentCallbackEntity): Long

    @Query("SELECT * FROM processed_payment_callbacks WHERE dedupKey = :dedupKey LIMIT 1")
    suspend fun findByDedupKey(dedupKey: String): ProcessedPaymentCallbackEntity?
}

@Dao
interface CatalogImageJobDao {
    @Query("SELECT * FROM catalog_image_jobs WHERE businessId = :businessId ORDER BY updatedEpochMs DESC")
    fun observeJobs(businessId: String): Flow<List<CatalogImageJobEntity>>

    @Query(
        "SELECT * FROM catalog_image_jobs WHERE businessId = :businessId " +
            "AND productId = :productId AND jobType = :jobType LIMIT 1"
    )
    suspend fun findJobForProduct(
        businessId: String,
        productId: String,
        jobType: String = CatalogImageJobTypes.UPLOAD
    ): CatalogImageJobEntity?

    @Query("SELECT * FROM catalog_image_jobs WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): CatalogImageJobEntity?

    @Query(
        "SELECT * FROM catalog_image_jobs WHERE businessId = :businessId " +
            "AND status IN ('QUEUED', 'FAILED_RETRYABLE') AND nextAttemptEpochMs <= :nowEpochMs " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getDueJobs(businessId: String, nowEpochMs: Long): List<CatalogImageJobEntity>

    @Query(
        "SELECT * FROM catalog_image_jobs WHERE businessId = :businessId " +
            "AND status IN ('QUEUED', 'FAILED_RETRYABLE', 'UPLOADING') " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getAllPendingJobs(businessId: String): List<CatalogImageJobEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(job: CatalogImageJobEntity)

    @Query(
        "UPDATE catalog_image_jobs SET status = 'UPLOADING', updatedEpochMs = :nowEpochMs " +
            "WHERE id = :id AND businessId = :businessId " +
            "AND status IN ('QUEUED', 'FAILED_RETRYABLE')"
    )
    suspend fun markUploadingIfDue(id: String, businessId: String, nowEpochMs: Long): Int

    @Query(
        "UPDATE catalog_image_jobs SET status = 'FAILED_RETRYABLE', updatedEpochMs = :nowEpochMs, " +
            "lastErrorMessage = 'Previous catalog image sync was interrupted; safe retry queued.' " +
            "WHERE businessId = :businessId AND status = 'UPLOADING'"
    )
    suspend fun recoverInterruptedJobs(businessId: String, nowEpochMs: Long): Int

    @Query(
        "UPDATE catalog_image_jobs SET status = :status, retryCount = :retryCount, " +
            "nextAttemptEpochMs = :nextAttemptEpochMs, lastErrorCode = :errorCode, " +
            "lastErrorMessage = :errorMessage, updatedEpochMs = :updatedEpochMs " +
            "WHERE id = :id AND businessId = :businessId"
    )
    suspend fun updateJobState(
        id: String,
        businessId: String,
        status: String,
        retryCount: Int,
        nextAttemptEpochMs: Long,
        errorCode: String,
        errorMessage: String,
        updatedEpochMs: Long
    ): Int

    @Query("DELETE FROM catalog_image_jobs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM catalog_image_jobs WHERE businessId = :businessId AND productId = :productId AND jobType = :jobType")
    suspend fun deleteByProductAndType(businessId: String, productId: String, jobType: String)
}

@Dao
interface StockTransferCacheDao {
    @Query("SELECT * FROM cached_stock_transfers WHERE businessId = :businessId ORDER BY requestedEpochMs DESC")
    fun observeTransfers(businessId: String): Flow<List<CachedStockTransferEntity>>

    @Query("SELECT * FROM cached_stock_transfers WHERE businessId = :businessId AND syncStatus IN ('QUEUED', 'FAILED', 'FAILED_RETRYABLE') ORDER BY requestedEpochMs ASC")
    suspend fun getPendingOfflineTransfers(businessId: String): List<CachedStockTransferEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedStockTransferEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: CachedStockTransferEntity)

    @Query("DELETE FROM cached_stock_transfers WHERE businessId = :businessId AND syncStatus = 'SYNCHRONIZED' AND id NOT IN (:remoteIds)")
    suspend fun pruneSyncedMissing(businessId: String, remoteIds: List<String>)

    @Query("DELETE FROM cached_stock_transfers WHERE businessId = :businessId AND syncStatus = 'SYNCHRONIZED'")
    suspend fun clearSyncedForBusiness(businessId: String)

    @Query("DELETE FROM cached_stock_transfers WHERE id = :id AND businessId = :businessId")
    suspend fun deleteById(id: String, businessId: String)
}

@Dao
interface DebtReminderDao {
    @Query("SELECT * FROM debt_reminders WHERE businessId = :businessId ORDER BY scheduledEpochMs ASC")
    fun observeReminders(businessId: String): Flow<List<DebtReminderEntity>>

    @Query("SELECT * FROM debt_reminders WHERE businessId = :businessId AND status IN ('SCHEDULED', 'SNOOZED') ORDER BY scheduledEpochMs ASC")
    suspend fun getActiveReminders(businessId: String): List<DebtReminderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DebtReminderEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DebtReminderEntity)

    @Query("UPDATE debt_reminders SET status = :status, snoozedUntilEpochMs = :snoozedUntil, updatedEpochMs = :nowEpochMs WHERE id = :id AND businessId = :businessId")
    suspend fun updateStatus(id: String, businessId: String, status: String, snoozedUntil: Long, nowEpochMs: Long = System.currentTimeMillis()): Int
}

@Dao
interface PromiseToPayDao {
    @Query("SELECT * FROM promises_to_pay WHERE businessId = :businessId ORDER BY promisedDateIso ASC")
    fun observePromises(businessId: String): Flow<List<PromiseToPayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PromiseToPayEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PromiseToPayEntity)
}

@Dao
interface DebtFollowUpDao {
    @Query("SELECT * FROM debt_follow_ups WHERE businessId = :businessId ORDER BY actionEpochMs DESC LIMIT 300")
    fun observeFollowUps(businessId: String): Flow<List<DebtFollowUpEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DebtFollowUpEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DebtFollowUpEntity)
}

@Dao
interface OfflineDebtPaymentQueueDao {
    @Query("SELECT * FROM offline_debt_payment_queue WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeQueue(businessId: String): Flow<List<OfflineDebtPaymentQueueEntity>>

    @Query(
        "SELECT * FROM offline_debt_payment_queue WHERE businessId = :businessId " +
            "AND syncStatus IN ('QUEUED', 'PENDING', 'FAILED', 'FAILED_RETRYABLE') " +
            "ORDER BY createdEpochMs ASC"
    )
    fun observePending(businessId: String): Flow<List<OfflineDebtPaymentQueueEntity>>

    @Query(
        "SELECT * FROM offline_debt_payment_queue WHERE businessId = :businessId " +
            "AND syncStatus IN ('QUEUED', 'PENDING', 'FAILED', 'FAILED_RETRYABLE') " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getPendingItems(businessId: String): List<OfflineDebtPaymentQueueEntity>

    @Query(
        "SELECT * FROM offline_debt_payment_queue WHERE businessId = :businessId " +
            "AND syncStatus IN ('QUEUED', 'PENDING', 'FAILED', 'FAILED_RETRYABLE') " +
            "ORDER BY createdEpochMs ASC"
    )
    suspend fun getPending(businessId: String): List<OfflineDebtPaymentQueueEntity>

    @Query("SELECT * FROM offline_debt_payment_queue WHERE businessId = :businessId AND idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findByIdempotencyKey(businessId: String, idempotencyKey: String): OfflineDebtPaymentQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: OfflineDebtPaymentQueueEntity)

    @Query("UPDATE offline_debt_payment_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error WHERE localId = :localId AND businessId = :businessId")
    suspend fun updateSyncState(localId: String, businessId: String, status: String, retryCount: Int, error: String)

    @Query("UPDATE offline_debt_payment_queue SET syncStatus = 'SYNCHRONIZED', lastError = '' WHERE localId = :localId")
    suspend fun markSynchronized(localId: String)

    @Query("UPDATE offline_debt_payment_queue SET syncStatus = :status, retryCount = :retryCount, lastError = :error WHERE localId = :localId")
    suspend fun markFailed(localId: String, status: String, retryCount: Int, error: String)
}

@Dao
interface SecurityEventDao {
    @Query("SELECT * FROM security_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 200")
    fun observeEvents(businessId: String): Flow<List<SecurityEventEntity>>

    @Query("SELECT * FROM security_events WHERE businessId = :businessId ORDER BY createdEpochMs ASC, id ASC")
    suspend fun getAllAscending(businessId: String): List<SecurityEventEntity>

    @Query("SELECT entryHash FROM security_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC, id DESC LIMIT 1")
    suspend fun getLatestHash(businessId: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(event: SecurityEventEntity)
}

@Dao
interface AutomationDao {
    @Query("SELECT * FROM automation_rules WHERE businessId = :businessId ORDER BY ruleType ASC")
    fun observeRules(businessId: String): Flow<List<AutomationRuleEntity>>

    @Query("SELECT * FROM automation_rules WHERE businessId = :businessId ORDER BY ruleType ASC")
    suspend fun getRules(businessId: String): List<AutomationRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRules(rules: List<AutomationRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: AutomationRuleEntity)

    @Query("UPDATE automation_rules SET enabled = :enabled, updatedByUid = :actorUid, updatedEpochMs = :updatedEpochMs WHERE id = :ruleId AND businessId = :businessId")
    suspend fun setRuleEnabled(ruleId: String, businessId: String, enabled: Boolean, actorUid: String, updatedEpochMs: Long = System.currentTimeMillis()): Int

    @Query("SELECT * FROM automation_run_history WHERE businessId = :businessId ORDER BY executedEpochMs DESC LIMIT 150")
    fun observeHistory(businessId: String): Flow<List<AutomationRunHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: AutomationRunHistoryEntity)
}

@Dao
interface SmsDao {
    @Query("SELECT * FROM sms_records WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 300")
    fun observeRecords(businessId: String): Flow<List<SmsRecordEntity>>

    @Query("SELECT * FROM sms_records WHERE businessId = :businessId AND reference = :reference LIMIT 1")
    suspend fun findByReference(businessId: String, reference: String): SmsRecordEntity?

    @Query("SELECT * FROM sms_records WHERE localId = :localId LIMIT 1")
    suspend fun findByLocalId(localId: String): SmsRecordEntity?

    @Query(
        "SELECT * FROM sms_records WHERE businessId = :businessId " +
            "AND status IN ('LOCALLY_QUEUED', 'AWAITING_RETRY') " +
            "AND nextAttemptEpochMs <= :nowMs " +
            "AND retryCount < maxRetries " +
            "ORDER BY createdEpochMs ASC LIMIT :limit"
    )
    suspend fun getDueQueuedForBusiness(businessId: String, nowMs: Long, limit: Int = 50): List<SmsRecordEntity>

    @Query(
        "SELECT * FROM sms_records " +
            "WHERE status IN ('LOCALLY_QUEUED', 'AWAITING_RETRY') " +
            "AND nextAttemptEpochMs <= :nowMs " +
            "AND retryCount < maxRetries " +
            "ORDER BY createdEpochMs ASC LIMIT :limit"
    )
    suspend fun getAllDueQueued(nowMs: Long, limit: Int = 50): List<SmsRecordEntity>

    @Query(
        "SELECT * FROM sms_records WHERE businessId = :businessId " +
            "AND status IN ('QUEUED', 'PROCESSING', 'SENT', 'UNKNOWN') " +
            "AND providerMessageId != '' " +
            "ORDER BY updatedEpochMs ASC LIMIT :limit"
    )
    suspend fun getPendingDeliveryRefresh(businessId: String, limit: Int = 25): List<SmsRecordEntity>

    @Query(
        "SELECT MAX(createdEpochMs) FROM sms_records WHERE businessId = :businessId " +
            "AND category = :category AND recipientPhone = :phone AND sourceEntityId = :sourceEntityId"
    )
    suspend fun latestSendEpochForSource(
        businessId: String,
        category: String,
        phone: String,
        sourceEntityId: String
    ): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(record: SmsRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecord(record: SmsRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecords(records: List<SmsRecordEntity>)

    @Query("SELECT * FROM sms_templates WHERE businessId = :businessId ORDER BY isSystemProtected DESC, code ASC")
    fun observeTemplates(businessId: String): Flow<List<SmsTemplateEntity>>

    @Query("SELECT * FROM sms_templates WHERE businessId = :businessId ORDER BY code ASC")
    suspend fun getTemplates(businessId: String): List<SmsTemplateEntity>

    @Query("SELECT * FROM sms_templates WHERE businessId = :businessId AND code = :code LIMIT 1")
    suspend fun getTemplateByCode(businessId: String, code: String): SmsTemplateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplate(template: SmsTemplateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTemplates(templates: List<SmsTemplateEntity>)

    @Query("DELETE FROM sms_templates WHERE id = :id AND businessId = :businessId AND isSystemProtected = 0")
    suspend fun deleteCustomTemplate(id: String, businessId: String): Int

    @Query("SELECT * FROM sms_automation_rules WHERE businessId = :businessId ORDER BY ruleKey ASC")
    fun observeAutomationRules(businessId: String): Flow<List<SmsAutomationRuleEntity>>

    @Query("SELECT * FROM sms_automation_rules WHERE businessId = :businessId ORDER BY ruleKey ASC")
    suspend fun getAutomationRules(businessId: String): List<SmsAutomationRuleEntity>

    @Query("SELECT * FROM sms_automation_rules WHERE businessId = :businessId AND ruleKey = :ruleKey LIMIT 1")
    suspend fun getAutomationRule(businessId: String, ruleKey: String): SmsAutomationRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAutomationRule(rule: SmsAutomationRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAutomationRules(rules: List<SmsAutomationRuleEntity>)

    @Query("SELECT * FROM sms_business_configs WHERE businessId = :businessId LIMIT 1")
    fun observeConfig(businessId: String): Flow<SmsBusinessConfigEntity?>

    @Query("SELECT * FROM sms_business_configs WHERE businessId = :businessId LIMIT 1")
    suspend fun getConfig(businessId: String): SmsBusinessConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: SmsBusinessConfigEntity)
}


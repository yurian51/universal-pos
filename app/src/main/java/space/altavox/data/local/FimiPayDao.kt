package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FimiPayDao {
    @Query("SELECT * FROM fimipay_configs WHERE businessId = :businessId LIMIT 1")
    fun observeConfig(businessId: String): Flow<FimiPayConfigEntity?>

    @Query("SELECT * FROM fimipay_configs WHERE businessId = :businessId LIMIT 1")
    suspend fun getConfig(businessId: String): FimiPayConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: FimiPayConfigEntity)

    @Query("SELECT * FROM fimipay_transactions WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    fun observeTransactions(businessId: String, limit: Int = 200): Flow<List<FimiPayTransactionEntity>>

    @Query("SELECT * FROM fimipay_transactions WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    suspend fun getTransactions(businessId: String, limit: Int = 500): List<FimiPayTransactionEntity>

    @Query("SELECT * FROM fimipay_transactions WHERE id = :txId LIMIT 1")
    suspend fun getTransaction(txId: String): FimiPayTransactionEntity?

    @Query("SELECT * FROM fimipay_transactions WHERE businessId = :businessId AND idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findByIdempotencyKey(businessId: String, idempotencyKey: String): FimiPayTransactionEntity?

    @Query("SELECT * FROM fimipay_transactions WHERE businessId = :businessId AND (internalReference = :reference OR providerReference = :reference) LIMIT 1")
    suspend fun findByReference(businessId: String, reference: String): FimiPayTransactionEntity?

    @Query(
        """
        SELECT * FROM fimipay_transactions
        WHERE businessId = :businessId
          AND status IN ('PENDING_INITIATION', 'INITIATED', 'AWAITING_CUSTOMER_ACTION', 'PROCESSING')
          AND nextRetryEpochMs <= :nowEpochMs
        ORDER BY createdEpochMs ASC
        LIMIT :limit
        """
    )
    suspend fun getPendingForSync(businessId: String, nowEpochMs: Long, limit: Int = 25): List<FimiPayTransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTransaction(tx: FimiPayTransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAttempt(attempt: FimiPayAttemptEntity)

    @Query("SELECT * FROM fimipay_attempts WHERE businessId = :businessId AND transactionId = :txId ORDER BY createdEpochMs DESC")
    suspend fun getAttemptsForTransaction(businessId: String, txId: String): List<FimiPayAttemptEntity>

    @Query("SELECT COUNT(*) FROM fimipay_webhook_events WHERE businessId = :businessId AND providerEventId = :providerEventId")
    suspend fun countWebhookEvent(businessId: String, providerEventId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWebhookEvent(event: FimiPayWebhookEventEntity): Long

    @Query("SELECT * FROM fimipay_refunds WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeRefunds(businessId: String): Flow<List<FimiPayRefundEntity>>

    @Query("SELECT * FROM fimipay_refunds WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    suspend fun getRefunds(businessId: String): List<FimiPayRefundEntity>

    @Query("SELECT * FROM fimipay_refunds WHERE id = :refundId LIMIT 1")
    suspend fun getRefund(refundId: String): FimiPayRefundEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRefund(refund: FimiPayRefundEntity)

    @Query("SELECT * FROM fimipay_settlements WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeSettlements(businessId: String): Flow<List<FimiPaySettlementEntity>>

    @Query("SELECT * FROM fimipay_settlements WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    suspend fun getSettlements(businessId: String): List<FimiPaySettlementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettlement(settlement: FimiPaySettlementEntity)

    @Query("SELECT * FROM fimipay_audit_logs WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    fun observeAuditLogs(businessId: String, limit: Int = 200): Flow<List<FimiPayAuditLogEntity>>

    @Query("SELECT * FROM fimipay_audit_logs WHERE businessId = :businessId ORDER BY createdEpochMs ASC")
    suspend fun getAuditLogsAscending(businessId: String): List<FimiPayAuditLogEntity>

    @Query("SELECT * FROM fimipay_audit_logs WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 1")
    suspend fun getLatestAuditLog(businessId: String): FimiPayAuditLogEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(entry: FimiPayAuditLogEntity)
}

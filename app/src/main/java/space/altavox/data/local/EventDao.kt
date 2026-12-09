package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Room Event DAO powering the transactional outbox & local event bus.
 * Persists PosDomainEvent envelopes locally in SQLite so POS operations remain
 * offline-autonomous and reliably retry/sync toward n8n once connectivity returns.
 */
@Dao
interface EventDao {
    @Query("SELECT * FROM outbox_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit")
    fun observeAllForTenant(businessId: String, limit: Int = 200): Flow<List<OutboxEventEntity>>

    @Query(
        "SELECT * FROM outbox_events WHERE businessId = :businessId " +
            "AND status IN ('QUEUED', 'FAILED_RETRYABLE') ORDER BY createdEpochMs ASC"
    )
    suspend fun getRetryableAndQueued(businessId: String): List<OutboxEventEntity>

    @Query(
        "SELECT * FROM outbox_events WHERE businessId = :businessId " +
            "AND status IN ('QUEUED', 'FAILED_RETRYABLE') AND nextAttemptEpochMs <= :nowEpochMs " +
            "ORDER BY createdEpochMs ASC LIMIT :limit"
    )
    suspend fun getDueForDelivery(businessId: String, nowEpochMs: Long, limit: Int): List<OutboxEventEntity>

    @Query(
        "SELECT * FROM outbox_events WHERE status IN ('QUEUED', 'FAILED_RETRYABLE') " +
            "ORDER BY createdEpochMs ASC LIMIT :batchSize"
    )
    suspend fun getNextSyncBatch(batchSize: Int = 50): List<OutboxEventEntity>

    @Query(
        "SELECT * FROM outbox_events WHERE businessId = :businessId " +
            "AND status IN ('DEAD_LETTER', 'FAILED_PERMANENT') ORDER BY createdEpochMs DESC"
    )
    suspend fun getDeadLetter(businessId: String): List<OutboxEventEntity>

    @Query("SELECT * FROM outbox_events WHERE id = :eventId AND businessId = :businessId LIMIT 1")
    suspend fun findById(eventId: String, businessId: String): OutboxEventEntity?

    @Query("SELECT COUNT(*) FROM outbox_events WHERE businessId = :businessId AND correlationId = :correlationId AND status IN ('ACKED', 'QUEUED', 'UPLOADING')")
    suspend fun countDuplicateCorrelation(businessId: String, correlationId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: OutboxEventEntity)

    @Query("UPDATE outbox_events SET status = 'UPLOADING' WHERE id = :eventId AND businessId = :businessId AND status IN ('QUEUED', 'FAILED_RETRYABLE')")
    suspend fun markUploading(eventId: String, businessId: String): Int

    @Query("UPDATE outbox_events SET status = 'QUEUED', lastError = '' WHERE businessId = :businessId AND status = 'UPLOADING'")
    suspend fun recoverInterruptedUploads(businessId: String): Int

    @Query("UPDATE outbox_events SET status = 'ACKED', lastError = '' WHERE id = :eventId AND businessId = :businessId AND status = 'UPLOADING'")
    suspend fun markAcked(eventId: String, businessId: String): Int

    @Query(
        "UPDATE outbox_events SET status = :status, retryCount = :retryCount, lastError = :lastError, " +
            "nextAttemptEpochMs = :nextAttemptEpochMs WHERE id = :eventId AND businessId = :businessId AND status = 'UPLOADING'"
    )
    suspend fun recordAttemptFailure(
        eventId: String,
        businessId: String,
        status: String,
        retryCount: Int,
        lastError: String,
        nextAttemptEpochMs: Long
    )

    @Query(
        "UPDATE outbox_events SET status = 'QUEUED', retryCount = 0, lastError = '', nextAttemptEpochMs = 0 " +
            "WHERE id = :eventId AND businessId = :businessId " +
            "AND status IN ('DEAD_LETTER', 'FAILED_PERMANENT')"
    )
    suspend fun requeueForReplay(eventId: String, businessId: String): Int

    @Query("DELETE FROM outbox_events WHERE businessId = :businessId AND status = 'ACKED' AND createdEpochMs < :beforeEpochMs")
    suspend fun purgeAckedOlderThan(businessId: String, beforeEpochMs: Long): Int

    @Query("DELETE FROM outbox_events WHERE businessId = :businessId")
    suspend fun deleteAllForBusiness(businessId: String)
}

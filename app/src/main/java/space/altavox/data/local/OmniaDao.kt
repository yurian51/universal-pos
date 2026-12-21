package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OmniaDao {

    // Executions
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExecution(entity: OmniaActionExecutionEntity): Long

    @Query(
        "SELECT * FROM omnia_action_executions " +
            "WHERE businessId = :businessId AND idempotencyKey = :idempotencyKey LIMIT 1"
    )
    suspend fun findExecutionByIdempotencyKey(
        businessId: String,
        idempotencyKey: String
    ): OmniaActionExecutionEntity?

    @Query("SELECT * FROM omnia_action_executions WHERE id = :id LIMIT 1")
    suspend fun findExecutionById(id: String): OmniaActionExecutionEntity?

    @Query(
        "SELECT entryHash FROM omnia_action_executions " +
            "WHERE businessId = :businessId ORDER BY createdEpochMs DESC, rowid DESC LIMIT 1"
    )
    suspend fun latestExecutionHash(businessId: String): String?

    @Query(
        "UPDATE omnia_action_executions SET " +
            "state = :state, afterSnapshotJson = :afterSnapshotJson, resultMessage = :resultMessage, " +
            "errorCode = :errorCode, reversible = :reversible, retryCount = :retryCount, " +
            "nextRetryEpochMs = :nextRetryEpochMs, updatedEpochMs = :updatedEpochMs, " +
            "completedEpochMs = :completedEpochMs " +
            "WHERE id = :id AND businessId = :businessId"
    )
    suspend fun updateExecutionOutcome(
        businessId: String,
        id: String,
        state: String,
        afterSnapshotJson: String,
        resultMessage: String,
        errorCode: String,
        reversible: Boolean,
        retryCount: Int,
        nextRetryEpochMs: Long,
        updatedEpochMs: Long,
        completedEpochMs: Long?
    )

    @Query(
        "SELECT * FROM omnia_action_executions " +
            "WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit"
    )
    fun observeExecutions(businessId: String, limit: Int = 250): Flow<List<OmniaActionExecutionEntity>>

    @Query(
        "SELECT * FROM omnia_action_executions " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId " +
            "ORDER BY createdEpochMs DESC LIMIT :limit"
    )
    fun observeExecutionsForRecord(
        businessId: String,
        entityType: String,
        entityId: String,
        limit: Int = 100
    ): Flow<List<OmniaActionExecutionEntity>>

    @Query(
        "SELECT * FROM omnia_action_executions " +
            "WHERE businessId = :businessId ORDER BY createdEpochMs ASC, rowid ASC"
    )
    suspend fun getAllExecutionsAscending(businessId: String): List<OmniaActionExecutionEntity>

    // Record versions
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(entity: OmniaRecordVersionEntity)

    @Query(
        "SELECT COALESCE(MAX(versionNumber), 0) FROM omnia_record_versions " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId"
    )
    suspend fun latestVersionNumber(businessId: String, entityType: String, entityId: String): Int

    @Query(
        "SELECT * FROM omnia_record_versions " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId " +
            "ORDER BY versionNumber DESC"
    )
    fun observeVersionsForRecord(
        businessId: String,
        entityType: String,
        entityId: String
    ): Flow<List<OmniaRecordVersionEntity>>

    @Query(
        "SELECT * FROM omnia_record_versions " +
            "WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit"
    )
    fun observeRecentVersions(businessId: String, limit: Int = 100): Flow<List<OmniaRecordVersionEntity>>

    // Approval requests
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApproval(entity: OmniaApprovalRequestEntity)

    @Query("SELECT * FROM omnia_approval_requests WHERE id = :id LIMIT 1")
    suspend fun findApprovalById(id: String): OmniaApprovalRequestEntity?

    @Query(
        "UPDATE omnia_approval_requests SET " +
            "status = :status, reviewerUid = :reviewerUid, reviewerName = :reviewerName, " +
            "reviewComment = :reviewComment, resolvedEpochMs = :resolvedEpochMs " +
            "WHERE id = :id AND businessId = :businessId"
    )
    suspend fun resolveApproval(
        businessId: String,
        id: String,
        status: String,
        reviewerUid: String,
        reviewerName: String,
        reviewComment: String,
        resolvedEpochMs: Long
    )

    @Query(
        "SELECT * FROM omnia_approval_requests " +
            "WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit"
    )
    fun observeApprovals(businessId: String, limit: Int = 200): Flow<List<OmniaApprovalRequestEntity>>

    // Policies
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPolicy(entity: OmniaActionPolicyEntity)

    @Query("DELETE FROM omnia_action_policies WHERE businessId = :businessId AND actionId = :actionId")
    suspend fun deletePolicy(businessId: String, actionId: String)

    @Query("DELETE FROM omnia_action_policies WHERE businessId = :businessId")
    suspend fun clearPolicies(businessId: String)

    @Query("SELECT * FROM omnia_action_policies WHERE businessId = :businessId")
    fun observePolicies(businessId: String): Flow<List<OmniaActionPolicyEntity>>

    // Annotations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnnotation(entity: OmniaRecordAnnotationEntity)

    @Query(
        "SELECT * FROM omnia_record_annotations " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId LIMIT 1"
    )
    suspend fun getAnnotation(
        businessId: String,
        entityType: String,
        entityId: String
    ): OmniaRecordAnnotationEntity?

    @Query(
        "SELECT * FROM omnia_record_annotations " +
            "WHERE businessId = :businessId ORDER BY updatedEpochMs DESC"
    )
    fun observeAnnotations(businessId: String): Flow<List<OmniaRecordAnnotationEntity>>
}

package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "omnia_action_executions",
    indices = [
        Index(value = ["businessId", "idempotencyKey"], unique = true),
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "entityType", "entityId"]),
        Index(value = ["businessId", "state"])
    ]
)
data class OmniaActionExecutionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val actionId: String,
    val entityType: String,
    val entityId: String,
    val entityTitle: String,
    val state: String,
    val riskLevel: String,
    val idempotencyKey: String,
    val correlationId: String,
    val actorUid: String,
    val actorName: String,
    val actorRole: String,
    val reason: String,
    val payloadJson: String,
    val beforeSnapshotJson: String,
    val afterSnapshotJson: String,
    val resultMessage: String,
    val errorCode: String,
    val reversible: Boolean,
    val retryCount: Int,
    val maxRetries: Int,
    val nextRetryEpochMs: Long,
    val prevHash: String,
    val entryHash: String,
    val createdEpochMs: Long,
    val updatedEpochMs: Long,
    val completedEpochMs: Long?
)

@Entity(
    tableName = "omnia_record_versions",
    indices = [
        Index(value = ["businessId", "entityType", "entityId", "versionNumber"], unique = true),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class OmniaRecordVersionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val versionNumber: Int,
    val snapshotJson: String,
    val diffSummary: String,
    val changedByUid: String,
    val changedByName: String,
    val reason: String,
    val executionId: String,
    val createdEpochMs: Long
)

@Entity(
    tableName = "omnia_approval_requests",
    indices = [
        Index(value = ["businessId", "status", "createdEpochMs"]),
        Index(value = ["businessId", "entityType", "entityId"])
    ]
)
data class OmniaApprovalRequestEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val executionId: String,
    val actionId: String,
    val actionLabel: String,
    val entityType: String,
    val entityId: String,
    val entityTitle: String,
    val riskLevel: String,
    val amountMinor: Long,
    val requesterUid: String,
    val requesterName: String,
    val requestReason: String,
    val payloadJson: String,
    val status: String,
    val reviewerUid: String,
    val reviewerName: String,
    val reviewComment: String,
    val expiresEpochMs: Long,
    val createdEpochMs: Long,
    val resolvedEpochMs: Long?
)

@Entity(
    tableName = "omnia_action_policies",
    primaryKeys = ["businessId", "actionId"]
)
data class OmniaActionPolicyEntity(
    val businessId: String,
    val actionId: String,
    val enabled: Boolean,
    val requireConfirmationOverride: String,
    val requireApproval: Boolean,
    val approvalThresholdMinor: Long,
    val maxBulkItems: Int,
    val allowSelfApproval: Boolean,
    val retentionDays: Int,
    val version: Int,
    val updatedByUid: String,
    val updatedEpochMs: Long
)

@Entity(
    tableName = "omnia_record_annotations",
    primaryKeys = ["businessId", "entityType", "entityId"],
    indices = [
        Index(value = ["businessId", "updatedEpochMs"])
    ]
)
data class OmniaRecordAnnotationEntity(
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val entityTitle: String,
    val isPinned: Boolean,
    val isFavorite: Boolean,
    val isWatched: Boolean,
    val isLocked: Boolean,
    val lockedByUid: String,
    val lockedByName: String,
    val isFlagged: Boolean,
    val flagReason: String,
    val tagsJson: String,
    val notesJson: String,
    val updatedEpochMs: Long
)

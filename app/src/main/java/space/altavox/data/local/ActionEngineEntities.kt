package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "record_versions",
    indices = [
        Index(value = ["businessId", "entityType", "entityId", "versionNumber"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class RecordVersionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val entityTitle: String,
    val versionNumber: Int,
    val snapshotJson: String,
    val changedFieldsJson: String = "[]",
    val changeSummary: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val reason: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "record_notes",
    indices = [
        Index(value = ["businessId", "entityType", "entityId", "createdEpochMs"])
    ]
)
data class RecordNoteEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val noteType: String = "INTERNAL_NOTE", // COMMENT, INTERNAL_NOTE, APPROVAL_NOTE, DISPUTE_NOTE
    val body: String,
    val authorUid: String = "",
    val authorName: String = "",
    val isPinned: Boolean = false,
    val isDeleted: Boolean = false,
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "record_locks",
    indices = [
        Index(value = ["businessId", "entityType", "isLocked"])
    ]
)
data class RecordLockEntity(
    @PrimaryKey val recordKey: String,
    val businessId: String,
    val entityType: String,
    val entityId: String,
    val isLocked: Boolean = false,
    val lockReason: String = "",
    val lockedByUid: String = "",
    val lockedByName: String = "",
    val lockedEpochMs: Long = 0L,
    val unlockedByUid: String = "",
    val unlockedEpochMs: Long = 0L
) {
    companion object {
        fun keyFor(businessId: String, entityType: String, entityId: String): String =
            "${businessId.trim()}|${entityType.trim().uppercase()}|${entityId.trim()}"
    }
}

@Entity(
    tableName = "record_activity_logs",
    indices = [
        Index(value = ["businessId", "entityType", "entityId", "createdEpochMs"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class RecordActivityLogEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val entityType: String,
    val entityId: String,
    val action: String,
    val actorUid: String = "",
    val actorName: String = "",
    val summary: String,
    val beforeSummary: String = "",
    val afterSummary: String = "",
    val reason: String = "",
    val prevHash: String,
    val entryHash: String,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "custom_action_definitions",
    indices = [
        Index(value = ["businessId", "entityType", "enabled"])
    ]
)
data class CustomActionDefinitionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val entityType: String, // PRODUCT, SERVICE, ALL
    val labelEn: String,
    val labelSw: String = "",
    val operationType: String, // Closed SafeCustomOperation enum name
    val requiredPermission: String, // PosPermission enum name
    val requiresReason: Boolean = false,
    val defaultNoteTemplate: String = "",
    val enabled: Boolean = true,
    val createdByUid: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

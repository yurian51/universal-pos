package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bulk_operation_templates",
    indices = [Index(value = ["businessId", "targetEntity"])]
)
data class BulkOperationTemplateEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val targetEntity: String,
    val operationType: String,
    val defaultValue: String,
    val filterField: String = "",
    val filterOperator: String = "ALL",
    val filterValue: String = "",
    val createdByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "import_checkpoints",
    indices = [Index(value = ["businessId", "jobId"], unique = true)]
)
data class ImportCheckpointEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val jobId: String,
    val sourceFormat: String = "CSV",
    val totalChunks: Int = 1,
    val completedChunks: Int = 0,
    val reconciliationJson: String = "{}",
    val rollbackJournalJson: String = "{}",
    val profileJson: String = "{}",
    val checkpointStatus: String = "VALIDATED", // VALIDATED, QUARANTINED, ROLLED_BACK
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "command_custom_actions",
    indices = [Index(value = ["businessId", "slash"], unique = true)]
)
data class CommandCustomActionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val slash: String,
    val title: String,
    val description: String = "",
    val targetRoute: String,
    val v4TabIndex: Int? = null,
    val isFavorite: Boolean = false,
    val usageCount: Int = 0,
    val lastUsedEpochMs: Long = 0L
)

@Entity(
    tableName = "pdpc_data_requests",
    indices = [
        Index(value = ["businessId", "status"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class PdpcDataRequestEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val requestType: String, // ACCESS, CORRECTION, DELETION_REQUEST, CONSENT_UPDATE, BREACH_REGISTER, CROSS_BORDER_TRANSFER
    val subjectName: String,
    val summary: String,
    val legalRetentionHold: Boolean = false,
    val status: String = "OPEN", // OPEN, UNDER_REVIEW, APPROVED, CLOSED
    val resolutionNote: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "plugin_audit_events",
    indices = [Index(value = ["businessId", "createdEpochMs"])]
)
data class PluginAuditEventEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val pluginId: String,
    val action: String, // INSTALLED, ENABLED, DISABLED, UNINSTALLED, MANIFEST_REJECTED
    val detail: String,
    val actorUid: String = "",
    val actorName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EnterpriseV4P1Dao {

    // ── Bulk Operation Batches & Templates ───────────────────────────────
    @Query("SELECT * FROM bulk_operation_batches WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 100")
    fun observeBulkBatches(businessId: String): Flow<List<BulkOperationBatchEntity>>

    @Query("SELECT * FROM bulk_operation_batches WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getBulkBatch(id: String, businessId: String): BulkOperationBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBulkBatch(batch: BulkOperationBatchEntity)

    @Query("SELECT * FROM bulk_operation_templates WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 50")
    fun observeBulkTemplates(businessId: String): Flow<List<BulkOperationTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBulkTemplate(template: BulkOperationTemplateEntity)

    @Query("DELETE FROM bulk_operation_templates WHERE id = :id AND businessId = :businessId")
    suspend fun deleteBulkTemplate(id: String, businessId: String)

    // ── Import & Migration Jobs + Checkpoints ────────────────────────────
    @Query("SELECT * FROM import_migration_jobs WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 100")
    fun observeImportJobs(businessId: String): Flow<List<ImportMigrationJobEntity>>

    @Query("SELECT * FROM import_migration_jobs WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getImportJob(id: String, businessId: String): ImportMigrationJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportJob(job: ImportMigrationJobEntity)

    @Query("SELECT * FROM import_checkpoints WHERE businessId = :businessId ORDER BY updatedEpochMs DESC LIMIT 100")
    fun observeImportCheckpoints(businessId: String): Flow<List<ImportCheckpointEntity>>

    @Query("SELECT * FROM import_checkpoints WHERE businessId = :businessId AND jobId = :jobId LIMIT 1")
    suspend fun getImportCheckpointByJob(businessId: String, jobId: String): ImportCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportCheckpoint(checkpoint: ImportCheckpointEntity)

    // ── Command Center 2.0 Custom Actions ────────────────────────────────
    @Query("SELECT * FROM command_custom_actions WHERE businessId = :businessId ORDER BY isFavorite DESC, usageCount DESC, slash ASC")
    fun observeCustomCommands(businessId: String): Flow<List<CommandCustomActionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomCommand(action: CommandCustomActionEntity)

    @Query("DELETE FROM command_custom_actions WHERE id = :id AND businessId = :businessId")
    suspend fun deleteCustomCommand(id: String, businessId: String)

    // ── Declarative Marketplace / Plugins + Audit Log ────────────────────
    @Query("SELECT * FROM installed_plugins WHERE businessId = :businessId ORDER BY name ASC")
    fun observePlugins(businessId: String): Flow<List<InstalledPluginEntity>>

    @Query("SELECT * FROM installed_plugins WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getPlugin(id: String, businessId: String): InstalledPluginEntity?

    @Query("SELECT * FROM installed_plugins WHERE businessId = :businessId AND pluginId = :pluginId LIMIT 1")
    suspend fun getPluginByKey(businessId: String, pluginId: String): InstalledPluginEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlugin(plugin: InstalledPluginEntity)

    @Query("DELETE FROM installed_plugins WHERE id = :id AND businessId = :businessId")
    suspend fun deletePlugin(id: String, businessId: String)

    @Query("SELECT * FROM plugin_audit_events WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 100")
    fun observePluginAuditEvents(businessId: String): Flow<List<PluginAuditEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPluginAuditEvent(event: PluginAuditEventEntity)

    // ── Regulatory Compliance Center + PDPC Register ─────────────────────
    @Query("SELECT * FROM compliance_records WHERE businessId = :businessId ORDER BY framework ASC, controlCode ASC")
    fun observeComplianceRecords(businessId: String): Flow<List<ComplianceRecordEntity>>

    @Query("SELECT * FROM compliance_records WHERE businessId = :businessId AND controlCode = :controlCode LIMIT 1")
    suspend fun getComplianceByCode(businessId: String, controlCode: String): ComplianceRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertComplianceRecord(record: ComplianceRecordEntity)

    @Query("SELECT * FROM pdpc_data_requests WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 100")
    fun observePdpcRequests(businessId: String): Flow<List<PdpcDataRequestEntity>>

    @Query("SELECT * FROM pdpc_data_requests WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getPdpcRequest(id: String, businessId: String): PdpcDataRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPdpcRequest(request: PdpcDataRequestEntity)
}

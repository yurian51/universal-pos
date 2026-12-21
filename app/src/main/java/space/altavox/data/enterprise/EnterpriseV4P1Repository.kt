package space.altavox.data.enterprise

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.local.BulkOperationBatchEntity
import space.altavox.data.local.BulkOperationTemplateEntity
import space.altavox.data.local.CommandCustomActionEntity
import space.altavox.data.local.ComplianceRecordEntity
import space.altavox.data.local.EnterpriseV4P1Dao
import space.altavox.data.local.ImportCheckpointEntity
import space.altavox.data.local.ImportMigrationJobEntity
import space.altavox.data.local.InstalledPluginEntity
import space.altavox.data.local.PdpcDataRequestEntity
import space.altavox.data.local.PluginAuditEventEntity
import space.altavox.domain.enterprise.v4.BulkConditionFilter
import space.altavox.domain.enterprise.v4.BulkOperationsStudioEngine
import space.altavox.domain.enterprise.v4.BulkPreviewResult
import space.altavox.domain.enterprise.v4.ComplianceCenterEngine
import space.altavox.domain.enterprise.v4.DataImportStudioEngine
import space.altavox.domain.enterprise.v4.ImportPreflightResult
import space.altavox.domain.enterprise.v4.PluginSdkEngine
import java.util.UUID

/**
 * Tenant-scoped repository for Enterprise Expansion 2.0 (V4 P1/P2) durable persistence.
 */
class EnterpriseV4P1Repository(private val dao: EnterpriseV4P1Dao) {

    // ── Bulk Operations Audit Batches, Rollback & Templates ──────────────
    fun observeBulkBatches(businessId: String): Flow<List<BulkOperationBatchEntity>> =
        dao.observeBulkBatches(businessId)

    fun observeBulkTemplates(businessId: String): Flow<List<BulkOperationTemplateEntity>> =
        dao.observeBulkTemplates(businessId)

    suspend fun recordBulkBatch(
        businessId: String,
        branchId: String,
        preview: BulkPreviewResult,
        parameterSummary: String,
        actorUid: String,
        actorName: String,
        status: String = "PREVIEWED_AND_LOGGED"
    ): Result<BulkOperationBatchEntity> {
        if (businessId.isBlank()) return Result.failure(IllegalArgumentException("Active business is required."))
        val entity = BulkOperationBatchEntity(
            id = "bulk_${UUID.randomUUID()}",
            businessId = businessId,
            branchId = branchId,
            targetEntity = preview.operationType.targetEntity,
            operationType = preview.operationType.name,
            parameterSummary = parameterSummary.trim(),
            affectedCount = preview.affectedCount,
            status = status,
            diffSnapshotJson = BulkOperationsStudioEngine.encodeDiffJson(preview.rows),
            rollbackSnapshotJson = BulkOperationsStudioEngine.encodeRollbackJson(preview.rows),
            executedByUid = actorUid,
            executedByName = actorName
        )
        dao.upsertBulkBatch(entity)
        return Result.success(entity)
    }

    suspend fun markBulkBatchRolledBack(businessId: String, batchId: String): Result<BulkOperationBatchEntity> {
        val current = dao.getBulkBatch(batchId, businessId)
            ?: return Result.failure(IllegalStateException("Batch not found."))
        val updated = current.copy(status = "ROLLED_BACK")
        dao.upsertBulkBatch(updated)
        return Result.success(updated)
    }

    suspend fun saveBulkTemplate(
        businessId: String,
        name: String,
        targetEntity: String,
        operationType: String,
        defaultValue: String,
        filter: BulkConditionFilter,
        actorName: String
    ): Result<BulkOperationTemplateEntity> {
        if (name.trim().length < 2) return Result.failure(IllegalArgumentException("Template name is required."))
        val entity = BulkOperationTemplateEntity(
            id = "btpl_${UUID.randomUUID()}",
            businessId = businessId,
            name = name.trim(),
            targetEntity = targetEntity,
            operationType = operationType,
            defaultValue = defaultValue.trim(),
            filterField = filter.field.trim(),
            filterOperator = filter.operator.name,
            filterValue = filter.value.trim(),
            createdByName = actorName
        )
        dao.upsertBulkTemplate(entity)
        return Result.success(entity)
    }

    // ── Data Import & Migration Jobs + Checkpoints / Rollback ────────────
    fun observeImportJobs(businessId: String): Flow<List<ImportMigrationJobEntity>> =
        dao.observeImportJobs(businessId)

    fun observeImportCheckpoints(businessId: String): Flow<List<ImportCheckpointEntity>> =
        dao.observeImportCheckpoints(businessId)

    suspend fun recordImportJob(
        businessId: String,
        sourceFileName: String,
        preflight: ImportPreflightResult,
        duplicateStrategy: String,
        status: String,
        actorUid: String,
        actorName: String
    ): Result<ImportMigrationJobEntity> {
        val jobId = "imp_${UUID.randomUUID()}"
        val job = ImportMigrationJobEntity(
            id = jobId,
            businessId = businessId,
            entityType = preflight.entityType.name,
            sourceFileName = sourceFileName.trim().ifBlank { "import.${preflight.sourceFormat.name.lowercase()}" },
            contentSha256 = preflight.contentSha256,
            duplicateStrategy = duplicateStrategy,
            totalRows = preflight.totalRows,
            acceptedRows = preflight.acceptedCount,
            rejectedRows = preflight.rejectedCount,
            mappingJson = JSONObject(preflight.columnMap).toString(),
            rejectionSampleJson = DataImportStudioEngine.encodeRejectionsJson(preflight.rejections),
            status = status,
            performedByUid = actorUid,
            performedByName = actorName
        )
        dao.upsertImportJob(job)
        val totalChunks = preflight.reconciliation?.chunkCount ?: 1
        val profileJson = preflight.profile?.let {
            JSONObject()
                .put("format", it.format.name)
                .put("missingCells", it.missingValueCells)
                .put("duplicates", it.duplicateKeyCount)
                .put("columns", it.columnCount)
                .toString()
        } ?: "{}"
        dao.upsertImportCheckpoint(
            ImportCheckpointEntity(
                id = "ckpt_${UUID.randomUUID()}",
                businessId = businessId,
                jobId = jobId,
                sourceFormat = preflight.sourceFormat.name,
                totalChunks = totalChunks,
                completedChunks = totalChunks,
                reconciliationJson = DataImportStudioEngine.encodeReconciliationJson(preflight.reconciliation),
                rollbackJournalJson = DataImportStudioEngine.encodeRollbackJournalJson(preflight),
                profileJson = profileJson,
                checkpointStatus = status
            )
        )
        return Result.success(job)
    }

    suspend fun rollbackImportJob(businessId: String, jobId: String): Result<ImportMigrationJobEntity> {
        val job = dao.getImportJob(jobId, businessId)
            ?: return Result.failure(IllegalStateException("Migration job not found."))
        val updated = job.copy(status = "ROLLED_BACK")
        dao.upsertImportJob(updated)
        dao.getImportCheckpointByJob(businessId, jobId)?.let { ckpt ->
            dao.upsertImportCheckpoint(ckpt.copy(checkpointStatus = "ROLLED_BACK", updatedEpochMs = System.currentTimeMillis()))
        }
        return Result.success(updated)
    }

    // ── Command Center 2.0 Custom Shortcuts & Favorites ──────────────────
    fun observeCustomCommands(businessId: String): Flow<List<CommandCustomActionEntity>> =
        dao.observeCustomCommands(businessId)

    suspend fun saveCustomCommand(
        businessId: String,
        slash: String,
        title: String,
        description: String,
        targetRoute: String,
        v4TabIndex: Int?
    ): Result<CommandCustomActionEntity> {
        val cleanSlash = slash.trim().lowercase().let { if (it.startsWith("/")) it else "/$it" }
        if (!Regex("^/[a-z0-9_-]{2,24}$").matches(cleanSlash)) {
            return Result.failure(IllegalArgumentException("Shortcut must match /name (2-24 lowercase chars)."))
        }
        if (title.trim().length < 2) return Result.failure(IllegalArgumentException("Command title is required."))
        val entity = CommandCustomActionEntity(
            id = "cmd_${businessId}_$cleanSlash",
            businessId = businessId,
            slash = cleanSlash,
            title = title.trim(),
            description = description.trim(),
            targetRoute = targetRoute.trim().uppercase(),
            v4TabIndex = v4TabIndex
        )
        dao.upsertCustomCommand(entity)
        return Result.success(entity)
    }

    suspend fun deleteCustomCommand(businessId: String, id: String) {
        dao.deleteCustomCommand(id, businessId)
    }

    // ── Declarative Marketplace / Plugin SDK + Audit Log ─────────────────
    fun observePlugins(businessId: String): Flow<List<InstalledPluginEntity>> =
        dao.observePlugins(businessId)

    fun observePluginAuditEvents(businessId: String): Flow<List<PluginAuditEventEntity>> =
        dao.observePluginAuditEvents(businessId)

    suspend fun installPluginManifest(
        businessId: String,
        rawManifestJson: String,
        actorUid: String,
        actorName: String
    ): Result<InstalledPluginEntity> {
        val spec = PluginSdkEngine.validateManifestJson(rawManifestJson)
            .getOrElse { err ->
                dao.insertPluginAuditEvent(
                    PluginAuditEventEntity(
                        id = "paud_${UUID.randomUUID()}",
                        businessId = businessId,
                        pluginId = "rejected",
                        action = "MANIFEST_REJECTED",
                        detail = err.message ?: "Manifest validation failed",
                        actorUid = actorUid,
                        actorName = actorName
                    )
                )
                return Result.failure(err)
            }
        val existing = dao.getPluginByKey(businessId, spec.pluginId)
        val entity = InstalledPluginEntity(
            id = existing?.id ?: "plg_${UUID.randomUUID()}",
            businessId = businessId,
            pluginId = spec.pluginId,
            name = spec.name,
            version = spec.version,
            author = spec.author,
            category = spec.category,
            scopesJson = JSONArray(spec.scopes).toString(),
            hooksJson = JSONArray(spec.hooks).toString(),
            webhookUrl = spec.webhookUrl,
            enabled = existing?.enabled ?: false,
            trustStatus = "MANIFEST_VALIDATED",
            manifestJson = rawManifestJson.trim(),
            lastCheckNote = "SHA-256 ${spec.manifestSha256.take(12)} • Zero DCL verified" +
                if (spec.webhookUrl.isBlank()) " (local descriptor)." else " (HTTPS host validated).",
            installedByUid = actorUid,
            installedByName = actorName,
            updatedEpochMs = System.currentTimeMillis()
        )
        dao.upsertPlugin(entity)
        dao.insertPluginAuditEvent(
            PluginAuditEventEntity(
                id = "paud_${UUID.randomUUID()}",
                businessId = businessId,
                pluginId = spec.pluginId,
                action = "INSTALLED",
                detail = "${spec.name} v${spec.version} (scopes: ${spec.scopes.joinToString()})",
                actorUid = actorUid,
                actorName = actorName
            )
        )
        return Result.success(entity)
    }

    suspend fun togglePlugin(
        businessId: String,
        id: String,
        enabled: Boolean,
        actorUid: String = "",
        actorName: String = ""
    ): Result<InstalledPluginEntity> {
        val current = dao.getPlugin(id, businessId)
            ?: return Result.failure(IllegalStateException("Plugin not found."))
        val updated = current.copy(
            enabled = enabled,
            trustStatus = if (enabled) "SANDBOX_CHECKED" else "DISABLED",
            updatedEpochMs = System.currentTimeMillis()
        )
        dao.upsertPlugin(updated)
        dao.insertPluginAuditEvent(
            PluginAuditEventEntity(
                id = "paud_${UUID.randomUUID()}",
                businessId = businessId,
                pluginId = current.pluginId,
                action = if (enabled) "ENABLED" else "DISABLED",
                detail = "Status switched to ${updated.trustStatus}",
                actorUid = actorUid,
                actorName = actorName
            )
        )
        return Result.success(updated)
    }

    suspend fun uninstallPlugin(businessId: String, id: String, actorUid: String = "", actorName: String = "") {
        val existing = dao.getPlugin(id, businessId)
        dao.deletePlugin(id, businessId)
        if (existing != null) {
            dao.insertPluginAuditEvent(
                PluginAuditEventEntity(
                    id = "paud_${UUID.randomUUID()}",
                    businessId = businessId,
                    pluginId = existing.pluginId,
                    action = "UNINSTALLED",
                    detail = "${existing.name} v${existing.version} removed",
                    actorUid = actorUid,
                    actorName = actorName
                )
            )
        }
    }

    // ── Regulatory Compliance Center + Tanzania PDPC Register ────────────
    fun observeCompliance(businessId: String): Flow<List<ComplianceRecordEntity>> =
        dao.observeComplianceRecords(businessId)

    fun observePdpcRequests(businessId: String): Flow<List<PdpcDataRequestEntity>> =
        dao.observePdpcRequests(businessId)

    suspend fun ensureDefaultControlsSeeded(businessId: String) {
        if (businessId.isBlank()) return
        ComplianceCenterEngine.defaultControls.forEach { tpl ->
            if (dao.getComplianceByCode(businessId, tpl.controlCode) == null) {
                dao.upsertComplianceRecord(
                    ComplianceRecordEntity(
                        id = "cmp_${businessId}_${tpl.controlCode}",
                        businessId = businessId,
                        framework = tpl.framework,
                        controlCode = tpl.controlCode,
                        title = tpl.titleEn,
                        status = "NEEDS_EVIDENCE"
                    )
                )
            }
        }
    }

    suspend fun updateComplianceControl(
        businessId: String,
        controlCode: String,
        status: String,
        evidenceRef: String,
        expiryDateIso: String,
        ownerName: String,
        notes: String,
        actorUid: String,
        actorName: String
    ): Result<ComplianceRecordEntity> {
        val current = dao.getComplianceByCode(businessId, controlCode)
            ?: return Result.failure(IllegalStateException("Control $controlCode not found."))
        val cleanStatus = status.uppercase()
        if (cleanStatus == "COMPLIANT" && evidenceRef.trim().length < 3) {
            return Result.failure(IllegalArgumentException("Evidence reference (min 3 chars) is required to mark COMPLIANT."))
        }
        val updated = current.copy(
            status = cleanStatus,
            evidenceRef = evidenceRef.trim(),
            expiryDateIso = expiryDateIso.trim(),
            ownerName = ownerName.trim().ifBlank { current.ownerName },
            notes = notes.trim(),
            reviewedByUid = actorUid,
            reviewedByName = actorName,
            updatedEpochMs = System.currentTimeMillis()
        )
        dao.upsertComplianceRecord(updated)
        return Result.success(updated)
    }

    suspend fun createPdpcRequest(
        businessId: String,
        requestType: String,
        subjectName: String,
        summary: String,
        legalRetentionHold: Boolean,
        actorUid: String,
        actorName: String
    ): Result<PdpcDataRequestEntity> {
        ComplianceCenterEngine.validatePdpcRequest(requestType, subjectName, summary)
            .getOrElse { return Result.failure(it) }
        val entity = PdpcDataRequestEntity(
            id = "pdpc_${UUID.randomUUID()}",
            businessId = businessId,
            requestType = requestType.trim().uppercase(),
            subjectName = subjectName.trim(),
            summary = summary.trim(),
            legalRetentionHold = legalRetentionHold,
            status = "OPEN",
            createdByUid = actorUid,
            createdByName = actorName
        )
        dao.upsertPdpcRequest(entity)
        return Result.success(entity)
    }

    suspend fun updatePdpcRequestStatus(
        businessId: String,
        id: String,
        status: String,
        resolutionNote: String
    ): Result<PdpcDataRequestEntity> {
        val existing = dao.getPdpcRequest(id, businessId)
            ?: return Result.failure(IllegalStateException("PDPC record not found."))
        val updated = existing.copy(
            status = status.uppercase(),
            resolutionNote = resolutionNote.trim(),
            updatedEpochMs = System.currentTimeMillis()
        )
        dao.upsertPdpcRequest(updated)
        return Result.success(updated)
    }
}

package space.altavox.data.omnia

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.local.OmniaActionExecutionEntity
import space.altavox.data.local.OmniaActionPolicyEntity
import space.altavox.data.local.OmniaApprovalRequestEntity
import space.altavox.data.local.OmniaDao
import space.altavox.data.local.OmniaRecordAnnotationEntity
import space.altavox.data.local.OmniaRecordVersionEntity
import space.altavox.domain.omnia.OmniaActionContext
import space.altavox.domain.omnia.OmniaActionPolicyConfig
import space.altavox.domain.omnia.OmniaActionPolicyEvaluator
import space.altavox.domain.omnia.OmniaActionState
import space.altavox.domain.omnia.OmniaConfirmationPolicy
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaRecordAnnotation
import space.altavox.domain.omnia.OmniaRecordNote
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.domain.omnia.OmniaRiskLevel
import space.altavox.domain.omnia.OmniaVersionDiffEngine
import space.altavox.domain.security.AuditHashChain
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.domain.security.HashChainedAuditEntry
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local-first persistence, hash-chained audit journaling, approval management,
 * annotations, policies, and safe FileProvider export helpers for Omnia.
 *
 * Note: The SHA-256 chain provides local tamper-evidence on this device; it is not
 * a remote tamper-proof WORM store without server-side replication.
 */
@Singleton
class OmniaRepository @Inject constructor(
    private val dao: OmniaDao,
    @ApplicationContext private val appContext: Context
) {
    private val chainMutex = Mutex()

    fun observeExecutions(businessId: String, limit: Int = 250): Flow<List<OmniaActionExecutionEntity>> =
        dao.observeExecutions(businessId, limit)

    fun observeExecutionsForRecord(
        businessId: String,
        entityType: OmniaEntityType,
        entityId: String
    ): Flow<List<OmniaActionExecutionEntity>> =
        dao.observeExecutionsForRecord(businessId, entityType.name, entityId)

    fun observeVersionsForRecord(
        businessId: String,
        entityType: OmniaEntityType,
        entityId: String
    ): Flow<List<OmniaRecordVersionEntity>> =
        dao.observeVersionsForRecord(businessId, entityType.name, entityId)

    fun observeRecentVersions(businessId: String, limit: Int = 100): Flow<List<OmniaRecordVersionEntity>> =
        dao.observeRecentVersions(businessId, limit)

    fun observeApprovals(businessId: String, limit: Int = 200): Flow<List<OmniaApprovalRequestEntity>> =
        dao.observeApprovals(businessId, limit)

    fun observePolicies(businessId: String): Flow<Map<String, OmniaActionPolicyConfig>> =
        dao.observePolicies(businessId).map { list ->
            list.associate { it.actionId to it.toDomain() }
        }

    fun observeAnnotations(businessId: String): Flow<List<OmniaRecordAnnotationEntity>> =
        dao.observeAnnotations(businessId)

    fun observeAnnotationsMap(businessId: String): Flow<Map<String, OmniaRecordAnnotation>> =
        dao.observeAnnotations(businessId).map { list ->
            list.mapNotNull { it.toDomainOrNull() }
                .associateBy { "${it.entityType.name}:${it.entityId}" }
        }

    /**
     * Records a new execution row linked into the per-business SHA-256 hash chain.
     * If [idempotencyKey] already exists for the business, returns the existing row with `created = false`.
     */
    suspend fun beginExecution(
        context: OmniaActionContext,
        actionId: String,
        record: OmniaRecordRef,
        riskLevel: OmniaRiskLevel,
        idempotencyKey: String,
        initialState: OmniaActionState = OmniaActionState.EXECUTING,
        reason: String = "",
        payloadJson: String = "{}",
        beforeSnapshotJson: String = "{}",
        correlationId: String = UUID.randomUUID().toString(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): Pair<OmniaActionExecutionEntity, Boolean> = chainMutex.withLock {
        val existing = dao.findExecutionByIdempotencyKey(context.businessId, idempotencyKey)
        if (existing != null) return@withLock existing to false

        val prevHash = dao.latestExecutionHash(context.businessId).orEmpty()
            .ifBlank { AuditHashChain.GENESIS_HASH }
        val cleanReason = reason.trim().take(500)
        val immutableSummary = canonicalHashSummary(actionId, idempotencyKey, cleanReason)
        val entryHash = AuditHashChain.computeEntryHash(
            prevHash = prevHash,
            businessId = context.businessId,
            branchId = context.branchId,
            action = actionId,
            entityType = record.entityType.name,
            entityId = record.entityId,
            actorUid = context.actorUid,
            summary = immutableSummary,
            createdEpochMs = nowEpochMs
        )
        val entity = OmniaActionExecutionEntity(
            id = "omx_${UUID.randomUUID().toString().replace("-", "").take(20)}",
            businessId = context.businessId,
            branchId = context.branchId,
            actionId = actionId,
            entityType = record.entityType.name,
            entityId = record.entityId,
            entityTitle = record.title.take(160),
            state = initialState.name,
            riskLevel = riskLevel.name,
            idempotencyKey = idempotencyKey,
            correlationId = correlationId,
            actorUid = context.actorUid,
            actorName = context.actorName.take(120),
            actorRole = context.actorRoleRaw.take(64),
            reason = cleanReason,
            payloadJson = payloadJson,
            beforeSnapshotJson = beforeSnapshotJson,
            afterSnapshotJson = "{}",
            resultMessage = "",
            errorCode = "",
            reversible = false,
            retryCount = 0,
            maxRetries = 5,
            nextRetryEpochMs = 0L,
            prevHash = prevHash,
            entryHash = entryHash,
            createdEpochMs = nowEpochMs,
            updatedEpochMs = nowEpochMs,
            completedEpochMs = null
        )
        val inserted = dao.insertExecution(entity)
        if (inserted == -1L) {
            val race = dao.findExecutionByIdempotencyKey(context.businessId, idempotencyKey)
            return@withLock (race ?: entity) to false
        }
        entity to true
    }

    suspend fun completeExecution(
        businessId: String,
        executionId: String,
        state: OmniaActionState,
        resultMessage: String,
        afterSnapshotJson: String = "{}",
        errorCode: String = "",
        reversible: Boolean = false,
        retryCount: Int = 0,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        val nextRetry = if (state == OmniaActionState.REQUIRES_RETRY) {
            val backoffSec = (5L * (1L shl retryCount.coerceIn(0, 6))).coerceAtMost(900L)
            nowEpochMs + backoffSec * 1_000L
        } else 0L
        dao.updateExecutionOutcome(
            businessId = businessId,
            id = executionId,
            state = state.name,
            afterSnapshotJson = afterSnapshotJson,
            resultMessage = resultMessage.take(500),
            errorCode = errorCode.take(64),
            reversible = reversible,
            retryCount = retryCount,
            nextRetryEpochMs = nextRetry,
            updatedEpochMs = nowEpochMs,
            completedEpochMs = if (state.isTerminal) nowEpochMs else null
        )
    }

    suspend fun findExecution(executionId: String): OmniaActionExecutionEntity? =
        dao.findExecutionById(executionId)

    suspend fun verifyExecutionChain(businessId: String): HashChainVerificationResult =
        withContext(Dispatchers.IO) {
            val entries = dao.getAllExecutionsAscending(businessId).map { row ->
                HashChainedAuditEntry(
                    id = row.id,
                    businessId = row.businessId,
                    branchId = row.branchId,
                    action = row.actionId,
                    entityType = row.entityType,
                    entityId = row.entityId,
                    actorUid = row.actorUid,
                    summary = canonicalHashSummary(row.actionId, row.idempotencyKey, row.reason),
                    createdEpochMs = row.createdEpochMs,
                    prevHash = row.prevHash,
                    entryHash = row.entryHash
                )
            }
            AuditHashChain.verifyChain(entries)
        }

    suspend fun captureVersion(
        businessId: String,
        entityType: OmniaEntityType,
        entityId: String,
        fields: Map<String, String>,
        changedByUid: String,
        changedByName: String,
        reason: String,
        executionId: String,
        diffSummary: String = ""
    ): OmniaRecordVersionEntity {
        val nextNum = dao.latestVersionNumber(businessId, entityType.name, entityId) + 1
        val entity = OmniaRecordVersionEntity(
            id = "omv_${UUID.randomUUID().toString().replace("-", "").take(20)}",
            businessId = businessId,
            entityType = entityType.name,
            entityId = entityId,
            versionNumber = nextNum,
            snapshotJson = OmniaVersionDiffEngine.toFlatJsonObject(fields),
            diffSummary = diffSummary.take(400),
            changedByUid = changedByUid,
            changedByName = changedByName.take(120),
            reason = reason.trim().take(300),
            executionId = executionId,
            createdEpochMs = System.currentTimeMillis()
        )
        dao.insertVersion(entity)
        return entity
    }

    suspend fun createApprovalRequest(
        context: OmniaActionContext,
        executionId: String,
        actionId: String,
        actionLabel: String,
        record: OmniaRecordRef,
        riskLevel: OmniaRiskLevel,
        reason: String,
        payloadJson: String = "{}",
        ttlMillis: Long = 72L * 3600_000L
    ): OmniaApprovalRequestEntity {
        val now = System.currentTimeMillis()
        val req = OmniaApprovalRequestEntity(
            id = "oma_${UUID.randomUUID().toString().replace("-", "").take(20)}",
            businessId = context.businessId,
            branchId = context.branchId,
            executionId = executionId,
            actionId = actionId,
            actionLabel = actionLabel.take(120),
            entityType = record.entityType.name,
            entityId = record.entityId,
            entityTitle = record.title.take(160),
            riskLevel = riskLevel.name,
            amountMinor = record.amountMinor,
            requesterUid = context.actorUid,
            requesterName = context.actorName.take(120),
            requestReason = reason.trim().take(500),
            payloadJson = payloadJson,
            status = APPROVAL_PENDING,
            reviewerUid = "",
            reviewerName = "",
            reviewComment = "",
            expiresEpochMs = now + ttlMillis,
            createdEpochMs = now,
            resolvedEpochMs = null
        )
        dao.insertApproval(req)
        return req
    }

    suspend fun decideApproval(
        approvalId: String,
        approve: Boolean,
        reviewerContext: OmniaActionContext,
        comment: String,
        allowSelfApproval: Boolean = false
    ): Result<OmniaApprovalRequestEntity> {
        val existing = dao.findApprovalById(approvalId)
            ?: return Result.failure(IllegalArgumentException("Approval request not found"))
        if (existing.businessId != reviewerContext.businessId) {
            return Result.failure(SecurityException("Cross-tenant approval denied"))
        }
        if (existing.status != APPROVAL_PENDING) {
            return Result.failure(IllegalStateException("Approval request is already ${existing.status}"))
        }
        val isAuthorizedApprover = OmniaActionPolicyEvaluator.canApproveRequest(
            requesterUid = existing.requesterUid,
            approverContext = reviewerContext,
            allowSelfApproval = allowSelfApproval
        )
        if (approve && !isAuthorizedApprover) {
            return Result.failure(
                SecurityException("Maker-checker policy blocks self-approval or insufficient permissions.")
            )
        }
        val isRequesterWithdrawing = existing.requesterUid.isNotBlank() &&
            existing.requesterUid == reviewerContext.actorUid
        if (!approve && !isAuthorizedApprover && !isRequesterWithdrawing) {
            return Result.failure(
                SecurityException("Insufficient permissions to reject this approval request.")
            )
        }
        val nextStatus = if (approve) APPROVAL_APPROVED else APPROVAL_REJECTED
        val now = System.currentTimeMillis()
        dao.resolveApproval(
            businessId = existing.businessId,
            id = existing.id,
            status = nextStatus,
            reviewerUid = reviewerContext.actorUid,
            reviewerName = reviewerContext.actorName,
            reviewComment = comment.trim().take(400),
            resolvedEpochMs = now
        )
        return Result.success(
            existing.copy(
                status = nextStatus,
                reviewerUid = reviewerContext.actorUid,
                reviewerName = reviewerContext.actorName,
                reviewComment = comment.trim().take(400),
                resolvedEpochMs = now
            )
        )
    }

    suspend fun savePolicy(businessId: String, config: OmniaActionPolicyConfig, actorUid: String) {
        dao.upsertPolicy(
            OmniaActionPolicyEntity(
                businessId = businessId,
                actionId = config.actionId,
                enabled = config.enabled,
                requireConfirmationOverride = config.requireConfirmationOverride?.name.orEmpty(),
                requireApproval = config.requireApproval,
                approvalThresholdMinor = config.approvalThresholdMinor.coerceAtLeast(0L),
                maxBulkItems = config.maxBulkItems.coerceIn(1, OmniaActionPolicyConfig.ABSOLUTE_MAX_BULK_ITEMS),
                allowSelfApproval = config.allowSelfApproval,
                retentionDays = config.retentionDays.coerceIn(7, 3650),
                version = config.version + 1,
                updatedByUid = actorUid,
                updatedEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun resetPolicies(businessId: String) {
        dao.clearPolicies(businessId)
    }

    suspend fun updateAnnotation(
        businessId: String,
        record: OmniaRecordRef,
        transform: (OmniaRecordAnnotation) -> OmniaRecordAnnotation
    ): OmniaRecordAnnotation {
        val current = dao.getAnnotation(businessId, record.entityType.name, record.entityId)?.toDomainOrNull()
            ?: OmniaRecordAnnotation(entityType = record.entityType, entityId = record.entityId)
        val updated = transform(current).copy(updatedEpochMs = System.currentTimeMillis())
        dao.upsertAnnotation(updated.toEntity(businessId, record.title))
        return updated
    }

    suspend fun exportRecordsCsvToShareUri(
        records: List<OmniaRecordRef>,
        filePrefix: String = "records"
    ): Uri = withContext(Dispatchers.IO) {
        val dir = prepareExportDir()
        val csv = buildRecordsCsv(records)
        val safePrefix = sanitizeFileSegment(filePrefix)
        val file = File(dir, "omnia_${safePrefix}_${System.currentTimeMillis()}.csv")
        file.writeText(csv, StandardCharsets.UTF_8)
        FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
    }

    suspend fun exportRecordsJsonToShareUri(
        records: List<OmniaRecordRef>,
        filePrefix: String = "records"
    ): Uri = withContext(Dispatchers.IO) {
        val dir = prepareExportDir()
        val json = buildRecordsJson(records)
        val safePrefix = sanitizeFileSegment(filePrefix)
        val file = File(dir, "omnia_${safePrefix}_${System.currentTimeMillis()}.json")
        file.writeText(json, StandardCharsets.UTF_8)
        FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
    }

    suspend fun exportAuditCsvToShareUri(businessId: String): Uri = withContext(Dispatchers.IO) {
        val dir = prepareExportDir()
        val rows = dao.getAllExecutionsAscending(businessId)
        val sb = StringBuilder()
        sb.appendLine(
            listOf(
                "id", "createdEpochMs", "actionId", "entityType", "entityId", "entityTitle",
                "state", "riskLevel", "actorName", "actorRole", "reason", "resultMessage",
                "prevHash", "entryHash"
            ).joinToString(",") { OmniaVersionDiffEngine.escapeCsvCell(it) }
        )
        for (r in rows) {
            sb.appendLine(
                listOf(
                    r.id, r.createdEpochMs.toString(), r.actionId, r.entityType, r.entityId,
                    r.entityTitle, r.state, r.riskLevel, r.actorName, r.actorRole,
                    r.reason, r.resultMessage, r.prevHash, r.entryHash
                ).joinToString(",") { OmniaVersionDiffEngine.escapeCsvCell(it) }
            )
        }
        val file = File(dir, "omnia_audit_${System.currentTimeMillis()}.csv")
        file.writeText(sb.toString(), StandardCharsets.UTF_8)
        FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
    }

    private fun prepareExportDir(): File {
        val dir = File(appContext.cacheDir, "shared_invoices").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24L * 3600_000L
        dir.listFiles()?.forEach { child ->
            if (child.name.startsWith("omnia_") && child.lastModified() < cutoff) {
                child.delete()
            }
        }
        return dir
    }

    companion object {
        const val APPROVAL_PENDING = "PENDING"
        const val APPROVAL_APPROVED = "APPROVED"
        const val APPROVAL_REJECTED = "REJECTED"

        fun canonicalHashSummary(actionId: String, idempotencyKey: String, reason: String): String =
            listOf(actionId.trim(), idempotencyKey.trim(), reason.trim().replace('|', '/')).joinToString("::")

        fun sanitizeFileSegment(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z0-9_-]"), "_").trim('_').take(32).ifBlank { "export" }

        fun buildRecordsCsv(records: List<OmniaRecordRef>): String {
            val dynamicKeys = records.flatMap { it.fields.keys }.toSortedSet().toList()
            val header = listOf("entityType", "entityId", "title", "referenceCode", "status") + dynamicKeys
            val sb = StringBuilder()
            sb.appendLine(header.joinToString(",") { OmniaVersionDiffEngine.escapeCsvCell(it) })
            for (rec in records) {
                val base = listOf(rec.entityType.name, rec.entityId, rec.title, rec.referenceCode, rec.status)
                val extras = dynamicKeys.map { rec.fields[it].orEmpty() }
                sb.appendLine((base + extras).joinToString(",") { OmniaVersionDiffEngine.escapeCsvCell(it) })
            }
            return sb.toString()
        }

        fun buildRecordsJson(records: List<OmniaRecordRef>): String {
            val array = JSONArray()
            for (rec in records) {
                val obj = JSONObject()
                obj.put("entityType", rec.entityType.name)
                obj.put("entityId", rec.entityId)
                obj.put("title", rec.title)
                obj.put("referenceCode", rec.referenceCode)
                obj.put("status", rec.status)
                obj.put("isActive", rec.isActive)
                val fieldsObj = JSONObject()
                rec.fields.toSortedMap().forEach { (k, v) -> fieldsObj.put(k, v) }
                obj.put("fields", fieldsObj)
                array.put(obj)
            }
            return array.toString(2)
        }
    }
}

fun OmniaActionPolicyEntity.toDomain(): OmniaActionPolicyConfig = OmniaActionPolicyConfig(
    actionId = actionId,
    enabled = enabled,
    requireConfirmationOverride = OmniaConfirmationPolicy.entries.firstOrNull {
        it.name == requireConfirmationOverride
    },
    requireApproval = requireApproval,
    approvalThresholdMinor = approvalThresholdMinor,
    maxBulkItems = maxBulkItems,
    allowSelfApproval = allowSelfApproval,
    retentionDays = retentionDays,
    version = version,
    updatedByUid = updatedByUid,
    updatedEpochMs = updatedEpochMs
)

fun OmniaRecordAnnotationEntity.toDomainOrNull(): OmniaRecordAnnotation? {
    val type = OmniaEntityType.entries.firstOrNull { it.name == entityType } ?: return null
    val tags = runCatching {
        val arr = JSONArray(tagsJson)
        List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
    val notes = runCatching {
        val arr = JSONArray(notesJson)
        List(arr.length()) { idx ->
            val o = arr.optJSONObject(idx) ?: return@List null
            OmniaRecordNote(
                id = o.optString("id"),
                text = o.optString("text"),
                authorUid = o.optString("authorUid"),
                authorName = o.optString("authorName"),
                createdEpochMs = o.optLong("createdEpochMs")
            )
        }.filterNotNull()
    }.getOrDefault(emptyList())
    return OmniaRecordAnnotation(
        entityType = type,
        entityId = entityId,
        isPinned = isPinned,
        isFavorite = isFavorite,
        isWatched = isWatched,
        isLocked = isLocked,
        lockedByUid = lockedByUid,
        lockedByName = lockedByName,
        isFlagged = isFlagged,
        flagReason = flagReason,
        tags = tags,
        notes = notes,
        updatedEpochMs = updatedEpochMs
    )
}

fun OmniaRecordAnnotation.toEntity(businessId: String, entityTitle: String): OmniaRecordAnnotationEntity {
    val tagsArr = JSONArray().apply { tags.distinct().forEach { put(it.trim().take(40)) } }
    val notesArr = JSONArray().apply {
        notes.takeLast(50).forEach { n ->
            put(
                JSONObject().apply {
                    put("id", n.id)
                    put("text", n.text.take(500))
                    put("authorUid", n.authorUid)
                    put("authorName", n.authorName.take(120))
                    put("createdEpochMs", n.createdEpochMs)
                }
            )
        }
    }
    return OmniaRecordAnnotationEntity(
        businessId = businessId,
        entityType = entityType.name,
        entityId = entityId,
        entityTitle = entityTitle.take(160),
        isPinned = isPinned,
        isFavorite = isFavorite,
        isWatched = isWatched,
        isLocked = isLocked,
        lockedByUid = lockedByUid,
        lockedByName = lockedByName,
        isFlagged = isFlagged,
        flagReason = flagReason.take(300),
        tagsJson = tagsArr.toString(),
        notesJson = notesArr.toString(),
        updatedEpochMs = updatedEpochMs
    )
}

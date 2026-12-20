package space.altavox.data.actions

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import space.altavox.data.local.ActionEngineDao
import space.altavox.data.local.CustomActionDefinitionEntity
import space.altavox.data.local.RecordActivityLogEntity
import space.altavox.data.local.RecordLockEntity
import space.altavox.data.local.RecordNoteEntity
import space.altavox.data.local.RecordVersionEntity
import space.altavox.domain.actions.ActionRecordType
import space.altavox.domain.actions.RecordDiffEngine
import space.altavox.domain.actions.RecordNoteType
import space.altavox.domain.actions.SafeCustomOperation
import space.altavox.domain.model.PosPermission
import space.altavox.domain.security.AuditHashChain
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.domain.security.HashChainedAuditEntry
import java.util.UUID

/**
 * Room-backed repository for Universal Action Engine 2.0.
 * Every mutation is tenant-scoped by [businessId] and appended to a tamper-evident SHA-256 chain.
 */
class UniversalActionRepository(private val dao: ActionEngineDao) {

    fun observeVersions(businessId: String, type: ActionRecordType, recordId: String): Flow<List<RecordVersionEntity>> =
        dao.observeVersions(businessId, type.name, recordId)

    fun observeNotes(businessId: String, type: ActionRecordType, recordId: String): Flow<List<RecordNoteEntity>> =
        dao.observeNotes(businessId, type.name, recordId)

    fun observeLock(businessId: String, type: ActionRecordType, recordId: String): Flow<RecordLockEntity?> =
        dao.observeLock(RecordLockEntity.keyFor(businessId, type.name, recordId))

    fun observeLockedIdsForType(businessId: String, type: ActionRecordType): Flow<Set<String>> =
        dao.observeLockedRecords(businessId).map { locks ->
            locks.filter { it.entityType.equals(type.name, ignoreCase = true) && it.isLocked }
                .map { it.entityId }
                .toSet()
        }

    fun observeActivity(businessId: String, type: ActionRecordType, recordId: String): Flow<List<RecordActivityLogEntity>> =
        dao.observeActivityForRecord(businessId, type.name, recordId)

    fun observeCustomActions(businessId: String, type: ActionRecordType): Flow<List<CustomActionDefinitionEntity>> =
        dao.observeCustomActionsForType(businessId, type.name)

    fun observeAllCustomActions(businessId: String): Flow<List<CustomActionDefinitionEntity>> =
        dao.observeAllCustomActions(businessId)

    suspend fun isRecordLocked(businessId: String, type: ActionRecordType, recordId: String): Boolean =
        dao.getLock(RecordLockEntity.keyFor(businessId, type.name, recordId))?.isLocked == true

    suspend fun captureVersionIfChanged(
        businessId: String,
        branchId: String = "",
        type: ActionRecordType,
        recordId: String,
        entityTitle: String,
        snapshotJson: String,
        actorUid: String,
        actorName: String,
        reason: String = "",
        actionLabel: String = "VERSION_CAPTURED",
        forceCapture: Boolean = false
    ): RecordVersionEntity? {
        if (businessId.isBlank() || recordId.isBlank()) return null
        val latest = dao.getLatestVersion(businessId, type.name, recordId)
        val diffs = if (latest != null) RecordDiffEngine.diffSnapshots(latest.snapshotJson, snapshotJson) else emptyList()
        if (!forceCapture && latest != null && diffs.isEmpty()) return null

        val nextVersion = (latest?.versionNumber ?: 0) + 1
        val changedJson = if (latest == null) "[]" else RecordDiffEngine.changedFieldNamesJson(latest.snapshotJson, snapshotJson)
        val summary = when {
            latest == null -> "Initial snapshot v$nextVersion"
            diffs.isEmpty() -> "Manual snapshot v$nextVersion"
            diffs.size == 1 -> "Changed ${diffs.first().field}"
            else -> "Changed ${diffs.size} fields (${diffs.take(3).joinToString { it.field }})"
        }
        val now = System.currentTimeMillis()
        val entity = RecordVersionEntity(
            id = "ver_${UUID.randomUUID()}",
            businessId = businessId,
            entityType = type.name,
            entityId = recordId,
            entityTitle = entityTitle.trim(),
            versionNumber = nextVersion,
            snapshotJson = snapshotJson,
            changedFieldsJson = changedJson,
            changeSummary = summary,
            actorUid = actorUid,
            actorName = actorName,
            reason = reason.trim(),
            createdEpochMs = now
        )
        dao.insertVersion(entity)
        appendActivity(
            businessId = businessId,
            branchId = branchId,
            type = type,
            recordId = recordId,
            action = actionLabel,
            actorUid = actorUid,
            actorName = actorName,
            summary = "v$nextVersion • $summary",
            beforeSummary = latest?.let { "v${it.versionNumber}" }.orEmpty(),
            afterSummary = "v$nextVersion",
            reason = reason,
            createdEpochMs = now
        )
        return entity
    }

    suspend fun addNote(
        businessId: String,
        branchId: String = "",
        type: ActionRecordType,
        recordId: String,
        noteType: RecordNoteType,
        body: String,
        actorUid: String,
        actorName: String
    ): Result<RecordNoteEntity> {
        val clean = body.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Note cannot be empty."))
        if (clean.length > 1000) return Result.failure(IllegalArgumentException("Note must be 1000 characters or fewer."))
        val now = System.currentTimeMillis()
        val note = RecordNoteEntity(
            id = "note_${UUID.randomUUID()}",
            businessId = businessId,
            entityType = type.name,
            entityId = recordId,
            noteType = noteType.name,
            body = clean,
            authorUid = actorUid,
            authorName = actorName,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertNote(note)
        appendActivity(
            businessId = businessId,
            branchId = branchId,
            type = type,
            recordId = recordId,
            action = "NOTE_ADDED",
            actorUid = actorUid,
            actorName = actorName,
            summary = "${noteType.labelEn}: ${clean.take(80)}",
            reason = "",
            createdEpochMs = now
        )
        return Result.success(note)
    }

    suspend fun togglePinNote(
        businessId: String,
        note: RecordNoteEntity
    ) {
        dao.setNotePinned(note.id, businessId, !note.isPinned, System.currentTimeMillis())
    }

    suspend fun deleteNoteSoft(
        businessId: String,
        branchId: String = "",
        type: ActionRecordType,
        recordId: String,
        note: RecordNoteEntity,
        actorUid: String,
        actorName: String
    ) {
        val now = System.currentTimeMillis()
        dao.softDeleteNote(note.id, businessId, now)
        appendActivity(
            businessId = businessId,
            branchId = branchId,
            type = type,
            recordId = recordId,
            action = "NOTE_REMOVED",
            actorUid = actorUid,
            actorName = actorName,
            summary = "Soft-deleted note by ${note.authorName.ifBlank { "staff" }}",
            reason = "",
            createdEpochMs = now
        )
    }

    suspend fun lockRecord(
        businessId: String,
        branchId: String = "",
        type: ActionRecordType,
        recordId: String,
        reason: String,
        actorUid: String,
        actorName: String
    ) {
        val cleanReason = reason.trim().ifBlank { "Protected from accidental edits" }
        val now = System.currentTimeMillis()
        val key = RecordLockEntity.keyFor(businessId, type.name, recordId)
        dao.upsertLock(
            RecordLockEntity(
                recordKey = key,
                businessId = businessId,
                entityType = type.name,
                entityId = recordId,
                isLocked = true,
                lockReason = cleanReason,
                lockedByUid = actorUid,
                lockedByName = actorName,
                lockedEpochMs = now
            )
        )
        appendActivity(
            businessId = businessId,
            branchId = branchId,
            type = type,
            recordId = recordId,
            action = "RECORD_LOCKED",
            actorUid = actorUid,
            actorName = actorName,
            summary = "Record locked",
            beforeSummary = "UNLOCKED",
            afterSummary = "LOCKED",
            reason = cleanReason,
            createdEpochMs = now
        )
    }

    suspend fun unlockRecord(
        businessId: String,
        branchId: String = "",
        type: ActionRecordType,
        recordId: String,
        reason: String,
        actorUid: String,
        actorName: String
    ) {
        val cleanReason = reason.trim().ifBlank { "Authorized unlock for edit" }
        val now = System.currentTimeMillis()
        val key = RecordLockEntity.keyFor(businessId, type.name, recordId)
        val existing = dao.getLock(key)
        dao.upsertLock(
            (existing ?: RecordLockEntity(recordKey = key, businessId = businessId, entityType = type.name, entityId = recordId))
                .copy(
                    isLocked = false,
                    unlockedByUid = actorUid,
                    unlockedEpochMs = now
                )
        )
        appendActivity(
            businessId = businessId,
            branchId = branchId,
            type = type,
            recordId = recordId,
            action = "RECORD_UNLOCKED",
            actorUid = actorUid,
            actorName = actorName,
            summary = "Record unlocked",
            beforeSummary = "LOCKED",
            afterSummary = "UNLOCKED",
            reason = cleanReason,
            createdEpochMs = now
        )
    }

    suspend fun recordLifecycleEvent(
        businessId: String,
        branchId: String = "",
        type: ActionRecordType,
        recordId: String,
        action: String,
        actorUid: String,
        actorName: String,
        summary: String,
        beforeSummary: String = "",
        afterSummary: String = "",
        reason: String = ""
    ) {
        appendActivity(
            businessId = businessId,
            branchId = branchId,
            type = type,
            recordId = recordId,
            action = action,
            actorUid = actorUid,
            actorName = actorName,
            summary = summary,
            beforeSummary = beforeSummary,
            afterSummary = afterSummary,
            reason = reason
        )
    }

    suspend fun saveCustomAction(
        businessId: String,
        entityType: String,
        labelEn: String,
        labelSw: String,
        operation: SafeCustomOperation,
        requiredPermission: PosPermission = operation.defaultPermission,
        requiresReason: Boolean = false,
        defaultNoteTemplate: String = "",
        actorUid: String
    ): Result<CustomActionDefinitionEntity> {
        val error = RecordDiffEngine.validateCustomAction(labelEn, operation.name)
        if (error != null) return Result.failure(IllegalArgumentException(error))
        val now = System.currentTimeMillis()
        val entity = CustomActionDefinitionEntity(
            id = "act_${UUID.randomUUID()}",
            businessId = businessId,
            entityType = entityType.uppercase().ifBlank { "ALL" },
            labelEn = labelEn.trim(),
            labelSw = labelSw.trim().ifBlank { labelEn.trim() },
            operationType = operation.name,
            requiredPermission = requiredPermission.name,
            requiresReason = requiresReason,
            defaultNoteTemplate = defaultNoteTemplate.trim().take(240),
            enabled = true,
            createdByUid = actorUid,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertCustomAction(entity)
        return Result.success(entity)
    }

    suspend fun toggleCustomAction(businessId: String, id: String, enabled: Boolean) {
        dao.setCustomActionEnabled(id, businessId, enabled, System.currentTimeMillis())
    }

    suspend fun deleteCustomAction(businessId: String, id: String) {
        dao.deleteCustomAction(id, businessId)
    }

    suspend fun verifyBusinessActivityChain(businessId: String): HashChainVerificationResult {
        val entries = dao.getAllActivityAscending(businessId).map {
            HashChainedAuditEntry(
                id = it.id,
                businessId = it.businessId,
                branchId = it.branchId,
                action = it.action,
                entityType = it.entityType,
                entityId = it.entityId,
                actorUid = it.actorUid,
                summary = it.summary,
                createdEpochMs = it.createdEpochMs,
                prevHash = it.prevHash,
                entryHash = it.entryHash
            )
        }
        return AuditHashChain.verifyChain(entries)
    }

    private suspend fun appendActivity(
        businessId: String,
        branchId: String,
        type: ActionRecordType,
        recordId: String,
        action: String,
        actorUid: String,
        actorName: String,
        summary: String,
        beforeSummary: String = "",
        afterSummary: String = "",
        reason: String = "",
        createdEpochMs: Long = System.currentTimeMillis()
    ) {
        val prevHash = dao.getLatestActivityHash(businessId).orEmpty().ifBlank { AuditHashChain.GENESIS_HASH }
        val entryHash = AuditHashChain.computeEntryHash(
            prevHash = prevHash,
            businessId = businessId,
            branchId = branchId,
            action = action,
            entityType = type.name,
            entityId = recordId,
            actorUid = actorUid,
            summary = summary,
            createdEpochMs = createdEpochMs
        )
        dao.insertActivity(
            RecordActivityLogEntity(
                id = "actlog_${UUID.randomUUID()}",
                businessId = businessId,
                branchId = branchId,
                entityType = type.name,
                entityId = recordId,
                action = action,
                actorUid = actorUid,
                actorName = actorName,
                summary = summary,
                beforeSummary = beforeSummary,
                afterSummary = afterSummary,
                reason = reason.trim(),
                prevHash = prevHash,
                entryHash = entryHash,
                createdEpochMs = createdEpochMs
            )
        )
    }
}

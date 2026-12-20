package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActionEngineDao {
    // Versions
    @Query(
        "SELECT * FROM record_versions " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId " +
            "ORDER BY versionNumber DESC LIMIT 100"
    )
    fun observeVersions(businessId: String, entityType: String, entityId: String): Flow<List<RecordVersionEntity>>

    @Query(
        "SELECT MAX(versionNumber) FROM record_versions " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId"
    )
    suspend fun getLatestVersionNumber(businessId: String, entityType: String, entityId: String): Int?

    @Query(
        "SELECT * FROM record_versions " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId " +
            "ORDER BY versionNumber DESC LIMIT 1"
    )
    suspend fun getLatestVersion(businessId: String, entityType: String, entityId: String): RecordVersionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: RecordVersionEntity)

    // Notes & comments
    @Query(
        "SELECT * FROM record_notes " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId AND isDeleted = 0 " +
            "ORDER BY isPinned DESC, createdEpochMs DESC LIMIT 200"
    )
    fun observeNotes(businessId: String, entityType: String, entityId: String): Flow<List<RecordNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: RecordNoteEntity)

    @Query("UPDATE record_notes SET isPinned = :pinned, updatedEpochMs = :updatedEpochMs WHERE id = :id AND businessId = :businessId")
    suspend fun setNotePinned(id: String, businessId: String, pinned: Boolean, updatedEpochMs: Long): Int

    @Query("UPDATE record_notes SET isDeleted = 1, updatedEpochMs = :updatedEpochMs WHERE id = :id AND businessId = :businessId")
    suspend fun softDeleteNote(id: String, businessId: String, updatedEpochMs: Long): Int

    // Locks
    @Query("SELECT * FROM record_locks WHERE recordKey = :recordKey LIMIT 1")
    fun observeLock(recordKey: String): Flow<RecordLockEntity?>

    @Query("SELECT * FROM record_locks WHERE recordKey = :recordKey LIMIT 1")
    suspend fun getLock(recordKey: String): RecordLockEntity?

    @Query("SELECT * FROM record_locks WHERE businessId = :businessId AND isLocked = 1")
    fun observeLockedRecords(businessId: String): Flow<List<RecordLockEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLock(lock: RecordLockEntity)

    // Activity logs (hash-chained per business + record history)
    @Query(
        "SELECT * FROM record_activity_logs " +
            "WHERE businessId = :businessId AND entityType = :entityType AND entityId = :entityId " +
            "ORDER BY createdEpochMs DESC, id DESC LIMIT 200"
    )
    fun observeActivityForRecord(businessId: String, entityType: String, entityId: String): Flow<List<RecordActivityLogEntity>>

    @Query(
        "SELECT * FROM record_activity_logs " +
            "WHERE businessId = :businessId " +
            "ORDER BY createdEpochMs ASC, id ASC"
    )
    suspend fun getAllActivityAscending(businessId: String): List<RecordActivityLogEntity>

    @Query(
        "SELECT entryHash FROM record_activity_logs " +
            "WHERE businessId = :businessId " +
            "ORDER BY createdEpochMs DESC, id DESC LIMIT 1"
    )
    suspend fun getLatestActivityHash(businessId: String): String?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertActivity(log: RecordActivityLogEntity)

    // Admin Custom Action Builder definitions
    @Query(
        "SELECT * FROM custom_action_definitions " +
            "WHERE businessId = :businessId AND (entityType = :entityType OR entityType = 'ALL') " +
            "ORDER BY enabled DESC, labelEn ASC"
    )
    fun observeCustomActionsForType(businessId: String, entityType: String): Flow<List<CustomActionDefinitionEntity>>

    @Query("SELECT * FROM custom_action_definitions WHERE businessId = :businessId ORDER BY entityType ASC, labelEn ASC")
    fun observeAllCustomActions(businessId: String): Flow<List<CustomActionDefinitionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomAction(action: CustomActionDefinitionEntity)

    @Query("UPDATE custom_action_definitions SET enabled = :enabled, updatedEpochMs = :updatedEpochMs WHERE id = :id AND businessId = :businessId")
    suspend fun setCustomActionEnabled(id: String, businessId: String, enabled: Boolean, updatedEpochMs: Long): Int

    @Query("DELETE FROM custom_action_definitions WHERE id = :id AND businessId = :businessId")
    suspend fun deleteCustomAction(id: String, businessId: String): Int
}

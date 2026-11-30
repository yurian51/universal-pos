package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

@Entity(
    tableName = "document_sequences",
    primaryKeys = ["businessId", "branchId", "documentType", "financialYear"]
)
data class DocumentSequenceEntity(
    val businessId: String,
    val branchId: String,
    val documentType: String,
    val financialYear: String,
    val prefix: String,
    val nextNumber: Long,
    val updatedEpochMs: Long
)

@Dao
abstract class DocumentSequenceDao {

    @Query(
        "SELECT * FROM document_sequences WHERE businessId = :businessId AND branchId = :branchId " +
            "AND documentType = :documentType AND financialYear = :financialYear LIMIT 1"
    )
    abstract suspend fun find(
        businessId: String,
        branchId: String,
        documentType: String,
        financialYear: String
    ): DocumentSequenceEntity?

    @Query("SELECT * FROM document_sequences WHERE businessId = :businessId ORDER BY branchId, documentType, financialYear")
    abstract suspend fun listForBusiness(businessId: String): List<DocumentSequenceEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insert(entity: DocumentSequenceEntity)

    @Query(
        "UPDATE document_sequences SET nextNumber = :nextNumber, prefix = :prefix, updatedEpochMs = :updatedEpochMs " +
            "WHERE businessId = :businessId AND branchId = :branchId AND documentType = :documentType " +
            "AND financialYear = :financialYear"
    )
    protected abstract suspend fun update(
        businessId: String,
        branchId: String,
        documentType: String,
        financialYear: String,
        prefix: String,
        nextNumber: Long,
        updatedEpochMs: Long
    ): Int

    /**
     * Atomically reserves the next number for the scope and returns it.
     * Numbers start at 1 for every new business/branch/type/year scope.
     */
    @Transaction
    open suspend fun allocateNext(
        businessId: String,
        branchId: String,
        documentType: String,
        financialYear: String,
        prefix: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Long {
        require(businessId.isNotBlank()) { "businessId is required for document numbering." }
        val existing = find(businessId, branchId, documentType, financialYear)
        if (existing == null) {
            insert(
                DocumentSequenceEntity(
                    businessId = businessId,
                    branchId = branchId,
                    documentType = documentType,
                    financialYear = financialYear,
                    prefix = prefix,
                    nextNumber = 2L,
                    updatedEpochMs = nowEpochMs
                )
            )
            return 1L
        }
        val allocated = existing.nextNumber
        update(businessId, branchId, documentType, financialYear, prefix, allocated + 1L, nowEpochMs)
        return allocated
    }

    /**
     * Moves the counter forward (never backward), e.g. after the server reports
     * a higher committed number. Returns true when the counter changed.
     */
    @Transaction
    open suspend fun advanceTo(
        businessId: String,
        branchId: String,
        documentType: String,
        financialYear: String,
        prefix: String,
        nextNumber: Long,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Boolean {
        require(nextNumber > 0L) { "nextNumber must be positive." }
        val existing = find(businessId, branchId, documentType, financialYear)
        if (existing == null) {
            insert(DocumentSequenceEntity(businessId, branchId, documentType, financialYear, prefix, nextNumber, nowEpochMs))
            return true
        }
        if (nextNumber <= existing.nextNumber) return false
        update(businessId, branchId, documentType, financialYear, prefix, nextNumber, nowEpochMs)
        return true
    }
}

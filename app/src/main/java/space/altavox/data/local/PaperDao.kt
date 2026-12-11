package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PaperDao {

    @Query("SELECT * FROM paper_products WHERE businessId = :businessId ORDER BY isActive DESC, name ASC")
    fun observeProducts(businessId: String): Flow<List<PaperProductEntity>>

    @Query("SELECT * FROM paper_products WHERE businessId = :businessId AND isActive = 1 ORDER BY name ASC")
    suspend fun getActiveProducts(businessId: String): List<PaperProductEntity>

    @Query("SELECT * FROM paper_products WHERE id = :productId AND businessId = :businessId LIMIT 1")
    suspend fun getProductById(productId: String, businessId: String): PaperProductEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProduct(product: PaperProductEntity)

    @Query("SELECT * FROM paper_lots WHERE businessId = :businessId ORDER BY purchaseDateEpochMs DESC, createdEpochMs DESC")
    fun observeLots(businessId: String): Flow<List<PaperLotEntity>>

    @Query(
        "SELECT * FROM paper_lots WHERE businessId = :businessId AND productId = :productId " +
            "ORDER BY purchaseDateEpochMs ASC, createdEpochMs ASC"
    )
    suspend fun getLotsForProductFifo(businessId: String, productId: String): List<PaperLotEntity>

    @Query(
        "SELECT * FROM paper_lots WHERE businessId = :businessId AND productId = :productId " +
            "AND remainingSheets > 0 AND status IN ('AVAILABLE', 'IN_USE') " +
            "ORDER BY CASE WHEN expiryOrReviewEpochMs IS NULL THEN 1 ELSE 0 END ASC, " +
            "expiryOrReviewEpochMs ASC, purchaseDateEpochMs ASC, createdEpochMs ASC"
    )
    suspend fun getOpenLotsForProductFefo(businessId: String, productId: String): List<PaperLotEntity>

    @Query("SELECT * FROM paper_lots WHERE id = :lotId AND businessId = :businessId LIMIT 1")
    suspend fun getLotById(lotId: String, businessId: String): PaperLotEntity?

    @Query("SELECT * FROM paper_lots WHERE businessId = :businessId")
    suspend fun getAllLotsSnapshot(businessId: String): List<PaperLotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLot(lot: PaperLotEntity)

    @Query(
        "UPDATE paper_lots SET remainingSheets = remainingSheets - :sheets, " +
            "consumedSheets = consumedSheets + :consumedDelta, " +
            "wastedSheets = wastedSheets + :wastedDelta, " +
            "status = CASE WHEN (remainingSheets - :sheets) = 0 THEN 'EXHAUSTED' ELSE 'IN_USE' END, " +
            "exhaustedEpochMs = CASE WHEN (remainingSheets - :sheets) = 0 THEN :nowEpochMs ELSE exhaustedEpochMs END, " +
            "updatedEpochMs = :nowEpochMs " +
            "WHERE id = :lotId AND businessId = :businessId AND status IN ('AVAILABLE', 'IN_USE') AND remainingSheets >= :sheets AND :sheets > 0"
    )
    suspend fun atomicDeductLot(
        lotId: String,
        businessId: String,
        sheets: Long,
        consumedDelta: Long,
        wastedDelta: Long,
        nowEpochMs: Long
    ): Int

    @Query(
        "UPDATE paper_lots SET remainingSheets = remainingSheets + :sheets, " +
            "consumedSheets = MAX(0, consumedSheets - :consumedDelta), " +
            "wastedSheets = MAX(0, wastedSheets - :wastedDelta), " +
            "status = CASE WHEN (remainingSheets + :sheets) >= purchasedSheets THEN 'AVAILABLE' " +
            "WHEN (remainingSheets + :sheets) > 0 THEN 'IN_USE' ELSE status END, " +
            "exhaustedEpochMs = CASE WHEN (remainingSheets + :sheets) > 0 THEN NULL ELSE exhaustedEpochMs END, " +
            "updatedEpochMs = :nowEpochMs " +
            "WHERE id = :lotId AND businessId = :businessId AND :sheets > 0"
    )
    suspend fun atomicRestoreLot(
        lotId: String,
        businessId: String,
        sheets: Long,
        consumedDelta: Long,
        wastedDelta: Long,
        nowEpochMs: Long
    ): Int

    @Query(
        "UPDATE paper_lots SET status = 'EXHAUSTED', " +
            "exhaustedEpochMs = COALESCE(exhaustedEpochMs, :nowEpochMs), updatedEpochMs = :nowEpochMs " +
            "WHERE id = :lotId AND businessId = :businessId"
    )
    suspend fun markLotExhausted(lotId: String, businessId: String, nowEpochMs: Long): Int

    @Query(
        "UPDATE paper_lots SET stockPurpose = :stockPurpose, updatedEpochMs = :nowEpochMs " +
            "WHERE id = :lotId AND businessId = :businessId"
    )
    suspend fun updateLotStockPurpose(
        lotId: String,
        businessId: String,
        stockPurpose: String,
        nowEpochMs: Long
    ): Int

    @Query("SELECT * FROM paper_movements WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit OFFSET :offset")
    suspend fun getMovementsPaged(businessId: String, limit: Int, offset: Int): List<PaperMovementEntity>

    @Query("SELECT * FROM paper_movements WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 300")
    fun observeRecentMovements(businessId: String): Flow<List<PaperMovementEntity>>

    @Query("SELECT * FROM paper_movements WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    suspend fun getAllMovementsSnapshot(businessId: String): List<PaperMovementEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMovement(movement: PaperMovementEntity)

    @Query("SELECT * FROM paper_consumptions WHERE businessId = :businessId AND idempotencyKey = :idempotencyKey LIMIT 1")
    suspend fun findConsumptionByIdempotencyKey(businessId: String, idempotencyKey: String): PaperConsumptionEntity?

    @Query("SELECT * FROM paper_consumptions WHERE id = :consumptionId AND businessId = :businessId LIMIT 1")
    suspend fun getConsumptionById(consumptionId: String, businessId: String): PaperConsumptionEntity?

    @Query("SELECT * FROM paper_consumptions WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 300")
    fun observeRecentConsumptions(businessId: String): Flow<List<PaperConsumptionEntity>>

    @Query("SELECT * FROM paper_consumptions WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    suspend fun getAllConsumptionsSnapshot(businessId: String): List<PaperConsumptionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConsumption(consumption: PaperConsumptionEntity)

    @Query("UPDATE paper_consumptions SET status = 'REVERSED', reversedByConsumptionId = :reversalId WHERE id = :consumptionId AND businessId = :businessId AND status = 'RECORDED'")
    suspend fun markConsumptionReversed(consumptionId: String, businessId: String, reversalId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocations(allocations: List<PaperAllocationEntity>)

    @Query("SELECT * FROM paper_allocations WHERE consumptionId = :consumptionId AND businessId = :businessId")
    suspend fun getAllocationsForConsumption(consumptionId: String, businessId: String): List<PaperAllocationEntity>

    @Query("SELECT * FROM paper_allocations WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 400")
    fun observeRecentAllocations(businessId: String): Flow<List<PaperAllocationEntity>>

    @Query("SELECT * FROM office_paper_usage WHERE businessId = :businessId ORDER BY usageEpochMs DESC LIMIT 300")
    fun observeOfficeUsage(businessId: String): Flow<List<OfficeUsageEntity>>

    @Query("SELECT * FROM office_paper_usage WHERE businessId = :businessId ORDER BY usageEpochMs DESC")
    suspend fun getAllOfficeUsageSnapshot(businessId: String): List<OfficeUsageEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOfficeUsage(usage: OfficeUsageEntity)

    @Query(
        "UPDATE office_paper_usage SET approvalStatus = :status, approvedByUid = :approverUid, " +
            "approvedByName = :approverName WHERE id = :usageId AND businessId = :businessId"
    )
    suspend fun updateOfficeUsageApproval(
        usageId: String,
        businessId: String,
        status: String,
        approverUid: String,
        approverName: String
    ): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAuditLog(audit: PaperAuditEntity)

    @Query("SELECT * FROM paper_audit_logs WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT :limit OFFSET :offset")
    suspend fun getAuditLogsPaged(businessId: String, limit: Int, offset: Int): List<PaperAuditEntity>

    @Query("SELECT * FROM paper_audit_logs WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 200")
    fun observeRecentAuditLogs(businessId: String): Flow<List<PaperAuditEntity>>

    @Query("SELECT * FROM paper_settings WHERE businessId = :businessId LIMIT 1")
    fun observeSettings(businessId: String): Flow<PaperSettingsEntity?>

    @Query("SELECT * FROM paper_settings WHERE businessId = :businessId LIMIT 1")
    suspend fun getSettings(businessId: String): PaperSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: PaperSettingsEntity)
}

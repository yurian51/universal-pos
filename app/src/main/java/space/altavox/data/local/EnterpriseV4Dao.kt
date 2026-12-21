package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EnterpriseV4Dao {

    // ── Business Rules & Logs ────────────────────────────────────────────
    @Query("SELECT * FROM business_rules WHERE businessId = :businessId ORDER BY priority ASC, updatedEpochMs DESC")
    fun observeBusinessRules(businessId: String): Flow<List<BusinessRuleEntity>>

    @Query("SELECT * FROM business_rules WHERE businessId = :businessId ORDER BY priority ASC")
    suspend fun getBusinessRules(businessId: String): List<BusinessRuleEntity>

    @Query("SELECT * FROM business_rules WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getBusinessRule(id: String, businessId: String): BusinessRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBusinessRule(rule: BusinessRuleEntity)

    @Query("DELETE FROM business_rules WHERE id = :id AND businessId = :businessId")
    suspend fun deleteBusinessRule(id: String, businessId: String)

    @Query("SELECT * FROM rule_execution_logs WHERE businessId = :businessId ORDER BY executedEpochMs DESC LIMIT 120")
    fun observeRuleExecutionLogs(businessId: String): Flow<List<RuleExecutionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRuleExecutionLog(log: RuleExecutionLogEntity)

    // ── Financial Periods & Reconciliation Runs ──────────────────────────
    @Query("SELECT * FROM financial_periods WHERE businessId = :businessId ORDER BY startEpochMs DESC")
    fun observeFinancialPeriods(businessId: String): Flow<List<FinancialPeriodEntity>>

    @Query("SELECT * FROM financial_periods WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getFinancialPeriod(id: String, businessId: String): FinancialPeriodEntity?

    @Query("SELECT * FROM financial_periods WHERE businessId = :businessId AND periodKey = :periodKey LIMIT 1")
    suspend fun getFinancialPeriodByKey(businessId: String, periodKey: String): FinancialPeriodEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinancialPeriod(period: FinancialPeriodEntity)

    @Query("SELECT * FROM reconciliation_runs WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 120")
    fun observeReconciliationRuns(businessId: String): Flow<List<ReconciliationRunEntity>>

    @Query("SELECT * FROM reconciliation_runs WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getReconciliationRun(id: String, businessId: String): ReconciliationRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReconciliationRun(run: ReconciliationRunEntity)

    // ── Operational Exceptions ───────────────────────────────────────────
    @Query("SELECT * FROM operational_exceptions WHERE businessId = :businessId ORDER BY updatedEpochMs DESC LIMIT 200")
    fun observeExceptions(businessId: String): Flow<List<OperationalExceptionEntity>>

    @Query("SELECT * FROM operational_exceptions WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getException(id: String, businessId: String): OperationalExceptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertException(exception: OperationalExceptionEntity)

    // ── Multi-Level Approvals & Delegation ───────────────────────────────
    @Query("SELECT * FROM approval_requests WHERE businessId = :businessId ORDER BY updatedEpochMs DESC LIMIT 200")
    fun observeApprovalRequests(businessId: String): Flow<List<ApprovalRequestEntity>>

    @Query("SELECT * FROM approval_requests WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getApprovalRequest(id: String, businessId: String): ApprovalRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApprovalRequest(request: ApprovalRequestEntity)
}

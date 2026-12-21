package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Structured, no-script Business Rules persisted locally per tenant.
 * Conditions use safe JSON array syntax evaluated strictly by BusinessRulesEngine.
 */
@Entity(
    tableName = "business_rules",
    indices = [
        Index(value = ["businessId", "enabled", "priority"]),
        Index(value = ["businessId", "scope"])
    ]
)
data class BusinessRuleEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val description: String = "",
    val scope: String = "SALE", // SALE, PRODUCT, EXPENSE, STOCK, DEBT
    val logicMode: String = "ALL", // ALL (AND) | ANY (OR)
    val conditionsJson: String = "[]",
    val actionType: String = "FLAG_REVIEW", // FLAG_REVIEW, REQUIRE_APPROVAL, BLOCK_ACTION, ADD_TAG, NOTIFY_MANAGER
    val actionPayloadJson: String = "{}",
    val priority: Int = 100,
    val version: Int = 1,
    val enabled: Boolean = true,
    val effectiveFromEpochMs: Long = 0L,
    val effectiveUntilEpochMs: Long = 0L,
    val createdByUid: String = "",
    val createdByName: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "rule_execution_logs",
    indices = [
        Index(value = ["businessId", "ruleId", "executedEpochMs"]),
        Index(value = ["businessId", "executedEpochMs"])
    ]
)
data class RuleExecutionLogEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val ruleId: String,
    val ruleName: String,
    val ruleVersion: Int,
    val isDryRun: Boolean,
    val matched: Boolean,
    val targetRef: String = "",
    val actionType: String = "",
    val summary: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val executedEpochMs: Long = System.currentTimeMillis()
)

/**
 * Financial Period Lock table supporting Daily, Monthly, and Annual close cycles.
 * Once LOCKED/CLOSED, posting into the period is blocked unless reopened with authorization & reason.
 */
@Entity(
    tableName = "financial_periods",
    indices = [
        Index(value = ["businessId", "periodKey"], unique = true),
        Index(value = ["businessId", "status", "startEpochMs"])
    ]
)
data class FinancialPeriodEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val periodKey: String, // e.g. 2026-12, 2026-12-19, FY-2026
    val periodType: String = "MONTHLY", // DAILY, MONTHLY, ANNUAL
    val startEpochMs: Long,
    val endExclusiveEpochMs: Long,
    val status: String = "OPEN", // OPEN, UNDER_REVIEW, CLOSED, LOCKED, REOPENED
    val closedByUid: String = "",
    val closedByName: String = "",
    val closedEpochMs: Long = 0L,
    val reopenReason: String = "",
    val reopenedByUid: String = "",
    val reopenedByName: String = "",
    val reopenedEpochMs: Long = 0L,
    val closeSummaryJson: String = "{}",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "reconciliation_runs",
    indices = [
        Index(value = ["businessId", "periodId", "createdEpochMs"]),
        Index(value = ["businessId", "status"])
    ]
)
data class ReconciliationRunEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val periodId: String = "",
    val channel: String = "CASH_DRAWER", // CASH_DRAWER, MPESA, BANK, INVENTORY, RECEIVABLES
    val expectedMinor: Long = 0L,
    val actualMinor: Long = 0L,
    val discrepancyMinor: Long = 0L,
    val discrepancyCount: Int = 0,
    val status: String = "OPEN", // BALANCED, DISCREPANCY, RESOLVED
    val evidenceRef: String = "",
    val resolutionNote: String = "",
    val performedByUid: String = "",
    val performedByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

/**
 * Operational Exception Management queue for failed syncs, posting errors,
 * negative stock attempts, payment mismatches, and integrity alerts.
 */
@Entity(
    tableName = "operational_exceptions",
    indices = [
        Index(value = ["businessId", "status", "severity", "createdEpochMs"]),
        Index(value = ["businessId", "sourceModule"])
    ]
)
data class OperationalExceptionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val sourceModule: String = "SYSTEM", // SYNC, SALES, INVENTORY, PAYMENT, FINANCE, INTEGRITY
    val severity: String = "MEDIUM", // LOW, MEDIUM, HIGH, CRITICAL
    val status: String = "OPEN", // OPEN, ACKNOWLEDGED, RETRYING, RESOLVED, IGNORED
    val title: String,
    val rootCause: String = "",
    val affectedEntityType: String = "",
    val affectedEntityId: String = "",
    val retryEligible: Boolean = false,
    val retryCount: Int = 0,
    val assignedToUid: String = "",
    val assignedToName: String = "",
    val resolutionNote: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

/**
 * Multi-level Approval & Delegation queue with strict four-eyes separation of duties.
 */
@Entity(
    tableName = "approval_requests",
    indices = [
        Index(value = ["businessId", "status", "createdEpochMs"]),
        Index(value = ["businessId", "requestedByUid"]),
        Index(value = ["businessId", "assignedApproverUid"])
    ]
)
data class ApprovalRequestEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val requestType: String = "DISCOUNT_OVERRIDE", // DISCOUNT_OVERRIDE, EXPENSE_APPROVAL, PERIOD_REOPEN, BULK_PRICE, REFUND, STOCK_ADJUSTMENT
    val title: String,
    val description: String = "",
    val affectedEntityType: String = "",
    val affectedEntityId: String = "",
    val amountMinor: Long = 0L,
    val currency: String = "TZS",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED, CANCELLED
    val currentLevel: Int = 1,
    val requiredLevels: Int = 1,
    val requestedByUid: String,
    val requestedByName: String,
    val assignedApproverUid: String = "",
    val assignedApproverName: String = "",
    val delegatedFromUid: String = "",
    val delegatedFromName: String = "",
    val decisionByUid: String = "",
    val decisionByName: String = "",
    val decisionReason: String = "",
    val approvalHistoryJson: String = "[]",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

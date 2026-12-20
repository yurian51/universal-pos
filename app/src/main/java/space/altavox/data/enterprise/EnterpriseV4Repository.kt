package space.altavox.data.enterprise

import kotlinx.coroutines.flow.Flow
import space.altavox.data.local.ApprovalRequestEntity
import space.altavox.data.local.BusinessRuleEntity
import space.altavox.data.local.EnterpriseV4Dao
import space.altavox.data.local.FinancialPeriodEntity
import space.altavox.data.local.OperationalExceptionEntity
import space.altavox.data.local.ReconciliationRunEntity
import space.altavox.data.local.RuleExecutionLogEntity
import space.altavox.domain.enterprise.v4.ApprovalDecision
import space.altavox.domain.enterprise.v4.ApprovalStatus
import space.altavox.domain.enterprise.v4.ApprovalWorkflowEngine
import space.altavox.domain.enterprise.v4.BusinessRulesEngine
import space.altavox.domain.enterprise.v4.ExceptionStatus
import space.altavox.domain.enterprise.v4.FinancialPeriodStatus
import space.altavox.domain.enterprise.v4.PeriodCloseAndExceptionEngine
import space.altavox.domain.enterprise.v4.RuleCondition
import space.altavox.domain.enterprise.v4.RuleEvaluationOutcome
import java.util.UUID

/**
 * Tenant-scoped offline-first repository for Enterprise V4 Control Center.
 */
class EnterpriseV4Repository(private val dao: EnterpriseV4Dao) {

    // ── Business Rules ───────────────────────────────────────────────────
    fun observeRules(businessId: String): Flow<List<BusinessRuleEntity>> =
        dao.observeBusinessRules(businessId)

    fun observeRuleLogs(businessId: String): Flow<List<RuleExecutionLogEntity>> =
        dao.observeRuleExecutionLogs(businessId)

    suspend fun saveRule(
        businessId: String,
        name: String,
        description: String,
        scope: String,
        logicMode: String,
        conditions: List<RuleCondition>,
        actionType: String,
        priority: Int,
        actorUid: String,
        actorName: String,
        existingId: String? = null
    ): Result<BusinessRuleEntity> {
        if (businessId.isBlank()) return Result.failure(IllegalArgumentException("Active business is required."))
        if (name.trim().length < 3) return Result.failure(IllegalArgumentException("Rule name must be at least 3 characters."))
        if (conditions.isEmpty()) return Result.failure(IllegalArgumentException("At least one condition is required."))
        val existing = existingId?.let { dao.getBusinessRule(it, businessId) }
        val now = System.currentTimeMillis()
        val rule = BusinessRuleEntity(
            id = existing?.id ?: "br_${UUID.randomUUID()}",
            businessId = businessId,
            name = name.trim(),
            description = description.trim(),
            scope = scope.uppercase(),
            logicMode = if (logicMode.equals("ANY", true)) "ANY" else "ALL",
            conditionsJson = BusinessRulesEngine.encodeConditions(conditions),
            actionType = actionType.uppercase(),
            priority = priority.coerceIn(1, 999),
            version = (existing?.version ?: 0) + 1,
            enabled = existing?.enabled ?: true,
            createdByUid = existing?.createdByUid?.ifBlank { actorUid } ?: actorUid,
            createdByName = existing?.createdByName?.ifBlank { actorName } ?: actorName,
            updatedEpochMs = now
        )
        dao.upsertBusinessRule(rule)
        return Result.success(rule)
    }

    suspend fun toggleRule(businessId: String, ruleId: String, enabled: Boolean): Result<BusinessRuleEntity> {
        val current = dao.getBusinessRule(ruleId, businessId)
            ?: return Result.failure(IllegalStateException("Rule not found."))
        val updated = current.copy(enabled = enabled, updatedEpochMs = System.currentTimeMillis())
        dao.upsertBusinessRule(updated)
        return Result.success(updated)
    }

    suspend fun dryRunRule(
        businessId: String,
        ruleId: String,
        facts: Map<String, String>,
        targetRef: String,
        actorUid: String,
        actorName: String
    ): Result<RuleEvaluationOutcome> {
        val rule = dao.getBusinessRule(ruleId, businessId)
            ?: return Result.failure(IllegalStateException("Rule not found."))
        val now = System.currentTimeMillis()
        val outcome = BusinessRulesEngine.evaluateRule(rule, facts, now, ignoreEnabledForDryRun = true)
        dao.insertRuleExecutionLog(
            RuleExecutionLogEntity(
                id = "rlog_${UUID.randomUUID()}",
                businessId = businessId,
                ruleId = rule.id,
                ruleName = rule.name,
                ruleVersion = rule.version,
                isDryRun = true,
                matched = outcome.matched,
                targetRef = targetRef.trim().ifBlank { "DRY-RUN" },
                actionType = outcome.actionType.name,
                summary = outcome.summary,
                actorUid = actorUid,
                actorName = actorName,
                executedEpochMs = now
            )
        )
        return Result.success(outcome)
    }

    // ── Financial Periods & Reconciliation Runs ──────────────────────────
    fun observePeriods(businessId: String): Flow<List<FinancialPeriodEntity>> =
        dao.observeFinancialPeriods(businessId)

    fun observeReconciliationRuns(businessId: String): Flow<List<ReconciliationRunEntity>> =
        dao.observeReconciliationRuns(businessId)

    suspend fun createPeriod(
        businessId: String,
        periodKey: String,
        periodType: String,
        startEpochMs: Long,
        endExclusiveEpochMs: Long
    ): Result<FinancialPeriodEntity> {
        val cleanKey = periodKey.trim().uppercase()
        if (cleanKey.isBlank()) return Result.failure(IllegalArgumentException("Period key is required."))
        if (endExclusiveEpochMs <= startEpochMs) return Result.failure(IllegalArgumentException("End date must be after start date."))
        if (dao.getFinancialPeriodByKey(businessId, cleanKey) != null) {
            return Result.failure(IllegalStateException("Period '$cleanKey' already exists."))
        }
        val entity = FinancialPeriodEntity(
            id = "fp_${UUID.randomUUID()}",
            businessId = businessId,
            periodKey = cleanKey,
            periodType = periodType.uppercase().ifBlank { "MONTHLY" },
            startEpochMs = startEpochMs,
            endExclusiveEpochMs = endExclusiveEpochMs,
            status = FinancialPeriodStatus.OPEN.name
        )
        dao.upsertFinancialPeriod(entity)
        return Result.success(entity)
    }

    suspend fun transitionPeriod(
        businessId: String,
        periodId: String,
        targetStatus: FinancialPeriodStatus,
        actorUid: String,
        actorName: String,
        reason: String,
        hasReopenPermission: Boolean
    ): Result<FinancialPeriodEntity> {
        val current = dao.getFinancialPeriod(periodId, businessId)
            ?: return Result.failure(IllegalStateException("Financial period not found."))
        val err = PeriodCloseAndExceptionEngine.validatePeriodTransition(
            current = FinancialPeriodStatus.fromStored(current.status),
            target = targetStatus,
            reason = reason,
            hasReopenPermission = hasReopenPermission
        )
        if (err != null) return Result.failure(IllegalStateException(err))
        val now = System.currentTimeMillis()
        val updated = when (targetStatus) {
            FinancialPeriodStatus.CLOSED, FinancialPeriodStatus.LOCKED -> current.copy(
                status = targetStatus.name,
                closedByUid = actorUid,
                closedByName = actorName,
                closedEpochMs = now,
                updatedEpochMs = now
            )
            FinancialPeriodStatus.REOPENED -> current.copy(
                status = targetStatus.name,
                reopenReason = reason.trim(),
                reopenedByUid = actorUid,
                reopenedByName = actorName,
                reopenedEpochMs = now,
                updatedEpochMs = now
            )
            else -> current.copy(status = targetStatus.name, updatedEpochMs = now)
        }
        dao.upsertFinancialPeriod(updated)
        return Result.success(updated)
    }

    suspend fun recordReconciliationRun(
        businessId: String,
        branchId: String,
        periodId: String,
        channel: String,
        expectedMinor: Long,
        actualMinor: Long,
        discrepancyCount: Int,
        evidenceRef: String,
        note: String,
        actorUid: String,
        actorName: String
    ): Result<ReconciliationRunEntity> {
        val (diff, status) = PeriodCloseAndExceptionEngine.classifyReconciliationStatus(expectedMinor, actualMinor)
        val now = System.currentTimeMillis()
        val run = ReconciliationRunEntity(
            id = "recon_${UUID.randomUUID()}",
            businessId = businessId,
            branchId = branchId,
            periodId = periodId,
            channel = channel.uppercase().ifBlank { "CASH_DRAWER" },
            expectedMinor = expectedMinor,
            actualMinor = actualMinor,
            discrepancyMinor = diff,
            discrepancyCount = if (diff == 0L) 0 else discrepancyCount.coerceAtLeast(1),
            status = status,
            evidenceRef = evidenceRef.trim(),
            resolutionNote = note.trim(),
            performedByUid = actorUid,
            performedByName = actorName,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertReconciliationRun(run)
        return Result.success(run)
    }

    // ── Operational Exceptions ───────────────────────────────────────────
    fun observeExceptions(businessId: String): Flow<List<OperationalExceptionEntity>> =
        dao.observeExceptions(businessId)

    suspend fun logException(
        businessId: String,
        branchId: String,
        sourceModule: String,
        severity: String,
        title: String,
        rootCause: String,
        affectedEntityType: String = "",
        affectedEntityId: String = "",
        retryEligible: Boolean = false
    ): Result<OperationalExceptionEntity> {
        if (title.trim().length < 3) return Result.failure(IllegalArgumentException("Exception title is required."))
        val now = System.currentTimeMillis()
        val ex = OperationalExceptionEntity(
            id = "exc_${UUID.randomUUID()}",
            businessId = businessId,
            branchId = branchId,
            sourceModule = sourceModule.uppercase().ifBlank { "SYSTEM" },
            severity = severity.uppercase().ifBlank { "MEDIUM" },
            status = ExceptionStatus.OPEN.name,
            title = title.trim(),
            rootCause = rootCause.trim(),
            affectedEntityType = affectedEntityType.trim(),
            affectedEntityId = affectedEntityId.trim(),
            retryEligible = retryEligible,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertException(ex)
        return Result.success(ex)
    }

    suspend fun transitionException(
        businessId: String,
        exceptionId: String,
        target: ExceptionStatus,
        ownerUid: String,
        ownerName: String,
        note: String
    ): Result<OperationalExceptionEntity> {
        val current = dao.getException(exceptionId, businessId)
            ?: return Result.failure(IllegalStateException("Exception not found."))
        val err = PeriodCloseAndExceptionEngine.validateExceptionTransition(
            current = ExceptionStatus.fromStored(current.status),
            target = target,
            retryEligible = current.retryEligible,
            note = note
        )
        if (err != null) return Result.failure(IllegalStateException(err))
        val updated = current.copy(
            status = target.name,
            retryCount = if (target == ExceptionStatus.RETRYING) current.retryCount + 1 else current.retryCount,
            assignedToUid = ownerUid.ifBlank { current.assignedToUid },
            assignedToName = ownerName.ifBlank { current.assignedToName },
            resolutionNote = note.trim().ifBlank { current.resolutionNote },
            updatedEpochMs = System.currentTimeMillis()
        )
        dao.upsertException(updated)
        return Result.success(updated)
    }

    // ── Multi-Level Approvals & Delegation ───────────────────────────────
    fun observeApprovals(businessId: String): Flow<List<ApprovalRequestEntity>> =
        dao.observeApprovalRequests(businessId)

    suspend fun submitApprovalRequest(
        businessId: String,
        branchId: String,
        requestType: String,
        title: String,
        description: String,
        amountMinor: Long,
        currency: String,
        requestedByUid: String,
        requestedByName: String,
        affectedEntityType: String = "",
        affectedEntityId: String = ""
    ): Result<ApprovalRequestEntity> {
        if (title.trim().length < 3) return Result.failure(IllegalArgumentException("Request title is required."))
        if (requestedByUid.isBlank()) return Result.failure(IllegalArgumentException("Requester identity is required."))
        val levels = ApprovalWorkflowEngine.requiredLevelsForAmount(amountMinor.coerceAtLeast(0L))
        val now = System.currentTimeMillis()
        val req = ApprovalRequestEntity(
            id = "apr_${UUID.randomUUID()}",
            businessId = businessId,
            branchId = branchId,
            requestType = requestType.uppercase().ifBlank { "DISCOUNT_OVERRIDE" },
            title = title.trim(),
            description = description.trim(),
            affectedEntityType = affectedEntityType.trim(),
            affectedEntityId = affectedEntityId.trim(),
            amountMinor = amountMinor.coerceAtLeast(0L),
            currency = currency.ifBlank { "TZS" },
            status = ApprovalStatus.PENDING.name,
            currentLevel = 1,
            requiredLevels = levels,
            requestedByUid = requestedByUid,
            requestedByName = requestedByName.ifBlank { "Staff" },
            approvalHistoryJson = ApprovalWorkflowEngine.appendHistoryJson(
                "[]", "SUBMITTED", requestedByUid, requestedByName, description, 1, now
            ),
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertApprovalRequest(req)
        return Result.success(req)
    }

    suspend fun processApprovalDecision(
        businessId: String,
        requestId: String,
        decision: ApprovalDecision,
        actorUid: String,
        actorName: String,
        actorCanApprove: Boolean,
        reason: String,
        delegateTargetUid: String = "",
        delegateTargetName: String = ""
    ): Result<ApprovalRequestEntity> {
        val current = dao.getApprovalRequest(requestId, businessId)
            ?: return Result.failure(IllegalStateException("Approval request not found."))
        val err = ApprovalWorkflowEngine.validateDecision(
            request = current,
            decision = decision,
            actorUid = actorUid,
            actorCanApprove = actorCanApprove,
            reason = reason,
            delegateTargetUid = delegateTargetUid,
            delegateTargetName = delegateTargetName
        )
        if (err != null) return Result.failure(IllegalStateException(err))

        val now = System.currentTimeMillis()
        val updated = when (decision) {
            ApprovalDecision.APPROVE -> {
                val isFinal = current.currentLevel >= current.requiredLevels
                current.copy(
                    status = if (isFinal) ApprovalStatus.APPROVED.name else ApprovalStatus.PENDING.name,
                    currentLevel = if (isFinal) current.currentLevel else current.currentLevel + 1,
                    decisionByUid = actorUid,
                    decisionByName = actorName,
                    decisionReason = reason.trim().ifBlank { "Approved" },
                    approvalHistoryJson = ApprovalWorkflowEngine.appendHistoryJson(
                        current.approvalHistoryJson,
                        if (isFinal) "APPROVED_FINAL" else "APPROVED_LEVEL_${current.currentLevel}",
                        actorUid, actorName, reason, current.currentLevel, now
                    ),
                    updatedEpochMs = now
                )
            }
            ApprovalDecision.REJECT -> current.copy(
                status = ApprovalStatus.REJECTED.name,
                decisionByUid = actorUid,
                decisionByName = actorName,
                decisionReason = reason.trim(),
                approvalHistoryJson = ApprovalWorkflowEngine.appendHistoryJson(
                    current.approvalHistoryJson, "REJECTED", actorUid, actorName, reason, current.currentLevel, now
                ),
                updatedEpochMs = now
            )
            ApprovalDecision.DELEGATE -> current.copy(
                assignedApproverUid = delegateTargetUid,
                assignedApproverName = delegateTargetName,
                delegatedFromUid = actorUid,
                delegatedFromName = actorName,
                approvalHistoryJson = ApprovalWorkflowEngine.appendHistoryJson(
                    current.approvalHistoryJson,
                    "DELEGATED_TO_$delegateTargetName",
                    actorUid, actorName, reason, current.currentLevel, now
                ),
                updatedEpochMs = now
            )
        }
        dao.upsertApprovalRequest(updated)
        return Result.success(updated)
    }
}

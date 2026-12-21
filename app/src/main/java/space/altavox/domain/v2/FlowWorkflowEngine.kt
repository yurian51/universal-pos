package space.altavox.domain.v2

import java.util.UUID

enum class FlowExecutionStatus {
    CONDITION_NOT_MET,
    PENDING_APPROVAL,
    COMPLETED,
    DUPLICATE_SKIPPED,
    RETRY_SCHEDULED,
    DEAD_LETTER
}

data class FlowWorkflowDefinition(
    val workflowId: String,
    val businessId: String,
    val version: Int = 1,
    val name: String,
    val triggerEvent: String,
    val minThresholdMinor: Long = 0L,
    val actionType: String, // ALERT_ONLY, DRAFT_PO, QUEUE_SMS_REVIEW
    val requiresApproval: Boolean = false,
    val maxRetries: Int = 3,
    val enabled: Boolean = true
)

data class FlowTriggerContext(
    val eventId: String,
    val businessId: String,
    val eventType: String,
    val metricValueMinor: Long = 0L,
    val payloadSummary: String = ""
)

data class FlowExecutionRecord(
    val executionId: String,
    val idempotencyKey: String,
    val workflowId: String,
    val workflowVersion: Int,
    val businessId: String,
    val eventId: String,
    val status: FlowExecutionStatus,
    val attempts: Int,
    val nextRetryEpochMs: Long? = null,
    val lastError: String = "",
    val summary: String = "",
    val executedEpochMs: Long
)

/**
 * Phase 5: Universal Flow versioned automation engine with strict idempotency keys,
 * human approval gating, bounded exponential retry backoff, dead-letter queue (DLQ),
 * and safe manual replay.
 */
object FlowWorkflowEngine {

    private val FORBIDDEN_AUTO_ACTIONS = setOf("TRANSFER_MONEY", "AUTO_REFUND", "DELETE_LEDGER")

    fun buildIdempotencyKey(workflow: FlowWorkflowDefinition, eventId: String): String =
        "${workflow.businessId.trim()}:${workflow.workflowId.trim()}:v${workflow.version}:${eventId.trim()}"

    fun execute(
        workflow: FlowWorkflowDefinition,
        context: FlowTriggerContext,
        seenIdempotencyKeys: MutableSet<String>,
        actionSucceeded: Boolean = true,
        errorMessage: String = "",
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlowExecutionRecord {
        require(workflow.businessId == context.businessId) { "Cross-tenant workflow execution blocked." }
        require(workflow.actionType.uppercase() !in FORBIDDEN_AUTO_ACTIONS) {
            "Autonomous financial mutation ${workflow.actionType} is prohibited."
        }

        val idemKey = buildIdempotencyKey(workflow, context.eventId)
        if (!workflow.enabled) {
            return FlowExecutionRecord(
                executionId = newId(),
                idempotencyKey = idemKey,
                workflowId = workflow.workflowId,
                workflowVersion = workflow.version,
                businessId = workflow.businessId,
                eventId = context.eventId,
                status = FlowExecutionStatus.CONDITION_NOT_MET,
                attempts = 0,
                summary = "Workflow disabled.",
                executedEpochMs = nowEpochMs
            )
        }

        if (idemKey in seenIdempotencyKeys) {
            return FlowExecutionRecord(
                executionId = newId(),
                idempotencyKey = idemKey,
                workflowId = workflow.workflowId,
                workflowVersion = workflow.version,
                businessId = workflow.businessId,
                eventId = context.eventId,
                status = FlowExecutionStatus.DUPLICATE_SKIPPED,
                attempts = 0,
                summary = "Duplicate execution prevented by idempotency key.",
                executedEpochMs = nowEpochMs
            )
        }

        if (!workflow.triggerEvent.equals(context.eventType, ignoreCase = true) ||
            context.metricValueMinor < workflow.minThresholdMinor
        ) {
            return FlowExecutionRecord(
                executionId = newId(),
                idempotencyKey = idemKey,
                workflowId = workflow.workflowId,
                workflowVersion = workflow.version,
                businessId = workflow.businessId,
                eventId = context.eventId,
                status = FlowExecutionStatus.CONDITION_NOT_MET,
                attempts = 1,
                summary = "Trigger or threshold condition not met.",
                executedEpochMs = nowEpochMs
            )
        }

        if (workflow.requiresApproval) {
            seenIdempotencyKeys.add(idemKey)
            return FlowExecutionRecord(
                executionId = newId(),
                idempotencyKey = idemKey,
                workflowId = workflow.workflowId,
                workflowVersion = workflow.version,
                businessId = workflow.businessId,
                eventId = context.eventId,
                status = FlowExecutionStatus.PENDING_APPROVAL,
                attempts = 1,
                summary = "Awaiting manager approval for ${workflow.actionType}.",
                executedEpochMs = nowEpochMs
            )
        }

        return if (actionSucceeded) {
            seenIdempotencyKeys.add(idemKey)
            FlowExecutionRecord(
                executionId = newId(),
                idempotencyKey = idemKey,
                workflowId = workflow.workflowId,
                workflowVersion = workflow.version,
                businessId = workflow.businessId,
                eventId = context.eventId,
                status = FlowExecutionStatus.COMPLETED,
                attempts = 1,
                summary = "Executed ${workflow.actionType}: ${context.payloadSummary}",
                executedEpochMs = nowEpochMs
            )
        } else {
            val nextBackoffMs = 30_000L
            FlowExecutionRecord(
                executionId = newId(),
                idempotencyKey = idemKey,
                workflowId = workflow.workflowId,
                workflowVersion = workflow.version,
                businessId = workflow.businessId,
                eventId = context.eventId,
                status = if (workflow.maxRetries <= 1) FlowExecutionStatus.DEAD_LETTER else FlowExecutionStatus.RETRY_SCHEDULED,
                attempts = 1,
                nextRetryEpochMs = if (workflow.maxRetries <= 1) null else nowEpochMs + nextBackoffMs,
                lastError = errorMessage.ifBlank { "Transient action failure" },
                summary = "Action failed; scheduled for retry.",
                executedEpochMs = nowEpochMs
            )
        }
    }

    fun recordRetryOutcome(
        previous: FlowExecutionRecord,
        maxRetries: Int,
        succeeded: Boolean,
        errorMessage: String = "",
        seenIdempotencyKeys: MutableSet<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlowExecutionRecord {
        if (previous.status == FlowExecutionStatus.COMPLETED || previous.status == FlowExecutionStatus.DUPLICATE_SKIPPED) {
            return previous
        }
        val nextAttempt = previous.attempts + 1
        return if (succeeded) {
            seenIdempotencyKeys.add(previous.idempotencyKey)
            previous.copy(
                status = FlowExecutionStatus.COMPLETED,
                attempts = nextAttempt,
                nextRetryEpochMs = null,
                lastError = "",
                summary = "Completed on attempt #$nextAttempt.",
                executedEpochMs = nowEpochMs
            )
        } else if (nextAttempt >= maxRetries.coerceAtLeast(1)) {
            previous.copy(
                status = FlowExecutionStatus.DEAD_LETTER,
                attempts = nextAttempt,
                nextRetryEpochMs = null,
                lastError = errorMessage.ifBlank { "Exceeded max retries ($maxRetries)" },
                summary = "Moved to Dead-Letter Queue after $nextAttempt attempt(s).",
                executedEpochMs = nowEpochMs
            )
        } else {
            val backoffMs = (30_000L shl (nextAttempt - 1).coerceAtMost(6))
            previous.copy(
                status = FlowExecutionStatus.RETRY_SCHEDULED,
                attempts = nextAttempt,
                nextRetryEpochMs = nowEpochMs + backoffMs,
                lastError = errorMessage.ifBlank { "Retry failure #$nextAttempt" },
                summary = "Retry scheduled (+${backoffMs / 1000}s).",
                executedEpochMs = nowEpochMs
            )
        }
    }

    fun replayDeadLetter(
        record: FlowExecutionRecord,
        seenIdempotencyKeys: MutableSet<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): FlowExecutionRecord {
        require(record.status == FlowExecutionStatus.DEAD_LETTER) {
            "Only DEAD_LETTER records can be manually replayed."
        }
        if (record.idempotencyKey in seenIdempotencyKeys) {
            return record.copy(
                status = FlowExecutionStatus.DUPLICATE_SKIPPED,
                summary = "Manual replay skipped — already completed.",
                executedEpochMs = nowEpochMs
            )
        }
        seenIdempotencyKeys.add(record.idempotencyKey)
        return record.copy(
            status = FlowExecutionStatus.COMPLETED,
            attempts = record.attempts + 1,
            nextRetryEpochMs = null,
            lastError = "",
            summary = "Manually replayed from DLQ.",
            executedEpochMs = nowEpochMs
        )
    }

    private fun newId(): String = "flw_${UUID.randomUUID().toString().replace("-", "").take(12)}"
}

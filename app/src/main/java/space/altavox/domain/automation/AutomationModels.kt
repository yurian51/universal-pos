package space.altavox.domain.automation

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

object AutomationEventTypes {
    const val SALE_COMPLETED = "sale.completed"
    const val SALE_QUEUED_OFFLINE = "sale.queued_offline"
    const val INVOICE_GENERATED = "invoice.generated"
    const val RECEIPT_DELIVERED = "receipt.delivered"
    const val SHIFT_CLOSED = "shift.closed"
    const val PAYMENT_INITIATED = "payment.initiated"
    const val PAYMENT_CONFIRMED = "payment.confirmed"
    const val PAYMENT_FAILED = "payment.failed"
    const val PAYMENT_TIMEOUT = "payment.timeout"
    const val INVENTORY_LOW_STOCK = "inventory.low_stock"
    const val INVENTORY_EXPIRED = "inventory.expired"
    const val INVENTORY_ADJUSTED = "inventory.adjusted"
    const val INVENTORY_TRANSFERRED = "inventory.transferred"
    const val PURCHASE_APPROVAL_REQUESTED = "purchase.approval_requested"
    const val CUSTOMER_REGISTERED = "customer.registered"
    const val CUSTOMER_LOYALTY_UPDATED = "customer.loyalty_updated"
    const val REFUND_REQUESTED = "refund.requested"
    const val REFUND_APPROVED = "refund.approved"
    const val JOURNAL_GENERATED = "accounting.journal_generated"
    const val EXPENSE_APPROVAL_REQUESTED = "accounting.expense_approval_requested"
    const val LANGUAGE_TRANSLATION_MISSING = "language.translation_missing"
    const val LANGUAGE_PACK_PUBLISHED = "language.pack_published"
    const val COUNTRY_ONBOARDED = "country.onboarded"
    const val WORKFLOW_FAILED = "workflow.failed"
    const val SYSTEM_HEALTH_DEGRADED = "system.health_degraded"
}

data class PosDomainEvent(
    val eventId: String = "evt_${UUID.randomUUID().toString().replace("-", "").take(16)}",
    val eventType: String,
    val organizationId: String,
    val branchId: String = "",
    val timestampIso: String = utcNowIso(),
    val epochMs: Long = System.currentTimeMillis(),
    val schemaVersion: String = "1.0.0",
    val correlationId: String,
    val idempotencyKey: String,
    val entityType: String,
    val entityId: String,
    val minimalPayload: Map<String, String> = emptyMap()
) {
    fun toEnvelopeJson(): String {
        val redacted = AutomationSecurity.redactPayload(minimalPayload)
        val payloadObj = JSONObject()
        redacted.forEach { (k, v) -> payloadObj.put(k, v) }
        return JSONObject().apply {
            put("eventId", eventId)
            put("eventType", eventType)
            put("organizationId", organizationId)
            put("branchId", branchId)
            put("timestamp", timestampIso)
            put("epochMs", epochMs)
            put("schemaVersion", schemaVersion)
            put("correlationId", correlationId)
            put("idempotencyKey", idempotencyKey)
            put("entityType", entityType)
            put("entityId", entityId)
            put("payload", payloadObj)
        }.toString()
    }

    companion object {
        fun utcNowIso(epochMs: Long = System.currentTimeMillis()): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date(epochMs))
        }
    }
}

enum class N8nDeploymentMode(val label: String) {
    SELF_HOSTED("Self-Hosted Docker / VM"),
    N8N_CLOUD("n8n Cloud")
}

enum class N8nWebhookEnvironment(val pathSegment: String, val label: String) {
    TEST("webhook-test", "Test Webhook"),
    PRODUCTION("webhook", "Production Webhook")
}

data class N8nConnectionConfig(
    val organizationId: String = "",
    val mode: N8nDeploymentMode = N8nDeploymentMode.SELF_HOSTED,
    val baseUrl: String = "",
    val allowInsecureLocalHttp: Boolean = false,
    val webhookEnvironment: N8nWebhookEnvironment = N8nWebhookEnvironment.PRODUCTION,
    val requestTimeoutMs: Int = 15_000,
    val maxRetries: Int = 5,
    val executionRetentionDays: Int = 30,
    val hasEncryptedApiKey: Boolean = false,
    val hasEncryptedWebhookSecret: Boolean = false,
    val lastVerifiedEpochMs: Long? = null,
    val lastConnectionMessage: String = "Not configured",
    val isConnected: Boolean = false
)

data class N8nWorkflowSummary(
    val id: String,
    val organizationId: String,
    val name: String,
    val active: Boolean,
    val triggerType: String,
    val nodesCount: Int,
    val nodeNames: List<String> = emptyList(),
    val versionId: String = "v1",
    val tags: List<String> = emptyList(),
    val updatedAtIso: String = "",
    val rawJson: String = ""
)

data class N8nExecutionRecord(
    val executionId: String,
    val workflowId: String,
    val workflowName: String,
    val organizationId: String,
    val correlationId: String = "",
    val status: String, // success, error, running, waiting
    val mode: String, // webhook, trigger, manual, retry
    val startedAtIso: String,
    val stoppedAtIso: String = "",
    val durationMs: Long = 0L,
    val errorMessage: String = "",
    val retryCount: Int = 0
)

data class N8nWebhookEndpoint(
    val id: String,
    val organizationId: String,
    val workflowId: String,
    val workflowName: String,
    val eventType: String,
    val pathSlug: String,
    val environment: N8nWebhookEnvironment,
    val requiresHmacSignature: Boolean = true,
    val lastHttpStatus: Int? = null,
    val lastDispatchedAtIso: String = ""
)

data class N8nApprovalRequest(
    val id: String,
    val organizationId: String,
    val branchId: String,
    val category: String, // REFUND, PURCHASE_ORDER, EXPENSE, TRANSLATION_PUBLISH
    val entityId: String,
    val summary: String,
    val requestedByUid: String,
    val requestedByName: String,
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val reviewedByUid: String = "",
    val decisionNote: String = "",
    val createdAtIso: String = PosDomainEvent.utcNowIso()
)

data class N8nWorkflowVersion(
    val versionId: String,
    val workflowId: String,
    val organizationId: String,
    val versionNumber: Int,
    val summary: String,
    val changedByUid: String,
    val createdAtIso: String,
    val workflowJson: String
)

data class AutomationAuditEntry(
    val id: String,
    val organizationId: String,
    val actorUid: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val outcome: String,
    val redactedDetails: String,
    val timestampIso: String = PosDomainEvent.utcNowIso()
)

data class AutomationAnalyticsSummary(
    val totalWorkflows: Int = 0,
    val activeWorkflows: Int = 0,
    val pausedWorkflows: Int = 0,
    val totalExecutions: Int = 0,
    val succeededExecutions: Int = 0,
    val failedExecutions: Int = 0,
    val pendingOutboxCount: Int = 0,
    val deadLetterCount: Int = 0,
    val pendingApprovalsCount: Int = 0,
    val successRatePct: Double? = null
)

data class N8nTemplateSpec(
    val id: String,
    val code: String,
    val name: String,
    val domain: String,
    val eventType: String,
    val triggerType: String,
    val retryStrategy: String,
    val securityRequirement: String,
    val outputContract: String,
    val setupNotes: String,
    val testScenario: String,
    val workflowJson: String
)

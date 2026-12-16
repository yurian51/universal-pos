package space.altavox.data.automation

import android.content.Context
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.OutboxEventDao
import space.altavox.data.local.OutboxEventEntity
import space.altavox.data.local.ProcessedPaymentCallbackDao
import space.altavox.data.security.AndroidKeystoreVault
import space.altavox.domain.automation.AutomationAnalyticsSummary
import space.altavox.domain.automation.AutomationAuditEntry
import space.altavox.domain.automation.AutomationEventTypes
import space.altavox.domain.automation.AutomationRateLimiter
import space.altavox.domain.automation.AutomationSecurity
import space.altavox.domain.automation.CountryComplianceProfile
import space.altavox.domain.automation.MultiCountryAutomationEngine
import space.altavox.domain.automation.N8nApprovalRequest
import space.altavox.domain.automation.N8nConnectionConfig
import space.altavox.domain.automation.N8nDeploymentMode
import space.altavox.domain.automation.N8nExecutionRecord
import space.altavox.domain.automation.N8nWebhookEndpoint
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.automation.N8nWorkflowSummary
import space.altavox.domain.automation.N8nWorkflowTemplateCatalog
import space.altavox.domain.automation.N8nWorkflowVersion
import space.altavox.domain.automation.PosDomainEvent
import space.altavox.domain.finance.CallbackVerificationOutcome
import space.altavox.domain.finance.PaymentCallbackEnvelope
import space.altavox.domain.finance.PaymentProviderConfig
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.finance.PaymentWebhookVerificationEngine
import space.altavox.domain.i18n.GlobalLocalizationEngine
import space.altavox.domain.i18n.LanguagePackManifest
import space.altavox.domain.i18n.LocalizationGovernancePolicy
import space.altavox.domain.i18n.TranslationAuditEntry
import space.altavox.domain.i18n.TranslationGapReport
import space.altavox.domain.i18n.TranslationTask
import space.altavox.domain.i18n.TranslationTaskStatus
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosLocalization
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RolePermissionMatrix
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class OutboxFlushResult(
    val deliveredCount: Int,
    val retriedCount: Int,
    val deadLetteredCount: Int,
    val skippedOfflineOrRateLimit: Int
)

@Singleton
class N8nAutomationRepository(
    private val context: Context,
    private val outboxEventDao: OutboxEventDao,
    private val apiClient: N8nApiClient = N8nApiClient(),
    private val rateLimiter: AutomationRateLimiter = AutomationRateLimiter(maxRequestsPerWindow = 120),
    private val processedPaymentCallbackDao: ProcessedPaymentCallbackDao? = null
) {
    @Inject
    constructor(
        context: Context,
        outboxEventDao: OutboxEventDao,
        apiClient: N8nApiClient,
        processedPaymentCallbackDao: ProcessedPaymentCallbackDao
    ) : this(
        context = context,
        outboxEventDao = outboxEventDao,
        apiClient = apiClient,
        rateLimiter = AutomationRateLimiter(maxRequestsPerWindow = 120),
        processedPaymentCallbackDao = processedPaymentCallbackDao
    )

    private val callbackIdempotencyStore =
        processedPaymentCallbackDao?.let { RoomPaymentCallbackIdempotencyStore(it) }

    private val encryptedSecretsByTenant = ConcurrentHashMap<String, MutableMap<String, String>>()
    private val connectionConfigs = ConcurrentHashMap<String, N8nConnectionConfig>()
    private val workflowsByTenant = ConcurrentHashMap<String, MutableList<N8nWorkflowSummary>>()
    private val executionsByTenant = ConcurrentHashMap<String, MutableList<N8nExecutionRecord>>()
    private val versionsByTenant = ConcurrentHashMap<String, MutableList<N8nWorkflowVersion>>()
    private val approvalsByTenant = ConcurrentHashMap<String, MutableList<N8nApprovalRequest>>()
    private val auditLogsByTenant = ConcurrentHashMap<String, MutableList<AutomationAuditEntry>>()
    private val translationTasksByTenant = ConcurrentHashMap<String, MutableList<TranslationTask>>()
    private val translationAuditsByTenant = ConcurrentHashMap<String, MutableList<TranslationAuditEntry>>()
    private val languagePacksByTenant = ConcurrentHashMap<String, MutableMap<String, LanguagePackManifest>>()
    private val localizationPolicyByTenant = ConcurrentHashMap<String, LocalizationGovernancePolicy>()
    private val paymentConfigsByTenant = ConcurrentHashMap<String, MutableMap<PaymentProviderType, PaymentProviderConfig>>()
    private val countryProfilesByTenant = ConcurrentHashMap<String, CountryComplianceProfile>()
    private val configStore = AutomationConfigStore(context.applicationContext ?: context)
    private val loadedConfigTenants = ConcurrentHashMap.newKeySet<String>()

    private val _stateVersion = MutableStateFlow(0L)
    val stateVersion: StateFlow<Long> = _stateVersion.asStateFlow()

    private fun bump() {
        _stateVersion.update { it + 1L }
    }

    private fun requirePermission(
        actor: BusinessMember?,
        permission: PosPermission,
        organizationId: String,
        action: String
    ): Result<Unit> {
        if (organizationId.isBlank()) {
            return Result.failure(IllegalArgumentException("Organization ID is required"))
        }
        if (actor != null && actor.businessId.isNotBlank() && actor.businessId != organizationId) {
            recordAudit(
                organizationId = organizationId,
                actorUid = actor.userId,
                action = action,
                targetType = "TENANT_ISOLATION",
                targetId = organizationId,
                outcome = "BLOCKED",
                details = "Cross-tenant access denied for ${actor.userId}"
            )
            return Result.failure(SecurityException("Cross-tenant access blocked for organization $organizationId"))
        }
        if (!RolePermissionMatrix.hasPermission(actor, permission)) {
            recordAudit(
                organizationId = organizationId,
                actorUid = actor?.userId ?: "anonymous",
                action = action,
                targetType = "RBAC_GUARD",
                targetId = permission.name,
                outcome = "DENIED",
                details = "Missing permission ${permission.name}"
            )
            return Result.failure(SecurityException("Permission denied: ${permission.label}"))
        }
        return Result.success(Unit)
    }

    private fun secretsFile(orgId: String): File =
        File(context.filesDir, "n8n_vault_${AutomationConfigStore.sanitizeOrgId(orgId)}.enc")

    private fun ensureTenantConfigsLoaded(orgId: String) {
        if (orgId.isBlank() || !loadedConfigTenants.add(orgId)) return
        val persisted = configStore.load(orgId) ?: return
        persisted.connectionConfig?.let { saved ->
            val hasKey = loadSecret(orgId, "n8n_api_key").isNotBlank()
            val hasSecret = loadSecret(orgId, "n8n_webhook_secret").isNotBlank()
            connectionConfigs.putIfAbsent(
                orgId,
                saved.copy(
                    organizationId = orgId,
                    hasEncryptedApiKey = hasKey,
                    hasEncryptedWebhookSecret = hasSecret
                )
            )
        }
        if (persisted.paymentConfigs.isNotEmpty()) {
            val map = paymentConfigsByTenant.getOrPut(orgId) { ConcurrentHashMap() }
            persisted.paymentConfigs.forEach { (provider, saved) ->
                val hasCreds = saved.hasEncryptedCredentials ||
                    loadSecret(orgId, "pay_secret_${provider.name}").isNotBlank()
                map.putIfAbsent(
                    provider,
                    saved.copy(organizationId = orgId, hasEncryptedCredentials = hasCreds)
                )
            }
        }
        persisted.countryCode?.let { code ->
            countryProfilesByTenant.putIfAbsent(orgId, MultiCountryAutomationEngine.profileFor(code))
        }
    }

    private fun persistTenantConfig(orgId: String): Result<Unit> =
        configStore.save(
            orgId = orgId,
            connectionConfig = connectionConfigs[orgId],
            paymentConfigs = paymentConfigsByTenant[orgId]?.toMap().orEmpty(),
            countryCode = countryProfilesByTenant[orgId]?.countryCode
        )

    /**
     * Persist encrypted secrets before reporting success. A failed disk write must
     * never leave the UI claiming credentials were saved when they exist only in RAM.
     */
    private fun saveSecret(orgId: String, key: String, plaintext: String): Result<Unit> = runCatching {
        val trimmed = plaintext.trim()
        require(trimmed.isNotEmpty()) { "Secret cannot be blank" }
        val map = encryptedSecretsByTenant.getOrPut(orgId) { ConcurrentHashMap() }
        val updated = map.toMutableMap()
        updated[key] = AndroidKeystoreVault.encrypt(trimmed)

        val obj = JSONObject()
        updated.forEach { (k, v) -> obj.put(k, v) }
        val target = secretsFile(orgId)
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(obj.toString())
        if (!temp.renameTo(target)) {
            target.writeText(obj.toString())
            if (temp.exists()) temp.delete()
        }
        map.clear()
        map.putAll(updated)
    }

    internal fun loadSecret(orgId: String, key: String): String {
        val map = encryptedSecretsByTenant.getOrPut(orgId) {
            val loaded = ConcurrentHashMap<String, String>()
            runCatching {
                val f = secretsFile(orgId)
                if (f.exists()) {
                    val obj = JSONObject(f.readText())
                    obj.keys().forEach { k -> loaded[k] = obj.getString(k) }
                }
            }
            loaded
        }
        val sealed = map[key] ?: return ""
        return runCatching { AndroidKeystoreVault.decrypt(sealed) }.getOrDefault("")
    }

    fun getConnectionConfig(orgId: String): N8nConnectionConfig {
        ensureTenantConfigsLoaded(orgId)
        val existing = connectionConfigs[orgId]
        if (existing != null) return existing
        val hasKey = loadSecret(orgId, "n8n_api_key").isNotBlank()
        val hasSecret = loadSecret(orgId, "n8n_webhook_secret").isNotBlank()
        return N8nConnectionConfig(
            organizationId = orgId,
            hasEncryptedApiKey = hasKey,
            hasEncryptedWebhookSecret = hasSecret
        ).also { connectionConfigs[orgId] = it }
    }

    fun configureAndSaveConnection(
        actor: BusinessMember?,
        orgId: String,
        mode: N8nDeploymentMode,
        baseUrl: String,
        allowInsecureLocalHttp: Boolean,
        webhookEnvironment: N8nWebhookEnvironment,
        apiKey: String,
        webhookSecret: String,
        maxRetries: Int = 5,
        retentionDays: Int = 30
    ): Result<N8nConnectionConfig> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "CONFIGURE_N8N")
            .onFailure { return Result.failure(it) }
        val validatedUrl = AutomationSecurity.validateEndpointUrl(baseUrl, allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        if (apiKey.isNotBlank()) {
            saveSecret(orgId, "n8n_api_key", apiKey).onFailure { return Result.failure(it) }
        }
        if (webhookSecret.isNotBlank()) {
            saveSecret(orgId, "n8n_webhook_secret", webhookSecret).onFailure { return Result.failure(it) }
        }
        val hasKey = loadSecret(orgId, "n8n_api_key").isNotBlank()
        val hasSecret = loadSecret(orgId, "n8n_webhook_secret").isNotBlank()
        val current = getConnectionConfig(orgId)
        val updated = current.copy(
            organizationId = orgId,
            mode = mode,
            baseUrl = validatedUrl,
            allowInsecureLocalHttp = allowInsecureLocalHttp,
            webhookEnvironment = webhookEnvironment,
            maxRetries = maxRetries.coerceIn(1, 10),
            executionRetentionDays = retentionDays.coerceIn(1, 365),
            hasEncryptedApiKey = hasKey,
            hasEncryptedWebhookSecret = hasSecret
        )
        val previous = connectionConfigs[orgId]
        connectionConfigs[orgId] = updated
        persistTenantConfig(orgId).onFailure { err ->
            if (previous != null) connectionConfigs[orgId] = previous else connectionConfigs.remove(orgId)
            return Result.failure(err)
        }
        recordAudit(orgId, actor?.userId ?: "", "CONFIGURE_N8N", "CONNECTION", validatedUrl, "SAVED", "Mode=$mode, TLS=${validatedUrl.startsWith("https://")}")
        bump()
        return Result.success(updated)
    }

    suspend fun testConnectionAndSync(actor: BusinessMember?, orgId: String): Result<String> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "TEST_N8N_CONNECTION")
            .onFailure { return Result.failure(it) }
        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        val check = apiClient.testConnection(config, apiKey)
        check.onSuccess { msg ->
            connectionConfigs[orgId] = config.copy(
                isConnected = true,
                lastVerifiedEpochMs = System.currentTimeMillis(),
                lastConnectionMessage = msg
            )
            persistTenantConfig(orgId)
            apiClient.listWorkflows(config, apiKey).onSuccess { list ->
                workflowsByTenant[orgId] = list.toMutableList()
            }
            apiClient.listExecutions(config, apiKey).onSuccess { execs ->
                executionsByTenant[orgId] = execs.toMutableList()
            }
            recordAudit(orgId, actor?.userId ?: "", "TEST_N8N_CONNECTION", "CONNECTION", config.baseUrl, "CONNECTED", msg)
        }.onFailure { err ->
            connectionConfigs[orgId] = config.copy(
                isConnected = false,
                lastConnectionMessage = err.message ?: "Connection failed"
            )
            persistTenantConfig(orgId)
            recordAudit(orgId, actor?.userId ?: "", "TEST_N8N_CONNECTION", "CONNECTION", config.baseUrl, "FAILED", err.message ?: "Error")
        }
        bump()
        return check
    }

    suspend fun refreshFromN8n(orgId: String): Result<Unit> {
        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        if (config.baseUrl.isBlank() || apiKey.isBlank()) {
            return Result.failure(IllegalStateException("n8n connection is not configured"))
        }
        val wfRes = apiClient.listWorkflows(config, apiKey)
        val exRes = apiClient.listExecutions(config, apiKey)
        wfRes.onSuccess { workflowsByTenant[orgId] = it.toMutableList() }
        exRes.onSuccess { executionsByTenant[orgId] = it.toMutableList() }
        if (wfRes.isSuccess) {
            connectionConfigs[orgId] = config.copy(isConnected = true, lastVerifiedEpochMs = System.currentTimeMillis())
            persistTenantConfig(orgId)
        }
        bump()
        return wfRes.map { }.recoverCatching { throw it }
    }

    fun buildUniqueWorkflowName(orgId: String, baseName: String): String {
        val stripped = baseName.trim()
            .replace(Regex("\\s*\\[[^\\[\\]]+\\]$"), "")
            .trim()
            .ifBlank { "Universal POS Workflow" }
            .take(80)
        val orgSlug = orgId.replace(Regex("[^a-zA-Z0-9_-]"), "")
            .takeLast(8)
            .ifBlank { "tenant" }
        val existingNames = workflowsByTenant.values
            .flatten()
            .map { it.name.lowercase() }
            .toHashSet()
        repeat(12) {
            val token = UUID.randomUUID().toString().replace("-", "").take(6)
            val candidate = "$stripped [$orgSlug-$token]"
            if (!existingNames.contains(candidate.lowercase())) {
                return candidate
            }
        }
        return "$stripped [$orgSlug-${System.currentTimeMillis()}]"
    }

    suspend fun importWorkflowJson(
        actor: BusinessMember?,
        orgId: String,
        rawJson: String,
        summaryNote: String = "Imported JSON workflow",
        customWorkflowName: String? = null
    ): Result<N8nWorkflowSummary> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "IMPORT_WORKFLOW")
            .onFailure { return Result.failure(it) }
        val validated = apiClient.validateWorkflowJsonForImport(rawJson).getOrElse { return Result.failure(it) }
        val jsonObj = JSONObject(validated)
        val requestedBase = customWorkflowName?.takeIf { it.isNotBlank() } ?: jsonObj.optString("name", "Universal POS Workflow")
        val uniqueName = buildUniqueWorkflowName(orgId, requestedBase)
        jsonObj.put("name", uniqueName)
        val uniquedJson = jsonObj.toString()

        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        if (config.baseUrl.isBlank() || apiKey.isBlank()) {
            return Result.failure(IllegalStateException("Connect an n8n instance before importing workflows"))
        }
        val created = apiClient.createOrImportWorkflow(config, apiKey, uniquedJson)
        created.onSuccess { wf ->
            val savedWf = if (wf.name.isBlank()) wf.copy(name = uniqueName) else wf
            val list = workflowsByTenant.getOrPut(orgId) { mutableListOf() }
            list.removeAll { it.id == savedWf.id }
            list.add(0, savedWf)
            appendVersion(orgId, savedWf.id, actor?.userId ?: "", summaryNote, savedWf.rawJson.ifBlank { uniquedJson })
            recordAudit(orgId, actor?.userId ?: "", "IMPORT_WORKFLOW", "WORKFLOW", savedWf.id, "SUCCESS", "Imported ${savedWf.name}")
            bump()
        }
        return created.map { wf -> if (wf.name.isBlank()) wf.copy(name = uniqueName) else wf }
    }

    suspend fun exportWorkflowJson(actor: BusinessMember?, orgId: String, workflowId: String): Result<String> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "EXPORT_WORKFLOW")
            .onFailure { return Result.failure(it) }
        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        if (config.baseUrl.isNotBlank() && apiKey.isNotBlank()) {
            val remote = apiClient.exportWorkflowJson(config, apiKey, workflowId)
            if (remote.isSuccess) return remote
        }
        val local = workflowsByTenant[orgId]?.firstOrNull { it.id == workflowId && it.organizationId == orgId }
        return if (local != null && local.rawJson.isNotBlank()) {
            Result.success(local.rawJson)
        } else {
            Result.failure(NoSuchElementException("Workflow $workflowId not found for tenant $orgId"))
        }
    }

    suspend fun toggleWorkflowActivation(
        actor: BusinessMember?,
        orgId: String,
        workflowId: String,
        activate: Boolean
    ): Result<N8nWorkflowSummary> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, if (activate) "ACTIVATE_WORKFLOW" else "DEACTIVATE_WORKFLOW")
            .onFailure { return Result.failure(it) }
        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        val res = apiClient.setWorkflowActive(config, apiKey, workflowId, activate)
        res.onSuccess { updated ->
            val list = workflowsByTenant.getOrPut(orgId) { mutableListOf() }
            val idx = list.indexOfFirst { it.id == workflowId }
            if (idx >= 0) list[idx] = updated else list.add(0, updated)
            recordAudit(orgId, actor?.userId ?: "", if (activate) "ACTIVATE_WORKFLOW" else "PAUSE_WORKFLOW", "WORKFLOW", workflowId, "SUCCESS", updated.name)
            bump()
        }
        return res
    }

    suspend fun executeWorkflowNow(
        actor: BusinessMember?,
        orgId: String,
        workflowId: String,
        payloadJson: String = "{}"
    ): Result<N8nHttpResponse> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "EXECUTE_WORKFLOW")
            .onFailure { return Result.failure(it) }
        if (!rateLimiter.tryAcquire(orgId)) {
            return Result.failure(IllegalStateException("Rate limit exceeded for tenant $orgId"))
        }
        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        val res = apiClient.executeWorkflow(config, apiKey, workflowId, payloadJson)
        res.onSuccess {
            recordAudit(orgId, actor?.userId ?: "", "EXECUTE_WORKFLOW", "WORKFLOW", workflowId, "TRIGGERED", "Manual execution requested")
            refreshFromN8n(orgId)
        }
        return res
    }

    suspend fun retryFailedExecution(actor: BusinessMember?, orgId: String, executionId: String): Result<N8nHttpResponse> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "RETRY_EXECUTION")
            .onFailure { return Result.failure(it) }
        val config = getConnectionConfig(orgId)
        val apiKey = loadSecret(orgId, "n8n_api_key")
        val res = apiClient.retryExecution(config, apiKey, executionId)
        res.onSuccess {
            recordAudit(orgId, actor?.userId ?: "", "RETRY_EXECUTION", "EXECUTION", executionId, "RETRIED", "Execution retried")
            refreshFromN8n(orgId)
        }
        return res
    }

    /**
     * Transactional Outbox enqueue:
     * Works offline and when n8n is unreachable without blocking POS transactions.
     * Enforces idempotency deduplication by correlationId.
     */
    suspend fun enqueueDomainEvent(event: PosDomainEvent, webhookSlug: String = defaultWebhookSlugFor(event.eventType)): Result<OutboxEventEntity> {
        if (event.organizationId.isBlank() || event.correlationId.isBlank() || event.idempotencyKey.isBlank()) {
            return Result.failure(IllegalArgumentException("Event must contain organizationId, correlationId, and idempotencyKey"))
        }
        val existingCount = outboxEventDao.countActiveOrAckedByCorrelation(event.organizationId, event.correlationId)
        if (existingCount > 0) {
            return Result.failure(IllegalStateException("Duplicate event ignored for correlationId ${event.correlationId}"))
        }
        val storedPayload = JSONObject().apply {
            put("webhookSlug", webhookSlug)
            put("envelope", JSONObject(event.toEnvelopeJson()))
        }.toString()
        val entity = OutboxEventEntity(
            id = event.eventId,
            businessId = event.organizationId,
            branchId = event.branchId,
            eventType = event.eventType,
            correlationId = event.correlationId,
            payloadVersion = 1,
            payloadJson = storedPayload,
            status = OfflineSyncStates.QUEUED
        )
        outboxEventDao.upsert(entity)
        bump()
        return Result.success(entity)
    }

    fun observeOutbox(orgId: String): Flow<List<OutboxEventEntity>> = outboxEventDao.observeOutbox(orgId)

    /**
     * Reliable Outbox Dispatcher:
     * Sends queued events via signed HMAC webhooks with exponential backoff policy,
     * quarantines exhausted items to DEAD_LETTER, and records workflow.failed alerts.
     */
    suspend fun flushOutbox(
        actor: BusinessMember?,
        orgId: String,
        isOffline: Boolean = false
    ): Result<OutboxFlushResult> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "FLUSH_OUTBOX")
            .onFailure { return Result.failure(it) }
        if (isOffline) {
            val pending = outboxEventDao.getPendingEvents(orgId)
            recordAudit(
                orgId,
                actor?.userId ?: "",
                "FLUSH_OUTBOX",
                "OUTBOX",
                orgId,
                "SKIPPED_OFFLINE",
                "No events dispatched while offline"
            )
            return Result.success(OutboxFlushResult(0, 0, 0, pending.size))
        }
        val config = getConnectionConfig(orgId)
        val webhookSecret = loadSecret(orgId, "n8n_webhook_secret")
        if (config.baseUrl.isBlank()) {
            val pending = outboxEventDao.getPendingEvents(orgId)
            recordAudit(
                orgId,
                actor?.userId ?: "",
                "FLUSH_OUTBOX",
                "OUTBOX",
                orgId,
                "SKIPPED_UNCONFIGURED",
                "No automation endpoint configured"
            )
            return Result.success(OutboxFlushResult(0, 0, 0, pending.size))
        }

        val pending = outboxEventDao.getPendingEvents(orgId)
        var delivered = 0
        var retried = 0
        var deadLettered = 0
        var skipped = 0

        for (item in pending) {
            if (!rateLimiter.tryAcquire("outbox:$orgId")) {
                skipped++
                continue
            }
            val parsed = runCatching { JSONObject(item.payloadJson) }.getOrNull()
            val slug = parsed?.optString("webhookSlug").orEmpty().ifBlank { defaultWebhookSlugFor(item.eventType) }
            val envObj = parsed?.optJSONObject("envelope")
            val event = PosDomainEvent(
                eventId = envObj?.optString("eventId", item.id) ?: item.id,
                eventType = item.eventType,
                organizationId = item.businessId,
                branchId = item.branchId,
                timestampIso = envObj?.optString("timestamp").orEmpty().ifBlank { PosDomainEvent.utcNowIso(item.createdEpochMs) },
                epochMs = item.createdEpochMs,
                schemaVersion = envObj?.optString("schemaVersion", "1.0.0") ?: "1.0.0",
                correlationId = item.correlationId,
                idempotencyKey = envObj?.optString("idempotencyKey", item.correlationId) ?: item.correlationId,
                entityType = envObj?.optString("entityType", "POS_ENTITY") ?: "POS_ENTITY",
                entityId = envObj?.optString("entityId", item.id) ?: item.id,
                minimalPayload = jsonToStringMap(envObj?.optJSONObject("payload"))
            )
            val sendRes = apiClient.dispatchSignedWebhook(config, webhookSecret, slug, event)
            if (sendRes.isSuccess) {
                outboxEventDao.updateStatus(item.id, item.businessId, "ACKED", item.retryCount, "")
                delivered++
            } else {
                val nextRetries = item.retryCount + 1
                val errMsg = sendRes.exceptionOrNull()?.message ?: "Webhook delivery failed"
                if (nextRetries >= config.maxRetries) {
                    outboxEventDao.updateStatus(item.id, item.businessId, "DEAD_LETTER", nextRetries, errMsg)
                    deadLettered++
                    recordAudit(orgId, "system", "OUTBOX_DEAD_LETTER", "EVENT", item.id, "DEAD_LETTER", errMsg)
                } else {
                    outboxEventDao.updateStatus(item.id, item.businessId, OfflineSyncStates.FAILED_RETRYABLE, nextRetries, errMsg)
                    retried++
                }
            }
        }
        bump()
        recordAudit(
            orgId,
            actor?.userId ?: "",
            "FLUSH_OUTBOX",
            "OUTBOX",
            orgId,
            if (deadLettered == 0) "SUCCESS" else "PARTIAL",
            "delivered=$delivered retried=$retried deadLettered=$deadLettered skipped=$skipped"
        )
        return Result.success(OutboxFlushResult(delivered, retried, deadLettered, skipped))
    }

    suspend fun replayDeadLetterEvent(actor: BusinessMember?, orgId: String, eventId: String): Result<Unit> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "REPLAY_DEAD_LETTER")
            .onFailure { return Result.failure(it) }
        val updatedRows = outboxEventDao.replayForTenant(eventId, orgId)
        if (updatedRows <= 0) {
            return Result.failure(SecurityException("Event $eventId is not eligible for replay in tenant $orgId"))
        }
        recordAudit(orgId, actor?.userId ?: "", "REPLAY_DEAD_LETTER", "EVENT", eventId, "REQUEUED", "Manual dead-letter replay")
        bump()
        return Result.success(Unit)
    }

    suspend fun pruneExpiredEvents(actor: BusinessMember?, orgId: String): Result<Int> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "PRUNE_RETENTION")
            .onFailure { return Result.failure(it) }
        val days = getConnectionConfig(orgId).executionRetentionDays
        val cutoff = System.currentTimeMillis() - (days * 86_400_000L)
        val count = outboxEventDao.pruneAckedBefore(orgId, cutoff)
        recordAudit(orgId, actor?.userId ?: "", "PRUNE_RETENTION", "OUTBOX", orgId, "SUCCESS", "Pruned $count records older than ${days}d")
        bump()
        return Result.success(count)
    }

    // =========================================================================
    // Approvals & Workflow Versioning
    // =========================================================================
    fun submitApprovalRequest(request: N8nApprovalRequest): N8nApprovalRequest {
        val list = approvalsByTenant.getOrPut(request.organizationId) { mutableListOf() }
        list.removeAll { it.id == request.id }
        list.add(0, request)
        bump()
        return request
    }

    suspend fun decideApproval(
        actor: BusinessMember?,
        orgId: String,
        approvalId: String,
        approve: Boolean,
        note: String = ""
    ): Result<N8nApprovalRequest> {
        val list = approvalsByTenant[orgId]
            ?: return Result.failure(SecurityException("Approval $approvalId not accessible for tenant $orgId"))
        val idx = list.indexOfFirst { it.id == approvalId && it.organizationId == orgId }
        if (idx < 0) return Result.failure(SecurityException("Approval $approvalId does not belong to tenant $orgId"))
        val existing = list[idx]
        val requiredPerm = when (existing.category) {
            "REFUND" -> PosPermission.PROCESS_REFUNDS
            "PURCHASE_ORDER" -> PosPermission.APPROVE_REPLENISHMENT
            "EXPENSE" -> PosPermission.MANAGE_ACCOUNTING
            else -> PosPermission.MANAGE_SETTINGS
        }
        requirePermission(actor, requiredPerm, orgId, "DECIDE_APPROVAL")
            .onFailure { return Result.failure(it) }
        val updated = existing.copy(
            status = if (approve) "APPROVED" else "REJECTED",
            reviewedByUid = actor?.userId ?: "",
            decisionNote = note
        )
        list[idx] = updated
        if (approve && existing.category == "REFUND") {
            enqueueDomainEvent(
                PosDomainEvent(
                    eventType = AutomationEventTypes.REFUND_APPROVED,
                    organizationId = orgId,
                    branchId = existing.branchId,
                    correlationId = "refund_approved_${existing.entityId}",
                    idempotencyKey = "refund_approved_${existing.id}",
                    entityType = "REFUND",
                    entityId = existing.entityId,
                    minimalPayload = mapOf("approvalId" to existing.id, "reviewedBy" to (actor?.userId ?: ""))
                )
            )
        }
        recordAudit(orgId, actor?.userId ?: "", if (approve) "APPROVE_WORKFLOW" else "REJECT_WORKFLOW", existing.category, existing.entityId, updated.status, note.ifBlank { existing.summary })
        bump()
        return Result.success(updated)
    }

    // =========================================================================
    // Global i18n / l10n Automation
    // =========================================================================
    fun setLocalizationPolicy(actor: BusinessMember?, orgId: String, allowAiAutoPublish: Boolean): Result<LocalizationGovernancePolicy> {
        requirePermission(actor, PosPermission.MANAGE_SETTINGS, orgId, "SET_I18N_POLICY")
            .onFailure { return Result.failure(it) }
        val policy = LocalizationGovernancePolicy(orgId, allowAiAutoPublish = allowAiAutoPublish)
        localizationPolicyByTenant[orgId] = policy
        bump()
        return Result.success(policy)
    }

    fun getLocalizationPolicy(orgId: String): LocalizationGovernancePolicy =
        localizationPolicyByTenant[orgId] ?: LocalizationGovernancePolicy(orgId)

    suspend fun scanLocalizationGaps(orgId: String, targetLocale: String): TranslationGapReport {
        val pack = getLanguagePack(orgId, targetLocale)
        val entries = pack?.entries ?: if (targetLocale == "sw") GlobalLocalizationEngine.baselineSwahiliEntries else emptyMap()
        val report = GlobalLocalizationEngine.detectGaps(orgId, targetLocale, entries)
        val taskList = translationTasksByTenant.getOrPut(orgId) { mutableListOf() }
        report.missingKeys.forEach { key ->
            if (taskList.none { it.key == key && it.targetLocale == targetLocale }) {
                val pair = GlobalLocalizationEngine.baselineEnglishCatalog[key]
                taskList.add(
                    TranslationTask(
                        organizationId = orgId,
                        targetLocale = targetLocale,
                        key = key,
                        componentName = pair?.second ?: "UnknownComponent",
                        sourceTextEn = pair?.first ?: key,
                        status = TranslationTaskStatus.MISSING
                    )
                )
            }
        }
        if (report.missingKeys.isNotEmpty() || report.invalidPlaceholderKeys.isNotEmpty()) {
            enqueueDomainEvent(
                PosDomainEvent(
                    eventType = AutomationEventTypes.LANGUAGE_TRANSLATION_MISSING,
                    organizationId = orgId,
                    correlationId = "i18n_gap_${orgId}_${targetLocale}_${report.missingKeys.size}_${report.invalidPlaceholderKeys.size}",
                    idempotencyKey = "i18n_gap_${orgId}_${targetLocale}_${System.currentTimeMillis()}",
                    entityType = "LANGUAGE_PACK",
                    entityId = targetLocale,
                    minimalPayload = mapOf(
                        "locale" to targetLocale,
                        "missingCount" to report.missingKeys.size.toString(),
                        "invalidPlaceholderCount" to report.invalidPlaceholderKeys.size.toString(),
                        "completionPct" to "%.1f".format(report.completionPct)
                    )
                )
            )
        }
        bump()
        return report
    }

    fun submitTranslationSuggestion(
        orgId: String,
        targetLocale: String,
        key: String,
        proposedText: String,
        aiGenerated: Boolean,
        actorUid: String
    ): TranslationTask {
        val pair = GlobalLocalizationEngine.baselineEnglishCatalog[key]
        val sourceEn = pair?.first ?: key
        val component = pair?.second ?: "CustomComponent"
        val phErrors = GlobalLocalizationEngine.validatePlaceholders(sourceEn, proposedText)
        val warnings = GlobalLocalizationEngine.checkConsistency(sourceEn, proposedText, targetLocale)
        val list = translationTasksByTenant.getOrPut(orgId) { mutableListOf() }
        val existingIdx = list.indexOfFirst { it.key == key && it.targetLocale == targetLocale }
        val status = if (aiGenerated) TranslationTaskStatus.AI_SUGGESTED else TranslationTaskStatus.IN_REVIEW
        val task = TranslationTask(
            id = if (existingIdx >= 0) list[existingIdx].id else "tr_${UUID.randomUUID().toString().replace("-", "").take(10)}",
            organizationId = orgId,
            targetLocale = targetLocale,
            key = key,
            componentName = component,
            sourceTextEn = sourceEn,
            proposedText = proposedText,
            status = status,
            aiGenerated = aiGenerated,
            placeholderErrors = phErrors,
            consistencyWarnings = warnings
        )
        if (existingIdx >= 0) list[existingIdx] = task else list.add(0, task)
        translationAuditsByTenant.getOrPut(orgId) { mutableListOf() }.add(
            0,
            TranslationAuditEntry(
                organizationId = orgId,
                localeCode = targetLocale,
                key = key,
                action = if (aiGenerated) "AI_SUGGESTED" else "HUMAN_SUBMITTED",
                actorUid = actorUid,
                details = "PlaceholdersOk=${phErrors.isEmpty()}"
            )
        )
        bump()
        return task
    }

    fun reviewTranslationTask(
        actor: BusinessMember?,
        orgId: String,
        taskId: String,
        approve: Boolean,
        note: String = ""
    ): Result<TranslationTask> {
        requirePermission(actor, PosPermission.MANAGE_SETTINGS, orgId, "REVIEW_TRANSLATION")
            .onFailure { return Result.failure(it) }
        val list = translationTasksByTenant[orgId]
            ?: return Result.failure(NoSuchElementException("No translation tasks for tenant $orgId"))
        val idx = list.indexOfFirst { it.id == taskId && it.organizationId == orgId }
        if (idx < 0) return Result.failure(SecurityException("Translation task $taskId not accessible for tenant $orgId"))
        val current = list[idx]
        if (approve && current.placeholderErrors.isNotEmpty()) {
            return Result.failure(IllegalArgumentException("Fix placeholder errors before approving '${current.key}': ${current.placeholderErrors.joinToString()}"))
        }
        val updated = current.copy(
            status = if (approve) TranslationTaskStatus.APPROVED else TranslationTaskStatus.REJECTED,
            reviewedByUid = actor?.userId ?: "",
            reviewNotes = note,
            updatedAtIso = PosDomainEvent.utcNowIso()
        )
        list[idx] = updated
        translationAuditsByTenant.getOrPut(orgId) { mutableListOf() }.add(
            0,
            TranslationAuditEntry(
                organizationId = orgId,
                localeCode = current.targetLocale,
                key = current.key,
                action = if (approve) "APPROVED" else "REJECTED",
                actorUid = actor?.userId ?: "",
                details = note.ifBlank { updated.status.name }
            )
        )
        bump()
        return Result.success(updated)
    }

    suspend fun publishLanguagePack(
        actor: BusinessMember?,
        orgId: String,
        targetLocale: String,
        displayName: String,
        isRtl: Boolean = targetLocale == "ar"
    ): Result<LanguagePackManifest> {
        requirePermission(actor, PosPermission.MANAGE_SETTINGS, orgId, "PUBLISH_LANGUAGE_PACK")
            .onFailure { return Result.failure(it) }
        val policy = getLocalizationPolicy(orgId)
        val tasks = translationTasksByTenant[orgId].orEmpty().filter { it.targetLocale == targetLocale }
        val blockedTask = tasks.firstOrNull {
            it.status == TranslationTaskStatus.AI_SUGGESTED && !policy.allowAiAutoPublish
        }
        if (blockedTask != null) {
            return Result.failure(
                SecurityException("AI translation '${blockedTask.key}' requires human approval before publishing language pack")
            )
        }
        tasks.forEach { task ->
            if (task.status == TranslationTaskStatus.APPROVED || (task.aiGenerated && policy.allowAiAutoPublish)) {
                GlobalLocalizationEngine.canPublishTask(task, policy).onFailure { return Result.failure(it) }
            }
        }
        val existingEntries = getLanguagePack(orgId, targetLocale)?.entries
            ?: if (targetLocale == "sw") GlobalLocalizationEngine.baselineSwahiliEntries else emptyMap()
        val mergedEntries = existingEntries.toMutableMap()
        tasks.filter {
            it.status == TranslationTaskStatus.APPROVED ||
                it.status == TranslationTaskStatus.PUBLISHED ||
                (it.aiGenerated && policy.allowAiAutoPublish && it.placeholderErrors.isEmpty())
        }.forEach { mergedEntries[it.key] = it.proposedText }

        val prevVersion = getLanguagePack(orgId, targetLocale)?.version ?: 0
        val nextVersion = prevVersion + 1
        val manifest = LanguagePackManifest(
            organizationId = orgId,
            localeCode = targetLocale,
            displayName = displayName,
            isRtl = isRtl,
            version = nextVersion,
            checksumSha256 = GlobalLocalizationEngine.computePackChecksum(mergedEntries),
            publishedByUid = actor?.userId ?: "",
            entries = mergedEntries
        )
        languagePacksByTenant.getOrPut(orgId) { ConcurrentHashMap() }[targetLocale] = manifest
        PosLocalization.registerApprovedPack(targetLocale, mergedEntries)
        val taskList = translationTasksByTenant[orgId]
        taskList?.replaceAll { t ->
            if (t.targetLocale == targetLocale && t.status == TranslationTaskStatus.APPROVED) {
                t.copy(status = TranslationTaskStatus.PUBLISHED, updatedAtIso = PosDomainEvent.utcNowIso())
            } else t
        }
        enqueueDomainEvent(
            PosDomainEvent(
                eventType = AutomationEventTypes.LANGUAGE_PACK_PUBLISHED,
                organizationId = orgId,
                correlationId = "pack_${orgId}_${targetLocale}_v$nextVersion",
                idempotencyKey = "pack_${orgId}_${targetLocale}_v$nextVersion",
                entityType = "LANGUAGE_PACK",
                entityId = targetLocale,
                minimalPayload = mapOf(
                    "locale" to targetLocale,
                    "version" to nextVersion.toString(),
                    "checksum" to manifest.checksumSha256,
                    "entriesCount" to mergedEntries.size.toString()
                )
            )
        )
        translationAuditsByTenant.getOrPut(orgId) { mutableListOf() }.add(
            0,
            TranslationAuditEntry(
                organizationId = orgId,
                localeCode = targetLocale,
                key = "*",
                action = "PACK_PUBLISHED",
                actorUid = actor?.userId ?: "",
                details = "Published v$nextVersion (${mergedEntries.size} keys)"
            )
        )
        bump()
        return Result.success(manifest)
    }

    // =========================================================================
    // Multi-Country & Payment Provider Verification
    // =========================================================================
    suspend fun onboardCountry(
        actor: BusinessMember?,
        orgId: String,
        branchId: String,
        countryCode: String
    ): Result<CountryComplianceProfile> {
        requirePermission(actor, PosPermission.MANAGE_SETTINGS, orgId, "ONBOARD_COUNTRY")
            .onFailure { return Result.failure(it) }
        ensureTenantConfigsLoaded(orgId)
        val profile = MultiCountryAutomationEngine.profileFor(countryCode)
        val previous = countryProfilesByTenant[orgId]
        countryProfilesByTenant[orgId] = profile
        persistTenantConfig(orgId).onFailure { err ->
            if (previous != null) countryProfilesByTenant[orgId] = previous else countryProfilesByTenant.remove(orgId)
            return Result.failure(err)
        }
        enqueueDomainEvent(MultiCountryAutomationEngine.buildOnboardingEvent(orgId, branchId, profile))
        recordAudit(orgId, actor?.userId ?: "", "ONBOARD_COUNTRY", "COUNTRY_PROFILE", profile.countryCode, "ACTIVE", "${profile.currencyCode} / ${profile.fiscalAuthorityName}")
        bump()
        return Result.success(profile)
    }

    fun savePaymentProviderConfig(
        actor: BusinessMember?,
        orgId: String,
        config: PaymentProviderConfig,
        webhookSecret: String
    ): Result<PaymentProviderConfig> {
        requirePermission(actor, PosPermission.MANAGE_MARKETPLACE, orgId, "CONFIGURE_PAYMENT_PROVIDER")
            .onFailure { return Result.failure(it) }
        ensureTenantConfigsLoaded(orgId)
        if (webhookSecret.isNotBlank()) {
            saveSecret(orgId, "pay_secret_${config.provider.name}", webhookSecret)
                .onFailure { return Result.failure(it) }
        }
        val hasCreds = config.hasEncryptedCredentials || loadSecret(orgId, "pay_secret_${config.provider.name}").isNotBlank()
        val stored = config.copy(organizationId = orgId, hasEncryptedCredentials = hasCreds)
        val map = paymentConfigsByTenant.getOrPut(orgId) { ConcurrentHashMap() }
        val previous = map[config.provider]
        map[config.provider] = stored
        persistTenantConfig(orgId).onFailure { err ->
            if (previous != null) map[config.provider] = previous else map.remove(config.provider)
            return Result.failure(err)
        }
        recordAudit(orgId, actor?.userId ?: "", "CONFIGURE_PAYMENT_PROVIDER", "PROVIDER", config.provider.name, "SAVED", "Env=${config.environment}")
        bump()
        return Result.success(stored)
    }

    fun verifyIncomingPaymentCallback(envelope: PaymentCallbackEnvelope): CallbackVerificationOutcome {
        val orgId = envelope.organizationId
        ensureTenantConfigsLoaded(orgId)
        val cfg = paymentConfigsByTenant[orgId]?.get(envelope.provider)
            ?: PaymentProviderConfig(provider = envelope.provider, organizationId = orgId)
        val secret = loadSecret(orgId, "pay_secret_${envelope.provider.name}")
        val outcome = if (callbackIdempotencyStore != null) {
            PaymentWebhookVerificationEngine.verifyAndProcessCallback(
                config = cfg,
                webhookSecret = secret,
                envelope = envelope,
                idempotencyStore = callbackIdempotencyStore
            )
        } else {
            PaymentWebhookVerificationEngine.verifyAndProcessCallback(cfg, secret, envelope)
        }
        val entry = when (outcome) {
            is CallbackVerificationOutcome.VerifiedSuccess -> outcome.auditEntry
            is CallbackVerificationOutcome.DuplicateIgnored -> outcome.auditEntry
            is CallbackVerificationOutcome.RejectedUnverified -> outcome.auditEntry
        }
        auditLogsByTenant.getOrPut(orgId) { mutableListOf() }.add(0, entry)
        bump()
        return outcome
    }

    // =========================================================================
    // Queries & Telemetry (Real data only — never synthetic stats)
    // =========================================================================
    fun getWorkflows(orgId: String): List<N8nWorkflowSummary> =
        workflowsByTenant[orgId].orEmpty().filter { it.organizationId == orgId }

    fun getExecutions(orgId: String): List<N8nExecutionRecord> =
        executionsByTenant[orgId].orEmpty().filter { it.organizationId == orgId }

    fun getWebhookEndpoints(orgId: String): List<N8nWebhookEndpoint> {
        val env = getConnectionConfig(orgId).webhookEnvironment
        return getWorkflows(orgId)
            .filter { it.triggerType.contains("webhook", ignoreCase = true) }
            .map { wf ->
                N8nWebhookEndpoint(
                    id = "wh_${wf.id}",
                    organizationId = orgId,
                    workflowId = wf.id,
                    workflowName = wf.name,
                    eventType = wf.tags.firstOrNull().orEmpty().ifBlank { "custom.webhook" },
                    pathSlug = wf.name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-'),
                    environment = env
                )
            }
    }

    fun getApprovals(orgId: String): List<N8nApprovalRequest> = approvalsByTenant[orgId].orEmpty()
    fun getVersions(orgId: String): List<N8nWorkflowVersion> = versionsByTenant[orgId].orEmpty()
    fun getAuditLogs(orgId: String): List<AutomationAuditEntry> = auditLogsByTenant[orgId].orEmpty()
    fun getTranslationTasks(orgId: String): List<TranslationTask> = translationTasksByTenant[orgId].orEmpty()
    fun getTranslationAudits(orgId: String): List<TranslationAuditEntry> = translationAuditsByTenant[orgId].orEmpty()
    fun getLanguagePack(orgId: String, locale: String): LanguagePackManifest? = languagePacksByTenant[orgId]?.get(locale)
    fun getCountryProfile(orgId: String): CountryComplianceProfile {
        ensureTenantConfigsLoaded(orgId)
        return countryProfilesByTenant[orgId] ?: MultiCountryAutomationEngine.profiles.first()
    }

    fun getPaymentConfigs(orgId: String): List<PaymentProviderConfig> {
        ensureTenantConfigsLoaded(orgId)
        return PaymentProviderType.entries.map { p ->
            paymentConfigsByTenant[orgId]?.get(p) ?: PaymentProviderConfig(provider = p, organizationId = orgId)
        }
    }

    fun computeAnalytics(orgId: String, outboxEvents: List<OutboxEventEntity>): AutomationAnalyticsSummary {
        val wfs = getWorkflows(orgId)
        val execs = getExecutions(orgId)
        val succeeded = execs.count { it.status.equals("success", ignoreCase = true) }
        val failed = execs.count { it.status.equals("error", ignoreCase = true) || it.status.equals("crashed", ignoreCase = true) }
        val rate = if (execs.isNotEmpty()) (succeeded.toDouble() / execs.size.toDouble()) * 100.0 else null
        return AutomationAnalyticsSummary(
            totalWorkflows = wfs.size,
            activeWorkflows = wfs.count { it.active },
            pausedWorkflows = wfs.count { !it.active },
            totalExecutions = execs.size,
            succeededExecutions = succeeded,
            failedExecutions = failed,
            pendingOutboxCount = outboxEvents.count { it.status == OfflineSyncStates.QUEUED || it.status == OfflineSyncStates.FAILED_RETRYABLE },
            deadLetterCount = outboxEvents.count { it.status == "DEAD_LETTER" || it.status == OfflineSyncStates.FAILED_PERMANENT },
            pendingApprovalsCount = getApprovals(orgId).count { it.status == "PENDING" },
            successRatePct = rate
        )
    }

    private fun appendVersion(orgId: String, workflowId: String, actorUid: String, summary: String, json: String) {
        val list = versionsByTenant.getOrPut(orgId) { mutableListOf() }
        val nextNum = list.count { it.workflowId == workflowId } + 1
        list.add(
            0,
            N8nWorkflowVersion(
                versionId = "ver_${UUID.randomUUID().toString().replace("-", "").take(8)}",
                workflowId = workflowId,
                organizationId = orgId,
                versionNumber = nextNum,
                summary = summary,
                changedByUid = actorUid,
                createdAtIso = PosDomainEvent.utcNowIso(),
                workflowJson = json
            )
        )
    }

    private fun recordAudit(
        organizationId: String,
        actorUid: String,
        action: String,
        targetType: String,
        targetId: String,
        outcome: String,
        details: String
    ) {
        auditLogsByTenant.getOrPut(organizationId) { mutableListOf() }.add(
            0,
            AutomationAuditEntry(
                id = "aud_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                organizationId = organizationId,
                actorUid = actorUid,
                action = action,
                targetType = targetType,
                targetId = targetId,
                outcome = outcome,
                redactedDetails = details
            )
        )
    }

    private fun jsonToStringMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, String>()
        obj.keys().forEach { key -> out[key] = obj.optString(key) }
        return out
    }

    private fun defaultWebhookSlugFor(eventType: String): String = when (eventType) {
        AutomationEventTypes.SALE_COMPLETED -> "upos-sale-completed"
        AutomationEventTypes.INVOICE_GENERATED -> "upos-invoice-generate"
        AutomationEventTypes.RECEIPT_DELIVERED -> "upos-receipt-delivery"
        AutomationEventTypes.SHIFT_CLOSED -> "upos-shift-closure"
        AutomationEventTypes.PAYMENT_INITIATED -> "upos-payment-initiate"
        AutomationEventTypes.PAYMENT_CONFIRMED -> "upos-multi-provider-callback"
        AutomationEventTypes.PAYMENT_FAILED, AutomationEventTypes.PAYMENT_TIMEOUT -> "upos-settlement-reconciliation"
        AutomationEventTypes.INVENTORY_LOW_STOCK -> "upos-inventory-low-stock"
        AutomationEventTypes.INVENTORY_EXPIRED -> "upos-inventory-expiry"
        AutomationEventTypes.INVENTORY_TRANSFERRED, AutomationEventTypes.INVENTORY_ADJUSTED -> "upos-inventory-transfer"
        AutomationEventTypes.PURCHASE_APPROVAL_REQUESTED -> "upos-po-approval"
        AutomationEventTypes.CUSTOMER_REGISTERED, AutomationEventTypes.CUSTOMER_LOYALTY_UPDATED -> "upos-customer-loyalty"
        AutomationEventTypes.REFUND_REQUESTED -> "upos-refund-approval"
        AutomationEventTypes.REFUND_APPROVED -> "upos-customer-support"
        AutomationEventTypes.JOURNAL_GENERATED -> "upos-accounting-journal"
        AutomationEventTypes.EXPENSE_APPROVAL_REQUESTED -> "upos-ar-ap-reminders"
        AutomationEventTypes.LANGUAGE_TRANSLATION_MISSING, AutomationEventTypes.LANGUAGE_PACK_PUBLISHED -> "upos-i18n-translation-pipeline"
        else -> "upos-country-and-health-monitor"
    }
}

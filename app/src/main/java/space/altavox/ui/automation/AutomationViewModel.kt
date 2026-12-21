package space.altavox.ui.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import space.altavox.data.automation.N8nAutomationRepository
import space.altavox.data.local.OutboxEventEntity
import space.altavox.domain.automation.AutomationAnalyticsSummary
import space.altavox.domain.automation.AutomationAuditEntry
import space.altavox.domain.automation.CountryComplianceProfile
import space.altavox.domain.automation.MultiCountryAutomationEngine
import space.altavox.domain.automation.N8nApprovalRequest
import space.altavox.domain.automation.N8nConnectionConfig
import space.altavox.domain.automation.N8nDeploymentMode
import space.altavox.domain.automation.N8nExecutionRecord
import space.altavox.domain.automation.N8nTemplateSpec
import space.altavox.domain.automation.N8nWebhookEndpoint
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.automation.N8nWorkflowSummary
import space.altavox.domain.automation.N8nWorkflowTemplateCatalog
import space.altavox.domain.automation.N8nWorkflowVersion
import space.altavox.domain.finance.PaymentProviderConfig
import space.altavox.domain.finance.PaymentProviderType
import space.altavox.domain.i18n.LanguagePackManifest
import space.altavox.domain.i18n.LocalizationGovernancePolicy
import space.altavox.domain.i18n.TranslationAuditEntry
import space.altavox.domain.i18n.TranslationGapReport
import space.altavox.domain.i18n.TranslationTask
import space.altavox.domain.model.BusinessMember
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AutomationSection(val title: String) {
    LOCAL_RULES("Local Rules"),
    DASHBOARD("Dashboard"),
    LIBRARY("Workflows"),
    ACTIVE("Active"),
    PAUSED("Paused"),
    EXECUTIONS("Executions"),
    FAILED("Failed"),
    TEMPLATES("Templates (22)"),
    WEBHOOKS("Webhooks"),
    CREDENTIALS("Credentials"),
    ANALYTICS("Analytics"),
    ERRORS("Error Monitor"),
    APPROVALS("Approvals"),
    SCHEDULES("Scheduled"),
    IMPORT_EXPORT("Import / Export"),
    VERSIONS("Versions"),
    LOCALIZATION("Global i18n & Country")
}

data class AutomationUiState(
    val organizationId: String = "",
    val branchId: String = "",
    val activeSection: AutomationSection = AutomationSection.DASHBOARD,
    val isLoading: Boolean = false,
    val statusBanner: String? = null,
    val connectionConfig: N8nConnectionConfig = N8nConnectionConfig(),
    val workflows: List<N8nWorkflowSummary> = emptyList(),
    val executions: List<N8nExecutionRecord> = emptyList(),
    val webhookEndpoints: List<N8nWebhookEndpoint> = emptyList(),
    val templates: List<N8nTemplateSpec> = N8nWorkflowTemplateCatalog.allTemplates,
    val approvals: List<N8nApprovalRequest> = emptyList(),
    val versions: List<N8nWorkflowVersion> = emptyList(),
    val auditLogs: List<AutomationAuditEntry> = emptyList(),
    val outboxEvents: List<OutboxEventEntity> = emptyList(),
    val analytics: AutomationAnalyticsSummary = AutomationAnalyticsSummary(),
    val targetLocale: String = "sw",
    val localizationPolicy: LocalizationGovernancePolicy = LocalizationGovernancePolicy(""),
    val gapReport: TranslationGapReport? = null,
    val translationTasks: List<TranslationTask> = emptyList(),
    val translationAudits: List<TranslationAuditEntry> = emptyList(),
    val publishedPack: LanguagePackManifest? = null,
    val activeCountryProfile: CountryComplianceProfile = MultiCountryAutomationEngine.profiles.first(),
    val paymentConfigs: List<PaymentProviderConfig> = emptyList(),
    val exportedJsonPreview: String = ""
)

@HiltViewModel
class AutomationViewModel @Inject constructor(
    private val repository: N8nAutomationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AutomationUiState())
    val uiState: StateFlow<AutomationUiState> = _uiState.asStateFlow()

    private var boundOrgId: String = ""
    private var boundOutbox: List<OutboxEventEntity> = emptyList()

    init {
        viewModelScope.launch {
            repository.stateVersion.collect {
                if (boundOrgId.isNotBlank()) refreshLocalSnapshot()
            }
        }
    }

    fun bindTenant(orgId: String, branchId: String, outboxEvents: List<OutboxEventEntity>) {
        boundOrgId = orgId
        boundOutbox = outboxEvents
        if (orgId.isNotBlank()) {
            refreshLocalSnapshot(branchId = branchId)
        }
    }

    fun selectSection(section: AutomationSection) {
        _uiState.update { it.copy(activeSection = section) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    private fun refreshLocalSnapshot(branchId: String = _uiState.value.branchId) {
        val orgId = boundOrgId
        if (orgId.isBlank()) return
        val locale = _uiState.value.targetLocale
        _uiState.update {
            it.copy(
                organizationId = orgId,
                branchId = branchId,
                connectionConfig = repository.getConnectionConfig(orgId),
                workflows = repository.getWorkflows(orgId),
                executions = repository.getExecutions(orgId),
                webhookEndpoints = repository.getWebhookEndpoints(orgId),
                approvals = repository.getApprovals(orgId),
                versions = repository.getVersions(orgId),
                auditLogs = repository.getAuditLogs(orgId),
                outboxEvents = boundOutbox,
                analytics = repository.computeAnalytics(orgId, boundOutbox),
                localizationPolicy = repository.getLocalizationPolicy(orgId),
                translationTasks = repository.getTranslationTasks(orgId),
                translationAudits = repository.getTranslationAudits(orgId),
                publishedPack = repository.getLanguagePack(orgId, locale),
                activeCountryProfile = repository.getCountryProfile(orgId),
                paymentConfigs = repository.getPaymentConfigs(orgId)
            )
        }
    }

    fun saveAndTestConnection(
        actor: BusinessMember?,
        mode: N8nDeploymentMode,
        baseUrl: String,
        allowLocalHttp: Boolean,
        env: N8nWebhookEnvironment,
        apiKey: String,
        webhookSecret: String,
        maxRetries: Int,
        retentionDays: Int
    ) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.configureAndSaveConnection(
                actor = actor,
                orgId = orgId,
                mode = mode,
                baseUrl = baseUrl,
                allowInsecureLocalHttp = allowLocalHttp,
                webhookEnvironment = env,
                apiKey = apiKey,
                webhookSecret = webhookSecret,
                maxRetries = maxRetries,
                retentionDays = retentionDays
            ).onSuccess {
                repository.testConnectionAndSync(actor, orgId)
                    .onSuccess { msg -> _uiState.update { it.copy(statusBanner = msg) } }
                    .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message ?: "Connection failed") } }
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = err.message ?: "Invalid configuration") }
            }
            _uiState.update { it.copy(isLoading = false) }
            refreshLocalSnapshot()
        }
    }

    fun refreshLiveTelemetry() {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.refreshFromN8n(orgId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Synced live workflows & executions from n8n") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message ?: "Unable to fetch n8n telemetry") } }
            _uiState.update { it.copy(isLoading = false) }
            refreshLocalSnapshot()
        }
    }

    fun toggleWorkflow(actor: BusinessMember?, workflowId: String, activate: Boolean) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.toggleWorkflowActivation(actor, orgId, workflowId, activate)
                .onSuccess { wf -> _uiState.update { it.copy(statusBanner = "${wf.name} ${if (wf.active) "activated" else "paused"}") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun executeWorkflow(actor: BusinessMember?, workflowId: String) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.executeWorkflowNow(actor, orgId, workflowId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Workflow execution triggered on n8n") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun retryExecution(actor: BusinessMember?, executionId: String) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.retryFailedExecution(actor, orgId, executionId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Retried execution $executionId") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun deployTemplate(actor: BusinessMember?, template: N8nTemplateSpec, customName: String? = null) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.importWorkflowJson(actor, orgId, template.workflowJson, "Deployed ${template.code}", customWorkflowName = customName)
                .onSuccess { wf -> _uiState.update { it.copy(statusBanner = "Deployed '${wf.name}' to n8n") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message, exportedJsonPreview = template.workflowJson) } }
            refreshLocalSnapshot()
        }
    }

    fun importRawJson(actor: BusinessMember?, json: String, customName: String? = null) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.importWorkflowJson(actor, orgId, json, "Manual JSON import", customWorkflowName = customName)
                .onSuccess { wf -> _uiState.update { it.copy(statusBanner = "Imported '${wf.name}'") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun exportWorkflow(actor: BusinessMember?, workflowId: String) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.exportWorkflowJson(actor, orgId, workflowId)
                .onSuccess { json -> _uiState.update { it.copy(exportedJsonPreview = json, activeSection = AutomationSection.IMPORT_EXPORT) } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
        }
    }

    fun flushOutbox(actor: BusinessMember?, isOffline: Boolean) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.flushOutbox(actor, orgId, isOffline = isOffline)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            statusBanner = "Outbox flush: ${res.deliveredCount} delivered, ${res.retriedCount} retrying, ${res.deadLetteredCount} dead-lettered"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update { it.copy(statusBanner = error.message ?: "Outbox flush was denied or failed") }
                }
            refreshLocalSnapshot()
        }
    }

    fun replayDeadLetter(actor: BusinessMember?, eventId: String) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.replayDeadLetterEvent(actor, orgId, eventId)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Requeued $eventId for delivery") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun decideApproval(actor: BusinessMember?, approvalId: String, approve: Boolean, note: String = "") {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.decideApproval(actor, orgId, approvalId, approve, note)
                .onSuccess { _uiState.update { it.copy(statusBanner = "Approval ${if (approve) "APPROVED" else "REJECTED"}") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun setTargetLocale(locale: String) {
        _uiState.update { it.copy(targetLocale = locale) }
        refreshLocalSnapshot()
    }

    fun scanLocalizationGaps() {
        val orgId = boundOrgId.ifBlank { return }
        val locale = _uiState.value.targetLocale
        viewModelScope.launch {
            val report = repository.scanLocalizationGaps(orgId, locale)
            _uiState.update {
                it.copy(
                    gapReport = report,
                    statusBanner = "Scanned $locale: ${report.translatedKeys}/${report.totalKeys} complete (${"%.0f".format(report.completionPct)}%)"
                )
            }
            refreshLocalSnapshot()
        }
    }

    fun submitTranslationProposal(key: String, text: String, aiGenerated: Boolean, actorUid: String) {
        val orgId = boundOrgId.ifBlank { return }
        val task = repository.submitTranslationSuggestion(orgId, _uiState.value.targetLocale, key, text, aiGenerated, actorUid)
        _uiState.update {
            it.copy(
                statusBanner = if (task.placeholderErrors.isNotEmpty()) {
                    "Submitted with placeholder errors: ${task.placeholderErrors.joinToString()}"
                } else {
                    "Translation queued for review (${task.status})"
                }
            )
        }
        refreshLocalSnapshot()
    }

    fun reviewTranslation(actor: BusinessMember?, taskId: String, approve: Boolean) {
        val orgId = boundOrgId.ifBlank { return }
        repository.reviewTranslationTask(actor, orgId, taskId, approve)
            .onSuccess { _uiState.update { it.copy(statusBanner = "Translation ${if (approve) "approved" else "rejected"}") } }
            .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
        refreshLocalSnapshot()
    }

    fun publishPack(actor: BusinessMember?, displayName: String) {
        val orgId = boundOrgId.ifBlank { return }
        viewModelScope.launch {
            repository.publishLanguagePack(actor, orgId, _uiState.value.targetLocale, displayName)
                .onSuccess { pack -> _uiState.update { it.copy(statusBanner = "Published ${pack.localeCode} v${pack.version}") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun toggleAiAutoPublish(actor: BusinessMember?, allow: Boolean) {
        val orgId = boundOrgId.ifBlank { return }
        repository.setLocalizationPolicy(actor, orgId, allow)
            .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
        refreshLocalSnapshot()
    }

    fun onboardCountry(actor: BusinessMember?, countryCode: String) {
        val orgId = boundOrgId.ifBlank { return }
        val brId = _uiState.value.branchId
        viewModelScope.launch {
            repository.onboardCountry(actor, orgId, brId, countryCode)
                .onSuccess { prof -> _uiState.update { it.copy(statusBanner = "Onboarded ${prof.countryName} (${prof.currencyCode}, ${prof.fiscalAuthorityName})") } }
                .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
            refreshLocalSnapshot()
        }
    }

    fun savePaymentProvider(actor: BusinessMember?, provider: PaymentProviderType, env: String, baseUrl: String, shortCode: String, secret: String, enabled: Boolean) {
        val orgId = boundOrgId.ifBlank { return }
        val cfg = PaymentProviderConfig(
            provider = provider,
            organizationId = orgId,
            environment = env,
            endpointBaseUrl = baseUrl,
            merchantShortCode = shortCode,
            isEnabled = enabled
        )
        repository.savePaymentProviderConfig(actor, orgId, cfg, secret)
            .onSuccess { _uiState.update { it.copy(statusBanner = "Saved ${provider.displayName} configuration securely") } }
            .onFailure { err -> _uiState.update { it.copy(statusBanner = err.message) } }
        refreshLocalSnapshot()
    }
}

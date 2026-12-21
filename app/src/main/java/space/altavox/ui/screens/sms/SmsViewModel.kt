package space.altavox.ui.screens.sms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.local.SmsAutomationRuleEntity
import space.altavox.data.local.SmsBusinessConfigEntity
import space.altavox.data.local.SmsRecordEntity
import space.altavox.data.local.SmsTemplateEntity
import space.altavox.data.sms.BulkSmsTarget
import space.altavox.data.sms.GatewayResult
import space.altavox.data.sms.SmsRepository
import space.altavox.domain.sms.SmsAnalyticsSummary
import space.altavox.domain.sms.SmsCategory
import space.altavox.domain.sms.SmsSenderIdInfo
import space.altavox.nativebridge.services.SmsSyncScheduler

data class SmsCenterUiState(
    val businessId: String = "",
    val config: SmsBusinessConfigEntity? = null,
    val records: List<SmsRecordEntity> = emptyList(),
    val templates: List<SmsTemplateEntity> = emptyList(),
    val automationRules: List<SmsAutomationRuleEntity> = emptyList(),
    val senderIds: List<SmsSenderIdInfo> = emptyList(),
    val analytics: SmsAnalyticsSummary = SmsAnalyticsSummary(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val activeOtpId: String = "",
    val activeOtpPhone: String = "",
    val activeOtpExpiresInSec: Int = 0,
    val otpVerified: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SmsViewModel @Inject constructor(
    private val smsRepository: SmsRepository,
    private val syncScheduler: SmsSyncScheduler
) : ViewModel() {

    private val activeBusinessId = MutableStateFlow("")
    private val ephemeralState = MutableStateFlow(SmsEphemeralState())

    private data class SmsEphemeralState(
        val senderIds: List<SmsSenderIdInfo> = emptyList(),
        val isBusy: Boolean = false,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
        val activeOtpId: String = "",
        val activeOtpPhone: String = "",
        val activeOtpExpiresInSec: Int = 0,
        val otpVerified: Boolean = false
    )

    private val persistedFlow = activeBusinessId.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(PersistedSmsSlice())
        } else {
            combine(
                smsRepository.observeConfig(bizId).catch { emit(null) },
                smsRepository.observeRecords(bizId).catch { emit(emptyList()) },
                smsRepository.observeTemplates(bizId).catch { emit(emptyList()) },
                smsRepository.observeAutomationRules(bizId).catch { emit(emptyList()) }
            ) { config, records, templates, rules ->
                PersistedSmsSlice(
                    businessId = bizId,
                    config = config,
                    records = records,
                    templates = templates,
                    automationRules = rules
                )
            }
        }
    }

    private data class PersistedSmsSlice(
        val businessId: String = "",
        val config: SmsBusinessConfigEntity? = null,
        val records: List<SmsRecordEntity> = emptyList(),
        val templates: List<SmsTemplateEntity> = emptyList(),
        val automationRules: List<SmsAutomationRuleEntity> = emptyList()
    )

    val uiState: StateFlow<SmsCenterUiState> = combine(persistedFlow, ephemeralState) { slice, eph ->
        SmsCenterUiState(
            businessId = slice.businessId,
            config = slice.config,
            records = slice.records,
            templates = slice.templates,
            automationRules = slice.automationRules,
            senderIds = eph.senderIds,
            analytics = smsRepository.summarizeAnalytics(slice.records),
            isBusy = eph.isBusy,
            statusMessage = eph.statusMessage,
            errorMessage = eph.errorMessage,
            activeOtpId = eph.activeOtpId,
            activeOtpPhone = eph.activeOtpPhone,
            activeOtpExpiresInSec = eph.activeOtpExpiresInSec,
            otpVerified = eph.otpVerified
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SmsCenterUiState()
    )

    fun bindBusiness(businessId: String) {
        val clean = businessId.trim()
        if (clean.isBlank()) return
        if (activeBusinessId.value != clean) {
            activeBusinessId.value = clean
            viewModelScope.launch {
                smsRepository.ensureDefaultsSeeded(clean)
                syncScheduler.schedulePeriodicSync(clean)
            }
        }
    }

    fun clearBanners() {
        ephemeralState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun connectUpesi(
        businessId: String,
        backendBaseUrl: String,
        apiKeyInput: String?,
        usePlatformManagedKey: Boolean,
        defaultSenderId: String?
    ) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (
                val res = smsRepository.connectBusiness(
                    businessId = businessId,
                    backendBaseUrl = backendBaseUrl,
                    apiKeyInput = apiKeyInput,
                    usePlatformManagedKey = usePlatformManagedKey,
                    defaultSenderId = defaultSenderId
                )
            ) {
                is GatewayResult.Success -> {
                    val sendersRes = smsRepository.refreshSenderIds(businessId)
                    ephemeralState.update {
                        it.copy(
                            isBusy = false,
                            senderIds = (sendersRes as? GatewayResult.Success)?.data ?: it.senderIds,
                            statusMessage = "UPESI SMS connected & verified (${res.data.maskedApiKey.ifBlank { "ready" }})."
                        )
                    }
                    syncScheduler.enqueueImmediateDrain(businessId)
                }
                is GatewayResult.Failure -> {
                    ephemeralState.update {
                        it.copy(isBusy = false, errorMessage = res.message)
                    }
                }
            }
        }
    }

    fun saveGatewaySettings(
        businessId: String,
        backendBaseUrl: String,
        defaultSenderId: String?,
        quietHoursEnabled: Boolean?,
        quietStartHour: Int?,
        quietEndHour: Int?
    ) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val urlRes = smsRepository.saveBackendUrlOnly(businessId, backendBaseUrl)
            if (urlRes.isFailure) {
                ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = urlRes.exceptionOrNull()?.message ?: "Invalid URL")
                }
                return@launch
            }
            when (
                val res = smsRepository.updateDefaultSenderAndQuietHours(
                    businessId = businessId,
                    defaultSenderId = defaultSenderId,
                    quietHoursEnabled = quietHoursEnabled,
                    quietStartHour = quietStartHour,
                    quietEndHour = quietEndHour
                )
            ) {
                is GatewayResult.Success -> ephemeralState.update {
                    it.copy(isBusy = false, statusMessage = "SMS gateway settings saved.")
                }
                is GatewayResult.Failure -> ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun disconnectUpesi(businessId: String) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = smsRepository.disconnectBusiness(businessId)) {
                is GatewayResult.Success -> ephemeralState.update {
                    it.copy(isBusy = false, senderIds = emptyList(), statusMessage = "UPESI SMS disconnected cleanly.")
                }
                is GatewayResult.Failure -> ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun refreshBalanceAndSenders(businessId: String) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val balRes = smsRepository.refreshBalance(businessId)
            val sendersRes = smsRepository.refreshSenderIds(businessId)
            val settingsRes = smsRepository.syncSettingsFromGateway(businessId)
            val err = (balRes as? GatewayResult.Failure)?.message
                ?: (settingsRes as? GatewayResult.Failure)?.message
            ephemeralState.update {
                it.copy(
                    isBusy = false,
                    senderIds = (sendersRes as? GatewayResult.Success)?.data ?: it.senderIds,
                    statusMessage = if (balRes is GatewayResult.Success) {
                        "Balance refreshed: ${balRes.data.balanceFormatted.ifBlank { "Updated" }}"
                    } else null,
                    errorMessage = err
                )
            }
        }
    }

    fun sendSingleSms(
        businessId: String,
        branchId: String,
        rawPhone: String,
        message: String,
        category: SmsCategory,
        senderId: String,
        templateCode: String = "",
        customerId: String = "",
        customerName: String = "",
        messageLanguage: String = "sw",
        businessSupportPhone: String = "",
        queuedByUid: String = "",
        queuedByName: String = ""
    ) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = smsRepository.enqueueAndAttemptSend(
                businessId = businessId,
                branchId = branchId,
                rawPhone = rawPhone,
                message = message,
                category = category,
                senderId = senderId,
                templateCode = templateCode,
                customerId = customerId,
                customerName = customerName,
                sourceEntityType = "MANUAL_COMPOSE",
                queuedByUid = queuedByUid,
                queuedByName = queuedByName,
                businessSupportPhone = businessSupportPhone,
                messageLanguage = messageLanguage
            )
            res.onSuccess { outcome ->
                if (!outcome.sentImmediately) {
                    syncScheduler.enqueueImmediateDrain(businessId)
                }
                val isTerminalFailure = outcome.record.status in setOf("FAILED", "REJECTED", "UNDELIVERED")
                ephemeralState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = if (isTerminalFailure) null else outcome.userMessage,
                        errorMessage = if (isTerminalFailure) {
                            outcome.record.failureReason.ifBlank { outcome.userMessage }
                        } else null
                    )
                }
            }.onFailure { err ->
                ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Unable to queue SMS")
                }
            }
        }
    }

    fun sendBulkCampaign(
        businessId: String,
        branchId: String,
        senderId: String,
        templateBody: String,
        templateBodyEn: String = templateBody,
        messageLanguageMode: String = "AUTO",
        targets: List<BulkSmsTarget>,
        queuedByUid: String,
        queuedByName: String,
        businessName: String,
        currency: String,
        businessSupportPhone: String = ""
    ) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = smsRepository.sendBulkCampaign(
                businessId = businessId,
                branchId = branchId,
                senderId = senderId,
                templateBody = templateBody,
                templateBodyEn = templateBodyEn,
                messageLanguageMode = messageLanguageMode,
                targets = targets,
                queuedByUid = queuedByUid,
                queuedByName = queuedByName,
                businessName = businessName,
                currency = currency,
                businessSupportPhone = businessSupportPhone
            )
            res.onSuccess { outcome ->
                if (outcome.sentCount < outcome.queuedCount) {
                    syncScheduler.enqueueImmediateDrain(businessId)
                }
                ephemeralState.update {
                    it.copy(isBusy = false, statusMessage = outcome.userMessage)
                }
            }.onFailure { err ->
                ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Bulk SMS failed")
                }
            }
        }
    }

    fun retryPreservingReference(localId: String) {
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = smsRepository.retryRecordPreservingReference(localId)
            res.onSuccess { updated ->
                ephemeralState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "Retry processed (${updated.status}).",
                        errorMessage = updated.failureReason.takeIf { f -> updated.status == "FAILED" && f.isNotBlank() }
                    )
                }
            }.onFailure { err ->
                ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Retry failed")
                }
            }
        }
    }

    fun resendWithNewReference(localId: String, actorUid: String, actorName: String) {
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = smsRepository.resendWithNewReference(localId, actorUid, actorName)
            res.onSuccess { outcome ->
                ephemeralState.update {
                    it.copy(isBusy = false, statusMessage = "Resent with new reference: ${outcome.userMessage}")
                }
            }.onFailure { err ->
                ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Resend failed")
                }
            }
        }
    }

    fun refreshMessageStatus(localId: String) {
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = smsRepository.refreshRecordStatus(localId)) {
                is GatewayResult.Success -> ephemeralState.update {
                    it.copy(isBusy = false, statusMessage = "Status updated: ${res.data.status}")
                }
                is GatewayResult.Failure -> ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun drainQueueNow(businessId: String) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val processed = smsRepository.drainPendingQueue(businessId)
            val refreshed = smsRepository.refreshPendingDeliveryStatuses(businessId)
            ephemeralState.update {
                it.copy(
                    isBusy = false,
                    statusMessage = "Sync complete: $processed queued processed, $refreshed delivery statuses refreshed."
                )
            }
        }
    }

    fun saveTemplate(template: SmsTemplateEntity) {
        viewModelScope.launch {
            smsRepository.saveTemplate(template)
            ephemeralState.update { it.copy(statusMessage = "Template '${template.code}' saved.") }
        }
    }

    fun deleteCustomTemplate(id: String, businessId: String) {
        viewModelScope.launch {
            val deleted = smsRepository.deleteCustomTemplate(id, businessId)
            ephemeralState.update {
                it.copy(
                    statusMessage = if (deleted) "Template deleted." else null,
                    errorMessage = if (!deleted) "Protected system templates cannot be deleted." else null
                )
            }
        }
    }

    fun restoreDefaultTemplates(businessId: String) {
        viewModelScope.launch {
            smsRepository.restoreDefaultTemplates(businessId)
            ephemeralState.update { it.copy(statusMessage = "Default EN/SW SMS templates restored.") }
        }
    }

    fun saveAutomationRule(rule: SmsAutomationRuleEntity) {
        viewModelScope.launch {
            smsRepository.saveAutomationRule(rule)
            ephemeralState.update {
                it.copy(statusMessage = "${rule.titleEn} ${if (rule.enabled) "enabled" else "paused"}.")
            }
        }
    }

    fun sendOtp(
        businessId: String,
        rawPhone: String,
        brand: String,
        purpose: String = "verification"
    ) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update {
                it.copy(isBusy = true, statusMessage = null, errorMessage = null, otpVerified = false)
            }
            when (val res = smsRepository.sendOtp(businessId, rawPhone, brand, purpose)) {
                is GatewayResult.Success -> {
                    val (otpId, expiresIn) = res.data
                    ephemeralState.update {
                        it.copy(
                            isBusy = false,
                            activeOtpId = otpId,
                            activeOtpPhone = rawPhone,
                            activeOtpExpiresInSec = expiresIn,
                            otpVerified = false,
                            statusMessage = "OTP code sent to $rawPhone (expires in ${expiresIn}s)."
                        )
                    }
                }
                is GatewayResult.Failure -> ephemeralState.update {
                    it.copy(isBusy = false, errorMessage = res.message)
                }
            }
        }
    }

    fun verifyOtp(businessId: String, otpId: String, code: String) {
        if (businessId.isBlank()) return
        viewModelScope.launch {
            ephemeralState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            when (val res = smsRepository.verifyOtp(businessId, otpId, code)) {
                is GatewayResult.Success -> {
                    val ok = res.data
                    ephemeralState.update {
                        it.copy(
                            isBusy = false,
                            otpVerified = ok,
                            statusMessage = if (ok) "OTP verified successfully." else null,
                            errorMessage = if (!ok) "Invalid or expired OTP code." else null
                        )
                    }
                }
                is GatewayResult.Failure -> ephemeralState.update {
                    it.copy(isBusy = false, otpVerified = false, errorMessage = res.message)
                }
            }
        }
    }

    fun clearOtpState() {
        ephemeralState.update {
            it.copy(activeOtpId = "", activeOtpPhone = "", activeOtpExpiresInSec = 0, otpVerified = false)
        }
    }
}

package space.altavox.data.sms

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import space.altavox.data.automation.OkHttpN8nTransport
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.SmsAutomationRuleEntity
import space.altavox.data.local.SmsBusinessConfigEntity
import space.altavox.data.local.SmsDao
import space.altavox.data.local.SmsRecordEntity
import space.altavox.data.local.SmsTemplateEntity
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.sms.SmsAnalyticsSummary
import space.altavox.domain.sms.SmsBalanceInfo
import space.altavox.domain.sms.SmsCategory
import space.altavox.domain.sms.SmsDeliveryStatus
import space.altavox.domain.sms.SmsPartsCalculator
import space.altavox.domain.sms.SmsSenderIdInfo
import space.altavox.domain.sms.SmsTemplateEngine
import space.altavox.domain.sms.SmsRetryPolicy
import space.altavox.domain.sms.SmsMessageLanguageResolver
import space.altavox.domain.sms.SmsMessageLanguage

data class SmsDispatchOutcome(
    val record: SmsRecordEntity,
    val sentImmediately: Boolean,
    val duplicatePrevented: Boolean,
    val userMessage: String
)

data class BulkSmsTarget(
    val customerId: String = "",
    val customerName: String = "",
    val rawPhone: String,
    val variables: Map<String, String> = emptyMap(),
    val preferredMessageLanguage: String = "sw"
)

data class BulkSmsDispatchOutcome(
    val queuedCount: Int,
    val sentCount: Int,
    val rejectedPhones: List<String>,
    val userMessage: String
)

@Singleton
class SmsRepository @Inject constructor(
    private val smsDao: SmsDao,
    private val gatewayClient: UpesiSmsGatewayClient,
    private val prefsStore: PosPreferencesStore,
    private val keyVault: UpesiSmsKeyVault
) {
    constructor(
        smsDao: SmsDao,
        gatewayClient: UpesiSmsGatewayClient,
        prefsStore: PosPreferencesStore
    ) : this(smsDao, gatewayClient, prefsStore, UpesiSmsKeyVault.noOp())

    companion object {
        private const val EAT_ZONE_ID = "Africa/Dar_es_Salaam"
        private const val FIVE_MINUTES_MS = 5 * 60_000L

        fun createStandalone(context: Context): SmsRepository {
            val appCtx = context.applicationContext
            val db = AppDatabase.getInstance(appCtx)
            val auth = runCatching { Firebase.auth }.getOrNull()
            val keyVault = UpesiSmsKeyVault.createStandalone(appCtx)
            val gateway = UpesiSmsGatewayClient.createStandalone(
                okHttpClient = OkHttpN8nTransport.defaultOkHttpClient(),
                firebaseAuth = auth,
                directApiKeyProvider = { bizId -> keyVault.getApiKey(bizId) }
            )
            return SmsRepository(
                smsDao = db.smsDao(),
                gatewayClient = gateway,
                prefsStore = PosPreferencesStore(appCtx),
                keyVault = keyVault
            )
        }

        fun defaultAutomationRulesForBusiness(
            businessId: String,
            nowMs: Long = System.currentTimeMillis()
        ): List<SmsAutomationRuleEntity> = listOf(
            SmsAutomationRuleEntity(
                id = "${businessId}_DEBT_REMINDER",
                businessId = businessId,
                ruleKey = SmsCategory.DEBT_REMINDER.code,
                titleEn = "Automatic Customer Debt Reminders",
                titleSw = "Vikumbusho vya Madeni Moja kwa Moja",
                enabled = false,
                cooldownMinutes = 720,
                quietHoursStartEat = 21,
                quietHoursEndEat = 7,
                updatedEpochMs = nowMs
            ),
            SmsAutomationRuleEntity(
                id = "${businessId}_PAYMENT_CONFIRMATION",
                businessId = businessId,
                ruleKey = SmsCategory.PAYMENT_CONFIRMATION.code,
                titleEn = "Payment Received Confirmation SMS",
                titleSw = "SMS ya Uthibitisho wa Malipo",
                enabled = false,
                cooldownMinutes = 1,
                quietHoursStartEat = 21,
                quietHoursEndEat = 7,
                updatedEpochMs = nowMs
            ),
            SmsAutomationRuleEntity(
                id = "${businessId}_SALES_RECEIPT",
                businessId = businessId,
                ruleKey = SmsCategory.SALES_RECEIPT.code,
                titleEn = "Sales Receipt Summary SMS",
                titleSw = "SMS ya Muhtasari wa Risiti",
                enabled = false,
                cooldownMinutes = 1,
                quietHoursStartEat = 21,
                quietHoursEndEat = 7,
                updatedEpochMs = nowMs
            ),
            SmsAutomationRuleEntity(
                id = "${businessId}_INVOICE_NOTIFICATION",
                businessId = businessId,
                ruleKey = SmsCategory.INVOICE_NOTIFICATION.code,
                titleEn = "New Invoice Issued SMS",
                titleSw = "SMS ya Ankara Mpya",
                enabled = false,
                cooldownMinutes = 5,
                quietHoursStartEat = 21,
                quietHoursEndEat = 7,
                updatedEpochMs = nowMs
            ),
            SmsAutomationRuleEntity(
                id = "${businessId}_LOW_STOCK_ALERT",
                businessId = businessId,
                ruleKey = SmsCategory.LOW_STOCK_ALERT.code,
                titleEn = "Low Stock Owner SMS Alert",
                titleSw = "Tahadhari ya Bidhaa Kupungua kwa SMS",
                enabled = false,
                cooldownMinutes = 360,
                quietHoursStartEat = 21,
                quietHoursEndEat = 7,
                updatedEpochMs = nowMs
            ),
            SmsAutomationRuleEntity(
                id = "${businessId}_SECURITY_ALERT",
                businessId = businessId,
                ruleKey = SmsCategory.SECURITY_ALERT.code,
                titleEn = "Critical Security Event SMS Alert",
                titleSw = "Tahadhari ya Usalama kwa SMS",
                enabled = false,
                cooldownMinutes = 15,
                quietHoursStartEat = 21,
                quietHoursEndEat = 7,
                updatedEpochMs = nowMs
            )
        )
    }

    fun observeRecords(businessId: String): Flow<List<SmsRecordEntity>> = smsDao.observeRecords(businessId)

    fun observeTemplates(businessId: String): Flow<List<SmsTemplateEntity>> = smsDao.observeTemplates(businessId)

    fun observeAutomationRules(businessId: String): Flow<List<SmsAutomationRuleEntity>> =
        smsDao.observeAutomationRules(businessId)

    fun observeConfig(businessId: String): Flow<SmsBusinessConfigEntity?> = smsDao.observeConfig(businessId)

    suspend fun getConfig(businessId: String): SmsBusinessConfigEntity? = smsDao.getConfig(businessId)

    suspend fun ensureDefaultsSeeded(businessId: String) {
        if (businessId.isBlank()) return
        val nowMs = System.currentTimeMillis()
        if (smsDao.getTemplates(businessId).isEmpty()) {
            smsDao.upsertTemplates(SmsTemplateEngine.defaultEntitiesForBusiness(businessId, nowMs))
        }
        if (smsDao.getAutomationRules(businessId).isEmpty()) {
            smsDao.upsertAutomationRules(defaultAutomationRulesForBusiness(businessId, nowMs))
        }
        if (smsDao.getConfig(businessId) == null) {
            val prefs = runCatching { prefsStore.preferencesFlow.first() }.getOrNull()
            smsDao.upsertConfig(
                SmsBusinessConfigEntity(
                    businessId = businessId,
                    backendBaseUrl = prefs?.smsBackendBaseUrl.orEmpty(),
                    updatedEpochMs = nowMs
                )
            )
        }
    }

    suspend fun saveBackendUrlOnly(businessId: String, backendBaseUrl: String): Result<String> {
        val validated = gatewayClient.validateBackendUrl(backendBaseUrl)
        return validated.onSuccess { cleanUrl ->
            prefsStore.setSmsGatewayPreferences(cleanUrl, featureEnabled = true)
            val current = smsDao.getConfig(businessId) ?: SmsBusinessConfigEntity(businessId = businessId)
            smsDao.upsertConfig(
                current.copy(
                    backendBaseUrl = cleanUrl,
                    updatedEpochMs = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun connectBusiness(
        businessId: String,
        backendBaseUrl: String,
        apiKeyInput: String?,
        usePlatformManagedKey: Boolean,
        defaultSenderId: String?
    ): GatewayResult<SmsBusinessConfigEntity> {
        val validatedUrl = gatewayClient.validateBackendUrl(backendBaseUrl).getOrElse { err ->
            return GatewayResult.Failure(
                httpStatus = 400,
                errorCode = "invalid_backend_url",
                message = err.message ?: "Invalid Cloud Run SMS backend URL."
            )
        }
        prefsStore.setSmsGatewayPreferences(validatedUrl, featureEnabled = true)

        val cleanApiKey = apiKeyInput?.trim()?.takeIf { it.isNotBlank() }
        val isDirect = gatewayClient.isDirectMode(validatedUrl)
        return when (
            val res = gatewayClient.connectBusiness(
                baseUrl = validatedUrl,
                businessId = businessId,
                apiKeyInput = cleanApiKey,
                usePlatformFallbackKey = usePlatformManagedKey,
                defaultSenderId = defaultSenderId
            )
        ) {
            is GatewayResult.Success -> {
                if (isDirect && cleanApiKey != null) {
                    keyVault.saveApiKey(businessId, cleanApiKey)
                }
                val entity = mapSettingsToEntity(businessId, validatedUrl, res.data)
                smsDao.upsertConfig(entity)
                GatewayResult.Success(entity, res.httpStatus)
            }
            is GatewayResult.Failure -> {
                val current = smsDao.getConfig(businessId) ?: SmsBusinessConfigEntity(businessId = businessId)
                smsDao.upsertConfig(
                    current.copy(
                        backendBaseUrl = validatedUrl,
                        lastError = res.message,
                        updatedEpochMs = System.currentTimeMillis()
                    )
                )
                res
            }
        }
    }

    suspend fun syncSettingsFromGateway(businessId: String): GatewayResult<SmsBusinessConfigEntity> {
        val baseUrl = resolveBackendUrl(businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(
                httpStatus = 400,
                errorCode = "backend_not_configured",
                message = "Configure UPESI SMS URL first."
            )
        }
        val current = smsDao.getConfig(businessId)
        return when (val res = gatewayClient.getSettings(baseUrl, businessId)) {
            is GatewayResult.Success -> {
                val isDirect = gatewayClient.isDirectMode(baseUrl)
                val baseEntity = mapSettingsToEntity(businessId, baseUrl, res.data)
                val merged = if (isDirect && current != null) {
                    baseEntity.copy(
                        defaultSenderId = current.defaultSenderId.ifBlank { baseEntity.defaultSenderId },
                        sendingPaused = current.sendingPaused,
                        lastError = if (current.sendingPaused) current.lastError else baseEntity.lastError
                    )
                } else {
                    baseEntity
                }
                smsDao.upsertConfig(merged)
                GatewayResult.Success(merged, res.httpStatus)
            }
            is GatewayResult.Failure -> res
        }
    }

    suspend fun updateDefaultSenderAndQuietHours(
        businessId: String,
        defaultSenderId: String?,
        quietHoursEnabled: Boolean?,
        quietStartHour: Int?,
        quietEndHour: Int?
    ): GatewayResult<SmsBusinessConfigEntity> {
        val baseUrl = resolveBackendUrl(businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(400, "backend_not_configured", "Configure UPESI SMS URL first.")
        }
        if (gatewayClient.isDirectMode(baseUrl)) {
            val current = smsDao.getConfig(businessId)
                ?: SmsBusinessConfigEntity(businessId = businessId, backendBaseUrl = baseUrl)
            val updated = current.copy(
                defaultSenderId = defaultSenderId?.trim() ?: current.defaultSenderId,
                updatedEpochMs = System.currentTimeMillis()
            )
            smsDao.upsertConfig(updated)
            return GatewayResult.Success(updated)
        }
        return when (
            val res = gatewayClient.updateSettings(
                baseUrl = baseUrl,
                businessId = businessId,
                defaultSenderId = defaultSenderId,
                quietHoursEnabled = quietHoursEnabled,
                quietStartHour = quietStartHour,
                quietEndHour = quietEndHour
            )
        ) {
            is GatewayResult.Success -> {
                val entity = mapSettingsToEntity(businessId, baseUrl, res.data)
                smsDao.upsertConfig(entity)
                GatewayResult.Success(entity, res.httpStatus)
            }
            is GatewayResult.Failure -> res
        }
    }

    suspend fun disconnectBusiness(businessId: String): GatewayResult<SmsBusinessConfigEntity> {
        val baseUrl = resolveBackendUrl(businessId)
        keyVault.deleteApiKey(businessId)
        if (baseUrl.isBlank() || gatewayClient.isDirectMode(baseUrl)) {
            val cleared = SmsBusinessConfigEntity(
                businessId = businessId,
                backendBaseUrl = baseUrl,
                updatedEpochMs = System.currentTimeMillis()
            )
            smsDao.upsertConfig(cleared)
            return GatewayResult.Success(cleared)
        }
        return when (val res = gatewayClient.disconnectBusiness(baseUrl, businessId)) {
            is GatewayResult.Success -> {
                val entity = mapSettingsToEntity(businessId, baseUrl, res.data)
                smsDao.upsertConfig(entity)
                GatewayResult.Success(entity, res.httpStatus)
            }
            is GatewayResult.Failure -> res
        }
    }

    suspend fun refreshBalance(businessId: String): GatewayResult<SmsBalanceInfo> {
        val baseUrl = resolveBackendUrl(businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(400, "backend_not_configured", "Configure UPESI SMS URL first.")
        }
        return when (val res = gatewayClient.getBalance(baseUrl, businessId)) {
            is GatewayResult.Success -> {
                val current = smsDao.getConfig(businessId)
                    ?: SmsBusinessConfigEntity(businessId = businessId, backendBaseUrl = baseUrl)
                // Per UPESI docs: GET /v1/me keeps working during sending_paused and never reports the pause.
                // Preserve sendingPaused and lastError until an actual send succeeds.
                smsDao.upsertConfig(
                    current.copy(
                        cachedBalanceCredits = res.data.credits,
                        cachedBalanceFormatted = res.data.balanceFormatted,
                        cachedCurrency = res.data.currency,
                        accountName = res.data.accountName.ifBlank { current.accountName },
                        environment = res.data.environment.ifBlank { current.environment },
                        lastBalanceCheckedEpochMs = res.data.fetchedAtEpochMs,
                        sendingPaused = current.sendingPaused,
                        lastError = if (current.sendingPaused) current.lastError else "",
                        updatedEpochMs = System.currentTimeMillis()
                    )
                )
                res
            }
            is GatewayResult.Failure -> res
        }
    }

    suspend fun refreshSenderIds(businessId: String): GatewayResult<List<SmsSenderIdInfo>> {
        val baseUrl = resolveBackendUrl(businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(400, "backend_not_configured", "Configure Cloud Run SMS backend URL first.")
        }
        return when (val res = gatewayClient.getSenderIds(baseUrl, businessId)) {
            is GatewayResult.Success -> {
                val current = smsDao.getConfig(businessId) ?: SmsBusinessConfigEntity(businessId = businessId, backendBaseUrl = baseUrl)
                val json = JSONArray().apply { res.data.forEach { put(it.senderId) } }.toString()
                val resolvedDefault = res.data.firstOrNull { it.isDefault }?.senderId ?: current.defaultSenderId
                smsDao.upsertConfig(
                    current.copy(
                        defaultSenderId = resolvedDefault,
                        senderIdsJson = json,
                        updatedEpochMs = System.currentTimeMillis()
                    )
                )
                res
            }
            is GatewayResult.Failure -> res
        }
    }

    suspend fun enqueueAndAttemptSend(
        businessId: String,
        branchId: String,
        rawPhone: String,
        message: String,
        category: SmsCategory,
        senderId: String = "",
        templateCode: String = "",
        customerId: String = "",
        customerName: String = "",
        sourceEntityType: String = "",
        sourceEntityId: String = "",
        reference: String = "",
        queuedByUid: String = "",
        queuedByName: String = "",
        messageType: String = if (category == SmsCategory.BULK_CAMPAIGN) "promotional" else "transactional",
        businessSupportPhone: String = "",
        messageLanguage: String = "sw"
    ): Result<SmsDispatchOutcome> {
        val normalizedPhone = SmsPartsCalculator.normalizeTanzaniaPhone(rawPhone)
            ?: return Result.failure(
                IllegalArgumentException("Invalid Tanzania phone format. Use 07XXXXXXXX or 255XXXXXXXXX.")
            )
        val resolvedLanguage = SmsMessageLanguageResolver.resolve(manualOverride = messageLanguage)
        val trimmedMessage = SmsMessageFooter.appendIfRequired(
            message = message,
            category = category,
            businessSupportPhone = businessSupportPhone,
            language = resolvedLanguage
        ) ?: return Result.failure(
            IllegalStateException("A valid business support number is required for this customer-facing message.")
        )
        val parts = SmsPartsCalculator.calculate(trimmedMessage)
        if (!parts.isValid) {
            return Result.failure(IllegalArgumentException(parts.rejectionReason))
        }

        val resolvedRef = reference.trim().ifBlank { "upos_${businessId}_${UUID.randomUUID()}" }
        val existingByRef = smsDao.findByReference(businessId, resolvedRef)
        if (existingByRef != null) {
            return Result.success(
                SmsDispatchOutcome(
                    record = existingByRef,
                    sentImmediately = false,
                    duplicatePrevented = true,
                    userMessage = "Duplicate SMS reference prevented ($resolvedRef)."
                )
            )
        }

        val cfg = smsDao.getConfig(businessId)
        val resolvedSender = senderId.trim().ifBlank { cfg?.defaultSenderId.orEmpty() }
        val nowMs = System.currentTimeMillis()
        val record = SmsRecordEntity(
            localId = UUID.randomUUID().toString(),
            businessId = businessId,
            branchId = branchId,
            reference = resolvedRef,
            recipientPhone = normalizedPhone,
            customerId = customerId,
            customerName = customerName,
            senderId = resolvedSender,
            category = category.code,
            templateCode = templateCode,
            messageBody = trimmedMessage,
            encoding = parts.encoding.name,
            partsCount = parts.partsCount,
            status = SmsDeliveryStatus.LOCALLY_QUEUED.code,
            sourceEntityType = sourceEntityType,
            sourceEntityId = sourceEntityId,
            nextAttemptEpochMs = nowMs,
            queuedByUid = queuedByUid,
            queuedByName = queuedByName,
            createdEpochMs = nowMs,
            updatedEpochMs = nowMs
        )

        val insertedRowId = smsDao.insertIgnore(record)
        if (insertedRowId == -1L) {
            val replay = smsDao.findByReference(businessId, resolvedRef) ?: record
            return Result.success(
                SmsDispatchOutcome(
                    record = replay,
                    sentImmediately = false,
                    duplicatePrevented = true,
                    userMessage = "Duplicate SMS reference prevented."
                )
            )
        }

        val dispatched = dispatchSingleRecord(record, messageType)
        val sentNow = dispatched.status in setOf(
            SmsDeliveryStatus.QUEUED.code,
            SmsDeliveryStatus.PROCESSING.code,
            SmsDeliveryStatus.SENT.code,
            SmsDeliveryStatus.DELIVERED.code
        )
        val feedback = when {
            sentNow -> "SMS submitted to UPESI (${dispatched.status})"
            dispatched.status == SmsDeliveryStatus.FAILED.code -> dispatched.failureReason.ifBlank { "SMS rejected" }
            else -> "Saved offline; queued for automatic retry"
        }
        return Result.success(
            SmsDispatchOutcome(
                record = dispatched,
                sentImmediately = sentNow,
                duplicatePrevented = false,
                userMessage = feedback
            )
        )
    }

    suspend fun dispatchSingleRecord(
        record: SmsRecordEntity,
        messageType: String = if (record.category == SmsCategory.BULK_CAMPAIGN.code) "promotional" else "transactional"
    ): SmsRecordEntity {
        val baseUrl = resolveBackendUrl(record.businessId)
        val cfg = smsDao.getConfig(record.businessId)
        val nowMs = System.currentTimeMillis()
        if (baseUrl.isBlank() || cfg == null || !cfg.connected) {
            val waiting = record.copy(
                status = SmsDeliveryStatus.LOCALLY_QUEUED.code,
                failureReason = "UPESI SMS gateway not connected yet",
                nextAttemptEpochMs = nowMs + 60_000L,
                updatedEpochMs = nowMs
            )
            smsDao.upsertRecord(waiting)
            return waiting
        }

        return when (
            val res = gatewayClient.sendSingleSms(
                baseUrl = baseUrl,
                businessId = record.businessId,
                branchId = record.branchId,
                actorName = record.queuedByName,
                to = record.recipientPhone,
                message = record.messageBody,
                senderId = record.senderId.ifBlank { cfg.defaultSenderId },
                reference = record.reference,
                category = record.category,
                messageType = messageType,
                customerId = record.customerId,
                customerName = record.customerName,
                sourceEntityType = record.sourceEntityType,
                sourceEntityId = record.sourceEntityId
            )
        ) {
            is GatewayResult.Success -> {
                val mappedStatus = SmsDeliveryStatus.fromCode(res.data.status).code
                val updated = record.copy(
                    providerMessageId = res.data.providerMessageId,
                    providerBulkId = res.data.providerBatchId,
                    senderId = res.data.senderId.ifBlank { record.senderId },
                    partsCount = res.data.partsCount.coerceAtLeast(1),
                    creditsUsed = res.data.creditsUsed,
                    status = mappedStatus,
                    providerStatusRaw = res.data.status,
                    failureReason = "",
                    errorCode = "",
                    httpStatus = res.httpStatus,
                    sentEpochMs = nowMs,
                    updatedEpochMs = nowMs
                )
                smsDao.upsertRecord(updated)
                if (res.data.balanceAfter != null) {
                    smsDao.upsertConfig(
                        cfg.copy(
                            cachedBalanceCredits = res.data.balanceAfter,
                            cachedBalanceFormatted = "%.0f credits".format(res.data.balanceAfter),
                            lastBalanceCheckedEpochMs = nowMs,
                            sendingPaused = false,
                            lastError = "",
                            updatedEpochMs = nowMs
                        )
                    )
                } else if (cfg.sendingPaused) {
                    smsDao.upsertConfig(
                        cfg.copy(
                            sendingPaused = false,
                            lastError = "",
                            updatedEpochMs = nowMs
                        )
                    )
                }
                updated
            }
            is GatewayResult.Failure -> {
                val nextRetries = record.retryCount + 1
                val backoffMs = if (res.isSendingPaused) {
                    FIVE_MINUTES_MS
                } else {
                    (1L shl nextRetries.coerceAtMost(5)) * 30_000L
                }
                val nextStatus = when {
                    res.isOffline -> SmsDeliveryStatus.LOCALLY_QUEUED.code
                    res.isRetryable && SmsRetryPolicy.canRetryAfterFailedAttempt(nextRetries, record.maxRetries) -> SmsDeliveryStatus.AWAITING_RETRY.code
                    else -> SmsDeliveryStatus.FAILED.code
                }
                val updated = record.copy(
                    status = nextStatus,
                    errorCode = res.errorCode,
                    failureReason = res.message,
                    httpStatus = res.httpStatus,
                    retryCount = if (res.isOffline) record.retryCount else nextRetries,
                    nextAttemptEpochMs = nowMs + backoffMs,
                    updatedEpochMs = nowMs
                )
                smsDao.upsertRecord(updated)
                if (res.isSendingPaused || res.httpStatus in setOf(401, 402, 403)) {
                    smsDao.upsertConfig(
                        cfg.copy(
                            sendingPaused = res.isSendingPaused || cfg.sendingPaused,
                            lastError = res.message,
                            updatedEpochMs = nowMs
                        )
                    )
                }
                updated
            }
        }
    }

    /** Retries a queued or failed message preserving its original idempotency reference. */
    suspend fun retryRecordPreservingReference(localId: String): Result<SmsRecordEntity> {
        val existing = smsDao.findByLocalId(localId)
            ?: return Result.failure(IllegalArgumentException("SMS record not found"))
        if (existing.status == SmsDeliveryStatus.UNKNOWN.code) {
            return Result.failure(
                IllegalStateException("Message has UNKNOWN provider status. Refresh status first or confirm Resend.")
            )
        }
        val nowMs = System.currentTimeMillis()
        if (existing.category == SmsCategory.OTP.code && nowMs - existing.createdEpochMs > FIVE_MINUTES_MS) {
            return Result.failure(IllegalStateException("Expired OTP messages cannot be retried."))
        }
        val reset = existing.copy(
            status = SmsDeliveryStatus.LOCALLY_QUEUED.code,
            retryCount = 0,
            nextAttemptEpochMs = nowMs,
            updatedEpochMs = nowMs
        )
        smsDao.upsertRecord(reset)
        return Result.success(dispatchSingleRecord(reset))
    }

    /** Explicit manual resend creates a new idempotency reference after user confirmation. */
    suspend fun resendWithNewReference(
        localId: String,
        actorUid: String,
        actorName: String
    ): Result<SmsDispatchOutcome> {
        val existing = smsDao.findByLocalId(localId)
            ?: return Result.failure(IllegalArgumentException("SMS record not found"))
        if (existing.category == SmsCategory.OTP.code) {
            return Result.failure(IllegalStateException("OTP codes must be regenerated via OTP flow, not resent."))
        }
        return enqueueAndAttemptSend(
            businessId = existing.businessId,
            branchId = existing.branchId,
            rawPhone = existing.recipientPhone,
            message = existing.messageBody,
            category = SmsCategory.fromCode(existing.category),
            senderId = existing.senderId,
            templateCode = existing.templateCode,
            customerId = existing.customerId,
            customerName = existing.customerName,
            sourceEntityType = existing.sourceEntityType,
            sourceEntityId = existing.sourceEntityId,
            reference = "upos_${existing.businessId}_${UUID.randomUUID()}",
            queuedByUid = actorUid,
            queuedByName = actorName
        )
    }

    suspend fun sendBulkCampaign(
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
    ): Result<BulkSmsDispatchOutcome> {
        if (targets.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least one customer recipient."))
        }
        val baseUrl = resolveBackendUrl(businessId)
        val cfg = smsDao.getConfig(businessId)
        val resolvedSender = senderId.trim().ifBlank { cfg?.defaultSenderId.orEmpty() }
        val batchRef = "bulk_${businessId}_${UUID.randomUUID()}"
        val nowMs = System.currentTimeMillis()
        val rejected = mutableListOf<String>()
        val prepared = mutableListOf<SmsRecordEntity>()
        val seenPhones = mutableSetOf<String>()

        for (target in targets) {
            val normalized = SmsPartsCalculator.normalizeTanzaniaPhone(target.rawPhone)
            if (normalized == null) {
                rejected.add("${target.customerName.ifBlank { target.rawPhone }} (invalid phone)")
                continue
            }
            if (!seenPhones.add(normalized)) continue
            val vars = buildMap {
                putAll(target.variables)
                putIfAbsent("customer_name", target.customerName.ifBlank { "Customer" })
                putIfAbsent("business_name", businessName)
                putIfAbsent("currency", currency)
            }
            val language = SmsMessageLanguageResolver.resolve(
                manualOverride = messageLanguageMode.takeIf { it != "AUTO" },
                customerPreference = target.preferredMessageLanguage
            )
            val selectedBody = if (language == SmsMessageLanguage.SWAHILI) templateBody else templateBodyEn
            val localizedVars = vars.toMutableMap().apply {
                val localizedDebtDetails = if (language == SmsMessageLanguage.SWAHILI) {
                    this["debt_details_sw"]
                } else {
                    this["debt_details_en"]
                }
                if (!localizedDebtDetails.isNullOrBlank()) this["debt_details"] = localizedDebtDetails
                this["due_date"] = this["due_date"]?.let { SmsTemplateEngine.formatFullDate(it, language) }.orEmpty()
            }
            val renderedTemplate = SmsTemplateEngine.render(selectedBody, localizedVars).trim()
            val rendered = SmsMessageFooter.appendIfRequired(
                message = renderedTemplate,
                category = SmsCategory.BULK_CAMPAIGN,
                businessSupportPhone = businessSupportPhone,
                language = language
            )
            if (rendered == null) {
                rejected.add("${target.customerName.ifBlank { normalized }} (missing business support number)")
                continue
            }
            if (SmsTemplateEngine.extractUnresolvedPlaceholders(rendered).isNotEmpty()) {
                rejected.add("${target.customerName.ifBlank { normalized }} (missing template data)")
                continue
            }
            val parts = SmsPartsCalculator.calculate(rendered)
            if (!parts.isValid) {
                rejected.add("${target.customerName.ifBlank { normalized }} (${parts.rejectionReason})")
                continue
            }
            val itemRef = "${batchRef}_${prepared.size + 1}"
            prepared.add(
                SmsRecordEntity(
                    localId = UUID.randomUUID().toString(),
                    businessId = businessId,
                    branchId = branchId,
                    reference = itemRef,
                    providerBulkId = batchRef,
                    recipientPhone = normalized,
                    customerId = target.customerId,
                    customerName = target.customerName,
                    senderId = resolvedSender,
                    category = SmsCategory.BULK_CAMPAIGN.code,
                    messageBody = rendered,
                    encoding = parts.encoding.name,
                    partsCount = parts.partsCount,
                    status = SmsDeliveryStatus.LOCALLY_QUEUED.code,
                    sourceEntityType = "BULK_CAMPAIGN",
                    sourceEntityId = batchRef,
                    nextAttemptEpochMs = nowMs,
                    queuedByUid = queuedByUid,
                    queuedByName = queuedByName,
                    createdEpochMs = nowMs,
                    updatedEpochMs = nowMs
                )
            )
        }

        if (prepared.isEmpty()) {
            return Result.failure(IllegalArgumentException("No valid Tanzania mobile numbers found for bulk SMS."))
        }

        prepared.forEach { smsDao.insertIgnore(it) }

        if (baseUrl.isBlank() || cfg == null || !cfg.connected) {
            return Result.success(
                BulkSmsDispatchOutcome(
                    queuedCount = prepared.size,
                    sentCount = 0,
                    rejectedPhones = rejected,
                    userMessage = "Queued ${prepared.size} SMS offline; connect UPESI SMS to dispatch."
                )
            )
        }

        val payload = prepared.map { Triple(it.recipientPhone, it.messageBody, it.reference) }
        return when (
            val res = gatewayClient.sendBulkSms(
                baseUrl = baseUrl,
                businessId = businessId,
                branchId = branchId,
                actorName = queuedByName,
                senderId = resolvedSender,
                reference = batchRef,
                messages = payload
            )
        ) {
            is GatewayResult.Success -> {
                val byRef = res.data.associateBy { it.reference }
                var sent = 0
                var retryCount = 0
                var anySendingPaused = false
                var firstPausedReason = ""
                val balanceAfter = res.data.firstOrNull { it.balanceAfter != null }?.balanceAfter
                prepared.forEach { rec ->
                    val resp = byRef[rec.reference]
                    val nextStatus = if (resp != null) {
                        SmsDeliveryStatus.fromCode(resp.status).code
                    } else {
                        SmsDeliveryStatus.QUEUED.code
                    }
                    val itemErrorCode = resp?.errorCode.orEmpty()
                    val isPausedItem = itemErrorCode == "sending_paused"
                    if (isPausedItem) {
                        anySendingPaused = true
                        if (firstPausedReason.isBlank()) {
                            firstPausedReason = resp?.errorMessage?.ifBlank {
                                "UPESI sending is temporarily paused (503)."
                            } ?: "UPESI sending is temporarily paused (503)."
                        }
                    }
                    when (nextStatus) {
                        SmsDeliveryStatus.AWAITING_RETRY.code,
                        SmsDeliveryStatus.LOCALLY_QUEUED.code -> retryCount++
                        SmsDeliveryStatus.FAILED.code,
                        SmsDeliveryStatus.UNDELIVERED.code,
                        SmsDeliveryStatus.REJECTED.code -> Unit
                        else -> sent++
                    }
                    smsDao.upsertRecord(
                        rec.copy(
                            providerMessageId = resp?.providerMessageId.orEmpty(),
                            providerBulkId = resp?.providerBatchId.orEmpty().ifBlank { batchRef },
                            creditsUsed = resp?.creditsUsed ?: 0,
                            partsCount = resp?.partsCount?.coerceAtLeast(1) ?: rec.partsCount,
                            status = nextStatus,
                            providerStatusRaw = resp?.status.orEmpty(),
                            errorCode = itemErrorCode,
                            failureReason = resp?.errorMessage.orEmpty(),
                            nextAttemptEpochMs = if (isPausedItem) nowMs + FIVE_MINUTES_MS else rec.nextAttemptEpochMs,
                            sentEpochMs = if (nextStatus == SmsDeliveryStatus.AWAITING_RETRY.code || nextStatus == SmsDeliveryStatus.FAILED.code) 0L else nowMs,
                            updatedEpochMs = nowMs
                        )
                    )
                }
                if (anySendingPaused) {
                    smsDao.upsertConfig(
                        cfg.copy(
                            cachedBalanceCredits = balanceAfter ?: cfg.cachedBalanceCredits,
                            cachedBalanceFormatted = balanceAfter?.let { "%.0f credits".format(it) } ?: cfg.cachedBalanceFormatted,
                            lastBalanceCheckedEpochMs = if (balanceAfter != null) nowMs else cfg.lastBalanceCheckedEpochMs,
                            sendingPaused = true,
                            lastError = firstPausedReason,
                            updatedEpochMs = nowMs
                        )
                    )
                } else if (balanceAfter != null || (sent > 0 && cfg.sendingPaused)) {
                    smsDao.upsertConfig(
                        cfg.copy(
                            cachedBalanceCredits = balanceAfter ?: cfg.cachedBalanceCredits,
                            cachedBalanceFormatted = balanceAfter?.let { "%.0f credits".format(it) } ?: cfg.cachedBalanceFormatted,
                            lastBalanceCheckedEpochMs = if (balanceAfter != null) nowMs else cfg.lastBalanceCheckedEpochMs,
                            sendingPaused = if (sent > 0) false else cfg.sendingPaused,
                            lastError = if (sent > 0) "" else cfg.lastError,
                            updatedEpochMs = nowMs
                        )
                    )
                }
                val summary = if (retryCount > 0) {
                    "Submitted $sent/${prepared.size} bulk SMS; $retryCount queued for automatic retry."
                } else {
                    "Submitted $sent/${prepared.size} bulk SMS to UPESI."
                }
                Result.success(
                    BulkSmsDispatchOutcome(
                        queuedCount = prepared.size,
                        sentCount = sent,
                        rejectedPhones = rejected,
                        userMessage = summary
                    )
                )
            }
            is GatewayResult.Failure -> {
                val nextStatus = if (res.isOffline || res.isRetryable) {
                    SmsDeliveryStatus.AWAITING_RETRY.code
                } else {
                    SmsDeliveryStatus.FAILED.code
                }
                val backoffMs = if (res.isSendingPaused) FIVE_MINUTES_MS else 60_000L
                prepared.forEach { rec ->
                    smsDao.upsertRecord(
                        rec.copy(
                            status = nextStatus,
                            errorCode = res.errorCode,
                            failureReason = res.message,
                            httpStatus = res.httpStatus,
                            nextAttemptEpochMs = nowMs + backoffMs,
                            updatedEpochMs = nowMs
                        )
                    )
                }
                if (res.isSendingPaused || res.httpStatus in setOf(401, 402, 403)) {
                    smsDao.upsertConfig(
                        cfg.copy(
                            sendingPaused = res.isSendingPaused || cfg.sendingPaused,
                            lastError = res.message,
                            updatedEpochMs = nowMs
                        )
                    )
                }
                Result.success(
                    BulkSmsDispatchOutcome(
                        queuedCount = prepared.size,
                        sentCount = 0,
                        rejectedPhones = rejected,
                        userMessage = res.message
                    )
                )
            }
        }
    }

    suspend fun refreshRecordStatus(localId: String): GatewayResult<SmsRecordEntity> {
        val existing = smsDao.findByLocalId(localId)
            ?: return GatewayResult.Failure(404, "not_found", "SMS record not found.")
        val baseUrl = resolveBackendUrl(existing.businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(400, "backend_not_configured", "Configure Cloud Run SMS backend URL first.")
        }
        val remoteId = existing.providerMessageId.ifBlank { existing.reference }
        return when (
            val res = gatewayClient.refreshMessageStatus(
                baseUrl = baseUrl,
                businessId = existing.businessId,
                recordId = remoteId,
                referenceFallback = existing.reference
            )
        ) {
            is GatewayResult.Success -> {
                val nowMs = System.currentTimeMillis()
                val mapped = SmsDeliveryStatus.fromCode(res.data.status).code
                val updated = existing.copy(
                    status = mapped,
                    providerStatusRaw = res.data.status,
                    providerMessageId = res.data.providerMessageId.ifBlank { existing.providerMessageId },
                    creditsUsed = if (res.data.creditsUsed > 0) res.data.creditsUsed else existing.creditsUsed,
                    deliveredEpochMs = if (mapped == SmsDeliveryStatus.DELIVERED.code) nowMs else existing.deliveredEpochMs,
                    updatedEpochMs = nowMs
                )
                smsDao.upsertRecord(updated)
                GatewayResult.Success(updated, res.httpStatus)
            }
            is GatewayResult.Failure -> res
        }
    }

    suspend fun sendOtp(
        businessId: String,
        rawPhone: String,
        brand: String,
        purpose: String = "verification"
    ): GatewayResult<Pair<String, Int>> {
        val baseUrl = resolveBackendUrl(businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(400, "backend_not_configured", "Configure UPESI SMS URL first.")
        }
        val normalized = SmsPartsCalculator.normalizeTanzaniaPhone(rawPhone)
            ?: return GatewayResult.Failure(422, "invalid_phone", "Enter a valid Tanzania mobile number (07XX / 255...).")
        return gatewayClient.sendOtp(baseUrl, businessId, normalized, brand.ifBlank { "Universal POS" }, purpose)
    }

    suspend fun verifyOtp(
        businessId: String,
        otpId: String,
        code: String
    ): GatewayResult<Boolean> {
        val baseUrl = resolveBackendUrl(businessId)
        if (baseUrl.isBlank()) {
            return GatewayResult.Failure(400, "backend_not_configured", "Configure UPESI SMS URL first.")
        }
        if (otpId.isBlank() || code.trim().length < 4) {
            return GatewayResult.Failure(422, "invalid_otp", "Enter the OTP verification code you received.")
        }
        return gatewayClient.verifyOtp(baseUrl, businessId, otpId.trim(), code.trim())
    }

    suspend fun drainPendingQueue(businessId: String? = null): Int {
        val nowMs = System.currentTimeMillis()
        val due = if (businessId.isNullOrBlank()) {
            smsDao.getAllDueQueued(nowMs, limit = 50)
        } else {
            smsDao.getDueQueuedForBusiness(businessId, nowMs, limit = 50)
        }
        var processed = 0
        for (item in due) {
            if (item.category == SmsCategory.OTP.code && nowMs - item.createdEpochMs > FIVE_MINUTES_MS) {
                smsDao.upsertRecord(
                    item.copy(
                        status = SmsDeliveryStatus.FAILED.code,
                        errorCode = "otp_expired",
                        failureReason = "OTP expired before network retry.",
                        updatedEpochMs = nowMs
                    )
                )
                continue
            }
            val result = dispatchSingleRecord(item)
            processed++
            if (result.errorCode == "sending_paused") break
        }
        return processed
    }

    suspend fun refreshPendingDeliveryStatuses(businessId: String): Int {
        val baseUrl = resolveBackendUrl(businessId)
        val pending = smsDao.getPendingDeliveryRefresh(businessId, limit = 100)
        if (pending.isEmpty()) return 0
        var refreshed = 0
        val withProviderId = pending.filter { it.providerMessageId.isNotBlank() }
        val handledLocalIds = mutableSetOf<String>()
        if (baseUrl.isNotBlank() && gatewayClient.isDirectMode(baseUrl) && withProviderId.isNotEmpty()) {
            val byMsgId = withProviderId.associateBy { it.providerMessageId }
            val batchRes = gatewayClient.refreshMessageStatusesBatch(
                baseUrl = baseUrl,
                businessId = businessId,
                messageIds = withProviderId.map { it.providerMessageId }
            )
            if (batchRes is GatewayResult.Success) {
                val nowMs = System.currentTimeMillis()
                batchRes.data.forEach { item ->
                    val existing = byMsgId[item.providerMessageId] ?: return@forEach
                    val mapped = SmsDeliveryStatus.fromCode(item.status).code
                    smsDao.upsertRecord(
                        existing.copy(
                            status = mapped,
                            providerStatusRaw = item.status,
                            creditsUsed = if (item.creditsUsed > 0) item.creditsUsed else existing.creditsUsed,
                            deliveredEpochMs = if (mapped == SmsDeliveryStatus.DELIVERED.code) nowMs else existing.deliveredEpochMs,
                            updatedEpochMs = nowMs
                        )
                    )
                    handledLocalIds.add(existing.localId)
                    refreshed++
                }
            }
        }
        for (item in pending) {
            if (item.localId in handledLocalIds) continue
            if (refreshRecordStatus(item.localId) is GatewayResult.Success) {
                refreshed++
            }
        }
        return refreshed
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun dispatchAutomatedEventIfEligible(
        businessId: String,
        branchId: String,
        category: SmsCategory,
        rawPhone: String,
        customerId: String = "",
        customerName: String = "",
        sourceEntityType: String,
        sourceEntityId: String,
        variables: Map<String, String>,
        isSwahili: Boolean,
        customerLanguage: String? = null,
        messageLanguageOverride: String? = null,
        businessSupportPhone: String? = null,
        respectQuietHours: Boolean = true
    ): SmsDispatchOutcome? {
        if (businessId.isBlank() || rawPhone.isBlank()) return null
        ensureDefaultsSeeded(businessId)

        val cfg = smsDao.getConfig(businessId) ?: return null
        if (!cfg.connected || !cfg.providerEnabled || cfg.backendBaseUrl.isBlank()) return null

        val fallbackRuleKey = when (category) {
            SmsCategory.PARTIAL_PAYMENT -> SmsCategory.PAYMENT_CONFIRMATION.code
            SmsCategory.INVOICE_OVERDUE -> SmsCategory.INVOICE_NOTIFICATION.code
            else -> category.code
        }
        val rule = smsDao.getAutomationRule(businessId, category.code)
            ?: smsDao.getAutomationRule(businessId, fallbackRuleKey)
            ?: return null
        if (!rule.enabled) return null
        if (rule.branchId.isNotBlank() && branchId.isNotBlank() && rule.branchId != branchId) return null

        if (respectQuietHours) {
            val eatHour = ZonedDateTime.now(ZoneId.of(EAT_ZONE_ID)).hour
            if (CustomerDebtEngine.isInsideQuietHours(eatHour, rule.quietHoursStartEat, rule.quietHoursEndEat)) {
                return null
            }
        }

        val targetPhone = rule.recipientOverridePhone.ifBlank { rawPhone }
        val normalized = SmsPartsCalculator.normalizeTanzaniaPhone(targetPhone) ?: return null
        val nowMs = System.currentTimeMillis()
        if (sourceEntityId.isNotBlank() && rule.cooldownMinutes > 0) {
            val lastSent = smsDao.latestSendEpochForSource(businessId, category.code, normalized, sourceEntityId)
            if (lastSent != null && nowMs - lastSent < rule.cooldownMinutes * 60_000L) {
                return null
            }
        }

        val preferredTemplateCode = if (
            category == SmsCategory.DEBT_REMINDER && variables.containsKey("total_outstanding_balance")
        ) "DEBT_SUMMARY" else category.code
        val tpl = smsDao.getTemplateByCode(businessId, preferredTemplateCode)
            ?: smsDao.getTemplateByCode(businessId, category.code)
            ?: return null
        if (!tpl.isActive) return null
        val language = SmsMessageLanguageResolver.resolve(
            manualOverride = messageLanguageOverride,
            customerPreference = customerLanguage,
            defaultLanguage = "sw"
        )
        val bodyTemplate = if (language == SmsMessageLanguage.SWAHILI && tpl.bodySw.isNotBlank()) tpl.bodySw else tpl.bodyEn
        val localizedVariables = variables.toMutableMap().apply {
            this["due_date"] = this["due_date"]?.let { SmsTemplateEngine.formatFullDate(it, language) }.orEmpty()
            val supportPhone = businessSupportPhone?.trim().orEmpty()
                .ifBlank { this["business_support_phone"].orEmpty() }
                .ifBlank { this["support_contact"].orEmpty() }
            if (supportPhone.isNotBlank()) {
                this["business_support_phone"] = supportPhone
                this["support_contact"] = supportPhone
            }
        }
        val rendered = SmsTemplateEngine.render(bodyTemplate, localizedVariables).trim()
        if (SmsTemplateEngine.extractUnresolvedPlaceholders(rendered).isNotEmpty()) return null
        val ref = "auto_${category.code}_${businessId}_${sourceEntityId.ifBlank { UUID.randomUUID().toString() }}"

        return enqueueAndAttemptSend(
            businessId = businessId,
            branchId = branchId,
            rawPhone = normalized,
            message = rendered,
            category = category,
            senderId = cfg.defaultSenderId,
            templateCode = tpl.code,
            customerId = customerId,
            customerName = customerName,
            sourceEntityType = sourceEntityType,
            sourceEntityId = sourceEntityId,
            reference = ref,
            queuedByUid = "SYSTEM_AUTOMATION",
            queuedByName = "Universal POS Automation",
            businessSupportPhone = businessSupportPhone.orEmpty(),
            messageLanguage = language.code
        ).getOrNull()
    }

    suspend fun saveTemplate(template: SmsTemplateEntity) {
        smsDao.upsertTemplate(template.copy(updatedEpochMs = System.currentTimeMillis()))
    }

    suspend fun deleteCustomTemplate(id: String, businessId: String): Boolean =
        smsDao.deleteCustomTemplate(id, businessId) > 0

    suspend fun restoreDefaultTemplates(businessId: String) {
        smsDao.upsertTemplates(SmsTemplateEngine.defaultEntitiesForBusiness(businessId))
    }

    suspend fun saveAutomationRule(rule: SmsAutomationRuleEntity) {
        smsDao.upsertAutomationRule(rule.copy(updatedEpochMs = System.currentTimeMillis()))
    }

    fun summarizeAnalytics(records: List<SmsRecordEntity>): SmsAnalyticsSummary {
        var delivered = 0
        var sent = 0
        var queued = 0
        var failed = 0
        var unknown = 0
        var credits = 0
        var cost = 0L
        val byCategory = mutableMapOf<String, Int>()
        records.forEach { rec ->
            when (SmsDeliveryStatus.fromCode(rec.status)) {
                SmsDeliveryStatus.DELIVERED -> delivered++
                SmsDeliveryStatus.SENT, SmsDeliveryStatus.PROCESSING, SmsDeliveryStatus.QUEUED -> sent++
                SmsDeliveryStatus.LOCALLY_QUEUED, SmsDeliveryStatus.AWAITING_RETRY -> queued++
                SmsDeliveryStatus.FAILED, SmsDeliveryStatus.UNDELIVERED, SmsDeliveryStatus.REJECTED -> failed++
                SmsDeliveryStatus.UNKNOWN -> unknown++
            }
            credits += rec.creditsUsed
            cost += rec.estimatedCostMinor
            byCategory[rec.category] = (byCategory[rec.category] ?: 0) + 1
        }
        return SmsAnalyticsSummary(
            totalMessages = records.size,
            deliveredCount = delivered,
            sentCount = sent,
            queuedOrRetryCount = queued,
            failedCount = failed,
            unknownCount = unknown,
            totalCreditsUsed = credits,
            totalEstimatedCostMinor = cost,
            byCategory = byCategory
        )
    }

    private suspend fun resolveBackendUrl(businessId: String): String {
        val fromRoom = smsDao.getConfig(businessId)?.backendBaseUrl?.trim().orEmpty()
        if (fromRoom.isNotBlank()) return fromRoom
        return runCatching { prefsStore.preferencesFlow.first().smsBackendBaseUrl.trim() }.getOrDefault("")
    }

    private fun mapSettingsToEntity(
        businessId: String,
        backendBaseUrl: String,
        settings: GatewaySettingsResponse
    ): SmsBusinessConfigEntity {
        val nowMs = System.currentTimeMillis()
        val sendersJson = JSONArray().apply { settings.approvedSenderIds.forEach { put(it) } }.toString()
        return SmsBusinessConfigEntity(
            businessId = businessId,
            backendBaseUrl = backendBaseUrl,
            connected = settings.isConnected,
            providerEnabled = settings.isConnected,
            usePlatformManagedKey = settings.usePlatformFallbackKey,
            maskedApiKey = settings.maskedKeyPreview,
            defaultSenderId = settings.defaultSenderId,
            senderIdsJson = sendersJson,
            cachedBalanceCredits = settings.lastKnownCredits,
            cachedBalanceFormatted = settings.lastKnownCredits?.let { "%.0f credits".format(it) }.orEmpty(),
            cachedCurrency = "TZS",
            sendingPaused = settings.sendingPausedUntilMs != null && settings.sendingPausedUntilMs > nowMs,
            accountName = settings.providerAccountName,
            environment = settings.environment,
            lastBalanceCheckedEpochMs = settings.lastBalanceCheckedAtMs ?: 0L,
            lastVerifiedEpochMs = nowMs,
            lastError = settings.sendingPausedReason,
            updatedEpochMs = nowMs
        )
    }
}

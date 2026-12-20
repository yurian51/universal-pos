package space.altavox.data.sms

import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import space.altavox.BuildConfig
import space.altavox.domain.sms.SmsBalanceInfo
import space.altavox.domain.sms.SmsSenderIdInfo

data class GatewaySettingsResponse(
    val businessId: String,
    val isConnected: Boolean,
    val keySource: String,
    val maskedKeyPreview: String,
    val usePlatformFallbackKey: Boolean,
    val platformFallbackAvailable: Boolean,
    val providerAccountName: String,
    val defaultSenderId: String,
    val approvedSenderIds: List<String>,
    val lowCreditAlertThreshold: Int,
    val quietHoursEnabled: Boolean,
    val quietStartHour: Int,
    val quietEndHour: Int,
    val lastKnownCredits: Double?,
    val lastBalanceCheckedAtMs: Long?,
    val sendingPausedUntilMs: Long?,
    val sendingPausedReason: String,
    val environment: String
)

data class GatewaySendRecordResponse(
    val id: String,
    val reference: String,
    val providerMessageId: String,
    val providerBatchId: String,
    val recipientNormalized: String,
    val senderId: String,
    val status: String,
    val encoding: String,
    val partsCount: Int,
    val creditsUsed: Int,
    val errorCode: String,
    val errorMessage: String,
    val duplicateReplay: Boolean,
    val balanceAfter: Double?
)

data class GatewayBulkItemResponse(
    val reference: String,
    val providerMessageId: String,
    val providerBatchId: String,
    val recipientNormalized: String,
    val status: String,
    val creditsUsed: Int,
    val partsCount: Int,
    val errorCode: String,
    val errorMessage: String,
    val balanceAfter: Double? = null
)

sealed class GatewayResult<out T> {
    data class Success<T>(val data: T, val httpStatus: Int = 200) : GatewayResult<T>()
    data class Failure(
        val httpStatus: Int,
        val errorCode: String,
        val message: String,
        val isRetryable: Boolean = false,
        val isSendingPaused: Boolean = false,
        val isOffline: Boolean = false
    ) : GatewayResult<Nothing>()
}

@Singleton
class UpesiSmsGatewayClient(
    private val okHttpClient: OkHttpClient,
    private val firebaseAuth: FirebaseAuth?,
    private val overrideBaseUrlDebugFlag: Boolean = BuildConfig.DEBUG,
    private val testBearerTokenProvider: (suspend () -> String?)? = null,
    private val directApiKeyProvider: ((businessId: String) -> String?)? = null,
    private val forceDirectUpesiMode: Boolean = false
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        firebaseAuth: FirebaseAuth,
        keyVault: UpesiSmsKeyVault
    ) : this(
        okHttpClient = okHttpClient,
        firebaseAuth = firebaseAuth,
        overrideBaseUrlDebugFlag = BuildConfig.DEBUG,
        testBearerTokenProvider = null,
        directApiKeyProvider = { bizId -> keyVault.getApiKey(bizId) },
        forceDirectUpesiMode = false
    )

    companion object {
        const val DIRECT_UPESI_BASE_URL = "https://upesisms.com"
        const val DIRECT_UPESI_DISPLAY_URL = "https://upesisms.com/v1"
        private const val UPESI_HOST = "upesisms.com"
        private const val FIVE_MINUTES_MS = 5 * 60_000L

        fun isDirectUpesiUrl(rawUrl: String): Boolean {
            val clean = rawUrl.trim()
            if (clean.isEmpty()) return false
            val host = runCatching { URI(clean).host?.lowercase().orEmpty() }.getOrDefault("")
            return host == UPESI_HOST || host.endsWith(".$UPESI_HOST")
        }

        /**
         * Normalizes user-entered UPESI URLs (stripping trailing `/v1` or `/v1/...` segments so
         * paths always append cleanly as `/v1/...`).
         */
        fun normalizeUpesiBaseUrl(rawUrl: String): String {
            var clean = rawUrl.trim().trimEnd('/')
            if (isDirectUpesiUrl(clean)) {
                clean = clean.replace(Regex("/v1(?:/.*)?$", RegexOption.IGNORE_CASE), "")
                return clean.trimEnd('/').ifBlank { DIRECT_UPESI_BASE_URL }
            }
            return clean
        }

        fun createStandalone(
            okHttpClient: OkHttpClient,
            firebaseAuth: FirebaseAuth?,
            allowInsecureLocalhost: Boolean = BuildConfig.DEBUG,
            testBearerTokenProvider: (suspend () -> String?)? = null,
            directApiKeyProvider: ((businessId: String) -> String?)? = null,
            forceDirectUpesiMode: Boolean = false
        ): UpesiSmsGatewayClient = UpesiSmsGatewayClient(
            okHttpClient = okHttpClient,
            firebaseAuth = firebaseAuth,
            overrideBaseUrlDebugFlag = allowInsecureLocalhost,
            testBearerTokenProvider = testBearerTokenProvider,
            directApiKeyProvider = directApiKeyProvider,
            forceDirectUpesiMode = forceDirectUpesiMode
        )
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    internal fun isDirectMode(baseUrl: String): Boolean = forceDirectUpesiMode || isDirectUpesiUrl(baseUrl)

    fun validateBackendUrl(rawUrl: String): Result<String> {
        val cleanRaw = rawUrl.trim().trimEnd('/')
        if (cleanRaw.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter https://upesisms.com/v1 or your Cloud Run SMS gateway URL."))
        }
        val uri = runCatching { URI(cleanRaw) }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid SMS URL format."))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("SMS URL must include a valid hostname."))
        }
        val isUpesiHost = host == UPESI_HOST || host.endsWith(".$UPESI_HOST")
        if (isUpesiHost && scheme != "https") {
            return Result.failure(IllegalArgumentException("HTTPS is strictly required for upesisms.com."))
        }
        val isLocalLoopback = host == "127.0.0.1" || host == "10.0.2.2" || host == "localhost"
        if (scheme == "http" && (!overrideBaseUrlDebugFlag || !isLocalLoopback)) {
            return Result.failure(IllegalArgumentException("HTTPS is required for the SMS endpoint URL."))
        }
        if (scheme != "https" && scheme != "http") {
            return Result.failure(IllegalArgumentException("Unsupported URL scheme for SMS endpoint."))
        }
        return Result.success(normalizeUpesiBaseUrl(cleanRaw))
    }

    private fun resolveDirectApiKey(businessId: String, explicitOverride: String? = null): String? {
        val candidate = explicitOverride?.trim().takeIf { !it.isNullOrBlank() }
        if (candidate != null) return candidate
        return directApiKeyProvider?.invoke(businessId)?.trim()?.takeIf { it.isNotBlank() }
    }

    suspend fun getSettings(baseUrl: String, businessId: String): GatewayResult<GatewaySettingsResponse> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(
                    httpStatus = 401,
                    errorCode = "missing_token",
                    message = "Enter your UPESI API key in Connect UPESI first."
                )
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/me",
                method = "GET",
                apiKey = apiKey
            ) { root ->
                parseDirectMeAsSettings(businessId, apiKey, root, requestedDefaultSender = null)
            }
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/settings",
            method = "GET",
            businessId = businessId
        ) { root ->
            parseSettings(root.optJSONObject("data") ?: JSONObject())
        }
    }

    suspend fun connectBusiness(
        baseUrl: String,
        businessId: String,
        apiKeyInput: String?,
        usePlatformFallbackKey: Boolean,
        defaultSenderId: String?
    ): GatewayResult<GatewaySettingsResponse> {
        if (isDirectMode(baseUrl)) {
            val keyToVerify = resolveDirectApiKey(businessId, explicitOverride = apiKeyInput)
                ?: return GatewayResult.Failure(
                    httpStatus = 401,
                    errorCode = "missing_token",
                    message = "Paste your UPESI API key (usms_live_...) to verify your account."
                )
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/me",
                method = "GET",
                apiKey = keyToVerify
            ) { root ->
                parseDirectMeAsSettings(businessId, keyToVerify, root, requestedDefaultSender = defaultSenderId)
            }
        }
        val body = JSONObject().apply {
            if (!apiKeyInput.isNullOrBlank()) put("apiKey", apiKeyInput.trim())
            put("usePlatformFallbackKey", usePlatformFallbackKey)
            if (!defaultSenderId.isNullOrBlank()) put("defaultSenderId", defaultSenderId.trim())
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/connect",
            method = "POST",
            businessId = businessId,
            bodyJson = body
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            parseSettings(data.optJSONObject("settings") ?: data)
        }
    }

    suspend fun updateSettings(
        baseUrl: String,
        businessId: String,
        defaultSenderId: String?,
        quietHoursEnabled: Boolean?,
        quietStartHour: Int?,
        quietEndHour: Int?
    ): GatewayResult<GatewaySettingsResponse> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "UPESI API key not saved on this device.")
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/me",
                method = "GET",
                apiKey = apiKey
            ) { root ->
                val base = parseDirectMeAsSettings(businessId, apiKey, root, requestedDefaultSender = defaultSenderId)
                base.copy(
                    quietHoursEnabled = quietHoursEnabled ?: base.quietHoursEnabled,
                    quietStartHour = quietStartHour ?: base.quietStartHour,
                    quietEndHour = quietEndHour ?: base.quietEndHour
                )
            }
        }
        val body = JSONObject().apply {
            if (defaultSenderId != null) put("defaultSenderId", defaultSenderId.trim())
            if (quietHoursEnabled != null) put("quietHoursEnabled", quietHoursEnabled)
            if (quietStartHour != null) put("quietStartHour", quietStartHour)
            if (quietEndHour != null) put("quietEndHour", quietEndHour)
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/settings",
            method = "PATCH",
            businessId = businessId,
            bodyJson = body
        ) { root ->
            parseSettings(root.optJSONObject("data") ?: JSONObject())
        }
    }

    suspend fun disconnectBusiness(baseUrl: String, businessId: String): GatewayResult<GatewaySettingsResponse> {
        if (isDirectMode(baseUrl)) {
            return GatewayResult.Success(
                GatewaySettingsResponse(
                    businessId = businessId,
                    isConnected = false,
                    keySource = "NONE",
                    maskedKeyPreview = "",
                    usePlatformFallbackKey = false,
                    platformFallbackAvailable = false,
                    providerAccountName = "",
                    defaultSenderId = "",
                    approvedSenderIds = emptyList(),
                    lowCreditAlertThreshold = 100,
                    quietHoursEnabled = true,
                    quietStartHour = 21,
                    quietEndHour = 7,
                    lastKnownCredits = null,
                    lastBalanceCheckedAtMs = null,
                    sendingPausedUntilMs = null,
                    sendingPausedReason = "",
                    environment = "direct"
                )
            )
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/connect",
            method = "DELETE",
            businessId = businessId
        ) { root ->
            parseSettings(root.optJSONObject("data") ?: JSONObject())
        }
    }

    suspend fun getBalance(baseUrl: String, businessId: String): GatewayResult<SmsBalanceInfo> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/me",
                method = "GET",
                apiKey = apiKey
            ) { root ->
                val data = root.optJSONObject("data") ?: root
                val credits = readNullableDouble(data, "credits", "balance")
                val accountName = listOf(
                    data.optString("account"),
                    data.optString("name"),
                    data.optString("account_id")
                ).firstOrNull { it.isNotBlank() }.orEmpty()
                SmsBalanceInfo(
                    credits = credits,
                    balanceFormatted = credits?.let { "%.0f credits".format(it) } ?: "",
                    currency = "TZS",
                    accountName = accountName,
                    environment = "direct",
                    fetchedAtEpochMs = System.currentTimeMillis()
                )
            }
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/balance",
            method = "GET",
            businessId = businessId
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            val credits = readNullableDouble(data, "credits")
            SmsBalanceInfo(
                credits = credits,
                balanceFormatted = credits?.let { "%.0f credits".format(it) } ?: "",
                currency = "TZS",
                fetchedAtEpochMs = data.optLong("checkedAtMs", System.currentTimeMillis())
            )
        }
    }

    suspend fun getSenderIds(baseUrl: String, businessId: String): GatewayResult<List<SmsSenderIdInfo>> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            val primary = executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/sender-ids",
                method = "GET",
                apiKey = apiKey
            ) { root -> parseDirectSenderIds(root) }
            if (primary is GatewayResult.Success && primary.data.isNotEmpty()) return primary
            if (primary is GatewayResult.Failure && primary.httpStatus !in setOf(403, 404)) return primary
            // Fall back to /v1/me which always returns usable sender_ids for the API key
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/me",
                method = "GET",
                apiKey = apiKey
            ) { root -> parseDirectSenderIds(root) }
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/sender-ids",
            method = "GET",
            businessId = businessId
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            val defaultSender = data.optString("defaultSenderId")
            val detailed = data.optJSONArray("senderIds") ?: JSONArray()
            if (detailed.length() > 0) {
                buildList {
                    for (i in 0 until detailed.length()) {
                        val item = detailed.optJSONObject(i) ?: continue
                        val sid = item.optString("sender_id").ifBlank { item.optString("senderId") }
                        if (sid.isNotBlank()) {
                            add(
                                SmsSenderIdInfo(
                                    id = item.optString("id").ifBlank { sid },
                                    senderId = sid,
                                    status = item.optString("status", "approved"),
                                    isDefault = sid == defaultSender
                                )
                            )
                        }
                    }
                }
            } else {
                val usable = data.optJSONArray("usableSenderIds") ?: JSONArray()
                buildList {
                    for (i in 0 until usable.length()) {
                        val sid = usable.optString(i)
                        if (sid.isNotBlank()) {
                            add(
                                SmsSenderIdInfo(
                                    id = sid,
                                    senderId = sid,
                                    status = "approved",
                                    isDefault = sid == defaultSender
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun sendSingleSms(
        baseUrl: String,
        businessId: String,
        branchId: String,
        actorName: String,
        to: String,
        message: String,
        senderId: String?,
        reference: String,
        category: String,
        messageType: String = "transactional",
        customerId: String = "",
        customerName: String = "",
        sourceEntityType: String = "",
        sourceEntityId: String = ""
    ): GatewayResult<GatewaySendRecordResponse> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            val body = JSONObject().apply {
                put("to", to)
                put("message", message)
                if (!senderId.isNullOrBlank()) put("sender_id", senderId.trim())
                if (reference.isNotBlank()) put("reference", reference)
                put("type", if (messageType.equals("promotional", true)) "promotional" else "transactional")
            }
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/sms/send",
                method = "POST",
                apiKey = apiKey,
                idempotencyKey = reference,
                bodyJson = body
            ) { root ->
                val messagesArr = root.optJSONArray("messages")
                val first = messagesArr?.optJSONObject(0) ?: root.optJSONObject("data") ?: root
                val balanceAfter = readNullableDouble(root, "balance", "credits_remaining")
                    ?: readNullableDouble(first, "balance")
                val creditsDeducted = root.optInt("credits_deducted", first.optInt("parts", 1))
                GatewaySendRecordResponse(
                    id = first.optString("message_id").ifBlank { first.optString("id") },
                    reference = first.optString("reference").ifBlank { reference },
                    providerMessageId = first.optString("message_id").ifBlank { first.optString("id") },
                    providerBatchId = root.optString("batch_id").ifBlank { first.optString("batch_id") },
                    recipientNormalized = first.optString("to", to),
                    senderId = first.optString("sender_id", senderId.orEmpty()),
                    status = first.optString("status", root.optString("status", "queued")),
                    encoding = first.optString("encoding", "GSM7"),
                    partsCount = first.optInt("parts", 1).coerceAtLeast(1),
                    creditsUsed = creditsDeducted.coerceAtLeast(0),
                    errorCode = first.optJSONObject("error")?.optString("code").orEmpty(),
                    errorMessage = first.optJSONObject("error")?.optString("message").orEmpty(),
                    duplicateReplay = root.optBoolean("duplicate", false),
                    balanceAfter = balanceAfter
                )
            }
        }
        val body = JSONObject().apply {
            put("branchId", branchId)
            put("actorName", actorName)
            put("to", to)
            put("message", message)
            if (!senderId.isNullOrBlank()) put("senderId", senderId)
            put("reference", reference)
            put("category", category)
            put("messageType", messageType)
            if (customerId.isNotBlank()) put("customerId", customerId)
            if (customerName.isNotBlank()) put("customerName", customerName)
            if (sourceEntityType.isNotBlank()) put("sourceEntityType", sourceEntityType)
            if (sourceEntityId.isNotBlank()) put("sourceEntityId", sourceEntityId)
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/send",
            method = "POST",
            businessId = businessId,
            idempotencyKey = reference,
            bodyJson = body
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            val rec = data.optJSONObject("record") ?: JSONObject()
            GatewaySendRecordResponse(
                id = rec.optString("id"),
                reference = rec.optString("reference", reference),
                providerMessageId = rec.optString("providerMessageId"),
                providerBatchId = rec.optString("providerBatchId"),
                recipientNormalized = rec.optString("recipientNormalized", to),
                senderId = rec.optString("senderId", senderId.orEmpty()),
                status = rec.optString("status", "SENT"),
                encoding = rec.optString("encoding", "GSM7"),
                partsCount = rec.optInt("partsCount", 1),
                creditsUsed = rec.optInt("creditsUsed", 0),
                errorCode = rec.optString("errorCode"),
                errorMessage = rec.optString("errorMessage"),
                duplicateReplay = data.optBoolean("duplicateReplay", root.optBoolean("duplicate", false)),
                balanceAfter = readNullableDouble(data, "balanceAfter")
            )
        }
    }

    suspend fun sendBulkSms(
        baseUrl: String,
        businessId: String,
        branchId: String,
        actorName: String,
        senderId: String?,
        reference: String,
        messages: List<Triple<String, String, String>>,
        messageType: String = "promotional"
    ): GatewayResult<List<GatewayBulkItemResponse>> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            val array = JSONArray().apply {
                messages.forEach { (to, msg, ref) ->
                    put(
                        JSONObject().apply {
                            put("to", to)
                            put("message", msg)
                            put("reference", ref)
                            if (!senderId.isNullOrBlank()) put("sender_id", senderId.trim())
                        }
                    )
                }
            }
            val body = JSONObject().apply {
                put("messages", array)
                if (!senderId.isNullOrBlank()) put("sender_id", senderId.trim())
                if (reference.isNotBlank()) put("reference", reference)
                put("type", if (messageType.equals("transactional", true)) "transactional" else "promotional")
            }
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/sms/bulk",
                method = "POST",
                apiKey = apiKey,
                idempotencyKey = reference,
                bodyJson = body
            ) { root ->
                val batchId = root.optString("batch_id", reference)
                val balanceAfter = readNullableDouble(root, "balance", "credits_remaining")
                val arr = root.optJSONArray("results")
                    ?: root.optJSONArray("messages")
                    ?: root.optJSONObject("data")?.optJSONArray("results")
                    ?: JSONArray()
                buildList {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val idx = item.optInt("index", i).coerceIn(0, (messages.size - 1).coerceAtLeast(0))
                        val fallback = messages.getOrNull(idx)
                        val itemSuccess = item.optBoolean("success", true)
                        val errObj = item.optJSONObject("error")
                        val errCode = errObj?.optString("code").orEmpty()
                            .ifBlank { item.optString("error_code") }
                        val errMsg = errObj?.optString("message").orEmpty()
                            .ifBlank { item.optString("error_message") }
                        val resolvedStatus = when {
                            itemSuccess -> item.optString("status", root.optString("status", "queued"))
                            errCode in setOf("sending_paused", "rate_limited", "server_error") -> "AWAITING_RETRY"
                            else -> "FAILED"
                        }
                        add(
                            GatewayBulkItemResponse(
                                reference = item.optString("reference").ifBlank { fallback?.third.orEmpty() },
                                providerMessageId = item.optString("message_id").ifBlank { item.optString("id") },
                                providerBatchId = item.optString("batch_id").ifBlank { batchId },
                                recipientNormalized = item.optString("to").ifBlank { fallback?.first.orEmpty() },
                                status = resolvedStatus,
                                creditsUsed = item.optInt("credits", item.optInt("credits_deducted", 0)),
                                partsCount = item.optInt("parts", 1).coerceAtLeast(1),
                                errorCode = errCode,
                                errorMessage = errMsg,
                                balanceAfter = balanceAfter
                            )
                        )
                    }
                }
            }
        }
        val array = JSONArray().apply {
            messages.forEach { (to, msg, ref) ->
                put(
                    JSONObject().apply {
                        put("to", to)
                        put("message", msg)
                        put("reference", ref)
                    }
                )
            }
        }
        val body = JSONObject().apply {
            put("branchId", branchId)
            put("actorName", actorName)
            if (!senderId.isNullOrBlank()) put("senderId", senderId)
            put("reference", reference)
            put("messageType", messageType)
            put("messages", array)
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/bulk",
            method = "POST",
            businessId = businessId,
            idempotencyKey = reference,
            bodyJson = body
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            val arr = data.optJSONArray("records") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val rec = arr.optJSONObject(i) ?: continue
                    add(
                        GatewayBulkItemResponse(
                            reference = rec.optString("reference"),
                            providerMessageId = rec.optString("providerMessageId"),
                            providerBatchId = rec.optString("providerBatchId"),
                            recipientNormalized = rec.optString("recipientNormalized"),
                            status = rec.optString("status", "QUEUED"),
                            creditsUsed = rec.optInt("creditsUsed", 0),
                            partsCount = rec.optInt("partsCount", 1),
                            errorCode = rec.optString("errorCode"),
                            errorMessage = rec.optString("errorMessage"),
                            balanceAfter = readNullableDouble(data, "balanceAfter")
                        )
                    )
                }
            }
        }
    }

    suspend fun refreshMessageStatus(
        baseUrl: String,
        businessId: String,
        recordId: String,
        referenceFallback: String = ""
    ): GatewayResult<GatewaySendRecordResponse> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            val path = if (recordId.isNotBlank() && recordId != referenceFallback) {
                val enc = URLEncoder.encode(recordId, Charsets.UTF_8.name())
                "/v1/sms/$enc"
            } else {
                val refToQuery = referenceFallback.ifBlank { recordId }
                val encRef = URLEncoder.encode(refToQuery, Charsets.UTF_8.name())
                "/v1/sms/status?reference=$encRef"
            }
            return executeDirectJson(
                baseUrl = baseUrl,
                path = path,
                method = "GET",
                apiKey = apiKey
            ) { root ->
                val list = root.optJSONArray("messages") ?: root.optJSONObject("data")?.optJSONArray("messages")
                val rec = list?.optJSONObject(0) ?: root.optJSONObject("data") ?: root
                parseDirectStatusRecord(rec, fallbackId = recordId, fallbackRef = referenceFallback)
            }
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/history/$recordId/refresh-status",
            method = "POST",
            businessId = businessId,
            bodyJson = JSONObject()
        ) { root ->
            val rec = root.optJSONObject("data") ?: JSONObject()
            GatewaySendRecordResponse(
                id = rec.optString("id"),
                reference = rec.optString("reference"),
                providerMessageId = rec.optString("providerMessageId"),
                providerBatchId = rec.optString("providerBatchId"),
                recipientNormalized = rec.optString("recipientNormalized"),
                senderId = rec.optString("senderId"),
                status = rec.optString("status", "UNKNOWN"),
                encoding = rec.optString("encoding", "GSM7"),
                partsCount = rec.optInt("partsCount", 1),
                creditsUsed = rec.optInt("creditsUsed", 0),
                errorCode = rec.optString("errorCode"),
                errorMessage = rec.optString("errorMessage"),
                duplicateReplay = false,
                balanceAfter = null
            )
        }
    }

    /**
     * Batch delivery status check supported natively by UPESI: `GET /v1/sms/status?ids=msg_a,msg_b`
     * (up to 100 IDs per request; commas kept literal per UPESI docs).
     */
    suspend fun refreshMessageStatusesBatch(
        baseUrl: String,
        businessId: String,
        messageIds: List<String>
    ): GatewayResult<List<GatewaySendRecordResponse>> {
        if (!isDirectMode(baseUrl)) {
            return GatewayResult.Failure(
                httpStatus = 400,
                errorCode = "unsupported_in_gateway_mode",
                message = "Batch ID polling is only used in Direct UPESI API mode."
            )
        }
        val cleanIds = messageIds.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(100)
        if (cleanIds.isEmpty()) return GatewayResult.Success(emptyList())
        val apiKey = resolveDirectApiKey(businessId)
            ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
        val encodedCsv = cleanIds.joinToString(",") { URLEncoder.encode(it, Charsets.UTF_8.name()) }
        return executeDirectJson(
            baseUrl = baseUrl,
            path = "/v1/sms/status?ids=$encodedCsv",
            method = "GET",
            apiKey = apiKey
        ) { root ->
            val arr = root.optJSONArray("messages")
                ?: root.optJSONObject("data")?.optJSONArray("messages")
                ?: root.optJSONArray("data")
                ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(parseDirectStatusRecord(obj, fallbackId = "", fallbackRef = ""))
                }
            }
        }
    }

    suspend fun sendOtp(
        baseUrl: String,
        businessId: String,
        to: String,
        brand: String,
        purpose: String
    ): GatewayResult<Pair<String, Int>> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            val body = JSONObject().apply {
                put("to", to)
                put("brand", brand)
                put("purpose", purpose)
            }
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/otp/send",
                method = "POST",
                apiKey = apiKey,
                bodyJson = body
            ) { root ->
                val data = root.optJSONObject("data") ?: root
                data.optString("otp_id").ifBlank { root.optString("otp_id") } to
                    data.optInt("expires_in", root.optInt("expires_in", 300))
            }
        }
        val body = JSONObject().apply {
            put("to", to)
            put("brand", brand)
            put("purpose", purpose)
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/otp/send",
            method = "POST",
            businessId = businessId,
            bodyJson = body
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            data.optString("otp_id") to data.optInt("expires_in", 300)
        }
    }

    suspend fun verifyOtp(
        baseUrl: String,
        businessId: String,
        otpId: String,
        code: String
    ): GatewayResult<Boolean> {
        if (isDirectMode(baseUrl)) {
            val apiKey = resolveDirectApiKey(businessId)
                ?: return GatewayResult.Failure(401, "missing_token", "Connect UPESI SMS with your API key first.")
            val body = JSONObject().apply {
                put("otp_id", otpId)
                put("code", code)
            }
            return executeDirectJson(
                baseUrl = baseUrl,
                path = "/v1/otp/verify",
                method = "POST",
                apiKey = apiKey,
                bodyJson = body
            ) { root ->
                val data = root.optJSONObject("data") ?: root
                data.optBoolean("valid", root.optBoolean("verified", false))
            }
        }
        val body = JSONObject().apply {
            put("otpId", otpId)
            put("code", code)
        }
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/otp/verify",
            method = "POST",
            businessId = businessId,
            bodyJson = body
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            data.optBoolean("valid", false)
        }
    }

    private suspend fun <T> executeDirectJson(
        baseUrl: String,
        path: String,
        method: String,
        apiKey: String,
        idempotencyKey: String? = null,
        bodyJson: JSONObject? = null,
        parser: (JSONObject) -> T
    ): GatewayResult<T> = withContext(Dispatchers.IO) {
        val validUrl = validateBackendUrl(baseUrl).getOrElse { err ->
            return@withContext GatewayResult.Failure(400, "invalid_backend_url", err.message ?: "Invalid UPESI URL.")
        }
        val requestBuilder = Request.Builder()
            .url("$validUrl$path")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .header("Accept", "application/json")
        if (!idempotencyKey.isNullOrBlank()) {
            requestBuilder.header("Idempotency-Key", idempotencyKey)
        }
        val requestBody = bodyJson?.toString()?.toRequestBody(jsonMediaType)
        when (method.uppercase()) {
            "GET" -> requestBuilder.get()
            "DELETE" -> if (requestBody != null) requestBuilder.delete(requestBody) else requestBuilder.delete()
            "PATCH" -> requestBuilder.patch(requestBody ?: "{}".toRequestBody(jsonMediaType))
            else -> requestBuilder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
        }
        executeCall(requestBuilder.build(), parser)
    }

    private suspend fun <T> executeJson(
        baseUrl: String,
        path: String,
        method: String,
        businessId: String,
        idempotencyKey: String? = null,
        bodyJson: JSONObject? = null,
        parser: (JSONObject) -> T
    ): GatewayResult<T> = withContext(Dispatchers.IO) {
        val validUrl = validateBackendUrl(baseUrl).getOrElse { err ->
            return@withContext GatewayResult.Failure(
                httpStatus = 400,
                errorCode = "invalid_backend_url",
                message = err.message ?: "Invalid SMS backend URL."
            )
        }

        val idToken = fetchFirebaseIdToken()
            ?: return@withContext GatewayResult.Failure(
                httpStatus = 401,
                errorCode = "unauthenticated",
                message = "Sign in to your Universal POS account before contacting SMS gateway."
            )

        val requestBuilder = Request.Builder()
            .url("$validUrl$path")
            .header("Authorization", "Bearer $idToken")
            .header("X-Business-Id", businessId)
            .header("Accept", "application/json")

        if (!idempotencyKey.isNullOrBlank()) {
            requestBuilder.header("Idempotency-Key", idempotencyKey)
        }

        val requestBody = bodyJson?.toString()?.toRequestBody(jsonMediaType)
        when (method.uppercase()) {
            "GET" -> requestBuilder.get()
            "DELETE" -> if (requestBody != null) requestBuilder.delete(requestBody) else requestBuilder.delete()
            "PATCH" -> requestBuilder.patch(requestBody ?: "{}".toRequestBody(jsonMediaType))
            else -> requestBuilder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
        }
        executeCall(requestBuilder.build(), parser)
    }

    private fun <T> executeCall(request: Request, parser: (JSONObject) -> T): GatewayResult<T> {
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val root = runCatching { if (raw.isNotBlank()) JSONObject(raw) else JSONObject() }
                    .getOrElse { JSONObject() }
                if (response.isSuccessful && root.optBoolean("success", true)) {
                    return GatewayResult.Success(parser(root), response.code)
                }
                parseHttpFailure(response.code, response.message, response.header("X-Request-Id"), root)
            }
        } catch (io: IOException) {
            GatewayResult.Failure(
                httpStatus = 0,
                errorCode = "network_offline",
                message = io.message ?: "Network unavailable. Message stays safely queued offline.",
                isRetryable = true,
                isOffline = true
            )
        }
    }

    private fun parseHttpFailure(
        httpStatus: Int,
        httpMessage: String,
        requestIdHeader: String?,
        root: JSONObject
    ): GatewayResult.Failure {
        val errObj = root.optJSONObject("error")
        val code = errObj?.optString("code")?.ifBlank { "gateway_error" } ?: "http_$httpStatus"
        val rawMsg = errObj?.optString("message")?.ifBlank { httpMessage }
            ?: httpMessage.ifBlank { "SMS request failed ($httpStatus)." }
        val needed = errObj?.optInt("needed", -1) ?: -1
        val available = errObj?.optInt("available", -1) ?: -1

        val baseMsg = when (code) {
            "missing_token", "invalid_token" -> "Invalid or revoked UPESI API key. Update it in Connect UPESI."
            "insufficient_credits" -> if (needed >= 0 && available >= 0) {
                "Not enough UPESI SMS credits (need $needed, available $available). Nothing was charged."
            } else {
                "Not enough UPESI SMS credits. Top up your wallet — nothing was charged."
            }
            "permission_denied" -> "This API key lacks permission for this action on upesisms.com."
            "ip_not_allowed" -> "This network IP is blocked by your UPESI API key IP allowlist."
            "account_suspended" -> "Your UPESI SMS account is suspended. Contact UPESI support."
            "reseller_suspended" -> "The reseller account for this UPESI key is suspended."
            "not_reseller" -> "This endpoint requires a UPESI reseller API key."
            "sender_not_approved" -> "Sender ID is not approved on UPESI yet. Choose an approved Sender ID."
            "too_many_otps" -> "Too many OTP requests for this phone. Wait a moment before trying again."
            "rate_limited" -> "UPESI rate limit reached. Message will retry shortly."
            "sending_paused" -> "UPESI sending is temporarily paused (503). Your key is valid; nothing was charged. Retrying automatically."
            else -> rawMsg
        }
        val refSuffix = if (httpStatus >= 500 && !requestIdHeader.isNullOrBlank()) {
            " (Ref: ${requestIdHeader.trim()})"
        } else ""
        val sendingPaused = (httpStatus == 503 && code == "sending_paused") || code == "sending_paused"
        val retryable = code != "too_many_otps" && (httpStatus == 429 || httpStatus >= 500 || sendingPaused)
        return GatewayResult.Failure(
            httpStatus = httpStatus,
            errorCode = code,
            message = "$baseMsg$refSuffix",
            isRetryable = retryable,
            isSendingPaused = sendingPaused
        )
    }

    private suspend fun fetchFirebaseIdToken(): String? {
        testBearerTokenProvider?.let { return it() }
        val user = firebaseAuth?.currentUser ?: return null
        return suspendCancellableCoroutine { cont ->
            user.getIdToken(false)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result.token)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }
    }

    private fun parseDirectMeAsSettings(
        businessId: String,
        apiKey: String,
        root: JSONObject,
        requestedDefaultSender: String?
    ): GatewaySettingsResponse {
        val data = root.optJSONObject("data") ?: root
        val senders = parseDirectSenderIds(root).map { it.senderId }
        val accountLabel = listOf(
            data.optString("account"),
            data.optString("name"),
            data.optString("account_id")
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        val chosenSender = requestedDefaultSender?.trim()?.takeIf { it.isNotBlank() }
            ?: senders.firstOrNull().orEmpty()
        return GatewaySettingsResponse(
            businessId = businessId,
            isConnected = root.optBoolean("connected", true) && root.optBoolean("success", true),
            keySource = "DIRECT_DEVICE_VAULT",
            maskedKeyPreview = UpesiSmsKeyVault.maskApiKey(apiKey),
            usePlatformFallbackKey = false,
            platformFallbackAvailable = false,
            providerAccountName = accountLabel,
            defaultSenderId = chosenSender,
            approvedSenderIds = senders,
            lowCreditAlertThreshold = 100,
            quietHoursEnabled = true,
            quietStartHour = 21,
            quietEndHour = 7,
            lastKnownCredits = readNullableDouble(data, "credits", "balance"),
            lastBalanceCheckedAtMs = System.currentTimeMillis(),
            sendingPausedUntilMs = null,
            sendingPausedReason = "",
            environment = "direct"
        )
    }

    private fun parseDirectSenderIds(root: JSONObject): List<SmsSenderIdInfo> {
        val dataObj = root.optJSONObject("data")
        val rawArr = when {
            dataObj?.optJSONArray("sender_ids") != null -> dataObj.optJSONArray("sender_ids")
            root.optJSONArray("sender_ids") != null -> root.optJSONArray("sender_ids")
            root.optJSONArray("data") != null -> root.optJSONArray("data")
            else -> JSONArray()
        } ?: JSONArray()
        return buildList {
            for (i in 0 until rawArr.length()) {
                val obj = rawArr.optJSONObject(i)
                if (obj != null) {
                    val sid = obj.optString("sender_id")
                        .ifBlank { obj.optString("name") }
                        .ifBlank { obj.optString("senderId") }
                    if (sid.isNotBlank()) {
                        add(
                            SmsSenderIdInfo(
                                id = obj.optString("sender_id").ifBlank { obj.optString("id", sid) },
                                senderId = sid,
                                status = obj.optString("status", "approved"),
                                isDefault = i == 0
                            )
                        )
                    }
                } else {
                    val sid = rawArr.optString(i).trim()
                    if (sid.isNotBlank()) {
                        add(SmsSenderIdInfo(id = sid, senderId = sid, status = "approved", isDefault = i == 0))
                    }
                }
            }
        }
    }

    private fun parseDirectStatusRecord(
        rec: JSONObject,
        fallbackId: String,
        fallbackRef: String
    ): GatewaySendRecordResponse {
        val errObj = rec.optJSONObject("error")
        return GatewaySendRecordResponse(
            id = rec.optString("message_id").ifBlank { rec.optString("id", fallbackId) },
            reference = rec.optString("reference", fallbackRef),
            providerMessageId = rec.optString("message_id").ifBlank { rec.optString("id", fallbackId) },
            providerBatchId = rec.optString("batch_id"),
            recipientNormalized = rec.optString("to"),
            senderId = rec.optString("sender_id"),
            status = rec.optString("status", "UNKNOWN"),
            encoding = rec.optString("encoding", "GSM7"),
            partsCount = rec.optInt("parts", 1).coerceAtLeast(1),
            creditsUsed = rec.optInt("credits", rec.optInt("credits_deducted", 0)),
            errorCode = errObj?.optString("code").orEmpty(),
            errorMessage = errObj?.optString("message").orEmpty(),
            duplicateReplay = false,
            balanceAfter = readNullableDouble(rec, "balance")
        )
    }

    private fun readNullableDouble(obj: JSONObject, vararg keys: String): Double? {
        for (key in keys) {
            if (obj.has(key) && !obj.isNull(key)) {
                val parsed = obj.optDouble(key)
                if (!parsed.isNaN()) return parsed
            }
        }
        return null
    }

    private fun parseSettings(obj: JSONObject): GatewaySettingsResponse {
        val sendersArr = obj.optJSONArray("approvedSenderIds") ?: JSONArray()
        val senders = buildList {
            for (i in 0 until sendersArr.length()) {
                val s = sendersArr.optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
        return GatewaySettingsResponse(
            businessId = obj.optString("businessId"),
            isConnected = obj.optBoolean("isConnected", false),
            keySource = obj.optString("keySource", "NONE"),
            maskedKeyPreview = obj.optString("maskedKeyPreview", ""),
            usePlatformFallbackKey = obj.optBoolean("usePlatformFallbackKey", false),
            platformFallbackAvailable = obj.optBoolean("platformFallbackAvailable", false),
            providerAccountName = obj.optString("providerAccountName", ""),
            defaultSenderId = obj.optString("defaultSenderId", ""),
            approvedSenderIds = senders,
            lowCreditAlertThreshold = obj.optInt("lowCreditAlertThreshold", 100),
            quietHoursEnabled = obj.optBoolean("quietHoursEnabled", true),
            quietStartHour = obj.optInt("quietStartHour", 21),
            quietEndHour = obj.optInt("quietEndHour", 7),
            lastKnownCredits = readNullableDouble(obj, "lastKnownCredits"),
            lastBalanceCheckedAtMs = if (obj.has("lastBalanceCheckedAtMs") && !obj.isNull("lastBalanceCheckedAtMs")) {
                obj.optLong("lastBalanceCheckedAtMs")
            } else null,
            sendingPausedUntilMs = if (obj.has("sendingPausedUntilMs") && !obj.isNull("sendingPausedUntilMs")) {
                obj.optLong("sendingPausedUntilMs")
            } else null,
            sendingPausedReason = obj.optString("sendingPausedReason", ""),
            environment = obj.optString("environment", "production")
        )
    }
}

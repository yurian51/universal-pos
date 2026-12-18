package space.altavox.data.sms

import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.net.URI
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
    val errorMessage: String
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
    private val testBearerTokenProvider: (suspend () -> String?)? = null
) {
    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        firebaseAuth: FirebaseAuth
    ) : this(okHttpClient, firebaseAuth, BuildConfig.DEBUG, null)

    companion object {
        fun createStandalone(
            okHttpClient: OkHttpClient,
            firebaseAuth: FirebaseAuth?,
            allowInsecureLocalhost: Boolean = BuildConfig.DEBUG,
            testBearerTokenProvider: (suspend () -> String?)? = null
        ): UpesiSmsGatewayClient = UpesiSmsGatewayClient(
            okHttpClient = okHttpClient,
            firebaseAuth = firebaseAuth,
            overrideBaseUrlDebugFlag = allowInsecureLocalhost,
            testBearerTokenProvider = testBearerTokenProvider
        )
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun validateBackendUrl(rawUrl: String): Result<String> {
        val clean = rawUrl.trim().trimEnd('/')
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cloud Run SMS backend URL is required."))
        }
        val uri = runCatching { URI(clean) }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid Cloud Run SMS URL format."))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("Cloud Run SMS URL must include a valid hostname."))
        }
        val isLocalLoopback = host == "127.0.0.1" || host == "10.0.2.2" || host == "localhost"
        if (scheme == "http" && (!overrideBaseUrlDebugFlag || !isLocalLoopback)) {
            return Result.failure(IllegalArgumentException("HTTPS is required for the Cloud Run SMS backend URL."))
        }
        if (scheme != "https" && scheme != "http") {
            return Result.failure(IllegalArgumentException("Unsupported URL scheme for SMS backend."))
        }
        return Result.success(clean)
    }

    suspend fun getSettings(baseUrl: String, businessId: String): GatewayResult<GatewaySettingsResponse> {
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
        return executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/sms/balance",
            method = "GET",
            businessId = businessId
        ) { root ->
            val data = root.optJSONObject("data") ?: JSONObject()
            val credits = if (data.has("credits") && !data.isNull("credits")) data.optDouble("credits") else null
            SmsBalanceInfo(
                credits = credits,
                balanceFormatted = credits?.let { "%.0f credits".format(it) } ?: "",
                currency = "TZS",
                fetchedAtEpochMs = data.optLong("checkedAtMs", System.currentTimeMillis())
            )
        }
    }

    suspend fun getSenderIds(baseUrl: String, businessId: String): GatewayResult<List<SmsSenderIdInfo>> {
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
                balanceAfter = if (data.has("balanceAfter") && !data.isNull("balanceAfter")) {
                    data.optDouble("balanceAfter")
                } else null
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
                            errorMessage = rec.optString("errorMessage")
                        )
                    )
                }
            }
        }
    }

    suspend fun refreshMessageStatus(
        baseUrl: String,
        businessId: String,
        recordId: String
    ): GatewayResult<GatewaySendRecordResponse> {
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

    suspend fun sendOtp(
        baseUrl: String,
        businessId: String,
        to: String,
        brand: String,
        purpose: String
    ): GatewayResult<Pair<String, Int>> {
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

        try {
            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val root = runCatching { if (raw.isNotBlank()) JSONObject(raw) else JSONObject() }
                    .getOrElse { JSONObject() }

                if (response.isSuccessful && root.optBoolean("success", true)) {
                    return@withContext GatewayResult.Success(parser(root), response.code)
                }

                val errObj = root.optJSONObject("error")
                val code = errObj?.optString("code")?.ifBlank { "gateway_error" } ?: "http_${response.code}"
                val msg = errObj?.optString("message")?.ifBlank { response.message }
                    ?: response.message.ifBlank { "SMS gateway request failed (${response.code})." }
                val sendingPaused = response.code == 503 && code == "sending_paused"
                val retryable = response.code == 429 || response.code >= 500
                GatewayResult.Failure(
                    httpStatus = response.code,
                    errorCode = code,
                    message = msg,
                    isRetryable = retryable,
                    isSendingPaused = sendingPaused
                )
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
            lastKnownCredits = if (obj.has("lastKnownCredits") && !obj.isNull("lastKnownCredits")) {
                obj.optDouble("lastKnownCredits")
            } else null,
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

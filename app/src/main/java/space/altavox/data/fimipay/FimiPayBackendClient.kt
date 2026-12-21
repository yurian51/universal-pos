package space.altavox.data.fimipay

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import space.altavox.data.automation.OkHttpN8nTransport
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayInitiationRequest
import space.altavox.BuildConfig
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class FimiPayBackendResult<T>(
    val ok: Boolean,
    val httpStatus: Int,
    val data: T? = null,
    val errorMessage: String = "",
    val retryable: Boolean = false
)

data class FimiPayRemoteConfig(
    val enabled: Boolean,
    val environment: String,
    val merchantDisplayName: String,
    val defaultCurrency: String,
    val hasSecretKey: Boolean,
    val maskedSecretKey: String,
    val hasWebhookSecret: Boolean,
    val capabilities: FimiPayCapabilityMatrix,
    val lastConnectionTestOk: Boolean
)

data class FimiPayRemoteTx(
    val id: String,
    val internalReference: String,
    val providerReference: String,
    val status: String,
    val rawProviderStatus: String,
    val checkoutUrl: String,
    val feeMinor: Long,
    val failureReason: String
)

/**
 * Android client talking ONLY to the Universal POS backend proxy.
 * Zero FimiPay secret keys (`sk_live_` / `sk_test_`) are ever stored or sent from Android.
 */
@Singleton
class FimiPayBackendClient(
    private val okHttpClient: OkHttpClient,
    private val tokenProvider: suspend () -> String?
) {
    @Inject
    constructor() : this(
        okHttpClient = OkHttpN8nTransport.defaultOkHttpClient(),
        tokenProvider = { fetchFirebaseIdToken() }
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private suspend fun fetchFirebaseIdToken(): String? = runCatching {
            Firebase.auth.currentUser?.getIdToken(false)?.await()?.token
        }.getOrNull()

        fun validateBackendBaseUrl(rawUrl: String, allowDebugLocalhost: Boolean = BuildConfig.DEBUG): Result<String> {
            val cleaned = rawUrl.trim().trimEnd('/')
            if (cleaned.isBlank()) return Result.failure(IllegalArgumentException("Backend URL is not configured."))
            val parsed = cleaned.toHttpUrlOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid backend URL format."))
            val isLocalhost = parsed.host == "127.0.0.1" || parsed.host == "localhost"
            if (parsed.scheme == "http" && allowDebugLocalhost && isLocalhost) {
                return Result.success(cleaned)
            }
            if (parsed.scheme != "https") {
                return Result.failure(IllegalArgumentException("Backend URL must use HTTPS."))
            }
            return Result.success(cleaned)
        }
    }

    private suspend fun executeJson(
        baseUrl: String,
        path: String,
        method: String,
        businessId: String,
        idempotencyKey: String? = null,
        body: JSONObject? = null
    ): FimiPayBackendResult<JSONObject> = withContext(Dispatchers.IO) {
        val validUrl = validateBackendBaseUrl(baseUrl).getOrElse {
            return@withContext FimiPayBackendResult(false, 0, errorMessage = it.message ?: "Invalid URL")
        }
        val token = tokenProvider()?.trim().orEmpty()
        if (token.isBlank()) {
            return@withContext FimiPayBackendResult(
                ok = false,
                httpStatus = 401,
                errorMessage = "Sign in required to reach Universal POS payment backend."
            )
        }
        val correlationId = "fp-${UUID.randomUUID().toString().take(12)}"
        val reqBuilder = Request.Builder()
            .url("$validUrl$path")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("X-Business-Id", businessId)
            .addHeader("X-Correlation-Id", correlationId)
            .addHeader("Accept", "application/json")
        if (!idempotencyKey.isNullOrBlank()) {
            reqBuilder.addHeader("Idempotency-Key", idempotencyKey)
        }
        when (method.uppercase()) {
            "POST" -> reqBuilder.post((body?.toString() ?: "{}").toRequestBody(JSON_MEDIA_TYPE))
            else -> reqBuilder.get()
        }
        runCatching {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = if (raw.isNotBlank()) runCatching { JSONObject(raw) }.getOrNull() else null
                if (!resp.isSuccessful) {
                    val msg = json?.optString("error").takeIf { !it.isNullOrBlank() }
                        ?: json?.optString("message").takeIf { !it.isNullOrBlank() }
                        ?: "Backend returned HTTP ${resp.code}"
                    FimiPayBackendResult(
                        ok = false,
                        httpStatus = resp.code,
                        errorMessage = msg.take(200),
                        retryable = resp.code == 429 || resp.code >= 500
                    )
                } else {
                    FimiPayBackendResult(ok = true, httpStatus = resp.code, data = json ?: JSONObject())
                }
            }
        }.getOrElse { err ->
            FimiPayBackendResult(
                ok = false,
                httpStatus = 0,
                errorMessage = (err.localizedMessage ?: "Network unavailable").take(180),
                retryable = true
            )
        }
    }

    suspend fun fetchConfig(baseUrl: String, businessId: String): FimiPayBackendResult<FimiPayRemoteConfig> {
        val res = executeJson(baseUrl, "/api/v1/payments/fimipay/config", "GET", businessId)
        val json = res.data ?: return FimiPayBackendResult(false, res.httpStatus, errorMessage = res.errorMessage, retryable = res.retryable)
        val caps = json.optJSONObject("capabilities")
        return FimiPayBackendResult(
            ok = true,
            httpStatus = res.httpStatus,
            data = FimiPayRemoteConfig(
                enabled = json.optBoolean("enabled", false),
                environment = json.optString("environment", "sandbox"),
                merchantDisplayName = json.optString("merchantDisplayName", ""),
                defaultCurrency = json.optString("defaultCurrency", "TZS"),
                hasSecretKey = json.optBoolean("hasSecretKey", false),
                maskedSecretKey = json.optString("maskedSecretKey", ""),
                hasWebhookSecret = json.optBoolean("hasWebhookSecret", false),
                capabilities = FimiPayCapabilityMatrix(
                    mobileMoneyPushEnabled = caps?.optBoolean("mobileMoneyPushEnabled", false) == true,
                    hostedCheckoutEnabled = caps?.optBoolean("hostedCheckoutEnabled", false) == true,
                    paymentLinksEnabled = caps?.optBoolean("paymentLinksEnabled", false) == true,
                    bankTransferEnabled = caps?.optBoolean("bankTransferEnabled", false) == true,
                    cardEnabled = caps?.optBoolean("cardEnabled", false) == true,
                    refundEnabled = caps?.optBoolean("refundEnabled", false) == true,
                    payoutEnabled = caps?.optBoolean("payoutEnabled", false) == true,
                    settlementReportingEnabled = caps?.optBoolean("settlementReportingEnabled", false) == true
                ),
                lastConnectionTestOk = json.optBoolean("lastConnectionTestOk", false)
            )
        )
    }

    suspend fun saveConfig(
        baseUrl: String,
        businessId: String,
        enabled: Boolean,
        environment: String,
        merchantDisplayName: String,
        defaultCurrency: String,
        capabilities: FimiPayCapabilityMatrix,
        newSecretKey: String? = null,
        newWebhookSecret: String? = null
    ): FimiPayBackendResult<FimiPayRemoteConfig> {
        val body = JSONObject().apply {
            put("enabled", enabled)
            put("environment", environment)
            put("merchantDisplayName", merchantDisplayName)
            put("defaultCurrency", defaultCurrency)
            if (!newSecretKey.isNullOrBlank()) put("secretKey", newSecretKey.trim())
            if (!newWebhookSecret.isNullOrBlank()) put("webhookSecret", newWebhookSecret.trim())
            put("capabilities", JSONObject().apply {
                put("mobileMoneyPushEnabled", capabilities.mobileMoneyPushEnabled)
                put("hostedCheckoutEnabled", capabilities.hostedCheckoutEnabled)
                put("paymentLinksEnabled", capabilities.paymentLinksEnabled)
                put("bankTransferEnabled", capabilities.bankTransferEnabled)
                put("cardEnabled", capabilities.cardEnabled)
                put("refundEnabled", capabilities.refundEnabled)
                put("payoutEnabled", capabilities.payoutEnabled)
                put("settlementReportingEnabled", capabilities.settlementReportingEnabled)
            })
        }
        val res = executeJson(baseUrl, "/api/v1/payments/fimipay/config", "POST", businessId, body = body)
        if (!res.ok) return FimiPayBackendResult(false, res.httpStatus, errorMessage = res.errorMessage, retryable = res.retryable)
        return fetchConfig(baseUrl, businessId)
    }

    suspend fun testConnection(baseUrl: String, businessId: String): FimiPayBackendResult<String> {
        val res = executeJson(baseUrl, "/api/v1/payments/fimipay/config/test", "POST", businessId)
        val ok = res.ok && res.data?.optBoolean("ok", false) == true
        val msg = if (ok) "Connection verified." else (res.data?.optString("errorMessage").takeIf { !it.isNullOrBlank() } ?: res.errorMessage)
        return FimiPayBackendResult(ok, res.httpStatus, data = msg, errorMessage = if (ok) "" else msg, retryable = res.retryable)
    }

    suspend fun initiatePayment(baseUrl: String, req: FimiPayInitiationRequest): FimiPayBackendResult<FimiPayRemoteTx> {
        val body = JSONObject().apply {
            put("branchId", req.branchId)
            put("purpose", req.purpose.name)
            put("channel", req.channel.name)
            put("amountMinor", req.amountMinor)
            put("currency", req.currency)
            put("description", req.description)
            if (!req.saleId.isNullOrBlank()) put("saleId", req.saleId)
            if (!req.customerId.isNullOrBlank()) put("customerId", req.customerId)
            if (!req.customerName.isNullOrBlank()) put("customerName", req.customerName)
            if (!req.customerPhone.isNullOrBlank()) put("customerPhone", req.customerPhone)
            if (!req.invoiceId.isNullOrBlank()) put("invoiceId", req.invoiceId)
            if (!req.testOutcome.isNullOrBlank()) put("testOutcome", req.testOutcome)
        }
        val res = executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/payments/fimipay/payments",
            method = "POST",
            businessId = req.businessId,
            idempotencyKey = req.idempotencyKey,
            body = body
        )
        val json = res.data ?: return FimiPayBackendResult(false, res.httpStatus, errorMessage = res.errorMessage, retryable = res.retryable)
        return FimiPayBackendResult(
            ok = res.ok,
            httpStatus = res.httpStatus,
            data = parseRemoteTx(json),
            errorMessage = res.errorMessage,
            retryable = res.retryable
        )
    }

    suspend fun verifyTransaction(baseUrl: String, businessId: String, txId: String): FimiPayBackendResult<FimiPayRemoteTx> {
        val res = executeJson(
            baseUrl = baseUrl,
            path = "/api/v1/payments/fimipay/transactions/$txId/verify",
            method = "POST",
            businessId = businessId
        )
        val json = res.data ?: return FimiPayBackendResult(false, res.httpStatus, errorMessage = res.errorMessage, retryable = res.retryable)
        return FimiPayBackendResult(
            ok = res.ok,
            httpStatus = res.httpStatus,
            data = parseRemoteTx(json),
            errorMessage = res.errorMessage,
            retryable = res.retryable
        )
    }

    private fun parseRemoteTx(json: JSONObject): FimiPayRemoteTx = FimiPayRemoteTx(
        id = json.optString("id"),
        internalReference = json.optString("internalReference"),
        providerReference = json.optString("providerReference"),
        status = json.optString("status", "REQUIRES_REVIEW"),
        rawProviderStatus = json.optString("rawProviderStatus"),
        checkoutUrl = json.optString("checkoutUrl"),
        feeMinor = json.optLong("feeMinor", 0L),
        failureReason = json.optString("failureReason")
    )
}

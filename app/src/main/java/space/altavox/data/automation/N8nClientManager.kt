package space.altavox.data.automation

import space.altavox.domain.automation.AutomationSecurity
import space.altavox.domain.automation.N8nConnectionConfig
import space.altavox.domain.automation.N8nExecutionRecord
import space.altavox.domain.automation.N8nWebhookEnvironment
import space.altavox.domain.automation.N8nWorkflowSummary
import space.altavox.domain.automation.PosDomainEvent
import space.altavox.domain.automation.WebhookSignatureVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class N8nAuthScheme {
    API_KEY_HEADER,
    PERSONAL_ACCESS_TOKEN_BEARER,
    DUAL_KEY_AND_PAT
}

sealed class N8nClientException(message: String, val httpCode: Int = 0) : Exception(message) {
    class SecurityViolation(message: String) : N8nClientException(message, 0)
    class AuthenticationFailed(message: String, code: Int) : N8nClientException(message, code)
    class RateLimited(message: String) : N8nClientException(message, 429)
    class ServerUnavailable(message: String, code: Int) : N8nClientException(message, code)
    class InvalidPayload(message: String) : N8nClientException(message, 400)
    class NetworkFailure(message: String) : N8nClientException(message, 0)
}

/**
 * OkHttp-backed [N8nHttpTransport] implementation supporting Personal Access Tokens (PAT),
 * strict timeouts, and sanitized error reporting.
 */
class OkHttpN8nTransport(
    private val baseClient: OkHttpClient = defaultOkHttpClient()
) : N8nHttpTransport {

    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMs: Int
    ): N8nHttpResponse = withContext(Dispatchers.IO) {
        val client = if (timeoutMs == 15_000) {
            baseClient
        } else {
            baseClient.newBuilder()
                .connectTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .writeTimeout(timeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .build()
        }

        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "UniversalPOS-Android/1.0")
        headers.forEach { (k, v) -> builder.header(k, v) }

        val reqBody = body?.toRequestBody(JSON_MEDIA_TYPE)
        when (method.uppercase()) {
            "GET" -> builder.get()
            "DELETE" -> if (reqBody != null) builder.delete(reqBody) else builder.delete()
            "PUT" -> builder.put(reqBody ?: "{}".toRequestBody(JSON_MEDIA_TYPE))
            "PATCH" -> builder.patch(reqBody ?: "{}".toRequestBody(JSON_MEDIA_TYPE))
            else -> builder.post(reqBody ?: "{}".toRequestBody(JSON_MEDIA_TYPE))
        }

        try {
            client.newCall(builder.build()).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    N8nHttpResponse(statusCode = resp.code, body = respBody)
                } else {
                    N8nHttpResponse(
                        statusCode = resp.code,
                        body = respBody,
                        errorMessage = sanitizeHttpError(resp.code, respBody)
                    )
                }
            }
        } catch (ex: IOException) {
            N8nHttpResponse(
                statusCode = 0,
                body = "",
                errorMessage = "Network error communicating with n8n: ${ex.localizedMessage ?: "I/O failure"}"
            )
        } catch (ex: Exception) {
            N8nHttpResponse(
                statusCode = 0,
                body = "",
                errorMessage = "Unexpected n8n client error: ${ex.localizedMessage ?: "unknown"}"
            )
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        internal fun sanitizeHttpError(code: Int, body: String): String {
            val snippet = body.replace(Regex("""(Bearer\s+[A-Za-z0-9._-]+|sk-[A-Za-z0-9_-]+)"""), "[REDACTED]")
                .take(220)
                .ifBlank { "Request rejected" }
            return when (code) {
                401, 403 -> "Authentication failed ($code): Check n8n Personal Access Token or API key"
                404 -> "n8n resource not found (404): $snippet"
                429 -> "n8n rate limit exceeded (429): retry with exponential backoff"
                in 500..599 -> "n8n server error ($code): $snippet"
                else -> "n8n HTTP $code: $snippet"
            }
        }
    }
}

/**
 * Secure OkHttp-based n8n Client Manager.
 * Handles Personal Access Token (PAT) and API Key authentication, workflow lifecycle
 * management, execution recovery, and HMAC-SHA256 webhook triggering with typed error mapping.
 */
@Singleton
class N8nClientManager @Inject constructor(
    private val okHttpClient: OkHttpClient
) {
    constructor() : this(OkHttpN8nTransport.defaultOkHttpClient())

    private val transport = OkHttpN8nTransport(okHttpClient)

    private fun buildPatHeaders(
        token: String,
        orgId: String,
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Map<String, String> = buildMap {
        val clean = token.trim()
        when (authScheme) {
            N8nAuthScheme.API_KEY_HEADER -> put("X-N8N-API-KEY", clean)
            N8nAuthScheme.PERSONAL_ACCESS_TOKEN_BEARER -> put("Authorization", "Bearer $clean")
            N8nAuthScheme.DUAL_KEY_AND_PAT -> {
                put("X-N8N-API-KEY", clean)
                put("Authorization", "Bearer $clean")
            }
        }
        put("X-UPOS-Organization-Id", orgId)
    }

    suspend fun verifyConnection(
        config: N8nConnectionConfig,
        personalAccessToken: String,
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Result<String> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        if (personalAccessToken.isBlank()) {
            return Result.failure(N8nClientException.AuthenticationFailed("Personal access token is required", 401))
        }
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/workflows?limit=1",
            headers = buildPatHeaders(personalAccessToken, config.organizationId, authScheme),
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { "Authenticated cleanly via OkHttp to $baseUrl (HTTP ${res.statusCode})" }
    }

    suspend fun listWorkflows(
        config: N8nConnectionConfig,
        personalAccessToken: String,
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Result<List<N8nWorkflowSummary>> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/workflows?limit=100",
            headers = buildPatHeaders(personalAccessToken, config.organizationId, authScheme),
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { body -> parseWorkflows(config.organizationId, body) }
    }

    suspend fun createWorkflow(
        config: N8nConnectionConfig,
        personalAccessToken: String,
        workflowJson: String,
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Result<N8nWorkflowSummary> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        val validated = N8nApiClient(transport).validateWorkflowJsonForImport(workflowJson)
            .getOrElse { return Result.failure(N8nClientException.InvalidPayload(it.message ?: "Invalid workflow JSON")) }
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/workflows",
            headers = buildPatHeaders(personalAccessToken, config.organizationId, authScheme),
            body = validated,
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { body -> parseSingleWorkflow(config.organizationId, JSONObject(body)) }
    }

    suspend fun setWorkflowActive(
        config: N8nConnectionConfig,
        personalAccessToken: String,
        workflowId: String,
        active: Boolean,
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Result<N8nWorkflowSummary> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        val action = if (active) "activate" else "deactivate"
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/workflows/$workflowId/$action",
            headers = buildPatHeaders(personalAccessToken, config.organizationId, authScheme),
            body = "{}",
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { body -> parseSingleWorkflow(config.organizationId, JSONObject(body)) }
    }

    suspend fun executeWorkflow(
        config: N8nConnectionConfig,
        personalAccessToken: String,
        workflowId: String,
        payloadJson: String = "{}",
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Result<N8nHttpResponse> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/workflows/$workflowId/run",
            headers = buildPatHeaders(personalAccessToken, config.organizationId, authScheme),
            body = payloadJson,
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { res }
    }

    suspend fun listExecutions(
        config: N8nConnectionConfig,
        personalAccessToken: String,
        workflowId: String? = null,
        limit: Int = 50,
        authScheme: N8nAuthScheme = N8nAuthScheme.DUAL_KEY_AND_PAT
    ): Result<List<N8nExecutionRecord>> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        val wfParam = if (!workflowId.isNullOrBlank()) "&workflowId=$workflowId" else ""
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/executions?limit=$limit$wfParam",
            headers = buildPatHeaders(personalAccessToken, config.organizationId, authScheme),
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { body ->
            val root = JSONObject(body)
            val arr = root.optJSONArray("data") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val wf = obj.optJSONObject("workflowData")
                    add(
                        N8nExecutionRecord(
                            executionId = obj.optString("id"),
                            workflowId = obj.optString("workflowId", wf?.optString("id").orEmpty()),
                            workflowName = wf?.optString("name").orEmpty().ifBlank { "Workflow ${obj.optString("workflowId")}" },
                            organizationId = config.organizationId,
                            status = obj.optString("status", if (obj.optBoolean("finished")) "success" else "running"),
                            mode = obj.optString("mode", "webhook"),
                            startedAtIso = obj.optString("startedAt"),
                            stoppedAtIso = obj.optString("stoppedAt")
                        )
                    )
                }
            }
        }
    }

    suspend fun triggerSignedWebhook(
        config: N8nConnectionConfig,
        webhookSecret: String,
        webhookSlug: String,
        event: PosDomainEvent,
        environmentOverride: N8nWebhookEnvironment? = null
    ): Result<N8nHttpResponse> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(N8nClientException.SecurityViolation(it.message ?: "TLS violation")) }
        val env = environmentOverride ?: config.webhookEnvironment
        val cleanSlug = webhookSlug.trim().trimStart('/')
        if (cleanSlug.isEmpty()) {
            return Result.failure(N8nClientException.InvalidPayload("Webhook slug must not be empty"))
        }
        val url = "$baseUrl/${env.pathSegment}/$cleanSlug"
        val envelopeJson = event.toEnvelopeJson()
        val tsSec = System.currentTimeMillis() / 1000L
        val nonce = UUID.randomUUID().toString().replace("-", "").take(16)
        val headers = buildMap {
            put("X-UPOS-Event-Id", event.eventId)
            put("X-UPOS-Event-Type", event.eventType)
            put("X-UPOS-Organization-Id", event.organizationId)
            put("X-UPOS-Correlation-Id", event.correlationId)
            put("X-UPOS-Idempotency-Key", event.idempotencyKey)
            put("X-UPOS-Timestamp", tsSec.toString())
            put("X-UPOS-Nonce", nonce)
            if (webhookSecret.isNotBlank()) {
                put("X-UPOS-Signature-256", WebhookSignatureVerifier.signPayload(webhookSecret, tsSec, nonce, envelopeJson))
            }
        }
        val res = transport.request(
            method = "POST",
            url = url,
            headers = headers,
            body = envelopeJson,
            timeoutMs = config.requestTimeoutMs
        )
        return mapResponse(res) { res }
    }

    private inline fun <T> mapResponse(res: N8nHttpResponse, transform: (String) -> T): Result<T> {
        if (res.isSuccessful) {
            return runCatching { transform(res.body) }
        }
        val err = when (res.statusCode) {
            0 -> N8nClientException.NetworkFailure(res.errorMessage)
            401, 403 -> N8nClientException.AuthenticationFailed(res.errorMessage, res.statusCode)
            429 -> N8nClientException.RateLimited(res.errorMessage)
            in 400..499 -> N8nClientException.InvalidPayload(res.errorMessage)
            else -> N8nClientException.ServerUnavailable(res.errorMessage, res.statusCode)
        }
        return Result.failure(err)
    }

    private fun parseWorkflows(orgId: String, rawBody: String): List<N8nWorkflowSummary> {
        val root = JSONObject(rawBody)
        val arr = root.optJSONArray("data") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                add(parseSingleWorkflow(orgId, arr.getJSONObject(i)))
            }
        }
    }

    private fun parseSingleWorkflow(orgId: String, obj: JSONObject): N8nWorkflowSummary {
        val nodes = obj.optJSONArray("nodes") ?: JSONArray()
        val nodeNames = buildList {
            for (i in 0 until nodes.length()) {
                add(nodes.optJSONObject(i)?.optString("name").orEmpty())
            }
        }.filter { it.isNotBlank() }
        return N8nWorkflowSummary(
            id = obj.optString("id"),
            organizationId = orgId,
            name = obj.optString("name"),
            active = obj.optBoolean("active", false),
            triggerType = "webhook",
            nodesCount = nodes.length(),
            nodeNames = nodeNames,
            versionId = obj.optString("versionId", "v1"),
            updatedAtIso = obj.optString("updatedAt", ""),
            rawJson = obj.toString(2)
        )
    }
}

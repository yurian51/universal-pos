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
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

data class N8nHttpResponse(
    val statusCode: Int,
    val body: String,
    val errorMessage: String = ""
) {
    val isSuccessful: Boolean get() = statusCode in 200..299 && errorMessage.isEmpty()
}

interface N8nHttpTransport {
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String? = null,
        timeoutMs: Int = 15_000
    ): N8nHttpResponse
}

class UrlConnectionN8nTransport : N8nHttpTransport {
    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMs: Int
    ): N8nHttpResponse = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val endpoint = URL(url)
            conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                useCaches = false
                doInput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
                        writer.write(body)
                        writer.flush()
                    }
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            if (code in 200..299) {
                N8nHttpResponse(statusCode = code, body = responseText)
            } else {
                N8nHttpResponse(
                    statusCode = code,
                    body = responseText,
                    errorMessage = "n8n HTTP $code: ${responseText.take(240).ifBlank { "Request rejected" }}"
                )
            }
        } catch (ex: Exception) {
            N8nHttpResponse(
                statusCode = 0,
                body = "",
                errorMessage = ex.localizedMessage ?: "Network failure contacting n8n"
            )
        } finally {
            conn?.disconnect()
        }
    }
}

class N8nApiClient(
    private val transport: N8nHttpTransport = OkHttpN8nTransport()
) {
    private fun authHeaders(apiKey: String, orgId: String): Map<String, String> = mapOf(
        "X-N8N-API-KEY" to apiKey,
        "X-UPOS-Organization-Id" to orgId
    )

    suspend fun testConnection(config: N8nConnectionConfig, apiKey: String): Result<String> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        if (apiKey.isBlank()) {
            return Result.failure(IllegalArgumentException("n8n API key is required"))
        }
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/workflows?limit=1",
            headers = authHeaders(apiKey, config.organizationId),
            timeoutMs = config.requestTimeoutMs
        )
        return if (res.isSuccessful) {
            Result.success("Connected cleanly to n8n at $baseUrl (HTTP ${res.statusCode})")
        } else {
            Result.failure(IllegalStateException(res.errorMessage.ifBlank { "Connection failed (${res.statusCode})" }))
        }
    }

    suspend fun listWorkflows(config: N8nConnectionConfig, apiKey: String): Result<List<N8nWorkflowSummary>> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/workflows?limit=100",
            headers = authHeaders(apiKey, config.organizationId),
            timeoutMs = config.requestTimeoutMs
        )
        if (!res.isSuccessful) {
            return Result.failure(IllegalStateException(res.errorMessage))
        }
        return runCatching { parseWorkflowList(config.organizationId, res.body) }
    }

    suspend fun createOrImportWorkflow(
        config: N8nConnectionConfig,
        apiKey: String,
        workflowJson: String
    ): Result<N8nWorkflowSummary> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val validatedJson = validateWorkflowJsonForImport(workflowJson).getOrElse { return Result.failure(it) }
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/workflows",
            headers = authHeaders(apiKey, config.organizationId),
            body = validatedJson,
            timeoutMs = config.requestTimeoutMs
        )
        if (!res.isSuccessful) {
            return Result.failure(IllegalStateException(res.errorMessage))
        }
        return runCatching { parseSingleWorkflow(config.organizationId, JSONObject(res.body)) }
    }

    suspend fun exportWorkflowJson(
        config: N8nConnectionConfig,
        apiKey: String,
        workflowId: String
    ): Result<String> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/workflows/$workflowId",
            headers = authHeaders(apiKey, config.organizationId),
            timeoutMs = config.requestTimeoutMs
        )
        return if (res.isSuccessful) Result.success(res.body) else Result.failure(IllegalStateException(res.errorMessage))
    }

    suspend fun setWorkflowActive(
        config: N8nConnectionConfig,
        apiKey: String,
        workflowId: String,
        activate: Boolean
    ): Result<N8nWorkflowSummary> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val action = if (activate) "activate" else "deactivate"
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/workflows/$workflowId/$action",
            headers = authHeaders(apiKey, config.organizationId),
            body = "{}",
            timeoutMs = config.requestTimeoutMs
        )
        if (!res.isSuccessful) {
            return Result.failure(IllegalStateException(res.errorMessage))
        }
        return runCatching { parseSingleWorkflow(config.organizationId, JSONObject(res.body)) }
    }

    suspend fun executeWorkflow(
        config: N8nConnectionConfig,
        apiKey: String,
        workflowId: String,
        payloadJson: String
    ): Result<N8nHttpResponse> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/workflows/$workflowId/run",
            headers = authHeaders(apiKey, config.organizationId),
            body = payloadJson,
            timeoutMs = config.requestTimeoutMs
        )
        return if (res.isSuccessful) Result.success(res) else Result.failure(IllegalStateException(res.errorMessage))
    }

    suspend fun listExecutions(
        config: N8nConnectionConfig,
        apiKey: String,
        workflowId: String? = null,
        limit: Int = 50
    ): Result<List<N8nExecutionRecord>> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val wfQuery = if (!workflowId.isNullOrBlank()) "&workflowId=$workflowId" else ""
        val res = transport.request(
            method = "GET",
            url = "$baseUrl/api/v1/executions?limit=$limit$wfQuery",
            headers = authHeaders(apiKey, config.organizationId),
            timeoutMs = config.requestTimeoutMs
        )
        if (!res.isSuccessful) {
            return Result.failure(IllegalStateException(res.errorMessage))
        }
        return runCatching { parseExecutions(config.organizationId, res.body) }
    }

    suspend fun retryExecution(
        config: N8nConnectionConfig,
        apiKey: String,
        executionId: String
    ): Result<N8nHttpResponse> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val res = transport.request(
            method = "POST",
            url = "$baseUrl/api/v1/executions/$executionId/retry",
            headers = authHeaders(apiKey, config.organizationId),
            body = "{}",
            timeoutMs = config.requestTimeoutMs
        )
        return if (res.isSuccessful) Result.success(res) else Result.failure(IllegalStateException(res.errorMessage))
    }

    suspend fun dispatchSignedWebhook(
        config: N8nConnectionConfig,
        webhookSecret: String,
        pathSlug: String,
        event: PosDomainEvent,
        environmentOverride: N8nWebhookEnvironment? = null
    ): Result<N8nHttpResponse> {
        val baseUrl = AutomationSecurity.validateEndpointUrl(config.baseUrl, config.allowInsecureLocalHttp)
            .getOrElse { return Result.failure(it) }
        val env = environmentOverride ?: config.webhookEnvironment
        val cleanSlug = pathSlug.trim().trimStart('/')
        val url = "$baseUrl/${env.pathSegment}/$cleanSlug"
        val envelopeBody = event.toEnvelopeJson()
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
                put("X-UPOS-Signature-256", WebhookSignatureVerifier.signPayload(webhookSecret, tsSec, nonce, envelopeBody))
            }
        }
        val res = transport.request(
            method = "POST",
            url = url,
            headers = headers,
            body = envelopeBody,
            timeoutMs = config.requestTimeoutMs
        )
        return if (res.isSuccessful) Result.success(res) else Result.failure(IllegalStateException(res.errorMessage))
    }

    fun validateWorkflowJsonForImport(rawJson: String): Result<String> = runCatching {
        val root = JSONObject(rawJson)
        val name = root.optString("name").trim()
        require(name.isNotEmpty()) { "Workflow JSON must include a non-empty 'name'" }
        val nodes = root.optJSONArray("nodes")
            ?: throw IllegalArgumentException("Workflow JSON must include a 'nodes' array")
        require(nodes.length() >= 1) { "Workflow JSON must contain at least one operational node" }
        val connections = root.optJSONObject("connections")
            ?: throw IllegalArgumentException("Workflow JSON must include a 'connections' object")
        require(connections.length() >= 0) { "Invalid connections block" }
        root.toString()
    }

    private fun parseWorkflowList(orgId: String, rawBody: String): List<N8nWorkflowSummary> {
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
        val triggerNode = (0 until nodes.length())
            .mapNotNull { nodes.optJSONObject(it) }
            .firstOrNull { n ->
                val t = n.optString("type").lowercase()
                t.contains("webhook") || t.contains("trigger") || t.contains("cron") || t.contains("schedule")
            }
        val tagsArr = obj.optJSONArray("tags") ?: JSONArray()
        val tags = buildList {
            for (i in 0 until tagsArr.length()) {
                val item = tagsArr.opt(i)
                when (item) {
                    is JSONObject -> add(item.optString("name"))
                    is String -> add(item)
                }
            }
        }.filter { it.isNotBlank() }
        return N8nWorkflowSummary(
            id = obj.optString("id"),
            organizationId = orgId,
            name = obj.optString("name"),
            active = obj.optBoolean("active", false),
            triggerType = triggerNode?.optString("type")?.substringAfterLast('.') ?: "manual",
            nodesCount = nodes.length(),
            nodeNames = nodeNames,
            versionId = obj.optString("versionId", "v1"),
            tags = tags,
            updatedAtIso = obj.optString("updatedAt", ""),
            rawJson = obj.toString(2)
        )
    }

    private fun parseExecutions(orgId: String, rawBody: String): List<N8nExecutionRecord> {
        val root = JSONObject(rawBody)
        val arr = root.optJSONArray("data") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val wfObj = obj.optJSONObject("workflowData")
                val errMsg = obj.optJSONObject("data")
                    ?.optJSONObject("resultData")
                    ?.optJSONObject("error")
                    ?.optString("message")
                    .orEmpty()
                add(
                    N8nExecutionRecord(
                        executionId = obj.optString("id"),
                        workflowId = obj.optString("workflowId", wfObj?.optString("id").orEmpty()),
                        workflowName = wfObj?.optString("name").orEmpty().ifBlank { "Workflow ${obj.optString("workflowId")}" },
                        organizationId = orgId,
                        status = obj.optString("status", if (obj.optBoolean("finished")) "success" else "running"),
                        mode = obj.optString("mode", "webhook"),
                        startedAtIso = obj.optString("startedAt", ""),
                        stoppedAtIso = obj.optString("stoppedAt", ""),
                        errorMessage = errMsg,
                        retryCount = if (obj.optString("retryOf").isNotBlank()) 1 else 0
                    )
                )
            }
        }
    }
}

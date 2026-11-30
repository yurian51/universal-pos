package space.altavox.domain.analyst

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit

data class RemoteAnalystResult(
    val report: AnalyticalReport,
    val environmentId: String?,
    val activity: List<AnalystActivityEntry>
)

object RemoteCsvAnalystClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()
    private val clientId = "universal-pos-${UUID.randomUUID()}"

    fun analyze(
        baseUrl: String,
        datasetName: String,
        question: String,
        tables: List<AnalystTable>,
        environmentId: String? = null,
        onActivity: (AnalystActivityEntry) -> Unit = {}
    ): RemoteAnalystResult {
        val endpoint = buildEndpoint(baseUrl)
        require(tables.isNotEmpty()) { "Load POS data or import a CSV before requesting cloud analysis." }

        val files = JSONArray()
        var totalBytes = 0
        if (environmentId.isNullOrBlank()) {
            tables.forEachIndexed { index, table ->
                val csv = toCsv(table)
                totalBytes += csv.toByteArray(Charsets.UTF_8).size
                require(totalBytes <= MAX_UPLOAD_BYTES) {
                    "Dataset exceeds the 1 MB inline upload limit. Use a public HTTPS or GCS URI for larger files."
                }
                files.put(JSONObject().put("name", safeFileName(table.name, index)).put("content", csv))
            }
        }

        val payload = JSONObject()
            .put("question", question.trim())
            .put("datasetName", datasetName)
            .put("generationId", "pos-${UUID.randomUUID().toString().replace("-", "").take(24)}")
        if (!environmentId.isNullOrBlank()) payload.put("environmentId", environmentId)
        else payload.put("files", files)

        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json; charset=utf-8")
            .header("x-client-id", clientId)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val body = response.body?.string().orEmpty()
                val detail = runCatching { JSONObject(body).optString("error") }.getOrNull().orEmpty()
                error(detail.ifBlank { "Analyst service returned HTTP ${response.code}." })
            }
            val source = response.body?.source() ?: error("Analyst service returned an empty response.")
            require(response.header("Content-Type").orEmpty().contains("text/event-stream", ignoreCase = true)) {
                "Analyst service did not return an event stream. Check the service URL."
            }

            val activity = mutableListOf<AnalystActivityEntry>()
            var report: JSONObject? = null
            var streamError: String? = null
            var activeEnvironmentId = environmentId
            fun record(type: String, content: String, name: String? = null) {
                val safeContent = content.trim().take(MAX_ACTIVITY_TEXT)
                if (safeContent.isBlank()) return
                val entry = AnalystActivityEntry(type = type, content = safeContent, name = name)
                activity += entry
                onActivity(entry)
            }

            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val event = runCatching { JSONObject(data) }.getOrNull() ?: continue
                when (event.optString("type")) {
                    "report_data" -> {
                        report = event.optJSONObject("data")
                        record("report", "Structured report received.")
                    }
                    "session" -> {
                        activeEnvironmentId = event.optString("environmentId").takeIf(String::isNotBlank)
                        record("info", "Analysis session is ready for follow-up questions.")
                    }
                    "interaction", "complete" -> {
                        activeEnvironmentId = event.optJSONObject("interaction")?.let(::extractEnvironmentId)
                            ?: activeEnvironmentId
                    }
                    "info" -> record("info", event.optString("message"))
                    "thinking", "text" -> record(event.optString("type"), event.optString("text"))
                    "tool_call" -> {
                        val args = event.optJSONObject("arguments")
                        val command = args?.optString("command")?.ifBlank { args.optString("code") }.orEmpty()
                        record("tool_call", command.ifBlank { "Agent is using a data-analysis tool." }, event.optString("name"))
                    }
                    "tool_result" -> record("tool_result", event.optString("result"), event.optString("name"))
                    "error" -> {
                        streamError = event.optString("message").ifBlank { "Cloud analysis failed." }
                        record("error", streamError.orEmpty())
                    }
                }
            }
            if (streamError != null) error(streamError!!)
            val structuredReport = report ?: error("Analysis finished without a report. Please try again.")
            return RemoteAnalystResult(
                report = parseReport(structuredReport, datasetName, question),
                environmentId = activeEnvironmentId,
                activity = activity
            )
        }
    }

    internal fun parseReport(report: JSONObject, fallbackDatasetName: String, fallbackQuestion: String): AnalyticalReport {
        val insights = buildList {
            val values = report.optJSONArray("insights") ?: JSONArray()
            for (i in 0 until values.length()) {
                val item = values.optJSONObject(i) ?: continue
                add(
                    AnalysisInsight(
                        title = item.optString("title").ifBlank { "Finding ${i + 1}" },
                        detail = item.optString("detail"),
                        severity = item.optString("severity").ifBlank { "info" },
                        metricBadge = item.optString("metric").ifBlank { item.optString("value") }
                    )
                )
            }
        }
        val charts = buildList {
            val values = report.optJSONArray("charts") ?: JSONArray()
            for (i in 0 until values.length()) {
                val item = values.optJSONObject(i) ?: continue
                val image = item.optString("image").takeIf { it.startsWith("data:image/") }
                add(
                    AnalysisChartSpec(
                        id = "remote_chart_$i",
                        title = item.optString("title").ifBlank { "Chart ${i + 1}" },
                        type = item.optString("type").ifBlank { "bar" },
                        xLabel = "",
                        yLabel = "",
                        labels = emptyList(),
                        values = emptyList(),
                        imageDataUrl = image,
                        caption = item.optString("caption").takeIf(String::isNotBlank)
                    )
                )
            }
        }
        val tables = buildList {
            val values = report.optJSONArray("tables") ?: JSONArray()
            for (i in 0 until values.length()) {
                val item = values.optJSONObject(i) ?: continue
                val headers = item.optJSONArray("columns") ?: JSONArray()
                val rows = item.optJSONArray("rows") ?: JSONArray()
                val parsedRows = buildList {
                    for (rowIndex in 0 until rows.length()) {
                        val row = rows.optJSONArray(rowIndex) ?: continue
                        add(buildList {
                            for (cellIndex in 0 until row.length()) {
                                val cell = row.opt(cellIndex)
                                add(if (cell == null || cell == JSONObject.NULL) "—" else cell.toString())
                            }
                        })
                    }
                }
                add(
                    AnalysisTableSpec(
                        title = item.optString("title").ifBlank { "Table ${i + 1}" },
                        headers = buildList { for (headerIndex in 0 until headers.length()) add(headers.optString(headerIndex)) },
                        rows = parsedRows,
                        totalRowCount = parsedRows.size,
                        note = item.optString("caption")
                    )
                )
            }
        }
        val recommendations = report.optJSONArray("recommendations")?.let { values ->
            buildList {
                for (i in 0 until values.length()) {
                    val recommendation = values.optString(i)
                    if (recommendation.isNotBlank()) add(recommendation)
                }
            }
        }.orEmpty()
        val limitations = report.optJSONArray("limitations")?.let { values ->
            buildList {
                for (i in 0 until values.length()) {
                    val limitation = values.optString(i)
                    if (limitation.isNotBlank()) add(limitation)
                }
            }
        }.orEmpty()
        return AnalyticalReport(
            datasetName = report.optString("dataset_name").ifBlank { fallbackDatasetName },
            question = report.optString("question").ifBlank { fallbackQuestion },
            title = report.optString("title").ifBlank { "AI Data Analyst Report" },
            executiveSummary = report.optString("executive_summary"),
            insights = insights,
            charts = charts,
            tables = tables,
            methodology = report.optString("methodology"),
            limitations = limitations,
            recommendations = recommendations,
            generatedAt = report.optString("generated_at").ifBlank { Instant.now().toString() },
            isAiGenerated = true
        )
    }

    private fun extractEnvironmentId(interaction: JSONObject): String? {
        val environment = interaction.optJSONObject("environment")
        return listOf(
            environment?.optString("env_id"),
            environment?.optString("environment_id"),
            environment?.optString("id"),
            interaction.optString("environment_id"),
            interaction.optString("env_id")
        ).firstOrNull { !it.isNullOrBlank() && it != "null" }
            ?.replace(Regex("^environments?/"), "")
            ?.replace(Regex("^environment-"), "")
    }

    private fun buildEndpoint(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        require(trimmed.isNotBlank()) { "Enter the HTTPS URL of your deployed AI Data Analyst service." }
        val uri = runCatching { URI(trimmed) }.getOrElse { error("Enter a valid service URL.") }
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
            uri.userInfo == null && uri.query == null && uri.fragment == null) {
            "For privacy, the analyst service URL must use HTTPS and must not include credentials or query parameters."
        }
        return "$trimmed/api/analyze"
    }

    private fun toCsv(table: AnalystTable): String = buildString {
        appendLine(table.headers.joinToString(",") { csvCell(it) })
        table.rows.forEach { row ->
            appendLine(table.headers.indices.joinToString(",") { index -> csvCell(row.getOrNull(index).orEmpty()) })
        }
    }

    private fun csvCell(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private fun safeFileName(name: String, index: Int): String {
        val stem = name.substringBeforeLast('.', name).replace(Regex("[^A-Za-z0-9_-]"), "_").take(48)
        return "${stem.ifBlank { "pos_table_$index" }}.csv"
    }

    private const val MAX_UPLOAD_BYTES = 1_000_000
    private const val MAX_ACTIVITY_TEXT = 1_200
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
}

package com.example.domain.analyst

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

object RemoteCsvAnalystClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .callTimeout(10, TimeUnit.MINUTES)
        .build()

    fun analyze(baseUrl: String, datasetName: String, question: String, tables: List<AnalystTable>): String {
        val endpoint = buildEndpoint(baseUrl)
        require(tables.isNotEmpty()) { "Load POS data or import a CSV before requesting cloud analysis." }

        val files = JSONArray()
        var totalBytes = 0
        tables.forEachIndexed { index, table ->
            val csv = toCsv(table)
            totalBytes += csv.toByteArray(Charsets.UTF_8).size
            require(totalBytes <= MAX_UPLOAD_BYTES) {
                "Dataset exceeds the 1 MB inline upload limit. Use the analyst web app for larger files."
            }
            files.put(JSONObject().put("name", safeFileName(table.name, index)).put("content", csv))
        }

        val payload = JSONObject()
            .put("question", question.trim())
            .put("datasetName", datasetName)
            .put("generationId", "pos-${UUID.randomUUID().toString().replace("-", "").take(24)}")
            .put("files", files)
            .toString()

        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json; charset=utf-8")
            .header("x-client-id", "universal-pos-${UUID.randomUUID()}")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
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

            var report: JSONObject? = null
            var streamError: String? = null
            while (!source.exhausted()) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data: ")) continue
                val data = line.removePrefix("data: ").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val event = runCatching { JSONObject(data) }.getOrNull() ?: continue
                when (event.optString("type")) {
                    "report_data" -> report = event.optJSONObject("data")
                    "error" -> streamError = event.optString("message").ifBlank { "Cloud analysis failed." }
                }
            }
            if (streamError != null) error(streamError!!)
            return formatReport(report ?: error("Analysis finished without a report. Please try again."))
        }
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

    private fun formatReport(report: JSONObject): String = buildString {
        appendLine(report.optString("title").ifBlank { report.optString("dataset_name", "AI Data Analyst") })
        appendLine()
        report.optString("executive_summary").takeIf(String::isNotBlank)?.let { appendLine(it); appendLine() }
        val insights = report.optJSONArray("insights") ?: JSONArray()
        if (insights.length() > 0) {
            appendLine("Findings")
            for (i in 0 until insights.length()) {
                val item = insights.optJSONObject(i) ?: continue
                appendLine("• ${item.optString("title")}: ${item.optString("detail")}")
                val metric = item.optString("metric").ifBlank { item.optString("value") }
                if (metric.isNotBlank()) appendLine("  $metric")
            }
            appendLine()
        }
        val tables = report.optJSONArray("tables") ?: JSONArray()
        if (tables.length() > 0) {
            appendLine("Data tables: ${tables.length()} (${(0 until tables.length()).joinToString { tables.optJSONObject(it)?.optString("title", "Table") ?: "Table" }})")
        }
        val recommendations = report.optJSONArray("recommendations") ?: JSONArray()
        if (recommendations.length() > 0) {
            appendLine()
            appendLine("Recommendations")
            for (i in 0 until recommendations.length()) appendLine("• ${recommendations.optString(i)}")
        }
        report.optString("methodology").takeIf(String::isNotBlank)?.let { appendLine(); appendLine("Methodology: $it") }
    }.trim()

    private const val MAX_UPLOAD_BYTES = 1_000_000
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
}

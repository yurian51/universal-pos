package space.altavox.domain.analyst

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

enum class ColumnKind {
    NUMERIC,
    CURRENCY,
    DATE,
    CATEGORICAL,
    ID_OR_KEY,
    TEXT
}

data class AnalystTable(
    val name: String,
    val sourceType: String, // POS_LIVE, LOCAL_CSV, GCS_CSV, HTTPS_CSV
    val headers: List<String>,
    val rows: List<List<String>>,
    val loadedAtIso: String = Instant.now().toString()
)

data class ColumnProfile(
    val name: String,
    val kind: ColumnKind,
    val nonNullCount: Int,
    val nullCount: Int,
    val nullPct: Double,
    val uniqueCount: Int,
    val minValue: Double? = null,
    val maxValue: Double? = null,
    val sum: Double? = null,
    val mean: Double? = null,
    val median: Double? = null,
    val stdDev: Double? = null,
    val sampleValues: List<String> = emptyList()
)

data class DatasetJoinHint(
    val leftTable: String,
    val rightTable: String,
    val columnName: String,
    val overlapCount: Int
)

data class TableProfile(
    val tableName: String,
    val rowCount: Int,
    val columnCount: Int,
    val columns: List<ColumnProfile>,
    val dateColumns: List<String>,
    val numericColumns: List<String>,
    val categoricalColumns: List<String>,
    val duplicateRowCount: Int = 0,
    val joinKeys: List<String> = emptyList(),
    val recommendations: List<String> = emptyList()
)

data class DatasetProfile(
    val datasetName: String,
    val tables: List<TableProfile>,
    val joins: List<DatasetJoinHint> = emptyList(),
    val notes: List<String> = emptyList(),
    val generatedAtIso: String = Instant.now().toString()
) {
    fun totalRows(): Int = tables.sumOf { it.rowCount }

    fun toProfileJson(): String {
        val root = JSONObject()
        root.put("dataset_name", datasetName)
        root.put("generated_at", generatedAtIso)
        root.put("table_count", tables.size)
        root.put("total_rows", totalRows())

        val tablesJson = JSONArray()
        tables.forEach { t ->
            val tObj = JSONObject()
            tObj.put("table_name", t.tableName)
            tObj.put("duplicate_rows", t.duplicateRowCount)
            tObj.put("join_keys", JSONArray(t.joinKeys))
            tObj.put("recommendations", JSONArray(t.recommendations))
            tObj.put("shape", JSONObject().apply {
                put("rows", t.rowCount)
                put("columns", t.columnCount)
            })
            tObj.put("date_columns", JSONArray(t.dateColumns))
            tObj.put("numeric_columns", JSONArray(t.numericColumns))
            tObj.put("categorical_columns", JSONArray(t.categoricalColumns))

            val colsJson = JSONArray()
            t.columns.forEach { c ->
                val pctRounded = String.format(java.util.Locale.US, "%.2f", c.nullPct).toDouble()
                val fracMissing = String.format(java.util.Locale.US, "%.4f", (c.nullPct / 100.0).coerceIn(0.0, 1.0)).toDouble()
                colsJson.put(
                    JSONObject().apply {
                        put("name", c.name)
                        put("type", c.kind.name)
                        put("non_null_count", c.nonNullCount)
                        put("null_count", c.nullCount)
                        put("null_pct", pctRounded)
                        put("missing_pct", fracMissing)
                        put("unique_count", c.uniqueCount)
                        put("distinct", c.uniqueCount)
                        c.minValue?.let { put("min", it) }
                        c.maxValue?.let { put("max", it) }
                        c.sum?.let { put("sum", it) }
                        c.mean?.let { put("mean", it) }
                        c.median?.let { put("median", it) }
                        c.stdDev?.let { put("std_dev", it) }
                        put("sample_values", JSONArray(c.sampleValues))
                    }
                )
            }
            tObj.put("columns", colsJson)
            tablesJson.put(tObj)
        }
        root.put("tables", tablesJson)

        val joinsJson = JSONArray()
        joins.forEach { j ->
            joinsJson.put(
                JSONObject().apply {
                    put("left_table", j.leftTable)
                    put("right_table", j.rightTable)
                    put("column", j.columnName)
                    put("matching_keys", j.overlapCount)
                }
            )
        }
        root.put("detected_joins", joinsJson)
        root.put("data_quality_notes", JSONArray(notes))
        return root.toString(2)
    }
}

data class AnalysisChartSpec(
    val id: String,
    val title: String,
    val type: String, // bar, line, pie, scatter, heatmap
    val xLabel: String,
    val yLabel: String,
    val labels: List<String>,
    val values: List<Double>,
    val secondaryValues: List<Double> = emptyList(),
    val heatmapMatrix: List<List<Double>> = emptyList(),
    val heatmapRowLabels: List<String> = emptyList(),
    val unit: String = "",
    val imageDataUrl: String? = null,
    val caption: String? = null
)

data class AnalystActivityEntry(
    val type: String,
    val content: String,
    val name: String? = null,
    val timestamp: String = Instant.now().toString()
)

data class AnalysisTableSpec(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalRowCount: Int = rows.size,
    val note: String = ""
)

data class AnalysisInsight(
    val title: String,
    val detail: String,
    val severity: String = "info", // positive, warning, critical, info
    val metricBadge: String = ""
)

data class AnalyticalReport(
    val datasetName: String,
    val question: String,
    val title: String,
    val executiveSummary: String,
    val insights: List<AnalysisInsight>,
    val charts: List<AnalysisChartSpec>,
    val tables: List<AnalysisTableSpec>,
    val methodology: String,
    val limitations: List<String>,
    val recommendations: List<String>,
    val generatedAt: String = Instant.now().toString(),
    val isAiGenerated: Boolean = false,
    val fallbackNotice: String = ""
) {
    fun toReportJson(): String {
        val root = JSONObject()
        root.put("dataset_name", datasetName)
        root.put("question", question)
        root.put("title", title)
        root.put("executive_summary", executiveSummary)

        val insArr = JSONArray()
        insights.forEach { i ->
            insArr.put(
                JSONObject().apply {
                    put("title", i.title)
                    put("detail", i.detail)
                    put("severity", i.severity)
                    if (i.metricBadge.isNotBlank()) put("metric", i.metricBadge)
                }
            )
        }
        root.put("insights", insArr)

        val chartsArr = JSONArray()
        charts.forEach { c ->
            chartsArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("type", c.type)
                    put("x_label", c.xLabel)
                    put("y_label", c.yLabel)
                    put("labels", JSONArray(c.labels))
                    put("values", JSONArray(c.values))
                    c.imageDataUrl?.let { put("image", it) }
                    c.caption?.let { put("caption", it) }
                    if (c.secondaryValues.isNotEmpty()) {
                        put("secondary_values", JSONArray(c.secondaryValues))
                    }
                    if (c.heatmapMatrix.isNotEmpty()) {
                        val matArr = JSONArray()
                        c.heatmapMatrix.forEach { row -> matArr.put(JSONArray(row)) }
                        put("heatmap_matrix", matArr)
                        put("heatmap_row_labels", JSONArray(c.heatmapRowLabels))
                    }
                    if (c.unit.isNotBlank()) put("unit", c.unit)
                }
            )
        }
        root.put("charts", chartsArr)

        val tblArr = JSONArray()
        tables.forEach { t ->
            val cappedRows = t.rows.take(20)
            tblArr.put(
                JSONObject().apply {
                    put("title", t.title)
                    put("headers", JSONArray(t.headers))
                    val rowsJson = JSONArray()
                    cappedRows.forEach { r -> rowsJson.put(JSONArray(r)) }
                    put("rows", rowsJson)
                    put("total_rows_represented", t.totalRowCount)
                    if (t.note.isNotBlank()) put("note", t.note)
                }
            )
        }
        root.put("tables", tblArr)

        root.put("methodology", methodology)
        root.put("limitations", JSONArray(limitations))
        root.put("recommendations", JSONArray(recommendations))
        root.put("generated_at", generatedAt)
        root.put("is_ai_generated", isAiGenerated)
        if (fallbackNotice.isNotBlank()) root.put("fallback_notice", fallbackNotice)
        return root.toString(2)
    }
}

package space.altavox.domain.analyst

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class DeterministicAnalysisBundle(
    val profile: DatasetProfile,
    val groundedContextForAi: String,
    val fallbackReport: AnalyticalReport
)

object DataProfilerAndAnalyticsEngine {

    private val currencyHints = setOf("amount", "price", "total", "revenue", "sales", "cost", "profit", "paid", "due", "balance", "tax", "discount", "cogs", "salary", "spend", "value", "margin")
    private val idHints = setOf("id", "_id", "sku", "code", "number", "receipt", "po_number", "token")

    fun profileDataset(
        datasetName: String,
        tables: List<AnalystTable>
    ): DatasetProfile {
        val qualityNotes = mutableListOf<String>()
        val joinHints = detectJoinKeys(tables)
        val profiledTables = tables.map { tbl ->
            val colProfiles = tbl.headers.mapIndexed { colIdx, colName ->
                profileColumn(colName, tbl.rows.map { it.getOrNull(colIdx).orEmpty() })
            }
            val dateCols = colProfiles.filter { it.kind == ColumnKind.DATE }.map { it.name }.toMutableList()
            val hasYearCol = tbl.headers.any { it.equals("year", ignoreCase = true) }
            val hasMonthCol = tbl.headers.any { it.equals("month", ignoreCase = true) }
            if (dateCols.isEmpty() && hasYearCol && hasMonthCol) {
                dateCols += "Year+Month"
                qualityNotes += "${tbl.name}: Detected split Year + Month columns; combining them into chronological periods."
            }
            val dupCount = (tbl.rows.size - tbl.rows.map { r -> r.joinToString("\u0001") { it.trim() } }.distinct().size).coerceAtLeast(0)
            if (dupCount > 0) {
                qualityNotes += "${tbl.name} contains $dupCount duplicate row(s)."
            }
            colProfiles.filter { it.nullPct > 25.0 }.forEach { col ->
                qualityNotes += "${tbl.name}.${col.name} has ${String.format(Locale.US, "%.1f", col.nullPct)}% missing values."
            }
            val tblJoins = joinHints.filter { it.leftTable == tbl.name || it.rightTable == tbl.name }
            val joinKeyNames = tblJoins.map { it.columnName }.distinct()
            val recs = buildList {
                if (dupCount > 0) add("Deduplicate $dupCount repeated row(s) before summing totals.")
                colProfiles.filter { it.nullPct > 25.0 }.take(2).forEach { col ->
                    add("${col.name} has ${String.format(Locale.US, "%.1f", col.nullPct)}% missing values.")
                }
                tblJoins.take(2).forEach { j ->
                    val other = if (j.leftTable == tbl.name) j.rightTable else j.leftTable
                    add("Joins with $other on ${j.columnName} (${j.overlapCount} matching keys).")
                }
            }
            TableProfile(
                tableName = tbl.name,
                rowCount = tbl.rows.size,
                columnCount = tbl.headers.size,
                columns = colProfiles,
                dateColumns = dateCols,
                numericColumns = colProfiles.filter { it.kind == ColumnKind.NUMERIC || it.kind == ColumnKind.CURRENCY }.map { it.name },
                categoricalColumns = colProfiles.filter { it.kind == ColumnKind.CATEGORICAL }.map { it.name },
                duplicateRowCount = dupCount,
                joinKeys = joinKeyNames,
                recommendations = recs
            )
        }

        return DatasetProfile(
            datasetName = datasetName,
            tables = profiledTables,
            joins = joinHints,
            notes = qualityNotes.distinct()
        )
    }

    private fun profileColumn(colName: String, values: List<String>): ColumnProfile {
        val total = values.size
        val nonNull = values.filter { !CsvAndGcsLoader.isMissingValue(it) }
        val nonNullCount = nonNull.size
        val nullCount = (total - nonNullCount).coerceAtLeast(0)
        val nullPct = if (total == 0) 0.0 else (nullCount * 100.0) / total
        val uniqueValues = nonNull.map { it.trim() }.distinct()
        val sample = uniqueValues.take(4)

        val lowerName = colName.lowercase(Locale.ROOT)
        val looksLikeId = idHints.any { lowerName == it || lowerName.endsWith(it) || lowerName.contains("_id") }

        val parsedDates = nonNull.mapNotNull { CsvAndGcsLoader.parseCleanDateEpochMillis(it) }
        if (nonNullCount > 0 && parsedDates.size >= (nonNullCount * 0.7)) {
            return ColumnProfile(
                name = colName,
                kind = ColumnKind.DATE,
                nonNullCount = nonNullCount,
                nullCount = nullCount,
                nullPct = nullPct,
                uniqueCount = uniqueValues.size,
                sampleValues = sample
            )
        }

        val parsedNums = nonNull.mapNotNull { CsvAndGcsLoader.parseCleanNumber(it) }
        val isNumericRatioOk = nonNullCount > 0 && parsedNums.size >= (nonNullCount * 0.75)
        if (isNumericRatioOk && !(looksLikeId && parsedNums.all { it % 1.0 == 0.0 } && !lowerName.contains("qty"))) {
            val sorted = parsedNums.sorted()
            val n = sorted.size
            val sum = sorted.sum()
            val mean = sum / n
            val median = if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2.0
            val variance = if (n > 1) sorted.sumOf { (it - mean).pow(2) } / (n - 1) else 0.0
            val stdDev = sqrt(variance)
            val isCurrency = currencyHints.any { lowerName.contains(it) } ||
                nonNull.any { it.contains("$") || it.contains("TZS") || it.contains("€") || it.contains("₹") }
            return ColumnProfile(
                name = colName,
                kind = if (isCurrency) ColumnKind.CURRENCY else ColumnKind.NUMERIC,
                nonNullCount = nonNullCount,
                nullCount = nullCount,
                nullPct = nullPct,
                uniqueCount = uniqueValues.size,
                minValue = sorted.first(),
                maxValue = sorted.last(),
                sum = sum,
                mean = mean,
                median = median,
                stdDev = stdDev,
                sampleValues = sample
            )
        }

        val kind = when {
            looksLikeId || (total > 20 && uniqueValues.size >= (nonNullCount * 0.92)) -> ColumnKind.ID_OR_KEY
            uniqueValues.size <= 35 || (nonNullCount > 0 && uniqueValues.size <= nonNullCount * 0.45) -> ColumnKind.CATEGORICAL
            else -> ColumnKind.TEXT
        }

        return ColumnProfile(
            name = colName,
            kind = kind,
            nonNullCount = nonNullCount,
            nullCount = nullCount,
            nullPct = nullPct,
            uniqueCount = uniqueValues.size,
            sampleValues = sample
        )
    }

    private fun detectJoinKeys(tables: List<AnalystTable>): List<DatasetJoinHint> {
        if (tables.size < 2) return emptyList()
        val hints = mutableListOf<DatasetJoinHint>()
        for (i in tables.indices) {
            for (j in i + 1 until tables.size) {
                val left = tables[i]
                val right = tables[j]
                val commonCols = left.headers.filter { lh ->
                    right.headers.any { rh -> lh.equals(rh, ignoreCase = true) }
                }
                for (col in commonCols) {
                    val lIdx = left.headers.indexOfFirst { it.equals(col, ignoreCase = true) }
                    val rIdx = right.headers.indexOfFirst { it.equals(col, ignoreCase = true) }
                    if (lIdx < 0 || rIdx < 0) continue
                    val lSet = left.rows.mapNotNull { it.getOrNull(lIdx)?.trim()?.takeIf { v -> !CsvAndGcsLoader.isMissingValue(v) } }.toSet()
                    val rSet = right.rows.mapNotNull { it.getOrNull(rIdx)?.trim()?.takeIf { v -> !CsvAndGcsLoader.isMissingValue(v) } }.toSet()
                    val overlap = lSet.intersect(rSet).size
                    if (overlap > 0 && col.lowercase(Locale.ROOT).let { it.contains("id") || it.contains("sku") || it.contains("code") || it.contains("name") }) {
                        hints += DatasetJoinHint(left.name, right.name, col, overlap)
                    }
                }
            }
        }
        return hints
    }

    fun analyze(
        datasetName: String,
        tables: List<AnalystTable>,
        question: String
    ): DeterministicAnalysisBundle {
        val profile = profileDataset(datasetName, tables)
        val primaryTable = tables.maxByOrNull { it.rows.size } ?: tables.first()
        val primaryProfile = profile.tables.first { it.tableName == primaryTable.name }

        val targetMetric = pickPrimaryMetricColumn(primaryProfile, question)
        val targetGroup = pickPrimaryCategoryColumn(primaryProfile, question)

        val charts = mutableListOf<AnalysisChartSpec>()
        val tablesOut = mutableListOf<AnalysisTableSpec>()
        val insights = mutableListOf<AnalysisInsight>()
        val limitations = mutableListOf<String>()
        val recommendations = mutableListOf<String>()
        val groundedFacts = StringBuilder()

        groundedFacts.appendLine("DATASET: $datasetName | TABLES=${tables.size} | PRIMARY=${primaryTable.name} (${primaryTable.rows.size} rows)")
        profile.tables.forEach { tp ->
            groundedFacts.appendLine("Table ${tp.tableName}: ${tp.rowCount} rows x ${tp.columnCount} cols")
            tp.columns.filter { it.mean != null }.forEach { cp ->
                groundedFacts.appendLine(
                    "  Num ${cp.name}: n=${cp.nonNullCount}, nulls=${cp.nullCount}, sum=${fmt(cp.sum)}, mean=${fmt(cp.mean)}, median=${fmt(cp.median)}, min=${fmt(cp.minValue)}, max=${fmt(cp.maxValue)}, sd=${fmt(cp.stdDev)}"
                )
            }
            tp.columns.filter { it.kind == ColumnKind.CATEGORICAL }.forEach { cp ->
                groundedFacts.appendLine("  Cat ${cp.name}: unique=${cp.uniqueCount}, samples=${cp.sampleValues.joinToString(", ")}")
            }
        }
        if (profile.joins.isNotEmpty()) {
            groundedFacts.appendLine("DETECTED_JOINS: " + profile.joins.joinToString("; ") { "${it.leftTable}<->${it.rightTable} on ${it.columnName} (${it.overlapCount} keys)" })
        }

        // 1. Group-by Ranking / Pareto Breakdown
        if (targetMetric != null && targetGroup != null) {
            val gIdx = primaryTable.headers.indexOf(targetGroup.name)
            val mIdx = primaryTable.headers.indexOf(targetMetric.name)
            val grouped = mutableMapOf<String, MutableList<Double>>()
            for (row in primaryTable.rows) {
                val g = row.getOrNull(gIdx)?.takeIf { !CsvAndGcsLoader.isMissingValue(it) } ?: "Unknown"
                val v = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(mIdx)) ?: continue
                grouped.getOrPut(g) { mutableListOf() }.add(v)
            }
            val ranked = grouped.entries.map { (k, vals) ->
                val sum = vals.sum()
                Triple(k, sum, vals.size)
            }.sortedByDescending { abs(it.second) }

            val totalAbs = ranked.sumOf { abs(it.second) }.takeIf { it > 0.0 } ?: 1.0
            val top10 = ranked.take(10)
            if (top10.isNotEmpty()) {
                val top3Share = ranked.take(3).sumOf { abs(it.second) } * 100.0 / totalAbs
                charts += AnalysisChartSpec(
                    id = "chart_pareto",
                    title = "Top ${targetGroup.name} by ${targetMetric.name}",
                    type = "bar",
                    xLabel = targetGroup.name,
                    yLabel = targetMetric.name,
                    labels = top10.map { it.first },
                    values = top10.map { round2(it.second) }
                )
                if (top10.size in 2..8) {
                    charts += AnalysisChartSpec(
                        id = "chart_share",
                        title = "${targetMetric.name} Share by ${targetGroup.name}",
                        type = "pie",
                        xLabel = targetGroup.name,
                        yLabel = "Share",
                        labels = top10.map { it.first },
                        values = top10.map { abs(round2(it.second)) }
                    )
                }
                tablesOut += AnalysisTableSpec(
                    title = "${targetGroup.name} Performance Summary (Top 15)",
                    headers = listOf(targetGroup.name, "Records", "Total ${targetMetric.name}", "Avg", "Share %"),
                    rows = ranked.take(15).map { (lbl, sum, cnt) ->
                        val avg = sum / cnt.coerceAtLeast(1)
                        val share = (abs(sum) * 100.0) / totalAbs
                        listOf(lbl, cnt.toString(), fmt(sum), fmt(avg), "${String.format(Locale.US, "%.1f", share)}%")
                    },
                    totalRowCount = ranked.size,
                    note = if (ranked.size > 15) "Showing top 15 of ${ranked.size} distinct groups." else ""
                )
                val leader = ranked.first()
                insights += AnalysisInsight(
                    title = "Top Performer: ${leader.first}",
                    detail = "${leader.first} contributes ${fmt(leader.second)} across ${leader.third} records (${String.format(Locale.US, "%.1f", abs(leader.second) * 100.0 / totalAbs)}% of total ${targetMetric.name}). Top 3 account for ${String.format(Locale.US, "%.1f", top3Share)}%.",
                    severity = if (top3Share > 75.0) "warning" else "positive",
                    metricBadge = "${String.format(Locale.US, "%.1f", top3Share)}% Top-3"
                )
                groundedFacts.appendLine("GROUP_BY(${targetGroup.name} -> ${targetMetric.name}): " + ranked.take(10).joinToString("; ") { "${it.first}=${fmt(it.second)} (n=${it.third})" })
            }
        } else if (targetGroup == null && targetMetric != null) {
            limitations += "No suitable categorical column was available in ${primaryTable.name} for group-by comparison."
        }

        // 2. Time-Series Trend & OLS Linear Forecast
        val timeSeries = buildTimeSeries(primaryTable, primaryProfile, targetMetric)
        if (timeSeries.size >= 3) {
            val labels = timeSeries.map { it.first }
            val values = timeSeries.map { round2(it.second) }
            val reg = computeLinearRegression(values)
            val growthPct = if (values.size >= 2 && abs(values[values.size - 2]) > 1e-9) {
                ((values.last() - values[values.size - 2]) / abs(values[values.size - 2])) * 100.0
            } else null

            val trendLine = values.indices.map { idx -> round2(reg.intercept + reg.slope * idx) }
            val forecastLabels = labels + listOf("Forecast +1", "Forecast +2")
            val forecastValues = values + listOf(
                round2(reg.intercept + reg.slope * values.size),
                round2(reg.intercept + reg.slope * (values.size + 1))
            )
            charts += AnalysisChartSpec(
                id = "chart_trend",
                title = "${targetMetric?.name ?: "Value"} Over Time & Trend",
                type = "line",
                xLabel = "Period",
                yLabel = targetMetric?.name ?: "Value",
                labels = forecastLabels,
                values = forecastValues,
                secondaryValues = trendLine
            )
            val directionWord = if (reg.slope >= 0) "upward" else "downward"
            val r2Str = String.format(Locale.US, "%.2f", reg.rSquared)
            val rmseStr = fmt(reg.rmse)
            val growthNote = growthPct?.let {
                " Latest period change: ${if (it >= 0) "+" else ""}${String.format(Locale.US, "%.1f", it)}%."
            }.orEmpty()
            insights += AnalysisInsight(
                title = "Chronological Trend ($directionWord)",
                detail = "OLS linear trend across ${values.size} periods shows slope ${fmt(reg.slope)}/period (R²=$r2Str, RMSE=$rmseStr).$growthNote",
                severity = if (reg.slope >= 0) "positive" else "warning",
                metricBadge = "R² $r2Str"
            )
            if (values.size < 6) {
                limitations += "Time series contains only ${values.size} periods; regression forecast carries high uncertainty (R²=$r2Str)."
            }
            groundedFacts.appendLine(
                "TIME_SERIES(${targetMetric?.name}): periods=${labels.size}, slope=${fmt(reg.slope)}, R2=$r2Str, RMSE=$rmseStr, recent=${labels.zip(values).takeLast(6).joinToString { "${it.first}:${it.second}" }}"
            )
        } else if (primaryProfile.dateColumns.isEmpty()) {
            limitations += "No valid date or Year+Month column detected in ${primaryTable.name}; chronological trend and forecasting were skipped."
        } else {
            limitations += "Fewer than 3 non-empty time periods detected in ${primaryTable.name}; trend forecasting requires at least 3 periods."
        }

        // 3. Statistical Anomaly Detection (IQR & Z-Score)
        if (targetMetric != null) {
            val mIdx = primaryTable.headers.indexOf(targetMetric.name)
            val indexedVals = primaryTable.rows.mapIndexedNotNull { rowIdx, row ->
                CsvAndGcsLoader.parseCleanNumber(row.getOrNull(mIdx))?.let { rowIdx to it }
            }
            if (indexedVals.size >= 5) {
                val sorted = indexedVals.map { it.second }.sorted()
                val q1 = percentile(sorted, 25.0)
                val q3 = percentile(sorted, 75.0)
                val iqr = (q3 - q1).coerceAtLeast(0.0)
                val upperFence = q3 + 1.5 * iqr
                val lowerFence = q1 - 1.5 * iqr
                val mean = targetMetric.mean ?: sorted.average()
                val sd = (targetMetric.stdDev ?: 0.0).takeIf { it > 1e-9 } ?: 1.0

                val anomalies = indexedVals.filter { (_, v) ->
                    val z = abs((v - mean) / sd)
                    v > upperFence || v < lowerFence || z >= 2.5
                }
                if (anomalies.isNotEmpty()) {
                    val labelIdx = targetGroup?.let { primaryTable.headers.indexOf(it.name) } ?: 0
                    tablesOut += AnalysisTableSpec(
                        title = "Detected Outliers in ${targetMetric.name}",
                        headers = listOf("Row #", primaryTable.headers.getOrElse(labelIdx) { "Item" }, targetMetric.name, "Z-Score"),
                        rows = anomalies.sortedByDescending { abs(it.second - mean) }.take(15).map { (rIdx, v) ->
                            val lbl = primaryTable.rows[rIdx].getOrNull(labelIdx).orEmpty().ifBlank { "Row ${rIdx + 1}" }
                            val z = (v - mean) / sd
                            listOf((rIdx + 1).toString(), lbl, fmt(v), String.format(Locale.US, "%.2f", z))
                        },
                        totalRowCount = anomalies.size,
                        note = "Flagged using IQR [>${fmt(upperFence)} / <${fmt(lowerFence)}] or |z|>=2.5"
                    )
                    insights += AnalysisInsight(
                        title = "${anomalies.size} Statistical Outlier(s) Detected",
                        detail = "${anomalies.size} of ${indexedVals.size} rows in ${targetMetric.name} fall outside the IQR fence (${fmt(lowerFence)} to ${fmt(upperFence)}).",
                        severity = "warning",
                        metricBadge = "${anomalies.size} Outliers"
                    )
                    groundedFacts.appendLine("ANOMALIES(${targetMetric.name}): count=${anomalies.size}, IQR=[${fmt(lowerFence)}..${fmt(upperFence)}], max=${fmt(sorted.last())}")
                } else {
                    insights += AnalysisInsight(
                        title = "No Extreme Outliers in ${targetMetric.name}",
                        detail = "All ${indexedVals.size} values lie within expected IQR/Z-score bounds (${fmt(lowerFence)} to ${fmt(upperFence)}).",
                        severity = "positive",
                        metricBadge = "Clean"
                    )
                }
            }
        }

        // 4. Multi-Numeric Pearson Correlation Heatmap & Scatter Plot
        val numericCols = primaryProfile.columns.filter { it.kind == ColumnKind.NUMERIC || it.kind == ColumnKind.CURRENCY }
        if (numericCols.size >= 2) {
            val topNums = numericCols.take(5)
            val matrix = topNums.map { colA ->
                val aIdx = primaryTable.headers.indexOf(colA.name)
                topNums.map { colB ->
                    val bIdx = primaryTable.headers.indexOf(colB.name)
                    if (aIdx == bIdx) 1.0 else round2(pearson(primaryTable.rows, aIdx, bIdx) ?: 0.0)
                }
            }
            charts += AnalysisChartSpec(
                id = "chart_corr_heatmap",
                title = "Numeric Correlation Matrix (Pearson r)",
                type = "heatmap",
                xLabel = "Metrics",
                yLabel = "Metrics",
                labels = topNums.map { it.name },
                values = emptyList(),
                heatmapMatrix = matrix,
                heatmapRowLabels = topNums.map { it.name }
            )

            // Driver Importance (|Pearson r| against primary metric)
            if (targetMetric != null && numericCols.size >= 3) {
                val targetIdx = primaryTable.headers.indexOf(targetMetric.name)
                val drivers = numericCols
                    .filter { it.name != targetMetric.name }
                    .mapNotNull { col ->
                        val cIdx = primaryTable.headers.indexOf(col.name)
                        pearson(primaryTable.rows, cIdx, targetIdx)?.let { col.name to round2(it) }
                    }
                    .sortedByDescending { abs(it.second) }
                    .take(8)
                if (drivers.size >= 2) {
                    charts += AnalysisChartSpec(
                        id = "chart_feature_drivers",
                        title = "Top Drivers of ${targetMetric.name} (|Pearson r|)",
                        type = "barh",
                        xLabel = "|Correlation|",
                        yLabel = "Driver",
                        labels = drivers.map { it.first },
                        values = drivers.map { abs(it.second) }
                    )
                    groundedFacts.appendLine(
                        "FEATURE_DRIVERS(${targetMetric.name}): " + drivers.joinToString("; ") { "${it.first}:r=${it.second}" }
                    )
                }
            }

            // Find strongest non-self pair for Scatter chart
            var bestPair: Triple<ColumnProfile, ColumnProfile, Double>? = null
            for (i in topNums.indices) {
                for (j in i + 1 until topNums.size) {
                    val r = matrix[i][j]
                    if (bestPair == null || abs(r) > abs(bestPair.third)) {
                        bestPair = Triple(topNums[i], topNums[j], r)
                    }
                }
            }
            if (bestPair != null) {
                val xIdx = primaryTable.headers.indexOf(bestPair.first.name)
                val yIdx = primaryTable.headers.indexOf(bestPair.second.name)
                val pts = primaryTable.rows.mapIndexedNotNull { idx, row ->
                    val xv = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(xIdx))
                    val yv = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(yIdx))
                    if (xv != null && yv != null) Triple("R${idx + 1}", xv, yv) else null
                }.take(80)
                if (pts.size >= 4) {
                    charts += AnalysisChartSpec(
                        id = "chart_scatter",
                        title = "${bestPair.first.name} vs ${bestPair.second.name} (r=${bestPair.third})",
                        type = "scatter",
                        xLabel = bestPair.first.name,
                        yLabel = bestPair.second.name,
                        labels = pts.map { it.first },
                        values = pts.map { round2(it.third) },
                        secondaryValues = pts.map { round2(it.second) }
                    )
                    insights += AnalysisInsight(
                        title = "Strongest Variable Correlation",
                        detail = "${bestPair.first.name} and ${bestPair.second.name} show Pearson r=${bestPair.third} across ${pts.size} paired rows (correlation does not establish causation).",
                        severity = "info",
                        metricBadge = "r = ${bestPair.third}"
                    )
                    groundedFacts.appendLine("CORRELATION: ${bestPair.first.name} vs ${bestPair.second.name} r=${bestPair.third}")
                }
            }
        } else {
            limitations += "Correlation heatmap requires at least 2 numeric columns."
        }

        // 5. Line-item derived revenue & optional Relational Join / Segmentation
        val derivedRevenue = computeLineItemRevenueIfApplicable(primaryTable)
        if (derivedRevenue != null) {
            insights += AnalysisInsight(
                title = "Derived Line-Item Revenue",
                detail = "Computed UnitPrice × Qty × (1 − Discount) across ${derivedRevenue.first} line items totaling ${fmt(derivedRevenue.second)}.",
                severity = "positive",
                metricBadge = fmt(derivedRevenue.second)
            )
            groundedFacts.appendLine("DERIVED_LINE_REVENUE: lines=${derivedRevenue.first}, total=${fmt(derivedRevenue.second)}")
        }

        val qLower = question.lowercase(Locale.ROOT)
        if (qLower.contains("segment") || qLower.contains("cluster") || qLower.contains("rfm") || qLower.contains("cohort")) {
            buildDeterministicSegments(primaryTable, primaryProfile, targetMetric, targetGroup)?.let { segTable ->
                tablesOut += segTable
                groundedFacts.appendLine("SEGMENTS_SUMMARY: ${segTable.rows.joinToString("; ") { it.joinToString(":") }}")
            }
        }

        if (profile.joins.isNotEmpty() && tables.size >= 2) {
            buildCrossTableJoinSummary(tables, profile.joins.first(), targetMetric)?.let { joinSummary ->
                tablesOut += joinSummary
                groundedFacts.appendLine("JOIN_SUMMARY(${joinSummary.title}): ${joinSummary.rows.take(5).joinToString("; ") { it.joinToString("=") }}")
            }
        }

        // 6. Missing Data / Sample Size Limitations
        if (primaryTable.rows.size < 10) {
            limitations += "Small sample size (${primaryTable.rows.size} rows in ${primaryTable.name}); statistical inferences may not generalize."
        }
        limitations.addAll(profile.notes)

        if (recommendations.isEmpty()) {
            recommendations += if (targetGroup != null && targetMetric != null) {
                "Focus margin and stock planning on the top-performing ${targetGroup.name} segments while reviewing slow or negative outliers."
            } else {
                "Standardize date and category columns to unlock deeper period-over-period and segment comparisons."
            }
            if (profile.notes.isNotEmpty()) {
                recommendations += "Clean missing values highlighted in Data Quality Notes before relying on automated averages."
            }
        }

        val summary = buildString {
            append("Analyzed ${primaryTable.name} (${primaryTable.rows.size} rows, ${primaryTable.headers.size} columns)")
            if (tables.size > 1) append(" across ${tables.size} loaded tables")
            append(".")
            if (targetMetric != null && targetMetric.sum != null) {
                append(" Total ${targetMetric.name}: ${fmt(targetMetric.sum)} (mean ${fmt(targetMetric.mean)}, median ${fmt(targetMetric.median)}).")
            } else if (derivedRevenue != null) {
                append(" Derived line-item revenue: ${fmt(derivedRevenue.second)} across ${derivedRevenue.first} lines.")
            }
        }

        val fallback = AnalyticalReport(
            datasetName = datasetName,
            question = question,
            title = if (question.isBlank()) "$datasetName Analytical Brief" else question.take(90),
            executiveSummary = summary,
            insights = insights,
            charts = charts,
            tables = tablesOut,
            methodology = "Deterministic profiling, currency/date normalization, IQR & Z-score outlier detection, Pearson correlation/driver ranking, segmentation clustering, and OLS linear trend estimation computed directly on loaded rows.",
            limitations = limitations.distinct(),
            recommendations = recommendations,
            isAiGenerated = false
        )

        return DeterministicAnalysisBundle(
            profile = profile,
            groundedContextForAi = groundedFacts.toString(),
            fallbackReport = fallback
        )
    }

    private fun computeLineItemRevenueIfApplicable(table: AnalystTable): Pair<Int, Double>? {
        val hasExplicitRev = table.headers.any {
            val l = it.lowercase(Locale.ROOT)
            l == "revenue" || l == "total" || l == "line_total" || l == "amount"
        }
        if (hasExplicitRev) return null
        val priceIdx = table.headers.indexOfFirst {
            val l = it.lowercase(Locale.ROOT).replace("_", "")
            l == "unitprice" || l == "price" || l == "sellingprice"
        }
        val qtyIdx = table.headers.indexOfFirst {
            val l = it.lowercase(Locale.ROOT)
            l == "quantity" || l == "qty"
        }
        if (priceIdx < 0 || qtyIdx < 0) return null
        val discIdx = table.headers.indexOfFirst { it.lowercase(Locale.ROOT).contains("discount") }
        var total = 0.0
        var count = 0
        for (row in table.rows) {
            val price = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(priceIdx)) ?: continue
            val qty = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(qtyIdx)) ?: continue
            val discRaw = if (discIdx >= 0) CsvAndGcsLoader.parseCleanNumber(row.getOrNull(discIdx)) ?: 0.0 else 0.0
            val discFrac = if (discRaw > 1.0 && discRaw <= 100.0) discRaw / 100.0 else discRaw.coerceIn(0.0, 0.99)
            total += price * qty * (1.0 - discFrac)
            count++
        }
        return if (count > 0) count to total else null
    }

    private fun buildDeterministicSegments(
        table: AnalystTable,
        profile: TableProfile,
        metric: ColumnProfile?,
        group: ColumnProfile?
    ): AnalysisTableSpec? {
        if (metric == null) return null
        val mIdx = table.headers.indexOf(metric.name)
        val gIdx = group?.let { table.headers.indexOf(it.name) } ?: 0
        val entityTotals = mutableMapOf<String, Pair<Int, Double>>()
        for (row in table.rows) {
            val entity = row.getOrNull(gIdx)?.trim()?.takeIf { !CsvAndGcsLoader.isMissingValue(it) } ?: continue
            val v = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(mIdx)) ?: continue
            val prev = entityTotals[entity]
            entityTotals[entity] = if (prev == null) 1 to v else (prev.first + 1) to (prev.second + v)
        }
        if (entityTotals.size < 3) return null
        val sortedVals = entityTotals.values.map { it.second }.sorted()
        val t33 = percentile(sortedVals, 33.3)
        val t66 = percentile(sortedVals, 66.6)
        val buckets = linkedMapOf(
            "Tier A (High Value)" to mutableListOf<Double>(),
            "Tier B (Core)" to mutableListOf<Double>(),
            "Tier C (Emerging)" to mutableListOf<Double>()
        )
        entityTotals.values.forEach { (_, totalVal) ->
            when {
                totalVal >= t66 -> buckets["Tier A (High Value)"]?.add(totalVal)
                totalVal >= t33 -> buckets["Tier B (Core)"]?.add(totalVal)
                else -> buckets["Tier C (Emerging)"]?.add(totalVal)
            }
        }
        val rows = buckets.map { (tier, vals) ->
            val sum = vals.sum()
            val avg = if (vals.isNotEmpty()) sum / vals.size else 0.0
            listOf(tier, vals.size.toString(), fmt(sum), fmt(avg))
        }
        return AnalysisTableSpec(
            title = "RFM / Value Tier Segmentation (${group?.name ?: "Entities"})",
            headers = listOf("Segment", "Entities", "Total ${metric.name}", "Avg ${metric.name}"),
            rows = rows,
            totalRowCount = rows.size,
            note = "Quantile segmentation across ${entityTotals.size} distinct entities."
        )
    }

    private fun buildCrossTableJoinSummary(
        tables: List<AnalystTable>,
        join: DatasetJoinHint,
        metric: ColumnProfile?
    ): AnalysisTableSpec? {
        val left = tables.firstOrNull { it.name == join.leftTable } ?: return null
        val right = tables.firstOrNull { it.name == join.rightTable } ?: return null
        val lKeyIdx = left.headers.indexOfFirst { it.equals(join.columnName, ignoreCase = true) }
        val rKeyIdx = right.headers.indexOfFirst { it.equals(join.columnName, ignoreCase = true) }
        if (lKeyIdx < 0 || rKeyIdx < 0) return null
        val rLabelIdx = right.headers.indexOfFirst {
            it.contains("name", ignoreCase = true) || it.contains("category", ignoreCase = true) || it.contains("segment", ignoreCase = true)
        }.takeIf { it >= 0 } ?: rKeyIdx
        val mName = metric?.name ?: left.headers.firstOrNull { h ->
            h.lowercase(Locale.ROOT).let { it.contains("total") || it.contains("amount") || it.contains("price") || it.contains("qty") }
        } ?: return null
        val lValIdx = left.headers.indexOf(mName).takeIf { it >= 0 } ?: return null

        val rightLookup = right.rows.associate { row ->
            row.getOrNull(rKeyIdx).orEmpty().trim() to row.getOrNull(rLabelIdx).orEmpty().ifBlank { row.getOrNull(rKeyIdx).orEmpty() }
        }
        val agg = mutableMapOf<String, Pair<Int, Double>>()
        for (row in left.rows) {
            val k = row.getOrNull(lKeyIdx)?.trim().orEmpty()
            val label = rightLookup[k] ?: continue
            val v = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(lValIdx)) ?: continue
            val prev = agg[label]
            agg[label] = if (prev == null) 1 to v else (prev.first + 1) to (prev.second + v)
        }
        if (agg.isEmpty()) return null
        val sorted = agg.entries.sortedByDescending { abs(it.value.second) }.take(15)
        return AnalysisTableSpec(
            title = "Joined View: ${left.name} × ${right.name} (on ${join.columnName})",
            headers = listOf(right.headers[rLabelIdx], "Matched Rows", "Total $mName"),
            rows = sorted.map { listOf(it.key, it.value.first.toString(), fmt(it.value.second)) },
            totalRowCount = agg.size,
            note = "Inner join on ${join.columnName} (${join.overlapCount} shared keys)."
        )
    }

    private fun pickPrimaryMetricColumn(profile: TableProfile, question: String): ColumnProfile? {
        val nums = profile.columns.filter { it.kind == ColumnKind.CURRENCY || it.kind == ColumnKind.NUMERIC }
        if (nums.isEmpty()) return null
        val qLower = question.lowercase(Locale.ROOT)
        nums.firstOrNull { qLower.contains(it.name.lowercase(Locale.ROOT)) }?.let { return it }
        val priority = listOf("total", "revenue", "sales", "gross_profit", "profit", "amount", "value", "stock_retail_value", "qty", "quantity", "balance")
        for (p in priority) {
            nums.firstOrNull { it.name.lowercase(Locale.ROOT).contains(p) }?.let { return it }
        }
        return nums.first()
    }

    private fun pickPrimaryCategoryColumn(profile: TableProfile, question: String): ColumnProfile? {
        val cats = profile.columns.filter { it.kind == ColumnKind.CATEGORICAL || it.kind == ColumnKind.ID_OR_KEY }
        if (cats.isEmpty()) return null
        val qLower = question.lowercase(Locale.ROOT)
        cats.firstOrNull { qLower.contains(it.name.lowercase(Locale.ROOT)) }?.let { return it }
        return profile.columns.firstOrNull { it.kind == ColumnKind.CATEGORICAL } ?: cats.first()
    }

    private fun buildTimeSeries(
        table: AnalystTable,
        profile: TableProfile,
        metric: ColumnProfile?
    ): List<Pair<String, Double>> {
        if (metric == null) return emptyList()
        val mIdx = table.headers.indexOf(metric.name)
        val firstDateCol = profile.columns.firstOrNull { it.kind == ColumnKind.DATE }
        val ymFormat = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val buckets = sortedMapOf<String, Double>()

        if (firstDateCol != null) {
            val dIdx = table.headers.indexOf(firstDateCol.name)
            for (row in table.rows) {
                val epoch = CsvAndGcsLoader.parseCleanDateEpochMillis(row.getOrNull(dIdx)) ?: continue
                val valNum = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(mIdx)) ?: continue
                val key = ymFormat.format(Date(epoch))
                buckets[key] = (buckets[key] ?: 0.0) + valNum
            }
        } else {
            val yIdx = table.headers.indexOfFirst { it.equals("year", ignoreCase = true) }
            val moIdx = table.headers.indexOfFirst { it.equals("month", ignoreCase = true) }
            if (yIdx >= 0 && moIdx >= 0) {
                for (row in table.rows) {
                    val epoch = CsvAndGcsLoader.buildYearMonthEpoch(row.getOrNull(yIdx), row.getOrNull(moIdx)) ?: continue
                    val valNum = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(mIdx)) ?: continue
                    val key = ymFormat.format(Date(epoch))
                    buckets[key] = (buckets[key] ?: 0.0) + valNum
                }
            }
        }
        return buckets.entries.map { it.key to it.value }
    }

    private data class RegressionStats(val slope: Double, val intercept: Double, val rSquared: Double, val rmse: Double)

    private fun computeLinearRegression(yValues: List<Double>): RegressionStats {
        val n = yValues.size
        if (n < 2) return RegressionStats(0.0, yValues.firstOrNull() ?: 0.0, 0.0, 0.0)
        val xMean = (n - 1) / 2.0
        val yMean = yValues.average()
        var num = 0.0
        var den = 0.0
        for (i in 0 until n) {
            val dx = i - xMean
            num += dx * (yValues[i] - yMean)
            den += dx * dx
        }
        val slope = if (den > 1e-12) num / den else 0.0
        val intercept = yMean - slope * xMean
        var ssTot = 0.0
        var ssRes = 0.0
        for (i in 0 until n) {
            val pred = intercept + slope * i
            ssRes += (yValues[i] - pred).pow(2)
            ssTot += (yValues[i] - yMean).pow(2)
        }
        val r2 = if (ssTot > 1e-12) (1.0 - (ssRes / ssTot)).coerceIn(0.0, 1.0) else 0.0
        val rmse = sqrt(ssRes / n)
        return RegressionStats(slope, intercept, r2, rmse)
    }

    private fun pearson(rows: List<List<String>>, idxA: Int, idxB: Int): Double? {
        val pairs = rows.mapNotNull { row ->
            val a = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(idxA))
            val b = CsvAndGcsLoader.parseCleanNumber(row.getOrNull(idxB))
            if (a != null && b != null) a to b else null
        }
        if (pairs.size < 3) return null
        val meanA = pairs.sumOf { it.first } / pairs.size
        val meanB = pairs.sumOf { it.second } / pairs.size
        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for ((a, b) in pairs) {
            val da = a - meanA
            val db = b - meanB
            num += da * db
            denA += da * da
            denB += db * db
        }
        val denom = sqrt(denA * denB)
        return if (denom > 1e-12) (num / denom).coerceIn(-1.0, 1.0) else null
    }

    private fun percentile(sorted: List<Double>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        if (sorted.size == 1) return sorted.first()
        val rank = (p / 100.0) * (sorted.size - 1)
        val lo = rank.toInt()
        val hi = (lo + 1).coerceAtMost(sorted.lastIndex)
        val frac = rank - lo
        return sorted[lo] + frac * (sorted[hi] - sorted[lo])
    }

    private fun round2(v: Double): Double = kotlin.math.round(v * 100.0) / 100.0

    private fun fmt(v: Double?): String {
        if (v == null) return "—"
        return String.format(Locale.US, "%,.2f", v)
    }
}

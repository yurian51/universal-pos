package space.altavox.domain.ai

import java.util.Locale

/** Produces deterministic, bounded statistics over every imported row. */
object CsvDatasetAnalyzer {
    fun summarize(dataset: CsvDataset, maxOutputChars: Int = 6_000): String {
        require(maxOutputChars >= 500) { "Summary output limit is too small." }
        val output = StringBuilder()
        output.appendLine("Dataset dimensions: ${dataset.rowCount} rows × ${dataset.headers.size} columns.")
        output.appendLine("Statistics below are calculated locally over all imported rows.")

        dataset.headers.forEach { header ->
            val values = dataset.rows.map { it[header].orEmpty().trim() }
            val present = values.filter { it.isNotEmpty() }
            val missing = values.size - present.size
            val numeric = present.mapNotNull(::parseNumber)
            output.append("\nColumn '$header': ")
            output.append("${present.size} populated, $missing empty.")
            if (present.isNotEmpty() && numeric.size == present.size) {
                val sum = numeric.sum()
                output.append(
                    " Numeric: count=${numeric.size}, sum=${format(sum)}, average=${format(sum / numeric.size)}, " +
                        "min=${format(numeric.minOrNull() ?: 0.0)}, max=${format(numeric.maxOrNull() ?: 0.0)}."
                )
            } else if (present.isNotEmpty()) {
                val top = present.groupingBy { it.take(100) }.eachCount()
                    .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                    .take(5)
                if (top.isNotEmpty()) {
                    output.append(" Most common values: ")
                    output.append(top.joinToString("; ") { "${it.key.take(60)} (${it.value})" })
                    output.append('.')
                }
            }
            if (output.length >= maxOutputChars) {
                output.setLength(maxOutputChars)
                output.append("\n[Summary truncated to fit the AI context limit.]")
                return output.toString()
            }
        }
        return output.toString()
    }

    private fun parseNumber(value: String): Double? {
        val normalized = value.replace(",", "")
        if (!normalized.matches(Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)%?"))) return null
        return normalized.removeSuffix("%").toDoubleOrNull()
    }

    private fun format(value: Double): String =
        String.format(Locale.US, "%.2f", value)
}

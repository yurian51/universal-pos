package com.example.domain.ai

/**
 * Parses user-supplied CSV datasets for read-only AI exploration.
 *
 * Imported rows are intentionally kept separate from POS ledger entities:
 * importing a CSV must never create sales, products, payments, or journal entries.
 */
data class CsvDataset(
    val headers: List<String>,
    val rows: List<Map<String, String>>
) {
    val rowCount: Int get() = rows.size
}

object CsvDatasetParser {
    private const val DEFAULT_MAX_CHARS = 10 * 1024 * 1024
    private const val DEFAULT_MAX_ROWS = 100_000
    private const val DEFAULT_MAX_COLUMNS = 200

    fun parse(
        content: String,
        maxChars: Int = DEFAULT_MAX_CHARS,
        maxRows: Int = DEFAULT_MAX_ROWS,
        maxColumns: Int = DEFAULT_MAX_COLUMNS
    ): CsvDataset {
        require(content.length <= maxChars) { "CSV exceeds the maximum supported size." }
        require(maxRows > 0 && maxColumns > 0) { "CSV limits must be positive." }

        val records = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0

        fun finishField() {
            row += field.toString()
            field.setLength(0)
        }

        fun finishRow() {
            finishField()
            if (row.any { it.isNotBlank() }) {
                require(row.size <= maxColumns) { "CSV contains more than $maxColumns columns." }
                records += row.toList()
                require(records.size <= maxRows + 1) { "CSV contains more than $maxRows data rows." }
            }
            row.clear()
        }

        while (index < content.length) {
            val char = content[index]
            if (quoted) {
                when {
                    char == '"' && index + 1 < content.length && content[index + 1] == '"' -> {
                        field.append('"')
                        index++
                    }
                    char == '"' -> quoted = false
                    else -> field.append(char)
                }
            } else {
                when (char) {
                    '"' -> {
                        require(field.isEmpty()) { "Unexpected quote inside an unquoted CSV field." }
                        quoted = true
                    }
                    ',' -> finishField()
                    '\n' -> finishRow()
                    '\r' -> {
                        finishRow()
                        if (index + 1 < content.length && content[index + 1] == '\n') index++
                    }
                    else -> field.append(char)
                }
            }
            index++
        }

        require(!quoted) { "CSV contains an unterminated quoted field." }
        if (field.isNotEmpty() || row.isNotEmpty()) finishRow()
        require(records.isNotEmpty()) { "CSV is empty or has no header row." }

        val rawHeaders = records.first().mapIndexed { column, value ->
            val cleaned = value.removePrefix("\uFEFF").trim()
            cleaned.ifBlank { "Column ${column + 1}" }
        }
        val headers = makeUniqueHeaders(rawHeaders)
        val dataRows = records.drop(1).map { values ->
            headers.mapIndexed { column, header ->
                header to values.getOrElse(column) { "" }
            }.toMap()
        }
        return CsvDataset(headers, dataRows)
    }

    private fun makeUniqueHeaders(values: List<String>): List<String> {
        val used = mutableSetOf<String>()
        return values.mapIndexed { index, original ->
            val base = original.ifBlank { "Column ${index + 1}" }
            var candidate = base
            var suffix = 2
            while (!used.add(candidate.lowercase())) {
                candidate = "$base ($suffix)"
                suffix++
            }
            candidate
        }
    }
}

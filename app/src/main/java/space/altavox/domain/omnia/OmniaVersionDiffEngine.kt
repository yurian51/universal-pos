package space.altavox.domain.omnia

/**
 * Pure-Kotlin snapshot serializer and before/after diff engine (safe on plain JVM unit tests
 * without relying on Android stubbed org.json classes).
 */
object OmniaVersionDiffEngine {

    fun diff(
        fromVersion: Int,
        before: Map<String, String>,
        toVersion: Int,
        after: Map<String, String>
    ): OmniaVersionDiff {
        val allKeys = (before.keys + after.keys).toSortedSet()
        val changes = mutableListOf<OmniaFieldDiff>()
        for (key in allKeys) {
            val prev = before[key]
            val next = after[key]
            when {
                prev == null && next != null -> changes += OmniaFieldDiff(key, null, next, OmniaFieldDiffType.ADDED)
                prev != null && next == null -> changes += OmniaFieldDiff(key, prev, null, OmniaFieldDiffType.REMOVED)
                prev != next -> changes += OmniaFieldDiff(key, prev, next, OmniaFieldDiffType.CHANGED)
            }
        }
        return OmniaVersionDiff(fromVersion = fromVersion, toVersion = toVersion, changes = changes)
    }

    fun diffJson(
        fromVersion: Int,
        beforeJson: String,
        toVersion: Int,
        afterJson: String
    ): OmniaVersionDiff = diff(
        fromVersion = fromVersion,
        before = parseFlatJsonObject(beforeJson),
        toVersion = toVersion,
        after = parseFlatJsonObject(afterJson)
    )

    fun toFlatJsonObject(fields: Map<String, String>): String {
        if (fields.isEmpty()) return "{}"
        val sb = StringBuilder(fields.size * 32 + 2)
        sb.append('{')
        var first = true
        for ((k, v) in fields.toSortedMap()) {
            if (!first) sb.append(',')
            first = false
            sb.append('"').append(escapeJson(k)).append("\":\"").append(escapeJson(v)).append('"')
        }
        sb.append('}')
        return sb.toString()
    }

    fun parseFlatJsonObject(raw: String): Map<String, String> {
        val trimmed = raw.trim()
        if (trimmed.length < 2 || !trimmed.startsWith('{') || !trimmed.endsWith('}')) return emptyMap()
        val result = LinkedHashMap<String, String>()
        var i = 1
        val end = trimmed.length - 1
        while (i < end) {
            while (i < end && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= end || trimmed[i] != '"') break
            val (key, afterKey) = readJsonString(trimmed, i) ?: break
            i = afterKey
            while (i < end && trimmed[i].isWhitespace()) i++
            if (i >= end || trimmed[i] != ':') break
            i++
            while (i < end && trimmed[i].isWhitespace()) i++
            if (i >= end) break
            if (trimmed[i] == '"') {
                val (value, afterVal) = readJsonString(trimmed, i) ?: break
                result[key] = value
                i = afterVal
            } else {
                val start = i
                while (i < end && trimmed[i] != ',') i++
                val token = trimmed.substring(start, i).trim()
                if (token != "null") result[key] = token
            }
        }
        return result
    }

    /**
     * Neutralizes CSV spreadsheet formula injection (CWE-1236) and quotes RFC 4180 cells.
     */
    fun escapeCsvCell(raw: String): String {
        val clean = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val neutralized = if (clean.isNotEmpty() && clean[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$clean"
        } else {
            clean
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u%04x".format(ch.code))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun readJsonString(src: String, startQuote: Int): Pair<String, Int>? {
        val sb = StringBuilder()
        var i = startQuote + 1
        while (i < src.length) {
            val ch = src[i]
            if (ch == '"') return sb.toString() to (i + 1)
            if (ch == '\\' && i + 1 < src.length) {
                val next = src[i + 1]
                when (next) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> if (i + 5 < src.length) {
                        val hex = src.substring(i + 2, i + 6).toIntOrNull(16)
                        if (hex != null) sb.append(hex.toChar())
                        i += 4
                    }
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return null
    }
}

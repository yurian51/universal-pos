package space.altavox.domain.sms

data class ParsedRecipient(
    val phoneNormalized: String,
    val displayName: String
)

data class BulkRecipientParseResult(
    val validRecipients: List<ParsedRecipient>,
    val duplicateCount: Int,
    val invalidEntries: List<String>
)

/**
 * Parses CSV, newline, or comma-separated bulk SMS recipient inputs,
 * normalizes Tanzania MSISDNs, removes duplicates, and reports invalid rows.
 */
object SmsRecipientParser {

    fun parseAndDeduplicate(rawInput: String): BulkRecipientParseResult {
        val valid = mutableListOf<ParsedRecipient>()
        val seenPhones = mutableSetOf<String>()
        val invalid = mutableListOf<String>()
        var duplicates = 0

        val lines = rawInput.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            // Skip common CSV header rows cleanly
            val lower = line.lowercase()
            if (lower.startsWith("phone,") || lower.startsWith("name,phone") || lower == "phone" || lower == "number") {
                continue
            }

            // Support either "Name, 0712345678", "0712345678, Name", or comma-separated phones
            val tokens = line.split(',', ';', '\t').map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.size == 2) {
                val p0 = SmsPartsCalculator.normalizeTanzaniaPhone(tokens[0])
                val p1 = SmsPartsCalculator.normalizeTanzaniaPhone(tokens[1])
                when {
                    p0 != null && p1 == null -> addRecipient(p0, tokens[1], seenPhones, valid) { duplicates++ }
                    p1 != null && p0 == null -> addRecipient(p1, tokens[0], seenPhones, valid) { duplicates++ }
                    p0 != null && p1 != null -> {
                        addRecipient(p0, "", seenPhones, valid) { duplicates++ }
                        addRecipient(p1, "", seenPhones, valid) { duplicates++ }
                    }
                    else -> invalid.add(line)
                }
            } else {
                for (token in tokens) {
                    val normalized = SmsPartsCalculator.normalizeTanzaniaPhone(token)
                    if (normalized == null) {
                        invalid.add(token)
                    } else {
                        addRecipient(normalized, "", seenPhones, valid) { duplicates++ }
                    }
                }
            }
        }

        return BulkRecipientParseResult(
            validRecipients = valid,
            duplicateCount = duplicates,
            invalidEntries = invalid
        )
    }

    private inline fun addRecipient(
        normalizedPhone: String,
        displayName: String,
        seenPhones: MutableSet<String>,
        out: MutableList<ParsedRecipient>,
        onDuplicate: () -> Unit
    ) {
        if (seenPhones.add(normalizedPhone)) {
            out.add(ParsedRecipient(phoneNormalized = normalizedPhone, displayName = displayName))
        } else {
            onDuplicate()
        }
    }
}

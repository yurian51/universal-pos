package space.altavox.domain.numbering

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Document types that receive gap-controlled sequential numbers per
 * business + branch + financial year. Keys match `Business.invoicePrefixes`.
 */
enum class DocumentType(val key: String, val defaultPrefix: String) {
    SALE("SALE", "INV"),
    RECEIPT("RECEIPT", "RCP"),
    QUOTATION("QUOTATION", "QTN"),
    ORDER("ORDER", "SO"),
    PROFORMA("PROFORMA", "PF"),
    CHALLAN("CHALLAN", "DC"),
    PURCHASE("PURCHASE", "PUR"),
    EXPENSE("EXPENSE", "EXP"),
    PAYMENT_IN("PAYMENT_IN", "PIN"),
    PAYMENT_OUT("PAYMENT_OUT", "POUT"),
    OFFLINE_SALE("OFFLINE_SALE", "OFF");

    companion object {
        fun fromKey(key: String): DocumentType? = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

object FinancialYear {
    /**
     * Returns a label such as `2026` (calendar year) or `2026-27` when the
     * financial year starts in a month other than January.
     */
    fun labelFor(epochMs: Long, startMonth: Int = 1, zoneId: ZoneId = ZoneId.systemDefault()): String {
        require(startMonth in 1..12) { "Financial year start month must be between 1 and 12." }
        val date = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zoneId)
        if (startMonth == 1) return date.year.toString()
        val startYear = if (date.monthValue >= startMonth) date.year else date.year - 1
        val endYearShort = ((startYear + 1) % 100).toString().padStart(2, '0')
        return "$startYear-$endYearShort"
    }
}

object DocumentNumberFormatter {
    private val SAFE_SEGMENT = Regex("[^A-Za-z0-9]")

    fun sanitizeSegment(raw: String, maxLength: Int = 12): String =
        raw.trim().uppercase().replace(SAFE_SEGMENT, "").take(maxLength)

    /**
     * Formats `PREFIX-BRANCH-FY-000001`. Blank branch codes are omitted so
     * single-branch businesses keep short numbers.
     */
    fun format(
        prefix: String,
        branchCode: String,
        financialYear: String,
        sequence: Long,
        padding: Int = 6
    ): String {
        require(sequence > 0L) { "Sequence must be positive." }
        require(padding in 1..12) { "Padding must be between 1 and 12." }
        val cleanPrefix = sanitizeSegment(prefix).ifBlank { "DOC" }
        val cleanBranch = sanitizeSegment(branchCode, maxLength = 8)
        val cleanYear = financialYear.trim().replace(Regex("[^0-9-]"), "").take(9)
        return listOf(cleanPrefix, cleanBranch, cleanYear, sequence.toString().padStart(padding, '0'))
            .filter { it.isNotBlank() }
            .joinToString("-")
    }

    fun resolvePrefix(type: DocumentType, businessPrefixes: Map<String, String>): String =
        businessPrefixes[type.key]?.takeIf { it.isNotBlank() } ?: type.defaultPrefix
}

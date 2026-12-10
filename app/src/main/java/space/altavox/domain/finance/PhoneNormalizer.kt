package space.altavox.domain.finance

object PhoneNormalizer {
    fun toE164Tz(raw: String): String? {
        val input = raw.trim()
        if (input.isEmpty()) return null
        if (input.any { it !in '0'..'9' && it !in setOf('+', ' ', '-', '(', ')') }) return null
        if (input.count { it == '+' } > 1 || ('+' in input && !input.startsWith('+'))) return null

        val compact = input.filterNot { it.isWhitespace() || it == '-' || it == '(' || it == ')' }
        val normalized = when {
            compact.startsWith("+255") -> compact.drop(1)
            compact.startsWith("0") -> "255${compact.drop(1)}"
            compact.startsWith("255") -> compact
            else -> return null
        }
        return normalized.takeIf { it.length == 12 && it.startsWith("255") && it.all { digit -> digit in '0'..'9' } }
    }

    fun normalizeForSearch(raw: String): String {
        val digits = raw.filter(Char::isDigit)
        return when {
            digits.startsWith("255") -> digits
            digits.startsWith("0") -> "255${digits.drop(1)}"
            else -> digits
        }
    }
}

object RepeatVisitCouponPolicy {
    fun shouldIssue(nextVisitCount: Long, everyN: Long): Boolean =
        everyN > 0L && nextVisitCount > 0L && nextVisitCount % everyN == 0L

    fun canRedeem(usedAtPresent: Boolean, expiresAtEpochMs: Long?, nowEpochMs: Long): Boolean =
        !usedAtPresent && expiresAtEpochMs != null && expiresAtEpochMs > nowEpochMs
}

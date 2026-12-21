package space.altavox.domain.enterprise

import org.json.JSONObject

enum class RiskCaseStatus(val labelEn: String, val labelSw: String) {
    OPEN("Open", "Wazi"),
    INVESTIGATING("Investigating", "Inachunguzwa"),
    ESCALATED("Escalated", "Imepelekwa Juu"),
    RESOLVED_BENIGN("Resolved — Benign", "Imetatuliwa — Salama"),
    CONFIRMED_VIOLATION("Confirmed Violation", "Ukiukaji Umethibitishwa");

    val isTerminal: Boolean get() = this == RESOLVED_BENIGN || this == CONFIRMED_VIOLATION

    companion object {
        fun fromStored(raw: String): RiskCaseStatus =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: OPEN
    }
}

object RiskCaseEngine {
    fun allowedTransitions(current: RiskCaseStatus): List<RiskCaseStatus> = when (current) {
        RiskCaseStatus.OPEN -> listOf(RiskCaseStatus.INVESTIGATING, RiskCaseStatus.ESCALATED, RiskCaseStatus.RESOLVED_BENIGN)
        RiskCaseStatus.INVESTIGATING -> listOf(RiskCaseStatus.ESCALATED, RiskCaseStatus.RESOLVED_BENIGN, RiskCaseStatus.CONFIRMED_VIOLATION)
        RiskCaseStatus.ESCALATED -> listOf(RiskCaseStatus.RESOLVED_BENIGN, RiskCaseStatus.CONFIRMED_VIOLATION)
        RiskCaseStatus.RESOLVED_BENIGN, RiskCaseStatus.CONFIRMED_VIOLATION -> emptyList()
    }

    /**
     * Ensures human oversight: terminal decisions require both an assigned reviewer and resolution note.
     */
    fun validateTransition(
        from: RiskCaseStatus,
        to: RiskCaseStatus,
        reviewerName: String,
        resolutionNote: String
    ): String? {
        if (to !in allowedTransitions(from)) {
            return "Invalid status transition from ${from.labelEn} to ${to.labelEn}."
        }
        if (to.isTerminal) {
            if (reviewerName.isBlank()) return "Assign a reviewer before closing this case."
            if (resolutionNote.trim().length < 5) return "Enter a resolution note (at least 5 characters)."
        }
        return null
    }
}

data class CashCountSummary(
    val countedTotalMinor: Long,
    val expectedTotalMinor: Long,
    val varianceMinor: Long,
    val severity: String, // BALANCED, MINOR, REQUIRES_REVIEW
    val denominationsJson: String
)

object CashDenominationEngine {
    /** Official Tanzania Shilling (TZS) banknotes & coins in descending order. */
    val TZS_DENOMINATIONS: List<Long> = listOf(10_000L, 5_000L, 2_000L, 1_000L, 500L, 200L, 100L, 50L)
    const val MINOR_VARIANCE_THRESHOLD = 2_000L

    fun calculate(
        countsByDenomination: Map<Long, Int>,
        expectedTotalMinor: Long
    ): CashCountSummary {
        val json = JSONObject()
        var total = 0L
        TZS_DENOMINATIONS.forEach { denom ->
            val qty = (countsByDenomination[denom] ?: 0).coerceAtLeast(0)
            json.put(denom.toString(), qty)
            total += denom * qty.toLong()
        }
        val variance = total - expectedTotalMinor.coerceAtLeast(0L)
        val absVar = kotlin.math.abs(variance)
        val severity = when {
            absVar == 0L -> "BALANCED"
            absVar <= MINOR_VARIANCE_THRESHOLD -> "MINOR"
            else -> "REQUIRES_REVIEW"
        }
        return CashCountSummary(
            countedTotalMinor = total,
            expectedTotalMinor = expectedTotalMinor.coerceAtLeast(0L),
            varianceMinor = variance,
            severity = severity,
            denominationsJson = json.toString()
        )
    }
}

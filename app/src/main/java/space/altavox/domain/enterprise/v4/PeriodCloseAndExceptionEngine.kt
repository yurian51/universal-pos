package space.altavox.domain.enterprise.v4

import space.altavox.data.local.FinancialPeriodEntity

enum class FinancialPeriodStatus(val labelEn: String, val labelSw: String) {
    OPEN("Open", "Wazi"),
    UNDER_REVIEW("Under Review", "Inakaguliwa"),
    CLOSED("Closed", "Imefungwa"),
    LOCKED("Locked", "Imefungwa Kabisa"),
    REOPENED("Reopened", "Imefunguliwa Tena");

    val blocksPosting: Boolean get() = this == CLOSED || this == LOCKED

    companion object {
        fun fromStored(raw: String): FinancialPeriodStatus =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: OPEN
    }
}

enum class ExceptionStatus(val labelEn: String, val labelSw: String) {
    OPEN("Open", "Wazi"),
    ACKNOWLEDGED("Acknowledged", "Imetambuliwa"),
    RETRYING("Retrying", "Inajaribiwa Tena"),
    RESOLVED("Resolved", "Imetatuliwa"),
    IGNORED("Ignored", "Imepuuzwa");

    companion object {
        fun fromStored(raw: String): ExceptionStatus =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: OPEN
    }
}

enum class ExceptionSeverity(val rank: Int) {
    CRITICAL(0),
    HIGH(1),
    MEDIUM(2),
    LOW(3);

    companion object {
        fun fromStored(raw: String): ExceptionSeverity =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

/**
 * Pure domain guards for financial period locks, reconciliation statuses,
 * and operational exception lifecycle management.
 */
object PeriodCloseAndExceptionEngine {

    fun isTimestampBlockedByLock(
        timestampEpochMs: Long,
        periods: List<FinancialPeriodEntity>
    ): FinancialPeriodEntity? = periods.firstOrNull { period ->
        val status = FinancialPeriodStatus.fromStored(period.status)
        status.blocksPosting &&
            timestampEpochMs >= period.startEpochMs &&
            timestampEpochMs < period.endExclusiveEpochMs
    }

    fun validatePeriodTransition(
        current: FinancialPeriodStatus,
        target: FinancialPeriodStatus,
        reason: String,
        hasReopenPermission: Boolean
    ): String? {
        if (current == target) return "Period is already ${target.labelEn}."
        return when (target) {
            FinancialPeriodStatus.UNDER_REVIEW ->
                if (current == FinancialPeriodStatus.OPEN || current == FinancialPeriodStatus.REOPENED) null
                else "Only Open or Reopened periods can move to Under Review."
            FinancialPeriodStatus.CLOSED ->
                if (current == FinancialPeriodStatus.OPEN || current == FinancialPeriodStatus.UNDER_REVIEW || current == FinancialPeriodStatus.REOPENED) null
                else "Locked periods must be reopened before closing again."
            FinancialPeriodStatus.LOCKED ->
                if (current == FinancialPeriodStatus.CLOSED || current == FinancialPeriodStatus.UNDER_REVIEW) null
                else "Close or review the period before locking."
            FinancialPeriodStatus.REOPENED -> {
                if (!hasReopenPermission) return "Authorized manager permission is required to reopen a closed/locked period."
                if (current != FinancialPeriodStatus.CLOSED && current != FinancialPeriodStatus.LOCKED) {
                    return "Only Closed or Locked periods can be reopened."
                }
                if (reason.trim().length < 5) "A clear audit reason (min 5 chars) is required to reopen a financial period."
                else null
            }
            FinancialPeriodStatus.OPEN -> "Use Reopened status with an audit reason instead of resetting directly to Open."
        }
    }

    fun classifyReconciliationStatus(expectedMinor: Long, actualMinor: Long): Pair<Long, String> {
        val diff = actualMinor - expectedMinor
        return diff to if (diff == 0L) "BALANCED" else "DISCREPANCY"
    }

    fun validateExceptionTransition(
        current: ExceptionStatus,
        target: ExceptionStatus,
        retryEligible: Boolean,
        note: String
    ): String? {
        if (current == target) return "Exception is already ${target.labelEn}."
        return when (target) {
            ExceptionStatus.ACKNOWLEDGED ->
                if (current == ExceptionStatus.OPEN || current == ExceptionStatus.RETRYING) null
                else "Only Open or Retrying exceptions can be acknowledged."
            ExceptionStatus.RETRYING ->
                if (!retryEligible) "This exception is marked non-retryable."
                else if (current == ExceptionStatus.OPEN || current == ExceptionStatus.ACKNOWLEDGED) null
                else "Resolved or ignored exceptions cannot be retried."
            ExceptionStatus.RESOLVED, ExceptionStatus.IGNORED ->
                if (note.trim().length < 4) "Resolution/ignore note (min 4 chars) is required for the audit trail."
                else null
            ExceptionStatus.OPEN ->
                if (current == ExceptionStatus.RESOLVED || current == ExceptionStatus.IGNORED) null
                else "Already active."
        }
    }
}

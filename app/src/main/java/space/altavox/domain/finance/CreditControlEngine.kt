package space.altavox.domain.finance

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

data class OpenBill(
    val partyId: String,
    val partyName: String,
    val reference: String,
    val dueDateIso: String,
    val balanceMinor: Long
)

/** [daysOverdue] is positive when late, zero or negative when still within terms, and null when the bill has no valid due date. */
data class AgedBill(val bill: OpenBill, val daysOverdue: Long?)

enum class CreditStatus { NO_LIMIT, WITHIN_LIMIT, NEAR_LIMIT, OVER_LIMIT }

data class CreditPosition(
    val limitMinor: Long,
    val outstandingMinor: Long,
    val headroomMinor: Long,
    val utilizationPct: Int?,
    val status: CreditStatus
)

/** Vyapar style credit limit checks and Tally style bill-wise outstanding ageing. */
object CreditControlEngine {

    const val NEAR_LIMIT_PCT = 80

    fun daysOverdue(dueDateIso: String, today: LocalDate): Long? {
        val raw = dueDateIso.trim().take(10)
        if (raw.isEmpty()) return null
        val due = try {
            LocalDate.parse(raw)
        } catch (_: DateTimeParseException) {
            return null
        }
        return ChronoUnit.DAYS.between(due, today)
    }

    /** Drops settled bills, then lists the most overdue first and bills without a due date last. */
    fun ageBills(bills: List<OpenBill>, today: LocalDate): List<AgedBill> =
        bills.filter { it.balanceMinor > 0L }
            .map { AgedBill(it, daysOverdue(it.dueDateIso, today)) }
            .sortedWith(
                compareByDescending<AgedBill> { it.daysOverdue != null }
                    .thenByDescending { it.daysOverdue ?: Long.MIN_VALUE }
                    .thenByDescending { it.bill.balanceMinor }
            )

    fun creditPosition(limitMinor: Long, outstandingMinor: Long): CreditPosition {
        if (limitMinor <= 0L) {
            return CreditPosition(0L, outstandingMinor, 0L, null, CreditStatus.NO_LIMIT)
        }
        val used = outstandingMinor.coerceAtLeast(0L)
        val pct = (used * 100 / limitMinor).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val status = when {
            used > limitMinor -> CreditStatus.OVER_LIMIT
            pct >= NEAR_LIMIT_PCT -> CreditStatus.NEAR_LIMIT
            else -> CreditStatus.WITHIN_LIMIT
        }
        return CreditPosition(limitMinor, outstandingMinor, limitMinor - used, pct, status)
    }

    /** True when adding [newCreditMinor] of credit sales would push the customer past a configured limit. */
    fun wouldExceedLimit(limitMinor: Long, outstandingMinor: Long, newCreditMinor: Long): Boolean =
        limitMinor > 0L && newCreditMinor > 0L &&
            outstandingMinor.coerceAtLeast(0L) + newCreditMinor > limitMinor
}

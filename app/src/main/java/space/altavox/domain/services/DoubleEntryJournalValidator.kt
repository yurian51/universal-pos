package space.altavox.domain.services

enum class JournalSide { DEBIT, CREDIT }

data class JournalLine(
    val accountId: String,
    val side: JournalSide,
    val amountMinor: Long,
    val memo: String = ""
)

data class JournalValidation(
    val debitTotalMinor: Long,
    val creditTotalMinor: Long,
    val isBalanced: Boolean
)

object DoubleEntryJournalValidator {
    /** Validation only. Posting, account permissions and period locks stay in the accounting engine. */
    fun validate(lines: List<JournalLine>): JournalValidation {
        require(lines.size >= 2) { "A journal needs at least two lines." }
        lines.forEach {
            require(it.accountId.isNotBlank()) { "Account ID cannot be blank." }
            require(it.amountMinor > 0L) { "Journal amounts must be positive." }
        }
        val debit = lines.filter { it.side == JournalSide.DEBIT }
            .fold(0L) { sum, line -> Math.addExact(sum, line.amountMinor) }
        val credit = lines.filter { it.side == JournalSide.CREDIT }
            .fold(0L) { sum, line -> Math.addExact(sum, line.amountMinor) }
        require(debit > 0L && credit > 0L) { "A journal must contain both debit and credit lines." }
        return JournalValidation(debit, credit, debit == credit)
    }

    fun requireBalanced(lines: List<JournalLine>): JournalValidation {
        val result = validate(lines)
        require(result.isBalanced) { "Journal is unbalanced: debit and credit totals differ." }
        return result
    }
}

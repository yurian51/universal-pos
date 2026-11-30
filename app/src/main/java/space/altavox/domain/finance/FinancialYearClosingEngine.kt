package space.altavox.domain.finance

import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount

data class FinancialYearReview(
    val startEpochMs: Long,
    val endExclusiveEpochMs: Long,
    val journalEntryCount: Int,
    val debitTotalMinor: Long,
    val creditTotalMinor: Long,
    val trialBalanceDifferenceMinor: Long,
    val balanceSheetBalanced: Boolean,
    val issues: List<String>
) {
    val isReadyForClosing: Boolean get() = issues.isEmpty()
}

/** Read-only pre-close checks. Posting and period locking require server-enforced guards. */
object FinancialYearClosingEngine {
    fun review(
        startEpochMs: Long,
        endExclusiveEpochMs: Long,
        entries: List<JournalEntry>,
        accounts: List<LedgerAccount>
    ): FinancialYearReview {
        val issues = mutableListOf<String>()
        if (startEpochMs < 0L || endExclusiveEpochMs <= startEpochMs) {
            issues += "The financial-year date range is invalid."
            return FinancialYearReview(startEpochMs, endExclusiveEpochMs, 0, 0L, 0L, 0L, false, issues)
        }
        val undated = entries.count { it.createdAt == null }
        if (undated > 0) issues += "$undated journal entries have no confirmed posting date."
        val period = entries.filter {
            val time = it.createdAt?.toDate()?.time ?: return@filter false
            time >= startEpochMs && time < endExclusiveEpochMs
        }
        if (period.isEmpty()) issues += "No dated journal entries were found in this period."
        period.forEach { entry ->
            val debit = entry.lines.sumOf { (it["debitMinor"] as? Number)?.toLong() ?: 0L }
            val credit = entry.lines.sumOf { (it["creditMinor"] as? Number)?.toLong() ?: 0L }
            val invalidLine = entry.lines.any { line ->
                val d = (line["debitMinor"] as? Number)?.toLong() ?: 0L
                val c = (line["creditMinor"] as? Number)?.toLong() ?: 0L
                d < 0L || c < 0L || (d > 0L && c > 0L) ||
                    (line["accountCode"] as? String).isNullOrBlank()
            }
            if (invalidLine || debit != entry.totalDebitMinor || credit != entry.totalCreditMinor ||
                entry.totalDebitMinor <= 0L || entry.totalDebitMinor != entry.totalCreditMinor
            ) issues += "Journal " + entry.entryNumber.ifBlank { entry.id } + " is incomplete or unbalanced."
        }
        val debitTotal = period.sumOf { it.totalDebitMinor }
        val creditTotal = period.sumOf { it.totalCreditMinor }
        if (debitTotal != creditTotal) issues += "Period debits and credits do not balance."
        val trial = AccountingEngine.computeTrialBalance(accounts, period)
        val difference = trial.sumOf { it.debitTotalMinor } - trial.sumOf { it.creditTotalMinor }
        if (difference != 0L) issues += "Trial Balance is out by " + difference + " minor currency units."
        val balance = AccountingEngine.computeBalanceSheet(trial)
        if (!balance.isBalanced) issues += "Balance Sheet does not balance."
        return FinancialYearReview(
            startEpochMs, endExclusiveEpochMs, period.size, debitTotal, creditTotal,
            difference, balance.isBalanced, issues.distinct()
        )
    }
}

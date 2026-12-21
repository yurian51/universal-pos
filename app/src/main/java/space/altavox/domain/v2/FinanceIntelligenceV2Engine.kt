package space.altavox.domain.v2

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

data class BankStatementEntry(
    val lineId: String,
    val referenceCode: String,
    val amountMinor: Long,
    val dateIso: String,
    val description: String = ""
)

data class LedgerCashEntry(
    val ledgerId: String,
    val referenceCode: String,
    val amountMinor: Long,
    val dateIso: String
)

enum class ReconMatchType {
    EXACT_MATCH,
    AMOUNT_TOLERANCE_MATCH,
    UNMATCHED_BANK,
    UNMATCHED_LEDGER
}

data class ReconMatchRow(
    val matchType: ReconMatchType,
    val bankLineId: String?,
    val ledgerId: String?,
    val varianceMinor: Long,
    val note: String
)

data class ProfitLeakageReport(
    val discountErosionMinor: Long,
    val voidedSalesMinor: Long,
    val refundedSalesMinor: Long,
    val stockShrinkageMinor: Long,
    val totalLeakageMinor: Long
)

data class BudgetVarianceRow(
    val category: String,
    val budgetMinor: Long,
    val actualMinor: Long,
    val varianceMinor: Long,
    val variancePct: BigDecimal,
    val isOverBudget: Boolean
)

data class WorkingCapitalMetrics(
    val dioDays: BigDecimal,
    val dsoDays: BigDecimal,
    val dpoDays: BigDecimal,
    val cashConversionCycleDays: BigDecimal
)

/**
 * Phase 6: Universal Finance Intelligence v2.
 * All financial math uses exact Long minor units or BigDecimal (HALF_UP).
 */
object FinanceIntelligenceV2Engine {

    fun reconcileBankToLedger(
        bankLines: List<BankStatementEntry>,
        ledgerEntries: List<LedgerCashEntry>,
        toleranceMinor: Long = 0L
    ): List<ReconMatchRow> {
        val safeTol = toleranceMinor.coerceAtLeast(0L)
        val remainingLedger = ledgerEntries.toMutableList()
        val results = mutableListOf<ReconMatchRow>()

        for (bank in bankLines) {
            val bankRef = bank.referenceCode.trim().uppercase()
            val exactIdx = remainingLedger.indexOfFirst {
                (bankRef.isNotBlank() && it.referenceCode.trim().uppercase() == bankRef && it.amountMinor == bank.amountMinor)
            }
            if (exactIdx >= 0) {
                val matched = remainingLedger.removeAt(exactIdx)
                results += ReconMatchRow(ReconMatchType.EXACT_MATCH, bank.lineId, matched.ledgerId, 0L, "Ref & amount matched")
                continue
            }

            val tolIdx = remainingLedger.indexOfFirst {
                val refOk = bankRef.isNotBlank() && it.referenceCode.trim().uppercase() == bankRef
                val withinTol = abs(it.amountMinor - bank.amountMinor) <= safeTol
                (refOk && withinTol) || (bankRef.isBlank() && it.dateIso == bank.dateIso && withinTol)
            }
            if (tolIdx >= 0) {
                val matched = remainingLedger.removeAt(tolIdx)
                val diff = bank.amountMinor - matched.amountMinor
                val type = if (diff == 0L) ReconMatchType.EXACT_MATCH else ReconMatchType.AMOUNT_TOLERANCE_MATCH
                results += ReconMatchRow(type, bank.lineId, matched.ledgerId, diff, "Matched within tolerance ($diff)")
            } else {
                results += ReconMatchRow(ReconMatchType.UNMATCHED_BANK, bank.lineId, null, bank.amountMinor, "Unmatched bank entry")
            }
        }

        remainingLedger.forEach { l ->
            results += ReconMatchRow(ReconMatchType.UNMATCHED_LEDGER, null, l.ledgerId, -l.amountMinor, "Unmatched ledger entry")
        }
        return results
    }

    fun calculateProfitLeakage(
        discountErosionMinor: Long,
        voidedSalesMinor: Long,
        refundedSalesMinor: Long,
        stockShrinkageMinor: Long
    ): ProfitLeakageReport {
        val disc = discountErosionMinor.coerceAtLeast(0L)
        val voids = voidedSalesMinor.coerceAtLeast(0L)
        val refs = refundedSalesMinor.coerceAtLeast(0L)
        val shrink = stockShrinkageMinor.coerceAtLeast(0L)
        return ProfitLeakageReport(
            discountErosionMinor = disc,
            voidedSalesMinor = voids,
            refundedSalesMinor = refs,
            stockShrinkageMinor = shrink,
            totalLeakageMinor = disc + voids + refs + shrink
        )
    }

    fun computeBudgetVariance(
        budgetsByCategory: Map<String, Long>,
        actualsByCategory: Map<String, Long>
    ): List<BudgetVarianceRow> {
        val keys = (budgetsByCategory.keys + actualsByCategory.keys).distinct().sorted()
        return keys.map { cat ->
            val budget = (budgetsByCategory[cat] ?: 0L).coerceAtLeast(0L)
            val actual = (actualsByCategory[cat] ?: 0L).coerceAtLeast(0L)
            val variance = actual - budget
            val pct = if (budget > 0L) {
                BigDecimal.valueOf(variance)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(budget), 2, RoundingMode.HALF_UP)
            } else {
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            }
            BudgetVarianceRow(
                category = cat,
                budgetMinor = budget,
                actualMinor = actual,
                varianceMinor = variance,
                variancePct = pct,
                isOverBudget = actual > budget && budget > 0L
            )
        }
    }

    fun computeWorkingCapitalCycle(
        inventoryValueMinor: Long,
        accountsReceivableMinor: Long,
        accountsPayableMinor: Long,
        periodCogsMinor: Long,
        periodRevenueMinor: Long,
        periodDays: Int = 30
    ): WorkingCapitalMetrics {
        val days = BigDecimal.valueOf(periodDays.coerceAtLeast(1).toLong())
        val dio = if (periodCogsMinor > 0L) {
            BigDecimal.valueOf(inventoryValueMinor.coerceAtLeast(0L)).multiply(days)
                .divide(BigDecimal.valueOf(periodCogsMinor), 1, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
        val dso = if (periodRevenueMinor > 0L) {
            BigDecimal.valueOf(accountsReceivableMinor.coerceAtLeast(0L)).multiply(days)
                .divide(BigDecimal.valueOf(periodRevenueMinor), 1, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)
        val dpo = if (periodCogsMinor > 0L) {
            BigDecimal.valueOf(accountsPayableMinor.coerceAtLeast(0L)).multiply(days)
                .divide(BigDecimal.valueOf(periodCogsMinor), 1, RoundingMode.HALF_UP)
        } else BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)

        return WorkingCapitalMetrics(
            dioDays = dio,
            dsoDays = dso,
            dpoDays = dpo,
            cashConversionCycleDays = dio.add(dso).subtract(dpo).setScale(1, RoundingMode.HALF_UP)
        )
    }
}

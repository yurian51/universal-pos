package space.altavox.domain.finance

import java.math.BigInteger
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.JournalEntry

data class DrawerLedgerComparison(
    val linkedSaleMinor: Long,
    val linkedRefundMinor: Long,
    val salesDifferenceMinor: Long,
    val linkedEntries: Int
)

object DrawerLedgerComparisonEngine {
    fun compare(session: CashSession, entries: List<JournalEntry>): DrawerLedgerComparison {
        require(session.id.isNotBlank() && session.businessId.isNotBlank() && session.branchId.isNotBlank())
        require(session.cashSalesMinor >= 0L)
        val linked = entries.filter {
            it.businessId == session.businessId && it.branchId == session.branchId &&
                it.cashSessionId == session.id && it.sourceType in setOf("SALE", "REFUND")
        }
        fun net(entry: JournalEntry): BigInteger = entry.lines
            .filter { it["accountCode"] == "1010" }
            .fold(BigInteger.ZERO) { sum, line ->
                val debit = line["debitMinor"] as? Long ?: throw IllegalArgumentException("Invalid cash debit")
                val credit = line["creditMinor"] as? Long ?: throw IllegalArgumentException("Invalid cash credit")
                require(debit >= 0L && credit >= 0L)
                sum.add(BigInteger.valueOf(debit)).subtract(BigInteger.valueOf(credit))
            }
        val sales = linked.filter { it.sourceType == "SALE" }.fold(BigInteger.ZERO) { sum, entry -> sum.add(net(entry)) }
        val refunds = linked.filter { it.sourceType == "REFUND" }.fold(BigInteger.ZERO) { sum, entry -> sum.subtract(net(entry)) }
        require(sales.signum() >= 0 && refunds.signum() >= 0)
        fun checkedLong(value: BigInteger): Long {
            require(value >= BigInteger.valueOf(Long.MIN_VALUE) && value <= BigInteger.valueOf(Long.MAX_VALUE))
            return value.toLong()
        }
        return DrawerLedgerComparison(
            linkedSaleMinor = checkedLong(sales),
            linkedRefundMinor = checkedLong(refunds),
            salesDifferenceMinor = checkedLong(BigInteger.valueOf(session.cashSalesMinor).subtract(sales)),
            linkedEntries = linked.size
        )
    }
}

package space.altavox.domain.finance

data class RatioInputs(
    val cashAndBankMinor: Long,
    val receivablesMinor: Long,
    val inventoryMinor: Long,
    val payablesMinor: Long,
    val taxPayableMinor: Long,
    val loansMinor: Long,
    val netSalesMinor: Long,
    val cogsMinor: Long,
    val grossProfitMinor: Long,
    val netProfitMinor: Long,
    val periodDays: Int
)

/** Every ratio is null when its denominator is zero or negative, so the UI can show "-" instead of a misleading number. */
data class BusinessRatios(
    val currentRatio: Double?,
    val quickRatio: Double?,
    val debtToEquity: Double?,
    val grossMarginPct: Double?,
    val netMarginPct: Double?,
    val debtorDays: Double?,
    val creditorDays: Double?,
    val inventoryTurnover: Double?,
    val inventoryDays: Double?
)

/** Tally Prime style Ratio Analysis computed from the same figures the Balance Sheet and P&L use. */
object BusinessRatioEngine {

    fun compute(input: RatioInputs): BusinessRatios {
        val days = input.periodDays.coerceAtLeast(1)
        val currentAssets = input.cashAndBankMinor + input.receivablesMinor + input.inventoryMinor
        val quickAssets = input.cashAndBankMinor + input.receivablesMinor
        val currentLiabilities = input.payablesMinor + input.taxPayableMinor
        val totalLiabilities = currentLiabilities + input.loansMinor
        val equity = currentAssets - totalLiabilities

        return BusinessRatios(
            currentRatio = divide(currentAssets, currentLiabilities),
            quickRatio = divide(quickAssets, currentLiabilities),
            debtToEquity = divide(totalLiabilities, equity),
            grossMarginPct = divide(input.grossProfitMinor * 100, input.netSalesMinor),
            netMarginPct = divide(input.netProfitMinor * 100, input.netSalesMinor),
            debtorDays = divide(input.receivablesMinor * days, input.netSalesMinor),
            creditorDays = divide(input.payablesMinor * days, input.cogsMinor),
            inventoryTurnover = divide(input.cogsMinor, input.inventoryMinor),
            inventoryDays = divide(input.inventoryMinor * days, input.cogsMinor)
        )
    }

    private fun divide(numerator: Long, denominator: Long): Double? =
        if (denominator > 0L) numerator.toDouble() / denominator.toDouble() else null
}

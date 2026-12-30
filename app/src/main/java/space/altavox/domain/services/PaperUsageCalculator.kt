package space.altavox.domain.services

/** Paper stock usage measured in physical sheets, independent of print-job billing units. */
data class PaperUsageSnapshot(
    val sheetsPerReam: Long = 500L,
    val openingSheets: Long,
    val sheetsConsumed: Long,
    val sheetsReceived: Long = 0L,
    val lowStockThresholdSheets: Long = 50L
) {
    init {
        require(sheetsPerReam > 0L) { "Sheets per ream must be positive." }
        require(openingSheets >= 0L && sheetsConsumed >= 0L && sheetsReceived >= 0L) {
            "Paper quantities cannot be negative."
        }
        require(lowStockThresholdSheets >= 0L) { "Low-stock threshold cannot be negative." }
    }
}

data class PaperUsageResult(
    val availableSheets: Long,
    val fullReams: Long,
    val looseSheets: Long,
    val consumedReamsEquivalent: Double,
    val isLowStock: Boolean,
    val isExhausted: Boolean
)

object PaperUsageCalculator {
    fun calculate(stock: PaperUsageSnapshot): PaperUsageResult {
        val available = Math.subtractExact(Math.addExact(stock.openingSheets, stock.sheetsReceived), stock.sheetsConsumed)
        require(available >= 0L) { "Paper consumption exceeds available stock." }
        return PaperUsageResult(
            availableSheets = available,
            fullReams = available / stock.sheetsPerReam,
            looseSheets = available % stock.sheetsPerReam,
            consumedReamsEquivalent = stock.sheetsConsumed.toDouble() / stock.sheetsPerReam.toDouble(),
            isLowStock = available in 1..stock.lowStockThresholdSheets,
            isExhausted = available == 0L
        )
    }
}

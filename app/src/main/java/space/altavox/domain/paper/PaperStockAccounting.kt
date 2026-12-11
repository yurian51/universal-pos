package space.altavox.domain.paper

/** Explicit lot intent; historical records remain unclassified until reviewed. */
enum class PaperStockPurpose(val label: String) {
    SALE_STOCK("For sale"),
    BUSINESS_OPERATION("Internal business use"),
    MIXED("Mixed purpose"),
    LEGACY_UNCLASSIFIED("Needs classification");

    companion object {
        fun fromRaw(raw: String?): PaperStockPurpose =
            entries.firstOrNull { it.name.equals(raw?.trim().orEmpty(), ignoreCase = true) }
                ?: LEGACY_UNCLASSIFIED
    }
}

data class PaperStockReconciliation(val purchasedSheets: Long, val remainingSheets: Long, val consumedSheets: Long, val wastedSheets: Long, val approvedAdjustmentSheets: Long = 0L) {
    init { require(listOf(purchasedSheets, remainingSheets, consumedSheets, wastedSheets, approvedAdjustmentSheets).all { it >= 0 }) }
    /** Signed delta: positive indicates unexplained shortage, negative indicates surplus. */
    val unexplainedDeltaSheets: Long get() = purchasedSheets - remainingSheets - consumedSheets - wastedSheets - approvedAdjustmentSheets
    val isBalanced: Boolean get() = unexplainedDeltaSheets == 0L
}

data class PaperQuantityDisplay(val exactSheets: Long, val wholeReams: Long, val remainderSheets: Long, val sheetsPerReam: Int) {
    val label: String get() = if (wholeReams == 0L) "$exactSheets sheets" else wholeReams.toString() + " ream" + (if (wholeReams == 1L) "" else "s") + " + " + remainderSheets + " sheets (" + exactSheets + " total)"
}

object PaperStockAccounting {
    fun quantity(sheets: Long, sheetsPerReam: Int = DEFAULT_SHEETS_PER_REAM): PaperQuantityDisplay {
        require(sheets >= 0) { "Sheet quantity cannot be negative." }
        require(sheetsPerReam > 0) { "Sheets per ream must be positive." }
        return PaperQuantityDisplay(sheets, sheets / sheetsPerReam, sheets % sheetsPerReam, sheetsPerReam)
    }
    fun reconcile(purchasedSheets: Long, remainingSheets: Long, consumedSheets: Long, wastedSheets: Long, approvedAdjustmentSheets: Long = 0L) =
        PaperStockReconciliation(purchasedSheets, remainingSheets, consumedSheets, wastedSheets, approvedAdjustmentSheets)
}
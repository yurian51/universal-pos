package space.altavox.domain.paper

const val DEFAULT_SHEETS_PER_REAM = 500
const val DEFAULT_SHEETS_PER_BOX = 2500
const val DEFAULT_SHEETS_PER_CARTON = 5000

enum class PaperUnit(val label: String) {
    REAM("Ream"),
    SHEET("Sheet"),
    BOX("Box"),
    CARTON("Carton");

    companion object {
        fun fromRaw(raw: String): PaperUnit =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) || it.label.equals(raw.trim(), ignoreCase = true) }
                ?: REAM
    }
}

enum class PaperLotStatus(val label: String) {
    AVAILABLE("Available"),
    IN_USE("In Use"),
    EXHAUSTED("Exhausted"),
    ARCHIVED("Archived");

    companion object {
        fun fromRaw(raw: String): PaperLotStatus =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: AVAILABLE
    }
}

enum class PaperMovementType(val label: String, val isAddition: Boolean) {
    PURCHASE("Purchase", true),
    CUSTOMER_PHOTOCOPY("Customer Photocopy", false),
    CUSTOMER_PRINTING("Customer Printing", false),
    OFFICE_USAGE("Office Usage", false),
    ADMINISTRATIVE_USAGE("Administrative Usage", false),
    WASTAGE("Wastage", false),
    DAMAGED_STOCK("Damaged Stock", false),
    STOCK_ADJUSTMENT("Stock Adjustment", false),
    RETURN("Supplier / Job Return", true),
    REVERSAL("Reversal", true);

    companion object {
        fun fromRaw(raw: String): PaperMovementType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: STOCK_ADJUSTMENT
    }
}

enum class PaperConsumptionType(val label: String, val movementType: PaperMovementType, val isRevenueBearing: Boolean) {
    CUSTOMER_PHOTOCOPY("Customer Photocopy", PaperMovementType.CUSTOMER_PHOTOCOPY, true),
    CUSTOMER_PRINTING("Customer Printing", PaperMovementType.CUSTOMER_PRINTING, true),
    OFFICE_USAGE("Office Usage", PaperMovementType.OFFICE_USAGE, false),
    ADMINISTRATIVE_USAGE("Administrative Usage", PaperMovementType.ADMINISTRATIVE_USAGE, false),
    WASTAGE("Wastage", PaperMovementType.WASTAGE, false),
    DAMAGED_STOCK("Damaged Stock", PaperMovementType.DAMAGED_STOCK, false);

    companion object {
        fun fromRaw(raw: String): PaperConsumptionType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: CUSTOMER_PHOTOCOPY
    }
}

enum class PaperAllocationStrategy(val label: String) {
    FIFO("FIFO (Oldest Lot First)"),
    FEFO("FEFO (Nearest Review/Expiry First)"),
    MANUAL("Manual Multi-Lot Split"),
    SPECIFIC_LOT("Specific Lot");

    companion object {
        fun fromRaw(raw: String): PaperAllocationStrategy =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: FIFO
    }
}

enum class PaperCostingPolicy(val label: String) {
    FIFO_LOT_ACTUAL("Lot-Actual (FIFO/Allocated)"),
    WEIGHTED_AVERAGE("Weighted Average Sheet Cost");

    companion object {
        fun fromRaw(raw: String): PaperCostingPolicy =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: FIFO_LOT_ACTUAL
    }
}

enum class PrintSides(val label: String, val sidesPerSheet: Int) {
    SINGLE("Single-sided (1-up)", 1),
    DOUBLE("Double-sided (Duplex)", 2);

    companion object {
        fun fromRaw(raw: String): PrintSides {
            val clean = raw.trim().lowercase()
            return if (clean.contains("double") || clean.contains("duplex") || clean == "2") DOUBLE else SINGLE
        }
    }
}

enum class OfficeUsageCategory(val label: String) {
    INTERNAL_OFFICE_PRINTING("Internal Office Printing"),
    SCHOOL_ADMINISTRATION("School Administration"),
    RECEIPTS_AND_DOCUMENTS("Receipts & Documents"),
    REPORTS("Reports"),
    TRAINING_MATERIALS("Training Materials"),
    INTERNAL_PHOTOCOPYING("Internal Photocopying"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): OfficeUsageCategory =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) || it.label.equals(raw.trim(), ignoreCase = true) }
                ?: OTHER
    }
}

enum class PaperAlertSeverity { INFO, WARNING, CRITICAL }

enum class PaperAlertType(val label: String) {
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock"),
    NEAR_EXHAUSTION("Ream Near Exhaustion"),
    UNEXPECTED_CONSUMPTION("Unexpected Consumption Spike"),
    HIGH_WASTAGE("High Wastage Rate"),
    NEGATIVE_STOCK_PREVENTED("Negative Stock Prevented"),
    FAILED_RECONCILIATION("Failed Stock Reconciliation"),
    UNCLASSIFIED_LOTS("Unclassified Lots")
}

data class PaperAlert(
    val id: String,
    val type: PaperAlertType,
    val severity: PaperAlertSeverity,
    val productId: String,
    val productName: String,
    val lotId: String = "",
    val title: String,
    val detail: String,
    val createdEpochMs: Long = System.currentTimeMillis()
)

data class PaperSheetCalculation(
    val originalPages: Long,
    val copyCount: Long,
    val printSides: PrintSides,
    val pagesPerSheet: Int,
    val theoreticalBaseSheets: Long,
    val wastedSheets: Long,
    val theoreticalTotalSheets: Long,
    val actualSheetsConsumed: Long,
    val operatorConfirmedActual: Boolean,
    val discrepancySheets: Long
)

data class PaperLotSnapshot(
    val id: String,
    val productId: String,
    val lotNumber: String,
    val purchasedSheets: Long,
    val remainingSheets: Long,
    val consumedSheets: Long,
    val wastedSheets: Long,
    val totalCostMinor: Long,
    val purchaseDateEpochMs: Long,
    val expiryOrReviewEpochMs: Long?,
    val status: PaperLotStatus,
    val stockPurpose: PaperStockPurpose = PaperStockPurpose.LEGACY_UNCLASSIFIED
)

data class StockPurposeAllocationNotice(
    val saleStockSheets: Long,
    val unclassifiedSheets: Long,
    val operationalSheets: Long,
    val mixedSheets: Long,
    val warnsSaleStockUsed: Boolean,
    val summary: String
)

data class PlannedLotSlice(
    val lotId: String,
    val lotNumber: String,
    val sheetsTaken: Long,
    val remainingBefore: Long,
    val remainingAfter: Long,
    val allocatedCostMinor: Long,
    val unitCostMinorDisplay: Long,
    val exhaustedNow: Boolean
)

data class PaperLotAllocationResult(
    val slices: List<PlannedLotSlice>,
    val totalSheetsAllocated: Long,
    val totalAllocatedCostMinor: Long
)

data class PaperDashboardMetrics(
    val totalReamsPurchased: Long = 0L,
    val totalSheetsPurchased: Long = 0L,
    val totalSheetsConsumed: Long = 0L,
    val totalRemainingSheets: Long = 0L,
    val remainingReamsEquivalentFormatted: String = "0.00 reams",
    val exhaustedReamsCount: Int = 0,
    val activeReamsCount: Int = 0,
    val totalPaperPurchaseValueMinor: Long = 0L,
    val remainingInventoryValueMinor: Long = 0L,
    val customerPhotocopySheets: Long = 0L,
    val customerPhotocopyRevenueMinor: Long = 0L,
    val customerPhotocopyCostMinor: Long = 0L,
    val customerPrintingSheets: Long = 0L,
    val customerPrintingRevenueMinor: Long = 0L,
    val customerPrintingCostMinor: Long = 0L,
    val officeSheetsConsumed: Long = 0L,
    val officeUsageCostMinor: Long = 0L,
    val wastedSheetsTotal: Long = 0L,
    val wastageCostMinor: Long = 0L,
    val wastageRatePct: Int = 0,
    val consumptionPct: Int = 0,
    val lowStockAlertCount: Int = 0,
    val criticalOutOfStockCount: Int = 0
)

enum class PaperReportType(val title: String) {
    CURRENT_INVENTORY_SUMMARY("Current Paper Inventory Summary"),
    LOT_LEVEL_STOCK("Lot-Level Stock & Ream Balances"),
    PHOTOCOPY_CONSUMPTION("Photocopy Paper Consumption"),
    PRINTING_CONSUMPTION("Printing Paper Consumption"),
    OFFICE_USAGE("Office Paper Usage Breakdown"),
    WASTAGE_AND_DAMAGE("Paper Wastage & Damaged Stock"),
    EXHAUSTED_REAMS_HISTORY("Exhausted Reams History"),
    CONSUMPTION_BY_EMPLOYEE("Paper Consumption by Employee"),
    CONSUMPTION_BY_DEPARTMENT("Paper Consumption by Department"),
    PAPER_COST_VS_REVENUE("Paper Cost vs Revenue & Margin"),
    DAILY_TREND("Daily Paper Consumption Trend"),
    WEEKLY_TREND("Weekly Paper Consumption Trend"),
    MONTHLY_TREND("Monthly Paper Consumption Trend"),
    MOVEMENT_AUDIT_LOG("Full Paper Movement Audit Log")
}

data class PaperCostReportFilter(
    val startEpochMs: Long? = null,
    val endEpochMs: Long? = null,
    val branchId: String = "",
    val productId: String = "",
    val operatorUid: String = "",
    val department: String = "",
    val movementType: String = ""
)

data class PaperReportTable(
    val reportType: PaperReportType,
    val title: String,
    val subtitle: String,
    val kpis: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<List<String>>,
    val totalsRow: List<String> = emptyList(),
    val rightAlignedColumns: Set<Int> = emptySet()
)

data class PaperConsumptionSummary(
    val productId: String,
    val productName: String,
    val sheetsPerReam: Int,
    val totalPurchasedSheets: Long,
    val remainingSheets: Long,
    val customerPhotocopySheets: Long,
    val customerPrintingSheets: Long,
    val officeUsageSheets: Long,
    val wastedSheets: Long,
    val customerRevenueMinor: Long,
    val customerPaperCostMinor: Long,
    val officePaperCostMinor: Long,
    val wastageCostMinor: Long
)

data class PaperExhaustionForecast(
    val productId: String,
    val productName: String,
    val remainingSheets: Long,
    val avgDailyConsumptionSheets: Long,
    val estimatedDaysUntilExhaustion: Int?,
    val recommendedReorderReams: Long,
    val activeHistoryDays: Int,
    val insufficientData: Boolean,
    val rationale: String
)

data class PaperConsumptionAnomaly(
    val productId: String,
    val productName: String,
    val observedSheets: Long,
    val baselineAvgSheets: Long,
    val severity: PaperAlertSeverity,
    val message: String
)

interface PaperAnalyticsProvider {
    suspend fun getConsumptionSummary(businessId: String, filter: PaperCostReportFilter): List<PaperConsumptionSummary>
    suspend fun getExhaustionForecast(businessId: String, productId: String): PaperExhaustionForecast?
    suspend fun detectAnomalousConsumption(businessId: String): List<PaperConsumptionAnomaly>
}

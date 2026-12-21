package space.altavox.domain.operations

// ---------------------------------------------------------------------------
// RST-003: Table Reservations & Service Charge Automation
// ---------------------------------------------------------------------------

data class TableReservation(
    val reservationId: String,
    val tableId: String,
    val guestName: String,
    val partySize: Int,
    val startEpochMinutes: Long,
    val durationMinutes: Long = 90L
) {
    val endEpochMinutes: Long get() = startEpochMinutes + durationMinutes.coerceAtLeast(15L)
}

object HospitalityServiceEngine {
    fun canSeatReservation(
        existing: List<TableReservation>,
        candidate: TableReservation,
        tableCapacity: Int
    ): Result<TableReservation> {
        if (candidate.partySize <= 0) {
            return Result.failure(IllegalArgumentException("Party size must be positive."))
        }
        if (candidate.partySize > tableCapacity) {
            return Result.failure(IllegalStateException("Party size (${candidate.partySize}) exceeds capacity ($tableCapacity)."))
        }
        val overlaps = existing.any { r ->
            r.tableId == candidate.tableId &&
                candidate.startEpochMinutes < r.endEpochMinutes &&
                candidate.endEpochMinutes > r.startEpochMinutes
        }
        if (overlaps) {
            return Result.failure(IllegalStateException("Table ${candidate.tableId} already reserved for this slot."))
        }
        return Result.success(candidate)
    }

    /** Integer minor-unit service charge with optional tax-on-service-charge. */
    fun calculateServiceCharge(
        subtotalMinor: Long,
        serviceChargeBps: Int,
        taxRateBps: Int = 1800,
        taxAppliesToServiceCharge: Boolean = true
    ): Pair<Long, Long> {
        val safeSub = subtotalMinor.coerceAtLeast(0L)
        val sc = (Math.multiplyExact(safeSub, serviceChargeBps.coerceIn(0, 5000).toLong()) + 5000L) / 10000L
        val scTax = if (taxAppliesToServiceCharge) {
            (Math.multiplyExact(sc, taxRateBps.coerceIn(0, 10000).toLong()) + 5000L) / 10000L
        } else 0L
        return sc to scTax
    }
}

// ---------------------------------------------------------------------------
// ENT-003: Franchise Royalty & Intercompany Elimination Consolidation
// ---------------------------------------------------------------------------

data class BranchFinancialInput(
    val branchId: String,
    val grossSalesMinor: Long,
    val intercompanyTransferRevenueMinor: Long,
    val royaltyRateBps: Int = 500, // 5.00%
    val marketingFundBps: Int = 100 // 1.00%
)

data class BranchRoyaltySettlement(
    val branchId: String,
    val externalRevenueMinor: Long,
    val royaltyFeeMinor: Long,
    val marketingFundMinor: Long,
    val totalFranchiseDueMinor: Long
)

data class ConsolidatedFranchiseSummary(
    val branches: List<BranchRoyaltySettlement>,
    val grossBeforeEliminationMinor: Long,
    val intercompanyEliminatedMinor: Long,
    val consolidatedExternalRevenueMinor: Long,
    val totalRoyaltyDueMinor: Long
)

object FranchiseConsolidationEngine {
    /** Eliminates intercompany transfers before computing royalties & consolidated revenue. */
    fun consolidate(branches: List<BranchFinancialInput>): ConsolidatedFranchiseSummary {
        var grossSum = 0L
        var elimSum = 0L
        var extSum = 0L
        var royaltySum = 0L

        val settled = branches.map { b ->
            val gross = b.grossSalesMinor.coerceAtLeast(0L)
            val elim = b.intercompanyTransferRevenueMinor.coerceIn(0L, gross)
            val external = gross - elim
            val royalty = (Math.multiplyExact(external, b.royaltyRateBps.coerceIn(0, 5000).toLong()) + 5000L) / 10000L
            val marketing = (Math.multiplyExact(external, b.marketingFundBps.coerceIn(0, 5000).toLong()) + 5000L) / 10000L
            val due = Math.addExact(royalty, marketing)

            grossSum = Math.addExact(grossSum, gross)
            elimSum = Math.addExact(elimSum, elim)
            extSum = Math.addExact(extSum, external)
            royaltySum = Math.addExact(royaltySum, due)

            BranchRoyaltySettlement(b.branchId, external, royalty, marketing, due)
        }
        return ConsolidatedFranchiseSummary(settled, grossSum, elimSum, extSum, royaltySum)
    }
}

// ---------------------------------------------------------------------------
// POS-008: Self-Checkout Kiosk Lane Policy Guard
// ---------------------------------------------------------------------------

data class SelfCheckoutCartLine(
    val sku: String,
    val qty: Int,
    val lineTotalMinor: Long,
    val requiresPrescription: Boolean = false,
    val ageRestricted: Boolean = false
)

data class SelfCheckoutPolicyDecision(
    val allowedUnattended: Boolean,
    val staffApprovalReasons: List<String>,
    val totalMinor: Long,
    val totalUnits: Int
)

object SelfCheckoutPolicyEngine {
    fun evaluateCart(
        lines: List<SelfCheckoutCartLine>,
        maxUnits: Int = 25,
        maxAmountMinor: Long = 500_000L
    ): SelfCheckoutPolicyDecision {
        val totalUnits = lines.sumOf { it.qty.coerceAtLeast(0) }
        val totalMinor = lines.fold(0L) { acc, it -> Math.addExact(acc, it.lineTotalMinor.coerceAtLeast(0L)) }
        val reasons = mutableListOf<String>()

        if (lines.any { it.requiresPrescription }) {
            reasons += "Cart contains prescription-controlled items requiring pharmacist verification."
        }
        if (lines.any { it.ageRestricted }) {
            reasons += "Cart contains age-restricted items requiring ID verification."
        }
        if (totalUnits > maxUnits) {
            reasons += "Item count ($totalUnits) exceeds self-checkout lane limit ($maxUnits)."
        }
        if (totalMinor > maxAmountMinor) {
            reasons += "Cart total ($totalMinor) exceeds unattended limit ($maxAmountMinor)."
        }
        return SelfCheckoutPolicyDecision(
            allowedUnattended = reasons.isEmpty() && lines.isNotEmpty(),
            staffApprovalReasons = reasons,
            totalMinor = totalMinor,
            totalUnits = totalUnits
        )
    }
}

// ---------------------------------------------------------------------------
// HR-004: Configurable Statutory Payroll Estimator (User-Supplied Rate Table)
// ---------------------------------------------------------------------------

data class PayeBracket(
    val upperBoundInclusiveMinor: Long?, // null = top uncapped bracket
    val rateBps: Int // basis points, e.g., 800 = 8%
)

data class PayrollCalculationResult(
    val grossPayMinor: Long,
    val employeePensionMinor: Long,
    val employerPensionMinor: Long,
    val taxablePayMinor: Long,
    val payeTaxMinor: Long,
    val netPayMinor: Long
)

object ConfigurablePayrollEngine {
    /**
     * Progressive bracket payroll estimator strictly using caller-supplied rates/brackets
     * (never hardcodes statutory rates that may change by jurisdiction or tax year).
     */
    fun calculate(
        grossPayMinor: Long,
        employeePensionBps: Int,
        employerPensionBps: Int,
        payeBrackets: List<PayeBracket>
    ): PayrollCalculationResult {
        val gross = grossPayMinor.coerceAtLeast(0L)
        val empPen = (Math.multiplyExact(gross, employeePensionBps.coerceIn(0, 5000).toLong()) + 5000L) / 10000L
        val erPen = (Math.multiplyExact(gross, employerPensionBps.coerceIn(0, 5000).toLong()) + 5000L) / 10000L
        val taxable = (gross - empPen).coerceAtLeast(0L)

        var lower = 0L
        var tax = 0L
        val ordered = payeBrackets.sortedBy { it.upperBoundInclusiveMinor ?: Long.MAX_VALUE }
        for (b in ordered) {
            if (taxable <= lower) break
            val upper = b.upperBoundInclusiveMinor ?: taxable
            val slice = (minOf(taxable, upper) - lower).coerceAtLeast(0L)
            val sliceTax = (Math.multiplyExact(slice, b.rateBps.coerceIn(0, 10000).toLong()) + 5000L) / 10000L
            tax = Math.addExact(tax, sliceTax)
            lower = upper
        }
        val net = (gross - empPen - tax).coerceAtLeast(0L)
        return PayrollCalculationResult(gross, empPen, erPen, taxable, tax, net)
    }
}

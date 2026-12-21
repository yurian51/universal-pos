package space.altavox.domain.v2

import java.math.BigDecimal
import java.math.RoundingMode

enum class PrintJobStatus {
    QUEUED,
    PRINTING,
    READY_FOR_PICKUP,
    PICKED_UP,
    CANCELLED
}

data class PrintJobCostInput(
    val sheetsPerPack: Int = 500, // Configurable per product; never blindly assumed
    val packCostMinor: Long,
    val printableSheetsUsed: Long,
    val wastedSheets: Long = 0L,
    val billedImpressions: Long,
    val tonerCartridgeCostMinor: Long = 0L,
    val tonerYieldPages: Long = 0L,
    val totalQuotedMinor: Long,
    val depositPaidMinor: Long = 0L
)

data class PrintJobTicket(
    val jobId: String,
    val businessId: String,
    val customerName: String,
    val status: PrintJobStatus,
    val totalSheetsConsumed: Long,
    val paperCostMinor: Long,
    val tonerCostMinor: Long,
    val totalDirectCostMinor: Long,
    val estimatedProfitMinor: Long,
    val totalQuotedMinor: Long,
    val depositPaidMinor: Long,
    val balanceDueOnPickupMinor: Long
)

/**
 * Phase 10: Universal Stationery Pro job queue, configurable packaging (default 500 sheets/ream
 * with per-product override), toner/ink cost-per-page, deposit & pickup balance tracking.
 */
object StationeryJobQueueEngine {

    private val ALLOWED_TRANSITIONS = mapOf(
        PrintJobStatus.QUEUED to setOf(PrintJobStatus.PRINTING, PrintJobStatus.CANCELLED),
        PrintJobStatus.PRINTING to setOf(PrintJobStatus.READY_FOR_PICKUP, PrintJobStatus.CANCELLED),
        PrintJobStatus.READY_FOR_PICKUP to setOf(PrintJobStatus.PICKED_UP, PrintJobStatus.CANCELLED),
        PrintJobStatus.PICKED_UP to emptySet(),
        PrintJobStatus.CANCELLED to emptySet()
    )

    fun createJobTicket(
        jobId: String,
        businessId: String,
        customerName: String,
        input: PrintJobCostInput
    ): PrintJobTicket {
        require(businessId.isNotBlank()) { "businessId is required" }
        val packSize = input.sheetsPerPack.coerceAtLeast(1)
        val totalSheets = input.printableSheetsUsed.coerceAtLeast(0L) + input.wastedSheets.coerceAtLeast(0L)
        val paperCost = if (totalSheets > 0L && input.packCostMinor > 0L) {
            BigDecimal.valueOf(input.packCostMinor)
                .multiply(BigDecimal.valueOf(totalSheets))
                .divide(BigDecimal.valueOf(packSize.toLong()), 0, RoundingMode.HALF_UP)
                .toLong()
        } else 0L

        val tonerCost = if (input.billedImpressions > 0L && input.tonerCartridgeCostMinor > 0L && input.tonerYieldPages > 0L) {
            BigDecimal.valueOf(input.tonerCartridgeCostMinor)
                .multiply(BigDecimal.valueOf(input.billedImpressions))
                .divide(BigDecimal.valueOf(input.tonerYieldPages), 0, RoundingMode.HALF_UP)
                .toLong()
        } else 0L

        val directCost = paperCost + tonerCost
        val quote = input.totalQuotedMinor.coerceAtLeast(0L)
        val deposit = input.depositPaidMinor.coerceIn(0L, quote)

        return PrintJobTicket(
            jobId = jobId,
            businessId = businessId,
            customerName = customerName.trim().ifBlank { "Walk-in" },
            status = PrintJobStatus.QUEUED,
            totalSheetsConsumed = totalSheets,
            paperCostMinor = paperCost,
            tonerCostMinor = tonerCost,
            totalDirectCostMinor = directCost,
            estimatedProfitMinor = quote - directCost,
            totalQuotedMinor = quote,
            depositPaidMinor = deposit,
            balanceDueOnPickupMinor = (quote - deposit).coerceAtLeast(0L)
        )
    }

    fun transition(ticket: PrintJobTicket, nextStatus: PrintJobStatus, remainingBalancePaid: Boolean = false): Result<PrintJobTicket> {
        val allowed = ALLOWED_TRANSITIONS[ticket.status].orEmpty()
        if (nextStatus !in allowed) {
            return Result.failure(IllegalStateException("Invalid print job transition: ${ticket.status} -> $nextStatus"))
        }
        if (nextStatus == PrintJobStatus.PICKED_UP && ticket.balanceDueOnPickupMinor > 0L && !remainingBalancePaid) {
            return Result.failure(IllegalStateException("Cannot mark PICKED_UP while ${ticket.balanceDueOnPickupMinor} balance remains unpaid."))
        }
        return Result.success(
            ticket.copy(
                status = nextStatus,
                depositPaidMinor = if (remainingBalancePaid) ticket.totalQuotedMinor else ticket.depositPaidMinor,
                balanceDueOnPickupMinor = if (remainingBalancePaid) 0L else ticket.balanceDueOnPickupMinor
            )
        )
    }
}

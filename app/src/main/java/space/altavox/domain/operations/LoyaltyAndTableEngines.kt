package space.altavox.domain.operations

// ---------------------------------------------------------------------------
// Restaurant Floor Table & Kitchen Prep-Station Routing State Machine
// ---------------------------------------------------------------------------

enum class TableStatus { AVAILABLE, OCCUPIED, ORDER_SENT, BILL_REQUESTED, CLEANING }

enum class PrepStation { HOT_KITCHEN, COLD_STATION, BAR, GRILL, DESSERT }

data class FloorTable(
    val tableId: String,
    val label: String,
    val zone: String,
    val capacity: Int,
    val status: TableStatus = TableStatus.AVAILABLE,
    val activeSaleId: String? = null,
    val mergedIntoTableId: String? = null
)

data class KitchenTicketItem(
    val productId: String,
    val name: String,
    val quantity: Int,
    val station: PrepStation,
    val notes: String = ""
)

data class StationKitchenTicket(
    val tableId: String,
    val saleId: String,
    val station: PrepStation,
    val items: List<KitchenTicketItem>
)

object FloorTableEngine {
    private val validTransitions: Map<TableStatus, Set<TableStatus>> = mapOf(
        TableStatus.AVAILABLE to setOf(TableStatus.OCCUPIED),
        TableStatus.OCCUPIED to setOf(TableStatus.ORDER_SENT, TableStatus.BILL_REQUESTED, TableStatus.AVAILABLE),
        TableStatus.ORDER_SENT to setOf(TableStatus.ORDER_SENT, TableStatus.BILL_REQUESTED),
        TableStatus.BILL_REQUESTED to setOf(TableStatus.ORDER_SENT, TableStatus.CLEANING),
        TableStatus.CLEANING to setOf(TableStatus.AVAILABLE)
    )

    fun transition(table: FloorTable, target: TableStatus, saleId: String? = table.activeSaleId): Result<FloorTable> {
        val allowed = validTransitions[table.status].orEmpty()
        if (target !in allowed) {
            return Result.failure(IllegalStateException("Invalid table transition: ${table.status} -> $target"))
        }
        val nextSaleId = when (target) {
            TableStatus.AVAILABLE, TableStatus.CLEANING -> null
            else -> saleId?.takeIf { it.isNotBlank() }
        }
        return Result.success(table.copy(status = target, activeSaleId = nextSaleId))
    }

    fun routeKitchenTickets(
        tableId: String,
        saleId: String,
        items: List<KitchenTicketItem>
    ): List<StationKitchenTicket> {
        if (items.isEmpty()) return emptyList()
        return items
            .filter { it.quantity > 0 }
            .groupBy { it.station }
            .entries
            .sortedBy { it.key.ordinal }
            .map { (station, stationItems) ->
                StationKitchenTicket(
                    tableId = tableId,
                    saleId = saleId,
                    station = station,
                    items = stationItems
                )
            }
    }
}

// ---------------------------------------------------------------------------
// Append-Only Integer Loyalty Points Ledger Calculator
// ---------------------------------------------------------------------------

enum class LoyaltyEntryType { EARN, REDEEM, EXPIRE, ADJUSTMENT_CREDIT, ADJUSTMENT_DEBIT }

data class LoyaltyLedgerEntry(
    val entryId: String,
    val customerId: String,
    val type: LoyaltyEntryType,
    val points: Long,
    val saleId: String = "",
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long? = null
)

data class LoyaltyBalanceSummary(
    val customerId: String,
    val earnedPoints: Long,
    val redeemedPoints: Long,
    val expiredPoints: Long,
    val availablePoints: Long
)

object LoyaltyLedgerEngine {
    /**
     * Derives available loyalty balance strictly from append-only entries (never trusts a
     * mutable client running total).
     */
    fun summarize(
        customerId: String,
        entries: List<LoyaltyLedgerEntry>,
        asOfEpochMs: Long
    ): LoyaltyBalanceSummary {
        var earned = 0L
        var redeemed = 0L
        var expired = 0L

        for (entry in entries) {
            if (entry.customerId != customerId) continue
            val pts = entry.points.coerceAtLeast(0L)
            when (entry.type) {
                LoyaltyEntryType.EARN, LoyaltyEntryType.ADJUSTMENT_CREDIT -> {
                    val isExpired = entry.expiresAtEpochMs != null && entry.expiresAtEpochMs <= asOfEpochMs
                    if (isExpired) {
                        expired = safeAdd(expired, pts)
                    } else {
                        earned = safeAdd(earned, pts)
                    }
                }
                LoyaltyEntryType.REDEEM, LoyaltyEntryType.ADJUSTMENT_DEBIT -> {
                    redeemed = safeAdd(redeemed, pts)
                }
                LoyaltyEntryType.EXPIRE -> {
                    expired = safeAdd(expired, pts)
                }
            }
        }

        val available = (earned - redeemed).coerceAtLeast(0L)
        return LoyaltyBalanceSummary(
            customerId = customerId,
            earnedPoints = earned,
            redeemedPoints = redeemed,
            expiredPoints = expired,
            availablePoints = available
        )
    }

    /** Integer earn calculation, e.g. 1 point per 1,000 TZS spent. */
    fun calculateEarnPoints(netAmountMinor: Long, minorPerPoint: Long): Long {
        if (netAmountMinor <= 0L || minorPerPoint <= 0L) return 0L
        return netAmountMinor / minorPerPoint
    }

    /** Validates redemption against current balance and max % of cart allowed. */
    fun validateRedemption(
        availablePoints: Long,
        requestedPoints: Long,
        maxRedeemablePointsForCart: Long
    ): Result<Long> {
        if (requestedPoints <= 0L) {
            return Result.failure(IllegalArgumentException("Requested points must be positive."))
        }
        if (requestedPoints > availablePoints) {
            return Result.failure(IllegalStateException("Insufficient loyalty points ($availablePoints available)."))
        }
        if (requestedPoints > maxRedeemablePointsForCart) {
            return Result.failure(IllegalStateException("Exceeds cart redemption limit ($maxRedeemablePointsForCart max)."))
        }
        return Result.success(requestedPoints)
    }

    private fun safeAdd(a: Long, b: Long): Long =
        try {
            Math.addExact(a, b)
        } catch (_: ArithmeticException) {
            Long.MAX_VALUE
        }
}

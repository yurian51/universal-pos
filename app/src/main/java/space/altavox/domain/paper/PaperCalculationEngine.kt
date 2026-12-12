package space.altavox.domain.paper

import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BuiltJournalPayload
import space.altavox.domain.finance.JournalLineInput
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

class InsufficientPaperStockException(
    val requestedSheets: Long,
    val availableSheets: Long,
    message: String = "Insufficient paper stock: requested $requestedSheets sheets, only $availableSheets sheets available."
) : IllegalStateException(message)

object PaperCalculationEngine {

    fun toSheets(
        quantity: Long,
        unit: PaperUnit,
        sheetsPerReam: Int = DEFAULT_SHEETS_PER_REAM,
        sheetsPerBox: Int = DEFAULT_SHEETS_PER_BOX,
        sheetsPerCarton: Int = DEFAULT_SHEETS_PER_CARTON
    ): Long {
        require(quantity >= 0L) { "Quantity cannot be negative." }
        require(sheetsPerReam > 0) { "Sheets per ream must be greater than zero." }
        require(sheetsPerBox > 0) { "Sheets per box must be greater than zero." }
        val multiplier = when (unit) {
            PaperUnit.SHEET -> 1L
            PaperUnit.REAM -> sheetsPerReam.toLong()
            PaperUnit.BOX -> sheetsPerBox.toLong()
            PaperUnit.CARTON -> sheetsPerCarton.coerceAtLeast(sheetsPerBox).toLong()
        }
        return Math.multiplyExact(quantity, multiplier)
    }

    fun formatReamEquivalent(sheets: Long, sheetsPerReam: Int = DEFAULT_SHEETS_PER_REAM): String {
        val divisor = sheetsPerReam.coerceAtLeast(1)
        val reams = BigDecimal.valueOf(sheets)
            .divide(BigDecimal.valueOf(divisor.toLong()), 2, RoundingMode.HALF_UP)
        return "${reams.toPlainString()} reams ($sheets sheets)"
    }

    fun reamsDecimalString(sheets: Long, sheetsPerReam: Int = DEFAULT_SHEETS_PER_REAM): String {
        val divisor = sheetsPerReam.coerceAtLeast(1)
        return BigDecimal.valueOf(sheets)
            .divide(BigDecimal.valueOf(divisor.toLong()), 2, RoundingMode.HALF_UP)
            .toPlainString()
    }

    fun percentageInt(numerator: Long, denominator: Long): Int {
        if (denominator <= 0L || numerator <= 0L) return 0
        val pct = BigInteger.valueOf(numerator)
            .multiply(BigInteger.valueOf(100L))
            .divide(BigInteger.valueOf(denominator))
            .toLong()
        return pct.coerceIn(0L, 100L).toInt()
    }

    /**
     * Computes physical sheet usage for photocopy/print jobs without ever conflating document pages
     * with physical sheets. Collated jobs finish one full copy on separate sheets before starting
     * the next copy, so odd-page duplex documents use ceil(impressionsPerCopy / 2) sheets per copy.
     */
    fun calculatePhysicalSheets(
        originalPages: Long,
        copyCount: Long,
        printSides: PrintSides,
        pagesPerSheet: Int = 1,
        wastedSheets: Long = 0L,
        operatorConfirmedActualSheets: Long? = null
    ): PaperSheetCalculation {
        require(originalPages >= 0L) { "Original page count cannot be negative." }
        require(copyCount >= 1L) { "Copy count must be at least 1." }
        require(pagesPerSheet >= 1) { "Pages per sheet must be at least 1." }
        require(wastedSheets >= 0L) { "Wasted sheets cannot be negative." }
        if (operatorConfirmedActualSheets != null) {
            require(operatorConfirmedActualSheets >= 0L) { "Confirmed sheet count cannot be negative." }
        }

        val impressionsPerCopy = if (originalPages == 0L) {
            0L
        } else {
            (originalPages + pagesPerSheet.toLong() - 1L) / pagesPerSheet.toLong()
        }
        val sides = printSides.sidesPerSheet.toLong()
        val sheetsPerCopy = if (impressionsPerCopy == 0L) {
            0L
        } else {
            (impressionsPerCopy + sides - 1L) / sides
        }
        val theoreticalBaseSheets = Math.multiplyExact(sheetsPerCopy, copyCount)
        val theoreticalTotal = Math.addExact(theoreticalBaseSheets, wastedSheets)
        val actual = operatorConfirmedActualSheets ?: theoreticalTotal
        val confirmed = operatorConfirmedActualSheets != null
        return PaperSheetCalculation(
            originalPages = originalPages,
            copyCount = copyCount,
            printSides = printSides,
            pagesPerSheet = pagesPerSheet,
            theoreticalBaseSheets = theoreticalBaseSheets,
            wastedSheets = wastedSheets,
            theoreticalTotalSheets = theoreticalTotal,
            actualSheetsConsumed = actual,
            operatorConfirmedActual = confirmed,
            discrepancySheets = actual - theoreticalTotal
        )
    }

    /**
     * Exact cumulative BigInteger rational allocation so summing slices across a lot's lifetime
     * equals totalCostMinor with zero premature rounding drift.
     */
    fun allocateCostForLotSlice(
        purchasedSheets: Long,
        totalCostMinor: Long,
        alreadyConsumedSheets: Long,
        sliceSheets: Long
    ): Long {
        if (purchasedSheets <= 0L || totalCostMinor <= 0L || sliceSheets <= 0L) return 0L
        val before = alreadyConsumedSheets.coerceIn(0L, purchasedSheets)
        val after = (before + sliceSheets).coerceIn(0L, purchasedSheets)
        val totalCostBig = BigInteger.valueOf(totalCostMinor)
        val totalSheetsBig = BigInteger.valueOf(purchasedSheets)
        val cumBefore = BigInteger.valueOf(before).multiply(totalCostBig).divide(totalSheetsBig)
        val cumAfter = BigInteger.valueOf(after).multiply(totalCostBig).divide(totalSheetsBig)
        return (cumAfter - cumBefore).toExactLong().coerceAtLeast(0L)
    }

    fun informationalUnitCostMinor(totalCostMinor: Long, purchasedSheets: Long): Long {
        if (purchasedSheets <= 0L || totalCostMinor <= 0L) return 0L
        return BigDecimal.valueOf(totalCostMinor)
            .divide(BigDecimal.valueOf(purchasedSheets), 0, RoundingMode.HALF_UP)
            .toLong()
    }

    fun allocateWeightedAverageCost(
        totalRemainingSheets: Long,
        totalRemainingValueMinor: Long,
        sheetsRequested: Long
    ): Long {
        if (totalRemainingSheets <= 0L || totalRemainingValueMinor <= 0L || sheetsRequested <= 0L) return 0L
        val bounded = sheetsRequested.coerceAtMost(totalRemainingSheets)
        if (bounded == totalRemainingSheets) return totalRemainingValueMinor
        val num = BigInteger.valueOf(bounded).multiply(BigInteger.valueOf(totalRemainingValueMinor))
        val den = BigInteger.valueOf(totalRemainingSheets)
        val (quotient, remainder) = num.divideAndRemainder(den)
        val roundUp = remainder.multiply(BigInteger.valueOf(2L)) >= den
        return (if (roundUp) quotient + BigInteger.ONE else quotient).toExactLong().coerceAtMost(totalRemainingValueMinor)
    }

    fun remainingLotValueMinor(lot: PaperLotSnapshot): Long {
        if (lot.purchasedSheets <= 0L || lot.remainingSheets <= 0L || lot.totalCostMinor <= 0L) return 0L
        val alreadyDepleted = (lot.purchasedSheets - lot.remainingSheets).coerceIn(0L, lot.purchasedSheets)
        val totalCostBig = BigInteger.valueOf(lot.totalCostMinor)
        val totalSheetsBig = BigInteger.valueOf(lot.purchasedSheets)
        val depletedCost = BigInteger.valueOf(alreadyDepleted).multiply(totalCostBig).divide(totalSheetsBig)
        return (lot.totalCostMinor - depletedCost.toExactLong()).coerceAtLeast(0L)
    }

    fun planLotAllocation(
        lots: List<PaperLotSnapshot>,
        sheetsNeeded: Long,
        strategy: PaperAllocationStrategy = PaperAllocationStrategy.FIFO,
        specificLotId: String = "",
        manualSplits: Map<String, Long> = emptyMap(),
        costingPolicy: PaperCostingPolicy = PaperCostingPolicy.FIFO_LOT_ACTUAL,
        preventNegativeStock: Boolean = true,
        allowedPurposes: Set<PaperStockPurpose>? = null
    ): Result<PaperLotAllocationResult> {
        if (sheetsNeeded <= 0L) {
            return Result.failure(IllegalArgumentException("Consumed sheet quantity must be greater than zero."))
        }
        val openLots = lots.filter {
            it.remainingSheets > 0L &&
                (it.status == PaperLotStatus.AVAILABLE || it.status == PaperLotStatus.IN_USE) &&
                (allowedPurposes == null || it.stockPurpose in allowedPurposes)
        }
        val totalAvailable = openLots.sumOf { it.remainingSheets }
        if (preventNegativeStock && totalAvailable < sheetsNeeded) {
            return Result.failure(InsufficientPaperStockException(sheetsNeeded, totalAvailable))
        }

        val orderedCandidates: List<Pair<PaperLotSnapshot, Long>> = when (strategy) {
            PaperAllocationStrategy.FIFO -> {
                val sorted = openLots.sortedWith(compareBy<PaperLotSnapshot> { it.purchaseDateEpochMs }.thenBy { it.lotNumber })
                buildAutoTakeList(sorted, sheetsNeeded)
            }
            PaperAllocationStrategy.FEFO -> {
                val sorted = openLots.sortedWith(
                    compareBy<PaperLotSnapshot> { it.expiryOrReviewEpochMs == null }
                        .thenBy { it.expiryOrReviewEpochMs ?: Long.MAX_VALUE }
                        .thenBy { it.purchaseDateEpochMs }
                        .thenBy { it.lotNumber }
                )
                buildAutoTakeList(sorted, sheetsNeeded)
            }
            PaperAllocationStrategy.SPECIFIC_LOT -> {
                val target = openLots.firstOrNull { it.id == specificLotId }
                    ?: return Result.failure(IllegalArgumentException("Selected paper lot is not available."))
                if (target.remainingSheets < sheetsNeeded) {
                    return Result.failure(
                        InsufficientPaperStockException(
                            sheetsNeeded,
                            target.remainingSheets,
                            "Lot ${target.lotNumber} only has ${target.remainingSheets} sheets remaining."
                        )
                    )
                }
                listOf(target to sheetsNeeded)
            }
            PaperAllocationStrategy.MANUAL -> {
                val nonZero = manualSplits.filterValues { it > 0L }
                if (nonZero.isEmpty()) {
                    return Result.failure(IllegalArgumentException("Manual allocation requires at least one lot quantity."))
                }
                val sumRequested = nonZero.values.sum()
                if (sumRequested != sheetsNeeded) {
                    return Result.failure(
                        IllegalArgumentException("Manual lot split total ($sumRequested) must equal consumed sheets ($sheetsNeeded).")
                    )
                }
                val byId = openLots.associateBy { it.id }
                val pairs = mutableListOf<Pair<PaperLotSnapshot, Long>>()
                for ((lotId, req) in nonZero) {
                    val lot = byId[lotId]
                        ?: return Result.failure(IllegalArgumentException("Lot $lotId is unavailable or exhausted."))
                    if (lot.remainingSheets < req) {
                        return Result.failure(
                            InsufficientPaperStockException(
                                req,
                                lot.remainingSheets,
                                "Lot ${lot.lotNumber} has ${lot.remainingSheets} sheets remaining (requested $req)."
                            )
                        )
                    }
                    pairs.add(lot to req)
                }
                pairs
            }
        }

        val totalAllocated = orderedCandidates.sumOf { it.second }
        if (totalAllocated < sheetsNeeded) {
            return Result.failure(InsufficientPaperStockException(sheetsNeeded, totalAvailable))
        }

        val totalPoolValueMinor = openLots.sumOf { remainingLotValueMinor(it) }
        val totalWeightedCost = if (costingPolicy == PaperCostingPolicy.WEIGHTED_AVERAGE) {
            allocateWeightedAverageCost(totalAvailable, totalPoolValueMinor, totalAllocated)
        } else {
            0L
        }

        var remainingWeightedToAssign = totalWeightedCost
        var remainingWeightedSheets = totalAllocated

        val slices = orderedCandidates.mapIndexed { idx, (lot, take) ->
            val alreadyDepleted = (lot.purchasedSheets - lot.remainingSheets).coerceAtLeast(0L)
            val sliceCost = if (costingPolicy == PaperCostingPolicy.FIFO_LOT_ACTUAL) {
                allocateCostForLotSlice(
                    purchasedSheets = lot.purchasedSheets,
                    totalCostMinor = lot.totalCostMinor,
                    alreadyConsumedSheets = alreadyDepleted,
                    sliceSheets = take
                )
            } else {
                if (idx == orderedCandidates.lastIndex || remainingWeightedSheets <= take) {
                    remainingWeightedToAssign
                } else {
                    val share = BigInteger.valueOf(take)
                        .multiply(BigInteger.valueOf(remainingWeightedToAssign))
                        .divide(BigInteger.valueOf(remainingWeightedSheets))
                        .toExactLong()
                        .coerceAtMost(remainingWeightedToAssign)
                    remainingWeightedToAssign -= share
                    remainingWeightedSheets -= take
                    share
                }
            }
            val after = lot.remainingSheets - take
            PlannedLotSlice(
                lotId = lot.id,
                lotNumber = lot.lotNumber,
                sheetsTaken = take,
                remainingBefore = lot.remainingSheets,
                remainingAfter = after,
                allocatedCostMinor = sliceCost,
                unitCostMinorDisplay = informationalUnitCostMinor(lot.totalCostMinor, lot.purchasedSheets),
                exhaustedNow = after == 0L
            )
        }

        return Result.success(
            PaperLotAllocationResult(
                slices = slices,
                totalSheetsAllocated = slices.sumOf { it.sheetsTaken },
                totalAllocatedCostMinor = slices.sumOf { it.allocatedCostMinor }
            )
        )
    }

    private fun buildAutoTakeList(
        sortedLots: List<PaperLotSnapshot>,
        sheetsNeeded: Long
    ): List<Pair<PaperLotSnapshot, Long>> {
        val result = mutableListOf<Pair<PaperLotSnapshot, Long>>()
        var remaining = sheetsNeeded
        for (lot in sortedLots) {
            if (remaining <= 0L) break
            val take = minOf(lot.remainingSheets, remaining)
            if (take > 0L) {
                result.add(lot to take)
                remaining -= take
            }
        }
        return result
    }

    fun evaluateStockPurposeGuard(
        slices: List<PlannedLotSlice>,
        lotsById: Map<String, PaperLotSnapshot>
    ): StockPurposeAllocationNotice {
        var saleSheets = 0L
        var unclassifiedSheets = 0L
        var operationalSheets = 0L
        var mixedSheets = 0L
        slices.forEach { slice ->
            when (lotsById[slice.lotId]?.stockPurpose ?: PaperStockPurpose.LEGACY_UNCLASSIFIED) {
                PaperStockPurpose.SALE_STOCK -> saleSheets += slice.sheetsTaken
                PaperStockPurpose.BUSINESS_OPERATION -> operationalSheets += slice.sheetsTaken
                PaperStockPurpose.MIXED -> mixedSheets += slice.sheetsTaken
                PaperStockPurpose.LEGACY_UNCLASSIFIED -> unclassifiedSheets += slice.sheetsTaken
            }
        }
        val summary = buildList {
            if (operationalSheets > 0L) add("Ops=$operationalSheets sh")
            if (mixedSheets > 0L) add("Mixed=$mixedSheets sh")
            if (saleSheets > 0L) add("ForSale=$saleSheets sh")
            if (unclassifiedSheets > 0L) add("Unclassified=$unclassifiedSheets sh")
        }.joinToString(", ")
        return StockPurposeAllocationNotice(
            saleStockSheets = saleSheets,
            unclassifiedSheets = unclassifiedSheets,
            operationalSheets = operationalSheets,
            mixedSheets = mixedSheets,
            warnsSaleStockUsed = saleSheets > 0L,
            summary = summary
        )
    }

    fun buildProcurementJournal(
        lotId: String,
        lotNumber: String,
        totalCostMinor: Long,
        creditMode: Boolean = false
    ): BuiltJournalPayload? {
        if (totalCostMinor <= 0L) return null
        val creditCode = if (creditMode) "2010" else "1010"
        val creditName = if (creditMode) "Accounts Payable" else "Cash on Hand & Drawer"
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-PP-${lotNumber.takeLast(8)}",
            sourceType = "PAPER_PURCHASE",
            sourceId = lotId,
            description = "Paper lot procurement $lotNumber",
            rawLines = listOf(
                JournalLineInput("1300", "Inventory Asset", debitMinor = totalCostMinor),
                JournalLineInput(creditCode, creditName, creditMinor = totalCostMinor)
            )
        )
    }

    fun buildCustomerJobPaperCostJournal(
        consumptionId: String,
        jobNumber: String,
        paperCostMinor: Long
    ): BuiltJournalPayload? {
        if (paperCostMinor <= 0L) return null
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-PC-${jobNumber.takeLast(8)}",
            sourceType = "PAPER_CUSTOMER_CONSUMPTION",
            sourceId = consumptionId,
            description = "Customer print/photocopy paper cost ($jobNumber)",
            rawLines = listOf(
                JournalLineInput("5000", "Cost of Goods Sold", debitMinor = paperCostMinor),
                JournalLineInput("1300", "Inventory Asset", creditMinor = paperCostMinor)
            )
        )
    }

    fun buildOfficeUsageOrWastageJournal(
        consumptionId: String,
        referenceNumber: String,
        isOfficeUsage: Boolean,
        costMinor: Long
    ): BuiltJournalPayload? {
        if (costMinor <= 0L) return null
        val sourceType = if (isOfficeUsage) "PAPER_OFFICE_USAGE" else "PAPER_WASTAGE"
        val desc = if (isOfficeUsage) {
            "Internal office paper usage ($referenceNumber) - zero customer revenue"
        } else {
            "Paper wastage / damage ($referenceNumber)"
        }
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-PO-${referenceNumber.takeLast(8)}",
            sourceType = sourceType,
            sourceId = consumptionId,
            description = desc,
            rawLines = listOf(
                JournalLineInput("6000", "Operating Expenses", debitMinor = costMinor),
                JournalLineInput("1300", "Inventory Asset", creditMinor = costMinor)
            )
        )
    }

    fun buildReversalJournal(
        reversalId: String,
        originalJobNumber: String,
        originalType: PaperConsumptionType,
        costMinor: Long
    ): BuiltJournalPayload? {
        if (costMinor <= 0L) return null
        val creditCode = if (originalType.isRevenueBearing) "5000" else "6000"
        val creditName = if (originalType.isRevenueBearing) "Cost of Goods Sold" else "Operating Expenses"
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-PR-${originalJobNumber.takeLast(8)}",
            sourceType = "PAPER_REVERSAL",
            sourceId = reversalId,
            description = "Reversal of paper consumption ($originalJobNumber)",
            rawLines = listOf(
                JournalLineInput("1300", "Inventory Asset", debitMinor = costMinor),
                JournalLineInput(creditCode, creditName, creditMinor = costMinor)
            )
        )
    }

    private fun BigInteger.toExactLong(): Long {
        if (bitLength() > 63) {
            throw ArithmeticException("BigInteger out of long range")
        }
        return toLong()
    }
}

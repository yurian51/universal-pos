package space.altavox.domain.engines

import space.altavox.domain.finance.BalanceSheetSummary
import space.altavox.domain.finance.CreditControlEngine
import space.altavox.domain.finance.CreditPosition
import space.altavox.domain.finance.CreditStatus
import space.altavox.domain.finance.TrialBalanceRow
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class CashflowHorizonBucket(
    val key: String, // OVERDUE, 0_7D, 8_14D, 15_30D
    val inflowMinor: Long,
    val outflowMinor: Long
) {
    val netMinor: Long get() = inflowMinor - outflowMinor
}

data class DeadStockItem(
    val product: Product,
    val lockedCapitalMinor: Long,
    val retailValueMinor: Long
)

data class CollectionPriorityItem(
    val customer: Customer,
    val creditPosition: CreditPosition,
    val oldestOverdueDays: Long,
    val priorityScore: Long
)

data class TaxAndAuditSnapshot(
    val outputVatMinor: Long,
    val inputVatMinor: Long,
    val netVatPayableMinor: Long,
    val totalDebitsMinor: Long,
    val totalCreditsMinor: Long,
    val isTrialBalanced: Boolean,
    val balanceSheet: BalanceSheetSummary,
    val pendingClearingPaymentsCount: Int,
    val pendingClearingAmountMinor: Long,
    val overLimitCustomerCount: Int
)

data class TreasuryRunwaySnapshot(
    val cashOnHandMinor: Long,
    val bankBalanceMinor: Long,
    val pendingIncomingChequesMinor: Long,
    val liquidPoolMinor: Long,
    val totalReceivablesMinor: Long,
    val totalPayablesMinor: Long,
    val activeLoanLiabilityMinor: Long,
    val trailing30DayDailySalesMinor: Long,
    val trailing30DayDailyBurnMinor: Long,
    val runwayDays: Int, // 999+ indicates cashflow positive / surplus
    val horizonBuckets: List<CashflowHorizonBucket>,
    val projected30DaySeriesMinor: List<Long>, // 31 points: Day 0 .. Day 30
    val projectedEndBalanceMinor: Long,
    val deadStockItems: List<DeadStockItem>,
    val totalDeadStockCapitalMinor: Long,
    val collectionQueue: List<CollectionPriorityItem>,
    val taxAndAudit: TaxAndAuditSnapshot
)

/**
 * Real-data Treasury, 30-day Cashflow Runway, Dead-Stock Capital, Collections Priority & Tax/Audit Engine.
 */
object TreasuryAndRunwayEngine {

    fun compute(
        products: List<Product>,
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        expenses: List<Expense>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        bankAccounts: List<BankAccount>,
        cheques: List<ChequeEntry>,
        loans: List<LoanAccount>,
        payments: List<PaymentRecord>,
        openCashSession: CashSession?,
        trialBalance: List<TrialBalanceRow>,
        balanceSheet: BalanceSheetSummary,
        collectOverduePct: Int = 0,     // 0..100 what-if slider
        liquidateDeadStockPct: Int = 0,  // 0..50 what-if slider
        timezoneId: String = "Africa/Dar_es_Salaam",
        nowEpochMs: Long = System.currentTimeMillis()
    ): TreasuryRunwaySnapshot {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.systemDefault() }
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
        val thirtyDaysAgo = today.minusDays(29)

        val validSales = sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" }
        val bankTotal = bankAccounts.sumOf { it.balanceMinor }
        val drawerCash = openCashSession?.expectedClosingMinor
            ?: trialBalance.firstOrNull { it.accountCode == "1010" }?.netBalanceMinor?.coerceAtLeast(0L)
            ?: 0L
        val pendingChequesIn = cheques
            .filter { it.direction == "RECEIVED" && it.status == "PENDING" }
            .sumOf { it.amountMinor.coerceAtLeast(0L) }
        val liquidPool = (drawerCash + bankTotal).coerceAtLeast(0L)

        // Trailing 30-day sales velocity & expense burn + sold product IDs
        var sales30dMinor = 0L
        var outputVatMinor = 0L
        val soldProductIds30d = mutableSetOf<String>()

        for (sale in validSales) {
            val rawTax = sale.taxMinor.coerceAtLeast(0L)
            val effectiveTax = if (sale.refundedMinor > 0L && sale.totalMinor > 0L) {
                val retained = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
                if (retained == 0L) 0L else {
                    java.math.BigDecimal.valueOf(rawTax)
                        .multiply(java.math.BigDecimal.valueOf(retained))
                        .divide(java.math.BigDecimal.valueOf(sale.totalMinor), 0, java.math.RoundingMode.HALF_UP)
                        .toLong()
                        .coerceAtLeast(0L)
                }
            } else rawTax
            outputVatMinor += effectiveTax

            val saleDate = sale.createdAt?.seconds?.let {
                Instant.ofEpochSecond(it).atZone(zone).toLocalDate()
            }
            if (saleDate != null && !saleDate.isBefore(thirtyDaysAgo) && !saleDate.isAfter(today)) {
                val netSaleMinor = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
                sales30dMinor += netSaleMinor
                for (line in sale.items) {
                    val pid = line["productId"] as? String
                    if (!pid.isNullOrBlank()) soldProductIds30d.add(pid)
                }
            }
        }

        var expenses30dMinor = 0L
        var inputVatExpensesMinor = 0L
        for (exp in expenses) {
            inputVatExpensesMinor += exp.taxMinor.coerceAtLeast(0L)
            val expDate = exp.expenseDateIso.take(10).takeIf { it.length == 10 }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            } ?: exp.createdAt?.seconds?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() }
            if (expDate != null && !expDate.isBefore(thirtyDaysAgo) && !expDate.isAfter(today)) {
                expenses30dMinor += exp.amountMinor.coerceAtLeast(0L)
            }
        }

        val inputVatPurchasesMinor = purchases
            .filter { it.status != "CANCELLED" }
            .sumOf { it.taxMinor.coerceAtLeast(0L) }

        val dailySalesAvg = (sales30dMinor / 30L).coerceAtLeast(0L)
        val dailyBurnAvg = (expenses30dMinor / 30L).coerceAtLeast(0L)

        // Dead stock: active stocked products with >0 stock and zero units sold in last 30 days
        val deadStockItems = products
            .asSequence()
            .filter { it.isActive && !it.isService && it.stockQty > 0L && it.id !in soldProductIds30d }
            .map { p ->
                val costUnit = if (p.purchasePriceMinor > 0L) p.purchasePriceMinor else p.sellingPriceMinor
                DeadStockItem(
                    product = p,
                    lockedCapitalMinor = p.stockQty * costUnit.coerceAtLeast(0L),
                    retailValueMinor = p.stockQty * p.sellingPriceMinor.coerceAtLeast(0L)
                )
            }
            .filter { it.lockedCapitalMinor > 0L || it.retailValueMinor > 0L }
            .sortedByDescending { it.lockedCapitalMinor }
            .toList()
        val totalDeadStockCapital = deadStockItems.sumOf { it.lockedCapitalMinor }

        // Receivables & Payables + 4-bucket cashflow waterfall
        val customerReceivablesTotal = customers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val supplierPayablesTotal = suppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val activeLoanLiability = loans
            .filter { it.status == "ACTIVE" && it.direction == "TAKEN" }
            .sumOf { it.outstandingMinor.coerceAtLeast(0L) }

        val bucketIn = LongArray(4)  // 0: OVERDUE, 1: 0..7d, 2: 8..14d, 3: 15..30d
        val bucketOut = LongArray(4)

        fun bucketIndexForDueDate(dueIso: String): Int {
            val raw = dueIso.trim().take(10)
            if (raw.length < 10) return 1
            val due = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return 1
            val daysUntil = ChronoUnit.DAYS.between(today, due)
            return when {
                daysUntil < 0L -> 0
                daysUntil <= 7L -> 1
                daysUntil <= 14L -> 2
                daysUntil <= 30L -> 3
                else -> -1
            }
        }

        val dailyInflowSchedule = LongArray(31)
        val dailyOutflowSchedule = LongArray(31)

        // Unpaid sales receivables
        var allocatedSalesReceivable = 0L
        for (sale in validSales) {
            val netSaleMinor = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            val unpaid = (netSaleMinor - sale.paidMinor)
                .coerceAtLeast(minOf(sale.dueAmountMinor.coerceAtLeast(0L), netSaleMinor))
                .coerceAtLeast(0L)
            if (unpaid <= 0L) continue
            allocatedSalesReceivable += unpaid
            val idx = bucketIndexForDueDate(sale.dueDateIso)
            if (idx in 0..3) bucketIn[idx] += unpaid
            val dayOffset = when (idx) {
                0 -> 2 // expected soon if collected
                1 -> 5
                2 -> 11
                3 -> 22
                else -> -1
            }
            if (dayOffset in 1..30) {
                if (idx == 0) {
                    val recoveryFrac = collectOverduePct.coerceIn(0, 100) / 100.0
                    dailyInflowSchedule[dayOffset] += (unpaid * recoveryFrac).roundToLong()
                } else {
                    dailyInflowSchedule[dayOffset] += unpaid
                }
            }
        }
        // Any remaining customer balance without explicit invoice due date
        val unallocatedCustomerBal = (customerReceivablesTotal - allocatedSalesReceivable).coerceAtLeast(0L)
        if (unallocatedCustomerBal > 0L) {
            bucketIn[0] += unallocatedCustomerBal
            val recoveryFrac = collectOverduePct.coerceIn(0, 100) / 100.0
            dailyInflowSchedule[3] += (unallocatedCustomerBal * recoveryFrac).roundToLong()
        }

        // Pending received cheques
        for (chq in cheques) {
            if (chq.status != "PENDING") continue
            val amt = chq.amountMinor.coerceAtLeast(0L)
            if (amt <= 0L) continue
            val idx = bucketIndexForDueDate(chq.dueDateIso)
            if (chq.direction == "RECEIVED") {
                if (idx in 0..3) bucketIn[idx] += amt
                val day = when (idx) { 0 -> 2; 1 -> 4; 2 -> 10; 3 -> 21; else -> -1 }
                if (day in 1..30) dailyInflowSchedule[day] += amt
            } else {
                if (idx in 0..3) bucketOut[idx] += amt
                val day = when (idx) { 0 -> 1; 1 -> 4; 2 -> 10; 3 -> 21; else -> -1 }
                if (day in 1..30) dailyOutflowSchedule[day] += amt
            }
        }

        // Unpaid supplier POs
        var allocatedPayable = 0L
        for (po in purchases) {
            if (po.status !in setOf("RECEIVED", "PARTIAL", "ORDERED")) continue
            val bal = po.balanceMinor.coerceAtLeast((po.totalCostMinor - po.paidAmountMinor).coerceAtLeast(0L))
            if (bal <= 0L) continue
            allocatedPayable += bal
            val idx = bucketIndexForDueDate(po.dueDateIso)
            if (idx in 0..3) bucketOut[idx] += bal
            val day = when (idx) { 0 -> 2; 1 -> 6; 2 -> 12; 3 -> 24; else -> -1 }
            if (day in 1..30) dailyOutflowSchedule[day] += bal
        }
        val unallocatedSupplierBal = (supplierPayablesTotal - allocatedPayable).coerceAtLeast(0L)
        if (unallocatedSupplierBal > 0L) {
            bucketOut[1] += unallocatedSupplierBal
            dailyOutflowSchedule[7] += unallocatedSupplierBal
        }

        // Active monthly loan EMIs within 30d
        for (loan in loans) {
            if (loan.status == "ACTIVE" && loan.direction == "TAKEN" && loan.emiMinor > 0L) {
                val amt = minOf(loan.emiMinor, loan.outstandingMinor.coerceAtLeast(0L))
                if (amt > 0L) {
                    val idx = bucketIndexForDueDate(loan.dueDateIso)
                    if (idx in 0..3) bucketOut[idx] += amt else bucketOut[3] += amt
                    dailyOutflowSchedule[15] += amt
                }
            }
        }

        // What-if Dead Stock liquidation boost spread over days 7 & 14
        val stockLiquidationCash = (totalDeadStockCapital * (liquidateDeadStockPct.coerceIn(0, 50) / 100.0)).roundToLong()
        if (stockLiquidationCash > 0L) {
            dailyInflowSchedule[7] += stockLiquidationCash / 2L
            dailyInflowSchedule[14] += stockLiquidationCash - (stockLiquidationCash / 2L)
        }

        // Build 31-point daily liquidity projection (Day 0 .. Day 30)
        val series = ArrayList<Long>(31)
        var runningBalance = liquidPool
        series.add(runningBalance)
        var firstNegativeDay: Int? = null
        for (d in 1..30) {
            runningBalance = runningBalance + dailySalesAvg + dailyInflowSchedule[d] - dailyBurnAvg - dailyOutflowSchedule[d]
            series.add(runningBalance)
            if (firstNegativeDay == null && runningBalance < 0L) {
                firstNegativeDay = d
            }
        }
        val runwayDays = firstNegativeDay ?: 999

        val buckets = listOf(
            CashflowHorizonBucket("OVERDUE", bucketIn[0], bucketOut[0]),
            CashflowHorizonBucket("0_7D", bucketIn[1], bucketOut[1]),
            CashflowHorizonBucket("8_14D", bucketIn[2], bucketOut[2]),
            CashflowHorizonBucket("15_30D", bucketIn[3], bucketOut[3])
        )

        // Priority collections queue
        val overdueDaysByCustomer = mutableMapOf<String, Long>()
        for (sale in validSales) {
            if (sale.customerId.isBlank()) continue
            val netSaleMinor = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            val unpaid = (netSaleMinor - sale.paidMinor)
                .coerceAtLeast(minOf(sale.dueAmountMinor.coerceAtLeast(0L), netSaleMinor))
                .coerceAtLeast(0L)
            if (unpaid <= 0L) continue
            val overdue = CreditControlEngine.daysOverdue(sale.dueDateIso, today) ?: 0L
            if (overdue > (overdueDaysByCustomer[sale.customerId] ?: 0L)) {
                overdueDaysByCustomer[sale.customerId] = overdue
            }
        }

        val collectionQueue = customers
            .filter { it.outstandingBalanceMinor > 0L }
            .map { cust ->
                val pos = CreditControlEngine.creditPosition(cust.creditLimitMinor, cust.outstandingBalanceMinor)
                val overdueDays = overdueDaysByCustomer[cust.id] ?: 0L
                val statusWeight = when (pos.status) {
                    CreditStatus.OVER_LIMIT -> 3L
                    CreditStatus.NEAR_LIMIT -> 2L
                    else -> 1L
                }
                val score = (cust.outstandingBalanceMinor / 1_000L).coerceAtLeast(1L) * statusWeight + (overdueDays * 50L)
                CollectionPriorityItem(
                    customer = cust,
                    creditPosition = pos,
                    oldestOverdueDays = overdueDays,
                    priorityScore = score
                )
            }
            .sortedByDescending { it.priorityScore }

        val totalDebits = trialBalance.sumOf { it.debitTotalMinor }
        val totalCredits = trialBalance.sumOf { it.creditTotalMinor }
        val pendingClearing = payments.filter { it.status == "PENDING" || it.status == "UNRECONCILED" }

        val taxAudit = TaxAndAuditSnapshot(
            outputVatMinor = outputVatMinor,
            inputVatMinor = inputVatPurchasesMinor + inputVatExpensesMinor,
            netVatPayableMinor = outputVatMinor - (inputVatPurchasesMinor + inputVatExpensesMinor),
            totalDebitsMinor = totalDebits,
            totalCreditsMinor = totalCredits,
            isTrialBalanced = totalDebits == totalCredits,
            balanceSheet = balanceSheet,
            pendingClearingPaymentsCount = pendingClearing.size,
            pendingClearingAmountMinor = pendingClearing.sumOf { it.amountMinor.coerceAtLeast(0L) },
            overLimitCustomerCount = collectionQueue.count { it.creditPosition.status == CreditStatus.OVER_LIMIT }
        )

        return TreasuryRunwaySnapshot(
            cashOnHandMinor = drawerCash,
            bankBalanceMinor = bankTotal,
            pendingIncomingChequesMinor = pendingChequesIn,
            liquidPoolMinor = liquidPool,
            totalReceivablesMinor = customerReceivablesTotal,
            totalPayablesMinor = supplierPayablesTotal,
            activeLoanLiabilityMinor = activeLoanLiability,
            trailing30DayDailySalesMinor = dailySalesAvg,
            trailing30DayDailyBurnMinor = dailyBurnAvg,
            runwayDays = runwayDays,
            horizonBuckets = buckets,
            projected30DaySeriesMinor = series,
            projectedEndBalanceMinor = series.lastOrNull() ?: liquidPool,
            deadStockItems = deadStockItems,
            totalDeadStockCapitalMinor = totalDeadStockCapital,
            collectionQueue = collectionQueue,
            taxAndAudit = taxAudit
        )
    }
}

package space.altavox.ui

import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.PosNotification
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier

data class DailyChartPoint(
    val label: String,
    val salesMinor: Long,
    val profitMinor: Long,
    val txCount: Int = 0,
    val fullDateLabel: String = label
)

data class BranchMetric(val branchId: String, val branchName: String, val salesMinor: Long, val txCount: Int)

data class TopProductMetric(val name: String, val qtySold: Long, val revenueMinor: Long)

object DashboardTrendCalculator {
    private val VALID_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED", "REFUNDED")

    fun buildDailyTrend(
        sales: List<Sale>,
        days: Int,
        tz: TimeZone,
        nowMillis: Long = System.currentTimeMillis(),
        refunds: List<RefundRecord> = emptyList()
    ): List<DailyChartPoint> {
        val safeDays = days.coerceIn(1, 90)
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val shortFmt = SimpleDateFormat("dd/MM", Locale.US).apply { timeZone = tz }
        val fullFmt = SimpleDateFormat("EEE, dd MMM", Locale.US).apply { timeZone = tz }

        data class Bucket(val shortLabel: String, val fullLabel: String, var sales: Long = 0L, var profit: Long = 0L, var count: Int = 0)
        val buckets = linkedMapOf<String, Bucket>()
        for (offset in (safeDays - 1) downTo 0) {
            val cal = Calendar.getInstance(tz).apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val dt = cal.time
            buckets[keyFmt.format(dt)] = Bucket(
                shortLabel = shortFmt.format(dt),
                fullLabel = fullFmt.format(dt)
            )
        }

        for (sale in sales) {
            if (sale.status !in VALID_STATUSES) continue
            val saleDate = sale.createdAt?.toDate() ?: continue
            val bucket = buckets[keyFmt.format(saleDate)] ?: continue
            val netSale = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            val profitGain = PosCalculator.grossProfit(
                sale.totalMinor,
                sale.costOfGoodsMinor,
                sale.refundedMinor,
                PosCalculator.cogsReturnedMinor(refunds, setOf(sale.id))
            )
            bucket.sales += netSale
            bucket.profit += profitGain
            bucket.count += 1
        }

        return buckets.values.map { b ->
            DailyChartPoint(
                label = b.shortLabel,
                salesMinor = b.sales,
                profitMinor = b.profit,
                txCount = b.count,
                fullDateLabel = b.fullLabel
            )
        }
    }
}

data class DashboardMetrics(
    val todaySalesMinor: Long = 0L,
    val monthSalesMinor: Long = 0L,
    val prevMonthSalesMinor: Long = 0L,
    val momGrowthPercent: Double = 0.0,
    val grossProfitMinor: Long = 0L,
    val netProfitMinor: Long = 0L,
    val totalExpensesMinor: Long = 0L,
    val monthExpensesTotalMinor: Long = 0L,
    val monthExpensesByCategory: List<Pair<String, Long>> = emptyList(),
    val receivablesMinor: Long = 0L,
    val payablesMinor: Long = 0L,
    val transactionCount: Int = 0,
    val todayTransactionCount: Int = 0,
    val inventoryValuationMinor: Long = 0L,
    val lowStockProducts: List<Product> = emptyList(),
    val outOfStockProducts: List<Product> = emptyList(),
    val topProducts: List<TopProductMetric> = emptyList(),
    val branchPerformance: List<BranchMetric> = emptyList(),
    val sevenDayTrend: List<DailyChartPoint> = emptyList(),
    val thirtyDayTrend: List<DailyChartPoint> = emptyList(),
    val yesterdaySalesMinor: Long = 0L,
    val yesterdayTransactionCount: Int = 0,
    val todayAverageBasketMinor: Long = 0L,
    val hourlySalesToday: List<Long> = List(24) { 0L },
    val peakHourToday: Int = -1,
    val paymentMixThisMonth: List<Pair<String, Int>> = emptyList(),
    val topCustomersThisMonth: List<Pair<String, Long>> = emptyList(),
    val overdueCreditSalesCount: Int = 0,
    val thisWeekSalesMinor: Long = 0L,
    val prevWeekSalesMinor: Long = 0L,
    val thisWeekTransactionCount: Int = 0,
    val prevWeekTransactionCount: Int = 0,
    val slowMovingProducts: List<Product> = emptyList(),
    val slowMovingValueMinor: Long = 0L,
    val slowMovingCount: Int = 0
)

/**
 * Pure dashboard and operational notification calculators extracted from [PosViewModel]
 * so heavy aggregation logic stays isolated and directly unit-testable.
 */
object PosDashboardMetricsCalculator {

    fun computeDashboardMetrics(
        business: Business?,
        branches: List<Branch>,
        products: List<Product>,
        sales: List<Sale>,
        refunds: List<RefundRecord> = emptyList(),
        expenses: List<Expense>,
        customers: List<Customer> = emptyList(),
        suppliers: List<Supplier> = emptyList(),
        purchases: List<PurchaseOrder> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): DashboardMetrics {
        val tz = business?.timezone
            ?.takeIf { it.isNotBlank() }
            ?.let { configuredZone -> runCatching { TimeZone.getTimeZone(ZoneId.of(configuredZone)) }.getOrNull() }
            ?: TimeZone.getDefault()
        val nowCal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val todayYear = nowCal.get(Calendar.YEAR)
        val todayDay = nowCal.get(Calendar.DAY_OF_YEAR)
        val todayMonth = nowCal.get(Calendar.MONTH)

        val prevCal = (nowCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)
        val currentMonthIsoPrefix = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = tz }.format(nowCal.time)

        val validSales = sales.filter { it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED" || it.status == "REFUNDED" }

        var todaySales = 0L
        var todayTxCount = 0
        var monthSales = 0L
        var prevMonthSales = 0L
        var totalRevenue = 0L
        var totalRefunded = 0L
        var totalCogs = 0L

        val productAgg = mutableMapOf<String, Pair<Long, Long>>()
        val branchAgg = mutableMapOf<String, Pair<Long, Int>>()

        val yesterdayCal = (nowCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
        val yesterdayYear = yesterdayCal.get(Calendar.YEAR)
        val yesterdayDay = yesterdayCal.get(Calendar.DAY_OF_YEAR)
        val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }.format(nowCal.time)
        var yesterdaySales = 0L
        var yesterdayTxCount = 0
        val hourlyToday = LongArray(24)
        val paymentMixAgg = mutableMapOf<String, Int>()
        val customerAgg = mutableMapOf<String, Long>()
        var overdueCreditCount = 0
        var thisWeekSales = 0L
        var prevWeekSales = 0L
        var thisWeekTxCount = 0
        var prevWeekTxCount = 0
        val recentlySoldProductIds = mutableSetOf<String>()
        val recentlySoldProductNames = mutableSetOf<String>()
        val dayMillis = 24L * 60L * 60L * 1000L
        val startOfTodayMillis = (nowCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        for (sale in validSales) {
            val netSale = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            totalRevenue += sale.totalMinor
            totalRefunded += sale.refundedMinor
            totalCogs += sale.costOfGoodsMinor

            if (sale.dueAmountMinor > 0L && sale.dueDateIso.length >= 10 && sale.dueDateIso.take(10) < todayIso) {
                overdueCreditCount += 1
            }

            // Missing timestamps must not be silently treated as sales from today.
            // Keep the sale in lifetime totals, but only dated sales belong in period metrics.
            sale.createdAt?.toDate()?.let { saleDate ->
                val saleCal = Calendar.getInstance(tz).apply { time = saleDate }
                val saleMillis = saleDate.time
                val daysAgo = if (saleMillis >= startOfTodayMillis) 0L
                else Math.floorDiv(startOfTodayMillis - saleMillis + dayMillis - 1L, dayMillis)
                if (daysAgo in 0L..6L) {
                    thisWeekSales += netSale
                    thisWeekTxCount += 1
                } else if (daysAgo in 7L..13L) {
                    prevWeekSales += netSale
                    prevWeekTxCount += 1
                }
                if (daysAgo in 0L..29L) {
                    for (item in sale.items) {
                        (item["productId"] as? String)?.takeIf { it.isNotBlank() }?.let { recentlySoldProductIds.add(it) }
                        (item["name"] as? String)?.takeIf { it.isNotBlank() }?.let { recentlySoldProductNames.add(it) }
                    }
                }
                if (saleCal.get(Calendar.YEAR) == todayYear && saleCal.get(Calendar.DAY_OF_YEAR) == todayDay) {
                    todaySales += netSale
                    todayTxCount += 1
                    hourlyToday[saleCal.get(Calendar.HOUR_OF_DAY)] += netSale
                }
                if (saleCal.get(Calendar.YEAR) == yesterdayYear && saleCal.get(Calendar.DAY_OF_YEAR) == yesterdayDay) {
                    yesterdaySales += netSale
                    yesterdayTxCount += 1
                }
                if (saleCal.get(Calendar.YEAR) == todayYear && saleCal.get(Calendar.MONTH) == todayMonth) {
                    monthSales += netSale
                    sale.paymentSummary.split("+")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .forEach { method -> paymentMixAgg[method] = (paymentMixAgg[method] ?: 0) + 1 }
                    val customerLabel = sale.customerName.trim()
                    if (customerLabel.isNotBlank() && !customerLabel.equals("Walk-in Customer", ignoreCase = true)) {
                        customerAgg[customerLabel] = (customerAgg[customerLabel] ?: 0L) + netSale
                    }
                }
                if (saleCal.get(Calendar.YEAR) == prevYear && saleCal.get(Calendar.MONTH) == prevMonth) {
                    prevMonthSales += netSale
                }
            }

            val curBr = branchAgg[sale.branchId] ?: (0L to 0)
            branchAgg[sale.branchId] = (curBr.first + netSale) to (curBr.second + 1)

            for (item in sale.items) {
                val pName = item["name"] as? String ?: continue
                val qty = (item["qty"] as? Number)?.toLong() ?: 0L
                val line = (item["netLineMinor"] as? Number)?.toLong() ?: 0L
                val cur = productAgg[pName] ?: (0L to 0L)
                productAgg[pName] = (cur.first + qty) to (cur.second + line)
            }
        }

        val momGrowth = when {
            prevMonthSales > 0L -> ((monthSales - prevMonthSales).toDouble() / prevMonthSales.toDouble()) * 100.0
            monthSales > 0L -> 100.0
            else -> 0.0
        }

        val totalExpenses = expenses.sumOf { it.amountMinor }
        val monthExpenses = expenses.filter { exp ->
            val createdDate = exp.createdAt?.toDate()
            if (createdDate != null) {
                val expCal = Calendar.getInstance(tz).apply { time = createdDate }
                expCal.get(Calendar.YEAR) == todayYear && expCal.get(Calendar.MONTH) == todayMonth
            } else {
                exp.expenseDateIso.startsWith(currentMonthIsoPrefix)
            }
        }
        val monthExpensesTotal = monthExpenses.sumOf { it.amountMinor }
        val monthExpByCategory = monthExpenses
            .groupBy { it.category.ifBlank { "Operations" } }
            .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        val cogsReturned = PosCalculator.cogsReturnedMinor(refunds, validSales.mapTo(mutableSetOf()) { it.id })
        val grossProfit = PosCalculator.grossProfit(totalRevenue, totalCogs, totalRefunded, cogsReturned)
        val netProfit = PosCalculator.netProfit(grossProfit, totalExpenses)

        val receivablesMinor = customers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val payablesMinor = suppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) } +
            purchases.filter { it.supplierId.isBlank() }.sumOf { it.balanceMinor.coerceAtLeast(0L) }

        val activeProducts = products.filter { it.isActive && !it.isService }
        val inventoryValuation = activeProducts.sumOf { it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor }
        val lowStock = activeProducts.filter { it.stockQty in 1..it.minStockLevel }
        val outOfStock = activeProducts.filter { it.stockQty <= 0L }

        // Products stocked for 30+ days with no sale in the last 30 days. Skipped entirely when there is
        // no recent sales history, otherwise every product of a brand-new business would look "slow".
        val hasRecentSalesHistory = recentlySoldProductIds.isNotEmpty() || recentlySoldProductNames.isNotEmpty()
        val thirtyDaysAgoMillis = nowCal.timeInMillis - 30L * dayMillis
        val slowMoving = if (!hasRecentSalesHistory) emptyList() else activeProducts.filter { product ->
            val stockedLongEnough = product.createdAt?.toDate()?.time?.let { it <= thirtyDaysAgoMillis } ?: true
            product.stockQty > 0L &&
                stockedLongEnough &&
                product.id !in recentlySoldProductIds &&
                product.name !in recentlySoldProductNames
        }
        val slowMovingSorted = slowMoving.sortedByDescending { it.stockQty * it.purchasePriceMinor }

        val topProducts = productAgg.entries
            .sortedByDescending { it.value.second }
            .take(5)
            .map { TopProductMetric(it.key, it.value.first, it.value.second) }

        val branchPerf = branches.map { br ->
            val agg = branchAgg[br.id] ?: (0L to 0)
            BranchMetric(br.id, br.name, agg.first, agg.second)
        }

        val thirtyDayTrend = DashboardTrendCalculator.buildDailyTrend(
            sales = validSales,
            days = 30,
            tz = tz,
            nowMillis = nowCal.timeInMillis,
            refunds = refunds
        )
        val trend = thirtyDayTrend.takeLast(7)

        return DashboardMetrics(
            todaySalesMinor = todaySales,
            monthSalesMinor = monthSales,
            prevMonthSalesMinor = prevMonthSales,
            momGrowthPercent = momGrowth,
            grossProfitMinor = grossProfit,
            netProfitMinor = netProfit,
            totalExpensesMinor = totalExpenses,
            monthExpensesTotalMinor = monthExpensesTotal,
            monthExpensesByCategory = monthExpByCategory,
            receivablesMinor = receivablesMinor,
            payablesMinor = payablesMinor,
            transactionCount = validSales.size,
            todayTransactionCount = todayTxCount,
            inventoryValuationMinor = inventoryValuation,
            lowStockProducts = lowStock,
            outOfStockProducts = outOfStock,
            topProducts = topProducts,
            branchPerformance = branchPerf,
            sevenDayTrend = trend,
            thirtyDayTrend = thirtyDayTrend,
            yesterdaySalesMinor = yesterdaySales,
            yesterdayTransactionCount = yesterdayTxCount,
            todayAverageBasketMinor = if (todayTxCount > 0) todaySales / todayTxCount else 0L,
            hourlySalesToday = hourlyToday.toList(),
            peakHourToday = hourlyToday.withIndex().maxByOrNull { it.value }?.takeIf { it.value > 0L }?.index ?: -1,
            paymentMixThisMonth = paymentMixAgg.entries.sortedByDescending { it.value }.map { it.key to it.value },
            topCustomersThisMonth = customerAgg.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
            overdueCreditSalesCount = overdueCreditCount,
            thisWeekSalesMinor = thisWeekSales,
            prevWeekSalesMinor = prevWeekSales,
            thisWeekTransactionCount = thisWeekTxCount,
            prevWeekTransactionCount = prevWeekTxCount,
            slowMovingProducts = slowMovingSorted.take(5),
            slowMovingValueMinor = slowMovingSorted.sumOf { it.stockQty * it.purchasePriceMinor },
            slowMovingCount = slowMovingSorted.size
        )
    }

    fun computeNotifications(
        products: List<Product>,
        offlineQueue: List<OfflineSaleQueueEntity>,
        payments: List<PaymentRecord>,
        cashSessions: List<CashSession>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PosNotification> {
        val list = mutableListOf<PosNotification>()
        val stockTrackedProducts = products.filter { it.isActive && !it.isService }
        val outCount = stockTrackedProducts.count { it.stockQty <= 0L }
        if (outCount > 0) {
            list.add(
                PosNotification(
                    id = "notif_out_stock",
                    severity = NotificationSeverity.CRITICAL,
                    category = "Inventory",
                    title = "$outCount Out-of-Stock SKU(s)",
                    message = "Replenish stock or raise a Purchase Order in CRM & Supply."
                )
            )
        }
        val lowCount = stockTrackedProducts.count { it.stockQty in 1..it.minStockLevel }
        if (lowCount > 0) {
            list.add(
                PosNotification(
                    id = "notif_low_stock",
                    severity = NotificationSeverity.WARNING,
                    category = "Inventory",
                    title = "$lowCount Low-Stock Alert(s)",
                    message = "Items at or below configured minimum reorder levels."
                )
            )
        }
        val cutoffIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(
            Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, 90)
            }.time
        )
        val quarantined = stockTrackedProducts.count { it.isQuarantined }
        val expiring = stockTrackedProducts.count { it.expiryDateIso.isNotBlank() && it.expiryDateIso <= cutoffIso }
        if (quarantined > 0 || expiring > 0) {
            list.add(
                PosNotification(
                    id = "notif_expiry",
                    severity = NotificationSeverity.WARNING,
                    category = "FEFO / Expiry",
                    title = "$quarantined Quarantined • $expiring Expiring Batch(es)",
                    message = "Review batch expiry dates and quarantine status in Inventory."
                )
            )
        }
        val pendingSync = offlineQueue.count { it.syncStatus != "SYNCHRONIZED" }
        if (pendingSync > 0) {
            list.add(
                PosNotification(
                    id = "notif_offline_sync",
                    severity = NotificationSeverity.INFO,
                    category = "Offline Sync",
                    title = "$pendingSync Queued Offline Sale(s)",
                    message = "Go online and tap Sync Now to commit pending transactions."
                )
            )
        }
        val unverifiedPay = payments.count { it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED" }
        if (unverifiedPay > 0) {
            list.add(
                PosNotification(
                    id = "notif_pay_recon",
                    severity = NotificationSeverity.WARNING,
                    category = "Payments",
                    title = "$unverifiedPay Payment(s) Need Reconciliation",
                    message = "Mobile Money / unverified callbacks awaiting manual confirmation in Finance."
                )
            )
        }
        val varianceSessions = cashSessions.count { it.status == "CLOSED" && it.varianceMinor != 0L }
        if (varianceSessions > 0) {
            list.add(
                PosNotification(
                    id = "notif_cash_variance",
                    severity = NotificationSeverity.INFO,
                    category = "Cash Drawer",
                    title = "$varianceSessions Shift(s) Closed with Variance",
                    message = "Inspect cash drawer reconciliation history in Finance."
                )
            )
        }
        return list
    }
}

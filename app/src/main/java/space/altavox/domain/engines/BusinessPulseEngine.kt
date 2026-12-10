package space.altavox.domain.engines

import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

data class PulseHeatmapCell(
    val dayIndex: Int,      // 0 = Mon .. 6 = Sun
    val slotIndex: Int,     // 0 = Morning, 1 = Midday, 2 = Afternoon, 3 = Evening
    val revenueMinor: Long,
    val txCount: Int,
    val intensity: Float    // 0f..1f normalized against peak cell
)

data class ProductMarginHealth(
    val product: Product,
    val marginMinor: Long,
    val marginPct: Double
)

data class BusinessPulseSnapshot(
    val todaySalesMinor: Long,
    val monthSalesMinor: Long,
    val dailyGoalMinor: Long,
    val monthlyGoalMinor: Long,
    val dailyProgress: Float,
    val monthlyProgress: Float,
    val remainingDailyMinor: Long,
    val remainingMonthlyMinor: Long,
    val suggestedDailyGoalMinor: Long,
    val suggestedMonthlyGoalMinor: Long,
    val monthGrossProfitMinor: Long,
    val monthExpensesMinor: Long,
    val breakEvenRatio: Float,
    val isBreakEvenReached: Boolean,
    val heatmapCells: List<PulseHeatmapCell>,
    val peakCell: PulseHeatmapCell?,
    val topMarginProducts: List<ProductMarginHealth>,
    val lowMarginProducts: List<ProductMarginHealth>
)

/**
 * Pure analytics engine powering the Business Pulse Studio:
 * Goal pacing, 7x4 weekly rhythm heatmap, break-even progress, and SKU unit margin health.
 */
object BusinessPulseEngine {

    fun compute(
        sales: List<Sale>,
        expenses: List<Expense>,
        products: List<Product>,
        todaySalesMinor: Long,
        monthSalesMinor: Long,
        dailyGoalOverrideMinor: Long,
        monthlyGoalOverrideMinor: Long,
        timezoneId: String = "Africa/Dar_es_Salaam",
        nowEpochMs: Long = System.currentTimeMillis()
    ): BusinessPulseSnapshot {
        val zone = runCatching { ZoneId.of(timezoneId) }.getOrElse { ZoneId.systemDefault() }
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
        val monthStart = today.withDayOfMonth(1)

        val validSales = sales.filter { it.status != "VOIDED" }

        // Smart default targets derived from recent velocity if the user hasn't set custom targets yet
        val recentDailyAvg = if (monthSalesMinor > 0L) {
            (monthSalesMinor / today.dayOfMonth.coerceAtLeast(1)).coerceAtLeast(todaySalesMinor)
        } else {
            todaySalesMinor
        }
        val suggestedDaily = roundUpTarget(
            (recentDailyAvg * 1.15).roundToLongSafe().coerceAtLeast(100_000L)
        )
        val daysInMonth = today.lengthOfMonth()
        val suggestedMonthly = roundUpTarget(
            maxOf(monthSalesMinor, suggestedDaily * daysInMonth)
        )

        val effectiveDailyGoal = if (dailyGoalOverrideMinor > 0L) dailyGoalOverrideMinor else suggestedDaily
        val effectiveMonthlyGoal = if (monthlyGoalOverrideMinor > 0L) monthlyGoalOverrideMinor else suggestedMonthly

        val dailyProg = if (effectiveDailyGoal > 0L) {
            (todaySalesMinor.toFloat() / effectiveDailyGoal.toFloat()).coerceIn(0f, 1.5f)
        } else 0f
        val monthlyProg = if (effectiveMonthlyGoal > 0L) {
            (monthSalesMinor.toFloat() / effectiveMonthlyGoal.toFloat()).coerceIn(0f, 1.5f)
        } else 0f

        // Month-to-date gross profit & expenses for break-even velocity
        var monthGrossProfit = 0L
        val cellRevenue = Array(7) { LongArray(4) }
        val cellCount = Array(7) { IntArray(4) }

        for (sale in validSales) {
            val seconds = sale.createdAt?.seconds ?: continue
            val zdt = Instant.ofEpochSecond(seconds).atZone(zone)
            val saleDate = zdt.toLocalDate()
            if (!saleDate.isBefore(monthStart) && !saleDate.isAfter(today)) {
                monthGrossProfit += (sale.totalMinor - sale.costOfGoodsMinor).coerceAtLeast(0L)
            }
            val dayIdx = (zdt.dayOfWeek.value - 1).coerceIn(0, 6)
            val slotIdx = when (zdt.hour) {
                in 6..10 -> 0
                in 11..14 -> 1
                in 15..18 -> 2
                else -> 3
            }
            cellRevenue[dayIdx][slotIdx] += sale.totalMinor.coerceAtLeast(0L)
            cellCount[dayIdx][slotIdx] += 1
        }

        val monthExpenses = expenses.sumOf { exp ->
            val expDate = exp.expenseDateIso.takeIf { it.isNotBlank() }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            } ?: exp.createdAt?.seconds?.let { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() }
            if (expDate != null && !expDate.isBefore(monthStart) && !expDate.isAfter(today)) {
                exp.amountMinor.coerceAtLeast(0L)
            } else 0L
        }

        val breakEvenRatio = when {
            monthExpenses <= 0L && monthGrossProfit > 0L -> 1f
            monthExpenses <= 0L -> 0f
            else -> (monthGrossProfit.toFloat() / monthExpenses.toFloat()).coerceIn(0f, 1.5f)
        }

        var maxRev = 0L
        for (d in 0 until 7) {
            for (s in 0 until 4) {
                if (cellRevenue[d][s] > maxRev) maxRev = cellRevenue[d][s]
            }
        }

        val cells = buildList {
            for (d in 0 until 7) {
                for (s in 0 until 4) {
                    val rev = cellRevenue[d][s]
                    val cnt = cellCount[d][s]
                    val intensity = if (maxRev > 0L) (rev.toFloat() / maxRev.toFloat()).coerceIn(0f, 1f) else 0f
                    add(
                        PulseHeatmapCell(
                            dayIndex = d,
                            slotIndex = s,
                            revenueMinor = rev,
                            txCount = cnt,
                            intensity = intensity
                        )
                    )
                }
            }
        }
        val peakCell = cells.filter { it.revenueMinor > 0L || it.txCount > 0 }.maxByOrNull { it.revenueMinor }

        val marginHealth = products
            .filter { it.isActive && !it.isService && it.sellingPriceMinor > 0L && it.purchasePriceMinor > 0L }
            .map { p ->
                val margin = p.sellingPriceMinor - p.purchasePriceMinor
                val pct = (margin.toDouble() / p.sellingPriceMinor.toDouble()) * 100.0
                ProductMarginHealth(product = p, marginMinor = margin, marginPct = pct)
            }

        val topMargin = marginHealth
            .filter { it.marginMinor > 0L }
            .sortedByDescending { it.marginPct }
            .take(4)

        val lowMargin = marginHealth
            .filter { it.marginPct < 15.0 }
            .sortedBy { it.marginPct }
            .take(4)

        return BusinessPulseSnapshot(
            todaySalesMinor = todaySalesMinor,
            monthSalesMinor = monthSalesMinor,
            dailyGoalMinor = effectiveDailyGoal,
            monthlyGoalMinor = effectiveMonthlyGoal,
            dailyProgress = dailyProg,
            monthlyProgress = monthlyProg,
            remainingDailyMinor = (effectiveDailyGoal - todaySalesMinor).coerceAtLeast(0L),
            remainingMonthlyMinor = (effectiveMonthlyGoal - monthSalesMinor).coerceAtLeast(0L),
            suggestedDailyGoalMinor = suggestedDaily,
            suggestedMonthlyGoalMinor = suggestedMonthly,
            monthGrossProfitMinor = monthGrossProfit,
            monthExpensesMinor = monthExpenses,
            breakEvenRatio = breakEvenRatio,
            isBreakEvenReached = monthGrossProfit >= monthExpenses && (monthGrossProfit > 0L || monthExpenses == 0L),
            heatmapCells = cells,
            peakCell = peakCell,
            topMarginProducts = topMargin,
            lowMarginProducts = lowMargin
        )
    }

    private fun Double.roundToLongSafe(): Long =
        if (isNaN() || isInfinite()) 0L else roundToInt().toLong()

    private fun roundUpTarget(raw: Long): Long {
        if (raw <= 10_000L) return raw
        val step = when {
            raw >= 10_000_000L -> 500_000L
            raw >= 1_000_000L -> 100_000L
            else -> 10_000L
        }
        return ((raw + step - 1L) / step) * step
    }
}

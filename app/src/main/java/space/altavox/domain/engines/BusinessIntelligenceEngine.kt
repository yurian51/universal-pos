package space.altavox.domain.engines

import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.BiInsight
import space.altavox.domain.model.BiQueryMessage
import space.altavox.domain.model.BiSnapshot
import space.altavox.domain.model.Branch
import space.altavox.domain.model.BranchMetricSummary
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DataConfidence
import space.altavox.domain.model.Expense
import space.altavox.domain.model.ExpenseAnomalyAlert
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.Product
import space.altavox.domain.model.ProductProfitMetric
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.UnusualTransactionAlert
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Engine 01: Business Intelligence Engine.
 * Computes strictly deterministic, ledger-grounded metrics and answers NL questions
 * directly from persisted tenant collections without fabricating data.
 */
object BusinessIntelligenceEngine {

    private fun retainedRatio(sale: Sale): BigDecimal {
        if (sale.refundedMinor <= 0L || sale.totalMinor <= 0L) return BigDecimal.ONE
        val retained = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
        if (retained == 0L) return BigDecimal.ZERO
        return BigDecimal.valueOf(retained).divide(BigDecimal.valueOf(sale.totalMinor), 8, RoundingMode.HALF_UP)
    }

    private fun scaleMinor(amountMinor: Long, ratio: BigDecimal): Long {
        if (ratio.compareTo(BigDecimal.ONE) == 0) return amountMinor
        if (ratio.signum() <= 0 || amountMinor == 0L) return 0L
        return BigDecimal.valueOf(amountMinor)
            .multiply(ratio)
            .setScale(0, RoundingMode.HALF_UP)
            .toLong()
    }

    private fun effectiveSaleCogs(sale: Sale, refundsBySaleId: Map<String, List<RefundRecord>>): Long {
        val rawCogs = sale.costOfGoodsMinor.coerceAtLeast(0L)
        if (rawCogs == 0L || sale.refundedMinor <= 0L) return rawCogs
        val matchingRefunds = refundsBySaleId[sale.id].orEmpty()
        val hasLineReturnInfo = matchingRefunds.any { it.returnedItems.isNotEmpty() }
        return if (hasLineReturnInfo) {
            val returnedCogs = PosCalculator.cogsReturnedMinor(matchingRefunds)
            (rawCogs - returnedCogs).coerceAtLeast(0L)
        } else {
            scaleMinor(rawCogs, retainedRatio(sale))
        }
    }

    fun computeSnapshot(
        products: List<Product>,
        sales: List<Sale>,
        expenses: List<Expense>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        branches: List<Branch>,
        currency: String,
        nowMs: Long = System.currentTimeMillis(),
        refunds: List<RefundRecord> = emptyList()
    ): BiSnapshot {
        val completedSales = sales.filter {
            it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED"
        }
        val refundsBySaleId = refunds.groupBy { it.saleId }
        val totalRevenue = completedSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        val totalCogs = completedSales.sumOf { effectiveSaleCogs(it, refundsBySaleId) }
        val grossProfit = totalRevenue - totalCogs
        val totalExpenses = expenses.sumOf { it.amountMinor }
        val netProfit = PosCalculator.netProfit(grossProfit, totalExpenses)

        val grossMarginPct = if (totalRevenue > 0L) (grossProfit * 100.0) / totalRevenue else 0.0
        val netMarginPct = if (totalRevenue > 0L) (netProfit * 100.0) / totalRevenue else 0.0
        val aov = if (completedSales.isNotEmpty()) totalRevenue / completedSales.size else 0L

        // Repeat buyer ratio from identified customer sales
        val customerSalesCounts = completedSales
            .mapNotNull { it.customerId.takeIf(String::isNotBlank) }
            .groupingBy { it }
            .eachCount()
        val repeatRatio = if (customerSalesCounts.isNotEmpty()) {
            (customerSalesCounts.values.count { it >= 2 } * 100.0) / customerSalesCounts.size
        } else 0.0

        val stockProducts = products.filter { !it.isService }
        val invCost = stockProducts.sumOf { (it.stockQty.coerceAtLeast(0L) * it.purchasePriceMinor) }
        val invRetail = stockProducts.sumOf { (it.stockQty.coerceAtLeast(0L) * it.sellingPriceMinor) }
        val arMinor = customers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val apMinor = suppliers.sumOf { it.outstandingBalanceMinor.coerceAtLeast(0L) }
        val workingCapital = invCost + arMinor - apMinor

        // Per-product unit & profitability aggregation (with partial-refund scaling)
        val unitsSoldByProduct = mutableMapOf<String, Long>()
        val revByProduct = mutableMapOf<String, Long>()
        val cogsByProduct = mutableMapOf<String, Long>()
        val lastSoldMsByProduct = mutableMapOf<String, Long>()

        for (sale in completedSales) {
            val ratio = retainedRatio(sale)
            if (ratio.signum() <= 0) continue
            val saleMs = sale.createdAt?.toDate()?.time ?: nowMs
            for (line in sale.items) {
                val pid = line["productId"]?.toString().orEmpty()
                if (pid.isBlank()) continue
                val rawQty = (line["qty"] as? Number)?.toLong() ?: 0L
                val rawNet = (line["netTotalMinor"] as? Number)?.toLong()
                    ?: (line["netLineMinor"] as? Number)?.toLong()
                    ?: (((line["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * rawQty)
                val unitCost = (line["unitCostMinor"] as? Number)?.toLong() ?: 0L
                val effectiveNet = scaleMinor(rawNet, ratio)
                val effectiveCost = scaleMinor(unitCost * rawQty, ratio)
                val effectiveQty = if (ratio.compareTo(BigDecimal.ONE) == 0) rawQty else {
                    BigDecimal.valueOf(rawQty).multiply(ratio).setScale(0, RoundingMode.HALF_UP).toLong().coerceAtLeast(0L)
                }
                unitsSoldByProduct[pid] = (unitsSoldByProduct[pid] ?: 0L) + effectiveQty
                revByProduct[pid] = (revByProduct[pid] ?: 0L) + effectiveNet
                cogsByProduct[pid] = (cogsByProduct[pid] ?: 0L) + effectiveCost
                val prevMs = lastSoldMsByProduct[pid] ?: 0L
                if (saleMs > prevMs) lastSoldMsByProduct[pid] = saleMs
            }
        }

        val productMetrics = products.map { p ->
            val sold = unitsSoldByProduct[p.id] ?: 0L
            val rev = revByProduct[p.id] ?: 0L
            val cogs = cogsByProduct[p.id] ?: (sold * p.purchasePriceMinor)
            val gp = rev - cogs
            val margin = if (rev > 0L) (gp * 100.0) / rev else {
                if (p.sellingPriceMinor > 0L) {
                    ((p.sellingPriceMinor - p.purchasePriceMinor) * 100.0) / p.sellingPriceMinor
                } else 0.0
            }
            val lastMs = lastSoldMsByProduct[p.id] ?: p.updatedAt?.toDate()?.time ?: nowMs
            val days = ((nowMs - lastMs).coerceAtLeast(0L) / 86_400_000L).toInt()
            ProductProfitMetric(
                productId = p.id,
                name = p.name,
                sku = p.sku,
                category = p.category,
                unitsSold = sold,
                revenueMinor = rev,
                cogsMinor = cogs,
                grossProfitMinor = gp,
                marginPct = margin,
                currentStock = p.stockQty,
                daysSinceMovement = days
            )
        }

        val serviceIds = products.asSequence().filter { it.isService }.map { it.id }.toSet()
        val topProducts = productMetrics
            .sortedByDescending { it.grossProfitMinor }
            .take(8)
        val slowMovers = productMetrics
            .filter { it.productId !in serviceIds && it.currentStock > 0L && (it.unitsSold == 0L || it.daysSinceMovement >= 21) }
            .sortedByDescending { it.currentStock }
            .take(8)
        val fastMovers = productMetrics
            .filter { it.unitsSold >= 3L }
            .sortedByDescending { it.unitsSold }
            .take(8)

        val branchMap = branches.associateBy { it.id }
        val branchComparison = (branches.map { it.id } + completedSales.map { it.branchId }).distinct()
            .filter { it.isNotBlank() }
            .map { bid ->
                val branchSales = completedSales.filter { it.branchId == bid }
                val bRev = branchSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
                val bCogs = branchSales.sumOf { effectiveSaleCogs(it, refundsBySaleId) }
                val bStockVal = stockProducts.filter { it.branchId == bid }.sumOf { it.stockQty * it.purchasePriceMinor }
                BranchMetricSummary(
                    branchId = bid,
                    branchName = branchMap[bid]?.name ?: "Branch ${bid.take(6)}",
                    salesCount = branchSales.size,
                    revenueMinor = bRev,
                    grossProfitMinor = bRev - bCogs,
                    stockValuationMinor = bStockVal
                )
            }.sortedByDescending { it.revenueMinor }

        // Time-windowed trend deltas (7d vs prior 7d, 30d vs prior 30d)
        val dayMs = 86_400_000L
        var revLast7d = 0L
        var revPrev7d = 0L
        var revLast30d = 0L
        var revPrev30d = 0L
        for (sale in completedSales) {
            val ms = sale.createdAt?.toDate()?.time ?: continue
            val net = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            val ageMs = nowMs - ms
            if (ageMs in 0L until (7L * dayMs)) revLast7d += net
            else if (ageMs in (7L * dayMs) until (14L * dayMs)) revPrev7d += net
            if (ageMs in 0L until (30L * dayMs)) revLast30d += net
            else if (ageMs in (30L * dayMs) until (60L * dayMs)) revPrev30d += net
        }
        val trend7dPct = if (revPrev7d > 0L) ((revLast7d - revPrev7d) * 100.0) / revPrev7d else null
        val trend30dPct = if (revPrev30d > 0L) ((revLast30d - revPrev30d) * 100.0) / revPrev30d else null

        // Expense anomaly detection (>= 3 expenses in category & item >= 1.75x median/avg baseline)
        val expenseAnomalies = mutableListOf<ExpenseAnomalyAlert>()
        expenses.groupBy { it.category.ifBlank { "GENERAL" } }.forEach { (cat, catExpenses) ->
            if (catExpenses.size >= 3) {
                val avgMinor = catExpenses.sumOf { it.amountMinor } / catExpenses.size
                if (avgMinor > 0L) {
                    catExpenses.filter { it.amountMinor >= (avgMinor * 1.75).roundToLong() }.forEach { exp ->
                        val mult = exp.amountMinor.toDouble() / avgMinor.toDouble()
                        expenseAnomalies.add(
                            ExpenseAnomalyAlert(
                                id = "exp_anom_${exp.id}",
                                category = cat,
                                amountMinor = exp.amountMinor,
                                baselineAvgMinor = avgMinor,
                                multiplier = mult,
                                summary = "${exp.title} (${MoneyFormatter.format(exp.amountMinor, currency)}) is ${String.format("%.1f", mult)}x category average."
                            )
                        )
                    }
                }
            }
        }

        // Unusual transactions (statistical outliers > 3x AOV when >= 5 sales exist, or negative margin)
        val unusualTransactions = mutableListOf<UnusualTransactionAlert>()
        for (sale in completedSales) {
            val net = (sale.totalMinor - sale.refundedMinor).coerceAtLeast(0L)
            val cogs = effectiveSaleCogs(sale, refundsBySaleId)
            if (cogs > 0L && net < cogs) {
                unusualTransactions.add(
                    UnusualTransactionAlert(
                        saleId = sale.id,
                        receiptNumber = sale.receiptNumber.ifBlank { sale.id.take(8) },
                        totalMinor = net,
                        reason = "Below-cost receipt (net ${MoneyFormatter.format(net, currency)} < COGS ${MoneyFormatter.format(cogs, currency)})",
                        severity = NotificationSeverity.CRITICAL
                    )
                )
            } else if (completedSales.size >= 5 && aov > 0L && net >= aov * 3L) {
                unusualTransactions.add(
                    UnusualTransactionAlert(
                        saleId = sale.id,
                        receiptNumber = sale.receiptNumber.ifBlank { sale.id.take(8) },
                        totalMinor = net,
                        reason = "High-value outlier (${String.format("%.1f", net.toDouble() / aov)}x average order value)",
                        severity = NotificationSeverity.INFO
                    )
                )
            }
        }

        val expLast30d = expenses.filter {
            val ms = it.createdAt?.toDate()?.time
            ms != null && (nowMs - ms) in 0L until (30L * dayMs)
        }.sumOf { it.amountMinor }
        val (projectedCashflow30d, cashflowConfidence) = if (completedSales.size >= 5 && revLast30d > 0L) {
            (revLast30d - expLast30d) to DataConfidence.PROJECTION
        } else {
            null to DataConfidence.INSUFFICIENT_DATA
        }

        val insights = buildList {
            if (completedSales.isNotEmpty() && grossMarginPct < 15.0) {
                add(
                    BiInsight(
                        id = "bi_low_margin",
                        title = "Compressed Gross Margin",
                        summary = "Overall gross margin is ${((grossMarginPct * 10).roundToInt() / 10.0)}% across ${completedSales.size} sales.",
                        category = "Profitability",
                        severity = NotificationSeverity.WARNING,
                        metricValue = "${((grossMarginPct * 10).roundToInt() / 10.0)}%",
                        calculationNote = "(Net Revenue - Adjusted COGS) / Net Revenue",
                        sourceRefCount = completedSales.size,
                        confidence = DataConfidence.HISTORICAL_FACT
                    )
                )
            }
            if (trend7dPct != null) {
                add(
                    BiInsight(
                        id = "bi_sales_trend_7d",
                        title = if (trend7dPct >= 0.0) "7-Day Sales Momentum Up" else "7-Day Sales Slowdown",
                        summary = "Last 7 days (${MoneyFormatter.format(revLast7d, currency)}) vs prior 7 days (${MoneyFormatter.format(revPrev7d, currency)}).",
                        category = "Trends",
                        severity = if (trend7dPct < -15.0) NotificationSeverity.WARNING else NotificationSeverity.INFO,
                        metricValue = "${if (trend7dPct >= 0) "+" else ""}${String.format("%.1f", trend7dPct)}%",
                        calculationNote = "(Trailing 7d Net Sales - Prior 7d Net Sales) / Prior 7d",
                        sourceRefCount = completedSales.size,
                        confidence = DataConfidence.HISTORICAL_FACT
                    )
                )
            }
            if (expenseAnomalies.isNotEmpty()) {
                val topAnom = expenseAnomalies.maxBy { it.multiplier }
                add(
                    BiInsight(
                        id = "bi_expense_anomaly",
                        title = "Unusual Expense Spike (${topAnom.category})",
                        summary = topAnom.summary,
                        category = "Expenses",
                        severity = NotificationSeverity.WARNING,
                        metricValue = MoneyFormatter.format(topAnom.amountMinor, currency),
                        calculationNote = "Expense >= 1.75x category historical average (n >= 3)",
                        sourceRefCount = expenseAnomalies.size,
                        confidence = DataConfidence.STATISTICAL_ESTIMATE
                    )
                )
            }
            if (slowMovers.isNotEmpty()) {
                val trappedCost = slowMovers.sumOf { m ->
                    val prod = products.firstOrNull { it.id == m.productId }
                    m.currentStock * (prod?.purchasePriceMinor ?: 0L)
                }
                add(
                    BiInsight(
                        id = "bi_dead_stock",
                        title = "Capital Locked in Slow Inventory",
                        summary = "${slowMovers.size} SKUs show zero or low turnover while holding ${MoneyFormatter.format(trappedCost, currency)}.",
                        category = "Inventory",
                        severity = if (trappedCost > totalRevenue && totalRevenue > 0L) NotificationSeverity.CRITICAL else NotificationSeverity.WARNING,
                        metricValue = MoneyFormatter.format(trappedCost, currency),
                        calculationNote = "SUM(stockQty * purchasePriceMinor) for SKUs with 0 sales or >=21d idle",
                        sourceRefCount = slowMovers.size,
                        confidence = DataConfidence.HISTORICAL_FACT
                    )
                )
            }
            if (arMinor > 0L) {
                add(
                    BiInsight(
                        id = "bi_ar_exposure",
                        title = "Outstanding Customer Receivables",
                        summary = "Customers owe ${MoneyFormatter.format(arMinor, currency)} across open credit accounts.",
                        category = "Liquidity",
                        severity = NotificationSeverity.INFO,
                        metricValue = MoneyFormatter.format(arMinor, currency),
                        calculationNote = "SUM(customer.outstandingBalanceMinor)",
                        sourceRefCount = customers.count { it.outstandingBalanceMinor > 0L },
                        confidence = DataConfidence.HISTORICAL_FACT
                    )
                )
            }
            if (topProducts.isNotEmpty() && topProducts.first().grossProfitMinor > 0L) {
                val star = topProducts.first()
                add(
                    BiInsight(
                        id = "bi_star_sku",
                        title = "Top Profit Contributor",
                        summary = "${star.name} generated ${MoneyFormatter.format(star.grossProfitMinor, currency)} gross profit (${star.unitsSold} units).",
                        category = "Merchandising",
                        severity = NotificationSeverity.INFO,
                        metricValue = MoneyFormatter.format(star.grossProfitMinor, currency),
                        calculationNote = "Line Revenue - (Units Sold * Unit Cost)",
                        sourceRefCount = 1,
                        confidence = DataConfidence.HISTORICAL_FACT
                    )
                )
            }
        }

        return BiSnapshot(
            totalRevenueMinor = totalRevenue,
            totalCogsMinor = totalCogs,
            grossProfitMinor = grossProfit,
            totalExpensesMinor = totalExpenses,
            netProfitMinor = netProfit,
            grossMarginPct = grossMarginPct,
            netMarginPct = netMarginPct,
            averageOrderValueMinor = aov,
            completedSalesCount = completedSales.size,
            repeatCustomerRatioPct = repeatRatio,
            inventoryValuationCostMinor = invCost,
            inventoryValuationRetailMinor = invRetail,
            accountsReceivableMinor = arMinor,
            accountsPayableMinor = apMinor,
            workingCapitalEstimateMinor = workingCapital,
            topProducts = topProducts,
            slowMovingProducts = slowMovers,
            fastMovingProducts = fastMovers,
            branchComparison = branchComparison,
            insights = insights,
            salesTrend7dPct = trend7dPct,
            salesTrend30dPct = trend30dPct,
            projected30dCashflowMinor = projectedCashflow30d,
            cashflowConfidence = cashflowConfidence,
            expenseAnomalies = expenseAnomalies.take(6),
            unusualTransactions = unusualTransactions.take(8)
        )
    }

    fun buildGroundedPromptContext(snapshot: BiSnapshot, currency: String, businessName: String): String {
        val topLines = snapshot.topProducts.take(5).joinToString("; ") {
            "${it.name}: sold=${it.unitsSold}, rev=${MoneyFormatter.format(it.revenueMinor, currency)}, gp=${MoneyFormatter.format(it.grossProfitMinor, currency)}"
        }
        val slowLines = snapshot.slowMovingProducts.take(5).joinToString("; ") {
            "${it.name}: stock=${it.currentStock}, sold=${it.unitsSold}"
        }
        val branchLines = snapshot.branchComparison.joinToString("; ") {
            "${it.branchName}: sales=${it.salesCount}, rev=${MoneyFormatter.format(it.revenueMinor, currency)}, stockVal=${MoneyFormatter.format(it.stockValuationMinor, currency)}"
        }
        return """
            Business: $businessName | Currency: $currency
            Completed Sales Count: ${snapshot.completedSalesCount}
            Total Net Revenue: ${MoneyFormatter.format(snapshot.totalRevenueMinor, currency)}
            Total COGS: ${MoneyFormatter.format(snapshot.totalCogsMinor, currency)}
            Gross Profit: ${MoneyFormatter.format(snapshot.grossProfitMinor, currency)} (${String.format("%.1f", snapshot.grossMarginPct)}%)
            Operating Expenses: ${MoneyFormatter.format(snapshot.totalExpensesMinor, currency)}
            Net Profit: ${MoneyFormatter.format(snapshot.netProfitMinor, currency)} (${String.format("%.1f", snapshot.netMarginPct)}%)
            Average Order Value: ${MoneyFormatter.format(snapshot.averageOrderValueMinor, currency)}
            Inventory Cost Valuation: ${MoneyFormatter.format(snapshot.inventoryValuationCostMinor, currency)}
            Accounts Receivable: ${MoneyFormatter.format(snapshot.accountsReceivableMinor, currency)}
            Accounts Payable: ${MoneyFormatter.format(snapshot.accountsPayableMinor, currency)}
            Working Capital Estimate: ${MoneyFormatter.format(snapshot.workingCapitalEstimateMinor, currency)}
            7d Sales Trend: ${snapshot.salesTrend7dPct?.let { String.format("%.1f%%", it) } ?: "Insufficient baseline"}
            Top Products: ${topLines.ifBlank { "None recorded yet" }}
            Slow Moving Products: ${slowLines.ifBlank { "None flagged" }}
            Branches: ${branchLines.ifBlank { "Single branch" }}
        """.trimIndent()
    }

    fun answerDeterministically(
        question: String,
        snapshot: BiSnapshot,
        currency: String,
        language: String
    ): BiQueryMessage {
        val q = question.lowercase()
        val isSw = language == "sw" || q.contains("mauzo") || q.contains("faida") || q.contains("mtaji") || q.contains("bidhaa")
        val (answer, calc, refs) = when {
            q.contains("profit") || q.contains("margin") || q.contains("faida") -> Triple(
                if (isSw) {
                    "Faida ghafi ni ${MoneyFormatter.format(snapshot.grossProfitMinor, currency)} (${String.format("%.1f", snapshot.grossMarginPct)}%), na faida halisi baada ya gharama ni ${MoneyFormatter.format(snapshot.netProfitMinor, currency)}."
                } else {
                    "Gross profit is ${MoneyFormatter.format(snapshot.grossProfitMinor, currency)} (${String.format("%.1f", snapshot.grossMarginPct)}% margin). After ${MoneyFormatter.format(snapshot.totalExpensesMinor, currency)} in expenses, net profit is ${MoneyFormatter.format(snapshot.netProfitMinor, currency)}."
                },
                "Net Profit = (Revenue - Refunds - COGS) - Expenses",
                listOf("sales(${snapshot.completedSalesCount})", "expenses")
            )
            q.contains("slow") || q.contains("dead") || q.contains("stock") || q.contains("inventory") || q.contains("hazitembei") -> Triple(
                if (snapshot.slowMovingProducts.isEmpty()) {
                    if (isSw) "Hakuna bidhaa zilizoganda kwa sasa." else "No slow-moving or dead-stock SKUs are currently flagged."
                } else {
                    val names = snapshot.slowMovingProducts.take(4).joinToString(", ") { "${it.name} (${it.currentStock} left)" }
                    if (isSw) "Bidhaa zinazotembea polepole: $names. Jumla ya thamani ya stoo ni ${MoneyFormatter.format(snapshot.inventoryValuationCostMinor, currency)}."
                    else "Top slow-moving SKUs: $names. Total inventory cost valuation is ${MoneyFormatter.format(snapshot.inventoryValuationCostMinor, currency)}."
                },
                "Filter stockQty > 0 AND (unitsSold == 0 OR daysSinceMovement >= 21)",
                listOf("products", "sales")
            )
            q.contains("top") || q.contains("best") || q.contains("bora") || q.contains("zinazouzika") -> Triple(
                if (snapshot.topProducts.isEmpty()) {
                    if (isSw) "Hakuna mauzo yaliyorekodiwa bado." else "Insufficient completed sales to rank top products."
                } else {
                    val ranked = snapshot.topProducts.take(4).joinToString("; ") {
                        "${it.name}: ${MoneyFormatter.format(it.grossProfitMinor, currency)} GP (${it.unitsSold} sold)"
                    }
                    if (isSw) "Bidhaa zinazoongoza kwa faida: $ranked." else "Top profit products: $ranked."
                },
                "Ranked by SUM(lineRevenue - lineCost)",
                listOf("sales(${snapshot.completedSalesCount})")
            )
            q.contains("branch") || q.contains("tawi") || q.contains("matawi") -> Triple(
                if (snapshot.branchComparison.isEmpty()) {
                    "No branch sales comparison data available yet."
                } else {
                    snapshot.branchComparison.joinToString(" | ") {
                        "${it.branchName}: ${MoneyFormatter.format(it.revenueMinor, currency)} (${it.salesCount} sales)"
                    }
                },
                "Grouped completed sales by branchId",
                listOf("branches", "sales")
            )
            else -> Triple(
                if (isSw) {
                    "Jumla ya mauzo (${snapshot.completedSalesCount}): ${MoneyFormatter.format(snapshot.totalRevenueMinor, currency)}, faida halisi: ${MoneyFormatter.format(snapshot.netProfitMinor, currency)}, thamani ya stoo: ${MoneyFormatter.format(snapshot.inventoryValuationCostMinor, currency)}."
                } else {
                    "Recorded ${snapshot.completedSalesCount} completed sales totaling ${MoneyFormatter.format(snapshot.totalRevenueMinor, currency)} net revenue, ${MoneyFormatter.format(snapshot.netProfitMinor, currency)} net profit, and ${MoneyFormatter.format(snapshot.inventoryValuationCostMinor, currency)} inventory at cost."
                },
                "Aggregated from persisted tenant sales, expenses, and product stock",
                listOf("sales", "expenses", "products")
            )
        }
        return BiQueryMessage(
            id = "bi_q_${System.nanoTime()}",
            question = question,
            answer = answer,
            calculationNote = calc,
            sourceRefs = refs,
            isAiGenerated = false
        )
    }
}

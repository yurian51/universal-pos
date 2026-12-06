package space.altavox.domain.engines

import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.BiInsight
import space.altavox.domain.model.BiQueryMessage
import space.altavox.domain.model.BiSnapshot
import space.altavox.domain.model.Branch
import space.altavox.domain.model.BranchMetricSummary
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.Product
import space.altavox.domain.model.ProductProfitMetric
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import kotlin.math.roundToInt

/**
 * Engine 01: Business Intelligence Engine.
 * Computes strictly deterministic, ledger-grounded metrics and answers NL questions
 * directly from persisted tenant collections without fabricating data.
 */
object BusinessIntelligenceEngine {

    fun computeSnapshot(
        products: List<Product>,
        sales: List<Sale>,
        expenses: List<Expense>,
        customers: List<Customer>,
        suppliers: List<Supplier>,
        branches: List<Branch>,
        currency: String,
        nowMs: Long = System.currentTimeMillis()
    ): BiSnapshot {
        val completedSales = sales.filter {
            it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED"
        }
        val totalRevenue = completedSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        val totalCogs = completedSales.sumOf { it.costOfGoodsMinor }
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

        // Per-product unit & profitability aggregation
        val unitsSoldByProduct = mutableMapOf<String, Long>()
        val revByProduct = mutableMapOf<String, Long>()
        val cogsByProduct = mutableMapOf<String, Long>()
        val lastSoldMsByProduct = mutableMapOf<String, Long>()

        for (sale in completedSales) {
            val saleMs = sale.createdAt?.toDate()?.time ?: nowMs
            for (line in sale.items) {
                val pid = line["productId"]?.toString().orEmpty()
                if (pid.isBlank()) continue
                val qty = (line["qty"] as? Number)?.toLong() ?: 0L
                val lineNet = (line["netTotalMinor"] as? Number)?.toLong()
                    ?: (((line["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * qty)
                val unitCost = (line["unitCostMinor"] as? Number)?.toLong() ?: 0L
                unitsSoldByProduct[pid] = (unitsSoldByProduct[pid] ?: 0L) + qty
                revByProduct[pid] = (revByProduct[pid] ?: 0L) + lineNet
                cogsByProduct[pid] = (cogsByProduct[pid] ?: 0L) + (unitCost * qty)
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

        val branchMap = branches.associateBy { it.id }
        val branchComparison = (branches.map { it.id } + completedSales.map { it.branchId }).distinct()
            .filter { it.isNotBlank() }
            .map { bid ->
                val branchSales = completedSales.filter { it.branchId == bid }
                val bRev = branchSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
                val bCogs = branchSales.sumOf { it.costOfGoodsMinor }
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
                        calculationNote = "(Net Revenue - COGS) / Net Revenue",
                        sourceRefCount = completedSales.size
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
                        sourceRefCount = slowMovers.size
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
                        sourceRefCount = customers.count { it.outstandingBalanceMinor > 0L }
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
                        sourceRefCount = 1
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
            branchComparison = branchComparison,
            insights = insights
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

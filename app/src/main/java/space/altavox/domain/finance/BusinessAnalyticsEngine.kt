package space.altavox.domain.finance

import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.max

data class DayBookEntry(
    val id: String,
    val epochSeconds: Long,
    val type: String, // SALE, PURCHASE, PAYMENT_IN, PAYMENT_OUT, EXPENSE, REFUND
    val referenceNumber: String,
    val partyName: String,
    val paymentMode: String,
    val amountMinor: Long,
    val isInflow: Boolean
)

data class ItemProfitRow(
    val productId: String,
    val productName: String,
    val sku: String,
    val qtySold: Long,
    val revenueMinor: Long,
    val costMinor: Long,
    val profitMinor: Long,
    val marginPct: Double
)

data class PartyProfitRow(
    val partyId: String,
    val partyName: String,
    val phone: String,
    val invoiceCount: Int,
    val salesMinor: Long,
    val costMinor: Long,
    val profitMinor: Long,
    val outstandingDueMinor: Long
)

data class TaxSlabSummary(
    val rateBps: Long,
    val taxableAmountMinor: Long,
    val taxAmountMinor: Long
)

data class TaxReturnSummary(
    val taxableSalesMinor: Long,
    val outputTaxMinor: Long,
    val purchaseTotalMinor: Long,
    val estimatedInputTaxMinor: Long,
    val netTaxPayableMinor: Long,
    val slabs: List<TaxSlabSummary>
)

data class AgingBuckets(
    val current0To30Minor: Long,
    val days31To60Minor: Long,
    val over60DaysMinor: Long,
    val totalMinor: Long
)

object BusinessAnalyticsEngine {

    fun buildDayBook(
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        payments: List<PartyPayment>,
        expenses: List<Expense>,
        refunds: List<RefundRecord>
    ): List<DayBookEntry> {
        val entries = mutableListOf<DayBookEntry>()

        sales.filter { it.status !in listOf("QUOTATION", "HELD", "CANCELLED", "VOIDED") }.forEach { s ->
            entries += DayBookEntry(
                id = "sale_${s.id}",
                epochSeconds = s.createdAt?.seconds ?: 0L,
                type = "SALE",
                referenceNumber = s.receiptNumber,
                partyName = s.customerName.ifBlank { "Walk-in" },
                paymentMode = s.paymentSummary.ifBlank { "CASH" },
                amountMinor = s.totalMinor,
                isInflow = true
            )
        }

        purchases.filter { it.status != "CANCELLED" }.forEach { po ->
            entries += DayBookEntry(
                id = "po_${po.id}",
                epochSeconds = po.createdAt?.seconds ?: 0L,
                type = if (po.status == "RETURNED") "PURCHASE_RETURN" else "PURCHASE",
                referenceNumber = po.poNumber,
                partyName = po.supplierName,
                paymentMode = if (po.paidAmountMinor >= po.totalCostMinor) "PAID" else "CREDIT",
                amountMinor = po.totalCostMinor,
                isInflow = po.status == "RETURNED"
            )
        }

        payments.forEach { p ->
            val isIn = p.direction == "IN"
            entries += DayBookEntry(
                id = "pp_${p.id}",
                epochSeconds = p.createdAt?.seconds ?: 0L,
                type = if (isIn) "PAYMENT_IN" else "PAYMENT_OUT",
                referenceNumber = p.receiptNumber,
                partyName = p.partyName,
                paymentMode = p.method,
                amountMinor = p.amountMinor,
                isInflow = isIn
            )
        }

        expenses.forEach { e ->
            entries += DayBookEntry(
                id = "exp_${e.id}",
                epochSeconds = e.createdAt?.seconds ?: 0L,
                type = "EXPENSE",
                referenceNumber = e.category,
                partyName = e.title,
                paymentMode = e.paymentMethod,
                amountMinor = e.amountMinor,
                isInflow = false
            )
        }

        refunds.forEach { r ->
            entries += DayBookEntry(
                id = "ref_${r.id}",
                epochSeconds = r.createdAt?.seconds ?: 0L,
                type = "CREDIT_NOTE",
                referenceNumber = r.receiptNumber,
                partyName = r.reason,
                paymentMode = if (r.isExchange) "EXCHANGE" else "REFUND",
                amountMinor = r.amountMinor,
                isInflow = false
            )
        }

        return entries.sortedByDescending { it.epochSeconds }
    }

    private fun retainedRatio(sale: Sale): BigDecimal {
        if (sale.refundedMinor <= 0L || sale.totalMinor <= 0L) return BigDecimal.ONE
        val retained = max(0L, sale.totalMinor - sale.refundedMinor)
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

    fun computeItemProfitLoss(
        sales: List<Sale>,
        products: List<Product>
    ): List<ItemProfitRow> {
        val prodById = products.associateBy { it.id }
        val acc = mutableMapOf<String, ItemProfitRow>()

        sales.filter { it.status !in listOf("QUOTATION", "HELD", "CANCELLED", "VOIDED", "REFUNDED") }.forEach { sale ->
            val ratio = retainedRatio(sale)
            if (ratio.signum() <= 0) return@forEach
            sale.items.forEach { item ->
                val pid = (item["productId"] as? String).orEmpty().ifBlank {
                    (item["name"] as? String).orEmpty()
                }
                if (pid.isBlank()) return@forEach
                val name = (item["name"] as? String).orEmpty().ifBlank { prodById[pid]?.name ?: "Item" }
                val sku = (item["sku"] as? String).orEmpty().ifBlank { prodById[pid]?.sku ?: "" }
                val qty = (item["qty"] as? Number)?.toLong() ?: 1L
                val rawNetLine = (item["netLineMinor"] as? Number)?.toLong()
                    ?: (((item["unitPriceMinor"] as? Number)?.toLong() ?: 0L) * qty)
                val unitCost = (item["unitCostMinor"] as? Number)?.toLong()
                    ?: prodById[pid]?.purchasePriceMinor ?: 0L
                val netLine = scaleMinor(rawNetLine, ratio)
                val lineCost = scaleMinor(unitCost * qty, ratio)

                val prev = acc[pid]
                val totalQty = (prev?.qtySold ?: 0L) + qty
                val totalRev = (prev?.revenueMinor ?: 0L) + netLine
                val totalCost = (prev?.costMinor ?: 0L) + lineCost
                val profit = totalRev - totalCost
                val marginPct = if (totalRev > 0L) {
                    (profit.toDouble() / totalRev.toDouble()) * 100.0
                } else 0.0
                acc[pid] = ItemProfitRow(
                    productId = pid,
                    productName = name,
                    sku = sku,
                    qtySold = totalQty,
                    revenueMinor = totalRev,
                    costMinor = totalCost,
                    profitMinor = profit,
                    marginPct = marginPct
                )
            }
        }

        return acc.values.sortedByDescending { it.profitMinor }
    }

    fun computePartyProfitLoss(
        sales: List<Sale>,
        customers: List<Customer>
    ): List<PartyProfitRow> {
        val custMap = customers.associateBy { it.id }
        val grouped = sales
            .filter { it.status !in listOf("QUOTATION", "HELD", "CANCELLED", "VOIDED", "REFUNDED") }
            .groupBy { it.customerId.ifBlank { "walk_in" } }

        return grouped.map { (partyId, partySales) ->
            val cust = custMap[partyId]
            val name = cust?.name
                ?: partySales.firstOrNull()?.customerName?.ifBlank { null }
                ?: "Walk-in Customers"
            val salesTotal = partySales.sumOf { max(0L, it.totalMinor - it.refundedMinor) }
            val costTotal = partySales.sumOf { sale ->
                scaleMinor(sale.costOfGoodsMinor, retainedRatio(sale))
            }
            PartyProfitRow(
                partyId = partyId,
                partyName = name,
                phone = cust?.phone.orEmpty(),
                invoiceCount = partySales.size,
                salesMinor = salesTotal,
                costMinor = costTotal,
                profitMinor = salesTotal - costTotal,
                outstandingDueMinor = cust?.outstandingBalanceMinor ?: 0L
            )
        }.sortedByDescending { it.profitMinor }
    }

    fun computeTaxSummary(
        sales: List<Sale>,
        purchases: List<PurchaseOrder>,
        products: List<Product>,
        defaultTaxRateBps: Long
    ): TaxReturnSummary {
        val activeSales = sales.filter { it.status !in listOf("QUOTATION", "HELD", "CANCELLED", "VOIDED", "REFUNDED") }
        val outputTax = activeSales.sumOf { sale ->
            scaleMinor(sale.taxMinor, retainedRatio(sale))
        }
        val grossSales = activeSales.sumOf { max(0L, it.totalMinor - it.refundedMinor) }
        val taxableSales = max(0L, grossSales - outputTax)

        val prodMap = products.associateBy { it.id }
        val slabMap = mutableMapOf<Long, Pair<Long, Long>>()
        activeSales.forEach { sale ->
            val ratio = retainedRatio(sale)
            if (ratio.signum() <= 0) return@forEach
            sale.items.forEach { item ->
                val pid = (item["productId"] as? String).orEmpty()
                val rate = (item["taxRateBps"] as? Number)?.toLong()
                    ?: prodMap[pid]?.taxRateBps
                    ?: defaultTaxRateBps
                val rawNetLine = (item["netLineMinor"] as? Number)?.toLong() ?: 0L
                val netLine = scaleMinor(rawNetLine, ratio)
                val taxPart = BigDecimal.valueOf(netLine)
                    .multiply(BigDecimal.valueOf(rate))
                    .divide(BigDecimal.valueOf(10_000L), 0, RoundingMode.HALF_UP)
                    .toLong()
                val prev = slabMap[rate] ?: (0L to 0L)
                slabMap[rate] = (prev.first + netLine) to (prev.second + taxPart)
            }
        }

        val activePurchases = purchases.filter { it.status in listOf("RECEIVED", "PARTIAL") }
        val purchaseTotal = activePurchases.sumOf { it.totalCostMinor }
        val inputTaxEstimate = activePurchases.sumOf { po ->
            if (defaultTaxRateBps <= 0L) 0L
            else BigDecimal.valueOf(po.totalCostMinor)
                .multiply(BigDecimal.valueOf(defaultTaxRateBps))
                .divide(BigDecimal.valueOf(10_000L + defaultTaxRateBps), 0, RoundingMode.HALF_UP)
                .toLong()
        }

        val slabs = slabMap.entries.sortedBy { it.key }.map { (rate, pair) ->
            TaxSlabSummary(rateBps = rate, taxableAmountMinor = pair.first, taxAmountMinor = pair.second)
        }

        return TaxReturnSummary(
            taxableSalesMinor = taxableSales,
            outputTaxMinor = outputTax,
            purchaseTotalMinor = purchaseTotal,
            estimatedInputTaxMinor = inputTaxEstimate,
            netTaxPayableMinor = outputTax - inputTaxEstimate,
            slabs = slabs
        )
    }

    fun computeReceivablesAging(
        sales: List<Sale>,
        customers: List<Customer>,
        nowMillis: Long = System.currentTimeMillis()
    ): AgingBuckets {
        val totalCustDue = customers.sumOf { max(0L, it.outstandingBalanceMinor) }
        val creditSales = sales.filter {
            it.status == "COMPLETED" && it.paymentSummary.contains("CREDIT", ignoreCase = true)
        }
        if (creditSales.isEmpty()) {
            return AgingBuckets(totalCustDue, 0L, 0L, totalCustDue)
        }
        var d0To30 = 0L
        var d31To60 = 0L
        var d61Plus = 0L
        val dayMs = 24L * 60L * 60L * 1000L
        creditSales.forEach { s ->
            val unpaid = max(0L, s.totalMinor - s.paidMinor - s.refundedMinor).let {
                if (it > 0L) it else s.totalMinor
            }
            val createdMs = s.createdAt?.toDate()?.time ?: nowMillis
            val ageDays = ((nowMillis - createdMs) / dayMs).coerceAtLeast(0L)
            when {
                ageDays <= 30L -> d0To30 += unpaid
                ageDays <= 60L -> d31To60 += unpaid
                else -> d61Plus += unpaid
            }
        }
        val bucketSum = d0To30 + d31To60 + d61Plus
        if (bucketSum <= 0L) return AgingBuckets(totalCustDue, 0L, 0L, totalCustDue)
        return AgingBuckets(d0To30, d31To60, d61Plus, max(totalCustDue, bucketSum))
    }

    fun computePayablesAging(
        purchases: List<PurchaseOrder>,
        suppliers: List<Supplier>,
        nowMillis: Long = System.currentTimeMillis()
    ): AgingBuckets {
        val totalAp = suppliers.sumOf { max(0L, it.outstandingBalanceMinor) }
        val unpaidPos = purchases.filter {
            it.status in listOf("RECEIVED", "PARTIAL") && it.totalCostMinor > it.paidAmountMinor
        }
        if (unpaidPos.isEmpty()) return AgingBuckets(totalAp, 0L, 0L, totalAp)
        var d0To30 = 0L
        var d31To60 = 0L
        var d61Plus = 0L
        val dayMs = 24L * 60L * 60L * 1000L
        unpaidPos.forEach { po ->
            val due = max(0L, po.totalCostMinor - po.paidAmountMinor)
            val createdMs = po.createdAt?.toDate()?.time ?: nowMillis
            val ageDays = ((nowMillis - createdMs) / dayMs).coerceAtLeast(0L)
            when {
                ageDays <= 30L -> d0To30 += due
                ageDays <= 60L -> d31To60 += due
                else -> d61Plus += due
            }
        }
        val bucketSum = d0To30 + d31To60 + d61Plus
        if (bucketSum <= 0L) return AgingBuckets(totalAp, 0L, 0L, totalAp)
        return AgingBuckets(d0To30, d31To60, d61Plus, max(totalAp, bucketSum))
    }

    fun buildCustomerReminderMessage(
        business: Business?,
        customer: Customer,
        currency: String,
        language: String
    ): String {
        val bizName = business?.name?.ifBlank { "Universal POS" } ?: "Universal POS"
        val bizPhone = business?.phone.orEmpty()
        val formattedDue = MoneyFormatter.format(customer.outstandingBalanceMinor, currency)
        return if (language == "sw") {
            buildString {
                appendLine("Habari ${customer.name},")
                appendLine("Huu ni ukumbusho wa kirafiki wa malipo kutoka $bizName.")
                appendLine("Salio linalodaiwa: $formattedDue")
                if (bizPhone.isNotBlank()) appendLine("Mawasiliano: $bizPhone")
                append("Asante kwa kuendelea kufanya biashara nasi!")
            }
        } else {
            buildString {
                appendLine("Hello ${customer.name},")
                appendLine("Friendly payment reminder from $bizName.")
                appendLine("Outstanding balance due: $formattedDue")
                if (bizPhone.isNotBlank()) appendLine("Contact: $bizPhone")
                append("Thank you for your business!")
            }
        }
    }

    fun buildDigitalCatalogMessage(
        business: Business?,
        products: List<Product>,
        currency: String,
        language: String
    ): String {
        val bizName = business?.name?.ifBlank { "Universal POS" } ?: "Universal POS"
        val inStock = products.filter { it.isActive && it.stockQty > 0L }.take(40)
        return buildString {
            appendLine("=== $bizName — ${if (language == "sw") "ORODHA YA BIDHAA" else "PRODUCT CATALOG"} ===")
            if (!business?.phone.isNullOrBlank()) appendLine("Tel: ${business?.phone}")
            appendLine()
            if (inStock.isEmpty()) {
                appendLine(if (language == "sw") "Hakuna bidhaa zilizopo stoo kwa sasa." else "No products currently in stock.")
            } else {
                inStock.forEachIndexed { idx, p ->
                    appendLine("${idx + 1}. ${p.name} (${p.unit}) — ${MoneyFormatter.format(p.sellingPriceMinor, currency)} [Stock: ${p.stockQty}]")
                }
            }
        }
    }
}

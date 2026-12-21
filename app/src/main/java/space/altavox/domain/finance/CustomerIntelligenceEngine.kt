package space.altavox.domain.finance

import java.time.LocalDate
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DataConfidence
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale

enum class CustomerRetentionSegment(val labelEn: String, val labelSw: String) {
    VIP("VIP Repeat", "Mteja VIP"),
    REGULAR("Regular", "Wa Kawaida"),
    AT_RISK("At Risk (45d+)", "Hatarini (45d+)"),
    DORMANT("Dormant (90d+)", "Kimya (90d+)"),
    NEW("New Buyer", "Mteja Mpya"),
    PROSPECT("No Purchases Yet", "Hajanunua Bado")
}

data class CustomerIntelligenceProfile(
    val customerId: String,
    val customerName: String,
    val totalOrders: Int,
    val lifetimeValueMinor: Long,
    val averageOrderValueMinor: Long,
    val outstandingDebtMinor: Long,
    val daysSinceLastPurchase: Int?,
    val segment: CustomerRetentionSegment,
    val reliabilityScore: Int?,
    val reliabilityConfidence: DataConfidence,
    val reliabilityFactors: List<String>
)

data class CustomerIntelligenceSnapshot(
    val totalCustomers: Int,
    val repeatBuyersCount: Int,
    val vipCount: Int,
    val atRiskOrDormantCount: Int,
    val topBuyers: List<CustomerIntelligenceProfile>,
    val profilesByCustomerId: Map<String, CustomerIntelligenceProfile>
)

/**
 * Computes customer lifetime value, purchase cadence segments, and transparent
 * factor-based payment reliability scoring without opaque or fabricated defaults.
 */
object CustomerIntelligenceEngine {

    private const val DAY_MS = 24L * 60L * 60L * 1_000L
    private val VALID_SALE_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED")

    fun analyze(
        customers: List<Customer>,
        sales: List<Sale>,
        partyPayments: List<PartyPayment> = emptyList(),
        promises: List<PromiseToPay> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now()
    ): CustomerIntelligenceSnapshot {
        val salesByCustomer = sales
            .filter { it.status in VALID_SALE_STATUSES && it.customerId.isNotBlank() }
            .groupBy { it.customerId }
        val paymentsByCustomer = partyPayments
            .filter {
                it.partyType.equals("CUSTOMER", ignoreCase = true) &&
                    !it.status.equals("REVERSED", ignoreCase = true) &&
                    !it.isReversalEntry &&
                    it.partyId.isNotBlank()
            }
            .groupBy { it.partyId }
        val promisesByCustomer = promises
            .filter { it.customerId.isNotBlank() }
            .groupBy { it.customerId }

        val profiles = customers.map { customer ->
            val custSales = salesByCustomer[customer.id].orEmpty()
            val custPayments = paymentsByCustomer[customer.id].orEmpty()
            val custPromises = promisesByCustomer[customer.id].orEmpty()

            val computedLtv = custSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
            val ltv = maxOf(computedLtv, customer.totalSpentMinor.coerceAtLeast(0L))
            val orderCount = maxOf(custSales.size, customer.visitCount.toInt().coerceAtLeast(0))
            val aov = if (orderCount > 0) ltv / orderCount else 0L

            val latestSaleEpoch = custSales.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull() ?: 0L
            val lastPurchaseMs = maxOf(latestSaleEpoch, customer.lastPurchaseEpochMs)
            val daysSinceLast = if (lastPurchaseMs > 0L) {
                ((nowEpochMs - lastPurchaseMs).coerceAtLeast(0L) / DAY_MS).toInt()
            } else null

            val segment = when {
                orderCount == 0 && ltv == 0L -> CustomerRetentionSegment.PROSPECT
                daysSinceLast != null && daysSinceLast >= 90 -> CustomerRetentionSegment.DORMANT
                daysSinceLast != null && daysSinceLast >= 45 -> CustomerRetentionSegment.AT_RISK
                (orderCount >= 5 || customer.customerType.equals("VIP", ignoreCase = true)) && (daysSinceLast == null || daysSinceLast < 45) ->
                    CustomerRetentionSegment.VIP
                orderCount >= 2 -> CustomerRetentionSegment.REGULAR
                else -> CustomerRetentionSegment.NEW
            }

            // Payment reliability scoring (only when credit/payment history exists)
            val debtSummary = CustomerDebtEngine.summarizeCustomerDebt(
                customer = customer,
                sales = custSales,
                payments = custPayments,
                promises = custPromises,
                today = today
            )
            val hasCreditOrPaymentHistory = debtSummary.authoritativeOutstandingMinor > 0L ||
                custPayments.isNotEmpty() ||
                custPromises.isNotEmpty() ||
                custSales.any { it.paidMinor < (it.totalMinor - it.refundedMinor) }

            val (score, confidence, factors) = if (!hasCreditOrPaymentHistory) {
                Triple(
                    null,
                    DataConfidence.INSUFFICIENT_DATA,
                    listOf("No credit invoices or debt payments recorded yet")
                )
            } else {
                var points = 100
                val reasons = mutableListOf<String>()
                val outstanding = debtSummary.authoritativeOutstandingMinor
                if (outstanding > 0L && debtSummary.overdueMinor > 0L) {
                    val overdueRatio = (debtSummary.overdueMinor.toDouble() / outstanding.toDouble()).coerceIn(0.0, 1.0)
                    val penalty = (overdueRatio * 35.0).toInt().coerceAtLeast(5)
                    points -= penalty
                    reasons.add("Overdue balance (${debtSummary.maxDaysOverdue}d max): -$penalty")
                } else if (outstanding > 0L) {
                    reasons.add("Active balance within due terms")
                }

                if (debtSummary.missedPromiseCount > 0) {
                    val penalty = (debtSummary.missedPromiseCount * 15).coerceAtMost(30)
                    points -= penalty
                    reasons.add("${debtSummary.missedPromiseCount} missed promise(s): -$penalty")
                }

                val keptPromises = custPromises.count {
                    CustomerDebtEngine.evaluatePromiseStatus(it, today) == PromiseEvaluationStatus.KEPT
                }
                if (keptPromises > 0) {
                    val bonus = (keptPromises * 5).coerceAtMost(10)
                    points += bonus
                    reasons.add("$keptPromises kept promise(s): +$bonus")
                }

                if (customer.isDisputed || customer.status.equals("ON_HOLD", ignoreCase = true)) {
                    points -= 15
                    reasons.add("Disputed or on-hold status: -15")
                }

                if (customer.creditLimitMinor > 0L && outstanding > customer.creditLimitMinor) {
                    points -= 15
                    reasons.add("Credit limit exceeded: -15")
                }

                if (custPayments.isNotEmpty() && debtSummary.overdueMinor == 0L) {
                    reasons.add("${custPayments.size} payment(s) recorded with zero overdue")
                }

                val conf = if (custSales.size + custPayments.size >= 3) {
                    DataConfidence.HISTORICAL_FACT
                } else {
                    DataConfidence.STATISTICAL_ESTIMATE
                }
                Triple(points.coerceIn(0, 100), conf, reasons)
            }

            CustomerIntelligenceProfile(
                customerId = customer.id,
                customerName = customer.name,
                totalOrders = orderCount,
                lifetimeValueMinor = ltv,
                averageOrderValueMinor = aov,
                outstandingDebtMinor = debtSummary.authoritativeOutstandingMinor,
                daysSinceLastPurchase = daysSinceLast,
                segment = segment,
                reliabilityScore = score,
                reliabilityConfidence = confidence,
                reliabilityFactors = factors
            )
        }

        val byId = profiles.associateBy { it.customerId }
        val topBuyers = profiles
            .filter { it.lifetimeValueMinor > 0L }
            .sortedByDescending { it.lifetimeValueMinor }
            .take(10)

        return CustomerIntelligenceSnapshot(
            totalCustomers = customers.size,
            repeatBuyersCount = profiles.count { it.totalOrders >= 2 },
            vipCount = profiles.count { it.segment == CustomerRetentionSegment.VIP },
            atRiskOrDormantCount = profiles.count {
                it.segment == CustomerRetentionSegment.AT_RISK || it.segment == CustomerRetentionSegment.DORMANT
            },
            topBuyers = topBuyers,
            profilesByCustomerId = byId
        )
    }
}

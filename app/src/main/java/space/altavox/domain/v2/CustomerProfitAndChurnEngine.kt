package space.altavox.domain.v2

import java.math.BigDecimal
import java.math.RoundingMode
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Sale

data class CustomerProfitabilityRow(
    val customerId: String,
    val customerName: String,
    val orderCount: Int,
    val netRevenueMinor: Long,
    val cogsMinor: Long,
    val discountGivenMinor: Long,
    val refundedMinor: Long,
    val grossProfitMinor: Long,
    val grossMarginPct: BigDecimal,
    val churnRiskPct: Int,
    val churnReason: String,
    val promoEligible: Boolean,
    val promoIneligibleReason: String = ""
)

data class CustomerSelfServiceStatement(
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val totalPurchasesMinor: Long,
    val totalPaidMinor: Long,
    val outstandingBalanceMinor: Long,
    val recentReceiptRefs: List<String>
)

/**
 * Phase 8: Universal Customer Intelligence (profitability deducting COGS/discounts/refunds,
 * explainable churn risk, PDPA consent-gated promo eligibility, self-service statement).
 */
object CustomerProfitAndChurnEngine {

    private const val DAY_MS = 86_400_000L
    private val VALID_STATUSES = setOf("COMPLETED", "PARTIALLY_REFUNDED")

    fun analyzeProfitabilityAndChurn(
        activeBusinessId: String,
        customers: List<Customer>,
        sales: List<Sale>,
        optedInCustomerIds: Set<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): List<CustomerProfitabilityRow> {
        val scopedSales = sales.filter {
            it.businessId == activeBusinessId && it.customerId.isNotBlank() && it.status in VALID_STATUSES
        }.groupBy { it.customerId }

        return customers
            .filter { it.businessId == activeBusinessId }
            .map { cust ->
                val list = scopedSales[cust.id].orEmpty()
                val netRev = list.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
                val cogs = list.sumOf { it.costOfGoodsMinor.coerceAtLeast(0L) }
                val discounts = list.sumOf { it.discountMinor.coerceAtLeast(0L) }
                val refunded = list.sumOf { it.refundedMinor.coerceAtLeast(0L) }
                val grossProfit = netRev - cogs
                val marginPct = if (netRev > 0L) {
                    BigDecimal.valueOf(grossProfit).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(netRev), 1, RoundingMode.HALF_UP)
                } else BigDecimal.ZERO.setScale(1, RoundingMode.HALF_UP)

                val lastMs = maxOf(
                    list.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull() ?: 0L,
                    cust.lastPurchaseEpochMs
                )
                val daysIdle = if (lastMs > 0L) ((nowEpochMs - lastMs).coerceAtLeast(0L) / DAY_MS).toInt() else null
                val (churnPct, reason) = when {
                    list.isEmpty() && lastMs == 0L -> 0 to "No completed purchase history yet"
                    daysIdle == null -> 15 to "Missing last purchase timestamp"
                    daysIdle >= 120 -> 90 to "Inactive for ${daysIdle}d (>=120d)"
                    daysIdle >= 90 -> 75 to "Dormant for ${daysIdle}d (>=90d)"
                    daysIdle >= 60 -> 55 to "At risk: ${daysIdle}d since last purchase"
                    daysIdle >= 30 -> 30 to "Moderate gap: ${daysIdle}d since last purchase"
                    else -> 10 to "Active buyer (${daysIdle}d ago)"
                }

                val hasConsent = cust.id in optedInCustomerIds
                val ineligibleReason = when {
                    !hasConsent -> "No recorded marketing/SMS opt-in consent (PDPA)"
                    cust.isDisputed || cust.status.equals("ON_HOLD", ignoreCase = true) -> "Account disputed or on hold"
                    else -> ""
                }

                CustomerProfitabilityRow(
                    customerId = cust.id,
                    customerName = cust.name,
                    orderCount = list.size,
                    netRevenueMinor = netRev,
                    cogsMinor = cogs,
                    discountGivenMinor = discounts,
                    refundedMinor = refunded,
                    grossProfitMinor = grossProfit,
                    grossMarginPct = marginPct,
                    churnRiskPct = churnPct,
                    churnReason = reason,
                    promoEligible = ineligibleReason.isEmpty(),
                    promoIneligibleReason = ineligibleReason
                )
            }
            .sortedByDescending { it.grossProfitMinor }
    }

    fun buildSelfServiceStatement(
        requestingBusinessId: String,
        customer: Customer,
        sales: List<Sale>
    ): Result<CustomerSelfServiceStatement> {
        if (customer.businessId != requestingBusinessId) {
            return Result.failure(SecurityException("Cross-tenant customer statement access denied."))
        }
        val custSales = sales.filter {
            it.businessId == requestingBusinessId && it.customerId == customer.id && it.status in VALID_STATUSES
        }
        val totalPurch = custSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
        val totalPaid = custSales.sumOf { it.paidMinor.coerceAtLeast(0L) }
        return Result.success(
            CustomerSelfServiceStatement(
                businessId = requestingBusinessId,
                customerId = customer.id,
                customerName = customer.name,
                totalPurchasesMinor = totalPurch,
                totalPaidMinor = totalPaid,
                outstandingBalanceMinor = customer.outstandingBalanceMinor.coerceAtLeast(0L),
                recentReceiptRefs = custSales.take(10).map { it.receiptNumber.ifBlank { it.id } }
            )
        )
    }
}

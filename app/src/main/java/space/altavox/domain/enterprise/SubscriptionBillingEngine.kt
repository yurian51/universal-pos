package space.altavox.domain.enterprise

import space.altavox.data.local.CustomerSubscriptionEntity
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Pure domain math for Universal Subscription & Recurring Billing.
 * Uses BigDecimal for proration to avoid floating-point rounding drift.
 */
object SubscriptionBillingEngine {
    const val DAY_MS = 86_400_000L

    fun cycleDurationDays(billingCycle: String): Long =
        if (billingCycle.equals("ANNUAL", ignoreCase = true)) 365L else 30L

    fun nextBillingEpochMs(startEpochMs: Long, billingCycle: String, trialDays: Int = 0): Long {
        val offsetDays = if (trialDays > 0) trialDays.toLong() else cycleDurationDays(billingCycle)
        return startEpochMs + (offsetDays * DAY_MS)
    }

    /**
     * Calculates net proration charge (positive = customer owes difference, negative = credit)
     * when changing plans mid-cycle.
     */
    fun computeProrationMinor(
        oldPriceMinor: Long,
        newPriceMinor: Long,
        remainingDays: Long,
        billingCycle: String
    ): Long {
        val cycleDays = cycleDurationDays(billingCycle).coerceAtLeast(1L)
        val clampedRemaining = remainingDays.coerceIn(0L, cycleDays)
        val diff = BigDecimal.valueOf(newPriceMinor - oldPriceMinor)
        val fraction = BigDecimal.valueOf(clampedRemaining)
            .divide(BigDecimal.valueOf(cycleDays), 8, RoundingMode.HALF_UP)
        return diff.multiply(fraction).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    fun nextRetryDelayDays(retryAttempt: Int): Long = when {
        retryAttempt <= 1 -> 1L
        retryAttempt == 2 -> 3L
        else -> 7L
    }

    /**
     * Computes actual Monthly Recurring Revenue (MRR) strictly from real ACTIVE subscriptions.
     */
    fun computeMrrMinor(subscriptions: List<CustomerSubscriptionEntity>): Long {
        var total = BigDecimal.ZERO
        subscriptions
            .filter { it.status.equals("ACTIVE", ignoreCase = true) }
            .forEach { sub ->
                val price = BigDecimal.valueOf(sub.priceMinor.coerceAtLeast(0L))
                val monthly = if (sub.billingCycle.equals("ANNUAL", ignoreCase = true)) {
                    price.divide(BigDecimal.valueOf(12L), 4, RoundingMode.HALF_UP)
                } else {
                    price
                }
                total = total.add(monthly)
            }
        return total.setScale(0, RoundingMode.HALF_UP).longValueExact()
    }
}

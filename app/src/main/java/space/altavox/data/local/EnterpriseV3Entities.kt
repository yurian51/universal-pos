package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "loyalty_accounts",
    indices = [
        Index(value = ["businessId", "customerId"], unique = true),
        Index(value = ["businessId", "tier"])
    ]
)
data class LoyaltyAccountEntity(
    @PrimaryKey val accountKey: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val pointsBalance: Long = 0L,
    val lifetimePointsEarned: Long = 0L,
    val tier: String = "BRONZE", // BRONZE, SILVER, GOLD, PLATINUM
    val isVip: Boolean = false,
    val minorValuePerPoint: Long = 10L, // TZS per point liability basis
    val dailyEarnedPoints: Long = 0L,
    val lastEarnDayIso: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
) {
    companion object {
        fun keyFor(businessId: String, customerId: String): String =
            "${businessId.trim()}|${customerId.trim()}"
    }
}

@Entity(
    tableName = "loyalty_transactions",
    indices = [
        Index(value = ["businessId", "referenceId"], unique = true),
        Index(value = ["businessId", "customerId", "createdEpochMs"])
    ]
)
data class LoyaltyTransactionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val type: String, // EARN, REDEEM, CLAWBACK, BONUS, ADJUST
    val pointsDelta: Long,
    val monetaryEquivalentMinor: Long = 0L,
    val referenceId: String,
    val reason: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "loyalty_coupons",
    indices = [
        Index(value = ["businessId", "code"], unique = true),
        Index(value = ["businessId", "isActive"])
    ]
)
data class LoyaltyCouponEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val code: String,
    val kind: String = "COUPON", // COUPON, GIFT_CARD, VOUCHER
    val discountMinor: Long = 0L,
    val minSpendMinor: Long = 0L,
    val maxUses: Int = 1,
    val usedCount: Int = 0,
    val restrictedCustomerId: String = "",
    val expiresEpochMs: Long = 0L,
    val isActive: Boolean = true,
    val createdByUid: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "subscription_plans",
    indices = [
        Index(value = ["businessId", "isActive"])
    ]
)
data class SubscriptionPlanEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val billingCycle: String = "MONTHLY", // MONTHLY, ANNUAL
    val priceMinor: Long,
    val trialDays: Int = 0,
    val currency: String = "TZS",
    val description: String = "",
    val isActive: Boolean = true,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "customer_subscriptions",
    indices = [
        Index(value = ["businessId", "status", "nextBillingEpochMs"]),
        Index(value = ["businessId", "customerId"])
    ]
)
data class CustomerSubscriptionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val planId: String,
    val planName: String,
    val billingCycle: String,
    val priceMinor: Long,
    val status: String = "ACTIVE", // TRIAL, ACTIVE, PAST_DUE, CANCELLED
    val startEpochMs: Long,
    val nextBillingEpochMs: Long,
    val trialEndsEpochMs: Long = 0L,
    val retryCount: Int = 0,
    val lastProrationMinor: Long = 0L,
    val cancellationReason: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "risk_investigation_cases",
    indices = [
        Index(value = ["businessId", "status", "createdEpochMs"]),
        Index(value = ["businessId", "severity"])
    ]
)
data class RiskCaseEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val title: String,
    val category: String, // REFUND_SPIKE, UNUSUAL_DISCOUNT, DUPLICATE_PAYMENT, STOCK_VARIANCE, CASH_VARIANCE, OTHER
    val severity: String = "MEDIUM", // LOW, MEDIUM, HIGH, CRITICAL
    val status: String = "OPEN", // OPEN, INVESTIGATING, ESCALATED, RESOLVED_BENIGN, CONFIRMED_VIOLATION
    val affectedEntityType: String = "",
    val affectedEntityId: String = "",
    val evidenceSummary: String = "",
    val recommendedAction: String = "",
    val assignedReviewerUid: String = "",
    val assignedReviewerName: String = "",
    val resolutionNote: String = "",
    val createdByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cash_denomination_counts",
    indices = [
        Index(value = ["businessId", "drawerName", "createdEpochMs"]),
        Index(value = ["businessId", "approvalStatus"])
    ]
)
data class CashDenominationCountEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val drawerName: String,
    val countType: String = "CLOSING", // OPENING, CASH_DROP, CLOSING
    val currency: String = "TZS",
    val denominationsJson: String, // e.g. {"10000":5,"5000":4,...}
    val countedTotalMinor: Long,
    val expectedTotalMinor: Long,
    val varianceMinor: Long,
    val varianceSeverity: String = "BALANCED", // BALANCED, MINOR, REQUIRES_REVIEW
    val countedByUid: String = "",
    val countedByName: String = "",
    val approvalStatus: String = "PENDING", // PENDING, APPROVED, FLAGGED
    val approvedByName: String = "",
    val note: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

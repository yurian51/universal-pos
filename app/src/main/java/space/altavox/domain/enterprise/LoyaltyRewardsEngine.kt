package space.altavox.domain.enterprise

import space.altavox.data.local.LoyaltyAccountEntity
import space.altavox.data.local.LoyaltyCouponEntity
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LoyaltyTier(
    val minLifetimePoints: Long,
    val multiplierBps: Long // 10_000 = 1.0x
) {
    BRONZE(0L, 10_000L),
    SILVER(500L, 12_500L),
    GOLD(2_000L, 15_000L),
    PLATINUM(5_000L, 20_000L);

    companion object {
        fun forLifetimePoints(points: Long): LoyaltyTier =
            entries.lastOrNull { points >= it.minLifetimePoints } ?: BRONZE

        fun fromStored(raw: String): LoyaltyTier =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: BRONZE
    }
}

data class LoyaltyEarnDecision(
    val allowed: Boolean,
    val pointsAwarded: Long,
    val rejectionReason: String = ""
)

data class CouponValidationResult(
    val valid: Boolean,
    val discountMinor: Long = 0L,
    val reason: String = ""
)

/**
 * Pure domain rules for Universal Loyalty & Rewards 2.0.
 * Uses integer/minor-unit math only (zero floating-point drift) with built-in anti-abuse caps.
 */
object LoyaltyRewardsEngine {
    const val DEFAULT_MINOR_PER_POINT_EARNED = 1_000L // 1 base point per TZS 1,000 spent
    const val DEFAULT_MINOR_VALUE_PER_POINT = 10L     // 1 point = TZS 10 liability/redemption
    const val DEFAULT_MIN_SPEND_MINOR = 1_000L
    const val DEFAULT_DAILY_EARN_CAP_POINTS = 2_000L

    private val random = SecureRandom()
    private val codeChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun dayIso(epochMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMs))

    fun evaluateEarn(
        purchaseTotalMinor: Long,
        account: LoyaltyAccountEntity,
        todayIso: String = dayIso(),
        minorPerPointEarned: Long = DEFAULT_MINOR_PER_POINT_EARNED,
        minSpendMinor: Long = DEFAULT_MIN_SPEND_MINOR,
        dailyCapPoints: Long = DEFAULT_DAILY_EARN_CAP_POINTS
    ): LoyaltyEarnDecision {
        if (purchaseTotalMinor < minSpendMinor) {
            return LoyaltyEarnDecision(false, 0L, "Minimum spend not reached for loyalty points.")
        }
        val basePoints = purchaseTotalMinor / minorPerPointEarned.coerceAtLeast(1L)
        val tier = LoyaltyTier.forLifetimePoints(account.lifetimePointsEarned)
        val multiplierBps = if (account.isVip) maxOf(tier.multiplierBps, LoyaltyTier.GOLD.multiplierBps) else tier.multiplierBps
        val rawAward = (basePoints * multiplierBps) / 10_000L
        if (rawAward <= 0L) {
            return LoyaltyEarnDecision(false, 0L, "Transaction value earned 0 points.")
        }
        val earnedToday = if (account.lastEarnDayIso == todayIso) account.dailyEarnedPoints else 0L
        val remainingToday = (dailyCapPoints - earnedToday).coerceAtLeast(0L)
        if (remainingToday <= 0L) {
            return LoyaltyEarnDecision(false, 0L, "Daily anti-abuse earn cap ($dailyCapPoints pts) reached.")
        }
        val finalPoints = minOf(rawAward, remainingToday)
        return LoyaltyEarnDecision(true, finalPoints)
    }

    fun computeLiabilityMinor(accounts: List<LoyaltyAccountEntity>): Long =
        accounts.sumOf { acct ->
            acct.pointsBalance.coerceAtLeast(0L) * acct.minorValuePerPoint.coerceAtLeast(0L)
        }

    fun generateCouponCode(prefix: String = "UPOS"): String {
        fun chunk(len: Int) = buildString {
            repeat(len) { append(codeChars[random.nextInt(codeChars.length)]) }
        }
        return "${prefix.uppercase(Locale.US).take(6)}-${chunk(4)}-${chunk(4)}"
    }

    fun validateCoupon(
        coupon: LoyaltyCouponEntity?,
        purchaseTotalMinor: Long,
        customerId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CouponValidationResult {
        if (coupon == null) return CouponValidationResult(false, reason = "Coupon code not found.")
        if (!coupon.isActive) return CouponValidationResult(false, reason = "Coupon is inactive.")
        if (coupon.expiresEpochMs > 0L && nowEpochMs > coupon.expiresEpochMs) {
            return CouponValidationResult(false, reason = "Coupon has expired.")
        }
        if (coupon.usedCount >= coupon.maxUses) {
            return CouponValidationResult(false, reason = "Coupon redemption limit reached.")
        }
        if (coupon.restrictedCustomerId.isNotBlank() && coupon.restrictedCustomerId != customerId) {
            return CouponValidationResult(false, reason = "Coupon is assigned to another customer.")
        }
        if (purchaseTotalMinor < coupon.minSpendMinor) {
            return CouponValidationResult(false, reason = "Minimum spend requirement not met.")
        }
        val applicable = minOf(coupon.discountMinor.coerceAtLeast(0L), purchaseTotalMinor.coerceAtLeast(0L))
        return CouponValidationResult(true, discountMinor = applicable)
    }
}

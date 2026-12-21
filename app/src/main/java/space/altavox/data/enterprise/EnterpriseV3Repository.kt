package space.altavox.data.enterprise

import kotlinx.coroutines.flow.Flow
import space.altavox.data.local.CashDenominationCountEntity
import space.altavox.data.local.CustomerSubscriptionEntity
import space.altavox.data.local.EnterpriseV3Dao
import space.altavox.data.local.LoyaltyAccountEntity
import space.altavox.data.local.LoyaltyCouponEntity
import space.altavox.data.local.LoyaltyTransactionEntity
import space.altavox.data.local.RiskCaseEntity
import space.altavox.data.local.SubscriptionPlanEntity
import space.altavox.domain.enterprise.CashDenominationEngine
import space.altavox.domain.enterprise.LoyaltyRewardsEngine
import space.altavox.domain.enterprise.LoyaltyTier
import space.altavox.domain.enterprise.RiskCaseEngine
import space.altavox.domain.enterprise.RiskCaseStatus
import space.altavox.domain.enterprise.SubscriptionBillingEngine
import java.util.UUID

/**
 * Tenant-scoped Room repository for Enterprise v3.0 core capabilities:
 * Loyalty 2.0, Subscription Billing, Fraud Investigation Cases, and Cash Denomination Counts.
 */
class EnterpriseV3Repository(private val dao: EnterpriseV3Dao) {

    // ── Loyalty 2.0 ──────────────────────────────────────────────────────
    fun observeLoyaltyAccounts(businessId: String): Flow<List<LoyaltyAccountEntity>> =
        dao.observeLoyaltyAccounts(businessId)

    fun observeLoyaltyTransactions(businessId: String): Flow<List<LoyaltyTransactionEntity>> =
        dao.observeLoyaltyTransactions(businessId)

    fun observeCoupons(businessId: String): Flow<List<LoyaltyCouponEntity>> =
        dao.observeCoupons(businessId)

    suspend fun awardPointsForPurchase(
        businessId: String,
        customerId: String,
        customerName: String,
        purchaseTotalMinor: Long,
        referenceId: String,
        actorUid: String,
        actorName: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<LoyaltyTransactionEntity> {
        if (businessId.isBlank() || customerId.isBlank()) {
            return Result.failure(IllegalArgumentException("Customer is required."))
        }
        val cleanRef = referenceId.trim().ifBlank { "LOY-${UUID.randomUUID()}" }
        if (dao.countLoyaltyTxByReference(businessId, cleanRef) > 0) {
            return Result.failure(IllegalStateException("Duplicate reference '$cleanRef' blocked (anti-abuse)."))
        }
        val key = LoyaltyAccountEntity.keyFor(businessId, customerId)
        val existing = dao.getLoyaltyAccount(key) ?: LoyaltyAccountEntity(
            accountKey = key,
            businessId = businessId,
            customerId = customerId,
            customerName = customerName.trim().ifBlank { "Customer" }
        )
        val today = LoyaltyRewardsEngine.dayIso(nowEpochMs)
        val decision = LoyaltyRewardsEngine.evaluateEarn(purchaseTotalMinor, existing, todayIso = today)
        if (!decision.allowed) {
            return Result.failure(IllegalStateException(decision.rejectionReason))
        }
        val newLifetime = existing.lifetimePointsEarned + decision.pointsAwarded
        val newBalance = existing.pointsBalance + decision.pointsAwarded
        val newDaily = if (existing.lastEarnDayIso == today) {
            existing.dailyEarnedPoints + decision.pointsAwarded
        } else {
            decision.pointsAwarded
        }
        val updatedAccount = existing.copy(
            customerName = customerName.trim().ifBlank { existing.customerName },
            pointsBalance = newBalance,
            lifetimePointsEarned = newLifetime,
            tier = LoyaltyTier.forLifetimePoints(newLifetime).name,
            dailyEarnedPoints = newDaily,
            lastEarnDayIso = today,
            updatedEpochMs = nowEpochMs
        )
        val tx = LoyaltyTransactionEntity(
            id = "ltx_${UUID.randomUUID()}",
            businessId = businessId,
            customerId = customerId,
            type = "EARN",
            pointsDelta = decision.pointsAwarded,
            monetaryEquivalentMinor = decision.pointsAwarded * existing.minorValuePerPoint,
            referenceId = cleanRef,
            reason = "Purchase reward",
            actorUid = actorUid,
            actorName = actorName,
            createdEpochMs = nowEpochMs
        )
        dao.commitLoyaltyAdjustment(updatedAccount, tx)
        return Result.success(tx)
    }

    suspend fun redeemPoints(
        businessId: String,
        customerId: String,
        pointsToRedeem: Long,
        reason: String,
        referenceId: String,
        actorUid: String,
        actorName: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<LoyaltyTransactionEntity> {
        if (pointsToRedeem <= 0L) {
            return Result.failure(IllegalArgumentException("Redeem points must be greater than zero."))
        }
        val key = LoyaltyAccountEntity.keyFor(businessId, customerId)
        val existing = dao.getLoyaltyAccount(key)
            ?: return Result.failure(IllegalStateException("Loyalty account not found."))
        if (existing.pointsBalance < pointsToRedeem) {
            return Result.failure(IllegalStateException("Insufficient points balance (${existing.pointsBalance} pts)."))
        }
        val cleanRef = referenceId.trim().ifBlank { "REDEEM-${UUID.randomUUID()}" }
        if (dao.countLoyaltyTxByReference(businessId, cleanRef) > 0) {
            return Result.failure(IllegalStateException("Duplicate redemption reference blocked."))
        }
        val updatedAccount = existing.copy(
            pointsBalance = existing.pointsBalance - pointsToRedeem,
            updatedEpochMs = nowEpochMs
        )
        val tx = LoyaltyTransactionEntity(
            id = "ltx_${UUID.randomUUID()}",
            businessId = businessId,
            customerId = customerId,
            type = "REDEEM",
            pointsDelta = -pointsToRedeem,
            monetaryEquivalentMinor = pointsToRedeem * existing.minorValuePerPoint,
            referenceId = cleanRef,
            reason = reason.trim().ifBlank { "Reward redemption" },
            actorUid = actorUid,
            actorName = actorName,
            createdEpochMs = nowEpochMs
        )
        dao.commitLoyaltyAdjustment(updatedAccount, tx)
        return Result.success(tx)
    }

    suspend fun createCoupon(
        businessId: String,
        kind: String,
        discountMinor: Long,
        minSpendMinor: Long,
        maxUses: Int,
        validDays: Int,
        restrictedCustomerId: String,
        actorUid: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<LoyaltyCouponEntity> {
        if (discountMinor <= 0L) {
            return Result.failure(IllegalArgumentException("Discount value must be greater than zero."))
        }
        val code = LoyaltyRewardsEngine.generateCouponCode(
            when (kind.uppercase()) {
                "GIFT_CARD" -> "GIFT"
                "VOUCHER" -> "VCH"
                else -> "UPOS"
            }
        )
        val entity = LoyaltyCouponEntity(
            id = "cpn_${UUID.randomUUID()}",
            businessId = businessId,
            code = code,
            kind = kind.uppercase().ifBlank { "COUPON" },
            discountMinor = discountMinor,
            minSpendMinor = minSpendMinor.coerceAtLeast(0L),
            maxUses = maxUses.coerceAtLeast(1),
            restrictedCustomerId = restrictedCustomerId.trim(),
            expiresEpochMs = if (validDays > 0) nowEpochMs + (validDays * SubscriptionBillingEngine.DAY_MS) else 0L,
            isActive = true,
            createdByUid = actorUid,
            createdEpochMs = nowEpochMs
        )
        dao.insertCoupon(entity)
        return Result.success(entity)
    }

    suspend fun validateAndRedeemCoupon(
        businessId: String,
        code: String,
        purchaseTotalMinor: Long,
        customerId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<Long> {
        val coupon = dao.getCouponByCode(businessId, code.trim())
        val check = LoyaltyRewardsEngine.validateCoupon(coupon, purchaseTotalMinor, customerId, nowEpochMs)
        if (!check.valid || coupon == null) {
            return Result.failure(IllegalStateException(check.reason))
        }
        val nextUsed = coupon.usedCount + 1
        dao.updateCoupon(coupon.copy(usedCount = nextUsed, isActive = nextUsed < coupon.maxUses))
        return Result.success(check.discountMinor)
    }

    // ── Subscriptions & Recurring Billing ────────────────────────────────
    fun observeSubscriptionPlans(businessId: String): Flow<List<SubscriptionPlanEntity>> =
        dao.observeSubscriptionPlans(businessId)

    fun observeCustomerSubscriptions(businessId: String): Flow<List<CustomerSubscriptionEntity>> =
        dao.observeCustomerSubscriptions(businessId)

    suspend fun createSubscriptionPlan(
        businessId: String,
        name: String,
        billingCycle: String,
        priceMinor: Long,
        trialDays: Int,
        currency: String,
        description: String = ""
    ): Result<SubscriptionPlanEntity> {
        if (name.trim().length < 2) return Result.failure(IllegalArgumentException("Plan name is required."))
        if (priceMinor <= 0L) return Result.failure(IllegalArgumentException("Price must be greater than zero."))
        val plan = SubscriptionPlanEntity(
            id = "plan_${UUID.randomUUID()}",
            businessId = businessId,
            name = name.trim(),
            billingCycle = if (billingCycle.equals("ANNUAL", true)) "ANNUAL" else "MONTHLY",
            priceMinor = priceMinor,
            trialDays = trialDays.coerceIn(0, 90),
            currency = currency.ifBlank { "TZS" },
            description = description.trim()
        )
        dao.upsertSubscriptionPlan(plan)
        return Result.success(plan)
    }

    suspend fun enrollCustomer(
        businessId: String,
        customerId: String,
        customerName: String,
        plan: SubscriptionPlanEntity,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<CustomerSubscriptionEntity> {
        if (customerName.isBlank()) return Result.failure(IllegalArgumentException("Customer name is required."))
        val hasTrial = plan.trialDays > 0
        val nextBilling = SubscriptionBillingEngine.nextBillingEpochMs(nowEpochMs, plan.billingCycle, plan.trialDays)
        val sub = CustomerSubscriptionEntity(
            id = "sub_${UUID.randomUUID()}",
            businessId = businessId,
            customerId = customerId.ifBlank { "cust_${UUID.randomUUID()}" },
            customerName = customerName.trim(),
            planId = plan.id,
            planName = plan.name,
            billingCycle = plan.billingCycle,
            priceMinor = plan.priceMinor,
            status = if (hasTrial) "TRIAL" else "ACTIVE",
            startEpochMs = nowEpochMs,
            nextBillingEpochMs = nextBilling,
            trialEndsEpochMs = if (hasTrial) nextBilling else 0L,
            updatedEpochMs = nowEpochMs
        )
        dao.upsertCustomerSubscription(sub)
        return Result.success(sub)
    }

    suspend fun changeSubscriptionPlan(
        businessId: String,
        subscriptionId: String,
        newPlan: SubscriptionPlanEntity,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<CustomerSubscriptionEntity> {
        val current = dao.getCustomerSubscription(subscriptionId, businessId)
            ?: return Result.failure(IllegalStateException("Subscription not found."))
        val remainingDays = ((current.nextBillingEpochMs - nowEpochMs) / SubscriptionBillingEngine.DAY_MS).coerceAtLeast(0L)
        val proration = SubscriptionBillingEngine.computeProrationMinor(
            oldPriceMinor = current.priceMinor,
            newPriceMinor = newPlan.priceMinor,
            remainingDays = remainingDays,
            billingCycle = current.billingCycle
        )
        val updated = current.copy(
            planId = newPlan.id,
            planName = newPlan.name,
            billingCycle = newPlan.billingCycle,
            priceMinor = newPlan.priceMinor,
            status = "ACTIVE",
            lastProrationMinor = proration,
            updatedEpochMs = nowEpochMs
        )
        dao.upsertCustomerSubscription(updated)
        return Result.success(updated)
    }

    suspend fun recordSubscriptionPaymentFailure(
        businessId: String,
        subscriptionId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<CustomerSubscriptionEntity> {
        val current = dao.getCustomerSubscription(subscriptionId, businessId)
            ?: return Result.failure(IllegalStateException("Subscription not found."))
        val retries = current.retryCount + 1
        val nextAttempt = nowEpochMs + (SubscriptionBillingEngine.nextRetryDelayDays(retries) * SubscriptionBillingEngine.DAY_MS)
        val updated = current.copy(
            status = "PAST_DUE",
            retryCount = retries,
            nextBillingEpochMs = nextAttempt,
            updatedEpochMs = nowEpochMs
        )
        dao.upsertCustomerSubscription(updated)
        return Result.success(updated)
    }

    suspend fun cancelSubscription(
        businessId: String,
        subscriptionId: String,
        reason: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<CustomerSubscriptionEntity> {
        val current = dao.getCustomerSubscription(subscriptionId, businessId)
            ?: return Result.failure(IllegalStateException("Subscription not found."))
        val updated = current.copy(
            status = "CANCELLED",
            cancellationReason = reason.trim().ifBlank { "Cancelled by authorized staff" },
            updatedEpochMs = nowEpochMs
        )
        dao.upsertCustomerSubscription(updated)
        return Result.success(updated)
    }

    // ── Fraud & Risk Investigation Cases ─────────────────────────────────
    fun observeRiskCases(businessId: String): Flow<List<RiskCaseEntity>> =
        dao.observeRiskCases(businessId)

    suspend fun openRiskCase(
        businessId: String,
        branchId: String,
        title: String,
        category: String,
        severity: String,
        evidenceSummary: String,
        recommendedAction: String,
        affectedEntityType: String = "",
        affectedEntityId: String = "",
        createdByName: String = ""
    ): Result<RiskCaseEntity> {
        if (title.trim().length < 3) return Result.failure(IllegalArgumentException("Case title is required."))
        val now = System.currentTimeMillis()
        val entity = RiskCaseEntity(
            id = "risk_${UUID.randomUUID()}",
            businessId = businessId,
            branchId = branchId,
            title = title.trim(),
            category = category.uppercase().ifBlank { "OTHER" },
            severity = severity.uppercase().ifBlank { "MEDIUM" },
            status = RiskCaseStatus.OPEN.name,
            affectedEntityType = affectedEntityType,
            affectedEntityId = affectedEntityId,
            evidenceSummary = evidenceSummary.trim(),
            recommendedAction = recommendedAction.trim(),
            createdByName = createdByName,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertRiskCase(entity)
        return Result.success(entity)
    }

    suspend fun transitionRiskCase(
        businessId: String,
        caseId: String,
        targetStatus: RiskCaseStatus,
        reviewerUid: String,
        reviewerName: String,
        resolutionNote: String
    ): Result<RiskCaseEntity> {
        val current = dao.getRiskCase(caseId, businessId)
            ?: return Result.failure(IllegalStateException("Risk case not found."))
        val currentStatus = RiskCaseStatus.fromStored(current.status)
        val effectiveReviewer = reviewerName.trim().ifBlank { current.assignedReviewerName }
        val error = RiskCaseEngine.validateTransition(currentStatus, targetStatus, effectiveReviewer, resolutionNote)
        if (error != null) return Result.failure(IllegalStateException(error))
        val updated = current.copy(
            status = targetStatus.name,
            assignedReviewerUid = reviewerUid.ifBlank { current.assignedReviewerUid },
            assignedReviewerName = effectiveReviewer,
            resolutionNote = resolutionNote.trim().ifBlank { current.resolutionNote },
            updatedEpochMs = System.currentTimeMillis()
        )
        dao.upsertRiskCase(updated)
        return Result.success(updated)
    }

    // ── Cash Denomination Counts & Drops ─────────────────────────────────
    fun observeCashCounts(businessId: String): Flow<List<CashDenominationCountEntity>> =
        dao.observeCashCounts(businessId)

    suspend fun saveCashCount(
        businessId: String,
        branchId: String,
        drawerName: String,
        countType: String,
        currency: String,
        countsByDenomination: Map<Long, Int>,
        expectedTotalMinor: Long,
        countedByUid: String,
        countedByName: String,
        note: String
    ): Result<CashDenominationCountEntity> {
        if (drawerName.trim().isEmpty()) return Result.failure(IllegalArgumentException("Drawer name is required."))
        val calc = CashDenominationEngine.calculate(countsByDenomination, expectedTotalMinor)
        val entity = CashDenominationCountEntity(
            id = "cash_${UUID.randomUUID()}",
            businessId = businessId,
            branchId = branchId,
            drawerName = drawerName.trim(),
            countType = countType.uppercase().ifBlank { "CLOSING" },
            currency = currency.ifBlank { "TZS" },
            denominationsJson = calc.denominationsJson,
            countedTotalMinor = calc.countedTotalMinor,
            expectedTotalMinor = calc.expectedTotalMinor,
            varianceMinor = calc.varianceMinor,
            varianceSeverity = calc.severity,
            countedByUid = countedByUid,
            countedByName = countedByName,
            approvalStatus = if (calc.severity == "BALANCED") "APPROVED" else "PENDING",
            approvedByName = if (calc.severity == "BALANCED") "Auto-matched (0 variance)" else "",
            note = note.trim()
        )
        dao.upsertCashCount(entity)
        return Result.success(entity)
    }

    suspend fun reviewCashCount(
        businessId: String,
        countId: String,
        approve: Boolean,
        approverName: String,
        note: String
    ): Result<CashDenominationCountEntity> {
        val current = dao.getCashCount(countId, businessId)
            ?: return Result.failure(IllegalStateException("Cash count record not found."))
        val updated = current.copy(
            approvalStatus = if (approve) "APPROVED" else "FLAGGED",
            approvedByName = approverName.ifBlank { "Manager" },
            note = note.trim().ifBlank { current.note }
        )
        dao.upsertCashCount(updated)
        return Result.success(updated)
    }
}

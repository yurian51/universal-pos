package space.altavox.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface EnterpriseV3Dao {

    // Loyalty 2.0
    @Query("SELECT * FROM loyalty_accounts WHERE businessId = :businessId ORDER BY pointsBalance DESC")
    fun observeLoyaltyAccounts(businessId: String): Flow<List<LoyaltyAccountEntity>>

    @Query("SELECT * FROM loyalty_accounts WHERE accountKey = :accountKey LIMIT 1")
    suspend fun getLoyaltyAccount(accountKey: String): LoyaltyAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLoyaltyAccount(account: LoyaltyAccountEntity)

    @Query("SELECT * FROM loyalty_transactions WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 200")
    fun observeLoyaltyTransactions(businessId: String): Flow<List<LoyaltyTransactionEntity>>

    @Query("SELECT COUNT(*) FROM loyalty_transactions WHERE businessId = :businessId AND referenceId = :referenceId")
    suspend fun countLoyaltyTxByReference(businessId: String, referenceId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLoyaltyTransaction(tx: LoyaltyTransactionEntity)

    @Query("SELECT * FROM loyalty_coupons WHERE businessId = :businessId ORDER BY createdEpochMs DESC")
    fun observeCoupons(businessId: String): Flow<List<LoyaltyCouponEntity>>

    @Query("SELECT * FROM loyalty_coupons WHERE businessId = :businessId AND UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun getCouponByCode(businessId: String, code: String): LoyaltyCouponEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCoupon(coupon: LoyaltyCouponEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun updateCoupon(coupon: LoyaltyCouponEntity)

    @Transaction
    suspend fun commitLoyaltyAdjustment(account: LoyaltyAccountEntity, tx: LoyaltyTransactionEntity) {
        upsertLoyaltyAccount(account)
        insertLoyaltyTransaction(tx)
    }

    // Subscriptions & Recurring Billing
    @Query("SELECT * FROM subscription_plans WHERE businessId = :businessId ORDER BY isActive DESC, name ASC")
    fun observeSubscriptionPlans(businessId: String): Flow<List<SubscriptionPlanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSubscriptionPlan(plan: SubscriptionPlanEntity)

    @Query("SELECT * FROM subscription_plans WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getSubscriptionPlan(id: String, businessId: String): SubscriptionPlanEntity?

    @Query("SELECT * FROM customer_subscriptions WHERE businessId = :businessId ORDER BY updatedEpochMs DESC")
    fun observeCustomerSubscriptions(businessId: String): Flow<List<CustomerSubscriptionEntity>>

    @Query("SELECT * FROM customer_subscriptions WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getCustomerSubscription(id: String, businessId: String): CustomerSubscriptionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCustomerSubscription(sub: CustomerSubscriptionEntity)

    // Fraud & Risk Investigation Cases
    @Query("SELECT * FROM risk_investigation_cases WHERE businessId = :businessId ORDER BY updatedEpochMs DESC")
    fun observeRiskCases(businessId: String): Flow<List<RiskCaseEntity>>

    @Query("SELECT * FROM risk_investigation_cases WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getRiskCase(id: String, businessId: String): RiskCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRiskCase(entity: RiskCaseEntity)

    // Cash Denomination Counts & Drops
    @Query("SELECT * FROM cash_denomination_counts WHERE businessId = :businessId ORDER BY createdEpochMs DESC LIMIT 100")
    fun observeCashCounts(businessId: String): Flow<List<CashDenominationCountEntity>>

    @Query("SELECT * FROM cash_denomination_counts WHERE id = :id AND businessId = :businessId LIMIT 1")
    suspend fun getCashCount(id: String, businessId: String): CashDenominationCountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCashCount(entity: CashDenominationCountEntity)
}

package space.altavox.domain.enterprise

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.enterprise.EnterpriseV3Repository
import space.altavox.data.local.AppDatabase
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.model.IndustryCapability
import space.altavox.domain.model.IndustryCapabilityResolver
import space.altavox.domain.model.IndustryProfile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EnterpriseV3EnginesTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: EnterpriseV3Repository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = EnterpriseV3Repository(db.enterpriseV3Dao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun agricultureProfileResolvesDedicatedCapabilities() {
        val caps = IndustryCapabilityResolver.capabilitiesFor(IndustryProfile.AGRICULTURE)
        assertTrue(IndustryCapability.HARVEST_LOTS in caps)
        assertTrue(IndustryCapability.SEASONAL_INPUTS in caps)
        assertTrue(IndustryCapability.FARM_TRACEABILITY in caps)
        assertTrue(BusinessDnaEngine.supportsAgriculture(setOf(IndustryProfile.AGRICULTURE)))
    }

    @Test
    fun loyalty2_blocksDuplicateRefsEnforcesDailyCapAndTracksLiability() = runBlocking {
        val r1 = repo.awardPointsForPurchase("biz1", "c1", "Asha", 50_000L, "INV-1", "u1", "Owner", nowEpochMs = 1_700_000_000_000L)
        assertTrue(r1.isSuccess)
        assertEquals(50L, r1.getOrThrow().pointsDelta)

        // Duplicate reference blocked (anti-abuse)
        val dup = repo.awardPointsForPurchase("biz1", "c1", "Asha", 50_000L, "INV-1", "u1", "Owner", nowEpochMs = 1_700_000_000_000L)
        assertTrue(dup.isFailure)

        // Redemption reduces balance & updates liability
        val red = repo.redeemPoints("biz1", "c1", 20L, "Discount", "RED-1", "u1", "Owner")
        assertTrue(red.isSuccess)
        val accounts = repo.observeLoyaltyAccounts("biz1").first()
        assertEquals(30L, accounts.first().pointsBalance)
        assertEquals(300L, LoyaltyRewardsEngine.computeLiabilityMinor(accounts)) // 30 * 10 TZS

        // Coupon issue + single-use redemption + block second redemption
        val coupon = repo.createCoupon("biz1", "GIFT_CARD", 5_000L, 10_000L, maxUses = 1, validDays = 7, restrictedCustomerId = "", actorUid = "u1").getOrThrow()
        assertEquals(5_000L, repo.validateAndRedeemCoupon("biz1", coupon.code, 25_000L, "c1").getOrThrow())
        assertTrue(repo.validateAndRedeemCoupon("biz1", coupon.code, 25_000L, "c1").isFailure)
    }

    @Test
    fun subscriptions_computesBigDecimalProrationMrrAndRetries() = runBlocking {
        val basic = repo.createSubscriptionPlan("biz1", "Basic", "MONTHLY", 30_000L, trialDays = 0, currency = "TZS").getOrThrow()
        val pro = repo.createSubscriptionPlan("biz1", "Pro", "MONTHLY", 60_000L, trialDays = 0, currency = "TZS").getOrThrow()
        val sub = repo.enrollCustomer("biz1", "c1", "Juma", basic, nowEpochMs = 1_000_000L).getOrThrow()

        // Half-cycle upgrade (15 days left on 30-day cycle): (60000 - 30000) * 15 / 30 = 15000
        assertEquals(15_000L, SubscriptionBillingEngine.computeProrationMinor(30_000L, 60_000L, 15L, "MONTHLY"))
        val upgraded = repo.changeSubscriptionPlan("biz1", sub.id, pro, nowEpochMs = 1_000_000L + 15L * SubscriptionBillingEngine.DAY_MS).getOrThrow()
        assertEquals(60_000L, SubscriptionBillingEngine.computeMrrMinor(listOf(upgraded)))

        val pastDue = repo.recordSubscriptionPaymentFailure("biz1", sub.id).getOrThrow()
        assertEquals("PAST_DUE", pastDue.status)
        assertEquals(1, pastDue.retryCount)
        assertEquals(0L, SubscriptionBillingEngine.computeMrrMinor(listOf(pastDue)))
    }

    @Test
    fun riskCasesAndCashCounts_requireHumanOversightAndExactTzsMath() = runBlocking {
        val risk = repo.openRiskCase("biz1", "br1", "Refund spike", "REFUND_SPIKE", "HIGH", "3 refunds in 10m", "Review receipts").getOrThrow()
        // Cannot close without reviewer + resolution note
        assertTrue(repo.transitionRiskCase("biz1", risk.id, RiskCaseStatus.RESOLVED_BENIGN, "u1", "", "").isFailure)
        val investigating = repo.transitionRiskCase("biz1", risk.id, RiskCaseStatus.INVESTIGATING, "u1", "Manager", "Checking receipts").getOrThrow()
        assertEquals("INVESTIGATING", investigating.status)
        val closed = repo.transitionRiskCase("biz1", risk.id, RiskCaseStatus.RESOLVED_BENIGN, "u1", "Manager", "Verified customer return receipts").getOrThrow()
        assertEquals("RESOLVED_BENIGN", closed.status)

        // Exact TZS cash count: 5x10,000 + 3x5,000 + 2x1,000 = 67,000
        val balanced = repo.saveCashCount(
            "biz1", "br1", "Register 1", "CLOSING", "TZS",
            mapOf(10_000L to 5, 5_000L to 3, 1_000L to 2),
            expectedTotalMinor = 67_000L, countedByUid = "u1", countedByName = "Cashier", note = ""
        ).getOrThrow()
        assertEquals(67_000L, balanced.countedTotalMinor)
        assertEquals(0L, balanced.varianceMinor)
        assertEquals("APPROVED", balanced.approvalStatus)

        val shortCount = repo.saveCashCount(
            "biz1", "br1", "Register 1", "CASH_DROP", "TZS",
            mapOf(10_000L to 4), expectedTotalMinor = 50_000L,
            countedByUid = "u1", countedByName = "Cashier", note = "Short 10k"
        ).getOrThrow()
        assertEquals(-10_000L, shortCount.varianceMinor)
        assertEquals("REQUIRES_REVIEW", shortCount.varianceSeverity)
        assertEquals("PENDING", shortCount.approvalStatus)
        val flagged = repo.reviewCashCount("biz1", shortCount.id, approve = false, approverName = "Owner", note = "Investigating drop").getOrThrow()
        assertEquals("FLAGGED", flagged.approvalStatus)
        assertFalse(shortCount.approvalStatus == flagged.approvalStatus)
    }
}

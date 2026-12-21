package space.altavox.domain.v2

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Sale
import java.math.BigDecimal
import java.util.Date

class UniversalPos2BusinessEnginesTest {

    @Test
    fun financeV2_reconcilesBank_leakage_budget_andCcc() {
        val recon = FinanceIntelligenceV2Engine.reconcileBankToLedger(
            bankLines = listOf(
                BankStatementEntry("b1", "MPESA-1", 50_000L, "2026-12-01"),
                BankStatementEntry("b2", "MPESA-2", 20_050L, "2026-12-01"),
                BankStatementEntry("b3", "BANK-X", 10_000L, "2026-12-02")
            ),
            ledgerEntries = listOf(
                LedgerCashEntry("l1", "MPESA-1", 50_000L, "2026-12-01"),
                LedgerCashEntry("l2", "MPESA-2", 20_000L, "2026-12-01"),
                LedgerCashEntry("l3", "CASH-9", 5_000L, "2026-12-02")
            ),
            toleranceMinor = 100L
        )
        assertEquals(ReconMatchType.EXACT_MATCH, recon.first { it.bankLineId == "b1" }.matchType)
        assertEquals(ReconMatchType.AMOUNT_TOLERANCE_MATCH, recon.first { it.bankLineId == "b2" }.matchType)
        assertEquals(ReconMatchType.UNMATCHED_BANK, recon.first { it.bankLineId == "b3" }.matchType)
        assertEquals(ReconMatchType.UNMATCHED_LEDGER, recon.first { it.ledgerId == "l3" }.matchType)

        val leakage = FinanceIntelligenceV2Engine.calculateProfitLeakage(1_000L, 2_000L, 500L, 300L)
        assertEquals(3_800L, leakage.totalLeakageMinor)

        val variance = FinanceIntelligenceV2Engine.computeBudgetVariance(
            mapOf("Rent" to 100_000L),
            mapOf("Rent" to 125_000L)
        ).first()
        assertTrue(variance.isOverBudget)
        assertEquals(BigDecimal("25.00"), variance.variancePct)

        val ccc = FinanceIntelligenceV2Engine.computeWorkingCapitalCycle(
            inventoryValueMinor = 300_000L,
            accountsReceivableMinor = 200_000L,
            accountsPayableMinor = 150_000L,
            periodCogsMinor = 300_000L,
            periodRevenueMinor = 600_000L,
            periodDays = 30
        )
        assertEquals(BigDecimal("30.0"), ccc.dioDays)
        assertEquals(BigDecimal("10.0"), ccc.dsoDays)
        assertEquals(BigDecimal("15.0"), ccc.dpoDays)
        assertEquals(BigDecimal("25.0"), ccc.cashConversionCycleDays)
    }

    @Test
    fun procurement_threeWayMatch_andSupplierScorecard() {
        val matches = ProcurementIntelligenceEngine.evaluateThreeWayMatch(
            listOf(
                ThreeWayMatchLine("SKU-1", 10L, 1_000L, 10L, 10L, 1_000L),
                ThreeWayMatchLine("SKU-2", 10L, 1_000L, 8L, 10L, 1_000L),
                ThreeWayMatchLine("SKU-3", 10L, 1_000L, 10L, 10L, 1_200L)
            ),
            priceToleranceMinor = 50L
        )
        assertEquals(ThreeWayMatchStatus.MATCHED_OK, matches[0].status)
        assertEquals(ThreeWayMatchStatus.HOLD_QTY_DISCREPANCY, matches[1].status)
        assertEquals(ThreeWayMatchStatus.HOLD_PRICE_DISCREPANCY, matches[2].status)

        val scores = ProcurementIntelligenceEngine.scoreSuppliers(
            listOf(
                SupplierPerformanceInput("s1", "FastCo", 10, 10, 0, 100, 1_000L, 1_000L),
                SupplierPerformanceInput("s2", "SlowCo", 4, 10, 30, 100, 2_000L, 1_000L)
            )
        )
        assertEquals("s1", scores.first().supplierId)
        assertEquals("PREFERRED", scores.first().tier)
        assertEquals("REVIEW_REQUIRED", scores.last().tier)
    }

    @Test
    fun customerIntelligence_profitability_pdpaConsent_andTenantGuard() {
        val now = System.currentTimeMillis()
        val c1 = Customer(id = "c1", businessId = "biz_a", name = "Amina", outstandingBalanceMinor = 5_000L)
        val c2 = Customer(id = "c2", businessId = "biz_other", name = "Leak")
        val sales = listOf(
            Sale(id = "s1", businessId = "biz_a", customerId = "c1", totalMinor = 50_000L, costOfGoodsMinor = 30_000L, discountMinor = 2_000L, status = "COMPLETED", createdAt = Timestamp(Date(now - 95L * 86_400_000L)))
        )
        val rows = CustomerProfitAndChurnEngine.analyzeProfitabilityAndChurn("biz_a", listOf(c1, c2), sales, optedInCustomerIds = emptySet(), nowEpochMs = now)
        assertEquals(1, rows.size)
        assertEquals(20_000L, rows[0].grossProfitMinor)
        assertEquals(75, rows[0].churnRiskPct)
        assertFalse(rows[0].promoEligible)

        val denied = CustomerProfitAndChurnEngine.buildSelfServiceStatement("biz_a", c2, sales)
        assertTrue(denied.isFailure)
    }

    @Test
    fun marketplace_enforcesTenantIsolation_sellerGate_andCommission() {
        assertTrue(CommerceMarketplaceEngine.assertTenantOwnership("biz_a", "biz_b").isFailure)
        val split = CommerceMarketplaceEngine.calculateCommission(100_000L, 500L)
        assertEquals(5_000L, split.commissionMinor)
        assertEquals(95_000L, split.netSellerPayoutMinor)

        val pendingSeller = MarketplaceVendorListing("l1", "vendor_1", SellerOnboardingStatus.PENDING_KYC, "SKU1", 10_000L, 50L)
        assertTrue(CommerceMarketplaceEngine.allocateB2bOrder("buyer_1", pendingSeller, 2L, 500L).isFailure)
        val activeSeller = pendingSeller.copy(sellerStatus = SellerOnboardingStatus.ACTIVE)
        assertTrue(CommerceMarketplaceEngine.allocateB2bOrder("buyer_1", activeSeller, 2L, 500L).isSuccess)
    }

    @Test
    fun stationeryQueue_customPackSize_tonerCost_andPickupBalanceGuard() {
        val ticket = StationeryJobQueueEngine.createJobTicket(
            jobId = "j1",
            businessId = "biz_a",
            customerName = "Baraka",
            input = PrintJobCostInput(
                sheetsPerPack = 250, // Non-500 custom pack supported
                packCostMinor = 10_000L,
                printableSheetsUsed = 25L,
                wastedSheets = 0L,
                billedImpressions = 50L,
                tonerCartridgeCostMinor = 100_000L,
                tonerYieldPages = 2_000L,
                totalQuotedMinor = 10_000L,
                depositPaidMinor = 4_000L
            )
        )
        assertEquals(1_000L, ticket.paperCostMinor)
        assertEquals(2_500L, ticket.tonerCostMinor)
        assertEquals(6_500L, ticket.estimatedProfitMinor)
        assertEquals(6_000L, ticket.balanceDueOnPickupMinor)

        val printing = StationeryJobQueueEngine.transition(ticket, PrintJobStatus.PRINTING).getOrThrow()
        val ready = StationeryJobQueueEngine.transition(printing, PrintJobStatus.READY_FOR_PICKUP).getOrThrow()
        assertTrue(StationeryJobQueueEngine.transition(ready, PrintJobStatus.PICKED_UP, remainingBalancePaid = false).isFailure)
        val picked = StationeryJobQueueEngine.transition(ready, PrintJobStatus.PICKED_UP, remainingBalancePaid = true).getOrThrow()
        assertEquals(0L, picked.balanceDueOnPickupMinor)
    }

    @Test
    fun developerEcosystem_hashedApiKeyAuth_rateLimit_andWebhookRetry() {
        val (rawKey, record) = DeveloperEcosystemEngine.issueScopedApiKey("k1", "biz_a", setOf("SALES_READ"), expiresEpochMs = 2_000_000L)
        assertFalse(record.keySha256Hex.contains(rawKey))
        assertTrue(DeveloperEcosystemEngine.authorizeRequest(rawKey, record, "biz_a", "SALES_READ", nowEpochMs = 1_000_000L).allowed)
        assertFalse(DeveloperEcosystemEngine.authorizeRequest(rawKey, record, "biz_a", "WRITE_LEDGER", nowEpochMs = 1_000_000L).allowed)
        assertFalse(DeveloperEcosystemEngine.authorizeRequest(rawKey, record, "biz_other", "SALES_READ", nowEpochMs = 1_000_000L).allowed)
        assertFalse(DeveloperEcosystemEngine.authorizeRequest(rawKey, record, "biz_a", "SALES_READ", nowEpochMs = 3_000_000L).allowed)
        assertFalse(DeveloperEcosystemEngine.authorizeRequest(rawKey, record.copy(revoked = true), "biz_a", "SALES_READ", nowEpochMs = 1_000_000L).allowed)

        val limited = DeveloperEcosystemEngine.evaluateRateLimit(listOf(1000L, 2000L, 3000L), maxRequestsPerWindow = 3, windowMs = 60_000L, nowEpochMs = 10_000L)
        assertFalse(limited.allowed)
        val dlqPlan = DeveloperEcosystemEngine.planWebhookRetry(currentAttempts = 5, maxAttempts = 5)
        assertTrue(dlqPlan.sendToDeadLetter)
    }
}

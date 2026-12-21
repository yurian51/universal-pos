package space.altavox.domain.enterprise.v4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.data.local.ApprovalRequestEntity
import space.altavox.data.local.BusinessRuleEntity
import space.altavox.data.local.FinancialPeriodEntity
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EnterpriseV4EnginesTest {

    @Test
    fun businessRulesSupportsAndOrPriorityDryRunAndConflictDetection() {
        val condsJson = BusinessRulesEngine.encodeConditions(
            listOf(
                RuleCondition("discountPct", RuleOperator.GT, "15"),
                RuleCondition("customerTier", RuleOperator.EQ, "RETAIL")
            )
        )
        val ruleAnd = BusinessRuleEntity(
            id = "r1",
            businessId = "b1",
            name = "Discount Guard",
            scope = "SALE",
            logicMode = "ALL",
            conditionsJson = condsJson,
            actionType = "REQUIRE_APPROVAL",
            priority = 10,
            enabled = true
        )
        val ruleConflict = ruleAnd.copy(
            id = "r2",
            name = "Discount Block",
            actionType = "BLOCK_ACTION",
            priority = 20
        )

        val match = BusinessRulesEngine.evaluateRule(
            ruleAnd,
            mapOf("discountPct" to "20", "customerTier" to "retail")
        )
        assertTrue(match.matched)
        assertEquals(RuleActionType.REQUIRE_APPROVAL, match.actionType)

        val noMatch = BusinessRulesEngine.evaluateRule(
            ruleAnd,
            mapOf("discountPct" to "20", "customerTier" to "WHOLESALE")
        )
        assertFalse(noMatch.matched)

        val matchOr = BusinessRulesEngine.evaluateRule(
            ruleAnd.copy(logicMode = "ANY"),
            mapOf("discountPct" to "20", "customerTier" to "WHOLESALE")
        )
        assertTrue(matchOr.matched)

        val disabledDryRun = BusinessRulesEngine.evaluateRule(
            ruleAnd.copy(enabled = false),
            mapOf("discountPct" to "20", "customerTier" to "RETAIL"),
            ignoreEnabledForDryRun = true
        )
        assertTrue(disabledDryRun.matched)

        val conflicts = BusinessRulesEngine.detectConflicts(listOf(ruleAnd, ruleConflict))
        assertEquals(1, conflicts.size)
        assertEquals("r1", conflicts.first().ruleAId)
    }

    @Test
    fun periodLockBlocksBackdatedPostingAndRequiresAuthorizedReasonToReopen() {
        val period = FinancialPeriodEntity(
            id = "fp1",
            businessId = "b1",
            periodKey = "2026-11",
            periodType = "MONTHLY",
            startEpochMs = 1_000L,
            endExclusiveEpochMs = 2_000L,
            status = FinancialPeriodStatus.LOCKED.name
        )
        assertNotNull(PeriodCloseAndExceptionEngine.isTimestampBlockedByLock(1_500L, listOf(period)))
        assertNull(PeriodCloseAndExceptionEngine.isTimestampBlockedByLock(2_500L, listOf(period)))

        assertNotNull(
            PeriodCloseAndExceptionEngine.validatePeriodTransition(
                FinancialPeriodStatus.LOCKED, FinancialPeriodStatus.REOPENED, "Audit fix", hasReopenPermission = false
            )
        )
        assertNotNull(
            PeriodCloseAndExceptionEngine.validatePeriodTransition(
                FinancialPeriodStatus.LOCKED, FinancialPeriodStatus.REOPENED, "No", hasReopenPermission = true
            )
        )
        assertNull(
            PeriodCloseAndExceptionEngine.validatePeriodTransition(
                FinancialPeriodStatus.LOCKED, FinancialPeriodStatus.REOPENED, "Auditor journal correction", hasReopenPermission = true
            )
        )

        val (diff, status) = PeriodCloseAndExceptionEngine.classifyReconciliationStatus(50_000L, 48_500L)
        assertEquals(-1_500L, diff)
        assertEquals("DISCREPANCY", status)
    }

    @Test
    fun exceptionLifecycleValidatesRetryAndMandatoryNote() {
        assertNotNull(
            PeriodCloseAndExceptionEngine.validateExceptionTransition(
                ExceptionStatus.OPEN, ExceptionStatus.RETRYING, retryEligible = false, note = ""
            )
        )
        assertNull(
            PeriodCloseAndExceptionEngine.validateExceptionTransition(
                ExceptionStatus.OPEN, ExceptionStatus.RETRYING, retryEligible = true, note = ""
            )
        )
        assertNotNull(
            PeriodCloseAndExceptionEngine.validateExceptionTransition(
                ExceptionStatus.ACKNOWLEDGED, ExceptionStatus.RESOLVED, retryEligible = false, note = "ok"
            )
        )
        assertNull(
            PeriodCloseAndExceptionEngine.validateExceptionTransition(
                ExceptionStatus.ACKNOWLEDGED, ExceptionStatus.RESOLVED, retryEligible = false, note = "Manually posted"
            )
        )
    }

    @Test
    fun approvalEngineEnforcesFourEyesAndMultiLevelThresholds() {
        assertEquals(1, ApprovalWorkflowEngine.requiredLevelsForAmount(10_000_00L))
        assertEquals(2, ApprovalWorkflowEngine.requiredLevelsForAmount(60_000_000L))
        assertEquals(3, ApprovalWorkflowEngine.requiredLevelsForAmount(250_000_000L))

        val req = ApprovalRequestEntity(
            id = "a1",
            businessId = "b1",
            requestType = "REFUND",
            title = "Large refund",
            amountMinor = 60_000_000L,
            status = "PENDING",
            currentLevel = 1,
            requiredLevels = 2,
            requestedByUid = "u_cashier",
            requestedByName = "Amina"
        )

        // Self-approval blocked
        val selfErr = ApprovalWorkflowEngine.validateDecision(
            req, ApprovalDecision.APPROVE, "u_cashier", actorCanApprove = true, reason = "OK"
        )
        assertNotNull(selfErr)
        assertTrue(selfErr!!.contains("Separation of duties", ignoreCase = true))

        // Delegating back to requester blocked
        assertNotNull(
            ApprovalWorkflowEngine.validateDecision(
                req, ApprovalDecision.DELEGATE, "u_manager", actorCanApprove = true, reason = "Pass",
                delegateTargetUid = "u_cashier", delegateTargetName = "Amina"
            )
        )

        // Authorized peer manager allowed
        assertNull(
            ApprovalWorkflowEngine.validateDecision(
                req, ApprovalDecision.APPROVE, "u_manager", actorCanApprove = true, reason = "Verified receipt"
            )
        )
    }

    @Test
    fun recordAndFeatureIntelligenceComputesHonestCrossModuleRollups() {
        val product = Product(id = "p1", name = "A4 Ream", sellingPriceMinor = 15_000L, purchasePriceMinor = 10_000L, stockQty = 4L, minStockLevel = 5L)
        val customer = Customer(id = "c1", name = "Juma Traders", phone = "+255700000001", outstandingBalanceMinor = 30_000L)
        val sale = Sale(
            id = "s1",
            customerId = "c1",
            status = "COMPLETED",
            totalMinor = 30_000L,
            costOfGoodsMinor = 20_000L,
            items = listOf(mapOf("productId" to "p1", "qty" to 2L, "totalMinor" to 30_000L))
        )
        val po = PurchaseOrder(id = "po1", items = listOf(mapOf("productId" to "p1", "qty" to 10L)))
        val mov = StockMovement(id = "m1", productId = "p1", quantityDelta = -2L)

        val pSummary = RecordAndFeatureIntelligenceEngine.summarizeProductLinks(product, listOf(sale), listOf(po), listOf(mov))
        assertEquals(1, pSummary.linkedSalesCount)
        assertEquals(30_000L, pSummary.linkedSalesRevenueMinor)
        assertEquals(10_000L, pSummary.estimatedGrossProfitMinor)
        assertEquals(1, pSummary.linkedPurchasesCount)
        assertEquals(1, pSummary.linkedStockMovementsCount)

        val cSummary = RecordAndFeatureIntelligenceEngine.summarizeCustomerLinks(customer, listOf(sale))
        assertEquals(1, cSummary.linkedSalesCount)
        assertEquals(30_000L, cSummary.linkedSalesRevenueMinor)
        assertEquals(10_000L, cSummary.estimatedGrossProfitMinor)

        val health = RecordAndFeatureIntelligenceEngine.buildFeatureIntelligence(
            business = Business(id = "b1", name = "Duka", industryProfiles = listOf("STATIONERY")),
            products = listOf(product),
            sales = listOf(sale),
            customers = listOf(customer),
            expenses = emptyList(),
            activeRulesCount = 2,
            ruleConflictsCount = 1,
            openExceptionsCount = 1,
            criticalExceptionsCount = 1,
            pendingApprovalsCount = 0,
            lockedPeriodsCount = 1,
            integrityCriticalCount = 0,
            integrityWarningCount = 0
        )
        assertEquals(3, health.totalRecordsScanned)
        assertEquals("ATTENTION", health.modules.first { it.moduleName == "Business Rules Engine" }.status)
        assertEquals("NEEDS_REVIEW", health.modules.first { it.moduleName == "Exception Management" }.status)
    }
}

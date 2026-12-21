package space.altavox.domain.v2

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import java.util.Date

class UniversalPos2CoreGovernanceTest {

    @Test
    fun aiBriefing_redactsProfitForCashier_andIsolatesTenantRecords() {
        val now = System.currentTimeMillis()
        val sales = listOf(
            Sale(id = "s1", businessId = "biz_a", receiptNumber = "INV-1", totalMinor = 10_000L, costOfGoodsMinor = 6_000L, status = "COMPLETED", createdAt = Timestamp(Date(now))),
            Sale(id = "s2", businessId = "biz_other", receiptNumber = "INV-X", totalMinor = 999_000L, costOfGoodsMinor = 100_000L, status = "COMPLETED", createdAt = Timestamp(Date(now)))
        )
        val expenses = listOf(Expense(id = "e1", businessId = "biz_a", amountMinor = 1_500L))
        val suppliers = listOf(Supplier(id = "sup1", businessId = "biz_a", name = "Vendor A", outstandingBalanceMinor = 5_000L))

        val cashierBrief = AiGovernanceAndBriefingEngine.buildScopedBriefing(
            activeBusinessId = "biz_a",
            currency = "TZS",
            grantedPermissions = setOf(PosPermission.CREATE_SALES),
            isOwnerOrAdmin = false,
            sales = sales,
            expenses = expenses,
            products = emptyList(),
            customers = emptyList(),
            suppliers = suppliers,
            purchases = emptyList(),
            branches = emptyList(),
            nowEpochMs = now
        )
        assertFalse(cashierBrief.canViewFinancialProfit)
        assertTrue("PROFIT_AND_EXPENSES" in cashierBrief.redactedSections)
        assertTrue("SUPPLIER_PAYABLES" in cashierBrief.redactedSections)
        assertFalse(cashierBrief.groundedContextForAi.contains("999,000"))
        assertFalse(cashierBrief.groundedContextForAi.contains("Net Profit"))
        assertTrue(cashierBrief.citations.any { it.basis == AiClaimBasis.ACTUAL_FACT && it.metricKey == "NET_REVENUE" })
        assertTrue(cashierBrief.uncertainties.any { it.code == "LOW_HISTORY_FORECAST" })

        val ownerBrief = AiGovernanceAndBriefingEngine.buildScopedBriefing(
            activeBusinessId = "biz_a",
            currency = "TZS",
            grantedPermissions = emptySet(),
            isOwnerOrAdmin = true,
            sales = sales,
            expenses = expenses,
            products = emptyList(),
            customers = emptyList(),
            suppliers = suppliers,
            purchases = emptyList(),
            branches = emptyList(),
            nowEpochMs = now
        )
        assertTrue(ownerBrief.canViewFinancialProfit)
        assertTrue(ownerBrief.citations.any { it.metricKey == "NET_PROFIT" })
        assertTrue(ownerBrief.citations.any { it.metricKey == "SUPPLIER_AP" })
    }

    @Test
    fun aiProposal_requiresHumanPermissionToApprove() {
        val proposal = AiGovernanceAndBriefingEngine.createReadOnlyProposal(
            businessId = "biz_a",
            requestedByUid = "u_cashier",
            targetDomain = "PROCUREMENT",
            summary = "Draft PO for low-stock A4 paper",
            requiredPermission = PosPermission.MANAGE_INVENTORY,
            sourceRefs = listOf("SKU-A4")
        )
        assertEquals(AiActionProposalStatus.PROPOSED_READ_ONLY, proposal.status)

        val denied = AiGovernanceAndBriefingEngine.decideProposal(
            proposal = proposal,
            approverUid = "u_cashier",
            approverPermissions = setOf(PosPermission.CREATE_SALES),
            isOwnerOrAdmin = false,
            approve = true
        )
        assertTrue(denied.isFailure)

        val approved = AiGovernanceAndBriefingEngine.decideProposal(
            proposal = proposal,
            approverUid = "u_mgr",
            approverPermissions = setOf(PosPermission.MANAGE_INVENTORY),
            isOwnerOrAdmin = false,
            approve = true
        )
        assertTrue(approved.isSuccess)
        assertEquals(AiActionProposalStatus.APPROVED_BY_HUMAN, approved.getOrThrow().status)
    }

    @Test
    fun shield2_suppressesLowSampleFalsePositives_andNeverAutoBlocks() {
        val smallSales = listOf(
            Sale(id = "s1", businessId = "biz_a", totalMinor = 5_000L, discountMinor = 3_000L, status = "COMPLETED", cashierUid = "c1")
        )
        val res = ShieldRiskAndDeviceEngine.assessStaffAndTransactionRisk("biz_a", smallSales, emptyList())
        assertEquals(ShieldConfidence.LOW_SAMPLE_SUPPRESSED, res.confidence)
        assertTrue(res.score0To100 <= 45)
        assertFalse(res.autoBlockAllowed)
    }

    @Test
    fun shield2_deviceFleet_blocksRevokedAndFlagsStaleHeartbeat() {
        val now = 1_000_000_000L
        val devices = listOf(
            ManagedPosDevice("d1", "biz_a", "b1", "Counter 1", 4, DeviceApprovalStatus.REVOKED, now),
            ManagedPosDevice("d2", "biz_a", "b1", "Counter 2", 4, DeviceApprovalStatus.APPROVED, now - (30L * 3_600_000L), printerReady = false),
            ManagedPosDevice("d3", "biz_other", "b9", "Other", 4, DeviceApprovalStatus.APPROVED, now)
        )
        val out = ShieldRiskAndDeviceEngine.evaluateDeviceFleet("biz_a", devices, minRecommendedVersionCode = 4, nowEpochMs = now)
        assertEquals(2, out.size)
        assertFalse(out.first { it.deviceId == "d1" }.accessAllowed)
        assertEquals(0, out.first { it.deviceId == "d1" }.healthScore0To100)
        assertTrue(out.first { it.deviceId == "d2" }.accessAllowed)
        assertTrue(out.first { it.deviceId == "d2" }.issues.any { it.contains("24h") })
        assertTrue(out.first { it.deviceId == "d2" }.issues.any { it.contains("printer", ignoreCase = true) })
    }

    @Test
    fun flowWorkflow_enforcesIdempotency_dlq_andManualReplay() {
        val wf = FlowWorkflowDefinition("wf1", "biz_a", 2, "Low Stock Alert", "LOW_STOCK", 1L, "ALERT_ONLY", maxRetries = 2)
        val seen = mutableSetOf<String>()
        val first = FlowWorkflowEngine.execute(wf, FlowTriggerContext("evt1", "biz_a", "LOW_STOCK", 5L), seen, actionSucceeded = true)
        assertEquals(FlowExecutionStatus.COMPLETED, first.status)
        val dup = FlowWorkflowEngine.execute(wf, FlowTriggerContext("evt1", "biz_a", "LOW_STOCK", 5L), seen, actionSucceeded = true)
        assertEquals(FlowExecutionStatus.DUPLICATE_SKIPPED, dup.status)

        val fail1 = FlowWorkflowEngine.execute(wf, FlowTriggerContext("evt2", "biz_a", "LOW_STOCK", 5L), seen, actionSucceeded = false, errorMessage = "offline")
        assertEquals(FlowExecutionStatus.RETRY_SCHEDULED, fail1.status)
        val dlq = FlowWorkflowEngine.recordRetryOutcome(fail1, maxRetries = 2, succeeded = false, seenIdempotencyKeys = seen)
        assertEquals(FlowExecutionStatus.DEAD_LETTER, dlq.status)
        val replayed = FlowWorkflowEngine.replayDeadLetter(dlq, seen)
        assertEquals(FlowExecutionStatus.COMPLETED, replayed.status)
        val replayDup = FlowWorkflowEngine.replayDeadLetter(dlq, seen)
        assertEquals(FlowExecutionStatus.DUPLICATE_SKIPPED, replayDup.status)
    }
}

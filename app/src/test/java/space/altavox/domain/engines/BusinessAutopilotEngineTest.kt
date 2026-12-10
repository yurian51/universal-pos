package space.altavox.domain.engines

import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.domain.model.RiskAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BusinessAutopilotEngineTest {
    @Test
    fun ranksOpenRiskBeforeRestockAndProvidesReviewEvidence() {
        val recommendations = BusinessAutopilotEngine.buildRecommendations(
            riskAlerts = listOf(
                RiskAlert(
                    id = "cash-1",
                    category = "CASH_VARIANCE",
                    severity = "CRITICAL",
                    title = "Cash variance",
                    explanation = "The drawer did not reconcile.",
                    evidenceSummary = "Expected 10,000; counted 8,000",
                    estimatedImpactMinor = 2_000L
                ),
                RiskAlert(
                    id = "resolved",
                    category = "CASH_VARIANCE",
                    severity = "CRITICAL",
                    status = "RESOLVED",
                    title = "Resolved variance"
                )
            ),
            replenishment = listOf(sampleRestock())
        )

        assertEquals(2, recommendations.size)
        assertEquals("risk:cash-1", recommendations.first().id)
        assertEquals("PROFIT_PROTECTION", recommendations.first().route)
        assertEquals("Expected 10,000; counted 8,000", recommendations.first().evidence)
        assertEquals(AutopilotActionKind.REVIEW_RISK, recommendations.first().actionKind)
    }

    @Test
    fun persistedResolvedAlertSuppressesDuplicateCurrentEvaluation() {
        val recommendations = BusinessAutopilotEngine.buildRecommendations(
            riskAlerts = listOf(
                RiskAlert(id = "cash-1", status = "RESOLVED"),
                RiskAlert(id = "cash-1", status = "OPEN", severity = "CRITICAL")
            ),
            replenishment = listOf(sampleRestock())
        )

        assertEquals(1, recommendations.size)
        assertEquals("restock:product-1", recommendations.single().id)
    }

    @Test
    fun limitsRecommendationsAndUsesDeterministicPriorityOrdering() {
        val recommendations = BusinessAutopilotEngine.buildRecommendations(
            riskAlerts = listOf(
                RiskAlert(id = "warning", severity = "WARNING", category = "UNRECONCILED_PAYMENT"),
                RiskAlert(id = "critical", severity = "CRITICAL", category = "CASH_VARIANCE")
            ),
            replenishment = listOf(sampleRestock().copy(urgency = "HIGH")),
            limit = 2
        )

        assertEquals(2, recommendations.size)
        assertEquals("risk:critical", recommendations[0].id)
        assertEquals("risk:warning", recommendations[1].id)
    }

    @Test
    fun returnsNoRecommendationsForNonPositiveLimit() {
        assertTrue(
            BusinessAutopilotEngine.buildRecommendations(
                riskAlerts = listOf(RiskAlert(id = "alert")),
                replenishment = listOf(sampleRestock()),
                limit = 0
            ).isEmpty()
        )
    }

    @Test
    fun missingPurchaseCostRequestsReviewInsteadOfSuggestingAnOrderConfirmation() {
        val recommendation = BusinessAutopilotEngine.buildRecommendations(
            riskAlerts = emptyList(),
            replenishment = listOf(
                sampleRestock().copy(estimatedUnitCostMinor = 0L, estimatedTotalCostMinor = 0L)
            )
        ).single()

        assertTrue(recommendation.nextStep.contains("verified purchase cost"))
        assertTrue(recommendation.nextStepSw.contains("gharama sahihi"))
    }

    private fun sampleRestock() = ReplenishmentRecommendation(
        productId = "product-1",
        productName = "Maji",
        sku = "WTR-01",
        branchId = "branch-1",
        branchName = "Main",
        currentStock = 2L,
        minStockLevel = 5L,
        avgDailySales = 1.0,
        daysOfCover = 2.0,
        safetyStock = 3L,
        suggestedOrderQty = 12L,
        estimatedUnitCostMinor = 500L,
        estimatedTotalCostMinor = 6_000L,
        recommendedSupplierId = "supplier-1",
        recommendedSupplierName = "Supplier",
        urgency = "CRITICAL",
        rationale = "Stock is below safety level.",
        observedSoldUnits30d = 30L
    )
}

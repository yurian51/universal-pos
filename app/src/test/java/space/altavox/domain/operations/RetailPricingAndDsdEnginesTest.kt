package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetailPricingAndDsdEnginesTest {
    @Test
    fun casePricingComputesOptimalMixedPackAndSavings() {
        val mix = CaseUnitPricingEngine.calculateOptimalMix(
            totalUnits = 50,
            config = CasePricingConfig(
                unitsPerCase = 24,
                singleUnitPriceMinor = 1500L,
                casePriceMinor = 32000L,
                unitDepositMinor = 300L,
                caseDepositMinor = 5000L
            )
        )
        assertEquals(2, mix.fullCases)
        assertEquals(2, mix.looseUnits)
        assertEquals(67000L, mix.goodsSubtotalMinor)
        assertEquals(10600L, mix.depositSubtotalMinor)
        assertEquals(77600L, mix.grandTotalMinor)
        assertEquals(8000L, mix.savingsVsSingleMinor)
    }

    @Test
    fun dsdReceivingTracksDamagesVarianceAndAllowances() {
        assertTrue(DsdReceivingEngine.settleDelivery(emptyList()).lines.isEmpty())
        val summary = DsdReceivingEngine.settleDelivery(
            listOf(
                DsdLineInput("BEV-01", orderedQty = 20, deliveredQty = 20, damagedQty = 2, invoiceUnitCostMinor = 1000L, offInvoiceAllowancePerUnitMinor = 100L, flatPromoAllowanceMinor = 500L),
                DsdLineInput("SNK-02", orderedQty = 10, deliveredQty = 10, damagedQty = 0, invoiceUnitCostMinor = 500L)
            )
        )
        assertEquals(18, summary.lines[0].acceptedQty)
        assertEquals(-2, summary.lines[0].varianceQty)
        assertEquals(15700L, summary.lines[0].netPayableMinor)
        assertTrue(summary.lines[0].hasDiscrepancy)
        assertFalse(summary.lines[1].hasDiscrepancy)
        assertEquals(1, summary.discrepancyCount)
        assertEquals(20700L, summary.netPayableMinor)
    }

    @Test
    fun saasTierBillingEvaluatesConfigurableBrackets() {
        val brackets = listOf(
            BillingBracket("Starter", 5_000_000L, 0L),
            BillingBracket("Growth", 25_000_000L, 25_000L),
            BillingBracket("Enterprise", null, 75_000L)
        )
        val q1 = SaasTierBillingEngine.evaluateQuote(3_200_000L, brackets)
        assertEquals("Starter", q1.tierName)
        assertTrue(q1.isFreeStarter)
        assertEquals(1_800_000L, q1.remainingHeadroomMinor)

        val q2 = SaasTierBillingEngine.evaluateQuote(40_000_000L, brackets)
        assertEquals("Enterprise", q2.tierName)
        assertFalse(q2.isFreeStarter)
        assertEquals(null, q2.remainingHeadroomMinor)
    }
}

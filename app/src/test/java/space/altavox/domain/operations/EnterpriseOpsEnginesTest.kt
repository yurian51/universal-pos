package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnterpriseOpsEnginesTest {
    @Test
    fun hospitalityReservationAndServiceCharge() {
        val existing = listOf(TableReservation("r1", "t1", "Asha", 4, 1000L, 90L))
        assertTrue(HospitalityServiceEngine.canSeatReservation(existing, TableReservation("r2", "t1", "Juma", 2, 1045L, 60L), 4).isFailure)
        assertTrue(HospitalityServiceEngine.canSeatReservation(existing, TableReservation("r3", "t1", "Juma", 6, 1200L, 60L), 4).isFailure)
        assertTrue(HospitalityServiceEngine.canSeatReservation(existing, TableReservation("r4", "t1", "Juma", 4, 1090L, 60L), 4).isSuccess)

        val (sc, scTax) = HospitalityServiceEngine.calculateServiceCharge(100_000L, serviceChargeBps = 1000, taxRateBps = 1800)
        assertEquals(10_000L, sc)
        assertEquals(1_800L, scTax)
    }

    @Test
    fun franchiseConsolidationEliminatesIntercompanyTransfers() {
        val summary = FranchiseConsolidationEngine.consolidate(
            listOf(
                BranchFinancialInput("br_1", grossSalesMinor = 1_200_000L, intercompanyTransferRevenueMinor = 200_000L, royaltyRateBps = 500, marketingFundBps = 100),
                BranchFinancialInput("br_2", grossSalesMinor = 500_000L, intercompanyTransferRevenueMinor = 0L, royaltyRateBps = 500, marketingFundBps = 100)
            )
        )
        assertEquals(1_700_000L, summary.grossBeforeEliminationMinor)
        assertEquals(200_000L, summary.intercompanyEliminatedMinor)
        assertEquals(1_500_000L, summary.consolidatedExternalRevenueMinor)
        assertEquals(90_000L, summary.totalRoyaltyDueMinor)
    }

    @Test
    fun selfCheckoutBlocksRestrictedItemsAndLimits() {
        val ok = SelfCheckoutPolicyEngine.evaluateCart(listOf(SelfCheckoutCartLine("SKU-1", 2, 10_000L)))
        assertTrue(ok.allowedUnattended)

        val blocked = SelfCheckoutPolicyEngine.evaluateCart(
            listOf(SelfCheckoutCartLine("RX-1", 1, 20_000L, requiresPrescription = true))
        )
        assertFalse(blocked.allowedUnattended)
        assertTrue(blocked.staffApprovalReasons.any { it.contains("prescription", ignoreCase = true) })
    }

    @Test
    fun configurablePayrollCalculatesProgressiveBrackets() {
        val brackets = listOf(
            PayeBracket(270_000L, 0),
            PayeBracket(520_000L, 800),
            PayeBracket(null, 2000)
        )
        val res = ConfigurablePayrollEngine.calculate(
            grossPayMinor = 1_000_000L,
            employeePensionBps = 1000, // 10%
            employerPensionBps = 1000,
            payeBrackets = brackets
        )
        assertEquals(100_000L, res.employeePensionMinor)
        assertEquals(900_000L, res.taxablePayMinor)
        // 0..270k = 0; 270k..520k (250k @ 8%) = 20,000; 520k..900k (380k @ 20%) = 76,000 -> total 96,000
        assertEquals(96_000L, res.payeTaxMinor)
        assertEquals(804_000L, res.netPayMinor)
    }
}

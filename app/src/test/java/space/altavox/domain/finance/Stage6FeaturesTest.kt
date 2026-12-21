package space.altavox.domain.finance

import space.altavox.domain.model.CoreRolePreset
import space.altavox.domain.model.PosRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class Stage6FeaturesTest {

    @Test
    fun accountingEngine_partyTransferLoanAndTaxedExpenseJournalsBalance() {
        val pt = AccountingEngine.buildPartyTransferJournal(
            transferId = "pt_1",
            transferNumber = "PT-0001",
            fromPartyType = "CUSTOMER",
            fromPartyName = "Asha",
            toPartyType = "SUPPLIER",
            toPartyName = "Kilima",
            amountMinor = 25000L
        )
        assertEquals(25000L, pt.totalDebitMinor)
        assertEquals(25000L, pt.totalCreditMinor)

        val ptSameSide = AccountingEngine.buildPartyTransferJournal(
            transferId = "pt_2",
            transferNumber = "PT-0002",
            fromPartyType = "CUSTOMER",
            fromPartyName = "Asha",
            toPartyType = "CUSTOMER",
            toPartyName = "Juma",
            amountMinor = 10000L
        )
        assertEquals(10000L, ptSameSide.totalDebitMinor)
        assertEquals(10000L, ptSameSide.totalCreditMinor)

        val loanTaken = AccountingEngine.buildLoanRepaymentJournal(
            repaymentId = "lr_1",
            lenderName = "NMB Bank",
            principalPaidMinor = 40000L,
            interestPaidMinor = 5000L,
            paymentMethod = "BANK"
        )
        assertEquals(45000L, loanTaken.totalDebitMinor)
        assertEquals(45000L, loanTaken.totalCreditMinor)

        val loanGiven = AccountingEngine.buildLoanGivenRepaymentJournal(
            repaymentId = "lgr_1",
            borrowerName = "Staff Ally",
            principalCollectedMinor = 15000L,
            interestCollectedMinor = 1200L,
            paymentMethod = "CASH"
        )
        assertEquals(16200L, loanGiven.totalDebitMinor)
        assertEquals(16200L, loanGiven.totalCreditMinor)

        val taxedExp = AccountingEngine.buildExpenseWithTaxJournal(
            expenseId = "ex_tax_1",
            title = "Internet Fiber",
            amountMinor = 11800L,
            taxMinor = 1800L,
            paymentMethod = "BANK"
        )
        assertEquals(11800L, taxedExp.totalDebitMinor)
        assertEquals(11800L, taxedExp.totalCreditMinor)
        assertEquals(10000L, (taxedExp.lines.first { it["accountCode"] == "6000" }["debitMinor"] as Number).toLong())
        assertEquals(1800L, (taxedExp.lines.first { it["accountCode"] == "1400" }["debitMinor"] as Number).toLong())
    }

    @Test
    fun coreRolePreset_mapsAllEnterpriseRolesToFourPresets() {
        assertEquals(CoreRolePreset.ADMIN, CoreRolePreset.fromPosRole(PosRole.BUSINESS_OWNER))
        assertEquals(CoreRolePreset.ADMIN, CoreRolePreset.fromPosRole(PosRole.ADMIN))
        assertEquals(CoreRolePreset.ADMIN, CoreRolePreset.fromPosRole(PosRole.MANAGER))
        assertEquals(CoreRolePreset.ACCOUNTANT, CoreRolePreset.fromPosRole(PosRole.ACCOUNTANT))
        assertEquals(CoreRolePreset.ACCOUNTANT, CoreRolePreset.fromPosRole(PosRole.FINANCE_MANAGER))
        assertEquals(CoreRolePreset.CASHIER, CoreRolePreset.fromPosRole(PosRole.CASHIER))
        assertEquals(CoreRolePreset.CASHIER, CoreRolePreset.fromPosRole(PosRole.INVENTORY_MANAGER))
        assertEquals(CoreRolePreset.VIEWER, CoreRolePreset.fromPosRole(PosRole.AUDITOR))
        assertEquals(CoreRolePreset.ACCOUNTANT, CoreRolePreset.fromPosRole(PosRole.COMPLIANCE_OFFICER))
        assertEquals(CoreRolePreset.CASHIER, CoreRolePreset.fromPosRole(PosRole.VERIFICATION_AGENT))
        assertEquals(CoreRolePreset.VIEWER, CoreRolePreset.fromPosRole(null))
        assertEquals(18, PosRole.entries.size)
        assertEquals(4, CoreRolePreset.entries.size)
    }

    @Test
    fun loanEmiEngine_generatesExactAmortizationForZeroAndNonZeroInterest() {
        val zeroSchedule = LoanEmiEngine.generateSchedule(
            principalMinor = 120000L,
            annualInterestBps = 0L,
            tenureMonths = 6,
            startDateIso = "2026-01-01"
        )
        assertEquals(6, zeroSchedule.size)
        assertEquals(120000L, zeroSchedule.sumOf { it.principalMinor })
        assertEquals(0L, zeroSchedule.last().closingBalanceMinor)

        val interestSchedule = LoanEmiEngine.generateSchedule(
            principalMinor = 1000000L,
            annualInterestBps = 1200L,
            tenureMonths = 12,
            startDateIso = "2026-01-01"
        )
        assertEquals(12, interestSchedule.size)
        assertEquals(1000000L, interestSchedule.sumOf { it.principalMinor })
        assertTrue(interestSchedule.sumOf { it.interestMinor } > 0L)
        assertEquals(0L, interestSchedule.last().closingBalanceMinor)
    }

    @Test
    fun loanEmiEngine_rejectsInvalidTenureAndStartDate() {
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiEngine.generateSchedule(10000L, 0L, 0, "2026-01-01")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiEngine.generateSchedule(10000L, 0L, 361, "2026-01-01")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiEngine.generateSchedule(10000L, 0L, 12, "not-a-date")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LoanEmiEngine.generateSchedule(10000L, 0L, 12, "2026-02-30")
        }
    }

    @Test
    fun posCalculator_handlesAdditionalChargesRoundOffAndSecondaryUnitStock() {
        val item = CartItem(
            productId = "p1",
            name = "Sugar 50kg",
            sku = "SUG-50",
            unit = "Bag",
            qty = 1L,
            availableStock = 10L,
            unitCostMinor = 8000L,
            unitPriceMinor = 10040L,
            taxRateBps = 0L
        )
        val totals = PosCalculator.calculateSaleTotals(
            items = listOf(item),
            additionalChargeMinor = 500L,
            additionalChargeLabel = "Delivery",
            roundOffStep = 100L
        )
        // 10040 + 500 = 10540 -> rounded to nearest 100 is 10500 (roundOff = -40)
        assertEquals(500L, totals.additionalChargeMinor)
        assertEquals("Delivery", totals.additionalChargeLabel)
        assertEquals(-40L, totals.roundOffMinor)
        assertEquals(10500L, totals.totalMinor)

        // 5 boxes x 12 pcs + 2 loose pcs = 62 pcs; deduct 15 pcs -> 47 pcs = 3 boxes, 11 loose pcs
        val deduction = PosCalculator.calculateSecondaryStockDeduction(
            currentPrimaryQty = 5L,
            currentRemainder = 2L,
            factor = 12L,
            deductSecondaryQty = 15L
        )
        when (deduction) {
            is SecondaryStockDeductionResult.Ok -> {
                assertEquals(3L, deduction.newPrimaryQty)
                assertEquals(11L, deduction.newSecondaryRemainder)
            }
            else -> throw AssertionError("Expected a successful stock deduction, got $deduction")
        }

        val insufficient = PosCalculator.calculateSecondaryStockDeduction(
            currentPrimaryQty = 1L,
            currentRemainder = 1L,
            factor = 12L,
            deductSecondaryQty = 14L
        )
        assertTrue(insufficient is SecondaryStockDeductionResult.InsufficientStock)
        assertEquals(13L, (insufficient as SecondaryStockDeductionResult.InsufficientStock).availableSecondaryQty)

        val invalid = PosCalculator.calculateSecondaryStockDeduction(
            currentPrimaryQty = 1L,
            currentRemainder = 12L,
            factor = 12L,
            deductSecondaryQty = 1L
        )
        assertTrue(invalid is SecondaryStockDeductionResult.InvalidInput)
    }
}

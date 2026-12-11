package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.BankTransaction
import java.time.LocalDate

class Step4WorkflowHardeningTest {

    @Test
    fun `assessCheckoutCredit detects overdue invoices and limit overshoot`() {
        val today = LocalDate.of(2026, 12, 3)
        val openBills = listOf(
            OpenBill(
                partyId = "cust_1",
                partyName = "Juma Retailers",
                reference = "INV-1001",
                dueDateIso = "2026-11-25",
                balanceMinor = 50_000L
            ),
            OpenBill(
                partyId = "cust_1",
                partyName = "Juma Retailers",
                reference = "INV-1002",
                dueDateIso = "2026-12-10",
                balanceMinor = 25_000L
            )
        )
        val assessment = CreditControlEngine.assessCheckoutCredit(
            customerId = "cust_1",
            creditLimitMinor = 100_000L,
            outstandingMinor = 75_000L,
            newCreditChargeMinor = 40_000L,
            customerOpenSales = openBills,
            today = today
        )
        assertEquals(15_000L, assessment.limitExceededByMinor)
        assertEquals(1, assessment.overdueInvoiceCount)
        assertEquals(50_000L, assessment.overdueBalanceMinor)
        assertTrue(assessment.requiresManagerOverride)

        // Cash sale with zero credit does not trigger override
        val cashAssessment = CreditControlEngine.assessCheckoutCredit(
            customerId = "cust_1",
            creditLimitMinor = 100_000L,
            outstandingMinor = 75_000L,
            newCreditChargeMinor = 0L,
            customerOpenSales = openBills,
            today = today
        )
        assertFalse(cashAssessment.requiresManagerOverride)
    }

    @Test
    fun `opening receivable consumes credit limit before new credit sale`() {
        val assessment = CreditControlEngine.assessCheckoutCredit(
            customerId = "cust_legacy",
            creditLimitMinor = 10_000L,
            outstandingMinor = 10_000L,
            newCreditChargeMinor = 1L,
            customerOpenSales = emptyList()
        )

        assertEquals(0L, assessment.remainingLimitMinor)
        assertEquals(1L, assessment.limitExceededByMinor)
        assertTrue(assessment.requiresManagerOverride)
    }

    @Test
    fun `planPartialGrn splits multi-batch receiving and blocks FAILED QC`() {
        val initialItems = listOf(
            mapOf("productId" to "p1", "productName" to "Sugar", "orderedQty" to 20L, "receivedQty" to 0L, "unitCostMinor" to 3_000L),
            mapOf("productId" to "p2", "productName" to "Rice", "orderedQty" to 10L, "receivedQty" to 0L, "unitCostMinor" to 5_000L)
        )
        // Batch 1: receive 10 Sugar + 4 Rice (value = 30k + 20k = 50k), prepaid deposit = 20k -> AP adds 30k
        val batch1 = AccountingEngine.planPartialGrn(
            existingItems = initialItems,
            requestedReceiveQtyByProduct = mapOf("p1" to 10L, "p2" to 4L),
            totalCostMinor = 110_000L,
            paidAmountMinor = 20_000L,
            qcStatus = "PASSED"
        )
        assertEquals("PARTIAL", batch1.nextStatus)
        assertFalse(batch1.allReceived)
        assertEquals(50_000L, batch1.newlyReceivedValueMinor)
        assertEquals(20_000L, batch1.prepaidOffsetUsedMinor)
        assertEquals(30_000L, batch1.supplierPayableAddMinor)

        // QC Failed blocks any inventory delta even when qty requested
        val failedQc = AccountingEngine.planPartialGrn(
            existingItems = batch1.updatedItems,
            requestedReceiveQtyByProduct = mapOf("p1" to 10L, "p2" to 6L),
            totalCostMinor = 110_000L,
            paidAmountMinor = 20_000L,
            qcStatus = "FAILED"
        )
        assertTrue(failedQc.receivedDeltaByProduct.isEmpty())
        assertEquals(0L, failedQc.newlyReceivedValueMinor)
        assertEquals("PARTIAL", failedQc.nextStatus)

        // Batch 2 completes remaining 10 Sugar + 6 Rice (value = 30k + 30k = 60k)
        val batch2 = AccountingEngine.planPartialGrn(
            existingItems = batch1.updatedItems,
            requestedReceiveQtyByProduct = mapOf("p1" to 10L, "p2" to 6L),
            totalCostMinor = 110_000L,
            paidAmountMinor = 20_000L,
            qcStatus = "PASSED"
        )
        assertEquals("RECEIVED", batch2.nextStatus)
        assertTrue(batch2.allReceived)
        assertEquals(60_000L, batch2.newlyReceivedValueMinor)
        assertEquals(0L, batch2.prepaidOffsetUsedMinor)
        assertEquals(60_000L, batch2.supplierPayableAddMinor)
    }

    @Test
    fun `summarizeBankReconciliation matches statement balance using unreconciled timing items`() {
        val txs = listOf(
            BankTransaction(id = "1", type = "DEPOSIT", amountMinor = 100_000L, reconciled = true),
            BankTransaction(id = "2", type = "DEPOSIT", amountMinor = 40_000L, reconciled = false), // transit deposit
            BankTransaction(id = "3", type = "WITHDRAWAL", amountMinor = 15_000L, reconciled = false) // unpresented cheque
        )
        // Book balance = 125_000; expected statement = 125_000 - 40_000 + 15_000 = 100_000
        val matched = AccountingEngine.summarizeBankReconciliation(
            bookBalanceMinor = 125_000L,
            statementBalanceMinor = 100_000L,
            transactions = txs
        )
        assertEquals(100_000L, matched.expectedStatementBalanceMinor)
        assertEquals(0L, matched.differenceMinor)
        assertTrue(matched.isMatched)

        val unmatched = AccountingEngine.summarizeBankReconciliation(
            bookBalanceMinor = 125_000L,
            statementBalanceMinor = 98_000L,
            transactions = txs
        )
        assertEquals(-2_000L, unmatched.differenceMinor)
        assertFalse(unmatched.isMatched)
    }
}

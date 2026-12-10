package space.altavox.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale

class HomeTransactionsPaymentFilterTest {

    @Test
    fun salePaymentFiltersDistinguishPaidPartialAndUnpaid() {
        val paid = Sale(status = "COMPLETED", totalMinor = 1_000, paidMinor = 1_000)
        val partial = Sale(status = "COMPLETED", totalMinor = 1_000, paidMinor = 400)
        val unpaid = Sale(status = "COMPLETED", totalMinor = 1_000, paidMinor = 0)

        assertTrue(saleMatchesPaymentFilter(paid, 0, HomeTxPaymentFilter.PAID))
        assertTrue(saleMatchesPaymentFilter(partial, 600, HomeTxPaymentFilter.PARTIAL))
        assertTrue(saleMatchesPaymentFilter(unpaid, 1_000, HomeTxPaymentFilter.UNPAID))

        assertFalse(saleMatchesPaymentFilter(paid, 0, HomeTxPaymentFilter.PARTIAL))
        assertFalse(saleMatchesPaymentFilter(partial, 600, HomeTxPaymentFilter.UNPAID))
        assertFalse(saleMatchesPaymentFilter(unpaid, 1_000, HomeTxPaymentFilter.PAID))
    }

    @Test
    fun voidedSaleNeverAppearsInPaidPartialOrUnpaidPaymentBuckets() {
        val voided = Sale(status = "VOIDED", totalMinor = 1_000, paidMinor = 0)

        assertFalse(saleMatchesPaymentFilter(voided, 0, HomeTxPaymentFilter.PAID))
        assertFalse(saleMatchesPaymentFilter(voided, 1_000, HomeTxPaymentFilter.PARTIAL))
        assertFalse(saleMatchesPaymentFilter(voided, 1_000, HomeTxPaymentFilter.UNPAID))
        assertTrue(saleMatchesPaymentFilter(voided, 1_000, HomeTxPaymentFilter.ALL))
    }

    @Test
    fun purchasePaymentFiltersUseOutstandingBalanceAgainstTotal() {
        val paid = PurchaseOrder(totalCostMinor = 1_000, balanceMinor = 0)
        val partial = PurchaseOrder(totalCostMinor = 1_000, balanceMinor = 350)
        val unpaid = PurchaseOrder(totalCostMinor = 1_000, balanceMinor = 1_000)

        assertTrue(purchaseMatchesPaymentFilter(paid, HomeTxPaymentFilter.PAID))
        assertTrue(purchaseMatchesPaymentFilter(partial, HomeTxPaymentFilter.PARTIAL))
        assertTrue(purchaseMatchesPaymentFilter(unpaid, HomeTxPaymentFilter.UNPAID))

        assertFalse(purchaseMatchesPaymentFilter(paid, HomeTxPaymentFilter.UNPAID))
        assertFalse(purchaseMatchesPaymentFilter(partial, HomeTxPaymentFilter.PAID))
    }
}

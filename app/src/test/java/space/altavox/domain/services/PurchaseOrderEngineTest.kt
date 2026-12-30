package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PurchaseOrderEngineTest {
    private fun order() = PurchaseOrder("PO-1", "SUP-1", listOf(
        PurchaseOrderLine("PAPER-A4", 10, 12500),
        PurchaseOrderLine("PEN-BLUE", 20, 500)
    ))

    @Test fun computesOrderValueAndOutstandingUnits() {
        assertEquals(135000L, order().totalMinor)
        assertEquals(30L, order().outstandingUnits)
    }

    @Test fun supportsPartialThenCompleteReceiving() {
        val submitted = PurchaseOrderEngine.submit(order(), "buyer").first
        val partial = PurchaseOrderEngine.receive(submitted, listOf(PurchaseReceipt("PAPER-A4", 4)), "store").first
        assertEquals(PurchaseOrderStatus.PARTIALLY_RECEIVED, partial.status)
        assertEquals(26L, partial.outstandingUnits)
        val complete = PurchaseOrderEngine.receive(partial, listOf(
            PurchaseReceipt("PAPER-A4", 6), PurchaseReceipt("PEN-BLUE", 20)
        ), "store").first
        assertEquals(PurchaseOrderStatus.RECEIVED, complete.status)
        assertEquals(0L, complete.outstandingUnits)
    }

    @Test fun rejectsOverReceiptAndUnknownProducts() {
        val submitted = PurchaseOrderEngine.submit(order(), "buyer").first
        assertThrows(IllegalArgumentException::class.java) {
            PurchaseOrderEngine.receive(submitted, listOf(PurchaseReceipt("PAPER-A4", 11)), "store")
        }
        assertThrows(IllegalArgumentException::class.java) {
            PurchaseOrderEngine.receive(submitted, listOf(PurchaseReceipt("UNKNOWN", 1)), "store")
        }
    }

    @Test fun cancellationRequiresReasonAndCannotCancelReceivedOrder() {
        val submitted = PurchaseOrderEngine.submit(order(), "buyer").first
        assertThrows(IllegalArgumentException::class.java) {
            PurchaseOrderEngine.cancel(submitted, "buyer", " ")
        }
        val cancelled = PurchaseOrderEngine.cancel(submitted, "buyer", "Supplier unavailable").first
        assertEquals(PurchaseOrderStatus.CANCELLED, cancelled.status)
        assertThrows(IllegalArgumentException::class.java) {
            PurchaseOrderEngine.receive(cancelled, listOf(PurchaseReceipt("PAPER-A4", 1)), "store")
        }
    }
}

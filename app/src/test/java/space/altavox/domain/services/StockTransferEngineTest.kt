package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StockTransferEngineTest {
    private fun transfer() = StockTransfer("TR-1", "BR-A", "BR-B",
        listOf(StockTransferLine("PAPER", 10), StockTransferLine("INK", 2)))

    @Test fun requiresApprovalBeforeDispatchAndReceiving() {
        assertThrows(IllegalArgumentException::class.java) {
            StockTransferEngine.dispatch(transfer(), "manager")
        }
        val approved = StockTransferEngine.approve(transfer(), "manager").first
        val transit = StockTransferEngine.dispatch(approved, "storekeeper").first
        assertEquals(StockTransferStatus.IN_TRANSIT, transit.status)
        val received = StockTransferEngine.receive(transit,
            listOf(PurchaseReceipt("PAPER", 10), PurchaseReceipt("INK", 2)), "receiver").first
        assertEquals(StockTransferStatus.RECEIVED, received.status)
    }

    @Test fun recordsPartialReceiptAndRejectsOverReceipt() {
        val transit = StockTransferEngine.dispatch(
            StockTransferEngine.approve(transfer(), "manager").first, "storekeeper").first
        val partial = StockTransferEngine.receive(transit,
            listOf(PurchaseReceipt("PAPER", 4)), "receiver").first
        assertEquals(StockTransferStatus.PARTIALLY_RECEIVED, partial.status)
        assertEquals(6L, partial.lines.first().outstandingQuantity)
        assertThrows(IllegalArgumentException::class.java) {
            StockTransferEngine.receive(partial, listOf(PurchaseReceipt("PAPER", 7)), "receiver")
        }
    }

    @Test fun rejectsInvalidBranchAndUnknownReceiptProduct() {
        assertThrows(IllegalArgumentException::class.java) {
            StockTransfer("TR-2", "BR-A", "BR-A", listOf(StockTransferLine("PAPER", 1)))
        }
        val transit = StockTransferEngine.dispatch(
            StockTransferEngine.approve(transfer(), "manager").first, "storekeeper").first
        assertThrows(IllegalArgumentException::class.java) {
            StockTransferEngine.receive(transit, listOf(PurchaseReceipt("UNKNOWN", 1)), "receiver")
        }
    }
}

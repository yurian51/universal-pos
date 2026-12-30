package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DeliveryTrackingEngineTest {
    @Test fun tracksDeliveryAndRequiresProofOfDelivery() {
        val pending = DeliveryJob("D-1", "INV-1", "Customer address")
        val assigned = DeliveryTrackingEngine.assign(pending, "courier-1", "dispatcher").first
        val picked = DeliveryTrackingEngine.updateStatus(assigned, DeliveryStatus.PICKED_UP, "courier-1").first
        val transit = DeliveryTrackingEngine.updateStatus(picked, DeliveryStatus.IN_TRANSIT, "courier-1").first
        val delivered = DeliveryTrackingEngine.markDelivered(transit,
            DeliveryProof("Customer", "courier-1", evidenceReference = "photo-ref"), "courier-1").first
        assertEquals(DeliveryStatus.DELIVERED, delivered.status)
        assertEquals("Customer", delivered.proof?.recipientName)
    }

    @Test fun rejectsInvalidTransitionsAndMissingProof() {
        val pending = DeliveryJob("D-2", "INV-2", "Destination")
        assertThrows(IllegalArgumentException::class.java) {
            DeliveryTrackingEngine.updateStatus(pending, DeliveryStatus.IN_TRANSIT, "courier")
        }
        val assigned = DeliveryTrackingEngine.assign(pending, "courier", "dispatcher").first
        assertThrows(IllegalArgumentException::class.java) {
            DeliveryTrackingEngine.markDelivered(assigned, DeliveryProof("Client", "courier"), "courier")
        }
    }

    @Test fun recordsFailureAndReturn() {
        val assigned = DeliveryTrackingEngine.assign(
            DeliveryJob("D-3", "INV-3", "Destination"), "courier", "dispatcher").first
        val failed = DeliveryTrackingEngine.markFailed(assigned, "Customer unavailable", "courier").first
        val returned = DeliveryTrackingEngine.updateStatus(failed, DeliveryStatus.RETURNED, "courier").first
        assertEquals(DeliveryStatus.RETURNED, returned.status)
    }
}

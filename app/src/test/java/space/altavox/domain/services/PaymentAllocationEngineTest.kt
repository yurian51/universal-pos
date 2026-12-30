package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PaymentAllocationEngineTest {
    @Test fun retainsUnallocatedPayment() {
        val result = PaymentAllocationEngine.allocate(10000, listOf(
            PaymentAllocation("INV-1", 6000), PaymentAllocation("INV-2", 2500)))
        assertEquals(8500L, result.totalAllocatedMinor)
        assertEquals(1500L, result.unallocatedAmountMinor)
    }
    @Test fun rejectsOverAllocation() {
        assertThrows(IllegalArgumentException::class.java) {
            PaymentAllocationEngine.allocate(100, listOf(PaymentAllocation("INV", 101)))
        }
    }
    @Test fun calculatesOutstandingBalance() {
        assertEquals(250L, PaymentAllocationEngine.outstanding(1000, 600, 150))
    }
}

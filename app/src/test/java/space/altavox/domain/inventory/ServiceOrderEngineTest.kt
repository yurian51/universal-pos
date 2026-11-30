package space.altavox.domain.inventory

import space.altavox.domain.model.ServiceOrder
import org.junit.Assert.*
import org.junit.Test

class ServiceOrderEngineTest {
    private fun order() = ServiceOrder(
        id = "job-1", businessId = "biz-1", branchId = "br-1", orderNumber = "JOB-001",
        customerName = "Test Customer",
        serviceProductId = "service-1", serviceName = "Wedding Invitation Cards",
        serviceCategory = "Wedding & Event Printing", quotedAmountMinor = 100_000L
    )

    @Test fun validatesPrintOrderAndRejectsNegativeAmounts() {
        assertTrue(ServiceOrderEngine.validate(order()).isValid)
        assertFalse(ServiceOrderEngine.validate(order().copy(quotedAmountMinor = -1L)).isValid)
    }

    @Test fun followsProductionLifecycle() {
        val received = order()
        val design = ServiceOrderEngine.transition(received, ServiceOrder.STATUS_DESIGN).getOrThrow()
        val approved = ServiceOrderEngine.transition(design, ServiceOrder.STATUS_APPROVED).getOrThrow()
        val production = ServiceOrderEngine.transition(approved, ServiceOrder.STATUS_PRODUCTION).getOrThrow()
        val ready = ServiceOrderEngine.transition(production, ServiceOrder.STATUS_READY).getOrThrow()
        val delivered = ServiceOrderEngine.transition(ready, ServiceOrder.STATUS_DELIVERED).getOrThrow()
        assertEquals(ServiceOrder.STATUS_DELIVERED, delivered.status)
        assertTrue(ServiceOrderEngine.transition(delivered, ServiceOrder.STATUS_PRODUCTION).isFailure)
    }

    @Test fun preventsSkippingApprovalAndDepositOverpayment() {
        assertTrue(ServiceOrderEngine.transition(order(), ServiceOrder.STATUS_PRODUCTION).isFailure)
        assertTrue(ServiceOrderEngine.withDeposit(order(), 100_001L).isFailure)
        val paid = ServiceOrderEngine.withDeposit(order(), 25_000L).getOrThrow()
        assertEquals(75_000L, paid.balanceAmountMinor)
        assertEquals(75_000L, ServiceOrderEngine.outstandingBalance(paid))
    }

    @Test fun rejectsDueDateAfterEventDate() {
        val invalid = order().copy(dueDateIso = "2026-12-20", eventDateIso = "2026-12-15")
        assertFalse(ServiceOrderEngine.validate(invalid).isValid)
    }
}

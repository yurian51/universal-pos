package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class ServiceSubscriptionEngineTest {
    private fun subscription() = ServiceSubscription(
        "SUB-1", "TENANT-1", "CUS-1", "SVC-MONTHLY", "BR-1",
        ServiceBillingCycle.MONTHLY, 25000, "TZS", 1000
    )

    @Test fun evaluatesDueAndPreventsDuplicateBillingForPeriod() {
        val initial = subscription()
        assertFalse(ServiceSubscriptionEngine.evaluateDue(initial, 999, "2026-12").shouldCreateInvoice)
        val decision = ServiceSubscriptionEngine.evaluateDue(initial, 1000, "2026-12")
        assertTrue(decision.shouldCreateInvoice)
        assertEquals(25000L, decision.invoiceAmountMinor)
        val billed = ServiceSubscriptionEngine.markBilled(initial, "2026-12", 2000)
        assertFalse(ServiceSubscriptionEngine.evaluateDue(billed, 3000, "2026-12").shouldCreateInvoice)
    }

    @Test fun supportsPastDueRecoveryPauseAndCancellation() {
        val pastDue = ServiceSubscriptionEngine.transition(subscription(), ServiceSubscriptionStatus.PAST_DUE)
        val active = ServiceSubscriptionEngine.transition(pastDue, ServiceSubscriptionStatus.ACTIVE)
        val paused = ServiceSubscriptionEngine.transition(active, ServiceSubscriptionStatus.PAUSED)
        val cancelled = ServiceSubscriptionEngine.transition(paused, ServiceSubscriptionStatus.CANCELLED)
        assertEquals(ServiceSubscriptionStatus.CANCELLED, cancelled.status)
        assertThrows(IllegalArgumentException::class.java) {
            ServiceSubscriptionEngine.transition(cancelled, ServiceSubscriptionStatus.ACTIVE)
        }
    }

    @Test fun rejectsNegativeEvaluationTime() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceSubscriptionEngine.evaluateDue(subscription(), -1, "2026-12")
        }
    }

    @Test fun rejectsOneTimeBillingCycle() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceSubscription("SUB-2", "T", "C", "S", "B", ServiceBillingCycle.ONE_TIME, 100,
                "TZS", 0)
        }
    }
}

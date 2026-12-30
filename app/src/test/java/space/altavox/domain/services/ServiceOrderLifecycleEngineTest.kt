package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ServiceOrderLifecycleEngineTest {
    private fun order(stage: ServiceOrderStage = ServiceOrderStage.CONFIRMED) = ServiceOrderSnapshot(
        orderId = "SO-001", businessId = "biz-1", stage = stage,
        assignedStaffId = "staff-1", updatedAtEpochMs = 100L
    )

    @Test fun confirmedOrderCanBeAssignedAndAudited() {
        val result = ServiceOrderLifecycleEngine.assign(order(), "staff-2", "manager-1", 120L)
        assertEquals(ServiceOrderStage.ASSIGNED, result.snapshot.stage)
        assertEquals("staff-2", result.snapshot.assignedStaffId)
        assertEquals("manager-1", result.event.actorId)
        assertEquals(ServiceOrderStage.CONFIRMED, result.event.from)
    }

    @Test fun readyOrderCanBeCompleted() {
        val result = ServiceOrderLifecycleEngine.transition(order(ServiceOrderStage.READY_FOR_COLLECTION),
            ServiceOrderStage.COMPLETED, "cashier-1", nowEpochMs = 150L)
        assertEquals(ServiceOrderStage.COMPLETED, result.snapshot.stage)
    }

    @Test fun completedOrderCannotBeReopened() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceOrderLifecycleEngine.transition(order(ServiceOrderStage.COMPLETED),
                ServiceOrderStage.IN_PROGRESS, "manager-1", nowEpochMs = 150L)
        }
    }

    @Test fun workCannotStartWithoutStaffAssignment() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceOrderLifecycleEngine.transition(order().copy(assignedStaffId = null),
                ServiceOrderStage.IN_PROGRESS, "staff-1", nowEpochMs = 150L)
        }
    }
}

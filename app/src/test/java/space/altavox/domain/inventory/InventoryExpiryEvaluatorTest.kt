package space.altavox.domain.inventory

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InventoryExpiryEvaluatorTest {
    private val today = LocalDate.of(2026, 11, 28)

    @Test
    fun classifiesExpiredItemsAndTheThirtyDayBoundary() {
        assertEquals(InventoryExpiryStatus.EXPIRED, InventoryExpiryEvaluator.status("2026-11-27", today))
        assertEquals(InventoryExpiryStatus.EXPIRING_SOON, InventoryExpiryEvaluator.status("2026-11-28", today))
        assertEquals(InventoryExpiryStatus.EXPIRING_SOON, InventoryExpiryEvaluator.status("2026-12-28", today))
        assertEquals(InventoryExpiryStatus.NOT_EXPIRING, InventoryExpiryEvaluator.status("2026-12-29", today))
    }

    @Test
    fun reportsMalformedDatesAndIgnoresMissingDates() {
        assertEquals(InventoryExpiryStatus.INVALID, InventoryExpiryEvaluator.status("2026-02-30", today))
        assertNull(InventoryExpiryEvaluator.status("", today))
    }

    @Test
    fun warningWindowCannotBeNegative() {
        assertEquals(
            InventoryExpiryStatus.EXPIRING_SOON,
            InventoryExpiryEvaluator.status("2026-11-28", today, warningDays = -10L)
        )
    }
}

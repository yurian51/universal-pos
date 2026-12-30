package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class InventoryReservationEngineTest {
    @Test fun reservesAndPartiallyFulfilsStock() {
        val stock = InventoryPosition("biz", "paper", 100)
        val reservation = InventoryReservation("r1", "biz", "paper", "order1", 40)
        val reserved = InventoryReservationEngine.reserve(stock, reservation)
        assertEquals(60L, reserved.availableQuantity)
        val (after, updated) = InventoryReservationEngine.fulfil(reserved, reservation, 15)
        assertEquals(85L, after.onHandQuantity)
        assertEquals(25L, after.reservedQuantity)
        assertEquals(15L, updated.fulfilledQuantity)
    }
    @Test fun rejectsOverReservation() {
        assertThrows(IllegalArgumentException::class.java) {
            InventoryReservationEngine.reserve(InventoryPosition("biz", "p", 5),
                InventoryReservation("r", "biz", "p", "o", 6))
        }
    }
}

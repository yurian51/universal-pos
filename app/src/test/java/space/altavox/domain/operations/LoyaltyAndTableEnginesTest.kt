package space.altavox.domain.operations

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoyaltyAndTableEnginesTest {
    @Test
    fun floorTableEnforcesValidTransitionsAndRoutesStations() {
        val table = FloorTable("t1", "Table 1", "Main", 4)
        assertTrue(FloorTableEngine.transition(table, TableStatus.BILL_REQUESTED).isFailure)

        val occupied = FloorTableEngine.transition(table, TableStatus.OCCUPIED, "sale_1").getOrThrow()
        assertEquals("sale_1", occupied.activeSaleId)
        val sent = FloorTableEngine.transition(occupied, TableStatus.ORDER_SENT).getOrThrow()
        val bill = FloorTableEngine.transition(sent, TableStatus.BILL_REQUESTED).getOrThrow()
        val cleaning = FloorTableEngine.transition(bill, TableStatus.CLEANING).getOrThrow()
        assertEquals(null, cleaning.activeSaleId)
        val available = FloorTableEngine.transition(cleaning, TableStatus.AVAILABLE).getOrThrow()
        assertEquals(TableStatus.AVAILABLE, available.status)

        val tickets = FloorTableEngine.routeKitchenTickets(
            tableId = "t1",
            saleId = "sale_1",
            items = listOf(
                KitchenTicketItem("i1", "Nyama Choma", 2, PrepStation.GRILL),
                KitchenTicketItem("i2", "Passion Juice", 2, PrepStation.BAR),
                KitchenTicketItem("i3", "Chips", 1, PrepStation.HOT_KITCHEN)
            )
        )
        assertEquals(3, tickets.size)
        assertEquals(listOf(PrepStation.HOT_KITCHEN, PrepStation.BAR, PrepStation.GRILL), tickets.map { it.station })
    }

    @Test
    fun loyaltyLedgerDerivesBalanceAndEnforcesCaps() {
        val now = 2_000L
        val entries = listOf(
            LoyaltyLedgerEntry("e1", "c1", LoyaltyEntryType.EARN, 500L, "s1", 100L, expiresAtEpochMs = 5_000L),
            LoyaltyLedgerEntry("e2", "c1", LoyaltyEntryType.EARN, 200L, "s2", 100L, expiresAtEpochMs = 1_500L),
            LoyaltyLedgerEntry("e3", "c1", LoyaltyEntryType.REDEEM, 150L, "s3", 200L),
            LoyaltyLedgerEntry("e4", "c2", LoyaltyEntryType.EARN, 900L, "s4", 200L)
        )
        val summary = LoyaltyLedgerEngine.summarize("c1", entries, now)
        assertEquals(500L, summary.earnedPoints)
        assertEquals(200L, summary.expiredPoints)
        assertEquals(150L, summary.redeemedPoints)
        assertEquals(350L, summary.availablePoints)
        assertEquals(25L, LoyaltyLedgerEngine.calculateEarnPoints(25_900L, 1_000L))
        assertTrue(LoyaltyLedgerEngine.validateRedemption(350L, 400L, 500L).isFailure)
        assertTrue(LoyaltyLedgerEngine.validateRedemption(350L, 300L, 200L).isFailure)
        assertEquals(200L, LoyaltyLedgerEngine.validateRedemption(350L, 200L, 200L).getOrThrow())
    }
}

package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CashSessionEngineTest {
    @Test fun calculatesExpectedCashAndVariance() {
        val session = CashSessionEngine.open("CS-1", "cashier", 50000)
        val withSale = CashSessionEngine.record(session,
            CashMovement("M1", 20000, CashDirection.CASH_IN, "SALE-1", "cashier"))
        val withExpense = CashSessionEngine.record(withSale,
            CashMovement("M2", 5000, CashDirection.CASH_OUT, "EXP-1", "cashier"))
        assertEquals(65000L, withExpense.expectedCashMinor)
        val closed = CashSessionEngine.close(withExpense, 64000, "supervisor")
        assertEquals(-1000L, closed.varianceMinor)
        assertEquals(CashSessionStatus.CLOSED, closed.status)
    }

    @Test fun preventsOverspendingDuplicateMovementsAndSelfApproval() {
        val session = CashSessionEngine.open("CS-2", "cashier", 1000)
        assertThrows(IllegalArgumentException::class.java) {
            CashSessionEngine.record(session,
                CashMovement("M1", 2000, CashDirection.CASH_OUT, "EXP-2", "cashier"))
        }
        val movement = CashMovement("M2", 100, CashDirection.CASH_IN, "SALE-2", "cashier")
        val updated = CashSessionEngine.record(session, movement)
        assertThrows(IllegalArgumentException::class.java) { CashSessionEngine.record(updated, movement) }
        assertThrows(IllegalArgumentException::class.java) { CashSessionEngine.close(updated, 1100, "cashier") }
    }

    @Test fun rejectsMovementAfterClose() {
        val session = CashSessionEngine.close(
            CashSessionEngine.open("CS-3", "cashier", 0), 0, "supervisor")
        assertThrows(IllegalArgumentException::class.java) {
            CashSessionEngine.record(session,
                CashMovement("M3", 1, CashDirection.CASH_IN, "SALE-3", "cashier"))
        }
    }
}

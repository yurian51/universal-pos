package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CashDrawerReconciliationEngineTest {
    @Test
    fun balancedDrawer_hasZeroVariance() {
        val result = CashDrawerReconciliationEngine.calculate(50_000, 120_000, 10_000, 30_000, 150_000)
        assertEquals(150_000L, result.expectedClosingMinor)
        assertEquals(0L, result.varianceMinor)
        assertTrue(result.isBalanced)
    }

    @Test
    fun shortAndOver_areReportedAsSignedVariance() {
        val short = CashDrawerReconciliationEngine.calculate(10_000, 20_000, 0, 0, 28_000)
        assertEquals(-2_000L, short.varianceMinor)
        assertEquals(2_000L, short.shortageMinor)
        assertEquals(0L, short.overageMinor)

        val over = CashDrawerReconciliationEngine.calculate(10_000, 20_000, 0, 0, 32_500)
        assertEquals(2_500L, over.varianceMinor)
        assertEquals(0L, over.shortageMinor)
        assertEquals(2_500L, over.overageMinor)
        assertFalse(over.isBalanced)
    }

    @Test
    fun rejectsNegativeAmounts() {
        val error = runCatching { CashDrawerReconciliationEngine.calculate(100, 0, -1, 0, 100) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsCashOutGreaterThanAvailableBalance() {
        val error = runCatching { CashDrawerReconciliationEngine.calculate(100, 0, 0, 101, 0) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun rejectsExpectedBalanceOverflow() {
        val error = runCatching {
            CashDrawerReconciliationEngine.calculate(Long.MAX_VALUE, 1, 0, 0, 0)
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun supportsMaximumRepresentableBalancedDrawer() {
        val result = CashDrawerReconciliationEngine.calculate(Long.MAX_VALUE, 0, 0, 0, Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE, result.expectedClosingMinor)
        assertEquals(0L, result.varianceMinor)
    }
}

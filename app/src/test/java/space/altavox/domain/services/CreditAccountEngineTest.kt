package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CreditAccountEngineTest {
    private fun account() = CreditAccount("c1", "biz", "customer", 10000, 4000, 500)
    @Test fun appliesRepaymentToChargesThenPrincipal() {
        val result = CreditAccountEngine.repay(account(), 2000)
        assertEquals(500L, result.chargesAppliedMinor)
        assertEquals(1500L, result.principalAppliedMinor)
        assertEquals(0L, result.unappliedMinor)
    }
    @Test fun blocksDrawdownBeyondLimit() {
        assertThrows(IllegalArgumentException::class.java) { CreditAccountEngine.drawdown(account(), 7000) }
    }
}

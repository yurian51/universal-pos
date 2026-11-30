package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BusinessRatioEngineTest {

    private val base = RatioInputs(
        cashAndBankMinor = 200_000,
        receivablesMinor = 300_000,
        inventoryMinor = 500_000,
        payablesMinor = 400_000,
        taxPayableMinor = 100_000,
        loansMinor = 250_000,
        netSalesMinor = 3_000_000,
        cogsMinor = 2_000_000,
        grossProfitMinor = 1_000_000,
        netProfitMinor = 300_000,
        periodDays = 30
    )

    @Test
    fun computesLiquidityAndLeverage() {
        val r = BusinessRatioEngine.compute(base)
        assertEquals(2.0, r.currentRatio!!, 1e-9)
        assertEquals(1.0, r.quickRatio!!, 1e-9)
        assertEquals(750_000.0 / 250_000.0, r.debtToEquity!!, 1e-9)
    }

    @Test
    fun computesMarginsAndTurnover() {
        val r = BusinessRatioEngine.compute(base)
        assertEquals(100.0 / 3.0, r.grossMarginPct!!, 1e-9)
        assertEquals(10.0, r.netMarginPct!!, 1e-9)
        assertEquals(3.0, r.debtorDays!!, 1e-9)
        assertEquals(6.0, r.creditorDays!!, 1e-9)
        assertEquals(4.0, r.inventoryTurnover!!, 1e-9)
        assertEquals(7.5, r.inventoryDays!!, 1e-9)
    }

    @Test
    fun zeroDenominatorsYieldNullInsteadOfInfinity() {
        val r = BusinessRatioEngine.compute(
            base.copy(payablesMinor = 0, taxPayableMinor = 0, netSalesMinor = 0, cogsMinor = 0, inventoryMinor = 0)
        )
        assertNull(r.currentRatio)
        assertNull(r.grossMarginPct)
        assertNull(r.debtorDays)
        assertNull(r.inventoryTurnover)
    }

    @Test
    fun negativeEquityHidesDebtToEquity() {
        val r = BusinessRatioEngine.compute(base.copy(loansMinor = 5_000_000))
        assertNull(r.debtToEquity)
    }
}

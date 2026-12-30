package space.altavox.domain.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ServiceQuoteCalculatorTest {
    @Test
    fun calculatesSubtotalDiscountCostProfitDepositAndBalance() {
        val totals = ServiceQuoteCalculator.calculate(
            lines = listOf(
                ServiceQuoteLine("PRINT", "Printing", 100, 200L, 80L),
                ServiceQuoteLine("BIND", "Binding", 2, 1_500L, 600L)
            ),
            discountBasisPoints = 500,
            depositMinor = 5_000L
        )

        assertEquals(23_000L, totals.subtotalMinor)
        assertEquals(1_150L, totals.discountMinor)
        assertEquals(21_850L, totals.totalMinor)
        assertEquals(9_200L, totals.directCostMinor)
        assertEquals(12_650L, totals.grossProfitMinor)
        assertEquals(5_000L, totals.depositMinor)
        assertEquals(16_850L, totals.balanceMinor)
    }

    @Test
    fun rejectsEmptyQuoteAndInvalidQuantities() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQuoteCalculator.calculate(emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQuoteCalculator.calculate(
                listOf(ServiceQuoteLine("PRINT", "Printing", 0, 100L))
            )
        }
    }

    @Test
    fun rejectsNegativePricesCostsDiscountAndExcessDeposit() {
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQuoteCalculator.calculate(
                listOf(ServiceQuoteLine("PRINT", "Printing", 1, -1L))
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQuoteCalculator.calculate(
                listOf(ServiceQuoteLine("PRINT", "Printing", 1, 100L, -1L))
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQuoteCalculator.calculate(
                listOf(ServiceQuoteLine("PRINT", "Printing", 1, 100L)),
                discountBasisPoints = 10_001
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServiceQuoteCalculator.calculate(
                listOf(ServiceQuoteLine("PRINT", "Printing", 1, 100L)),
                depositMinor = 101L
            )
        }
    }

    @Test
    fun supportsFullDiscountAndZeroDeposit() {
        val totals = ServiceQuoteCalculator.calculate(
            listOf(ServiceQuoteLine("CONSULT", "Consultation", 1, 2_500L, 700L)),
            discountBasisPoints = 10_000
        )

        assertEquals(0L, totals.totalMinor)
        assertEquals(0L, totals.balanceMinor)
        assertEquals(-700L, totals.grossProfitMinor)
    }

    @Test
    fun usesHalfUpRoundingForPercentageDiscount() {
        val totals = ServiceQuoteCalculator.calculate(
            listOf(ServiceQuoteLine("SERVICE", "Service", 1, 101L)),
            discountBasisPoints = 500
        )

        assertEquals(5L, totals.discountMinor)
        assertEquals(96L, totals.totalMinor)
    }
}

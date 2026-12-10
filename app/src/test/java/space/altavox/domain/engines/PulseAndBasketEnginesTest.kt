package space.altavox.domain.engines

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.finance.CartItem
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import java.time.ZonedDateTime
import java.time.ZoneId

class PulseAndBasketEnginesTest {

    private fun sampleProduct(
        id: String,
        name: String,
        sku: String = id.uppercase(),
        purchaseMinor: Long = 5_000L,
        sellingMinor: Long = 10_000L,
        stock: Long = 20L,
        isActive: Boolean = true,
        isQuarantined: Boolean = false,
        itemType: String = "PRODUCT"
    ) = Product(
        id = id,
        name = name,
        sku = sku,
        purchasePriceMinor = purchaseMinor,
        sellingPriceMinor = sellingMinor,
        stockQty = stock,
        isActive = isActive,
        isQuarantined = isQuarantined,
        itemType = itemType
    )

    @Test
    fun `basket intelligence prioritizes real co-purchase pairs and excludes ineligible items`() {
        val coffee = sampleProduct("p_coffee", "Kilimanjaro Coffee")
        val sugar = sampleProduct("p_sugar", "Brown Sugar 1kg")
        val milk = sampleProduct("p_milk", "Fresh Milk 1L")
        val outOfStockCookie = sampleProduct("p_cookie", "Butter Cookie", stock = 0L)
        val quarantinedTea = sampleProduct("p_tea", "Quarantined Tea", isQuarantined = true)
        val zeroPriceGift = sampleProduct("p_gift", "Free Bag", sellingMinor = 0L)

        val products = listOf(coffee, sugar, milk, outOfStockCookie, quarantinedTea, zeroPriceGift)

        val sales = listOf(
            Sale(
                id = "s1",
                status = "COMPLETED",
                items = listOf(
                    mapOf("productId" to "p_coffee", "qty" to 1L),
                    mapOf("productId" to "p_sugar", "qty" to 2L),
                    mapOf("productId" to "p_milk", "qty" to 1L),
                    mapOf("productId" to "p_cookie", "qty" to 1L)
                )
            ),
            Sale(
                id = "s2",
                status = "COMPLETED",
                items = listOf(
                    mapOf("productId" to "p_coffee", "qty" to 1L),
                    mapOf("productId" to "p_sugar", "qty" to 1L),
                    mapOf("productId" to "p_tea", "qty" to 1L)
                )
            ),
            Sale(
                id = "s_void",
                status = "VOIDED",
                items = listOf(
                    mapOf("productId" to "p_coffee", "qty" to 1L),
                    mapOf("productId" to "p_milk", "qty" to 5L)
                )
            )
        )

        val cart = listOf(
            CartItem(
                productId = "p_coffee",
                name = coffee.name,
                sku = coffee.sku,
                unit = "Pcs",
                qty = 1L,
                availableStock = 20L,
                unitCostMinor = 5_000L,
                unitPriceMinor = 10_000L
            )
        )

        val suggestions = BasketIntelligenceEngine.suggestCompanions(
            cartItems = cart,
            branchProducts = products,
            sales = sales,
            limit = 5
        )

        assertEquals(2, suggestions.size)
        assertEquals("p_sugar", suggestions[0].product.id)
        assertTrue(suggestions[0].isCoPurchase)
        assertEquals(99, suggestions[0].confidencePct) // 2 / 2 coerced to 99 max
        assertEquals("p_milk", suggestions[1].product.id)
        assertEquals(50, suggestions[1].confidencePct)
        assertFalse(suggestions.any { it.product.id in setOf("p_coffee", "p_cookie", "p_tea", "p_gift") })
    }

    @Test
    fun `basket intelligence falls back to fast movers when cart is empty`() {
        val bread = sampleProduct("p_bread", "Toast Bread")
        val soda = sampleProduct("p_soda", "Cola 500ml")
        val water = sampleProduct("p_water", "Spring Water")
        val sales = listOf(
            Sale(
                id = "s1",
                status = "COMPLETED",
                items = listOf(
                    mapOf("productId" to "p_water", "qty" to 12L),
                    mapOf("productId" to "p_soda", "qty" to 4L),
                    mapOf("productId" to "p_bread", "qty" to 1L)
                )
            )
        )

        val suggestions = BasketIntelligenceEngine.suggestCompanions(
            cartItems = emptyList(),
            branchProducts = listOf(bread, soda, water),
            sales = sales,
            limit = 3
        )

        assertEquals(listOf("p_water", "p_soda", "p_bread"), suggestions.map { it.product.id })
        assertFalse(suggestions.first().isCoPurchase)
        assertEquals("12 sold", suggestions.first().badgeText)
    }

    @Test
    fun `business pulse computes goals, break-even ratio, 7x4 heatmap peak and margin health`() {
        val tz = "Africa/Dar_es_Salaam"
        val zone = ZoneId.of(tz)
        val nowZdt = ZonedDateTime.of(2026, 11, 20, 16, 0, 0, 0, zone) // Friday 16:00 (dayIdx=4, slotIdx=2)
        val friAfternoonTs = Timestamp(nowZdt.toInstant().epochSecond, 0)
        val monMorningTs = Timestamp(ZonedDateTime.of(2026, 11, 16, 9, 0, 0, 0, zone).toInstant().epochSecond, 0)

        val highMargin = sampleProduct("p_high", "Espresso Pack", purchaseMinor = 2_000L, sellingMinor = 10_000L) // 80%
        val lowMargin = sampleProduct("p_low", "Airtime Voucher", purchaseMinor = 9_200L, sellingMinor = 10_000L)  // 8% (<15%)

        val sales = listOf(
            Sale(id = "s1", totalMinor = 300_000L, costOfGoodsMinor = 120_000L, createdAt = friAfternoonTs),
            Sale(id = "s2", totalMinor = 250_000L, costOfGoodsMinor = 100_000L, createdAt = friAfternoonTs),
            Sale(id = "s3", totalMinor = 100_000L, costOfGoodsMinor = 40_000L, createdAt = monMorningTs),
            Sale(id = "s_void", status = "VOIDED", totalMinor = 999_000L, costOfGoodsMinor = 0L, createdAt = monMorningTs)
        )

        val expenses = listOf(
            Expense(id = "e1", amountMinor = 200_000L, expenseDateIso = "2026-11-10")
        )

        val pulse = BusinessPulseEngine.compute(
            sales = sales,
            expenses = expenses,
            products = listOf(highMargin, lowMargin),
            todaySalesMinor = 550_000L,
            monthSalesMinor = 650_000L,
            dailyGoalOverrideMinor = 1_000_000L,
            monthlyGoalOverrideMinor = 1_300_000L,
            timezoneId = tz,
            nowEpochMs = nowZdt.toInstant().toEpochMilli()
        )

        assertEquals(0.55f, pulse.dailyProgress, 0.01f)
        assertEquals(0.50f, pulse.monthlyProgress, 0.01f)
        assertEquals(450_000L, pulse.remainingDailyMinor)
        // Month gross profit = (300k-120k) + (250k-100k) + (100k-40k) = 180k + 150k + 60k = 390k vs 200k expense -> break-even reached
        assertEquals(390_000L, pulse.monthGrossProfitMinor)
        assertEquals(200_000L, pulse.monthExpensesMinor)
        assertTrue(pulse.isBreakEvenReached)
        assertEquals(28, pulse.heatmapCells.size)
        assertNotNull(pulse.peakCell)
        assertEquals(4, pulse.peakCell?.dayIndex) // Friday
        assertEquals(2, pulse.peakCell?.slotIndex) // Afternoon (15..18)
        assertEquals(550_000L, pulse.peakCell?.revenueMinor)
        assertEquals("p_high", pulse.topMarginProducts.first().product.id)
        assertEquals("p_low", pulse.lowMarginProducts.first().product.id)
    }
}

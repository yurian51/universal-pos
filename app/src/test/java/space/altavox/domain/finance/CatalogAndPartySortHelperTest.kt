package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Product
import java.math.BigInteger

class CatalogAndPartySortHelperTest {

    @Test
    fun sortProducts_supportsAllModesAndOverflowSafeValuation() {
        val alpha = Product(id = "1", name = "A4 Paper Ream", stockQty = 10, purchasePriceMinor = 12_000, sellingPriceMinor = 15_000)
        val beta = Product(id = "2", name = "Ballpoint Pen", stockQty = 2, purchasePriceMinor = 200, sellingPriceMinor = 500)
        val gamma = Product(id = "3", name = "Toner Cartridge", stockQty = 5, purchasePriceMinor = 0, sellingPriceMinor = 90_000)
        val items = listOf(gamma, beta, alpha)

        assertEquals(
            listOf("A4 Paper Ream", "Ballpoint Pen", "Toner Cartridge"),
            CatalogAndPartySortHelper.sortProducts(items, InventorySortOption.NAME_ASC).map { it.name }
        )
        assertEquals(
            listOf("Ballpoint Pen", "Toner Cartridge", "A4 Paper Ream"),
            CatalogAndPartySortHelper.sortProducts(items, InventorySortOption.LOW_STOCK_FIRST).map { it.name }
        )
        // Toner uses selling price fallback (5 * 90_000 = 450_000) > Paper (10 * 12_000 = 120_000) > Pen (400)
        assertEquals(
            listOf("Toner Cartridge", "A4 Paper Ream", "Ballpoint Pen"),
            CatalogAndPartySortHelper.sortProducts(items, InventorySortOption.HIGHEST_VALUE).map { it.name }
        )
        assertEquals(
            listOf("Toner Cartridge", "A4 Paper Ream", "Ballpoint Pen"),
            CatalogAndPartySortHelper.sortProducts(items, InventorySortOption.PRICE_DESC).map { it.name }
        )
        assertEquals(
            listOf("Ballpoint Pen", "A4 Paper Ream", "Toner Cartridge"),
            CatalogAndPartySortHelper.sortProducts(items, InventorySortOption.PRICE_ASC).map { it.name }
        )

        val huge = Product(id = "4", name = "Huge", stockQty = Long.MAX_VALUE, purchasePriceMinor = 100L)
        assertEquals(
            BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.valueOf(100L)),
            CatalogAndPartySortHelper.stockValuationMinor(huge)
        )
    }

    @Test
    fun customerFilterAndSort_countsAndOrdersAccurately() {
        val c1 = Customer(id = "c1", name = "Zuri Traders", customerType = "WHOLESALE", outstandingBalanceMinor = 50_000, creditLimitMinor = 100_000, totalSpentMinor = 200_000)
        val c2 = Customer(id = "c2", name = "Amina Shop", priceTier = "WHOLESALE", outstandingBalanceMinor = 120_000, creditLimitMinor = 100_000, totalSpentMinor = 500_000)
        val c3 = Customer(id = "c3", name = "Juma Retail", outstandingBalanceMinor = 0, creditLimitMinor = 50_000, totalSpentMinor = 80_000)
        val all = listOf(c1, c2, c3)

        val counts = CatalogAndPartySortHelper.countCustomersByFilter(all)
        assertEquals(3, counts[CustomerFilterOption.ALL])
        assertEquals(2, counts[CustomerFilterOption.WITH_DEBT])
        assertEquals(1, counts[CustomerFilterOption.OVER_LIMIT])
        assertEquals(2, counts[CustomerFilterOption.WHOLESALE])

        assertEquals(
            listOf("c2"),
            CatalogAndPartySortHelper.filterAndSortCustomers(all, CustomerFilterOption.OVER_LIMIT, CustomerSortOption.HIGHEST_DEBT).map { it.id }
        )
        assertEquals(
            listOf("c2", "c3", "c1"),
            CatalogAndPartySortHelper.filterAndSortCustomers(all, CustomerFilterOption.ALL, CustomerSortOption.NAME_ASC).map { it.id }
        )
        assertEquals(
            listOf("c2", "c1", "c3"),
            CatalogAndPartySortHelper.filterAndSortCustomers(all, CustomerFilterOption.ALL, CustomerSortOption.TOP_SPENT).map { it.id }
        )
    }

    @Test
    fun recentRoutesHelper_sanitizesDeduplicatesAndCapsAtSix() {
        assertEquals("", RecentRoutesHelper.normalize("  "))
        assertEquals("", RecentRoutesHelper.normalize("MENU"))
        assertEquals("", RecentRoutesHelper.normalize("bad route/with spaces"))
        assertEquals("SETTINGS:PLAN", RecentRoutesHelper.normalize(" settings:plan "))

        var list = emptyList<String>()
        listOf("POS", "INVENTORY", "FINANCE", "REPORTS", "CRM_SUPPLY", "SETTINGS:PLAN", "TREASURY", "FINANCE").forEach {
            list = RecentRoutesHelper.record(list, it)
        }
        assertEquals(
            listOf("FINANCE", "TREASURY", "SETTINGS:PLAN", "CRM_SUPPLY", "REPORTS", "INVENTORY"),
            list
        )
        assertFalse(list.contains("POS"))
        assertEquals(RecentRoutesHelper.MAX_RECENT_ROUTES, list.size)

        val roundTrip = RecentRoutesHelper.parse(RecentRoutesHelper.serialize(list))
        assertEquals(list, roundTrip)
    }

    @Test
    fun phoneDialHelper_sanitizesAndRejectsInvalidNumbers() {
        assertEquals("+255712345678", PhoneDialHelper.sanitizeForDialer(" +255 712-345-678 "))
        assertEquals("0755112233", PhoneDialHelper.sanitizeForDialer("0755 112 233"))
        assertEquals("255712345678", PhoneDialHelper.sanitizeForDialer("255(712)345;678#"))
        assertEquals("", PhoneDialHelper.sanitizeForDialer(""))
        assertEquals("", PhoneDialHelper.sanitizeForDialer("12"))
        assertEquals("", PhoneDialHelper.sanitizeForDialer("abc"))
        assertTrue(InventorySortOption.entries.all { it.label(true).isNotBlank() && it.label(false).isNotBlank() })
        assertTrue(CustomerFilterOption.entries.all { it.label(true).isNotBlank() && it.label(false).isNotBlank() })
        assertTrue(CustomerSortOption.entries.all { it.label(true).isNotBlank() && it.label(false).isNotBlank() })
    }
}

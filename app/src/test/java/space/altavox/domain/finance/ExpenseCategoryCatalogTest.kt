package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseCategoryCatalogTest {
    @Test
    fun officeSuppliesIsAStandardCategoryAvailableToEveryBusiness() {
        assertTrue(ExpenseCategoryCatalog.isKnown(ExpenseCategoryCatalog.OFFICE_SUPPLIES))
        val option = ExpenseCategoryCatalog.options.first { it.code == ExpenseCategoryCatalog.OFFICE_SUPPLIES }
        assertEquals("Office Supplies", option.label(false))
        assertEquals("Vifaa vya Ofisi", option.label(true))
    }

    @Test
    fun catalogueCoversDifferentBusinessOperatingCosts() {
        listOf(
            ExpenseCategoryCatalog.DIRECT_SERVICE_COSTS,
            ExpenseCategoryCatalog.RAW_MATERIALS,
            ExpenseCategoryCatalog.PACKAGING,
            ExpenseCategoryCatalog.DELIVERY_DISTRIBUTION,
            ExpenseCategoryCatalog.FUEL,
            ExpenseCategoryCatalog.BANK_CHARGES,
            ExpenseCategoryCatalog.LICENSES_PERMITS
        ).forEach { assertTrue("Missing shared category: $it", ExpenseCategoryCatalog.isKnown(it)) }
    }

    @Test
    fun resaleInventoryIsNotAnExpenseCategory() {
        assertFalse(ExpenseCategoryCatalog.isKnown("RESALE_INVENTORY"))
    }

    @Test
    fun everyCategoryHasAStableUniqueCodeAndBothLabels() {
        val codes = ExpenseCategoryCatalog.options.map { it.code }
        assertEquals(codes.size, codes.distinct().size)
        ExpenseCategoryCatalog.options.forEach {
            assertTrue(it.code.isNotBlank())
            assertTrue(it.label(false).isNotBlank())
            assertTrue(it.label(true).isNotBlank())
        }
    }

    @Test
    fun displayLabelLocalizesKnownCategoriesAndPreservesCustomNames() {
        assertEquals("Office Supplies", ExpenseCategoryCatalog.displayLabel("OFFICE_SUPPLIES", false))
        assertEquals("Vifaa vya Ofisi", ExpenseCategoryCatalog.displayLabel("OFFICE_SUPPLIES", true))
        assertEquals("Custom Expense", ExpenseCategoryCatalog.displayLabel("Custom Expense", false))
    }
}

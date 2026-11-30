package space.altavox.domain.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseValidationEngineTest {
    @Test
    fun trimsAndNormalizesExpenseFields() {
        val result = ExpenseValidationEngine.validate(
            "  Office   supplies  ", "  Office   costs ", 125_000, " cash ", "  Receipt 17  "
        )
        assertEquals("Office supplies", result.title)
        assertEquals("Office costs", result.category)
        assertEquals("CASH", result.paymentMethod)
        assertEquals("Receipt 17", result.notes)
    }

    @Test
    fun rejectsShortTitleAndCategory() {
        assertTrue(runCatching { ExpenseValidationEngine.validate("x", "Office", 100, "CASH", "") }.isFailure)
        assertTrue(runCatching { ExpenseValidationEngine.validate("Fuel", "x", 100, "CASH", "") }.isFailure)
    }

    @Test
    fun rejectsZeroOrNegativeAmount() {
        assertTrue(runCatching { ExpenseValidationEngine.validate("Fuel", "Travel", 0, "CASH", "") }.isFailure)
        assertTrue(runCatching { ExpenseValidationEngine.validate("Fuel", "Travel", -1, "CASH", "") }.isFailure)
    }

    @Test
    fun rejectsMissingPaymentMethodAndOversizedNotes() {
        assertTrue(runCatching { ExpenseValidationEngine.validate("Fuel", "Travel", 100, "", "") }.isFailure)
        assertTrue(runCatching { ExpenseValidationEngine.validate("Fuel", "Travel", 100, "CASH", "x".repeat(301)) }.isFailure)
    }

    @Test
    fun acceptsMaximumSupportedFieldLengths() {
        val result = ExpenseValidationEngine.validate("T".repeat(140), "C".repeat(80), Long.MAX_VALUE, "M".repeat(40), "N".repeat(300))
        assertEquals(140, result.title.length)
        assertEquals(80, result.category.length)
        assertEquals(300, result.notes.length)
    }

    @Test
    fun mapsLocalizedCategoryLabelsToStableCodes() {
        assertEquals(
            ExpenseCategoryCatalog.OFFICE_SUPPLIES,
            ExpenseValidationEngine.validate("Printer ink", "Office Supplies", 5_000, "CASH", "").category
        )
        assertEquals(
            ExpenseCategoryCatalog.OFFICE_SUPPLIES,
            ExpenseValidationEngine.validate("Wino", "Vifaa vya Ofisi", 5_000, "CASH", "").category
        )
        assertEquals(
            ExpenseCategoryCatalog.OFFICE_SUPPLIES,
            ExpenseValidationEngine.validate("Paper", "office_supplies", 5_000, "CASH", "").category
        )
    }

    @Test
    fun keepsCustomCategoriesAsNormalizedCustomText() {
        assertEquals(
            "Special Workshop Cost",
            ExpenseValidationEngine.validate("Repair", "  Special   Workshop Cost ", 8_000, "CASH", "").category
        )
    }

    @Test
    fun stableExpenseIdIsDeterministicForTheSameBusinessBranchAndKey() {
        val first = ExpenseValidationEngine.stableExpenseId("biz-1", "branch-1", "expense-request-0001")
        val retry = ExpenseValidationEngine.stableExpenseId("biz-1", "branch-1", "expense-request-0001")
        assertEquals(first, retry)
        assertTrue(first.startsWith("exp_"))
    }

    @Test
    fun stableExpenseIdIsScopedToBusinessAndBranch() {
        val original = ExpenseValidationEngine.stableExpenseId("biz-1", "branch-1", "expense-request-0001")
        assertTrue(original != ExpenseValidationEngine.stableExpenseId("biz-2", "branch-1", "expense-request-0001"))
        assertTrue(original != ExpenseValidationEngine.stableExpenseId("biz-1", "branch-2", "expense-request-0001"))
    }

    @Test
    fun stableExpenseIdRejectsInvalidIdempotencyKeys() {
        assertTrue(runCatching { ExpenseValidationEngine.stableExpenseId("biz", "branch", "short") }.isFailure)
        assertTrue(runCatching { ExpenseValidationEngine.stableExpenseId("", "branch", "expense-request-0001") }.isFailure)
    }
}

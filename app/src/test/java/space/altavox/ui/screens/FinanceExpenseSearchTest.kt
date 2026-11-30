package space.altavox.ui.screens

import space.altavox.domain.model.Expense
import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceExpenseSearchTest {
    @Test
    fun filtersByReferenceVendorCategoryAndDescriptionWithoutCaseSensitivity() {
        val toner = Expense(
            id = "exp-1",
            expenseNumber = "EXP-2026-014",
            title = "Printer toner",
            category = "OFFICE_SUPPLIES",
            firmName = "Mlimani Stationers",
            paymentMethod = "CASH",
            expenseDateIso = "2026-11-20",
            notes = "Front counter"
        )
        val fuel = Expense(
            id = "exp-2",
            expenseNumber = "EXP-2026-015",
            title = "Delivery fuel",
            category = "TRANSPORT",
            firmName = "City Fuel",
            paymentMethod = "MPESA"
        )
        val expenses = listOf(toner, fuel)

        assertEquals(listOf(toner), filterExpenseRecords(expenses, "mlimani"))
        assertEquals(listOf(toner), filterExpenseRecords(expenses, "OFFICE_SUPPLIES"))
        assertEquals(listOf(fuel), filterExpenseRecords(expenses, "2026-015"))
        assertEquals(expenses, filterExpenseRecords(expenses, "  "))
    }
}

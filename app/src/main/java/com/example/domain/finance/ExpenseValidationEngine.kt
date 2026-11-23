package com.example.domain.finance

data class ValidatedExpenseInput(
    val title: String,
    val category: String,
    val amountMinor: Long,
    val paymentMethod: String,
    val notes: String
)

/** Normalizes and validates expense input before it reaches Firestore or the general ledger. */
object ExpenseValidationEngine {
    fun validate(
        title: String,
        category: String,
        amountMinor: Long,
        paymentMethod: String,
        notes: String
    ): ValidatedExpenseInput {
        val safeTitle = title.trim().replace(Regex("\\s+"), " ")
        val safeCategory = ExpenseCategoryCatalog.normalizeCodeOrCustom(category)
        val safeMethod = paymentMethod.trim().uppercase()
        val safeNotes = notes.trim()

        require(safeTitle.length in 2..140) { "Expense title must contain 2–140 characters." }
        require(safeCategory.length in 2..80) { "Expense category must contain 2–80 characters." }
        require(amountMinor > 0L) { "Expense amount must be greater than zero." }
        require(safeMethod.length in 2..40) { "Choose a valid expense payment method." }
        require(safeNotes.length <= 300) { "Expense notes cannot exceed 300 characters." }

        return ValidatedExpenseInput(
            title = safeTitle,
            category = safeCategory,
            amountMinor = amountMinor,
            paymentMethod = safeMethod,
            notes = safeNotes
        )
    }
}

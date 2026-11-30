package space.altavox.domain.finance

import java.security.MessageDigest

data class ValidatedExpenseInput(
    val title: String,
    val category: String,
    val amountMinor: Long,
    val paymentMethod: String,
    val notes: String
)

/** Normalizes and validates expense input before it reaches Firestore or the general ledger. */
object ExpenseValidationEngine {
    /**
     * Produces a deterministic expense document ID for a caller-supplied retry key.
     * The same key is scoped to one business and branch, preventing duplicate postings on retries.
     */
    fun stableExpenseId(businessId: String, branchId: String, idempotencyKey: String): String {
        val safeBusiness = businessId.trim()
        val safeBranch = branchId.trim()
        val safeKey = idempotencyKey.trim()
        require(safeBusiness.isNotEmpty()) { "Business ID is required for expense idempotency." }
        require(safeBranch.isNotEmpty()) { "Branch ID is required for expense idempotency." }
        require(safeKey.length in 8..160) { "Expense idempotency key must contain 8–160 characters." }
        val canonical = "$safeBusiness|$safeBranch|$safeKey"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        val token = digest.take(16).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return "exp_$token"
    }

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

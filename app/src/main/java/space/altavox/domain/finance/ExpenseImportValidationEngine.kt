package space.altavox.domain.finance

import space.altavox.domain.model.Expense

data class ExpenseImportCandidate(
    val expenseNumber: String = "",
    val expenseDateIso: String = "",
    val expenseTimeLabel: String = "",
    val firmName: String = "",
    val title: String = "",
    val category: String = ExpenseCategoryCatalog.OPERATIONS,
    val paymentMethod: String = "CASH",
    val amountMinor: Long = 0L,
    val taxEnabled: Boolean = false,
    val taxMinor: Long = 0L,
    val notes: String = ""
)

enum class ExpenseImportRejection {
    MISSING_TITLE,
    INVALID_TITLE_LENGTH,
    INVALID_CATEGORY,
    INVALID_AMOUNT,
    INVALID_TAX,
    INVALID_PAYMENT_METHOD,
    NOTES_TOO_LONG,
    DUPLICATE_EXPENSE_NUMBER
}

data class ExpenseImportRejectionRow(
    val rowNumber: Int,
    val candidate: ExpenseImportCandidate,
    val reasons: Set<ExpenseImportRejection>
)

data class ExpenseImportValidationResult(
    val accepted: List<ExpenseImportCandidate>,
    val rejected: List<ExpenseImportRejectionRow>
) {
    val totalRows: Int get() = accepted.size + rejected.size
}

/**
 * Pure preflight validation for CSV / Excel expense uploads aligned with Firestore rules (`isValidExpense`).
 */
object ExpenseImportValidationEngine {
    fun normalizePaymentMethod(raw: String): String {
        val cleaned = raw.trim().uppercase().replace('-', '_').replace(' ', '_')
        if (cleaned.isBlank()) return "CASH"
        return when (cleaned) {
            "TASLIMU", "CASH_DRAWER" -> "CASH"
            "BANK", "EFT", "WIRE", "RTGS", "CRDB", "NMB", "NBC" -> "BANK_TRANSFER"
            "M_PESA", "VODACOM", "VODACOM_MPESA" -> "MPESA"
            "AIRTEL" -> "AIRTEL_MONEY"
            "TIGO", "TIGOPESA", "MIXX", "YAS" -> "MIXX_BY_YAS"
            "HALOTEL" -> "HALOPESA"
            "MOBILE", "MOBILE_MONEY" -> "MPESA"
            else -> cleaned
        }
    }

    fun validate(
        incoming: List<ExpenseImportCandidate>,
        existing: List<Expense> = emptyList()
    ): ExpenseImportValidationResult {
        val knownNumbers = existing
            .mapNotNull { it.expenseNumber.trim().takeIf(String::isNotBlank)?.lowercase() }
            .toMutableSet()

        val accepted = mutableListOf<ExpenseImportCandidate>()
        val rejected = mutableListOf<ExpenseImportRejectionRow>()

        incoming.forEachIndexed { index, raw ->
            val safeTitle = raw.title.trim().replace(Regex("\\s+"), " ")
            val safeCategory = ExpenseCategoryCatalog.normalizeCodeOrCustom(
                raw.category.ifBlank { ExpenseCategoryCatalog.OPERATIONS }
            )
            val safeMethod = normalizePaymentMethod(raw.paymentMethod)
            val safeNotes = raw.notes.trim()
            val safeNumber = raw.expenseNumber.trim().take(48)
            val safeDate = raw.expenseDateIso.trim().take(32)
            val safeTime = raw.expenseTimeLabel.trim().take(32)
            val safeFirm = raw.firmName.trim().take(120)
            val safeTaxMinor = if (raw.taxEnabled || raw.taxMinor > 0L) raw.taxMinor else 0L
            val safeTaxEnabled = raw.taxEnabled || safeTaxMinor > 0L

            val reasons = linkedSetOf<ExpenseImportRejection>()
            if (safeTitle.isBlank()) {
                reasons += ExpenseImportRejection.MISSING_TITLE
            } else if (safeTitle.length !in 2..140) {
                reasons += ExpenseImportRejection.INVALID_TITLE_LENGTH
            }
            if (safeCategory.length !in 2..80) {
                reasons += ExpenseImportRejection.INVALID_CATEGORY
            }
            if (raw.amountMinor <= 0L) {
                reasons += ExpenseImportRejection.INVALID_AMOUNT
            }
            if (safeTaxMinor < 0L || (raw.amountMinor > 0L && safeTaxMinor > raw.amountMinor)) {
                reasons += ExpenseImportRejection.INVALID_TAX
            }
            if (safeMethod.length !in 2..40) {
                reasons += ExpenseImportRejection.INVALID_PAYMENT_METHOD
            }
            if (safeNotes.length > 300) {
                reasons += ExpenseImportRejection.NOTES_TOO_LONG
            }
            if (safeNumber.isNotBlank() && safeNumber.lowercase() in knownNumbers) {
                reasons += ExpenseImportRejection.DUPLICATE_EXPENSE_NUMBER
            }

            val normalized = raw.copy(
                expenseNumber = safeNumber,
                expenseDateIso = safeDate,
                expenseTimeLabel = safeTime,
                firmName = safeFirm,
                title = safeTitle,
                category = safeCategory,
                paymentMethod = safeMethod,
                taxEnabled = safeTaxEnabled,
                taxMinor = safeTaxMinor.coerceAtLeast(0L),
                notes = safeNotes
            )

            if (reasons.isEmpty()) {
                if (safeNumber.isNotBlank()) {
                    knownNumbers += safeNumber.lowercase()
                }
                accepted += normalized
            } else {
                rejected += ExpenseImportRejectionRow(index + 2, normalized, reasons)
            }
        }
        return ExpenseImportValidationResult(accepted, rejected)
    }
}

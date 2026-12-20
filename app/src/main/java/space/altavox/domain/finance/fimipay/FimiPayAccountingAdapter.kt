package space.altavox.domain.finance.fimipay

import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BuiltJournalPayload
import space.altavox.domain.finance.JournalLineInput

/**
 * Double-entry accounting adapter for FimiPay transactions using:
 * - 1022 FimiPay Clearing Account (ASSET, DEBIT)
 * - 6050 Payment Processing Fees (EXPENSE, DEBIT)
 * - 1020 Bank & Mobile Money Clearing (ASSET, DEBIT)
 * - 1200 Accounts Receivable (ASSET, DEBIT)
 * - 4000 Sales Revenue (REVENUE, CREDIT)
 * - 2100 Output VAT Payable (LIABILITY, CREDIT)
 */
object FimiPayAccountingAdapter {
    const val ACCOUNT_CLEARING_CODE = "1022"
    const val ACCOUNT_CLEARING_NAME = "FimiPay Clearing Account"
    const val ACCOUNT_FEES_CODE = "6050"
    const val ACCOUNT_FEES_NAME = "Payment Processing Fees"

    fun buildCollectionJournal(
        txId: String,
        reference: String,
        amountMinor: Long,
        vatMinor: Long = 0L,
        feeMinor: Long = 0L
    ): BuiltJournalPayload {
        require(amountMinor > 0L) { "Collection amount must be positive." }
        require(vatMinor in 0L..amountMinor) { "VAT must be within [0, amount]." }
        require(feeMinor in 0L..amountMinor) { "Fee must be within [0, amount]." }

        val netRevenue = amountMinor - vatMinor
        val lines = mutableListOf(
            JournalLineInput(ACCOUNT_CLEARING_CODE, ACCOUNT_CLEARING_NAME, debitMinor = amountMinor)
        )
        if (netRevenue > 0L) {
            lines.add(JournalLineInput("4000", "Sales Revenue", creditMinor = netRevenue))
        }
        if (vatMinor > 0L) {
            lines.add(JournalLineInput("2100", "Output VAT Payable", creditMinor = vatMinor))
        }
        if (feeMinor > 0L) {
            lines.add(JournalLineInput(ACCOUNT_FEES_CODE, ACCOUNT_FEES_NAME, debitMinor = feeMinor))
            lines.add(JournalLineInput(ACCOUNT_CLEARING_CODE, ACCOUNT_CLEARING_NAME, creditMinor = feeMinor))
        }
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-FP-${reference.takeLast(8)}",
            sourceType = "FIMIPAY_COLLECTION",
            sourceId = txId,
            description = "FimiPay verified collection $reference",
            rawLines = lines
        )
    }

    fun buildDebtRepaymentJournal(
        txId: String,
        reference: String,
        customerName: String,
        amountMinor: Long,
        feeMinor: Long = 0L
    ): BuiltJournalPayload {
        require(amountMinor > 0L) { "Debt repayment must be positive." }
        require(feeMinor in 0L..amountMinor) { "Fee must be within [0, amount]." }
        val lines = mutableListOf(
            JournalLineInput(ACCOUNT_CLEARING_CODE, ACCOUNT_CLEARING_NAME, debitMinor = amountMinor),
            JournalLineInput("1200", "Accounts Receivable", creditMinor = amountMinor)
        )
        if (feeMinor > 0L) {
            lines.add(JournalLineInput(ACCOUNT_FEES_CODE, ACCOUNT_FEES_NAME, debitMinor = feeMinor))
            lines.add(JournalLineInput(ACCOUNT_CLEARING_CODE, ACCOUNT_CLEARING_NAME, creditMinor = feeMinor))
        }
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-FP-DR-${reference.takeLast(6)}",
            sourceType = "FIMIPAY_DEBT_REPAYMENT",
            sourceId = txId,
            description = "FimiPay verified debt repayment ($customerName) $reference",
            rawLines = lines
        )
    }

    fun buildSettlementJournal(
        settlementId: String,
        settlementRef: String,
        grossMinor: Long,
        feesMinor: Long = 0L
    ): BuiltJournalPayload {
        require(grossMinor > 0L) { "Settlement gross must be positive." }
        require(feesMinor in 0L..grossMinor) { "Settlement fees must be within [0, gross]." }
        val netBankDebit = grossMinor - feesMinor
        val lines = mutableListOf<JournalLineInput>()
        if (netBankDebit > 0L) {
            lines.add(JournalLineInput("1020", "Bank & Mobile Money Clearing", debitMinor = netBankDebit))
        }
        if (feesMinor > 0L) {
            lines.add(JournalLineInput(ACCOUNT_FEES_CODE, ACCOUNT_FEES_NAME, debitMinor = feesMinor))
        }
        lines.add(JournalLineInput(ACCOUNT_CLEARING_CODE, ACCOUNT_CLEARING_NAME, creditMinor = grossMinor))
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-FP-ST-${settlementRef.takeLast(6)}",
            sourceType = "FIMIPAY_SETTLEMENT",
            sourceId = settlementId,
            description = "FimiPay settlement payout $settlementRef",
            rawLines = lines
        )
    }

    fun buildRefundJournal(
        refundId: String,
        reference: String,
        refundAmountMinor: Long,
        reverseReceivable: Boolean = false
    ): BuiltJournalPayload {
        require(refundAmountMinor > 0L) { "Refund amount must be positive." }
        val debitCode = if (reverseReceivable) "1200" else "4000"
        val debitName = if (reverseReceivable) "Accounts Receivable" else "Sales Revenue"
        return AccountingEngine.buildValidatedJournal(
            entryNumber = "JRN-FP-RF-${refundId.takeLast(6)}",
            sourceType = "FIMIPAY_REFUND",
            sourceId = refundId,
            description = "FimiPay refund reversal $reference",
            rawLines = listOf(
                JournalLineInput(debitCode, debitName, debitMinor = refundAmountMinor),
                JournalLineInput(ACCOUNT_CLEARING_CODE, ACCOUNT_CLEARING_NAME, creditMinor = refundAmountMinor)
            )
        )
    }
}

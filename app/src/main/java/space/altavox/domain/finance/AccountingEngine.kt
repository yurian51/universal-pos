package space.altavox.domain.finance

import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import kotlin.math.max
import kotlin.math.min

data class JournalLineInput(
    val accountCode: String,
    val accountName: String,
    val debitMinor: Long = 0L,
    val creditMinor: Long = 0L
) {
    fun toMap(): Map<String, Any> = mapOf(
        "accountCode" to accountCode,
        "accountName" to accountName,
        "debitMinor" to debitMinor,
        "creditMinor" to creditMinor
    )
}

data class BuiltJournalPayload(
    val entryNumber: String,
    val sourceType: String,
    val sourceId: String,
    val description: String,
    val totalDebitMinor: Long,
    val totalCreditMinor: Long,
    val lines: List<Map<String, Any>>
)

data class TrialBalanceRow(
    val accountCode: String,
    val accountName: String,
    val accountType: String,
    val debitTotalMinor: Long,
    val creditTotalMinor: Long,
    val netBalanceMinor: Long
)

data class BalanceSheetSummary(
    val totalAssetsMinor: Long,
    val totalLiabilitiesMinor: Long,
    val retainedEarningsMinor: Long,
    val totalLiabilitiesAndEquityMinor: Long,
    val isBalanced: Boolean
)

object AccountingEngine {

    private fun safeLongSum(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            total = try {
                Math.addExact(total, value)
            } catch (_: ArithmeticException) {
                throw IllegalArgumentException("Journal total exceeds the supported 64-bit range.")
            }
        }
        return total
    }

    data class AccountSpec(
        val code: String,
        val name: String,
        val accountType: String,
        val normalSide: String
    )

    val DEFAULT_ACCOUNTS = listOf(
        AccountSpec("1010", "Cash on Hand & Drawer", "ASSET", "DEBIT"),
        AccountSpec("1020", "Bank & Mobile Money Clearing", "ASSET", "DEBIT"),
        AccountSpec("1022", "FimiPay Clearing Account", "ASSET", "DEBIT"),
        AccountSpec("1025", "Cheques in Hand", "ASSET", "DEBIT"),
        AccountSpec("1200", "Accounts Receivable", "ASSET", "DEBIT"),
        AccountSpec("1300", "Inventory Asset", "ASSET", "DEBIT"),
        AccountSpec("2010", "Accounts Payable", "LIABILITY", "CREDIT"),
        AccountSpec("2100", "Output VAT Payable", "LIABILITY", "CREDIT"),
        AccountSpec("4000", "Sales Revenue", "REVENUE", "CREDIT"),
        AccountSpec("4100", "Other Income", "REVENUE", "CREDIT"),
        AccountSpec("5000", "Cost of Goods Sold", "EXPENSE", "DEBIT"),
        AccountSpec("6000", "Operating Expenses", "EXPENSE", "DEBIT"),
        AccountSpec("6050", "Payment Processing Fees", "EXPENSE", "DEBIT")
    )

    fun buildValidatedJournal(
        entryNumber: String,
        sourceType: String,
        sourceId: String,
        description: String,
        rawLines: List<JournalLineInput>
    ): BuiltJournalPayload {
        val lines = rawLines.filter { it.debitMinor > 0L || it.creditMinor > 0L }
        require(lines.isNotEmpty()) { "Journal entry must contain at least one non-zero line." }
        for (line in lines) {
            require(line.debitMinor >= 0L && line.creditMinor >= 0L) { "Negative debit/credit is prohibited." }
            require(!(line.debitMinor > 0L && line.creditMinor > 0L)) {
                "Journal line ${line.accountCode} cannot have both debit and credit."
            }
        }
        val totalDebit = safeLongSum(lines.map { it.debitMinor })
        val totalCredit = safeLongSum(lines.map { it.creditMinor })
        require(totalDebit > 0L && totalDebit == totalCredit) {
            "Double-entry invariant violated: TOTAL DEBITS ($totalDebit) != TOTAL CREDITS ($totalCredit)."
        }
        return BuiltJournalPayload(
            entryNumber = entryNumber,
            sourceType = sourceType,
            sourceId = sourceId,
            description = description.take(240),
            totalDebitMinor = totalDebit,
            totalCreditMinor = totalCredit,
            lines = lines.map { it.toMap() }
        )
    }

    fun buildSaleJournal(
        saleId: String,
        receiptNumber: String,
        totals: SaleTotals,
        payments: List<SplitPaymentEntry>
    ): BuiltJournalPayload {
        require(totals.totalMinor > 0L) { "Sale total must be positive." }
        require(totals.taxMinor >= 0L && totals.taxMinor <= totals.totalMinor) {
            "Sale tax must be non-negative and cannot exceed the sale total."
        }
        require(totals.costOfGoodsMinor >= 0L) { "Cost of goods cannot be negative." }
        require(payments.all { it.amountMinor >= 0L }) { "Payment amounts cannot be negative." }
        val tenderedTotal = safeLongSum(payments.map { it.amountMinor })
        require(tenderedTotal >= totals.totalMinor) {
            "Sale payments ($tenderedTotal) do not cover the total (${totals.totalMinor}); unpaid balances must be posted to receivables separately."
        }

        val lines = mutableListOf<JournalLineInput>()
        var remainingToAllocate = totals.totalMinor

        // Allocate settled payment tender against total due (ignoring cash change over-tender)
        val nonCash = payments.filter { it.method != PaymentMethod.CASH }
        val cashTendered = safeLongSum(payments.filter { it.method == PaymentMethod.CASH }.map { it.amountMinor })

        var arDebit = 0L
        var clearingDebit = 0L
        for (p in nonCash) {
            val take = min(remainingToAllocate, max(0L, p.amountMinor))
            if (take > 0L) {
                if (p.method == PaymentMethod.CUSTOMER_CREDIT) {
                    arDebit += take
                } else {
                    clearingDebit += take
                }
                remainingToAllocate -= take
            }
        }
        val cashNetDebit = min(remainingToAllocate, max(0L, cashTendered))
        remainingToAllocate -= cashNetDebit

        if (cashNetDebit > 0L) {
            lines.add(JournalLineInput("1010", "Cash on Hand & Drawer", debitMinor = cashNetDebit))
        }
        if (clearingDebit > 0L) {
            lines.add(JournalLineInput("1020", "Bank & Mobile Money Clearing", debitMinor = clearingDebit))
        }
        if (arDebit > 0L) {
            lines.add(JournalLineInput("1200", "Accounts Receivable", debitMinor = arDebit))
        }

        val netRevenue = max(0L, totals.totalMinor - totals.taxMinor)
        if (netRevenue > 0L) {
            lines.add(JournalLineInput("4000", "Sales Revenue", creditMinor = netRevenue))
        }
        if (totals.taxMinor > 0L) {
            lines.add(JournalLineInput("2100", "Output VAT Payable", creditMinor = totals.taxMinor))
        }

        if (totals.costOfGoodsMinor > 0L) {
            lines.add(JournalLineInput("5000", "Cost of Goods Sold", debitMinor = totals.costOfGoodsMinor))
            lines.add(JournalLineInput("1300", "Inventory Asset", creditMinor = totals.costOfGoodsMinor))
        }

        return buildValidatedJournal(
            entryNumber = "JRN-S-${receiptNumber.takeLast(8)}",
            sourceType = "SALE",
            sourceId = saleId,
            description = "POS Sale $receiptNumber",
            rawLines = lines
        )
    }

    fun buildRefundJournal(
        refundId: String,
        receiptNumber: String,
        refundAmountMinor: Long,
        saleTotalMinor: Long,
        saleTaxMinor: Long,
        cogsRestoreMinor: Long,
        creditAccountCode: String = "1010",
        creditAccountName: String = "Cash on Hand & Drawer"
    ): BuiltJournalPayload {
        val proportionalTax = if (saleTotalMinor > 0L) {
            java.math.BigDecimal.valueOf(saleTaxMinor)
                .multiply(java.math.BigDecimal.valueOf(refundAmountMinor), java.math.MathContext.DECIMAL128)
                .divide(java.math.BigDecimal.valueOf(saleTotalMinor), 0, java.math.RoundingMode.HALF_UP)
                .toLong()
                .coerceIn(0L, refundAmountMinor)
        } else 0L
        val revenueReversal = max(0L, refundAmountMinor - proportionalTax)

        val lines = mutableListOf<JournalLineInput>()
        if (revenueReversal > 0L) {
            lines.add(JournalLineInput("4000", "Sales Revenue", debitMinor = revenueReversal))
        }
        if (proportionalTax > 0L) {
            lines.add(JournalLineInput("2100", "Output VAT Payable", debitMinor = proportionalTax))
        }
        lines.add(JournalLineInput(creditAccountCode, creditAccountName, creditMinor = refundAmountMinor))

        if (cogsRestoreMinor > 0L) {
            lines.add(JournalLineInput("1300", "Inventory Asset", debitMinor = cogsRestoreMinor))
            lines.add(JournalLineInput("5000", "Cost of Goods Sold", creditMinor = cogsRestoreMinor))
        }

        return buildValidatedJournal(
            entryNumber = "JRN-R-${refundId.takeLast(6)}",
            sourceType = "REFUND",
            sourceId = refundId,
            description = "Refund for $receiptNumber",
            rawLines = lines
        )
    }

    fun buildCustomerCreditPaymentJournal(
        paymentRefId: String,
        customerName: String,
        amountMinor: Long
    ): BuiltJournalPayload {
        return buildValidatedJournal(
            entryNumber = "JRN-CR-${paymentRefId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = paymentRefId,
            description = "Customer credit settlement: $customerName",
            rawLines = listOf(
                JournalLineInput("1010", "Cash on Hand & Drawer", debitMinor = amountMinor),
                JournalLineInput("1200", "Accounts Receivable", creditMinor = amountMinor)
            )
        )
    }

    fun buildPurchaseReceiveJournal(
        purchaseId: String,
        poNumber: String,
        totalCostMinor: Long,
        paidMinor: Long
    ): BuiltJournalPayload {
        val cappedPaid = paidMinor.coerceIn(0L, totalCostMinor)
        val apCredit = max(0L, totalCostMinor - cappedPaid)
        val lines = mutableListOf(
            JournalLineInput("1300", "Inventory Asset", debitMinor = totalCostMinor)
        )
        if (cappedPaid > 0L) {
            lines.add(JournalLineInput("1010", "Cash on Hand & Drawer", creditMinor = cappedPaid))
        }
        if (apCredit > 0L) {
            lines.add(JournalLineInput("2010", "Accounts Payable", creditMinor = apCredit))
        }
        return buildValidatedJournal(
            entryNumber = "JRN-PO-${poNumber.takeLast(6)}",
            sourceType = "PURCHASE",
            sourceId = purchaseId,
            description = "Goods Received Note $poNumber",
            rawLines = lines
        )
    }

    fun buildExpenseJournal(
        expenseId: String,
        title: String,
        amountMinor: Long,
        paymentMethod: String
    ): BuiltJournalPayload {
        val creditCode = if (paymentMethod.equals("CASH", ignoreCase = true)) "1010" else "1020"
        val creditName = if (creditCode == "1010") "Cash on Hand & Drawer" else "Bank & Mobile Money Clearing"
        return buildValidatedJournal(
            entryNumber = "JRN-EX-${expenseId.takeLast(6)}",
            sourceType = "EXPENSE",
            sourceId = expenseId,
            description = "Expense: $title",
            rawLines = listOf(
                JournalLineInput("6000", "Operating Expenses", debitMinor = amountMinor),
                JournalLineInput(creditCode, creditName, creditMinor = amountMinor)
            )
        )
    }

    fun buildPartyPaymentJournal(
        paymentId: String,
        direction: String,
        partyName: String,
        amountMinor: Long,
        method: String
    ): BuiltJournalPayload {
        val settleCode = when {
            method.equals("CASH", ignoreCase = true) -> "1010" to "Cash on Hand & Drawer"
            method.equals("CHEQUE", ignoreCase = true) -> "1025" to "Cheques in Hand"
            else -> "1020" to "Bank & Mobile Money Clearing"
        }
        return if (direction == "IN") {
            buildValidatedJournal(
                entryNumber = "JRN-PI-${paymentId.takeLast(6)}",
                sourceType = "ADJUSTMENT",
                sourceId = paymentId,
                description = "Payment-In from $partyName ($method)",
                rawLines = listOf(
                    JournalLineInput(settleCode.first, settleCode.second, debitMinor = amountMinor),
                    JournalLineInput("1200", "Accounts Receivable", creditMinor = amountMinor)
                )
            )
        } else {
            buildValidatedJournal(
                entryNumber = "JRN-POU-${paymentId.takeLast(6)}",
                sourceType = "ADJUSTMENT",
                sourceId = paymentId,
                description = "Payment-Out to $partyName ($method)",
                rawLines = listOf(
                    JournalLineInput("2010", "Accounts Payable", debitMinor = amountMinor),
                    JournalLineInput(settleCode.first, settleCode.second, creditMinor = amountMinor)
                )
            )
        }
    }

    fun buildPartyPaymentReversalJournal(
        reversalId: String,
        originalReceiptNumber: String,
        partyName: String,
        amountMinor: Long,
        method: String,
        reason: String
    ): BuiltJournalPayload {
        val settleCode = when {
            method.equals("CASH", ignoreCase = true) -> "1010" to "Cash on Hand & Drawer"
            method.equals("CHEQUE", ignoreCase = true) -> "1025" to "Cheques in Hand"
            else -> "1020" to "Bank & Mobile Money Clearing"
        }
        return buildValidatedJournal(
            entryNumber = "JRN-REV-${reversalId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = reversalId,
            description = "Reversal $originalReceiptNumber ($partyName): ${reason.take(80)}",
            rawLines = listOf(
                JournalLineInput("1200", "Accounts Receivable", debitMinor = amountMinor),
                JournalLineInput(settleCode.first, settleCode.second, creditMinor = amountMinor)
            )
        )
    }

    fun buildPurchaseReturnJournal(
        returnId: String,
        returnNumber: String,
        supplierName: String,
        totalAmountMinor: Long,
        refundCashMinor: Long
    ): BuiltJournalPayload {
        val cashRecv = refundCashMinor.coerceIn(0L, totalAmountMinor)
        val apReduce = max(0L, totalAmountMinor - cashRecv)
        val lines = mutableListOf<JournalLineInput>()
        if (cashRecv > 0L) {
            lines.add(JournalLineInput("1010", "Cash on Hand & Drawer", debitMinor = cashRecv))
        }
        if (apReduce > 0L) {
            lines.add(JournalLineInput("2010", "Accounts Payable", debitMinor = apReduce))
        }
        lines.add(JournalLineInput("1300", "Inventory Asset", creditMinor = totalAmountMinor))
        return buildValidatedJournal(
            entryNumber = "JRN-PR-${returnNumber.takeLast(6)}",
            sourceType = "PURCHASE",
            sourceId = returnId,
            description = "Debit Note $returnNumber ($supplierName)",
            rawLines = lines
        )
    }

    fun buildOtherIncomeJournal(
        incomeId: String,
        title: String,
        amountMinor: Long,
        paymentMethod: String
    ): BuiltJournalPayload {
        val debitCode = if (paymentMethod.equals("CASH", ignoreCase = true)) "1010" else "1020"
        val debitName = if (debitCode == "1010") "Cash on Hand & Drawer" else "Bank & Mobile Money Clearing"
        return buildValidatedJournal(
            entryNumber = "JRN-OI-${incomeId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = incomeId,
            description = "Other Income: $title",
            rawLines = listOf(
                JournalLineInput(debitCode, debitName, debitMinor = amountMinor),
                JournalLineInput("4100", "Other Income", creditMinor = amountMinor)
            )
        )
    }

    fun buildContraTransferJournal(
        transferId: String,
        fromCashToBank: Boolean,
        bankName: String,
        amountMinor: Long
    ): BuiltJournalPayload {
        val lines = if (fromCashToBank) {
            listOf(
                JournalLineInput("1020", "Bank & Mobile Money Clearing", debitMinor = amountMinor),
                JournalLineInput("1010", "Cash on Hand & Drawer", creditMinor = amountMinor)
            )
        } else {
            listOf(
                JournalLineInput("1010", "Cash on Hand & Drawer", debitMinor = amountMinor),
                JournalLineInput("1020", "Bank & Mobile Money Clearing", creditMinor = amountMinor)
            )
        }
        return buildValidatedJournal(
            entryNumber = "JRN-CT-${transferId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = transferId,
            description = if (fromCashToBank) "Contra Deposit: Cash -> $bankName" else "Contra Withdrawal: $bankName -> Cash",
            rawLines = lines
        )
    }

    fun buildChequeClearJournal(
        chequeId: String,
        chequeNumber: String,
        direction: String,
        amountMinor: Long
    ): BuiltJournalPayload {
        val lines = if (direction == "RECEIVED") {
            listOf(
                JournalLineInput("1020", "Bank & Mobile Money Clearing", debitMinor = amountMinor),
                JournalLineInput("1025", "Cheques in Hand", creditMinor = amountMinor)
            )
        } else {
            listOf(
                JournalLineInput("2010", "Accounts Payable", debitMinor = amountMinor),
                JournalLineInput("1020", "Bank & Mobile Money Clearing", creditMinor = amountMinor)
            )
        }
        return buildValidatedJournal(
            entryNumber = "JRN-CHQ-${chequeId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = chequeId,
            description = "Cheque Cleared #$chequeNumber ($direction)",
            rawLines = lines
        )
    }

    fun buildSupplierPaymentJournal(
        voucherId: String,
        supplierName: String,
        amountMinor: Long,
        paymentMethod: String
    ): BuiltJournalPayload = buildPartyPaymentJournal(
        paymentId = voucherId,
        direction = "OUT",
        partyName = supplierName,
        amountMinor = amountMinor,
        method = paymentMethod
    )

    fun buildPurchaseReturnJournal(
        returnId: String,
        poNumber: String,
        returnTotalMinor: Long,
        cashRefundMinor: Long
    ): BuiltJournalPayload = buildPurchaseReturnJournal(
        returnId = returnId,
        returnNumber = poNumber,
        supplierName = poNumber,
        totalAmountMinor = returnTotalMinor,
        refundCashMinor = cashRefundMinor
    )

    fun buildContraTransferJournal(
        transferId: String,
        fromCashToBank: Boolean,
        amountMinor: Long,
        note: String
    ): BuiltJournalPayload = buildContraTransferJournal(
        transferId = transferId,
        fromCashToBank = fromCashToBank,
        bankName = note.ifBlank { "Bank" },
        amountMinor = amountMinor
    )

    fun buildLoanRepaymentJournal(
        repaymentId: String,
        lenderName: String,
        principalPaidMinor: Long,
        interestPaidMinor: Long,
        paymentMethod: String
    ): BuiltJournalPayload {
        val totalOut = max(0L, principalPaidMinor) + max(0L, interestPaidMinor)
        val creditCode = if (paymentMethod.equals("CASH", ignoreCase = true)) "1010" else "1020"
        val creditName = if (creditCode == "1010") "Cash on Hand & Drawer" else "Bank & Mobile Money Clearing"
        val lines = mutableListOf<JournalLineInput>()
        if (principalPaidMinor > 0L) {
            lines.add(JournalLineInput("2100", "Loans & Borrowings Payable", debitMinor = principalPaidMinor))
        }
        if (interestPaidMinor > 0L) {
            lines.add(JournalLineInput("6100", "Loan Interest & Finance Charges", debitMinor = interestPaidMinor))
        }
        lines.add(JournalLineInput(creditCode, creditName, creditMinor = totalOut))
        return buildValidatedJournal(
            entryNumber = "JRN-LN-${repaymentId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = repaymentId,
            description = "Loan Repayment to $lenderName",
            rawLines = lines
        )
    }

    fun buildLoanGivenRepaymentJournal(
        repaymentId: String,
        borrowerName: String,
        principalCollectedMinor: Long,
        interestCollectedMinor: Long,
        paymentMethod: String
    ): BuiltJournalPayload {
        val totalIn = max(0L, principalCollectedMinor) + max(0L, interestCollectedMinor)
        val debitCode = if (paymentMethod.equals("CASH", ignoreCase = true)) "1010" else "1020"
        val debitName = if (debitCode == "1010") "Cash on Hand & Drawer" else "Bank & Mobile Money Clearing"
        val lines = mutableListOf(
            JournalLineInput(debitCode, debitName, debitMinor = totalIn)
        )
        if (principalCollectedMinor > 0L) {
            lines.add(JournalLineInput("1250", "Loans & Advances Receivable", creditMinor = principalCollectedMinor))
        }
        if (interestCollectedMinor > 0L) {
            lines.add(JournalLineInput("4100", "Other Income", creditMinor = interestCollectedMinor))
        }
        return buildValidatedJournal(
            entryNumber = "JRN-LG-${repaymentId.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = repaymentId,
            description = "Loan Recovery from $borrowerName",
            rawLines = lines
        )
    }

    fun buildPartyTransferJournal(
        transferId: String,
        transferNumber: String,
        fromPartyType: String,
        fromPartyName: String,
        toPartyType: String,
        toPartyName: String,
        amountMinor: Long
    ): BuiltJournalPayload {
        val fromCode = if (fromPartyType == "CUSTOMER") "1200" else "2010"
        val fromAccName = if (fromPartyType == "CUSTOMER") "Accounts Receivable" else "Accounts Payable"
        val toCode = if (toPartyType == "CUSTOMER") "1200" else "2010"
        val toAccName = if (toPartyType == "CUSTOMER") "Accounts Receivable" else "Accounts Payable"

        // Moving receivable/payable balance between parties
        val lines = if (fromCode == toCode) {
            // Reclassification across same control account with explicit descriptive contra lines
            listOf(
                JournalLineInput(toCode, "$toAccName ($toPartyName)", debitMinor = amountMinor),
                JournalLineInput(fromCode, "$fromAccName ($fromPartyName)", creditMinor = amountMinor)
            )
        } else {
            listOf(
                JournalLineInput(toCode, toAccName, debitMinor = amountMinor),
                JournalLineInput(fromCode, fromAccName, creditMinor = amountMinor)
            )
        }
        return buildValidatedJournal(
            entryNumber = "JRN-PT-${transferNumber.takeLast(6)}",
            sourceType = "ADJUSTMENT",
            sourceId = transferId,
            description = "Party Transfer $fromPartyName -> $toPartyName",
            rawLines = lines
        )
    }

    fun buildExpenseWithTaxJournal(
        expenseId: String,
        title: String,
        amountMinor: Long,
        taxMinor: Long,
        paymentMethod: String
    ): BuiltJournalPayload {
        val safeTotal = max(1L, amountMinor)
        val safeTax = taxMinor.coerceIn(0L, safeTotal - 1L)
        val netExpense = safeTotal - safeTax
        val creditCode = if (paymentMethod.equals("CASH", ignoreCase = true)) "1010" else "1020"
        val creditName = if (creditCode == "1010") "Cash on Hand & Drawer" else "Bank & Mobile Money Clearing"
        val lines = mutableListOf(
            JournalLineInput("6000", "Operating Expenses", debitMinor = netExpense)
        )
        if (safeTax > 0L) {
            lines.add(JournalLineInput("1400", "Input Tax Recoverable", debitMinor = safeTax))
        }
        lines.add(JournalLineInput(creditCode, creditName, creditMinor = safeTotal))
        return buildValidatedJournal(
            entryNumber = "JRN-EX-${expenseId.takeLast(6)}",
            sourceType = "EXPENSE",
            sourceId = expenseId,
            description = "Expense: $title",
            rawLines = lines
        )
    }

    fun computeTrialBalance(
        accounts: List<LedgerAccount>,
        entries: List<JournalEntry>
    ): List<TrialBalanceRow> {
        val debitMap = mutableMapOf<String, Long>()
        val creditMap = mutableMapOf<String, Long>()
        val nameMap = mutableMapOf<String, String>()
        val typeMap = mutableMapOf<String, String>()

        DEFAULT_ACCOUNTS.forEach {
            nameMap[it.code] = it.name
            typeMap[it.code] = it.accountType
        }
        accounts.forEach {
            nameMap[it.code] = it.name
            typeMap[it.code] = it.accountType
        }

        for (entry in entries) {
            for (line in entry.lines) {
                val code = line["accountCode"] as? String ?: continue
                val name = line["accountName"] as? String
                if (!name.isNullOrBlank() && !nameMap.containsKey(code)) {
                    nameMap[code] = name
                }
                val d = (line["debitMinor"] as? Number)?.toLong() ?: 0L
                val c = (line["creditMinor"] as? Number)?.toLong() ?: 0L
                debitMap[code] = (debitMap[code] ?: 0L) + d
                creditMap[code] = (creditMap[code] ?: 0L) + c
            }
        }

        val allCodes = (nameMap.keys + debitMap.keys + creditMap.keys).distinct().sorted()
        return allCodes.map { code ->
            val d = debitMap[code] ?: 0L
            val c = creditMap[code] ?: 0L
            val type = typeMap[code] ?: "ASSET"
            val net = if (type == "ASSET" || type == "EXPENSE") d - c else c - d
            TrialBalanceRow(
                accountCode = code,
                accountName = nameMap[code] ?: code,
                accountType = type,
                debitTotalMinor = d,
                creditTotalMinor = c,
                netBalanceMinor = net
            )
        }
    }

    fun computeBalanceSheet(trialBalance: List<TrialBalanceRow>): BalanceSheetSummary {
        val assets = trialBalance.filter { it.accountType == "ASSET" }.sumOf { it.netBalanceMinor }
        val liabilities = trialBalance.filter { it.accountType == "LIABILITY" }.sumOf { it.netBalanceMinor }
        val equityDirect = trialBalance.filter { it.accountType == "EQUITY" }.sumOf { it.netBalanceMinor }
        val revenues = trialBalance.filter { it.accountType == "REVENUE" }.sumOf { it.netBalanceMinor }
        val expenses = trialBalance.filter { it.accountType == "EXPENSE" }.sumOf { it.netBalanceMinor }
        val retainedEarnings = equityDirect + (revenues - expenses)
        val totalLiabAndEq = liabilities + retainedEarnings
        return BalanceSheetSummary(
            totalAssetsMinor = assets,
            totalLiabilitiesMinor = liabilities,
            retainedEarningsMinor = retainedEarnings,
            totalLiabilitiesAndEquityMinor = totalLiabAndEq,
            isBalanced = assets == totalLiabAndEq
        )
    }

    data class BankReconciliationSummary(
        val bookBalanceMinor: Long,
        val statementBalanceMinor: Long,
        val totalCount: Int,
        val reconciledCount: Int,
        val unreconciledDepositsMinor: Long,
        val unreconciledWithdrawalsMinor: Long,
        val expectedStatementBalanceMinor: Long,
        val differenceMinor: Long,
        val isMatched: Boolean
    )

    fun summarizeBankReconciliation(
        bookBalanceMinor: Long,
        statementBalanceMinor: Long,
        transactions: List<space.altavox.domain.model.BankTransaction>
    ): BankReconciliationSummary {
        val creditTypes = setOf("OPENING", "DEPOSIT", "TRANSFER_IN", "PAYMENT_IN", "CHEQUE_CLEAR")
        var unreconciledDeposits = 0L
        var unreconciledWithdrawals = 0L
        for (tx in transactions) {
            if (tx.reconciled) continue
            if (tx.type in creditTypes) {
                unreconciledDeposits += tx.amountMinor.coerceAtLeast(0L)
            } else {
                unreconciledWithdrawals += tx.amountMinor.coerceAtLeast(0L)
            }
        }
        val expectedStatement = bookBalanceMinor - unreconciledDeposits + unreconciledWithdrawals
        val diff = statementBalanceMinor - expectedStatement
        return BankReconciliationSummary(
            bookBalanceMinor = bookBalanceMinor,
            statementBalanceMinor = statementBalanceMinor,
            totalCount = transactions.size,
            reconciledCount = transactions.count { it.reconciled },
            unreconciledDepositsMinor = unreconciledDeposits,
            unreconciledWithdrawalsMinor = unreconciledWithdrawals,
            expectedStatementBalanceMinor = expectedStatement,
            differenceMinor = diff,
            isMatched = diff == 0L
        )
    }

    data class PartialGrnPlan(
        val updatedItems: List<Map<String, Any>>,
        val receivedDeltaByProduct: List<Pair<String, Long>>,
        val newlyReceivedValueMinor: Long,
        val supplierPayableAddMinor: Long,
        val prepaidOffsetUsedMinor: Long,
        val nextStatus: String,
        val allReceived: Boolean
    )

    fun planPartialGrn(
        existingItems: List<Map<String, Any>>,
        requestedReceiveQtyByProduct: Map<String, Long>,
        totalCostMinor: Long,
        paidAmountMinor: Long,
        qcStatus: String
    ): PartialGrnPlan {
        var previouslyReceivedValue = 0L
        var newlyReceivedValue = 0L
        val deltas = mutableListOf<Pair<String, Long>>()

        val updated = existingItems.map { item ->
            val pid = item["productId"] as? String ?: ""
            val ordered = (item["orderedQty"] as? Number)?.toLong() ?: 0L
            val prevRec = (item["receivedQty"] as? Number)?.toLong() ?: 0L
            val unitCost = (item["unitCostMinor"] as? Number)?.toLong() ?: 0L
            previouslyReceivedValue += prevRec * unitCost

            val remaining = (ordered - prevRec).coerceAtLeast(0L)
            val requested = (requestedReceiveQtyByProduct[pid] ?: remaining).coerceIn(0L, remaining)
            val acceptedNow = if (qcStatus == "FAILED") 0L else requested
            if (acceptedNow > 0L && pid.isNotBlank()) {
                deltas.add(pid to acceptedNow)
                newlyReceivedValue += acceptedNow * unitCost
            }
            item.toMutableMap().apply {
                put("receivedQty", prevRec + acceptedNow)
            }
        }

        val allDone = updated.all { item ->
            val ord = (item["orderedQty"] as? Number)?.toLong() ?: 0L
            val rec = (item["receivedQty"] as? Number)?.toLong() ?: 0L
            rec >= ord
        }
        val unappliedPaid = (paidAmountMinor - previouslyReceivedValue).coerceAtLeast(0L)
        val paidCoveredNow = minOf(newlyReceivedValue, unappliedPaid)
        val apAdd = (newlyReceivedValue - paidCoveredNow).coerceAtLeast(0L)
        val hasAnyReceived = updated.any { ((it["receivedQty"] as? Number)?.toLong() ?: 0L) > 0L }
        val nextStatus = when {
            allDone -> "RECEIVED"
            hasAnyReceived -> "PARTIAL"
            else -> "ORDERED"
        }
        return PartialGrnPlan(
            updatedItems = updated,
            receivedDeltaByProduct = deltas,
            newlyReceivedValueMinor = newlyReceivedValue,
            supplierPayableAddMinor = apAdd,
            prepaidOffsetUsedMinor = paidCoveredNow,
            nextStatus = nextStatus,
            allReceived = allDone
        )
    }
}

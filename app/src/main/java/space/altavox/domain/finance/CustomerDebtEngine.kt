package space.altavox.domain.finance

import space.altavox.domain.sms.SmsMessageLanguage
import space.altavox.domain.sms.SmsMessageLanguageResolver
import space.altavox.domain.sms.SmsTemplateEngine
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtFollowUpAction
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale

enum class DebtAgingBucket(val label: String, val swahiliLabel: String) {
    CURRENT("Current", "Ndani ya muda"),
    DAYS_1_7("1-7d", "Siku 1-7"),
    DAYS_8_14("8-14d", "Siku 8-14"),
    DAYS_15_30("15-30d", "Siku 15-30"),
    DAYS_31_60("31-60d", "Siku 31-60"),
    DAYS_61_90("61-90d", "Siku 61-90"),
    DAYS_90_PLUS("90+d", "Siku 90+")
}

enum class DebtRecoveryStage(val label: String, val swahiliLabel: String, val order: Int) {
    ON_TIME("On Time", "Ndani ya Muda", 0),
    GENTLE_REMINDER("Gentle Reminder", "Ukumbusho Mpole", 1),
    FOLLOW_UP_CALL("Follow-Up Call", "Simu ya Ufuatiliaji", 2),
    PROMISE_MONITORING("Promise Monitoring", "Ufuatiliaji wa Ahadi", 3),
    CREDIT_HOLD("Credit Hold", "Zuio la Mkopo", 4),
    ESCALATED_NOTICE("Final Notice", "Notisi ya Mwisho", 5);

    companion object {
        fun fromRaw(raw: String): DebtRecoveryStage =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: ON_TIME
    }
}

enum class PromiseEvaluationStatus {
    UPCOMING,
    DUE_TODAY,
    MISSED,
    KEPT,
    PARTIAL,
    CANCELLED
}

data class CustomerDebtInvoiceSnapshot(
    val sale: Sale,
    val unpaidMinor: Long,
    val paidMinor: Long,
    val daysOverdue: Long?,
    val bucket: DebtAgingBucket,
    val isDueToday: Boolean,
    val isOverdue: Boolean
)

enum class DebtTimelineEntryType {
    OPENING_BALANCE,
    CREDIT_SALE,
    PAYMENT,
    PAYMENT_REVERSAL,
    PROMISE,
    FOLLOW_UP
}

data class CustomerDebtTimelineEntry(
    val id: String,
    val timestampEpochMs: Long,
    val dateIso: String,
    val type: DebtTimelineEntryType,
    val reference: String,
    val description: String,
    val debitMinor: Long,
    val creditMinor: Long,
    val runningBalanceMinor: Long,
    val isReversed: Boolean = false
)

data class CustomerDebtSummary(
    val customer: Customer,
    val authoritativeOutstandingMinor: Long,
    val overdueMinor: Long,
    val dueTodayMinor: Long,
    val openInvoices: List<CustomerDebtInvoiceSnapshot>,
    val maxDaysOverdue: Long,
    val highestBucket: DebtAgingBucket,
    val activePromises: List<PromiseToPay>,
    val missedPromiseCount: Int,
    val priorityScore: Int,
    val priorityTier: String,
    val suggestedStage: DebtRecoveryStage,
    val agingBreakdown: Map<DebtAgingBucket, Long>
)

data class InvoiceAllocationPlanItem(
    val saleId: String,
    val receiptNumber: String,
    val allocatedMinor: Long,
    val previousPaidMinor: Long,
    val previousDueMinor: Long,
    val newPaidMinor: Long,
    val newDueMinor: Long,
    val newPaymentStatus: String
)

data class DuplicatePhoneMatch(
    val customer: Customer,
    val normalizedPhone: String,
    val matchedPrimary: Boolean
)

data class DebtPortfolioKpis(
    val totalReceivableMinor: Long,
    val overdueMinor: Long,
    val dueTodayMinor: Long,
    val collectedThisMonthMinor: Long,
    val activeDebtorCount: Int,
    val overdueCustomerCount: Int,
    val dueTodayCount: Int,
    val missedPromiseCount: Int,
    val collectionRatePct: Int,
    val agingBreakdown: Map<DebtAgingBucket, Long>
)

object CustomerDebtEngine {

    fun resolvePaymentStatus(totalMinor: Long, paidMinor: Long, dueAmountMinor: Long, saleStatus: String = "COMPLETED"): String {
        if (saleStatus.equals("REFUNDED", ignoreCase = true)) return "REFUNDED"
        if (saleStatus.equals("VOIDED", ignoreCase = true) || saleStatus.equals("CANCELLED", ignoreCase = true)) return "CANCELLED"
        val safeDue = dueAmountMinor.coerceAtLeast(0L)
        val safePaid = paidMinor.coerceAtLeast(0L)
        return when {
            safeDue > 0L && safePaid > 0L -> "PARTIALLY_PAID"
            safeDue > 0L -> "UNPAID"
            else -> "PAID"
        }
    }

    fun saleUnpaidMinor(sale: Sale): Long {
        if (sale.status !in setOf("COMPLETED", "PARTIALLY_REFUNDED", "QUEUED_OFFLINE")) return 0L
        val byDiff = (sale.totalMinor - sale.refundedMinor - sale.paidMinor).coerceAtLeast(0L)
        val explicit = maxOf(sale.dueAmountMinor, sale.balanceDueMinor, sale.balanceMinor).coerceAtLeast(0L)
        val hasExplicitCreditSummary = sale.paymentSummary.contains("CUSTOMER_CREDIT", ignoreCase = true) ||
            sale.paymentSummary.contains("Credit", ignoreCase = true)
        return when {
            explicit > 0L -> explicit
            sale.paymentStatus.equals("PAID", ignoreCase = true) && !hasExplicitCreditSummary -> 0L
            hasExplicitCreditSummary -> byDiff
            sale.paymentStatus in setOf("UNPAID", "PARTIALLY_PAID", "OVERDUE") -> byDiff
            else -> 0L
        }
    }

    /**
     * Builds authoritative, tenant-scoped SMS variables from the customer's open sales.
     * Debt balances are recalculated from sale records; no dates or balances are invented.
     */
    fun buildSmsMessageVariables(
        customer: Customer,
        sales: List<Sale>,
        businessName: String,
        currency: String,
        supportPhone: String,
        languageOverride: String? = null,
        zoneId: ZoneId = ZoneId.of("Africa/Dar_es_Salaam"),
        today: LocalDate = LocalDate.now(zoneId)
    ): Map<String, String> {
        val language = SmsMessageLanguageResolver.resolve(
            manualOverride = languageOverride,
            customerPreference = customer.preferredMessageLanguage,
            defaultLanguage = "sw"
        )
        val openSales = sales.filter {
            it.customerId == customer.id && saleUnpaidMinor(it) > 0L
        }
        val detailsSw = openSales.map { sale ->
            val balance = saleUnpaidMinor(sale)
            val dueDateValid = SmsTemplateEngine.isValidDateInput(sale.dueDateIso)
            val dueDate = if (dueDateValid) {
                SmsTemplateEngine.formatFullDate(sale.dueDateIso, SmsMessageLanguage.SWAHILI)
            } else {
                "tarehe haijawekwa au haijathibitishwa"
            }
            val overdue = if (dueDateValid) {
                CreditControlEngine.daysOverdue(sale.dueDateIso, today)?.coerceAtLeast(0L) ?: 0L
            } else 0L
            val ageDays = sale.createdAt?.toDate()?.toInstant()?.atZone(zoneId)?.toLocalDate()
                ?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0L) }
            val ageLabel = ageDays?.let { it.toString() } ?: "haijathibitishwa"
            val reference = sale.receiptNumber.ifBlank { sale.id }
            val amount = MoneyFormatter.formatAmountOnly(balance, currency)
            val overdueLabel = if (dueDateValid) "kuchelewa siku $overdue" else "hali ya kuchelewa haijathibitishwa"
            "$reference: $currency $amount, umri siku $ageLabel, $overdueLabel, mwisho $dueDate"
        }
        val detailsEn = openSales.map { sale ->
            val balance = saleUnpaidMinor(sale)
            val dueDateValid = SmsTemplateEngine.isValidDateInput(sale.dueDateIso)
            val dueDate = if (dueDateValid) {
                SmsTemplateEngine.formatFullDate(sale.dueDateIso, SmsMessageLanguage.ENGLISH)
            } else {
                "due date not set or unverified"
            }
            val overdue = if (dueDateValid) {
                CreditControlEngine.daysOverdue(sale.dueDateIso, today)?.coerceAtLeast(0L) ?: 0L
            } else 0L
            val ageDays = sale.createdAt?.toDate()?.toInstant()?.atZone(zoneId)?.toLocalDate()
                ?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0L) }
            val ageLabel = ageDays?.let { it.toString() } ?: "unverified"
            val reference = sale.receiptNumber.ifBlank { sale.id }
            val amount = MoneyFormatter.formatAmountOnly(balance, currency)
            val overdueLabel = if (dueDateValid) "overdue $overdue days" else "overdue status unverified"
            "$reference: $currency $amount, age $ageLabel days, $overdueLabel, due $dueDate"
        }
        val details = if (language == SmsMessageLanguage.SWAHILI) detailsSw else detailsEn
        val totalOutstanding = openSales.sumOf { saleUnpaidMinor(it) }
        val customerBalance = customer.outstandingBalanceMinor.coerceAtLeast(0L)
        val debtDataReconciled = openSales.isNotEmpty() && totalOutstanding == customerBalance
        val overdueSales = openSales.filter {
            SmsTemplateEngine.isValidDateInput(it.dueDateIso) &&
                (CreditControlEngine.daysOverdue(it.dueDateIso, today) ?: 0L) > 0L
        }
        val maxAgeDays = openSales.mapNotNull { sale ->
            sale.createdAt?.toDate()?.toInstant()?.atZone(zoneId)?.toLocalDate()
                ?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0L) }
        }.maxOrNull()
        val maxOverdueDays = openSales.filter { SmsTemplateEngine.isValidDateInput(it.dueDateIso) }
            .mapNotNull { CreditControlEngine.daysOverdue(it.dueDateIso, today) }
            .maxOrNull()?.coerceAtLeast(0L) ?: 0L
        val singleSale = openSales.singleOrNull()
        val singleDueDate = singleSale?.dueDateIso?.takeIf { SmsTemplateEngine.isValidDateInput(it) }.orEmpty()
        val totalText = MoneyFormatter.formatAmountOnly(totalOutstanding, currency)
        val support = supportPhone.trim()
        val noDebtText = if (language == SmsMessageLanguage.SWAHILI) "Hakuna deni lililo wazi" else "No open debt"
        return mapOf(
            "business_name" to businessName.ifBlank { "Universal POS" },
            "customer_name" to customer.name.ifBlank { if (language == SmsMessageLanguage.SWAHILI) "Mteja" else "Customer" },
            "currency" to currency,
            "amount" to MoneyFormatter.formatAmountOnly(customerBalance, currency),
            "balance" to MoneyFormatter.formatAmountOnly(customerBalance, currency),
            "remaining_balance" to if (debtDataReconciled) totalText else "",
            "total_outstanding_balance" to if (debtDataReconciled) totalText else "",
            "debt_count" to if (debtDataReconciled) openSales.size.toString() else "",
            "overdue_debt_count" to if (debtDataReconciled) overdueSales.size.toString() else "",
            "debt_age_days" to if (debtDataReconciled) (maxAgeDays?.toString() ?: if (language == SmsMessageLanguage.SWAHILI) "haijathibitishwa" else "unverified") else "",
            "days_overdue" to if (debtDataReconciled) maxOverdueDays.toString() else "",
            "debt_details" to if (debtDataReconciled) details.ifEmpty { noDebtText } else if (language == SmsMessageLanguage.SWAHILI) "Taarifa za madeni hazijakamilika au hazijathibitishwa" else "Debt records are incomplete or unverified",
            "debt_details_sw" to if (debtDataReconciled) detailsSw.ifEmpty { "Hakuna deni lililo wazi" } else "Taarifa za madeni hazijakamilika au hazijathibitishwa",
            "debt_details_en" to if (debtDataReconciled) detailsEn.ifEmpty { "No open debt" } else "Debt records are incomplete or unverified",
            "due_date" to if (debtDataReconciled) singleDueDate else "",
            "reference" to singleSale?.receiptNumber.orEmpty(),
            "invoice_number" to singleSale?.receiptNumber.orEmpty(),
            "business_support_phone" to support,
            "support_contact" to support
        )
    }

    fun normalizeAndFormatPhone(raw: String): Pair<String, String> {
        val normalized = PhoneNormalizer.toE164Tz(raw)
        return if (normalized != null) normalized to "+$normalized" else "" to raw.trim()
    }

    fun findPhoneConflicts(
        phoneInput: String,
        customers: List<Customer>,
        excludeCustomerId: String? = null
    ): List<DuplicatePhoneMatch> {
        val target = PhoneNormalizer.toE164Tz(phoneInput) ?: return emptyList()
        return customers.mapNotNull { c ->
            if (!excludeCustomerId.isNullOrBlank() && c.id == excludeCustomerId) return@mapNotNull null
            val primaryNorm = c.normalizedPhone.ifBlank { PhoneNormalizer.toE164Tz(c.phone).orEmpty() }
            val secondaryNorm = PhoneNormalizer.toE164Tz(c.secondaryPhone).orEmpty()
            when {
                primaryNorm == target -> DuplicatePhoneMatch(c, target, matchedPrimary = true)
                secondaryNorm == target -> DuplicatePhoneMatch(c, target, matchedPrimary = false)
                else -> null
            }
        }
    }

    fun bucketForDaysOverdue(daysOverdue: Long?): DebtAgingBucket = when {
        daysOverdue == null || daysOverdue <= 0L -> DebtAgingBucket.CURRENT
        daysOverdue in 1L..7L -> DebtAgingBucket.DAYS_1_7
        daysOverdue in 8L..14L -> DebtAgingBucket.DAYS_8_14
        daysOverdue in 15L..30L -> DebtAgingBucket.DAYS_15_30
        daysOverdue in 31L..60L -> DebtAgingBucket.DAYS_31_60
        daysOverdue in 61L..90L -> DebtAgingBucket.DAYS_61_90
        else -> DebtAgingBucket.DAYS_90_PLUS
    }

    fun evaluatePromiseStatus(promise: PromiseToPay, today: LocalDate = LocalDate.now()): PromiseEvaluationStatus {
        return when (promise.status.uppercase()) {
            "KEPT" -> PromiseEvaluationStatus.KEPT
            "PARTIAL" -> PromiseEvaluationStatus.PARTIAL
            "CANCELLED" -> PromiseEvaluationStatus.CANCELLED
            else -> {
                val promisedDate = parseLocalDateOrNull(promise.promisedDateIso)
                when {
                    promise.fulfilledAmountMinor >= promise.promisedAmountMinor && promise.promisedAmountMinor > 0L ->
                        PromiseEvaluationStatus.KEPT
                    promisedDate == null -> PromiseEvaluationStatus.UPCOMING
                    promisedDate.isBefore(today) -> PromiseEvaluationStatus.MISSED
                    promisedDate.isEqual(today) -> PromiseEvaluationStatus.DUE_TODAY
                    else -> PromiseEvaluationStatus.UPCOMING
                }
            }
        }
    }

    fun planFifoAllocation(
        paymentAmountMinor: Long,
        openSales: List<Sale>,
        explicitAllocations: Map<String, Long> = emptyMap()
    ): List<InvoiceAllocationPlanItem> {
        var remaining = paymentAmountMinor.coerceAtLeast(0L)
        if (remaining <= 0L) return emptyList()
        val eligibleSales = openSales
            .mapNotNull { sale ->
                val unpaid = saleUnpaidMinor(sale)
                if (unpaid > 0L && sale.id.isNotBlank()) sale to unpaid else null
            }
            .sortedWith(
                compareBy<Pair<Sale, Long>> { it.first.dueDateIso.ifBlank { "9999-12-31" } }
                    .thenBy { it.first.createdAt?.toDate()?.time ?: 0L }
            )

        val result = mutableListOf<InvoiceAllocationPlanItem>()
        if (explicitAllocations.isNotEmpty()) {
            for ((sale, unpaid) in eligibleSales) {
                val requested = explicitAllocations[sale.id] ?: 0L
                val take = minOf(remaining, minOf(unpaid, requested.coerceAtLeast(0L)))
                if (take > 0L) {
                    val newDue = (unpaid - take).coerceAtLeast(0L)
                    val newPaid = (sale.paidMinor + take).coerceAtMost(sale.totalMinor)
                    result.add(
                        InvoiceAllocationPlanItem(
                            saleId = sale.id,
                            receiptNumber = sale.receiptNumber,
                            allocatedMinor = take,
                            previousPaidMinor = sale.paidMinor,
                            previousDueMinor = unpaid,
                            newPaidMinor = newPaid,
                            newDueMinor = newDue,
                            newPaymentStatus = resolvePaymentStatus(sale.totalMinor, newPaid, newDue, sale.status)
                        )
                    )
                    remaining -= take
                }
            }
        }

        if (remaining > 0L && explicitAllocations.isEmpty()) {
            for ((sale, unpaid) in eligibleSales) {
                if (remaining <= 0L) break
                val take = minOf(remaining, unpaid)
                if (take > 0L) {
                    val newDue = (unpaid - take).coerceAtLeast(0L)
                    val newPaid = (sale.paidMinor + take).coerceAtMost(sale.totalMinor)
                    result.add(
                        InvoiceAllocationPlanItem(
                            saleId = sale.id,
                            receiptNumber = sale.receiptNumber,
                            allocatedMinor = take,
                            previousPaidMinor = sale.paidMinor,
                            previousDueMinor = unpaid,
                            newPaidMinor = newPaid,
                            newDueMinor = newDue,
                            newPaymentStatus = resolvePaymentStatus(sale.totalMinor, newPaid, newDue, sale.status)
                        )
                    )
                    remaining -= take
                }
            }
        }
        return result
    }

    fun summarizeCustomerDebt(
        customer: Customer,
        sales: List<Sale>,
        payments: List<PartyPayment>,
        promises: List<PromiseToPay>,
        today: LocalDate = LocalDate.now(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): CustomerDebtSummary {
        val custSales = sales.filter { it.customerId == customer.id }
        val invoices = custSales.mapNotNull { sale ->
            val unpaid = saleUnpaidMinor(sale)
            if (unpaid <= 0L) return@mapNotNull null
            val days = CreditControlEngine.daysOverdue(sale.dueDateIso, today)
            val isDueToday = days == 0L
            val isOverdue = (days ?: 0L) > 0L
            CustomerDebtInvoiceSnapshot(
                sale = sale,
                unpaidMinor = unpaid,
                paidMinor = sale.paidMinor.coerceAtLeast(0L),
                daysOverdue = days,
                bucket = bucketForDaysOverdue(days),
                isDueToday = isDueToday,
                isOverdue = isOverdue
            )
        }.sortedByDescending { it.daysOverdue ?: Long.MIN_VALUE }

        val custPromises = promises.filter { it.customerId == customer.id }
        val activePromises = custPromises.filter { it.status in setOf("OPEN", "PARTIAL", "MISSED") }
        val missedPromiseCount = custPromises.count {
            evaluatePromiseStatus(it, today) == PromiseEvaluationStatus.MISSED
        }

        val agingMap = DebtAgingBucket.entries.associateWith { 0L }.toMutableMap()
        invoices.forEach { inv ->
            agingMap[inv.bucket] = (agingMap[inv.bucket] ?: 0L) + inv.unpaidMinor
        }

        val invoiceOutstandingSum = invoices.sumOf { it.unpaidMinor }
        val authoritativeOutstanding = maxOf(customer.outstandingBalanceMinor.coerceAtLeast(0L), invoiceOutstandingSum)
        val unallocatedResidual = (authoritativeOutstanding - invoiceOutstandingSum).coerceAtLeast(0L)
        if (unallocatedResidual > 0L) {
            agingMap[DebtAgingBucket.CURRENT] = (agingMap[DebtAgingBucket.CURRENT] ?: 0L) + unallocatedResidual
        }

        val overdueMinor = invoices.filter { it.isOverdue }.sumOf { it.unpaidMinor }
        val dueTodayMinor = invoices.filter { it.isDueToday }.sumOf { it.unpaidMinor }
        val maxDays = invoices.mapNotNull { it.daysOverdue }.maxOrNull()?.coerceAtLeast(0L) ?: 0L
        val highestBucket = invoices.maxByOrNull { it.daysOverdue ?: -1L }?.bucket ?: DebtAgingBucket.CURRENT

        val lastPayMs = maxOf(
            customer.lastPaymentEpochMs,
            payments.filter { it.partyId == customer.id && it.direction == "IN" && it.status != "REVERSED" && !it.isReversalEntry }
                .maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L } ?: 0L
        )
        val daysSincePayment = if (lastPayMs > 0L) ((nowEpochMs - lastPayMs) / 86_400_000L).coerceAtLeast(0L) else 30L
        val overdueRatio = if (authoritativeOutstanding > 0L) ((overdueMinor * 40L) / authoritativeOutstanding).toInt() else 0
        val priorityScore = (
            (maxDays.coerceAtMost(90L).toInt() / 2) +
                overdueRatio +
                (missedPromiseCount * 15).coerceAtMost(30) +
                (if (daysSincePayment > 21L && overdueMinor > 0L) 10 else 0)
            ).coerceIn(0, 100)
        val priorityTier = when {
            priorityScore >= 70 -> "HIGH_PRIORITY"
            priorityScore >= 35 -> "MEDIUM_PRIORITY"
            else -> "ROUTINE"
        }

        val suggestedStage = when {
            customer.status.equals("ON_HOLD", ignoreCase = true) -> DebtRecoveryStage.CREDIT_HOLD
            maxDays >= 60L || missedPromiseCount >= 2 -> DebtRecoveryStage.ESCALATED_NOTICE
            activePromises.isNotEmpty() -> DebtRecoveryStage.PROMISE_MONITORING
            maxDays >= 15L -> DebtRecoveryStage.FOLLOW_UP_CALL
            maxDays >= 1L || dueTodayMinor > 0L -> DebtRecoveryStage.GENTLE_REMINDER
            else -> DebtRecoveryStage.ON_TIME
        }

        return CustomerDebtSummary(
            customer = customer,
            authoritativeOutstandingMinor = authoritativeOutstanding,
            overdueMinor = overdueMinor,
            dueTodayMinor = dueTodayMinor,
            openInvoices = invoices,
            maxDaysOverdue = maxDays,
            highestBucket = highestBucket,
            activePromises = activePromises,
            missedPromiseCount = missedPromiseCount,
            priorityScore = priorityScore,
            priorityTier = priorityTier,
            suggestedStage = suggestedStage,
            agingBreakdown = agingMap
        )
    }

    fun buildCustomerTimeline(
        customer: Customer,
        sales: List<Sale>,
        payments: List<PartyPayment>,
        promises: List<PromiseToPay>,
        followUps: List<DebtFollowUpAction>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CustomerDebtTimelineEntry> {
        val rawEvents = mutableListOf<CustomerDebtTimelineEntry>()

        if (customer.openingBalanceMinor > 0L) {
            val ts = customer.createdAt?.toDate()?.time ?: 0L
            val isReceivable = customer.openingBalanceType.equals("RECEIVABLE", ignoreCase = true)
            rawEvents.add(
                CustomerDebtTimelineEntry(
                    id = "open_${customer.id}",
                    timestampEpochMs = ts,
                    dateIso = epochToIso(ts, zoneId),
                    type = DebtTimelineEntryType.OPENING_BALANCE,
                    reference = "OPENING",
                    description = "Opening balance (${customer.openingBalanceType})",
                    debitMinor = if (isReceivable) customer.openingBalanceMinor else 0L,
                    creditMinor = if (!isReceivable) customer.openingBalanceMinor else 0L,
                    runningBalanceMinor = 0L
                )
            )
        }

        sales.filter { it.customerId == customer.id && it.status !in setOf("VOIDED", "CANCELLED") }
            .forEach { sale ->
                val ts = sale.createdAt?.toDate()?.time ?: 0L
                val paidAtCheckout = (sale.totalMinor - sale.refundedMinor - saleUnpaidMinor(sale))
                    .coerceAtLeast(0L)
                    .let { expectedPaid ->
                        // Compute initial credit portion including already settled partial installments
                        val creditSalesMatch = sale.paymentSummary.contains("CUSTOMER_CREDIT", ignoreCase = true) ||
                            sale.paymentSummary.contains("Credit", ignoreCase = true) ||
                            sale.dueAmountMinor > 0L
                        if (!creditSalesMatch && expectedPaid >= sale.totalMinor) 0L else sale.totalMinor - sale.refundedMinor
                    }
                val initialCharge = if (paidAtCheckout > 0L) {
                    val paidFromPayments = payments
                        .filter { p ->
                            p.partyId == customer.id && p.direction == "IN" && p.status != "REVERSED" && !p.isReversalEntry &&
                                (p.linkedDocId == sale.id || p.invoiceAllocations.any {
                                    (it["docId"] ?: it["saleId"] ?: it["invoiceId"]) == sale.id
                                })
                        }
                        .sumOf { allocSumForSale(it, sale.id) }
                    // Debit reflects total invoice minus immediate non-credit tender collected at checkout
                    (saleUnpaidMinor(sale) + paidFromPayments).coerceAtMost(sale.totalMinor)
                } else 0L

                if (initialCharge > 0L) {
                    rawEvents.add(
                        CustomerDebtTimelineEntry(
                            id = "sale_${sale.id}",
                            timestampEpochMs = ts,
                            dateIso = epochToIso(ts, zoneId),
                            type = DebtTimelineEntryType.CREDIT_SALE,
                            reference = sale.receiptNumber.ifBlank { sale.id.take(8) },
                            description = "Credit sale (${sale.paymentSummary.ifBlank { "Credit" }})" +
                                if (sale.dueDateIso.isNotBlank()) " · Due ${sale.dueDateIso.take(10)}" else "",
                            debitMinor = initialCharge,
                            creditMinor = 0L,
                            runningBalanceMinor = 0L
                        )
                    )
                }
            }

        payments.filter { it.partyId == customer.id && it.direction == "IN" }
            .forEach { pay ->
                val ts = pay.createdAt?.toDate()?.time ?: 0L
                val isReversed = pay.status.equals("REVERSED", ignoreCase = true)
                val isRevEntry = pay.isReversalEntry
                rawEvents.add(
                    CustomerDebtTimelineEntry(
                        id = "pay_${pay.id}",
                        timestampEpochMs = ts,
                        dateIso = epochToIso(ts, zoneId),
                        type = if (isRevEntry) DebtTimelineEntryType.PAYMENT_REVERSAL else DebtTimelineEntryType.PAYMENT,
                        reference = pay.receiptNumber.ifBlank { pay.id.take(8) },
                        description = when {
                            isRevEntry -> "Reversal: ${pay.reversalReason.ifBlank { pay.notes }}"
                            isReversed -> "${pay.method} payment (REVERSED: ${pay.reversalReason.ifBlank { "Authorized reversal" }})"
                            else -> "Payment received via ${pay.method}" + if (pay.referenceNo.isNotBlank()) " (${pay.referenceNo})" else ""
                        },
                        debitMinor = if (isRevEntry) pay.amountMinor else 0L,
                        creditMinor = if (isRevEntry || isReversed) 0L else pay.amountMinor,
                        runningBalanceMinor = 0L,
                        isReversed = isReversed
                    )
                )
            }

        promises.filter { it.customerId == customer.id }.forEach { p ->
            val ts = p.createdAt?.toDate()?.time ?: 0L
            rawEvents.add(
                CustomerDebtTimelineEntry(
                    id = "promise_${p.id}",
                    timestampEpochMs = ts,
                    dateIso = epochToIso(ts, zoneId),
                    type = DebtTimelineEntryType.PROMISE,
                    reference = p.receiptNumber.ifBlank { "PTP" },
                    description = "Promise to pay ${p.promisedAmountMinor} by ${p.promisedDateIso} (${p.status})",
                    debitMinor = 0L,
                    creditMinor = 0L,
                    runningBalanceMinor = 0L
                )
            )
        }

        followUps.filter { it.customerId == customer.id }.forEach { f ->
            val ts = f.actionEpochMs.takeIf { it > 0L } ?: f.createdAt?.toDate()?.time ?: 0L
            rawEvents.add(
                CustomerDebtTimelineEntry(
                    id = "followup_${f.id}",
                    timestampEpochMs = ts,
                    dateIso = epochToIso(ts, zoneId),
                    type = DebtTimelineEntryType.FOLLOW_UP,
                    reference = f.channel,
                    description = "${f.outcome}: ${f.note.ifBlank { f.messagePreview.take(80) }}",
                    debitMinor = 0L,
                    creditMinor = 0L,
                    runningBalanceMinor = 0L
                )
            )
        }

        var balance = 0L
        return rawEvents.sortedBy { it.timestampEpochMs }.map { item ->
            balance = (balance + item.debitMinor - item.creditMinor)
            item.copy(runningBalanceMinor = balance)
        }
    }

    fun summarizePortfolio(
        customers: List<Customer>,
        sales: List<Sale>,
        payments: List<PartyPayment>,
        promises: List<PromiseToPay>,
        today: LocalDate = LocalDate.now(),
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DebtPortfolioKpis {
        val summaries = customers.map { c ->
            summarizeCustomerDebt(c, sales, payments, promises, today, nowEpochMs)
        }
        val monthStart = today.withDayOfMonth(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val collectedThisMonth = payments
            .filter { p ->
                p.direction == "IN" && p.partyType == "CUSTOMER" &&
                    !p.isReversalEntry && !p.status.equals("REVERSED", ignoreCase = true) &&
                    (p.createdAt?.toDate()?.time ?: 0L) >= monthStart
            }
            .sumOf { it.amountMinor.coerceAtLeast(0L) }

        val totalReceivable = summaries.sumOf { it.authoritativeOutstandingMinor }
        val overdueMinor = summaries.sumOf { it.overdueMinor }
        val dueTodayMinor = summaries.sumOf { it.dueTodayMinor }
        val agingTotals = DebtAgingBucket.entries.associateWith { bucket ->
            summaries.sumOf { it.agingBreakdown[bucket] ?: 0L }
        }
        val denom = totalReceivable + collectedThisMonth
        val collectionRate = if (denom > 0L) ((collectedThisMonth * 100L) / denom).toInt().coerceIn(0, 100) else 100

        return DebtPortfolioKpis(
            totalReceivableMinor = totalReceivable,
            overdueMinor = overdueMinor,
            dueTodayMinor = dueTodayMinor,
            collectedThisMonthMinor = collectedThisMonth,
            activeDebtorCount = summaries.count { it.authoritativeOutstandingMinor > 0L },
            overdueCustomerCount = summaries.count { it.overdueMinor > 0L },
            dueTodayCount = summaries.count { it.dueTodayMinor > 0L },
            missedPromiseCount = summaries.sumOf { it.missedPromiseCount },
            collectionRatePct = collectionRate,
            agingBreakdown = agingTotals
        )
    }

    fun renderReminderMessage(
        business: Business?,
        customer: Customer,
        amountDueMinor: Long,
        dueDateIso: String,
        invoiceRef: String,
        isSwahili: Boolean,
        customTemplate: String? = null
    ): String {
        val currency = business?.currency?.ifBlank { "TZS" } ?: "TZS"
        val businessName = business?.name?.ifBlank { "Universal POS" } ?: "Universal POS"
        val template = customTemplate?.takeIf { it.isNotBlank() } ?: if (isSwahili) {
            business?.debtReminderTemplateSw?.ifBlank {
                "Habari {customerName}, ukumbusho kutoka {businessName}: salio la {amount} kwa {invoiceRef} linatakiwa tarehe {dueDate}. Asante!"
            } ?: "Habari {customerName}, ukumbusho kutoka {businessName}: salio la {amount} kwa {invoiceRef} linatakiwa tarehe {dueDate}. Asante!"
        } else {
            business?.debtReminderTemplateEn?.ifBlank {
                "Hello {customerName}, friendly reminder from {businessName}: balance of {amount} for {invoiceRef} is due on {dueDate}. Thank you!"
            } ?: "Hello {customerName}, friendly reminder from {businessName}: balance of {amount} for {invoiceRef} is due on {dueDate}. Thank you!"
        }
        val formattedAmt = MoneyFormatter.format(amountDueMinor.coerceAtLeast(0L), currency)
        val language = if (isSwahili) SmsMessageLanguage.SWAHILI else SmsMessageLanguage.ENGLISH
        val formattedDue = SmsTemplateEngine.formatFullDate(dueDateIso, language)
        if (formattedDue.isBlank()) return ""
        val refLabel = invoiceRef.ifBlank { if (isSwahili) "akaunti yako" else "your account" }
        return template
            .replace("{customerName}", customer.name.ifBlank { if (isSwahili) "Mteja" else "Customer" })
            .replace("{businessName}", businessName)
            .replace("{amount}", formattedAmt)
            .replace("{dueDate}", formattedDue)
            .replace("{invoiceRef}", refLabel)
    }

    fun isInsideQuietHours(hourOfDay: Int, quietStartHour: Int, quietEndHour: Int): Boolean {
        val h = ((hourOfDay % 24) + 24) % 24
        val start = ((quietStartHour % 24) + 24) % 24
        val end = ((quietEndHour % 24) + 24) % 24
        if (start == end) return false
        return if (start < end) {
            h in start until end
        } else {
            h >= start || h < end
        }
    }

    private fun allocSumForSale(payment: PartyPayment, saleId: String): Long {
        if (payment.invoiceAllocations.isNotEmpty()) {
            val matched = payment.invoiceAllocations.sumOf { alloc ->
                val targetId = (alloc["docId"] ?: alloc["invoiceId"] ?: alloc["saleId"]) as? String
                if (targetId == saleId) {
                    (alloc["allocatedMinor"] as? Number)?.toLong()
                        ?: (alloc["amountMinor"] as? Number)?.toLong()
                        ?: 0L
                } else 0L
            }
            if (matched > 0L) return matched
        }
        return if (payment.linkedDocId == saleId) payment.amountMinor else 0L
    }

    private fun parseLocalDateOrNull(raw: String): LocalDate? {
        val s = raw.trim().take(10)
        if (s.isEmpty()) return null
        return try {
            LocalDate.parse(s)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun epochToIso(epochMs: Long, zoneId: ZoneId): String {
        if (epochMs <= 0L) return "-"
        return Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate().toString()
    }
}

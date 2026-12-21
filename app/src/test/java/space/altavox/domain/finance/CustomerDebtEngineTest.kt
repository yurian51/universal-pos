package space.altavox.domain.finance

import com.google.firebase.Timestamp
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtFollowUpAction
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.Sale

class CustomerDebtEngineTest {

    private fun tsAt(isoDate: String): Timestamp {
        val instant = LocalDate.parse(isoDate).atStartOfDay(ZoneOffset.UTC).toInstant()
        return Timestamp(Date.from(instant))
    }

    @Test
    fun tzPhoneNormalizationAndDuplicateDetectionSupportPrimaryAndSecondary() {
        val (normLocal, formattedLocal) = CustomerDebtEngine.normalizeAndFormatPhone("0712 345 678")
        assertEquals("255712345678", normLocal)
        assertEquals("+255712345678", formattedLocal)

        val (normIntl, formattedIntl) = CustomerDebtEngine.normalizeAndFormatPhone("+255655112233")
        assertEquals("255655112233", normIntl)
        assertEquals("+255655112233", formattedIntl)

        val (invalidNorm, invalidRaw) = CustomerDebtEngine.normalizeAndFormatPhone("1234")
        assertEquals("", invalidNorm)
        assertEquals("1234", invalidRaw)

        val customers = listOf(
            Customer(
                id = "c1",
                name = "John Mwangi",
                phone = "+255712345678",
                normalizedPhone = "255712345678",
                secondaryPhone = "+255788000111"
            ),
            Customer(
                id = "c2",
                name = "Asha Said",
                phone = "0754998877",
                normalizedPhone = "255754998877"
            )
        )

        val primaryHits = CustomerDebtEngine.findPhoneConflicts("0712345678", customers)
        assertEquals(1, primaryHits.size)
        assertEquals("c1", primaryHits.first().customer.id)
        assertTrue(primaryHits.first().matchedPrimary)

        val secondaryHits = CustomerDebtEngine.findPhoneConflicts("0788000111", customers)
        assertEquals(1, secondaryHits.size)
        assertFalse(secondaryHits.first().matchedPrimary)

        val excludedSelf = CustomerDebtEngine.findPhoneConflicts("0712345678", customers, excludeCustomerId = "c1")
        assertTrue(excludedSelf.isEmpty())
    }

    @Test
    fun paymentStatusAndSaleUnpaidMinorHandlePartialFullAndVoidSales() {
        assertEquals("PAID", CustomerDebtEngine.resolvePaymentStatus(2000L, 2000L, 0L))
        assertEquals("PARTIALLY_PAID", CustomerDebtEngine.resolvePaymentStatus(2000L, 500L, 1500L))
        assertEquals("UNPAID", CustomerDebtEngine.resolvePaymentStatus(2000L, 0L, 2000L))
        assertEquals("REFUNDED", CustomerDebtEngine.resolvePaymentStatus(2000L, 2000L, 0L, "REFUNDED"))
        assertEquals("PARTIALLY_PAID", CustomerDebtEngine.resolvePaymentStatus(2000L, 2000L, 250L))
        assertEquals("UNPAID", CustomerDebtEngine.resolvePaymentStatus(0L, 0L, 500L))

        val partialSale = Sale(
            id = "s1",
            status = "COMPLETED",
            totalMinor = 2000L,
            paidMinor = 500L,
            dueAmountMinor = 1500L,
            paymentStatus = "PARTIALLY_PAID",
            paymentSummary = "Cash 500 + Customer Credit 1500"
        )
        assertEquals(1500L, CustomerDebtEngine.saleUnpaidMinor(partialSale))

        val cancelledSale = partialSale.copy(status = "CANCELLED")
        assertEquals(0L, CustomerDebtEngine.saleUnpaidMinor(cancelledSale))
    }

    @Test
    fun fifoAllocationSettlesOldestDueInvoiceFirstAndTransitionsStatus() {
        val olderDue = Sale(
            id = "s_old",
            receiptNumber = "INV-101",
            status = "COMPLETED",
            totalMinor = 2000L,
            paidMinor = 500L,
            dueAmountMinor = 1500L,
            paymentStatus = "PARTIALLY_PAID",
            dueDateIso = "2026-12-01",
            createdAt = tsAt("2026-11-25")
        )
        val newerDue = Sale(
            id = "s_new",
            receiptNumber = "INV-102",
            status = "COMPLETED",
            totalMinor = 3000L,
            paidMinor = 0L,
            dueAmountMinor = 3000L,
            paymentStatus = "UNPAID",
            dueDateIso = "2026-12-10",
            createdAt = tsAt("2026-11-28")
        )

        val fifoPlan = CustomerDebtEngine.planFifoAllocation(
            paymentAmountMinor = 2500L,
            openSales = listOf(newerDue, olderDue)
        )
        assertEquals(2, fifoPlan.size)
        assertEquals("s_old", fifoPlan[0].saleId)
        assertEquals(1500L, fifoPlan[0].allocatedMinor)
        assertEquals(2000L, fifoPlan[0].newPaidMinor)
        assertEquals(0L, fifoPlan[0].newDueMinor)
        assertEquals("PAID", fifoPlan[0].newPaymentStatus)

        assertEquals("s_new", fifoPlan[1].saleId)
        assertEquals(1000L, fifoPlan[1].allocatedMinor)
        assertEquals(1000L, fifoPlan[1].newPaidMinor)
        assertEquals(2000L, fifoPlan[1].newDueMinor)
        assertEquals("PARTIALLY_PAID", fifoPlan[1].newPaymentStatus)

        val explicitPlan = CustomerDebtEngine.planFifoAllocation(
            paymentAmountMinor = 1200L,
            openSales = listOf(olderDue, newerDue),
            explicitAllocations = mapOf("s_new" to 1200L)
        )
        assertEquals(1, explicitPlan.size)
        assertEquals("s_new", explicitPlan.first().saleId)
        assertEquals(1200L, explicitPlan.first().allocatedMinor)
        assertEquals(1800L, explicitPlan.first().newDueMinor)
    }

    @Test
    fun timelineTracksCreditChargeInstallmentAndReversalToExactRunningBalance() {
        val customer = Customer(
            id = "cust_1",
            name = "John Mwangi",
            openingBalanceMinor = 1000L,
            openingBalanceType = "RECEIVABLE",
            outstandingBalanceMinor = 2500L,
            createdAt = tsAt("2026-11-01")
        )
        val sale = Sale(
            id = "sale_1",
            receiptNumber = "INV-200",
            customerId = "cust_1",
            status = "COMPLETED",
            totalMinor = 2000L,
            paidMinor = 500L, // initial cash deposit at checkout
            dueAmountMinor = 1500L,
            paymentStatus = "PARTIALLY_PAID",
            paymentSummary = "Cash 500 + Customer Credit 1500",
            dueDateIso = "2026-12-15",
            createdAt = tsAt("2026-11-10")
        )
        val reversedOriginalPayment = PartyPayment(
            id = "pp_orig",
            direction = "IN",
            partyType = "CUSTOMER",
            partyId = "cust_1",
            receiptNumber = "PI-001",
            method = "MPESA",
            amountMinor = 800L,
            status = "REVERSED",
            isReversalEntry = false,
            reversalReason = "Wrong amount entered",
            invoiceAllocations = listOf(mapOf("docId" to "sale_1", "allocatedMinor" to 800L)),
            createdAt = tsAt("2026-11-15")
        )
        val reversalEntry = PartyPayment(
            id = "pp_rev",
            direction = "IN",
            partyType = "CUSTOMER",
            partyId = "cust_1",
            receiptNumber = "REV-PI-001",
            method = "MPESA",
            amountMinor = 800L,
            status = "CONFIRMED",
            isReversalEntry = true,
            reversalDocId = "pp_orig",
            reversalReason = "Wrong amount entered",
            createdAt = tsAt("2026-11-16")
        )
        val validPayment = PartyPayment(
            id = "pp_valid",
            direction = "IN",
            partyType = "CUSTOMER",
            partyId = "cust_1",
            receiptNumber = "PI-002",
            method = "CASH",
            amountMinor = 500L,
            status = "CONFIRMED",
            isReversalEntry = false,
            createdAt = tsAt("2026-11-18")
        )
        val ptp = PromiseToPay(
            id = "ptp_1",
            customerId = "cust_1",
            promisedAmountMinor = 1000L,
            promisedDateIso = "2026-12-12",
            status = "OPEN",
            createdAt = tsAt("2026-11-19")
        )
        val followUp = DebtFollowUpAction(
            id = "fu_1",
            customerId = "cust_1",
            channel = "CALL",
            outcome = "SPOKE_WITH_CUSTOMER",
            note = "Promised Friday",
            actionEpochMs = tsAt("2026-11-20").toDate().time
        )

        val timeline = CustomerDebtEngine.buildCustomerTimeline(
            customer = customer,
            sales = listOf(sale),
            payments = listOf(reversedOriginalPayment, reversalEntry, validPayment),
            promises = listOf(ptp),
            followUps = listOf(followUp),
            zoneId = ZoneOffset.UTC
        )

        // Opening 1000 + Credit Sale 1500 + (orig REVERSED: credit 0) + (reversal entry: debit 800) - valid 500 = 2800
        assertEquals(7, timeline.size)
        assertEquals(1000L, timeline[0].runningBalanceMinor)
        assertEquals(2500L, timeline[1].runningBalanceMinor)
        assertTrue(timeline[2].isReversed)
        assertEquals(2500L, timeline[2].runningBalanceMinor)
        assertEquals(DebtTimelineEntryType.PAYMENT_REVERSAL, timeline[3].type)
        assertEquals(3300L, timeline[3].runningBalanceMinor)
        assertEquals(2800L, timeline[4].runningBalanceMinor)
        assertEquals(DebtTimelineEntryType.PROMISE, timeline[5].type)
        assertEquals(DebtTimelineEntryType.FOLLOW_UP, timeline[6].type)
    }

    @Test
    fun agingBucketsPortfolioKpisAndRecoveryStageComputeAccurately() {
        val today = LocalDate.of(2026, 12, 15)
        val c1 = Customer(id = "c1", name = "Debtor 1", outstandingBalanceMinor = 5000L, status = "ACTIVE")
        val c2 = Customer(id = "c2", name = "Debtor 2", outstandingBalanceMinor = 3000L, status = "ON_HOLD")

        val s1 = Sale(
            id = "s1",
            customerId = "c1",
            status = "COMPLETED",
            totalMinor = 5000L,
            paidMinor = 0L,
            dueAmountMinor = 5000L,
            dueDateIso = "2026-11-20" // 25 days overdue -> DAYS_15_30
        )
        val s2 = Sale(
            id = "s2",
            customerId = "c2",
            status = "COMPLETED",
            totalMinor = 3000L,
            paidMinor = 0L,
            dueAmountMinor = 3000L,
            dueDateIso = "2026-08-01" // >90 days overdue -> DAYS_90_PLUS
        )
        val missedPromise = PromiseToPay(
            id = "p1",
            customerId = "c1",
            promisedAmountMinor = 2000L,
            promisedDateIso = "2026-12-10",
            status = "OPEN"
        )
        val monthPayment = PartyPayment(
            id = "pm1",
            direction = "IN",
            partyType = "CUSTOMER",
            partyId = "c1",
            amountMinor = 2000L,
            status = "CONFIRMED",
            createdAt = tsAt("2026-12-05")
        )

        val summary1 = CustomerDebtEngine.summarizeCustomerDebt(c1, listOf(s1), listOf(monthPayment), listOf(missedPromise), today)
        assertEquals(DebtAgingBucket.DAYS_15_30, summary1.highestBucket)
        assertEquals(25L, summary1.maxDaysOverdue)
        assertEquals(1, summary1.missedPromiseCount)
        assertEquals(DebtRecoveryStage.PROMISE_MONITORING, summary1.suggestedStage)

        val summary2 = CustomerDebtEngine.summarizeCustomerDebt(c2, listOf(s2), emptyList(), emptyList(), today)
        assertEquals(DebtAgingBucket.DAYS_90_PLUS, summary2.highestBucket)
        assertEquals(DebtRecoveryStage.CREDIT_HOLD, summary2.suggestedStage)

        val kpis = CustomerDebtEngine.summarizePortfolio(
            customers = listOf(c1, c2),
            sales = listOf(s1, s2),
            payments = listOf(monthPayment),
            promises = listOf(missedPromise),
            today = today,
            zoneId = ZoneOffset.UTC
        )
        assertEquals(8000L, kpis.totalReceivableMinor)
        assertEquals(8000L, kpis.overdueMinor)
        assertEquals(2000L, kpis.collectedThisMonthMinor)
        assertEquals(2, kpis.activeDebtorCount)
        assertEquals(1, kpis.missedPromiseCount)
        assertEquals(20, kpis.collectionRatePct) // 2000 / (8000 + 2000)
        assertEquals(5000L, kpis.agingBreakdown[DebtAgingBucket.DAYS_15_30])
        assertEquals(3000L, kpis.agingBreakdown[DebtAgingBucket.DAYS_90_PLUS])
    }

    @Test
    fun quietHoursAndTemplateRenderingSupportBilingualSmartReminders() {
        assertTrue(CustomerDebtEngine.isInsideQuietHours(22, 21, 7))
        assertTrue(CustomerDebtEngine.isInsideQuietHours(6, 21, 7))
        assertFalse(CustomerDebtEngine.isInsideQuietHours(7, 21, 7))
        assertFalse(CustomerDebtEngine.isInsideQuietHours(14, 21, 7))
        assertTrue(CustomerDebtEngine.isInsideQuietHours(13, 12, 15))
        assertFalse(CustomerDebtEngine.isInsideQuietHours(10, 10, 10))

        val biz = Business(
            name = "Kariakoo Stationery",
            currency = "TZS",
            debtReminderTemplateSw = "Mambo {customerName}, {businessName}: deni {amount} ({invoiceRef}) tarehe {dueDate}."
        )
        val cust = Customer(id = "c1", name = "John Mwangi")

        val swMsg = CustomerDebtEngine.renderReminderMessage(
            business = biz,
            customer = cust,
            amountDueMinor = 1500L,
            dueDateIso = "2026-12-20",
            invoiceRef = "INV-101",
            isSwahili = true
        )
        assertTrue(swMsg.contains("John Mwangi"))
        assertTrue(swMsg.contains("Kariakoo Stationery"))
        assertTrue(swMsg.contains("INV-101"))
        assertTrue(swMsg.contains("20 Desemba 2026"))
        assertTrue(swMsg.contains("1,500"))

        val enMsg = CustomerDebtEngine.renderReminderMessage(
            business = biz,
            customer = cust,
            amountDueMinor = 1500L,
            dueDateIso = "2026-12-20",
            invoiceRef = "INV-101",
            isSwahili = false
        )
        assertTrue(enMsg.contains("Hello John Mwangi"))
        assertTrue(enMsg.contains("INV-101"))
        assertTrue(enMsg.contains("20 December 2026"))
        val missingDueDateMessage = CustomerDebtEngine.renderReminderMessage(
            business = biz,
            customer = cust,
            amountDueMinor = 1500L,
            dueDateIso = "",
            invoiceRef = "INV-102",
            isSwahili = true
        )
        assertTrue(missingDueDateMessage.isEmpty())
    }
}

package space.altavox.nativebridge.services

import com.google.firebase.Timestamp
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.model.Customer
import space.altavox.domain.model.DebtReminder
import space.altavox.domain.model.Sale

class DebtReminderMonitorWorkerTest {
    private val zone = ZoneId.of("Africa/Dar_es_Salaam")
    private val today = LocalDate.of(2026, 12, 21)

    private fun sale(
        id: String,
        receipt: String,
        dueDate: String,
        total: Long,
        paid: Long,
        created: LocalDate
    ) = Sale(
        id = id,
        businessId = "business-1",
        customerId = "customer-1",
        receiptNumber = receipt,
        dueDateIso = dueDate,
        totalMinor = total,
        paidMinor = paid,
        dueAmountMinor = total - paid,
        balanceDueMinor = total - paid,
        createdAt = Timestamp(Date.from(created.atStartOfDay(zone).toInstant()))
    )

    @Test
    fun combinesAllOpenCustomerDebtsAndShowsFullDatesAndAgingInSwahili() {
        val customer = Customer(id = "customer-1", name = "Asha", outstandingBalanceMinor = 300_000L, preferredMessageLanguage = "sw")
        val reminders = listOf(
            DebtReminder(
                id = "reminder-1",
                businessId = "business-1",
                customerId = "customer-1",
                customerName = "Asha",
                customerPhone = "255712345678",
                saleId = "sale-1",
                receiptNumber = "INV-001",
                dueDateIso = "2026-12-10",
                amountDueMinor = 100_000L
            )
        )
        val sales = listOf(
            sale("sale-1", "INV-001", "2026-12-10", 150_000L, 50_000L, LocalDate.of(2026, 11, 1)),
            sale("sale-2", "INV-002", "2026-12-25", 200_000L, 0L, LocalDate.of(2026, 11, 21)),
            sale("sale-3", "INV-003", "2026-12-01", 50_000L, 50_000L, LocalDate.of(2026, 10, 1))
        )

        val variables = CombinedDebtReminderComposer.buildVariables(
            businessName = "Sammena Stationery",
            supportPhone = "255712345678",
            customer = customer,
            customerId = customer.id,
            reminders = reminders,
            sales = sales,
            currency = "TZS",
            today = today,
            businessZone = zone
        )

        assertNotNull(variables)
        assertEquals("2", variables?.get("debt_count"))
        assertEquals("1", variables?.get("overdue_debt_count"))
        assertEquals("255712345678", variables?.get("business_support_phone"))
        val details = variables?.get("debt_details").orEmpty()
        assertTrue(details.contains("INV-001"))
        assertTrue(details.contains("umri siku 50"))
        assertTrue(details.contains("kuchelewa siku 11"))
        assertTrue(details.contains("mwisho 10 Desemba 2026"))
        assertTrue(details.contains("INV-002"))
        assertTrue(details.contains("mwisho 25 Desemba 2026"))
        assertTrue(!details.contains("INV-003"))
    }

    @Test
    fun composeVariablesProvideBothLanguagesAndReconcileOpenDebtTotals() {
        val customer = Customer(
            id = "customer-1",
            name = "Asha",
            outstandingBalanceMinor = 300_000L,
            preferredMessageLanguage = "sw"
        )
        val sales = listOf(
            sale("sale-1", "INV-001", "2026-12-10", 150_000L, 50_000L, LocalDate.of(2026, 11, 1)),
            sale("sale-2", "INV-002", "2026-12-25", 200_000L, 0L, LocalDate.of(2026, 11, 21)),
            sale("sale-3", "INV-003", "2026-12-01", 50_000L, 50_000L, LocalDate.of(2026, 10, 1))
        )

        val variables = CustomerDebtEngine.buildSmsMessageVariables(
            customer = customer,
            sales = sales,
            businessName = "Sammena Stationery",
            currency = "TZS",
            supportPhone = "255712345678",
            languageOverride = "en",
            zoneId = zone,
            today = today
        )

        assertEquals("2", variables["debt_count"])
        assertEquals("300,000", variables["total_outstanding_balance"])
        assertTrue(variables["debt_details"].orEmpty().contains("age 50 days"))
        assertTrue(variables["debt_details_sw"].orEmpty().contains("umri siku 50"))
        assertTrue(variables["debt_details_en"].orEmpty().contains("due 10 December 2026"))
        assertEquals("", variables["due_date"])
    }

    @Test
    fun unverifiedCustomerBalanceDoesNotResolveRemainingBalancePlaceholder() {
        val customer = Customer(
            id = "customer-1",
            name = "Asha",
            outstandingBalanceMinor = 999_000L,
            preferredMessageLanguage = "sw"
        )
        val variables = CustomerDebtEngine.buildSmsMessageVariables(
            customer = customer,
            sales = listOf(sale("sale-1", "INV-001", "2026-12-25", 100_000L, 0L, LocalDate.of(2026, 11, 1))),
            businessName = "Sammena Stationery",
            currency = "TZS",
            supportPhone = "255712345678",
            today = today,
            zoneId = zone
        )
        val rendered = space.altavox.domain.sms.SmsTemplateEngine.render(
            "Salio: {remaining_balance}",
            variables
        )
        assertTrue(rendered.contains("{remaining_balance}"))
        assertTrue(space.altavox.domain.sms.SmsTemplateEngine.extractUnresolvedPlaceholders(rendered).contains("remaining_balance"))
    }

    @Test
    fun combinedReminderIsBlockedWhenOpenSalesDoNotReconcileWithCustomerBalance() {
        val customer = Customer(
            id = "customer-1",
            name = "Asha",
            outstandingBalanceMinor = 999_000L,
            preferredMessageLanguage = "sw"
        )
        val reminder = DebtReminder(
            id = "reminder-1",
            customerId = "customer-1",
            customerName = "Asha",
            customerPhone = "255712345678",
            saleId = "sale-1",
            receiptNumber = "INV-001",
            dueDateIso = "2026-12-10"
        )
        val variables = CombinedDebtReminderComposer.buildVariables(
            businessName = "Sammena Stationery",
            supportPhone = "255712345678",
            customer = customer,
            customerId = customer.id,
            reminders = listOf(reminder),
            sales = listOf(sale("sale-1", "INV-001", "2026-12-10", 100_000L, 0L, LocalDate.of(2026, 11, 1))),
            currency = "TZS",
            today = today,
            businessZone = zone
        )
        assertEquals(null, variables)
    }

    @Test
    fun missingDueDateIsNotMisclassifiedAsDueToday() {
        val undatedSale = sale(
            id = "sale-undated",
            receipt = "INV-UNDATED",
            dueDate = "",
            total = 100_000L,
            paid = 0L,
            created = LocalDate.of(2026, 11, 1)
        )
        val digest = DebtReminderEvaluator.buildDigest(
            sales = listOf(undatedSale),
            promises = emptyList(),
            reminders = emptyList(),
            currency = "TZS",
            today = today
        )
        assertEquals(0, digest.dueTodayInvoiceCount)
        assertEquals(0, digest.overdueInvoiceCount)
    }

    @Test
    fun combinedDebtDetailsRespectCustomerEnglishPreference() {
        val customer = Customer(id = "customer-1", name = "Asha", outstandingBalanceMinor = 100_000L, preferredMessageLanguage = "en")
        val reminder = DebtReminder(
            id = "reminder-1",
            customerId = "customer-1",
            customerName = "Asha",
            customerPhone = "255712345678",
            saleId = "sale-1",
            receiptNumber = "INV-001",
            dueDateIso = "2026-12-10"
        )
        val variables = CombinedDebtReminderComposer.buildVariables(
            businessName = "Sammena Stationery",
            supportPhone = "255712345678",
            customer = customer,
            customerId = customer.id,
            reminders = listOf(reminder),
            sales = listOf(sale("sale-1", "INV-001", "2026-12-10", 100_000L, 0L, LocalDate.of(2026, 11, 1))),
            currency = "TZS",
            today = today,
            businessZone = zone
        )

        val details = variables?.get("debt_details").orEmpty()
        assertTrue(details.contains("age 50 days"))
        assertTrue(details.contains("overdue 11 days"))
        assertTrue(details.contains("due 10 December 2026"))
    }
}

package space.altavox.domain.engines

import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.BalanceSheetSummary
import space.altavox.domain.finance.TrialBalanceRow
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import java.time.ZoneId
import java.time.ZonedDateTime

class TreasuryAndRunwayEngineTest {

    @Test
    fun `treasury computes liquid pool, dead stock, collections priority, what-if recovery and vat proof`() {
        val tz = "Africa/Dar_es_Salaam"
        val nowZdt = ZonedDateTime.of(2026, 11, 25, 12, 0, 0, 0, ZoneId.of(tz))
        val recentTs = Timestamp(nowZdt.minusDays(2).toInstant().epochSecond, 0)

        val soldItem = Product(
            id = "p_sold",
            name = "Mineral Water",
            sku = "WAT01",
            purchasePriceMinor = 500L,
            sellingPriceMinor = 1_000L,
            stockQty = 50L,
            isActive = true
        )
        val deadItem = Product(
            id = "p_dead",
            name = "Slow Lamp",
            sku = "LMP09",
            purchasePriceMinor = 20_000L,
            sellingPriceMinor = 35_000L,
            stockQty = 5L,
            isActive = true
        )

        val sales = listOf(
            Sale(
                id = "s1",
                customerId = "c_over",
                customerName = "Over Limit Ltd",
                totalMinor = 300_000L,
                paidMinor = 0L,
                dueAmountMinor = 300_000L,
                taxMinor = 45_000L,
                dueDateIso = "2026-11-10",
                status = "COMPLETED",
                items = listOf(mapOf("productId" to "p_sold", "qty" to 10L)),
                createdAt = recentTs
            )
        )
        val purchases = listOf(
            PurchaseOrder(
                id = "po1",
                supplierId = "sup1",
                supplierName = "Main Supplier",
                status = "RECEIVED",
                totalCostMinor = 120_000L,
                paidAmountMinor = 20_000L,
                balanceMinor = 100_000L,
                taxMinor = 15_000L,
                dueDateIso = "2026-11-30"
            )
        )
        val expenses = listOf(
            Expense(
                id = "e1",
                amountMinor = 60_000L,
                taxMinor = 5_000L,
                expenseDateIso = "2026-11-20"
            )
        )
        val customers = listOf(
            Customer(id = "c_ok", name = "Small Buyer", creditLimitMinor = 500_000L, outstandingBalanceMinor = 50_000L),
            Customer(id = "c_over", name = "Over Limit Ltd", creditLimitMinor = 200_000L, outstandingBalanceMinor = 300_000L)
        )
        val suppliers = listOf(
            Supplier(id = "sup1", name = "Main Supplier", outstandingBalanceMinor = 100_000L)
        )
        val banks = listOf(
            BankAccount(id = "b1", bankName = "CRDB", balanceMinor = 500_000L)
        )
        val drawer = CashSession(id = "cs1", expectedClosingMinor = 200_000L)
        val trial = listOf(
            TrialBalanceRow("1010", "Cash", "ASSET", 200_000L, 0L, 200_000L),
            TrialBalanceRow("4000", "Sales", "REVENUE", 0L, 200_000L, 200_000L)
        )
        val bs = AccountingEngine.computeBalanceSheet(trial)

        val base = TreasuryAndRunwayEngine.compute(
            products = listOf(soldItem, deadItem),
            sales = sales,
            purchases = purchases,
            expenses = expenses,
            customers = customers,
            suppliers = suppliers,
            bankAccounts = banks,
            cheques = emptyList(),
            loans = emptyList(),
            payments = listOf(PaymentRecord(id = "pay1", status = "PENDING", amountMinor = 25_000L)),
            openCashSession = drawer,
            trialBalance = trial,
            balanceSheet = bs,
            collectOverduePct = 0,
            liquidateDeadStockPct = 0,
            timezoneId = tz,
            nowEpochMs = nowZdt.toInstant().toEpochMilli()
        )

        assertEquals(700_000L, base.liquidPoolMinor)
        assertEquals(31, base.projected30DaySeriesMinor.size)
        assertEquals(1, base.deadStockItems.size)
        assertEquals("p_dead", base.deadStockItems.first().product.id)
        assertEquals(100_000L, base.totalDeadStockCapitalMinor)
        assertEquals("c_over", base.collectionQueue.first().customer.id)
        assertEquals(15L, base.collectionQueue.first().oldestOverdueDays)
        assertEquals(45_000L, base.taxAndAudit.outputVatMinor)
        assertEquals(20_000L, base.taxAndAudit.inputVatMinor)
        assertEquals(25_000L, base.taxAndAudit.netVatPayableMinor)
        assertTrue(base.taxAndAudit.isTrialBalanced)
        assertEquals(1, base.taxAndAudit.pendingClearingPaymentsCount)

        val boosted = TreasuryAndRunwayEngine.compute(
            products = listOf(soldItem, deadItem),
            sales = sales,
            purchases = purchases,
            expenses = expenses,
            customers = customers,
            suppliers = suppliers,
            bankAccounts = banks,
            cheques = emptyList(),
            loans = emptyList(),
            payments = emptyList(),
            openCashSession = drawer,
            trialBalance = trial,
            balanceSheet = bs,
            collectOverduePct = 100,
            liquidateDeadStockPct = 50,
            timezoneId = tz,
            nowEpochMs = nowZdt.toInstant().toEpochMilli()
        )

        assertTrue(boosted.projectedEndBalanceMinor > base.projectedEndBalanceMinor)
    }
}

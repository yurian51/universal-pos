package space.altavox.domain.finance

import space.altavox.domain.model.Business
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class BusinessAnalyticsEngineTest {

    @Test
    fun accountingEngine_businessSuiteJournals_enforceDoubleEntryBalance() {
        val supPay = AccountingEngine.buildSupplierPaymentJournal(
            voucherId = "vch_out_1",
            supplierName = "Dar Wholesalers",
            amountMinor = 45000L,
            paymentMethod = "BANK_TRANSFER"
        )
        assertEquals(45000L, supPay.totalDebitMinor)
        assertEquals(45000L, supPay.totalCreditMinor)

        val purRet = AccountingEngine.buildPurchaseReturnJournal(
            returnId = "dn_1",
            poNumber = "PO-001",
            returnTotalMinor = 30000L,
            cashRefundMinor = 10000L
        )
        assertEquals(30000L, purRet.totalDebitMinor)
        assertEquals(30000L, purRet.totalCreditMinor)

        val contra = AccountingEngine.buildContraTransferJournal(
            transferId = "ct_1",
            fromCashToBank = true,
            amountMinor = 80000L,
            note = "CRDB deposit"
        )
        assertEquals(80000L, contra.totalDebitMinor)
        assertEquals(80000L, contra.totalCreditMinor)

        val loanRepay = AccountingEngine.buildLoanRepaymentJournal(
            repaymentId = "ln_1",
            lenderName = "NMB Bank",
            principalPaidMinor = 50000L,
            interestPaidMinor = 5000L,
            paymentMethod = "BANK_TRANSFER"
        )
        assertEquals(55000L, loanRepay.totalDebitMinor)
        assertEquals(55000L, loanRepay.totalCreditMinor)
    }

    @Test
    fun analyticsEngine_dayBookItemPartyTaxAndAging_computeExactMetrics() {
        val nowMs = 1_750_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L

        val prod = Product(
            id = "p1",
            name = "Sugar 1kg",
            sku = "SUG-1",
            purchasePriceMinor = 2500L,
            sellingPriceMinor = 3500L,
            taxRateBps = 1800L,
            stockQty = 20L
        )
        val cust1 = Customer(id = "c1", name = "Juma Shop", phone = "0712000111", outstandingBalanceMinor = 12000L)
        val sup1 = Supplier(id = "s1", name = "Kariakoo Millers", outstandingBalanceMinor = 25000L)

        val sales = listOf(
            Sale(
                id = "sale_recent",
                receiptNumber = "INV-001",
                customerId = "c1",
                customerName = "Juma Shop",
                status = "COMPLETED",
                paymentSummary = "CUSTOMER_CREDIT",
                taxMinor = 1800L,
                totalMinor = 11800L,
                paidMinor = 5000L,
                costOfGoodsMinor = 5000L,
                createdAt = Timestamp(Date(nowMs - 5L * dayMs)),
                items = listOf(
                    mapOf(
                        "productId" to "p1",
                        "name" to "Sugar 1kg",
                        "sku" to "SUG-1",
                        "qty" to 2L,
                        "unitPriceMinor" to 5000L,
                        "unitCostMinor" to 2500L,
                        "taxRateBps" to 1800L,
                        "netLineMinor" to 10000L
                    )
                )
            ),
            Sale(
                id = "sale_old",
                receiptNumber = "INV-002",
                customerId = "c1",
                customerName = "Juma Shop",
                status = "COMPLETED",
                paymentSummary = "CUSTOMER_CREDIT",
                taxMinor = 900L,
                totalMinor = 5900L,
                paidMinor = 700L,
                costOfGoodsMinor = 2500L,
                createdAt = Timestamp(Date(nowMs - 70L * dayMs)),
                items = listOf(
                    mapOf(
                        "productId" to "p1",
                        "name" to "Sugar 1kg",
                        "sku" to "SUG-1",
                        "qty" to 1L,
                        "unitPriceMinor" to 5000L,
                        "unitCostMinor" to 2500L,
                        "taxRateBps" to 1800L,
                        "netLineMinor" to 5000L
                    )
                )
            )
        )
        val purchases = listOf(
            PurchaseOrder(
                id = "po_1",
                poNumber = "PO-101",
                supplierId = "s1",
                supplierName = "Kariakoo Millers",
                totalCostMinor = 59000L,
                paidAmountMinor = 34000L,
                status = "RECEIVED",
                createdAt = Timestamp(Date(nowMs - 40L * dayMs))
            )
        )
        val payments = listOf(
            PartyPayment(id = "v1", receiptNumber = "PIN-1", direction = "IN", partyType = "CUSTOMER", partyId = "c1", partyName = "Juma Shop", amountMinor = 4000L)
        )
        val expenses = listOf(
            Expense(id = "e1", title = "Fuel", category = "Transport", amountMinor = 2000L, paymentMethod = "CASH")
        )
        val refunds = listOf(
            RefundRecord(id = "r1", receiptNumber = "INV-001", reason = "Damaged", amountMinor = 1000L)
        )

        val dayBook = BusinessAnalyticsEngine.buildDayBook(sales, purchases, payments, expenses, refunds)
        assertEquals(6, dayBook.size)

        val itemPnl = BusinessAnalyticsEngine.computeItemProfitLoss(sales, listOf(prod))
        assertEquals(1, itemPnl.size)
        assertEquals(3L, itemPnl.first().qtySold)
        assertEquals(15000L, itemPnl.first().revenueMinor)
        assertEquals(7500L, itemPnl.first().costMinor)
        assertEquals(7500L, itemPnl.first().profitMinor)

        val partyPnl = BusinessAnalyticsEngine.computePartyProfitLoss(sales, listOf(cust1))
        assertEquals(1, partyPnl.size)
        assertEquals(2, partyPnl.first().invoiceCount)
        assertEquals(17700L, partyPnl.first().salesMinor)
        assertEquals(12000L, partyPnl.first().outstandingDueMinor)

        val tax = BusinessAnalyticsEngine.computeTaxSummary(sales, purchases, listOf(prod), 1800L)
        assertEquals(2700L, tax.outputTaxMinor)
        assertEquals(9000L, tax.estimatedInputTaxMinor)
        assertEquals(-6300L, tax.netTaxPayableMinor)
        assertEquals(1, tax.slabs.size)

        val arAging = BusinessAnalyticsEngine.computeReceivablesAging(sales, listOf(cust1), nowMs)
        assertEquals(6800L, arAging.current0To30Minor)
        assertEquals(0L, arAging.days31To60Minor)
        assertEquals(5200L, arAging.over60DaysMinor)

        val apAging = BusinessAnalyticsEngine.computePayablesAging(purchases, listOf(sup1), nowMs)
        assertEquals(0L, apAging.current0To30Minor)
        assertEquals(25000L, apAging.days31To60Minor)

        val biz = Business(name = "Amana Stores", phone = "0700111222")
        val reminderSw = BusinessAnalyticsEngine.buildCustomerReminderMessage(biz, cust1, "TZS", "sw")
        assertTrue(reminderSw.contains("Juma Shop"))
        assertTrue(reminderSw.contains("Salio linalodaiwa"))

        val catalogEn = BusinessAnalyticsEngine.buildDigitalCatalogMessage(biz, listOf(prod), "TZS", "en")
        assertTrue(catalogEn.contains("Sugar 1kg"))
        assertTrue(catalogEn.contains("PRODUCT CATALOG"))
    }
}

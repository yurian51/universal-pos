package space.altavox.domain.reports

import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.Customer
import space.altavox.domain.finance.TrialBalanceRow
import space.altavox.domain.model.Expense
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.PurchaseReturn
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.ReturnLineItem
import space.altavox.domain.finance.PosCalculator
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.Supplier
import space.altavox.ui.PosUiState
import space.altavox.ui.BusinessSuiteUiState
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalReportBuilderTest {

    @Test
    fun cashAccountLedgerExcludesNonCashAndKeepsRunningBalance() {
        val entries = listOf(
            JournalEntry(entryNumber = "SALE-1", sourceType = "SALE", createdAt = Timestamp(100, 0), lines = listOf(
                mapOf("accountCode" to "1010", "accountName" to "Cash", "debitMinor" to 10000L, "creditMinor" to 0L),
                mapOf("accountCode" to "1020", "accountName" to "Bank", "debitMinor" to 5000L, "creditMinor" to 0L)
            )),
            JournalEntry(entryNumber = "EXP-1", sourceType = "EXPENSE", createdAt = Timestamp(200, 0), lines = listOf(
                mapOf("accountCode" to "1010", "accountName" to "Cash", "debitMinor" to 0L, "creditMinor" to 3000L)
            ))
        )
        val table = UniversalReportBuilder.buildGeneralLedgerTable(entries.reversed(), "1010", "TZS", "Africa/Dar_es_Salaam", "DD/MM/YYYY")
        assertEquals(2, table.rows.size)
        assertTrue(table.rows[0][1].contains("SALE-1"))
        assertTrue(table.rows[1][1].contains("EXP-1"))
        assertEquals(space.altavox.domain.finance.MoneyFormatter.format(7000L, "TZS"), table.rows[1][6])
        assertEquals(space.altavox.domain.finance.MoneyFormatter.format(10000L, "TZS"), table.totalsRow[4])
        assertEquals(space.altavox.domain.finance.MoneyFormatter.format(3000L, "TZS"), table.totalsRow[5])
    }

    private val nowMs = 1_800_000_000_000L // fixed reference epoch ms

    private fun tsDaysAgo(days: Long): Timestamp {
        val sec = (nowMs / 1000L) - (days * 86_400L)
        return Timestamp(sec, 0)
    }

    private fun baseState(): PosUiState {
        val business = Business(
            id = "biz-1",
            name = "Altavox Traders",
            currency = "TZS",
            timezone = "Africa/Dar_es_Salaam",
            taxRateBps = 1800L
        )
        return PosUiState(
            isBootstrapping = false,
            activeBusiness = business,
            products = listOf(
                Product(
                    id = "p1",
                    name = "Cooking Oil 5L",
                    sku = "OIL-5L",
                    unit = "Jerrican",
                    purchasePriceMinor = 15000L,
                    sellingPriceMinor = 22000L,
                    stockQty = 10L,
                    minStockLevel = 4L,
                    batchNumber = "B-100",
                    expiryDateIso = "2099-12-31"
                ),
                Product(
                    id = "p2",
                    name = "Milk 500ml",
                    sku = "MLK-500",
                    unit = "Pack",
                    purchasePriceMinor = 1000L,
                    sellingPriceMinor = 1500L,
                    stockQty = 0L,
                    minStockLevel = 5L,
                    batchNumber = "B-200",
                    expiryDateIso = "2020-01-01",
                    expiredQty = 3L
                )
            ),
            customers = listOf(
                Customer(
                    id = "c1",
                    name = "Kariakoo Shop",
                    phone = "+255712345678",
                    outstandingBalanceMinor = 45000L,
                    totalSpentMinor = 120000L
                )
            ),
            suppliers = listOf(
                Supplier(
                    id = "s1",
                    name = "Azam Distributors",
                    phone = "+255700000111",
                    outstandingBalanceMinor = 30000L,
                    totalPurchasedMinor = 80000L
                )
            ),
            expenses = listOf(
                Expense(
                    id = "e1",
                    title = "Store Rent",
                    category = "Rent",
                    amountMinor = 10000L,
                    createdAt = tsDaysAgo(1)
                )
            ),
            refunds = listOf(
                RefundRecord(
                    id = "r1",
                    receiptNumber = "RCP-001",
                    reason = "Damaged cap",
                    amountMinor = 5000L,
                    createdAt = tsDaysAgo(1)
                )
            ),
            purchases = listOf(
                PurchaseOrder(
                    id = "po1",
                    poNumber = "PO-001",
                    supplierId = "s1",
                    supplierName = "Azam Distributors",
                    status = "RECEIVED",
                    totalCostMinor = 80000L,
                    paidAmountMinor = 50000L,
                    createdAt = tsDaysAgo(45)
                )
            ),
            cashSessions = listOf(
                CashSession(
                    id = "cs1",
                    status = "OPEN",
                    expectedClosingMinor = 95000L
                )
            )
        )
    }

    @Test
    fun `customer ageing allocates balances into 30 60 90 and 90 plus day buckets`() {
        val customer = Customer(id = "c1", name = "Asha", outstandingBalanceMinor = 100_000L)
        val sales = listOf(
            Sale(
                id = "s-recent",
                customerId = "c1",
                status = "COMPLETED",
                paymentSummary = "CUSTOMER_CREDIT",
                totalMinor = 25_000L,
                createdAt = tsDaysAgo(10)
            ),
            Sale(
                id = "s-45",
                customerId = "c1",
                status = "PARTIALLY_REFUNDED",
                paymentSummary = "CUSTOMER_CREDIT",
                totalMinor = 30_000L,
                createdAt = tsDaysAgo(45)
            ),
            Sale(
                id = "s-75",
                customerId = "c1",
                status = "COMPLETED",
                paymentSummary = "CUSTOMER_CREDIT",
                totalMinor = 20_000L,
                createdAt = tsDaysAgo(75)
            )
        )

        val buckets = UniversalReportBuilder.computeCustomerAgeing(customer, sales, nowMs)
        assertEquals(25_000L, buckets.days0To30Minor)
        assertEquals(30_000L, buckets.days31To60Minor)
        assertEquals(20_000L, buckets.days61To90Minor)
        assertEquals(25_000L, buckets.days90PlusMinor)
        assertEquals(100_000L, buckets.totalMinor)

        val zeroCustomer = customer.copy(outstandingBalanceMinor = 0L)
        assertEquals(0L, UniversalReportBuilder.computeCustomerAgeing(zeroCustomer, sales, nowMs).totalMinor)
    }

    @Test
    fun `supplier ageing uses unpaid purchase order amounts across age buckets`() {
        val supplier = Supplier(id = "s1", name = "Azam", outstandingBalanceMinor = 55_000L)
        val purchases = listOf(
            PurchaseOrder(
                id = "po1",
                supplierId = "s1",
                status = "RECEIVED",
                totalCostMinor = 50_000L,
                paidAmountMinor = 20_000L, // 30k unpaid
                createdAt = tsDaysAgo(15)
            ),
            PurchaseOrder(
                id = "po2",
                supplierId = "s1",
                status = "PARTIAL",
                totalCostMinor = 40_000L,
                paidAmountMinor = 15_000L, // 25k unpaid
                createdAt = tsDaysAgo(95)
            )
        )

        val buckets = UniversalReportBuilder.computeSupplierAgeing(supplier, purchases, nowMs)
        assertEquals(30_000L, buckets.days0To30Minor)
        assertEquals(0L, buckets.days31To60Minor)
        assertEquals(0L, buckets.days61To90Minor)
        assertEquals(25_000L, buckets.days90PlusMinor)
        assertEquals(55_000L, buckets.totalMinor)
    }

    @Test
    fun `day book tax item pl stock valuation and cash bank reports aggregate accurately`() {
        val sales = listOf(
            Sale(
                id = "sale-1",
                receiptNumber = "RCP-100",
                customerId = "c1",
                customerName = "Kariakoo Shop",
                status = "COMPLETED",
                paymentSummary = "CASH",
                taxMinor = 3600L,
                totalMinor = 23600L,
                createdAt = tsDaysAgo(2),
                items = listOf(
                    mapOf(
                        "productId" to "p1",
                        "name" to "Cooking Oil 5L",
                        "qty" to 1L,
                        "netLineMinor" to 20000L,
                        "unitCostMinor" to 15000L,
                        "taxRateBps" to 1800L
                    )
                )
            )
        )
        val state = baseState().copy(sales = sales)
        val suite = BusinessSuiteUiState(
            partyPayments = listOf(
                PartyPayment(
                    id = "pp1",
                    direction = "IN",
                    partyType = "CUSTOMER",
                    partyId = "c1",
                    partyName = "Kariakoo Shop",
                    receiptNumber = "PAY-001",
                    amountMinor = 12000L,
                    createdAt = tsDaysAgo(1)
                ),
                PartyPayment(
                    id = "pp2",
                    direction = "OUT",
                    partyType = "SUPPLIER",
                    partyId = "s1",
                    partyName = "Azam Distributors",
                    receiptNumber = "PAY-002",
                    amountMinor = 4000L,
                    createdAt = tsDaysAgo(1)
                )
            ),
            otherIncomes = listOf(
                OtherIncome(
                    id = "inc1",
                    title = "Empty Crate Scrap",
                    category = "Scrap",
                    amountMinor = 3000L,
                    createdAt = tsDaysAgo(1)
                )
            ),
            bankAccounts = listOf(
                BankAccount(id = "b1", bankName = "CRDB", accountName = "Main", accountNumber = "0150001", balanceMinor = 250_000L)
            ),
            chequeEntries = listOf(
                ChequeEntry(id = "ch1", chequeNumber = "1001", direction = "RECEIVED", partyName = "Kariakoo Shop", amountMinor = 40_000L, status = "PENDING"),
                ChequeEntry(id = "ch2", chequeNumber = "2002", direction = "ISSUED", partyName = "Azam", amountMinor = 15_000L, status = "PENDING")
            )
        )

        val dayBookSw = UniversalReportBuilder.buildReport(
            type = BusinessReportType.DAY_BOOK,
            state = state,
            suite = suite,
            filteredSales = sales,
            isSwahili = true
        )
        assertEquals(BusinessReportType.DAY_BOOK.titleSw, dayBookSw.title)
        // Vouchers: 1 sale + 2 party payments + 1 other income + 1 refund + 1 expense + 1 received PO = 7
        assertEquals(7, dayBookSw.rows.size)
        // Money in: 23600 + 12000 + 3000 = 38,600; Money out: 4000 + 5000 + 10000 + 50000 = 69,000
        assertTrue(dayBookSw.kpis.any { it.first == "Total In" && it.second.contains("38,600") })
        assertTrue(dayBookSw.kpis.any { it.first == "Total Out" && it.second.contains("69,000") })

        val vat = UniversalReportBuilder.buildReport(BusinessReportType.VAT_TAX_SUMMARY, state, suite, sales)
        assertEquals(1, vat.rows.size)
        assertTrue(vat.rows.first()[0].contains("18.0%"))
        assertTrue(vat.kpis.any { it.first == "Output VAT" && it.second.contains("3,600") })

        val itemPl = UniversalReportBuilder.buildReport(BusinessReportType.ITEM_PROFIT_LOSS, state, suite, sales)
        assertEquals(1, itemPl.rows.size)
        assertEquals("Cooking Oil 5L", itemPl.rows.first()[0])
        assertTrue(itemPl.rows.first()[4].contains("5,000")) // 20k - 15k profit

        val stockVal = UniversalReportBuilder.buildReport(BusinessReportType.STOCK_VALUATION, state, suite, sales)
        assertTrue(stockVal.kpis.any { it.first == "Units" && it.second == "10" })
        assertTrue(stockVal.kpis.any { it.first == "Cost Value" && it.second.contains("150,000") })
        assertTrue(stockVal.kpis.any { it.first == "Retail Value" && it.second.contains("220,000") })

        val lowStock = UniversalReportBuilder.buildReport(BusinessReportType.LOW_STOCK, state, suite, sales)
        assertEquals(1, lowStock.rows.size)
        assertEquals("OUT OF STOCK", lowStock.rows.first()[4])

        val batchExpiry = UniversalReportBuilder.buildReport(BusinessReportType.BATCH_EXPIRY, state, suite, sales)
        assertEquals(2, batchExpiry.rows.size)
        assertTrue(batchExpiry.kpis.any { it.first == "Expired" && it.second == "1" })

        val cashBank = UniversalReportBuilder.buildReport(BusinessReportType.CASH_BANK_FLOW, state, suite, sales)
        assertEquals(3, cashBank.rows.size)
        assertTrue(cashBank.kpis.any { it.first == "Bank Total" && it.second.contains("250,000") })
        assertTrue(cashBank.kpis.any { it.first == "Open Drawer" && it.second.contains("95,000") })
        assertTrue(cashBank.kpis.any { it.first == "Pending Cheques In" && it.second.contains("40,000") })
        assertTrue(cashBank.kpis.any { it.first == "Pending Out" && it.second.contains("15,000") })
    }

    @Test
    fun `return line item calculates refund and restores COGS only when sellable`() {
        val sellable = ReturnLineItem(
            productId = "p1",
            name = "Sugar 1kg",
            sku = "SUG-1",
            soldQty = 5L,
            returnedQty = 2L,
            unitPriceMinor = 3500L,
            unitCostMinor = 2500L,
            disposition = "SELLABLE"
        )
        assertEquals(7000L, sellable.lineRefundMinor)
        assertEquals(5000L, sellable.lineCogsRestoreMinor)
        assertEquals("SELLABLE", sellable.toMap()["disposition"])
        assertEquals(
            5000L,
            PosCalculator.cogsReturnedMinor(
                listOf(
                    RefundRecord(saleId = "sale-1", returnedItems = listOf(sellable.toMap())),
                    RefundRecord(saleId = "sale-1", returnedItems = listOf(sellable.copy(disposition = "DAMAGED").toMap()))
                )
            )
        )

        val damaged = sellable.copy(disposition = "DAMAGED")
        assertEquals(7000L, damaged.lineRefundMinor)
        assertEquals(0L, damaged.lineCogsRestoreMinor)

        val expired = sellable.copy(disposition = "EXPIRED")
        assertEquals(0L, expired.lineCogsRestoreMinor)

        val noRestock = sellable.copy(disposition = "NO_RESTOCK")
        assertEquals(0L, noRestock.lineCogsRestoreMinor)
    }

    @Test
    fun `new reports party running ledger and general ledger tables compute accurately`() {
        val sales = listOf(
            Sale(
                id = "sale-1",
                receiptNumber = "RCP-100",
                customerId = "c1",
                customerName = "Kariakoo Shop",
                status = "COMPLETED",
                paymentSummary = "CUSTOMER_CREDIT",
                taxMinor = 3600L,
                totalMinor = 23600L,
                costOfGoodsMinor = 15000L,
                createdAt = tsDaysAgo(3),
                items = listOf(
                    mapOf(
                        "productId" to "p1",
                        "name" to "Cooking Oil 5L",
                        "qty" to 1L,
                        "netLineMinor" to 20000L,
                        "unitCostMinor" to 15000L,
                        "taxRateBps" to 1800L
                    )
                )
            )
        )
        val journals = listOf(
            JournalEntry(
                id = "j1",
                entryNumber = "JRN-001",
                sourceType = "SALE",
                description = "Credit Sale RCP-100",
                totalDebitMinor = 23600L,
                totalCreditMinor = 23600L,
                createdAt = tsDaysAgo(3),
                lines = listOf(
                    mapOf("accountCode" to "1200", "accountName" to "Accounts Receivable", "debitMinor" to 23600L, "creditMinor" to 0L),
                    mapOf("accountCode" to "4000", "accountName" to "Sales Revenue", "debitMinor" to 0L, "creditMinor" to 23600L)
                )
            ),
            JournalEntry(
                id = "j2",
                entryNumber = "JRN-002",
                sourceType = "PAYMENT",
                description = "Receipt PAY-001",
                totalDebitMinor = 12000L,
                totalCreditMinor = 12000L,
                createdAt = tsDaysAgo(1),
                lines = listOf(
                    mapOf("accountCode" to "1000", "accountName" to "Cash Drawer", "debitMinor" to 12000L, "creditMinor" to 0L),
                    mapOf("accountCode" to "1200", "accountName" to "Accounts Receivable", "debitMinor" to 0L, "creditMinor" to 12000L)
                )
            )
        )
        val state = baseState().copy(
            sales = sales,
            journalEntries = journals,
            trialBalance = listOf(
                TrialBalanceRow("1000", "Cash Drawer", "ASSET", 12000L, 0L, 12000L),
                TrialBalanceRow("1200", "Accounts Receivable", "ASSET", 23600L, 12000L, 11600L),
                TrialBalanceRow("4000", "Sales Revenue", "REVENUE", 0L, 23600L, -23600L)
            ),
            stockMovements = listOf(
                StockMovement(
                    id = "sm1",
                    productId = "p1",
                    productName = "Cooking Oil 5L",
                    type = "PURCHASE_GRN",
                    quantityDelta = 11L,
                    previousQty = 0L,
                    newQty = 11L,
                    reason = "PO-001 Receipt",
                    createdAt = tsDaysAgo(4)
                ),
                StockMovement(
                    id = "sm2",
                    productId = "p1",
                    productName = "Cooking Oil 5L",
                    type = "SALE",
                    quantityDelta = -1L,
                    previousQty = 11L,
                    newQty = 10L,
                    reason = "RCP-100 Sale",
                    createdAt = tsDaysAgo(3)
                )
            )
        )
        val suite = BusinessSuiteUiState(
            partyPayments = listOf(
                PartyPayment(
                    id = "pp1",
                    direction = "IN",
                    partyType = "CUSTOMER",
                    partyId = "c1",
                    partyName = "Kariakoo Shop",
                    receiptNumber = "PAY-001",
                    amountMinor = 12000L,
                    createdAt = tsDaysAgo(1)
                )
            ),
            purchaseReturns = listOf(
                PurchaseReturn(
                    id = "pr1",
                    returnNumber = "DN-001",
                    supplierId = "s1",
                    supplierName = "Azam Distributors",
                    poNumber = "PO-001",
                    totalAmountMinor = 8000L,
                    refundReceivedMinor = 8000L,
                    createdAt = tsDaysAgo(1)
                )
            )
        )

        assertEquals(32, BusinessReportType.entries.size)

        val notes = UniversalReportBuilder.buildReport(BusinessReportType.RETURNS_CREDIT_DEBIT_NOTES, state, suite, sales)
        assertEquals(2, notes.rows.size)
        assertTrue(notes.totalsRow.isNotEmpty())

        val partyPl = UniversalReportBuilder.buildReport(BusinessReportType.PARTY_WISE_PL, state, suite, sales)
        assertEquals(1, partyPl.rows.size)
        assertEquals("Kariakoo Shop", partyPl.rows.first()[0])
        assertTrue(partyPl.rows.first()[4].contains("8,600"))

        val taxReg = UniversalReportBuilder.buildReport(BusinessReportType.TAX_INPUT_OUTPUT_REGISTER, state, suite, sales)
        assertEquals(3, taxReg.rows.size)
        assertTrue(taxReg.totalsRow.isNotEmpty())

        val stockLedger = UniversalReportBuilder.buildReport(BusinessReportType.ITEM_STOCK_LEDGER, state, suite, sales)
        assertEquals(2, stockLedger.rows.size)
        assertEquals("+11", stockLedger.totalsRow[3])
        assertEquals("-1", stockLedger.totalsRow[4])

        val partyLedger = UniversalReportBuilder.buildReport(
            type = BusinessReportType.PARTY_STATEMENT,
            state = state,
            suite = suite,
            filteredSales = sales,
            selectedPartyCustomer = state.customers.first()
        )
        assertEquals(6, partyLedger.headers.size)
        assertEquals(2, partyLedger.rows.size)
        assertTrue(partyLedger.totalsRow.isNotEmpty())

        val glAll = UniversalReportBuilder.buildGeneralLedgerTable(journals, "ALL", "TZS", "Africa/Dar_es_Salaam", "DD/MM/YYYY")
        assertEquals(4, glAll.rows.size)
        assertEquals("CLOSING", glAll.totalsRow.first())

        val glAr = UniversalReportBuilder.buildGeneralLedgerTable(journals, "1200", "TZS", "Africa/Dar_es_Salaam", "DD/MM/YYYY")
        assertEquals(2, glAr.rows.size)
        assertTrue(glAr.rows.last().last().contains("11,600"))

        val tb = UniversalReportBuilder.buildTrialBalanceTable(state, "TZS")
        assertEquals(3, tb.rows.size)
        assertEquals("BALANCED", tb.totalsRow[2])

        val pl = UniversalReportBuilder.buildProfitAndLossStatementTable(state, suite, "TZS")
        assertEquals(10, pl.rows.size)
        assertEquals("NET P&L", pl.totalsRow.first())
    }
}

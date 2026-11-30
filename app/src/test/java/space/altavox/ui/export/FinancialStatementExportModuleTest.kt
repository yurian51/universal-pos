package space.altavox.ui.export

import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.LedgerAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.model.Supplier
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class FinancialStatementExportModuleTest {

    private val refTs = Timestamp(1_800_000_000L, 0)

    private fun sampleSnapshot(branchFilterId: String? = null): StoredTransactionsSnapshot {
        val biz = Business(
            id = "biz-1",
            name = "Altavox Enterprise Ltd",
            currency = "TZS",
            timezone = "Africa/Dar_es_Salaam",
            dateFormat = "DD/MM/YYYY",
            tinNumber = "104-882-991",
            vatNumber = "40-001928-Z"
        )
        val products = listOf(
            Product(
                id = "p1",
                branchId = "b1",
                name = "Cooking Oil 5L",
                sku = "OIL-5L",
                barcode = "620100001",
                category = "Groceries",
                unit = "Jerrican",
                purchasePriceMinor = 15_000L,
                sellingPriceMinor = 22_000L,
                stockQty = 12L,
                minStockLevel = 5L,
                batchNumber = "LOT-99",
                expiryDateIso = "2028-12-31"
            ),
            Product(
                id = "p2",
                branchId = "b2",
                name = "Sugar 1Kg",
                sku = "SUG-1K",
                barcode = "620100002",
                category = "Groceries",
                unit = "Bag",
                purchasePriceMinor = 2_000L,
                sellingPriceMinor = 3_000L,
                stockQty = 4L,
                minStockLevel = 10L
            )
        )
        val sales = listOf(
            Sale(
                id = "s1",
                branchId = "b1",
                receiptNumber = "RCP-2026-001",
                customerId = "c1",
                customerName = "Kariakoo Supermarket",
                cashierName = "Amina",
                paymentSummary = "CASH",
                status = "COMPLETED",
                subtotalMinor = 20_000L,
                taxMinor = 3_600L,
                totalMinor = 23_600L,
                paidMinor = 23_600L,
                costOfGoodsMinor = 15_000L,
                createdAt = refTs
            ),
            Sale(
                id = "s2",
                branchId = "b2",
                receiptNumber = "RCP-2026-002",
                customerName = "Walk-in",
                cashierName = "Juma",
                paymentSummary = "M-PESA",
                status = "COMPLETED",
                subtotalMinor = 6_000L,
                taxMinor = 1_080L,
                totalMinor = 7_080L,
                paidMinor = 7_080L,
                costOfGoodsMinor = 4_000L,
                createdAt = refTs
            )
        )
        val accounts = listOf(
            LedgerAccount(id = "a1", code = "1010", name = "Cash on Hand & Drawer", accountType = "ASSET", normalSide = "DEBIT"),
            LedgerAccount(id = "a2", code = "1020", name = "Bank & Mobile Money Clearing", accountType = "ASSET", normalSide = "DEBIT"),
            LedgerAccount(id = "a3", code = "1300", name = "Inventory Asset", accountType = "ASSET", normalSide = "DEBIT"),
            LedgerAccount(id = "a4", code = "2100", name = "Output VAT Payable", accountType = "LIABILITY", normalSide = "CREDIT"),
            LedgerAccount(id = "a5", code = "4000", name = "Sales Revenue", accountType = "REVENUE", normalSide = "CREDIT"),
            LedgerAccount(id = "a6", code = "5000", name = "Cost of Goods Sold", accountType = "EXPENSE", normalSide = "DEBIT"),
            LedgerAccount(id = "a7", code = "6000", name = "Operating Expenses", accountType = "EXPENSE", normalSide = "DEBIT")
        )
        val journals = listOf(
            JournalEntry(
                id = "j1",
                branchId = "b1",
                entryNumber = "JRN-S-001",
                sourceType = "SALE",
                description = "Sale RCP-2026-001",
                totalDebitMinor = 38_600L,
                totalCreditMinor = 38_600L,
                createdAt = refTs,
                lines = listOf(
                    mapOf("accountCode" to "1010", "accountName" to "Cash on Hand & Drawer", "debitMinor" to 23_600L, "creditMinor" to 0L),
                    mapOf("accountCode" to "4000", "accountName" to "Sales Revenue", "debitMinor" to 0L, "creditMinor" to 20_000L),
                    mapOf("accountCode" to "2100", "accountName" to "Output VAT Payable", "debitMinor" to 0L, "creditMinor" to 3_600L),
                    mapOf("accountCode" to "5000", "accountName" to "Cost of Goods Sold", "debitMinor" to 15_000L, "creditMinor" to 0L),
                    mapOf("accountCode" to "1300", "accountName" to "Inventory Asset", "debitMinor" to 0L, "creditMinor" to 15_000L)
                )
            ),
            JournalEntry(
                id = "j2",
                branchId = "b1",
                entryNumber = "JRN-E-001",
                sourceType = "EXPENSE",
                description = "Shop Rent",
                totalDebitMinor = 5_000L,
                totalCreditMinor = 5_000L,
                createdAt = refTs,
                lines = listOf(
                    mapOf("accountCode" to "6000", "accountName" to "Operating Expenses", "debitMinor" to 5_000L, "creditMinor" to 0L),
                    mapOf("accountCode" to "1010", "accountName" to "Cash on Hand & Drawer", "debitMinor" to 0L, "creditMinor" to 5_000L)
                )
            )
        )
        val movements = listOf(
            StockMovement(
                id = "sm1",
                branchId = "b1",
                productId = "p1",
                productName = "Cooking Oil 5L",
                type = "SALE",
                quantityDelta = -1L,
                previousQty = 13L,
                newQty = 12L,
                reason = "Sale RCP-2026-001",
                createdAt = refTs
            )
        )
        val expenses = listOf(
            Expense(
                id = "e1",
                branchId = "b1",
                title = "Shop Rent",
                category = "Rent",
                amountMinor = 5_000L,
                createdAt = refTs
            )
        )
        return StoredTransactionsSnapshot(
            business = biz,
            branchName = branchFilterId ?: "All Branches",
            branchFilterId = branchFilterId,
            sales = sales,
            products = products,
            stockMovements = movements,
            journalEntries = journals,
            ledgerAccounts = accounts,
            expenses = expenses,
            customers = listOf(Customer(id = "c1", name = "Kariakoo Supermarket", outstandingBalanceMinor = 0L)),
            suppliers = listOf(Supplier(id = "sup1", name = "Azam Distributors", outstandingBalanceMinor = 0L)),
            otherIncomes = listOf(OtherIncome(id = "oi1", title = "Packaging Rebate", category = "Rebate", amountMinor = 1_000L)),
            bankAccounts = listOf(BankAccount(id = "ba1", bankName = "CRDB", accountNumber = "015001", balanceMinor = 50_000L)),
            cashSessions = listOf(CashSession(id = "cs1", status = "OPEN", expectedClosingMinor = 18_600L)),
            fetchedFromCloud = true
        )
    }

    private fun unzipEntries(bytes: ByteArray): Map<String, String> {
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries[e.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        return entries
    }

    @Test
    fun `all selection generates 7 formatted xlsx sheets with sales inventory and accounting statements`() {
        val bytes = FinancialStatementExportModule.buildWorkbookBytes(sampleSnapshot(), ExportReportSelection.ALL)
        val entries = unzipEntries(bytes)

        val workbookXml = entries.getValue("xl/workbook.xml")
        assertTrue(workbookXml.contains("Income Statement"))
        assertTrue(workbookXml.contains("Balance Sheet"))
        assertTrue(workbookXml.contains("Trial Balance"))
        assertTrue(workbookXml.contains("General Ledger"))
        assertTrue(workbookXml.contains("Sales Report"))
        assertTrue(workbookXml.contains("Inventory Report"))
        assertTrue(workbookXml.contains("Stock Movement Ledger"))

        val stylesXml = entries.getValue("xl/styles.xml")
        assertTrue(stylesXml.contains("""numFmtId="3""""))

        // Sheet 1: Income Statement
        val incomeSheet = entries.getValue("xl/worksheets/sheet1.xml")
        assertTrue(incomeSheet.contains("OPERATING REVENUE"))
        assertTrue(incomeSheet.contains("COST OF GOODS SOLD"))
        assertTrue(incomeSheet.contains("OPERATING EXPENSES"))
        assertTrue(incomeSheet.contains("""state="frozen""""))
        assertTrue(incomeSheet.contains("""orientation="landscape""""))

        // Sheet 2: Balance Sheet
        val bsSheet = entries.getValue("xl/worksheets/sheet2.xml")
        assertTrue(bsSheet.contains("ASSETS"))
        assertTrue(bsSheet.contains("LIABILITIES &amp; EQUITY"))
        assertTrue(bsSheet.contains("BALANCED"))

        // Sheet 5: Sales Report headers + data
        val salesSheet = entries.getValue("xl/worksheets/sheet5.xml")
        assertTrue(salesSheet.contains("Receipt #"))
        assertTrue(salesSheet.contains("Gross Margin"))
        assertTrue(salesSheet.contains("RCP-2026-001"))
        assertTrue(salesSheet.contains("RCP-2026-002"))

        // Sheet 6: Inventory Report headers + data
        val invSheet = entries.getValue("xl/worksheets/sheet6.xml")
        assertTrue(invSheet.contains("SKU"))
        assertTrue(invSheet.contains("Cost Value"))
        assertTrue(invSheet.contains("Retail Value"))
        assertTrue(invSheet.contains("OIL-5L"))
        assertTrue(invSheet.contains("SUG-1K"))
    }

    @Test
    fun `selection filters scope xlsx sheets cleanly and branch filter isolates data`() {
        val salesOnly = FinancialStatementExportModule.buildAllSheets(
            snapshot = sampleSnapshot(branchFilterId = "b1"),
            selection = ExportReportSelection.SALES
        )
        assertEquals(1, salesOnly.size)
        assertEquals("Sales Report", salesOnly.first().sheetName)
        assertEquals(1, salesOnly.first().rows.size)
        assertEquals("RCP-2026-001", salesOnly.first().rows.first()[1])

        val inventoryOnly = FinancialStatementExportModule.buildAllSheets(
            snapshot = sampleSnapshot(),
            selection = ExportReportSelection.INVENTORY
        )
        assertEquals(listOf("Inventory Report", "Stock Movement Ledger"), inventoryOnly.map { it.sheetName })

        val ledgerOnly = FinancialStatementExportModule.buildAllSheets(
            snapshot = sampleSnapshot(),
            selection = ExportReportSelection.LEDGER
        )
        assertEquals(listOf("Trial Balance", "General Ledger"), ledgerOnly.map { it.sheetName })

        val statementsOnly = FinancialStatementExportModule.buildAllSheets(
            snapshot = sampleSnapshot(),
            selection = ExportReportSelection.FINANCIAL_STATEMENTS
        )
        assertEquals(
            listOf("Income Statement", "Balance Sheet", "Trial Balance", "General Ledger"),
            statementsOnly.map { it.sheetName }
        )
    }

    @Test
    fun `buildFinancialStatementsPacketPdfBytes renders valid industry-standard multi-section PDF`() {
        val pdfBytes = FinancialStatementExportModule.buildFinancialStatementsPacketPdfBytes(
            snapshot = sampleSnapshot(),
            selection = ExportReportSelection.ALL
        )
        assertTrue(pdfBytes.size > 800)
        val ascii = pdfBytes.toString(Charsets.US_ASCII)
        assertTrue(ascii.startsWith("%PDF-1.4"))
        assertTrue(ascii.contains("%%EOF"))
        assertTrue(ascii.contains("INCOME STATEMENT"))
        assertTrue(ascii.contains("BALANCE SHEET"))
        assertTrue(ascii.contains("TRIAL BALANCE"))
        assertTrue(ascii.contains("GENERAL LEDGER"))
        assertTrue(ascii.contains("SALES REPORT"))
        assertTrue(ascii.contains("INVENTORY REPORT"))
        assertFalse(ascii.contains("Variance"))
    }
}

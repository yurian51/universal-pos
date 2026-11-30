package space.altavox.domain.finance

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import space.altavox.domain.model.Business
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.reports.BusinessReportType
import space.altavox.domain.reports.UniversalReportBuilder
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.export.ExcelWorkbookEngine
import space.altavox.ui.export.ReceiptAndExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PurchaseCostAndExpenseImportTest {

    @Test
    fun batchCostMode_resolvesUnitCostAndFixesFiveHundredThousandReportMismatch() {
        // User entered 100 pcs of envelopes bought for 5,000 total, sold at 200 each.
        val resolvedUnitCost = PurchaseCostCalculator.resolveUnitCostMinor(
            enteredAmountMinor = 5000L,
            quantity = 100L,
            mode = CostEntryMode.TOTAL_BATCH_COST
        )
        assertEquals(50L, resolvedUnitCost)

        // If accidentally entered as Unit Cost = 5000, detector flags it cleanly.
        assertTrue(PurchaseCostCalculator.isSuspiciousBatchTotalCost(5000L, 200L, 100L))
        assertEquals(50L, PurchaseCostCalculator.suggestUnitCostFromBatchTotal(5000L, 100L))
        assertFalse(PurchaseCostCalculator.isSuspiciousBatchTotalCost(50L, 200L, 100L))

        val biz = Business(id = "b1", name = "Amani Stationery", currency = "TZS")
        val correctedProduct = Product(
            id = "p1",
            name = "Bahasha",
            sku = "ENV-100",
            unit = "Pcs",
            stockQty = 100L,
            purchasePriceMinor = resolvedUnitCost,
            sellingPriceMinor = 200L
        )
        val report = UniversalReportBuilder.buildReport(
            type = BusinessReportType.STOCK_VALUATION,
            state = PosUiState(isBootstrapping = false, activeBusiness = biz, products = listOf(correctedProduct)),
            suite = BusinessSuiteUiState(),
            filteredSales = emptyList()
        )
        assertEquals("Unit Buy Cost", report.headers[3])
        assertTrue(report.kpis.any { it.first == "Cost Value" && it.second.contains("5,000") })
        assertTrue(report.kpis.any { it.first == "Retail Value" && it.second.contains("20,000") })

        // Verify wrong 5,000 unit cost explains 500,000 and surfaces warning cue in report subtitle.
        val wrongProduct = correctedProduct.copy(purchasePriceMinor = 5000L)
        val wrongReport = UniversalReportBuilder.buildReport(
            type = BusinessReportType.STOCK_VALUATION,
            state = PosUiState(isBootstrapping = false, activeBusiness = biz, products = listOf(wrongProduct)),
            suite = BusinessSuiteUiState(),
            filteredSales = emptyList()
        )
        assertTrue(wrongReport.kpis.any { it.first == "Cost Value" && it.second.contains("500,000") })
        assertTrue(wrongReport.subtitle.contains("Check Unit Buy Cost"))
    }

    @Test
    fun productSpreadsheetImport_supportsTotalBatchCostColumn() {
        val csv = """
            name,sku,category,unit,totalCostMinor,sellingPriceMinor,stockQty
            Bahasha A4,BAH-A4,Stationery,Pcs,5000,200,100
        """.trimIndent()
        val parsed = ExcelWorkbookEngine.parseProductsFromSpreadsheetBytes(csv.toByteArray(), "br_main")
        assertEquals(1, parsed.size)
        assertEquals(50L, parsed.first().purchasePriceMinor)
        assertEquals(200L, parsed.first().sellingPriceMinor)
        assertEquals(100L, parsed.first().stockQty)
    }

    @Test
    fun expenseTemplate_roundTripsXlsxAndCsvAndValidatesStrictRules() {
        val tzsTemplateSheets = ExcelWorkbookEngine.buildExpenseImportTemplateWorkbook(currency = "TZS", isSwahili = false)
        assertEquals(2, tzsTemplateSheets.size)
        assertEquals("Expenses_Template", tzsTemplateSheets[0].name)
        assertEquals("Categories_Guide", tzsTemplateSheets[1].name)

        val xlsxBytes = ExcelWorkbookEngine.buildWorkbookBytes(tzsTemplateSheets)
        val parsedFromXlsx = ExcelWorkbookEngine.parseExpensesFromSpreadsheetBytes(xlsxBytes, currency = "TZS")
        assertEquals(2, parsedFromXlsx.size)
        assertEquals(50000L, parsedFromXlsx[0].amountMinor)
        assertEquals(ExpenseCategoryCatalog.UTILITIES, parsedFromXlsx[0].category)

        val validatedXlsx = ExpenseImportValidationEngine.validate(parsedFromXlsx)
        assertEquals(2, validatedXlsx.accepted.size)
        assertEquals(0, validatedXlsx.rejected.size)

        val csvTemplate = ExcelWorkbookEngine.buildExpenseImportTemplateCsv(currency = "USD", isSwahili = true)
        val parsedUsdCsv = ExcelWorkbookEngine.parseExpensesFromSpreadsheetBytes(csvTemplate.toByteArray(), currency = "USD")
        assertEquals(2, parsedUsdCsv.size)
        assertEquals(5000L, parsedUsdCsv[0].amountMinor) // $50.00 -> 5000 cents

        val mixedCsv = """
            expenseNumber,expenseDateIso,firmName,title,category,paymentMethod,amount,notes
            EXP-201,2026-04-01,TANESCO,Umene wa Duka,Umeme na Maji,M-PESA,25000,Ok
            EXP-201,2026-04-01,Duplicate,Duplicate Voucher,Utilities,CASH,5000,Should fail duplicate
            EXP-202,2026-04-01,Bad, ,Rent,CASH,5000,Missing title
            EXP-203,2026-04-01,Zero,No Amount Row,Rent,CASH,0,Amount zero
        """.trimIndent()
        val parsedMixed = ExcelWorkbookEngine.parseExpensesFromSpreadsheetBytes(mixedCsv.toByteArray(), currency = "TZS")
        val existing = listOf(Expense(id = "e1", expenseNumber = "EXP-001", title = "Existing"))
        val validation = ExpenseImportValidationEngine.validate(parsedMixed, existing)
        assertEquals(1, validation.accepted.size)
        assertEquals(ExpenseCategoryCatalog.UTILITIES, validation.accepted.first().category)
        assertEquals("MPESA", validation.accepted.first().paymentMethod)
        assertEquals(3, validation.rejected.size)
        assertTrue(validation.rejected.any { ExpenseImportRejection.DUPLICATE_EXPENSE_NUMBER in it.reasons })
        assertTrue(validation.rejected.any { ExpenseImportRejection.MISSING_TITLE in it.reasons })
        assertTrue(validation.rejected.any { ExpenseImportRejection.INVALID_AMOUNT in it.reasons })
    }

    @Test
    fun expensesExport_buildsUnifiedXlsxCsvAndPdfOutputs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val biz = Business(
            id = "b1",
            name = "Umoja Stationery",
            currency = "TZS",
            invoiceAccentColorHex = "#0F766E"
        )
        val expenses = listOf(
            Expense(
                id = "e1",
                expenseNumber = "EXP-1001",
                expenseDateIso = "2026-03-10",
                firmName = "TANESCO",
                title = "Shop Electricity",
                category = ExpenseCategoryCatalog.UTILITIES,
                paymentMethod = "MPESA",
                amountMinor = 35000L
            ),
            Expense(
                id = "e2",
                expenseNumber = "EXP-1002",
                expenseDateIso = "2026-03-11",
                firmName = "Mlimani Landlord",
                title = "Monthly Shop Rent",
                category = ExpenseCategoryCatalog.RENT,
                paymentMethod = "BANK_TRANSFER",
                amountMinor = 250000L
            )
        )

        val xlsxSheets = ExcelWorkbookEngine.buildExpensesWorkbook(biz, expenses)
        assertEquals(2, xlsxSheets.size)
        val xlsxBytes = ExcelWorkbookEngine.buildWorkbookBytes(xlsxSheets, biz.invoiceAccentColorHex)
        assertEquals('P'.code.toByte(), xlsxBytes[0])

        val table = UniversalReportBuilder.buildExpensesLedgerTable(
            expenses = expenses,
            currency = "TZS",
            timezone = "Africa/Dar_es_Salaam",
            dateFormat = "DD/MM/YYYY",
            isSwahili = false
        )
        assertEquals(2, table.rows.size)
        assertTrue(table.kpis.any { it.first == "Total Expenses" && it.second.contains("285,000") })

        val csv = ReceiptAndExportHelper.buildGenericCsv(table.title, table.headers, table.rows, table.totalsRow)
        assertTrue(csv.contains("Shop Electricity"))
        assertTrue(csv.contains("TOTAL"))

        val pdfFile = File(context.cacheDir, "expenses_export_test.pdf")
        val pdfRes = ReceiptAndExportHelper.writeTabularReportPdfToUri(
            context = context,
            uri = Uri.fromFile(pdfFile),
            businessName = biz.name,
            businessMeta = "Currency: TZS",
            title = table.title,
            subtitle = table.subtitle,
            kpis = table.kpis,
            headers = table.headers,
            rows = table.rows,
            totalsRow = table.totalsRow,
            rightAlignedColumns = table.rightAlignedColumns,
            business = biz
        )
        assertTrue(pdfRes.isSuccess)
        assertTrue(pdfFile.exists() && pdfFile.length() > 100L)
        pdfFile.delete()
    }
}

package space.altavox.ui.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import space.altavox.domain.finance.AccountingEngine
import space.altavox.domain.finance.AgingBuckets
import space.altavox.domain.finance.DayBookEntry
import space.altavox.domain.finance.ItemProfitRow
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.finance.PartyProfitRow
import space.altavox.domain.finance.TaxReturnSummary
import space.altavox.domain.finance.TrialBalanceRow
import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.ChequeEntry
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.LoanAccount
import space.altavox.domain.model.OtherIncome
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SaleDocument
import space.altavox.domain.model.Supplier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExcelAndTemplateEngineTest {

    @Test
    fun inclusiveVatReceipt_keepsGrandTotalAndShowsTaxableBaseAndVat() {
        val business = Business(
            id = "biz_inclusive_receipt",
            name = "Yurian Enterprise",
            currency = "TZS",
            taxRateBps = 1800L,
            taxInclusivePricing = true
        )
        val sale = Sale(
            id = "sale_inclusive_receipt",
            businessId = business.id,
            receiptNumber = "INV-2000",
            taxEnabled = true,
            subtotalMinor = 2000L,
            taxMinor = 305L,
            totalMinor = 2000L,
            paidMinor = 2000L,
            items = listOf(
                mapOf(
                    "productId" to "service_typing",
                    "isService" to true,
                    "name" to "Typing",
                    "qty" to 4L,
                    "unitPriceMinor" to 500L,
                    "netLineMinor" to 2000L,
                    "taxRateBps" to 1800L,
                    "taxEnabled" to true
                )
            )
        )

        val thermal = ReceiptAndExportHelper.buildThermalReceiptText(business, null, sale)
        val html = ReceiptAndExportHelper.buildReceiptHtml(business, null, sale, isA4Invoice = false)
        val taxableValue = "Taxable value (excluding VAT): ${MoneyFormatter.format(1695L, "TZS")}"
        val vatLine = "VAT included (18.0%): ${MoneyFormatter.format(305L, "TZS")}"

        assertTrue(thermal.contains("Subtotal (tax inclusive)"))
        assertTrue(thermal.contains(taxableValue))
        assertTrue(thermal.contains(vatLine))
        assertTrue(thermal.contains(MoneyFormatter.format(2000L, "TZS")))
        assertTrue(html.contains("Subtotal (tax inclusive)"))
        assertTrue(html.contains(taxableValue))
        assertTrue(html.contains(vatLine))
        assertTrue(html.contains(MoneyFormatter.format(2000L, "TZS")))
    }

    @Test
    fun walkInPhoneAndIssuedCouponAppearOnReceiptAndStyledInvoice() {
        val business = Business(id = "biz_walkin", name = "Karibu Mart", currency = "TZS")
        val sale = Sale(
            id = "sale_walkin",
            businessId = business.id,
            receiptNumber = "INV-3001",
            customerName = "Asha Mushi",
            customerPhone = "255712345678",
            repeatVisitCouponCode = "AB12CD34",
            subtotalMinor = 1000L,
            totalMinor = 1000L,
            paidMinor = 1000L,
            items = listOf(mapOf("name" to "Tea", "qty" to 1L, "unitPriceMinor" to 1000L, "netLineMinor" to 1000L))
        )

        val thermal = ReceiptAndExportHelper.buildThermalReceiptText(business, null, sale)
        val html = ReceiptAndExportHelper.buildReceiptHtml(business, null, sale, isA4Invoice = true)
        val payload = UniversalInvoiceTemplateEngine.fromSale(business, sale)
        val styledHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business,
            branch = null,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.MODERN_ACCENT
        )

        listOf(thermal, html, styledHtml).forEach {
            assertTrue(it.contains("AB12CD34"))
            assertTrue(it.contains("255712345678"))
            assertTrue(it.contains("Asha Mushi"))
        }
    }

    @Test
    fun excelWorkbook_productsRoundTripXlsxAndCsv() {
        val biz = Business(id = "b1", name = "Kariakoo Traders", currency = "TZS")
        val products = listOf(
            Product(
                id = "p1",
                branchId = "br_main",
                name = "Rice Basmati 5kg",
                sku = "RIC-005",
                barcode = "62011223344",
                category = "Grains",
                brand = "Kilombero",
                unit = "Bag",
                purchasePriceMinor = 14000L,
                sellingPriceMinor = 18500L,
                wholesalePriceMinor = 17000L,
                taxRateBps = 1800L,
                stockQty = 3L,
                minStockLevel = 10L
            ),
            Product(
                id = "p2",
                branchId = "br_main",
                name = "Cooking Oil 1L & Olive",
                sku = "OIL-001",
                category = "Pantry",
                unit = "Bottle",
                purchasePriceMinor = 4500L,
                sellingPriceMinor = 6000L,
                wholesalePriceMinor = 5500L,
                taxRateBps = 1800L,
                stockQty = 25L,
                minStockLevel = 5L
            )
        )

        val sheets = ExcelWorkbookEngine.buildProductsWorkbook(biz, products)
        assertEquals(3, sheets.size)
        assertEquals("Products", sheets[0].name)
        assertEquals("Low_Stock_Reorder", sheets[1].name)

        val bytes = ExcelWorkbookEngine.buildWorkbookBytes(sheets)
        // OOXML ZIP magic header 'PK'
        assertEquals('P'.code.toByte(), bytes[0])
        assertEquals('K'.code.toByte(), bytes[1])

        val parsedProducts = ExcelWorkbookEngine.parseProductsFromSpreadsheetBytes(bytes, "br_imported")
        assertEquals(2, parsedProducts.size)
        assertEquals("Rice Basmati 5kg", parsedProducts[0].name)
        assertEquals("RIC-005", parsedProducts[0].sku)
        assertEquals(18500L, parsedProducts[0].sellingPriceMinor)
        assertEquals(3L, parsedProducts[0].stockQty)
        assertEquals("br_imported", parsedProducts[0].branchId)
        // Verify XML special chars like '&' survived escape + unescape round-trip
        assertEquals("Cooking Oil 1L & Olive", parsedProducts[1].name)

        // CSV fallback import with flexible headers
        val csv = """
            Item Name,Code,Category,Cost Price,Sale Price,Stock
            Sugar Brown 2kg,SUG-2,Groceries,5000,6500,40
        """.trimIndent()
        val csvParsed = ExcelWorkbookEngine.parseProductsFromSpreadsheetBytes(csv.toByteArray(), "br_csv")
        assertEquals(1, csvParsed.size)
        assertEquals("Sugar Brown 2kg", csvParsed[0].name)
        assertEquals(6500L, csvParsed[0].sellingPriceMinor)
        assertEquals(40L, csvParsed[0].stockQty)
    }

    @Test
    fun excelWorkbook_partiesAndBusinessReportsAndFinanceBuildValidWorkbooks() {
        val biz = Business(id = "b1", name = "Altavox Market", currency = "TZS")
        val customers = listOf(Customer(id = "c1", name = "Amina Wholesale", phone = "0712000111", priceTier = "WHOLESALE", creditLimitMinor = 500000L, outstandingBalanceMinor = 45000L))
        val suppliers = listOf(Supplier(id = "s1", name = "Tanga Cement Ltd", contactPerson = "Musa", phone = "0755000222", outstandingBalanceMinor = 120000L))

        val partiesBytes = ExcelWorkbookEngine.buildWorkbookBytes(
            ExcelWorkbookEngine.buildPartiesWorkbook(biz, customers, suppliers, emptyList())
        )
        val parsedCusts = ExcelWorkbookEngine.parseCustomersFromSpreadsheetBytes(partiesBytes)
        assertEquals(1, parsedCusts.size)
        assertEquals("Amina Wholesale", parsedCusts[0].name)
        assertEquals("WHOLESALE", parsedCusts[0].priceTier)
        assertEquals(45000L, parsedCusts[0].outstandingBalanceMinor)

        val reportsSheets = ExcelWorkbookEngine.buildBusinessReportsWorkbook(
            business = biz,
            sales = listOf(Sale(id = "s1", receiptNumber = "INV-101", totalMinor = 11800L, taxMinor = 1800L)),
            dayBookEntries = listOf(
                DayBookEntry(
                    id = "d1",
                    epochSeconds = 1700000000L,
                    type = "SALE",
                    referenceNumber = "INV-101",
                    partyName = "Walk-in",
                    paymentMode = "CASH",
                    amountMinor = 11800L,
                    isInflow = true
                )
            ),
            itemPnL = listOf(ItemProfitRow("p1", "Cement", "CEM-1", 2L, 40000L, 30000L, 10000L, 25.0)),
            partyPnL = listOf(PartyProfitRow("c1", "Amina", "0712000111", 1, 40000L, 30000L, 10000L, 0L)),
            taxSummary = TaxReturnSummary(10000L, 1800L, 0L, 0L, 1800L, emptyList()),
            receivablesAging = AgingBuckets(10000L, 0L, 0L, 10000L),
            payablesAging = AgingBuckets(5000L, 0L, 0L, 5000L),
            products = emptyList(),
            grossSalesMinor = 11800L,
            refundsMinor = 0L,
            cogsMinor = 5000L,
            grossProfitMinor = 6800L,
            expenseMinor = 1000L,
            otherIncomeMinor = 2500L,
            netProfitMinor = 5800L
        )
        assertEquals(8, reportsSheets.size)
        assertTrue(ExcelWorkbookEngine.buildWorkbookBytes(reportsSheets).size > 500)

        val financeSheets = ExcelWorkbookEngine.buildFinanceLedgerWorkbook(
            business = biz,
            banks = listOf(BankAccount(id = "bk1", accountName = "CRDB", bankName = "CRDB", balanceMinor = 250000L)),
            cheques = listOf(ChequeEntry(id = "ch1", chequeNumber = "CHQ-1", partyName = "Amina", amountMinor = 50000L)),
            loans = listOf(LoanAccount(id = "ln1", accountName = "WC Loan", lenderName = "NMB", principalMinor = 500000L, outstandingMinor = 400000L)),
            expenses = listOf(Expense(id = "ex1", title = "Electricity", amountMinor = 15000L)),
            otherIncomes = listOf(OtherIncome(id = "in1", title = "Delivery Fee", category = "Service", amountMinor = 8000L)),
            trialBalance = listOf(TrialBalanceRow("1010", "Cash", "ASSET", 50000L, 10000L, 40000L))
        )
        assertEquals(6, financeSheets.size)
        assertTrue(ExcelWorkbookEngine.buildWorkbookBytes(financeSheets).size > 500)
    }

    @Test
    fun universalInvoiceTemplates_renderAllThirteenStylesAcrossThreeCategories() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val biz = Business(
            id = "biz_1",
            name = "Simba Hardware Ltd",
            currency = "TZS",
            tinNumber = "123-456-789",
            vatNumber = "40-001122-Z",
            address = "Nyerere Road, Dar es Salaam",
            phone = "+255712345678",
            invoiceBankDetails = "CRDB Bank • A/C 015099887766",
            invoiceTermsAndConditions = "Goods sold are returnable within 7 days.",
            invoiceSignatureLabel = "Managing Director",
            invoiceShowTaxTable = true,
            invoiceShowAmountInWords = true,
            invoiceShowPartyBalance = true,
            showQrOnReceipt = true
        )
        val branch = Branch(id = "br_1", name = "Main Showroom")
        val customer = Customer(id = "c1", name = "Mwanza Builders", phone = "+255788000111", outstandingBalanceMinor = 75000L)
        val sale = Sale(
            id = "sale_99",
            receiptNumber = "INV-2026-099",
            customerId = "c1",
            customerName = "Mwanza Builders",
            cashierName = "Asha",
            paymentSummary = "MPESA",
            subtotalMinor = 100000L,
            taxMinor = 18000L,
            totalMinor = 118000L,
            paidMinor = 118000L,
            items = listOf(
                mapOf(
                    "productId" to "p1",
                    "name" to "Portland Cement 50kg",
                    "sku" to "CEM-50",
                    "qty" to 5L,
                    "unitPriceMinor" to 20000L,
                    "taxRateBps" to 1800L,
                    "taxAmountMinor" to 18000L,
                    "netLineMinor" to 100000L
                )
            )
        )

        val words = NumberToWordsConverter.toCurrencyWords(118000L, "TZS")
        assertEquals("One Hundred Eighteen Thousand Tanzanian Shillings Only", words)

        val usdWords = NumberToWordsConverter.toCurrencyWords(12550L, "USD")
        assertEquals("One Hundred Twenty Five US Dollars and Fifty Cents Only", usdWords)

        val zeroWords = NumberToWordsConverter.toCurrencyWords(0L, "TZS")
        assertEquals("Zero Tanzanian Shillings Only", zeroWords)
        val minimumLongWords = NumberToWordsConverter.toCurrencyWords(Long.MIN_VALUE, "TZS")
        assertTrue("Minimum Long amount must be handled without overflow", minimumLongWords.startsWith("Minus "))
        assertTrue("Large amounts must use the correct quintillion scale", minimumLongWords.contains("Quintillion"))
        val maximumLongWords = NumberToWordsConverter.toCurrencyWords(Long.MAX_VALUE, "TZS")
        assertTrue("Maximum Long amount must be handled without overflow", maximumLongWords.contains("Quintillion"))

        assertEquals(18, UniversalInvoiceTemplateStyle.entries.size)
        assertEquals(4, InvoiceTemplateCategory.entries.size)
        assertTrue("Accent palette should offer at least twelve distinct choices", INVOICE_ACCENT_PRESETS.size >= 12)
        assertEquals("Accent presets must be unique", INVOICE_ACCENT_PRESETS.size, INVOICE_ACCENT_PRESETS.map { it.hex }.distinct().size)
        listOf(
            UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC,
            UniversalInvoiceTemplateStyle.EXECUTIVE_DARK,
            UniversalInvoiceTemplateStyle.TEAL_WAVE,
            UniversalInvoiceTemplateStyle.LANDSCAPE_A5
        ).forEach { style ->
            assertEquals("${style.code} must be in the professional gallery", InvoiceTemplateCategory.PROFESSIONAL, style.category)
        }
        listOf(
            UniversalInvoiceTemplateStyle.PREMIUM_GRADIENT,
            UniversalInvoiceTemplateStyle.PREMIUM_GOLD,
            UniversalInvoiceTemplateStyle.PREMIUM_ACK
        ).forEach { style ->
            assertEquals("${style.code} must be in the premium gallery", InvoiceTemplateCategory.PREMIUM, style.category)
        }

        val payload = UniversalInvoiceTemplateEngine.fromSale(biz, sale, customer)
        for (style in UniversalInvoiceTemplateStyle.entries) {
            val html = UniversalInvoiceTemplateEngine.buildStyledHtml(
                business = biz.copy(invoiceTemplateStyle = style.code),
                branch = branch,
                payload = payload,
                overrideStyle = style
            )
            assertTrue("HTML for ${style.code} missing business name", html.contains("Simba Hardware Ltd"))
            assertTrue("HTML for ${style.code} missing invoice number", html.contains("INV-2026-099"))
            if (style == UniversalInvoiceTemplateStyle.LANDSCAPE_PRO) {
                assertTrue("Landscape template must request landscape paper", html.contains("@page { size: A4 landscape;"))
            }
            if (style == UniversalInvoiceTemplateStyle.COMPACT_HALF_PAGE) {
                assertTrue("Compact template must request A5 paper", html.contains("@page { size: A5 portrait;"))
            }
            if (style == UniversalInvoiceTemplateStyle.THERMAL_80MM || style == UniversalInvoiceTemplateStyle.THERMAL_58MM) {
                assertTrue("Thermal HTML missing compact qr-row", html.contains("""class="qr-row""""))
            } else {
                assertTrue("HTML for ${style.code} missing amount in words", html.contains("One Hundred Eighteen Thousand"))
                assertTrue("HTML for ${style.code} missing signatory", html.contains("Managing Director"))
            }
        }

        // Thermal print CSS must request the actual roll width, not the browser's A4 default.
        listOf(58L, 80L).forEach { rollWidth ->
            val thermalHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
                business = biz.copy(printerWidthMm = rollWidth),
                branch = branch,
                payload = payload,
                overrideStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM
            )
            assertTrue(
                "Thermal print page must match ${rollWidth}mm roll",
                thermalHtml.contains("@page { size: ${rollWidth}mm auto; margin: 2mm; }")
            )
            assertTrue("Thermal item headings should be repeatable on print pages", thermalHtml.contains("<thead>"))
            assertTrue("Thermal item columns should stay within the roll width", thermalHtml.contains("table-layout: fixed"))
        }

        val doc = SaleDocument(
            id = "doc_so_1",
            docNumber = "SO-2026-001",
            docType = "SALE_ORDER",
            customerName = "Mwanza Builders",
            totalMinor = 118000L,
            subtotalMinor = 100000L,
            taxMinor = 18000L,
            items = sale.items
        )
        val docPayload = UniversalInvoiceTemplateEngine.fromSaleDocument(biz, doc, customer)
        assertEquals("SALE ORDER", docPayload.docTitle)
        val extremeBalancePayload = UniversalInvoiceTemplateEngine.fromSaleDocument(
            biz,
            doc.copy(totalMinor = Long.MIN_VALUE, advancePaidMinor = Long.MAX_VALUE),
            customer
        )
        assertEquals("Document balance must not wrap on Long overflow", 0L, extremeBalancePayload.balanceMinor)

        val pdfFile = File(context.cacheDir, "test_styled_invoice.pdf")
        val pdfRes = UniversalInvoiceTemplateEngine.writeStyledInvoicePdfToUri(
            context = context,
            uri = Uri.fromFile(pdfFile),
            business = biz,
            branch = branch,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.LANDSCAPE_PRO
        )
        assertTrue(pdfRes.isSuccess)
        assertTrue(pdfFile.exists() && pdfFile.length() > 100L)
        pdfFile.delete()

        // Stress the PDF paginator with enough line items to require continuation pages.
        val longInvoiceFile = File(context.cacheDir, "test_styled_invoice_many_pages.pdf")
        val longPayload = payload.copy(
            items = List(120) { index ->
                mapOf(
                    "productId" to "p${index + 1}",
                    "name" to "Bulk product line ${index + 1}",
                    "qty" to 2L,
                    "unitPriceMinor" to 1500L,
                    "netLineMinor" to 3000L
                )
            }
        )
        val longPdfResult = UniversalInvoiceTemplateEngine.writeStyledInvoicePdfToUri(
            context = context,
            uri = Uri.fromFile(longInvoiceFile),
            business = biz,
            branch = branch,
            payload = longPayload,
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue("Long invoice PDF should render successfully", longPdfResult.isSuccess)
        assertTrue("Long invoice PDF should contain rendered pages", longInvoiceFile.exists() && longInvoiceFile.length() > 1000L)
        longInvoiceFile.delete()
    }

    @Test
    fun invoiceHtml_escapesUntrustedTextAndRejectsMalformedLogoData() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val unsafeBusiness = Business(
            id = "biz_html",
            name = """Acme <script>alert("x")</script> & Sons""",
            currency = "TZS",
            address = """1 Main St " onclick="alert(1)""",
            invoiceBankDetails = """Bank & Co <img src=x onerror=alert(1)>""",
            invoiceTermsAndConditions = """Terms 'quoted' & <b>bold</b>""",
            showLogoOnReceipt = true,
            logoBase64 = """AAAA" onerror="alert(1)"""
        )
        val branch = Branch(id = "br_html", name = """HQ <svg onload="alert(1)">""")
        val payload = UniversalInvoiceRenderPayload(
            docTitle = "TAX INVOICE",
            docNumber = """INV-"<test>""",
            status = "PAID",
            dateText = "2026-11-22",
            validUntilText = "",
            deliveryAddress = "",
            vehicleNumber = "",
            cashierOrActor = "",
            customerName = """Customer <script>alert(1)</script> & Co""",
            customerPhone = "",
            customerOutstandingMinor = null,
            paymentSummary = "CASH",
            subtotalMinor = 1000L,
            discountMinor = 0L,
            taxMinor = 0L,
            totalMinor = 1000L,
            paidMinor = 1000L,
            balanceMinor = 0L,
            items = listOf(mapOf("name" to """Item <img src=x onerror="x"> & 'quoted'""")),
            notes = """Note <iframe src=x> & "quoted" 'single'""",
            qrPayload = "safe-qr-payload",
            upiCode = "SAFE-REF",
            idempotencyRef = "SAFE-ID"
        )

        val html = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = unsafeBusiness,
            branch = branch,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue(html.contains("&lt;script&gt;"))
        assertTrue(html.contains("&lt;svg"))
        assertTrue(html.contains("&lt;img"))
        assertTrue(html.contains("&amp;"))
        assertTrue(html.contains("&quot;"))
        assertTrue(html.contains("&#39;"))
        assertTrue("Untrusted script markup must never be emitted as HTML", !html.contains("<script>"))
        assertTrue("Malformed logo data must not be interpolated into an image attribute", !html.contains("""onerror="alert(1)""""))
        assertTrue("Invalid logo data should omit the logo element", !html.contains("<img src="))

        val thermalHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = unsafeBusiness,
            branch = branch,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM
        )
        assertTrue(thermalHtml.contains("&lt;script&gt;"))
        assertTrue(!thermalHtml.contains("<script>"))
        assertTrue(!thermalHtml.contains("""onerror="alert(1)""""))
        assertTrue(!thermalHtml.contains("<img src="))
    }

    @Test
    fun invoiceHtml_lineTotalsAndTaxAggregationDoNotOverflowLong() {
        val business = Business(
            id = "biz_overflow",
            name = "Overflow Test",
            currency = "TZS",
            taxRateBps = 1800L,
            invoiceShowTaxTable = true
        )
        val payload = UniversalInvoiceRenderPayload(
            docTitle = "INVOICE",
            docNumber = "INV-OVERFLOW",
            status = "PAID",
            dateText = "2026-11-22",
            validUntilText = "",
            deliveryAddress = "",
            vehicleNumber = "",
            cashierOrActor = "",
            customerName = "Test Customer",
            customerPhone = "",
            customerOutstandingMinor = null,
            paymentSummary = "CASH",
            subtotalMinor = Long.MAX_VALUE,
            discountMinor = 0L,
            taxMinor = 0L,
            totalMinor = Long.MAX_VALUE,
            paidMinor = Long.MAX_VALUE,
            balanceMinor = 0L,
            items = listOf(
                mapOf("name" to "Huge quantity", "qty" to Long.MAX_VALUE, "unitPriceMinor" to 2L),
                mapOf("name" to "Another huge line", "qty" to Long.MAX_VALUE, "unitPriceMinor" to 2L)
            ),
            notes = "",
            qrPayload = "",
            upiCode = "",
            idempotencyRef = ""
        )

        val html = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business,
            branch = null,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue("Line amount should saturate instead of wrapping negative", html.contains(MoneyFormatter.format(Long.MAX_VALUE, "TZS")))
        assertTrue("Taxable amount should remain a valid positive amount", !html.contains("-9,223,372,036,854,775,808"))
    }

    @Test
    fun invoiceTaxDisclosure_distinguishesInclusiveAndExclusivePercentageTax() {
        val business = Business(
            id = "biz_tax_mode",
            name = "Tax Mode Test",
            currency = "TZS",
            taxRateBps = 1800L,
            invoiceShowTaxTable = true
        )
        val payload = UniversalInvoiceRenderPayload(
            docTitle = "TAX INVOICE",
            docNumber = "INV-TAX-MODE",
            status = "PAID",
            dateText = "2026-11-22",
            validUntilText = "",
            deliveryAddress = "",
            vehicleNumber = "",
            cashierOrActor = "",
            customerName = "Test Customer",
            customerPhone = "",
            customerOutstandingMinor = null,
            paymentSummary = "CASH",
            subtotalMinor = 11800L,
            discountMinor = 0L,
            taxMinor = 1800L,
            totalMinor = 11800L,
            paidMinor = 11800L,
            balanceMinor = 0L,
            items = listOf(
                mapOf(
                    "name" to "Inclusive item",
                    "qty" to 1L,
                    "unitPriceMinor" to 11800L,
                    "taxRateBps" to 1800L,
                    "netLineMinor" to 11800L
                )
            ),
            notes = "",
            qrPayload = "",
            upiCode = "",
            idempotencyRef = ""
        )

        val inclusiveHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business.copy(taxInclusivePricing = true),
            branch = null,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue(inclusiveHtml.contains("Tax type: Percentage"))
        assertTrue(inclusiveHtml.contains("Inclusive (included in item prices)"))
        assertTrue(inclusiveHtml.contains("Subtotal (tax inclusive)"))
        assertTrue(inclusiveHtml.contains("Tax / VAT (included)"))
        assertTrue("Inclusive tax breakdown must extract 18% from 11,800 to 10,000 taxable value", inclusiveHtml.contains(MoneyFormatter.format(10_000L, "TZS")))
        assertTrue(inclusiveHtml.contains(MoneyFormatter.format(1800L, "TZS")))
        assertTrue(inclusiveHtml.contains("Percentage-based tax"))

        val taxOffHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business.copy(taxInclusivePricing = true),
            branch = null,
            payload = payload.copy(taxMinor = 0L, taxEnabled = false),
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue(taxOffHtml.contains("Tax / VAT (off)"))
        assertTrue(taxOffHtml.contains("Tax disabled for this sale"))
        assertTrue(taxOffHtml.contains("No tax"))
        assertFalse(taxOffHtml.contains("TAX / VAT BREAKDOWN"))

        val exclusiveHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business.copy(taxInclusivePricing = false),
            branch = null,
            payload = payload.copy(
                subtotalMinor = 10000L,
                totalMinor = 11800L,
                paidMinor = 11800L
            ),
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue(exclusiveHtml.contains("Exclusive (added to item prices)"))
        assertTrue(exclusiveHtml.contains("Tax / VAT (added)"))
        assertTrue(exclusiveHtml.contains("Tax type: Percentage"))

        val inclusiveThermal = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business.copy(
                taxInclusivePricing = true,
                invoiceTemplateStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM.code
            ),
            branch = null,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.THERMAL_80MM
        )
        assertTrue(inclusiveThermal.contains("Tax type: Percentage"))
        assertTrue(inclusiveThermal.contains("Tax included in item prices"))
        assertTrue(inclusiveThermal.contains("Subtotal (tax inclusive)"))

        val fixedTaxHtml = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business.copy(taxInclusivePricing = false),
            branch = null,
            payload = payload.copy(
                subtotalMinor = 20000L,
                taxMinor = 1000L,
                totalMinor = 21000L,
                paidMinor = 21000L,
                balanceMinor = 0L,
                items = listOf(
                    mapOf(
                        "name" to "Fixed levy item",
                        "qty" to 2L,
                        "unitPriceMinor" to 10000L,
                        "taxCalculationType" to "FIXED_AMOUNT",
                        "fixedTaxMinorPerUnit" to 500L
                    )
                )
            ),
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue(fixedTaxHtml.contains("Fixed amount"))
        assertTrue(fixedTaxHtml.contains("per unit"))
        assertTrue(fixedTaxHtml.contains("Fixed TZS"))
        assertFalse(fixedTaxHtml.contains("VAT / Tax 18.0%"))
    }

    @Test
    fun otherIncomeJournal_isBalancedDoubleEntry() {
        val jrn = AccountingEngine.buildOtherIncomeJournal(
            incomeId = "inc_101",
            title = "Delivery Surcharge",
            amountMinor = 12500L,
            paymentMethod = "MPESA"
        )
        assertEquals(12500L, jrn.totalDebitMinor)
        assertEquals(12500L, jrn.totalCreditMinor)
        assertTrue(jrn.lines.any { it["accountCode"] == "1020" && it["debitMinor"] == 12500L })
        assertTrue(jrn.lines.any { it["accountCode"] == "4100" && it["creditMinor"] == 12500L })
    }

    @Test
    fun invoiceReceiptAndReportHtml_renderDigitalSignatureAndBusinessTypeCategoryOnlyWhenEnabled() {
        val bmp = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
        val sigBase64 = try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                strokeWidth = 4f
            }
            canvas.drawLine(20f, 40f, 140f, 40f, paint)
            val baos = java.io.ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } finally {
            bmp.recycle()
        }

        val business = Business(
            id = "biz_sig_html",
            name = "Altavox Stationery",
            businessType = "Stationery & Services",
            businessCategory = "Printing & Binding",
            signatureBase64 = sigBase64,
            invoiceSignatureLabel = "Managing Director",
            showSignatureOnInvoice = true,
            showBusinessTypeOnInvoice = true,
            showBusinessCategoryOnInvoice = true
        )
        val payload = UniversalInvoiceRenderPayload(
            docTitle = "TAX INVOICE",
            docNumber = "INV-77",
            status = "PAID",
            dateText = "2026-12-06",
            validUntilText = "",
            deliveryAddress = "",
            vehicleNumber = "",
            cashierOrActor = "",
            customerName = "Juma K",
            customerPhone = "",
            customerOutstandingMinor = null,
            paymentSummary = "CASH",
            subtotalMinor = 30000L,
            discountMinor = 0L,
            taxMinor = 0L,
            taxEnabled = false,
            totalMinor = 30000L,
            paidMinor = 30000L,
            balanceMinor = 0L,
            items = listOf(mapOf("name" to "A4 Paper Ream", "qty" to 2L, "unitPriceMinor" to 15000L, "netLineMinor" to 30000L)),
            notes = "",
            qrPayload = "UPOS|INV-77",
            upiCode = "altavox@upos",
            idempotencyRef = "ref-77"
        )

        val invoiceHtmlOn = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = business,
            branch = null,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertTrue(invoiceHtmlOn.contains("alt=\"Authorized Signature\""))
        assertTrue(invoiceHtmlOn.contains("Managing Director"))
        assertTrue(invoiceHtmlOn.contains("Stationery &amp; Services • Printing &amp; Binding"))

        val sale = Sale(
            id = "sale_77",
            businessId = business.id,
            receiptNumber = "RCP-77",
            totalMinor = 30000L,
            paidMinor = 30000L,
            subtotalMinor = 30000L,
            customerName = "Juma K",
            items = listOf(mapOf("name" to "A4 Paper Ream", "qty" to 2L, "unitPriceMinor" to 15000L, "netLineMinor" to 30000L))
        )
        val receiptHtmlOn = ReceiptAndExportHelper.buildReceiptHtml(
            business = business,
            branch = null,
            sale = sale,
            isA4Invoice = true
        )
        assertTrue(receiptHtmlOn.contains("alt=\"Authorized Signature\""))
        assertTrue(receiptHtmlOn.contains("Stationery &amp; Services • Printing &amp; Binding"))

        val reportHtmlOn = ReceiptAndExportHelper.buildTabularReportHtml(
            businessName = business.name,
            businessMeta = "Stationery & Services",
            title = "Daily Sales Report",
            subtitle = "Branch HQ",
            kpis = listOf("Total" to "TZS 30,000"),
            headers = listOf("Item", "Total"),
            rows = listOf(listOf("A4 Paper", "30,000")),
            business = business
        )
        assertTrue(reportHtmlOn.contains("alt=\"Authorized Signature\""))
        assertTrue(reportHtmlOn.contains("Managing Director"))

        val disabledBiz = business.copy(
            showSignatureOnInvoice = false,
            showBusinessTypeOnInvoice = false,
            showBusinessCategoryOnInvoice = false
        )
        val invoiceHtmlOff = UniversalInvoiceTemplateEngine.buildStyledHtml(
            business = disabledBiz,
            branch = null,
            payload = payload,
            overrideStyle = UniversalInvoiceTemplateStyle.CORPORATE_CLASSIC
        )
        assertFalse(invoiceHtmlOff.contains("alt=\"Authorized Signature\""))
        assertFalse(invoiceHtmlOff.contains("Printing &amp; Binding"))
    }
}

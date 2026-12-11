package space.altavox.domain.analyst

import space.altavox.domain.model.BankAccount
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier
import com.google.firebase.Timestamp
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CsvAnalystEngineTest {

    @Test
    fun parseCsvText_handlesQuotesSemicolonsTabsAndBom() {
        val quotedCsv = "\uFEFF\"category\",\"note, extra\",\"amount\"\n\"Electronics\",\"Dual \"\"Sim\"\" Phone\",\"$1,250.50\"\n\"Food\";\"NA\";\"(100.00)\""
        val tableComma = CsvAndGcsLoader.parseCsvText(quotedCsv, "sales_csv", "LOCAL_CSV")
        assertEquals(listOf("category", "note, extra", "amount"), tableComma.headers)
        assertEquals(2, tableComma.rows.size)
        assertEquals("Dual \"Sim\" Phone", tableComma.rows[0][1])
        assertEquals("$1,250.50", tableComma.rows[0][2])

        val semicolonCsv = "region;sales;qty\nDar;1.234,50;5\nArusha;900,25;3"
        val tableSemi = CsvAndGcsLoader.parseCsvText(semicolonCsv, "regions", "LOCAL_CSV")
        assertEquals(listOf("region", "sales", "qty"), tableSemi.headers)
        assertEquals(2, tableSemi.rows.size)

        val tabCsv = "item\tcost\tdate\nCoffee\t4500\t2026-03-15"
        val tableTab = CsvAndGcsLoader.parseCsvText(tabCsv, "items_tsv", "LOCAL_CSV")
        assertEquals(listOf("item", "cost", "date"), tableTab.headers)
        assertEquals("4500", tableTab.rows.single()[1])
    }

    @Test
    fun cleanNumberAndDateParsers_handleCurrencyParenthesesEuropeanAndYearMonth() {
        assertEquals(1250.50, CsvAndGcsLoader.parseCleanNumber("$1,250.50")!!, 0.001)
        assertEquals(-450.0, CsvAndGcsLoader.parseCleanNumber("(450.00)")!!, 0.001)
        assertEquals(1234.56, CsvAndGcsLoader.parseCleanNumber("1.234,56")!!, 0.001)
        assertEquals(25000.0, CsvAndGcsLoader.parseCleanNumber("TZS 25,000")!!, 0.001)
        assertNull(CsvAndGcsLoader.parseCleanNumber("N/A"))
        assertNull(CsvAndGcsLoader.parseCleanNumber("null"))
        assertNull(CsvAndGcsLoader.parseCleanNumber("--"))

        assertNotNull(CsvAndGcsLoader.parseCleanDateEpochMillis("2026-04-12"))
        assertNotNull(CsvAndGcsLoader.parseCleanDateEpochMillis("12/04/2026"))
        assertNotNull(CsvAndGcsLoader.parseCleanDateEpochMillis("20260412"))
        assertNull(CsvAndGcsLoader.parseCleanDateEpochMillis("2026"))
        assertNotNull(CsvAndGcsLoader.buildYearMonthEpoch("2026", "Mar"))
        assertNull(CsvAndGcsLoader.buildYearMonthEpoch("not_a_year", "03"))
    }

    @Test
    fun buildGcsCandidateUrls_handlesGsAndHttps() {
        val (gcsName, gcsUrls) = CsvAndGcsLoader.buildGcsCandidateUrls("gs://my-bucket/reports/sales data.csv")
        assertEquals("sales data.csv", gcsName)
        assertEquals(2, gcsUrls.size)
        assertTrue(gcsUrls[0].contains("storage.googleapis.com/storage/v1/b/my-bucket/o/reports%2Fsales%20data.csv?alt=media"))
        assertTrue(gcsUrls[1].contains("storage.googleapis.com/my-bucket/reports/sales%20data.csv"))

        val (httpsName, httpsUrls) = CsvAndGcsLoader.buildGcsCandidateUrls("https://example.com/data/orders.csv?token=1")
        assertEquals("orders.csv", httpsName)
        assertEquals(listOf("https://example.com/data/orders.csv?token=1"), httpsUrls)

        val (localName, localUrls) = CsvAndGcsLoader.buildGcsCandidateUrls("http://127.0.0.1:8080/test.csv")
        assertEquals("test.csv", localName)
        assertEquals(listOf("http://127.0.0.1:8080/test.csv"), localUrls)

        val rejectedRemoteHttp = runCatching {
            CsvAndGcsLoader.buildGcsCandidateUrls("http://example.com/data/orders.csv")
        }
        assertTrue(rejectedRemoteHttp.isFailure)
    }

    @Test
    fun buildLivePosTables_mapsAllPosEntitiesToRelationalTables() {
        val tables = CsvAndGcsLoader.buildLivePosTables(
            sales = listOf(
                Sale(
                    id = "s1",
                    receiptNumber = "INV-101",
                    customerId = "c1",
                    customerName = "Asha",
                    cashierName = "John",
                    status = "COMPLETED",
                    subtotalMinor = 10000L,
                    taxMinor = 1800L,
                    totalMinor = 11800L,
                    paidMinor = 11800L,
                    costOfGoodsMinor = 7000L,
                    createdAt = Timestamp.now()
                )
            ),
            products = listOf(
                Product(
                    id = "p1",
                    name = "Arabica 500g",
                    sku = "ARB-500",
                    category = "Coffee",
                    purchasePriceMinor = 7000L,
                    sellingPriceMinor = 10000L,
                    stockQty = 15L
                )
            ),
            purchases = listOf(PurchaseOrder(id = "po1", poNumber = "PO-1", supplierId = "sup1", supplierName = "Kilima", totalCostMinor = 50000L, createdAt = Timestamp.now())),
            expenses = listOf(Expense(id = "ex1", title = "Rent", category = "Rent", amountMinor = 12000L, paymentMethod = "BANK", createdAt = Timestamp.now())),
            customers = listOf(Customer(id = "c1", name = "Asha", totalSpentMinor = 11800L)),
            suppliers = listOf(Supplier(id = "sup1", name = "Kilima", totalPurchasedMinor = 50000L)),
            bankAccounts = listOf(BankAccount(id = "b1", bankName = "CRDB", accountName = "Main", balanceMinor = 90000L, isDefault = true))
        )
        assertEquals(6, tables.size)
        assertTrue(tables.any { it.name == "pos_sales" && it.rows.single()[13] == "48.00" })
        assertTrue(tables.any { it.name == "pos_bank_accounts" && it.rows.single()[3] == "900.00" })
    }

    @Test
    fun profilerAndAnalyticsEngine_computesJoinsRegressionOutliersDriversAndSegments() {
        val ordersCsv = """
            order_id,product_id,category,order_date,unit_price,quantity,discount,revenue,cost
            O1,P1,Electronics,2026-01-05,100.0,2,0.0,200.0,120.0
            O2,P2,Grocery,2026-02-10,50.0,4,0.0,200.0,110.0
            O3,P1,Electronics,2026-03-12,120.0,3,0.0,360.0,200.0
            O4,P3,Fashion,2026-04-14,80.0,5,0.0,400.0,220.0
            O5,P2,Grocery,2026-05-18,60.0,6,0.0,360.0,210.0
            O6,P3,Fashion,2026-06-10,90.0,3,0.0,270.0,150.0
            O7,P2,Grocery,2026-07-12,75.0,4,0.0,300.0,170.0
            O8,P1,Electronics,2026-08-14,110.0,2,0.0,220.0,125.0
            O9,P1,Electronics,2026-09-20,950.0,10,0.0,9500.0,5000.0
            O9,P1,Electronics,2026-09-20,950.0,10,0.0,9500.0,5000.0
        """.trimIndent()
        val productsCsv = """
            product_id,name
            P1,Smart Router
            P2,Olive Oil
            P3,Cotton Shirt
        """.trimIndent()

        val tOrders = CsvAndGcsLoader.parseCsvText(ordersCsv, "orders", "LOCAL_CSV")
        val tProducts = CsvAndGcsLoader.parseCsvText(productsCsv, "products", "LOCAL_CSV")

        val bundle = DataProfilerAndAnalyticsEngine.analyze(
            datasetName = "SalesSuite",
            tables = listOf(tOrders, tProducts),
            question = "Analyze revenue segments and drivers over time"
        )

        val ordersProfile = bundle.profile.tables.first { it.tableName == "orders" }
        assertEquals(1, ordersProfile.duplicateRowCount)
        assertTrue("product_id" in ordersProfile.joinKeys)
        assertTrue(bundle.profile.joins.any { it.columnName == "product_id" && it.overlapCount == 3 })

        val profileJson = JSONObject(bundle.profile.toProfileJson())
        assertEquals(2, profileJson.getInt("table_count"))
        assertEquals(1, profileJson.getJSONArray("tables").getJSONObject(0).getInt("duplicate_rows"))

        val report = bundle.fallbackReport
        assertTrue(report.charts.any { it.type == "bar" })
        assertTrue(report.charts.any { it.type == "line" })
        assertTrue(report.charts.any { it.type == "heatmap" })
        assertTrue(report.charts.any { it.type == "barh" })
        assertTrue(report.charts.any { it.type == "scatter" })
        assertTrue(report.tables.any { it.title.contains("Outliers") })
        assertTrue(report.tables.any { it.title.contains("Segmentation") })
        assertTrue(report.tables.any { it.title.contains("Joined View") })

        val reportJson = JSONObject(report.toReportJson())
        val jsonTables = reportJson.getJSONArray("tables")
        for (i in 0 until jsonTables.length()) {
            assertTrue(jsonTables.getJSONObject(i).getJSONArray("rows").length() <= 20)
        }
    }

    @Test
    fun profilerAndAnalyticsEngine_derivesLineItemRevenueWhenExplicitTotalMissing() {
        val lineItems = AnalystTable(
            name = "order_details",
            sourceType = "LOCAL_CSV",
            headers = listOf("order_id", "category", "unitPrice", "quantity", "discount"),
            rows = listOf(
                listOf("1", "Drinks", "100", "2", "0.1"),
                listOf("2", "Drinks", "50", "4", "0"),
                listOf("3", "Snacks", "20", "5", "0"),
                listOf("4", "Snacks", "25", "2", "0"),
                listOf("5", "Coffee", "80", "2", "0")
            )
        )
        val bundle = DataProfilerAndAnalyticsEngine.analyze(
            datasetName = "NorthwindLike",
            tables = listOf(lineItems),
            question = "Show derived revenue"
        )
        assertTrue(bundle.fallbackReport.insights.any { it.title.contains("Derived Line-Item Revenue") })
        assertTrue(bundle.groundedContextForAi.contains("DERIVED_LINE_REVENUE"))
    }

    @Test
    fun htmlAndZipExport_includesJsonCsvAndHtmlEntries() {
        val table = CsvAndGcsLoader.parseCsvText(
            "category,revenue\nCoffee,1500\nTea,900\nJuice,600",
            "sales",
            "LOCAL_CSV"
        )
        val bundle = DataProfilerAndAnalyticsEngine.analyze("Shop", listOf(table), "Top categories?")
        val html = CsvAndGcsLoader.buildHtmlReportDocument(bundle.fallbackReport, bundle.profile, "Shop")
        assertTrue(html.contains("<!DOCTYPE html>"))
        assertTrue(html.contains("Top categories?"))

        val baos = ByteArrayOutputStream()
        CsvAndGcsLoader.writeReportBundleZip(baos, bundle.fallbackReport, bundle.profile, "Shop")
        val entryNames = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryNames += entry.name
                zis.closeEntry()
            }
        }
        assertTrue("report.json" in entryNames)
        assertTrue("profile.json" in entryNames)
        assertTrue("report.html" in entryNames)
        assertTrue(entryNames.any { it.startsWith("analysis/") && it.endsWith(".csv") })
        assertTrue(entryNames.any { it.startsWith("charts/") && it.endsWith(".png") })
    }

    @Test
    fun remoteReportParserPreservesReportSectionsAndEmbeddedChart() {
        val remote = JSONObject(
            """{"dataset_name":"Shop","question":"Top categories?","title":"Revenue analysis","executive_summary":"Coffee leads.","insights":[{"title":"Top category","detail":"Coffee generated 1500.","metric":"62.5%"}],"charts":[{"title":"Revenue by category","type":"bar","caption":"Top two groups","image":"data:image/png;base64,AA=="}],"tables":[{"title":"Category totals","columns":["Category","Revenue"],"rows":[["Coffee",1500],["Tea",900]]}],"methodology":"Grouped by category.","recommendations":["Review coffee stock."],"generated_at":"2026-11-29"}"""
        )
        val report = RemoteCsvAnalystClient.parseReport(remote, "Fallback", "Question")

        assertEquals("Shop", report.datasetName)
        assertEquals("Top categories?", report.question)
        assertTrue(report.isAiGenerated)
        assertEquals("62.5%", report.insights.single().metricBadge)
        assertEquals("data:image/png;base64,AA==", report.charts.single().imageDataUrl)
        assertEquals("Revenue by category", report.charts.single().title)
        assertEquals("1500", report.tables.single().rows.first()[1])
        assertEquals("Review coffee stock.", report.recommendations.single())
    }

    @Test
    fun pdfExporterWritesValidPdfBytes() {
        val report = AnalyticalReport(
            datasetName = "Shop",
            question = "What sells best?",
            title = "Sales summary",
            executiveSummary = "Coffee is the leading category.",
            insights = emptyList(),
            charts = emptyList(),
            tables = emptyList(),
            methodology = "Grouped by category.",
            limitations = emptyList(),
            recommendations = listOf("Review reorder levels.")
        )
        val output = ByteArrayOutputStream()
        AnalystPdfExporter.write(output, "Shop", report)

        assertTrue(output.toByteArray().copyOfRange(0, 4).contentEquals("%PDF".toByteArray()))
    }

    @Test
    fun buildCsvForAnalysisAndAnalystTable_escapesSpecialCharsAndIncludesAllRows() {
        val rows = (1..25).map { idx ->
            listOf("Item \"$idx\", Special", (idx * 100).toString())
        }
        val spec = AnalysisTableSpec(
            title = "Top Products / 2026!",
            headers = listOf("Product, Name", "Revenue"),
            rows = rows
        )
        val csv = CsvAndGcsLoader.buildCsvForAnalysisTable(spec)
        val lines = csv.trimEnd().lines()
        assertEquals(26, lines.size)
        assertEquals("\"Product, Name\",Revenue", lines.first())
        assertEquals("\"Item \"\"1\"\", Special\",100", lines[1])
        assertEquals("\"Item \"\"25\"\", Special\",2500", lines.last())
        assertEquals("top_products_2026.csv", CsvAndGcsLoader.buildSafeCsvFileName(spec.title))
    }
}

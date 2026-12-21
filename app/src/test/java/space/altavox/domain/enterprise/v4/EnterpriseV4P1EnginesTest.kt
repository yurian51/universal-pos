package space.altavox.domain.enterprise.v4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Sale
import space.altavox.domain.model.Supplier

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EnterpriseV4P1EnginesTest {

    @Test
    fun bulkOperationsStudioCoversAllModulesWithConditionsAndSafety() {
        val products = listOf(
            Product(id = "p1", name = "Paper Ream", sellingPriceMinor = 1_500_000L, category = "Paper", taxRateBps = 0L, stockQty = 10L),
            Product(id = "p2", name = "Pen Box", sellingPriceMinor = 500_000L, category = "Stationery", taxRateBps = 0L, stockQty = 2L)
        )
        val cond = BulkConditionFilter(field = "category", operator = BulkFilterOperator.EQUALS, value = "Paper")
        val delta = BulkOperationsStudioEngine.previewProductOperation(
            products, setOf("p1", "p2"), BulkOperationType.PRICE_FIXED_DELTA, "100000", cond
        ).getOrThrow()
        assertEquals(1, delta.affectedCount)
        assertEquals("1600000", delta.rows.first().afterValue)
        assertEquals(100_000L, delta.estimatedPriceDeltaMinor)
        assertTrue(BulkOperationsStudioEngine.encodeDiffCsv(delta.rows).contains("Paper Ream"))
        assertTrue(BulkOperationsStudioEngine.encodeRollbackJson(delta.rows).contains("1500000"))

        val expenses = listOf(Expense(id = "e1", title = "Fuel", category = "Misc", amountMinor = 500_000L))
        assertEquals("Transport", BulkOperationsStudioEngine.previewExpenseRecategorize(expenses, setOf("e1"), "Transport").getOrThrow().updatedExpenses.first().category)

        val purchases = listOf(PurchaseOrder(id = "po1", poNumber = "PO-01", qcStatus = "PENDING"))
        assertEquals("PASSED", BulkOperationsStudioEngine.previewPurchaseQcUpdate(purchases, setOf("po1"), "passed").getOrThrow().updatedPurchases.first().qcStatus)

        val owner = BusinessMember(id = "m1", userId = "u1", displayName = "Boss", role = "BUSINESS_OWNER")
        assertTrue(BulkOperationsStudioEngine.previewMemberOperation(listOf(owner), setOf("m1"), BulkOperationType.MEMBER_ROLE_CHANGE, "CASHIER", "u2").isFailure)

        val sales = listOf(Sale(id = "s1", receiptNumber = "INV-1"))
        assertTrue(BulkOperationsStudioEngine.previewSaleAnnotation(sales, setOf("s1"), "Checked by audit").getOrThrow().warning.contains("Accounting Lock"))

        val customers = listOf(Customer(id = "c1", name = "Amina", creditLimitMinor = 100_000L, customerType = "RETAIL"))
        assertEquals(5_000_000L, BulkOperationsStudioEngine.previewCustomerOperation(customers, setOf("c1"), BulkOperationType.CREDIT_LIMIT, "5000000").getOrThrow().updatedCustomers.first().creditLimitMinor)
    }

    @Test
    fun dataImportStudioHandlesMultiFormatProfilingAndReconciliation() {
        val existingProd = Product(id = "p1", name = "A4 Ream", sku = "STA-001", barcode = "123")
        val prodCsv = """
            name,sku,barcode,sellingPrice,purchasePrice,stockQty
            A4 Ream Dup,STA-001,999,15000,11000,10
            Blue Pen,PEN-01,456,500,300,100
        """.trimIndent()
        val pfProd = DataImportStudioEngine.preflightCsv(ImportEntityType.PRODUCT, prodCsv, existingProducts = listOf(existingProd)).getOrThrow()
        assertEquals(ImportSourceFormat.CSV, pfProd.sourceFormat)
        assertEquals(1, pfProd.acceptedCount)
        assertEquals(1, pfProd.rejectedCount)
        assertEquals(100L, pfProd.reconciliation?.sourceTotalUnits)
        assertEquals(1, pfProd.reconciliation?.chunkCount)

        val supJson = """[{"name":"Kariakoo Paper","phone":"0754112233","tin":"111-222","openingBalance":"25000"}]"""
        val pfSup = DataImportStudioEngine.preflightCsv(ImportEntityType.SUPPLIER, supJson, fileName = "suppliers.json", existingSuppliers = listOf(Supplier(id = "x", phone = "+255700000000"))).getOrThrow()
        assertEquals(ImportSourceFormat.JSON, pfSup.sourceFormat)
        assertEquals(1, pfSup.acceptedCount)
        assertEquals(2_500_000L, pfSup.reconciliation?.acceptedTotalMinor)

        val expXml = "<rows><row><title>LUKU</title><amount>85000</amount><date>2026-12-01</date></row></rows>"
        val pfExp = DataImportStudioEngine.preflightCsv(ImportEntityType.EXPENSE, expXml, fileName = "exp.xml").getOrThrow()
        assertEquals(ImportSourceFormat.XML, pfExp.sourceFormat)
        assertEquals(1, pfExp.acceptedCount)

        val stockCsv = "sku,stockQty,reason\nSTA-001,25,Opening\nSTA-001,30,Dup\nUNKNOWN,5,Bad"
        val pfStock = DataImportStudioEngine.preflightCsv(ImportEntityType.OPENING_STOCK, stockCsv, existingProducts = listOf(existingProd)).getOrThrow()
        assertEquals(1, pfStock.acceptedCount)
        assertEquals(2, pfStock.rejectedCount)
        assertEquals("255712345678", DataImportStudioEngine.normalizeTzPhone("0712 345 678"))
    }

    @Test
    fun commandPaletteEnforcesPermissionsCustomCommandsAndFavorites() {
        val cashier = CommandPaletteEngine.filter("/copilot", setOf(PosPermission.CREATE_SALES), isOwnerOrAdmin = false)
        assertTrue(cashier.isEmpty())

        val custom = listOf(CommandShortcut("/custom", "Custom", "Maalum", "Custom route", "Njia maalum", "REPORTS", isCustom = true))
        val analyst = CommandPaletteEngine.filter("/", setOf(PosPermission.VIEW_INTELLIGENCE), isOwnerOrAdmin = false, customCommands = custom, favoriteSlashes = setOf("/custom"))
        assertEquals("/custom", analyst.first().slash)
    }

    @Test
    fun pluginSdkBlocksDclSsrfHttpAndUnknownScopes() {
        val valid = """
            {
              "pluginId": "tz.fiscal.hook",
              "name": "Fiscal Webhook",
              "version": "1.2.0",
              "minPosVersion": 1,
              "scopes": ["READ_SALES", "WEBHOOK_RECEIPT"],
              "hooks": ["ON_SALE_COMPLETED"],
              "webhookUrl": "https://api.example.org/hook"
            }
        """.trimIndent()
        val spec = PluginSdkEngine.validateManifestJson(valid).getOrThrow()
        assertTrue(spec.manifestSha256.length == 64)

        assertTrue(PluginSdkEngine.validateManifestJson(valid.replace("https://api.example.org/hook", "https://172.16.0.1/internal")).isFailure)
        assertTrue(PluginSdkEngine.validateManifestJson(valid.replace("https://api.example.org/hook", "http://api.example.org/hook")).isFailure)
        assertTrue(PluginSdkEngine.validateManifestJson(valid.replace("READ_SALES", "EXECUTE_SHELL")).isFailure)
        assertTrue(PluginSdkEngine.validateManifestJson(valid.replace("Fiscal Webhook", "Load payload.dex")).isFailure)
    }

    @Test
    fun complianceReadinessAndPdpcValidationWorkAccurately() {
        assertEquals(0, ComplianceCenterEngine.evaluateReadinessScorePct(emptyList()))
        assertEquals(100, ComplianceCenterEngine.evaluateReadinessScorePct(listOf("COMPLIANT", "COMPLIANT")))
        assertEquals(37, ComplianceCenterEngine.evaluateReadinessScorePct(listOf("COMPLIANT", "PARTIAL", "NON_COMPLIANT", "NEEDS_EVIDENCE")))
        assertTrue(ComplianceCenterEngine.validatePdpcRequest("ACCESS", "Juma", "Customer requested ledger export").isSuccess)
        assertTrue(ComplianceCenterEngine.validatePdpcRequest("INVALID", "Juma", "Summary").isFailure)
    }
}

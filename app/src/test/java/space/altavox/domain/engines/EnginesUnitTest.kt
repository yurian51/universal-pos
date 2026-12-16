package space.altavox.domain.engines

import com.google.firebase.Timestamp
import space.altavox.domain.finance.PaymentMethod
import space.altavox.domain.model.BiSnapshot
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.CashSession
import space.altavox.domain.model.Customer
import space.altavox.domain.model.Expense
import space.altavox.domain.model.IndustryProfile
import space.altavox.domain.model.JournalEntry
import space.altavox.domain.model.PaymentRecord
import space.altavox.domain.model.Product
import space.altavox.domain.model.ProductionBom
import space.altavox.domain.model.RefundRecord
import space.altavox.domain.model.Sale
import space.altavox.domain.model.SimulationInput
import space.altavox.domain.model.SimulationType
import space.altavox.domain.model.Supplier
import space.altavox.domain.model.VoiceActionType
import space.altavox.domain.model.WarrantyRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class EnginesUnitTest {

    private fun sampleBusiness() = Business(
        id = "biz_test_01",
        name = "Kilimanjaro Hub",
        businessType = "Retail",
        industryProfiles = listOf(IndustryProfile.RETAIL.name, IndustryProfile.ELECTRONICS.name, IndustryProfile.MANUFACTURING.name),
        currency = "TZS",
        profitAlertMaxDiscountPct = 15L,
        profitAlertMinMarginPct = 10L,
        profitAlertCashVarianceMinor = 2000L
    )

    private fun sampleProducts() = listOf(
        Product(
            id = "p_soda",
            businessId = "biz_test_01",
            branchId = "br_1",
            name = "Coca Cola Soda",
            sku = "SODA-01",
            category = "Beverages",
            unit = "Bottle",
            purchasePriceMinor = 600L,
            sellingPriceMinor = 1000L,
            stockQty = 5L,
            minStockLevel = 10L
        ),
        Product(
            id = "p_water",
            businessId = "biz_test_01",
            branchId = "br_1",
            name = "Maji Safi Water 1L",
            sku = "WTR-01",
            category = "Beverages",
            unit = "Bottle",
            purchasePriceMinor = 400L,
            sellingPriceMinor = 800L,
            stockQty = 50L,
            minStockLevel = 10L
        ),
        Product(
            id = "p_sugar",
            businessId = "biz_test_01",
            branchId = "br_1",
            name = "Sukari Kilombero",
            sku = "SUG-01",
            category = "Groceries",
            unit = "Kg",
            purchasePriceMinor = 2200L,
            sellingPriceMinor = 3000L,
            stockQty = 40L,
            minStockLevel = 8L
        )
    )

    @Test
    fun engine01_biSnapshot_computesProfitMarginsAndWorkingCapitalAccurately() {
        val products = sampleProducts()
        val sales = listOf(
            Sale(
                id = "s_1",
                businessId = "biz_test_01",
                branchId = "br_1",
                receiptNumber = "RCP-001",
                customerId = "c_1",
                status = "COMPLETED",
                subtotalMinor = 10000L,
                discountMinor = 0L,
                taxMinor = 0L,
                totalMinor = 10000L,
                costOfGoodsMinor = 6000L,
                items = listOf(
                    mapOf("productId" to "p_soda", "qty" to 10L, "netTotalMinor" to 10000L, "unitCostMinor" to 600L)
                )
            )
        )
        val expenses = listOf(Expense(id = "e_1", amountMinor = 1500L))
        val customers = listOf(Customer(id = "c_1", name = "Amina", outstandingBalanceMinor = 3000L))
        val suppliers = listOf(Supplier(id = "sup_1", name = "Bakhresa", outstandingBalanceMinor = 2000L))
        val branches = listOf(Branch(id = "br_1", name = "HQ Branch"))

        val snap = BusinessIntelligenceEngine.computeSnapshot(
            products = products,
            sales = sales,
            expenses = expenses,
            customers = customers,
            suppliers = suppliers,
            branches = branches,
            currency = "TZS"
        )

        assertEquals(10000L, snap.totalRevenueMinor)
        assertEquals(6000L, snap.totalCogsMinor)
        assertEquals(4000L, snap.grossProfitMinor)
        assertEquals(2500L, snap.netProfitMinor)
        assertEquals(40.0, snap.grossMarginPct, 0.01)
        assertEquals(111000L, snap.inventoryValuationCostMinor)
        assertEquals(112000L, snap.workingCapitalEstimateMinor)
    }

    @Test
    fun engine02_digitalTwin_projectsBestBaseWorstWithoutMutatingBaseline() {
        val baseline = BusinessIntelligenceEngine.computeSnapshot(
            products = sampleProducts(),
            sales = listOf(
                Sale(id = "s_1", branchId = "br_1", status = "COMPLETED", totalMinor = 100000L, costOfGoodsMinor = 60000L)
            ),
            expenses = listOf(Expense(id = "e_1", amountMinor = 10000L)),
            customers = emptyList(),
            suppliers = emptyList(),
            branches = listOf(Branch(id = "br_1", name = "HQ")),
            currency = "TZS"
        )
        val input = SimulationInput(
            name = "Price +10%",
            type = SimulationType.PRICE_CHANGE,
            horizonDays = 90,
            priceChangePct = 10.0,
            demandVolumeChangePct = -2.0
        )

        val sim = DigitalTwinEngine.runSimulation(input, baseline)
        assertTrue(sim.bestCase.projectedNetProfitMinor > sim.baseCase.projectedNetProfitMinor)
        assertTrue(sim.baseCase.projectedNetProfitMinor > sim.worstCase.projectedNetProfitMinor)
        assertTrue(sim.disclaimer.contains("NON-AUTHORITATIVE", ignoreCase = true))
        // Baseline must stay intact
        assertEquals(100000L, baseline.totalRevenueMinor)
    }

    @Test
    fun engine02_digitalTwin_exposesEstimateOnlyResultsAndPreservesAllBaselineInputs() {
        val products = sampleProducts()
        val sales = listOf(
            Sale(id = "sandbox-sale", branchId = "br_1", status = "COMPLETED", totalMinor = 120000L, costOfGoodsMinor = 72000L)
        )
        val expenses = listOf(Expense(id = "sandbox-expense", amountMinor = 15000L))
        val baseline = BusinessIntelligenceEngine.computeSnapshot(
            products = products,
            sales = sales,
            expenses = expenses,
            customers = emptyList(),
            suppliers = emptyList(),
            branches = listOf(Branch(id = "br_1", name = "HQ")),
            currency = "TZS"
        )
        val before = baseline.copy()
        val simulation = DigitalTwinEngine.runSimulation(
            SimulationInput(
                name = "Sandbox isolation test",
                type = SimulationType.PRICE_CHANGE,
                horizonDays = 30,
                priceChangePct = 5.0,
                demandVolumeChangePct = 10.0,
                costInflationPct = 3.0,
                extraMonthlyOpexMinor = 5000L,
                initialCapexMinor = 20000L,
                promoDiscountPct = 0.0
            ),
            baseline
        )

        assertEquals(before, baseline)
        assertTrue(simulation.disclaimer.contains("ESTIMATE ONLY", ignoreCase = true))
        assertTrue(simulation.bestCase.projectedRevenueMinor >= 0L)
        assertTrue(simulation.baseCase.projectedGrossProfitMinor <= simulation.baseCase.projectedRevenueMinor)
        assertTrue(simulation.baseCase.requiredWorkingCapitalMinor >= 0L)
        assertTrue(simulation.worstCase.stockoutRiskLevel.isNotBlank())
    }

    @Test
    fun engine02_digitalTwin_doesNotInventRevenueOrCogsWhenBaselineIsEmpty() {
        val emptySalesSnapshot = BiSnapshot(
            totalRevenueMinor = 0L,
            totalCogsMinor = 0L,
            completedSalesCount = 0,
            inventoryValuationRetailMinor = 2_000_000L
        )
        val result = DigitalTwinEngine.runSimulation(
            SimulationInput(
                name = "No-data safety",
                type = SimulationType.PRICE_CHANGE,
                horizonDays = 30
            ),
            emptySalesSnapshot
        )

        assertEquals(0L, result.baselineRevenueMinor)
        assertEquals(0L, result.bestCase.projectedRevenueMinor)
        assertEquals(0L, result.baseCase.projectedRevenueMinor)
        assertEquals(0L, result.worstCase.projectedRevenueMinor)
        assertTrue(result.dataQualityNotes.any { it.contains("No recorded completed-sale revenue") })
        assertTrue(result.dataQualityNotes.any { it.contains("reporting-period") })
    }

    @Test
    fun engine03_profitProtection_flagsExcessDiscountNegativeMarginAndCashVariance() {
        val biz = sampleBusiness()
        val sales = listOf(
            Sale(
                id = "s_bad",
                businessId = biz.id,
                branchId = "br_1",
                receiptNumber = "RCP-BAD",
                status = "COMPLETED",
                subtotalMinor = 10000L,
                discountMinor = 3000L, // 30% > 15%
                totalMinor = 7000L,
                costOfGoodsMinor = 8500L // negative margin
            )
        )
        val sessions = listOf(
            CashSession(id = "cs_1", businessId = biz.id, terminalName = "POS-1", status = "CLOSED", varianceMinor = -4000L)
        )
        val payments = listOf(
            PaymentRecord(id = "pay_1", receiptNumber = "RCP-BAD", method = PaymentMethod.MPESA.name, amountMinor = 7000L, status = "RECONCILIATION_REQUIRED")
        )

        val alerts = ProfitProtectionEngine.evaluateRisks(
            business = biz,
            sales = sales,
            refunds = emptyList(),
            payments = payments,
            cashSessions = sessions,
            products = sampleProducts(),
            stockMovements = emptyList(),
            purchases = emptyList()
        )

        assertTrue(alerts.any { it.category == "EXCESSIVE_DISCOUNT" })
        assertTrue(alerts.any { it.category == "NEGATIVE_MARGIN" })
        assertTrue(alerts.any { it.category == "CASH_VARIANCE" })
        assertTrue(alerts.any { it.category == "UNRECONCILED_PAYMENT" })
    }

    @Test
    fun engine04_businessDna_supportsMultiIndustryAndBomCosting() {
        val biz = sampleBusiness()
        val profiles = BusinessDnaEngine.activeProfiles(biz)
        assertTrue(profiles.contains(IndustryProfile.RETAIL))
        assertTrue(profiles.contains(IndustryProfile.ELECTRONICS))
        assertTrue(profiles.contains(IndustryProfile.MANUFACTURING))
        assertTrue(BusinessDnaEngine.supportsSerialAndWarranty(profiles))
        assertTrue(BusinessDnaEngine.supportsManufacturingBoms(profiles))

        val bom = ProductionBom(
            id = "bom_1",
            finishedProductId = "p_bundle",
            outputQtyPerBatch = 1L,
            components = listOf(
                mapOf("productId" to "p_soda", "qtyRequired" to 2L, "unitCostMinor" to 600L),
                mapOf("productId" to "p_water", "qtyRequired" to 1L, "unitCostMinor" to 400L)
            )
        )
        val cost = BusinessDnaEngine.computeBomBatchCostMinor(bom, sampleProducts().associateBy { it.id }, batchCount = 3L)
        assertEquals((2L * 600L + 1L * 400L) * 3L, cost)

        val stationeryBiz = Business(
            id = "biz_stat",
            name = "Kibo Stationery & Printing",
            businessType = IndustryProfile.STATIONERY_AND_SERVICES.displayName
        )
        val stationeryProfiles = BusinessDnaEngine.activeProfiles(stationeryBiz)
        assertTrue(stationeryProfiles.contains(IndustryProfile.STATIONERY_AND_SERVICES))
        assertEquals(
            IndustryProfile.STATIONERY,
            BusinessDnaEngine.findMatchingProfile("Stationery")
        )
    }

    @Test
    fun engine05_voiceCommerceParser_handlesSwahiliAndEnglishCommands() {
        val products = sampleProducts()
        val customers = listOf(Customer(id = "c_amina", name = "Amina Hassan", phone = "+255712000111"))

        val swResult = VoiceCommerceParser.parse(
            "Ongeza soda tano, maji matatu na sukari kilo mbili",
            products,
            customers
        )
        assertEquals("sw", swResult.detectedLanguage)
        assertEquals(VoiceActionType.ADD_TO_CART, swResult.actionType)
        assertEquals(3, swResult.parsedLines.size)
        assertEquals(5L, swResult.parsedLines[0].quantity)
        assertEquals("p_soda", swResult.parsedLines[0].matchedProductId)
        assertEquals(3L, swResult.parsedLines[1].quantity)
        assertEquals("p_water", swResult.parsedLines[1].matchedProductId)
        assertEquals(2L, swResult.parsedLines[2].quantity)
        assertEquals("p_sugar", swResult.parsedLines[2].matchedProductId)
        assertTrue(swResult.requiresUserConfirmation)

        val navRes = VoiceCommerceParser.parse("Fungua ripoti", products, customers)
        assertEquals(VoiceActionType.NAVIGATE_SCREEN, navRes.actionType)
        assertEquals("REPORTS", navRes.targetScreenRoute)

        val custRes = VoiceCommerceParser.parse("Mteja Amina", products, customers)
        assertEquals(VoiceActionType.SELECT_CUSTOMER, custRes.actionType)
        assertEquals("c_amina", custRes.matchedCustomerId)
    }

    @Test
    fun engine06_commerceIdentity_qrMatrixAndNonPiiPayload() {
        val sale = Sale(
            id = "sale_qr_1",
            businessId = "biz_test_01",
            receiptNumber = "RCP-2026-0042",
            customerName = "Amina Sensitive Phone +255711999888",
            totalMinor = 15000L,
            taxMinor = 2288L,
            status = "COMPLETED",
            items = listOf(mapOf("productId" to "p_soda", "qty" to 15L))
        )
        val payload = CommerceIdentityEngine.buildReceiptVerificationPayload(sale, "TZS")
        assertTrue(payload.startsWith("UPOS|REC|"))
        assertFalse(payload.contains("+255711999888"))
        assertFalse(payload.contains("Sensitive"))

        val verified = CommerceIdentityEngine.verifyPayload(
            rawPayload = payload,
            sales = listOf(sale),
            products = sampleProducts(),
            warranties = emptyList<WarrantyRecord>(),
            currency = "TZS"
        )
        assertTrue(verified.valid)
        assertEquals("RECEIPT", verified.entityType)

        val matrix = CommerceIdentityEngine.encodeQrMatrix(payload)
        assertTrue(matrix.size >= 25)
        assertEquals(matrix.size, matrix[0].size)
        // Top-left 7x7 finder outer ring corner module must be dark
        assertTrue(matrix[0][0])
        assertTrue(matrix[0][6])
        assertTrue(matrix[6][0])
        assertTrue(matrix[6][6])

        val svg = CommerceIdentityEngine.encodeQrSvg(payload)
        assertTrue(svg.startsWith("<svg"))
        assertTrue(svg.contains("fill=\"#000000\""))
        assertTrue(svg.contains("</svg>"))

        val brandedSvg = CommerceIdentityEngine.encodeQrSvg(payload, logoBase64 = "aGVsbG8=")
        assertTrue(brandedSvg.contains("data:image/jpeg;base64,aGVsbG8="))
        assertTrue(brandedSvg.contains("<rect x="))
        assertFalse(CommerceIdentityEngine.encodeQrSvg(payload, logoBase64 = "\"><script>").contains("<script>"))
    }

    @Test
    fun engine06_scannedCodeParser_loadsReceiptProductJsonQueryAndBarcodeData() {
        val sale = Sale(
            id = "sale_qr_99",
            businessId = "biz_test_01",
            receiptNumber = "RCP-2026-0099",
            totalMinor = 45000L,
            taxMinor = 6864L,
            status = "COMPLETED",
            items = listOf(mapOf("productId" to "p_soda", "qty" to 10L))
        )
        val recPayload = CommerceIdentityEngine.buildReceiptVerificationPayload(sale, "TZS")
        val parsedRec = ScannedCodeParser.parse(recPayload)
        assertEquals(ScannedCodeKind.RECEIPT_QR, parsedRec.kind)
        assertEquals("RCP-2026-0099", parsedRec.receiptNumber)
        assertEquals(45000L, parsedRec.sellingPriceMinor)
        assertEquals("TZS", parsedRec.currency)

        val prodPayload = CommerceIdentityEngine.buildProductProvenancePayload(sampleProducts().first(), "TZS")
        val parsedProd = ScannedCodeParser.parse(prodPayload)
        assertEquals(ScannedCodeKind.PRODUCT_QR, parsedProd.kind)
        assertEquals("SODA-01", parsedProd.sku)
        assertEquals(1000L, parsedProd.sellingPriceMinor)

        val jsonQr = """{"name":"Maziwa Fresh 500ml","sku":"MLK-500","barcode":"6201010101010","price":"1800","cost":"1300","stock":"24","batch":"B-10","expiry":"2026-12-31","category":"Dairy"}"""
        val parsedJson = ScannedCodeParser.parse(jsonQr)
        assertEquals(ScannedCodeKind.STRUCTURED_PRODUCT, parsedJson.kind)
        assertEquals("Maziwa Fresh 500ml", parsedJson.name)
        assertEquals("MLK-500", parsedJson.sku)
        assertEquals("6201010101010", parsedJson.barcode)
        assertEquals(1800L, parsedJson.sellingPriceMinor)
        assertEquals(1300L, parsedJson.purchasePriceMinor)
        assertEquals(24L, parsedJson.stockQty)
        assertEquals("B-10", parsedJson.batchNumber)

        val kvQr = "name=Unga Sembe;sku=SEM-02;barcode=6202020202020;price=2500"
        val parsedKv = ScannedCodeParser.parse(kvQr)
        assertEquals(ScannedCodeKind.STRUCTURED_PRODUCT, parsedKv.kind)
        assertEquals("Unga Sembe", parsedKv.name)
        assertEquals("6202020202020", parsedKv.barcode)

        val externalVerification = CommerceIdentityEngine.verifyPayload(
            rawPayload = jsonQr,
            sales = listOf(sale),
            products = sampleProducts(),
            warranties = emptyList<WarrantyRecord>(),
            currency = "TZS"
        )
        assertTrue(externalVerification.valid)
        assertEquals("SCANNED_QR_DATA", externalVerification.entityType)

        val barcode = ScannedCodeParser.parse("6201234567890")
        assertEquals(ScannedCodeKind.RETAIL_BARCODE, barcode.kind)
        assertEquals("6201234567890", barcode.primaryLookupCode)
    }

    @Test
    fun engine07_replenishment_computesReorderAndBranchTransfers() {
        val products = listOf(
            Product(id = "p_b1", businessId = "biz_1", branchId = "br_1", name = "Cement", sku = "CEM-50", purchasePriceMinor = 15000L, sellingPriceMinor = 18500L, stockQty = 2L, minStockLevel = 10L),
            Product(id = "p_b2", businessId = "biz_1", branchId = "br_2", name = "Cement", sku = "CEM-50", purchasePriceMinor = 15000L, sellingPriceMinor = 18500L, stockQty = 50L, minStockLevel = 10L)
        )
        val sales = listOf(
            Sale(id = "s_1", status = "COMPLETED", items = listOf(mapOf("productId" to "p_b1", "qty" to 30L)))
        )
        val branches = listOf(Branch(id = "br_1", name = "Dar HQ"), Branch(id = "br_2", name = "Arusha"))
        val suppliers = listOf(Supplier(id = "sup_1", name = "Twiga Cement"))

        val (recs, transfers) = ReplenishmentEngine.generateRecommendations(products, sales, emptyList(), suppliers, branches)
        assertEquals(1, recs.size)
        assertEquals("p_b1", recs.first().productId)
        assertTrue(recs.first().suggestedOrderQty > 0L)
        assertEquals(1, transfers.size)
        assertEquals("br_2", transfers.first().fromBranchId)
        assertEquals("br_1", transfers.first().toBranchId)
    }

    @Test
    fun engine07_replenishmentUsesOnlyTimestampedSalesInsideRolling30DayWindow() {
        val nowMillis = 1_700_000_000_000L
        val dayMillis = 86_400_000L
        val products = listOf(
            Product(id = "recent", name = "Recent", stockQty = 2L, minStockLevel = 10L),
            Product(id = "stale", name = "Stale", stockQty = 100L, minStockLevel = 10L),
            Product(id = "future", name = "Future", stockQty = 100L, minStockLevel = 10L),
            Product(id = "undated", name = "Undated", stockQty = 100L, minStockLevel = 10L)
        )
        val sales = listOf(
            Sale(
                id = "recent-sale",
                items = listOf(mapOf("productId" to "recent", "qty" to 30L)),
                createdAt = Timestamp(Date(nowMillis - 7L * dayMillis))
            ),
            Sale(
                id = "window-boundary-sale",
                items = listOf(mapOf("productId" to "recent", "qty" to 30L)),
                createdAt = Timestamp(Date(nowMillis - 30L * dayMillis))
            ),
            Sale(
                id = "stale-sale",
                items = listOf(mapOf("productId" to "stale", "qty" to 3_000L)),
                createdAt = Timestamp(Date(nowMillis - 31L * dayMillis))
            ),
            Sale(
                id = "future-sale",
                items = listOf(mapOf("productId" to "future", "qty" to 3_000L)),
                createdAt = Timestamp(Date(nowMillis + dayMillis))
            ),
            Sale(id = "undated-sale", items = listOf(mapOf("productId" to "undated", "qty" to 3_000L)))
        )

        val (recommendations, _) = ReplenishmentEngine.generateRecommendations(
            products = products,
            sales = sales,
            purchases = emptyList(),
            suppliers = emptyList(),
            branches = emptyList(),
            nowMillis = nowMillis
        )

        assertEquals(listOf("recent"), recommendations.map { it.productId })
        assertEquals(60L, recommendations.single().observedSoldUnits30d)
        assertEquals(2.0, recommendations.single().avgDailySales, 0.0001)
    }

    @Test
    fun engine07_replenishmentNetsReturnedUnitsAndLeavesCashOnlyRefundsAsDemand() {
        val nowMillis = 1_700_000_000_000L
        val createdAt = Timestamp(Date(nowMillis - 86_400_000L))
        val products = listOf(
            Product(id = "partial", name = "Partial return", stockQty = 2L, minStockLevel = 10L),
            Product(id = "full", name = "Full return", stockQty = 2L, minStockLevel = 10L),
            Product(id = "cash", name = "Cash-only refund", stockQty = 2L, minStockLevel = 10L),
            Product(id = "service", name = "Consultation", itemType = "SERVICE", stockQty = 0L, minStockLevel = 10L)
        )
        val sales = listOf(
            Sale(
                id = "partial-sale",
                status = "PARTIALLY_REFUNDED",
                items = listOf(mapOf("productId" to "partial", "qty" to 60L)),
                createdAt = createdAt
            ),
            Sale(
                id = "full-sale",
                status = "REFUNDED",
                items = listOf(mapOf("productId" to "full", "qty" to 40L)),
                createdAt = createdAt
            ),
            Sale(
                id = "cash-sale",
                status = "REFUNDED",
                items = listOf(mapOf("productId" to "cash", "qty" to 80L)),
                createdAt = createdAt
            )
        )
        val refunds = listOf(
            RefundRecord(
                id = "partial-return",
                saleId = "partial-sale",
                returnedItems = listOf(mapOf("productId" to "partial", "returnedQty" to 50L, "disposition" to "DAMAGED")),
                createdAt = Timestamp(Date(nowMillis))
            ),
            RefundRecord(
                id = "full-return",
                saleId = "full-sale",
                restoreInventory = true,
                createdAt = Timestamp(Date(nowMillis))
            ),
            RefundRecord(
                id = "cash-only-refund",
                saleId = "cash-sale",
                restoreInventory = false,
                createdAt = Timestamp(Date(nowMillis))
            )
        )

        val (recommendations, _) = ReplenishmentEngine.generateRecommendations(
            products = products,
            sales = sales,
            purchases = emptyList(),
            suppliers = emptyList(),
            branches = emptyList(),
            nowMillis = nowMillis,
            refunds = refunds
        )
        val observedDemandByProduct = recommendations.associate { it.productId to it.observedSoldUnits30d }

        assertEquals(3, recommendations.size)
        assertEquals(10L, observedDemandByProduct["partial"])
        assertEquals(0L, observedDemandByProduct["full"])
        assertEquals(80L, observedDemandByProduct["cash"])
        assertFalse(observedDemandByProduct.containsKey("service"))
    }

    @Test
    fun engine07_replenishmentSaturatesExtremeInventoryEstimatesInsteadOfWrappingNegative() {
        val nowMillis = 1_700_000_000_000L
        val product = Product(
            id = "extreme",
            name = "Extreme quantity",
            purchasePriceMinor = 100L,
            stockQty = 1L,
            minStockLevel = 1L
        )
        val sale = Sale(
            id = "extreme-sale",
            items = listOf(mapOf("productId" to product.id, "qty" to Long.MAX_VALUE)),
            createdAt = Timestamp(Date(nowMillis))
        )

        val (recommendations, _) = ReplenishmentEngine.generateRecommendations(
            products = listOf(product),
            sales = listOf(
                sale,
                Sale(
                    id = "extreme-sale-extra",
                    items = listOf(mapOf("productId" to product.id, "qty" to 10L)),
                    createdAt = Timestamp(Date(nowMillis))
                )
            ),
            purchases = emptyList(),
            suppliers = emptyList(),
            branches = emptyList(),
            targetCoverDays = 30,
            nowMillis = nowMillis
        )

        val recommendation = recommendations.single()
        assertEquals(Long.MAX_VALUE, recommendation.observedSoldUnits30d)
        assertTrue(recommendation.suggestedOrderQty > 0L)
        assertEquals(Long.MAX_VALUE, recommendation.estimatedTotalCostMinor)
    }

    @Test
    fun engine09_businessHealth_honestInsufficientDataVsScored() {
        val biz = sampleBusiness()
        val emptySnap = BusinessIntelligenceEngine.computeSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "TZS")
        val emptyEval = BusinessHealthEngine.evaluate(biz, emptySnap, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 0)
        assertNull(emptyEval.overallScore)
        assertEquals("Insufficient Data", emptyEval.gradeLabel)

        val richSnap = BusinessIntelligenceEngine.computeSnapshot(
            products = sampleProducts(),
            sales = listOf(Sale(id = "s_1", status = "COMPLETED", totalMinor = 50000L, costOfGoodsMinor = 30000L)),
            expenses = emptyList(),
            customers = listOf(Customer(id = "c_1", name = "Test")),
            suppliers = emptyList(),
            branches = listOf(Branch(id = "br_1", name = "HQ")),
            currency = "TZS"
        )
        val richEval = BusinessHealthEngine.evaluate(
            business = biz,
            snapshot = richSnap,
            products = sampleProducts(),
            sales = listOf(Sale(id = "s_1", status = "COMPLETED", totalMinor = 50000L, costOfGoodsMinor = 30000L)),
            payments = listOf(PaymentRecord(id = "pay_1", status = "CONFIRMED")),
            purchases = emptyList(),
            cashSessions = listOf(CashSession(id = "cs_1", status = "CLOSED", varianceMinor = 0L)),
            journals = listOf(JournalEntry(id = "j_1", totalDebitMinor = 50000L, totalCreditMinor = 50000L)),
            offlinePendingCount = 0
        )
        assertNotNull(richEval.overallScore)
        assertEquals(10, richEval.dimensions.size)
        assertTrue(richEval.disclaimer.contains("NOT a certified", ignoreCase = true))
    }

    @Test
    fun engine10_marketplace_masksApiKeyAndGeneratesSandboxPayload() {
        val masked = MarketplaceCatalogEngine.maskApiKey("sk_live_9876543210abcd")
        assertTrue(masked.startsWith("sk_"))
        assertTrue(masked.endsWith("abcd"))
        assertFalse(masked.contains("9876543210"))

        val spec = MarketplaceCatalogEngine.catalog.first()
        val payload = MarketplaceCatalogEngine.buildSandboxTestPayload(spec, "biz_1", null)
        assertTrue(payload.contains("\"authoritativeFinancialSettlement\": false"))
    }

    @Test
    fun engine09_businessHealth_excludesServicesFromLowStockAndCostPenalties() {
        val biz = sampleBusiness()
        val catalog = listOf(
            Product(
                id = "p_real",
                name = "A4 Ream",
                sku = "PAP-001",
                itemType = "PRODUCT",
                purchasePriceMinor = 10_000L,
                sellingPriceMinor = 15_000L,
                stockQty = 20L,
                minStockLevel = 5L,
                isActive = true
            ),
            Product(
                id = "svc_print",
                name = "Color Printing",
                sku = "SVC-001",
                itemType = "SERVICE",
                purchasePriceMinor = 0L,
                sellingPriceMinor = 1_000L,
                stockQty = 0L,
                minStockLevel = 0L,
                isActive = true
            ),
            Product(
                id = "svc_bind",
                name = "Spiral Binding",
                sku = "SVC-002",
                itemType = "SERVICE",
                purchasePriceMinor = 0L,
                sellingPriceMinor = 3_000L,
                stockQty = 0L,
                minStockLevel = 0L,
                isActive = true
            )
        )
        val snap = BusinessIntelligenceEngine.computeSnapshot(
            products = catalog,
            sales = listOf(Sale(id = "s_1", status = "COMPLETED", totalMinor = 50_000L, costOfGoodsMinor = 20_000L)),
            expenses = emptyList(),
            customers = emptyList(),
            suppliers = emptyList(),
            branches = listOf(Branch(id = "br_1", name = "HQ")),
            currency = "TZS"
        )
        val eval = BusinessHealthEngine.evaluate(
            business = biz,
            snapshot = snap,
            products = catalog,
            sales = listOf(Sale(id = "s_1", status = "COMPLETED", totalMinor = 50_000L, costOfGoodsMinor = 20_000L)),
            payments = listOf(PaymentRecord(id = "pay_1", status = "CONFIRMED")),
            purchases = emptyList(),
            cashSessions = listOf(CashSession(id = "cs_1", status = "CLOSED", varianceMinor = 0L)),
            journals = listOf(JournalEntry(id = "j_1", totalDebitMinor = 50_000L, totalCreditMinor = 50_000L)),
            offlinePendingCount = 0
        )

        val invDim = eval.dimensions.first { it.key == "INVENTORY_HEALTH" }
        assertEquals(98, invDim.score)
        assertTrue(invDim.evidenceSummary.contains("1 active stock SKUs (0 low/out)"))

        val dqDim = eval.dimensions.first { it.key == "DATA_QUALITY" }
        assertEquals(100, dqDim.score)
        assertEquals("3 / 3 complete SKUs", dqDim.evidenceSummary)

        val serviceOnlyEval = BusinessHealthEngine.evaluate(
            business = biz,
            snapshot = snap,
            products = catalog.filter { it.isService },
            sales = emptyList(),
            payments = emptyList(),
            purchases = emptyList(),
            cashSessions = emptyList(),
            journals = emptyList(),
            offlinePendingCount = 0
        )
        val serviceOnlyInv = serviceOnlyEval.dimensions.first { it.key == "INVENTORY_HEALTH" }
        assertNull(serviceOnlyInv.score)
    }
}

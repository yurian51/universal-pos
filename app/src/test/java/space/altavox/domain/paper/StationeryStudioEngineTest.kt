package space.altavox.domain.paper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.data.local.PaperLotEntity
import space.altavox.domain.model.BusinessServiceCatalog
import space.altavox.domain.model.IndustryProfile
import space.altavox.domain.model.Product

class StationeryStudioEngineTest {

    @Test
    fun bookletSignatureImpositionComputesFourPagesPerSheetPlusCovers() {
        val sheets = StationeryStudioEngine.calculateBookletSignatureSheets(
            contentPages = 10L,
            bookletCount = 5L,
            includeSeparateCoverSheet = true,
            wastedSheets = 2L
        )
        // ceil(10 / 4) = 3 sheets per booklet * 5 = 15 + 5 cover + 2 waste = 22
        assertEquals(22L, sheets)
    }

    @Test
    fun thesisSpineCalculatesGsmCalibratedThicknessAndRecommendsBinding() {
        val smallBooklet = StationeryStudioEngine.calculateThesisSpine(
            interiorPages = 24L,
            duplex = true,
            gsmWeight = 80
        )
        assertEquals(12L, smallBooklet.interiorSheets)
        assertEquals(BindingStyleRecommendation.SADDLE_STITCH, smallBooklet.recommendedBinding)
        assertEquals("1.3", smallBooklet.interiorThicknessMm)
        assertEquals("1.7", smallBooklet.totalSpineMm)

        val dissertation = StationeryStudioEngine.calculateThesisSpine(
            interiorPages = 500L,
            duplex = true,
            gsmWeight = 80
        )
        assertEquals(250L, dissertation.interiorSheets)
        assertEquals(BindingStyleRecommendation.HARDCOVER_GOLD_FOIL, dissertation.recommendedBinding)
        assertEquals("26.3", dissertation.interiorThicknessMm)
        assertEquals("30.3", dissertation.totalSpineMm)
    }

    @Test
    fun ncrSerialGeneratorProducesContiguousZeroGapRangesAcrossBooks() {
        val ranges = StationeryStudioEngine.generateNcrSerialRanges(
            bookCount = 5,
            setsPerBook = 50,
            startingNumber = 101L,
            prefix = "INV-",
            padDigits = 4
        )
        assertEquals(5, ranges.size)
        assertEquals("INV-0101", ranges.first().formattedStart)
        assertEquals("INV-0150", ranges.first().formattedEnd)
        assertEquals("INV-0151", ranges[1].formattedStart)
        assertEquals("INV-0301", ranges.last().formattedStart)
        assertEquals("INV-0350", ranges.last().formattedEnd)
        for (i in 0 until ranges.lastIndex) {
            assertEquals(ranges[i].endNumber + 1L, ranges[i + 1].startNumber)
        }
    }

    @Test
    fun smartQuoterComputesFifoLotCostVolumeDiscountAndMarginAccurately() {
        val lots = listOf(
            PaperLotEntity(
                id = "lot-1",
                businessId = "biz-1",
                branchId = "main",
                productId = "paper-a4",
                lotNumber = "LOT-001",
                supplierId = "",
                supplierName = "Supplier A",
                purchaseOrderRef = "",
                invoiceNumber = "",
                purchasedReams = 1L,
                purchasedSheets = 100L,
                remainingSheets = 40L,
                consumedSheets = 60L,
                wastedSheets = 0L,
                totalCostMinor = 3_000L, // 30 minor/sheet
                purchaseDateEpochMs = 1_000L,
                status = PaperLotStatus.IN_USE.name
            ),
            PaperLotEntity(
                id = "lot-2",
                businessId = "biz-1",
                branchId = "main",
                productId = "paper-a4",
                lotNumber = "LOT-002",
                supplierId = "",
                supplierName = "Supplier B",
                purchaseOrderRef = "",
                invoiceNumber = "",
                purchasedReams = 1L,
                purchasedSheets = 500L,
                remainingSheets = 500L,
                consumedSheets = 0L,
                wastedSheets = 0L,
                totalCostMinor = 10_000L, // 20 minor/sheet
                purchaseDateEpochMs = 2_000L,
                status = PaperLotStatus.AVAILABLE.name
            )
        )

        val quote = StationeryStudioEngine.quoteStationeryJob(
            input = StationeryQuoteInput(
                jobType = StationeryJobType.BW_PRINT,
                originalPages = 100L,
                copyCount = 2L,
                printSides = PrintSides.DOUBLE,
                finishingUnitCostMinor = 500L,
                chargePerImpressionOrUnitMinor = 100L,
                consumablesCostPerBillableUnitMinor = 4L,
                machineCostPerBillableUnitMinor = 2L,
                labourCostPerJobMinor = 1_500L,
                applyVolumeDiscount = true
            ),
            paperLots = lots
        )

        // 200 impressions * 100 = 20,000 gross; 10% tier discount (50-199? Wait: 200 is 18%!)
        // Tier 200-499 -> 1800 bps = 3,600 discount -> 16,400 net quote
        assertEquals(200L, quote.billableUnits)
        assertEquals(100L, quote.totalPhysicalSheets)
        assertEquals(20_000L, quote.grossChargeMinor)
        assertEquals(1800L, quote.discountTier.discountBps)
        assertEquals(3_600L, quote.discountMinor)
        assertEquals(16_400L, quote.netQuotedMinor)
        // FIFO paper cost: 40 sheets * 30 + 60 sheets * 20 = 1200 + 1200 = 2400
        assertEquals(2_400L, quote.estimatedPaperCostMinor)
        // Finishing cost: 2 copies * 500 = 1000
        assertEquals(1_000L, quote.totalFinishingCostMinor)
        // 200 billable impressions: consumables 800 + machine 400; labour is job-level 1500.
        assertEquals(800L, quote.estimatedConsumablesCostMinor)
        assertEquals(400L, quote.estimatedMachineCostMinor)
        assertEquals(1_500L, quote.estimatedLabourCostMinor)
        assertEquals(6_100L, quote.totalCostMinor)
        assertEquals(10_300L, quote.estimatedProfitMinor)
        assertEquals(62, quote.marginPct)
        assertFalse(quote.insufficientStockWarning)
    }

    @Test
    fun smartQuoterReportsNegativeContributionForLossMakingJobs() {
        val quote = StationeryStudioEngine.quoteStationeryJob(
            input = StationeryQuoteInput(
                jobType = StationeryJobType.LAMINATION_BATCH,
                originalPages = 1L,
                copyCount = 1L,
                printSides = PrintSides.SINGLE,
                chargePerImpressionOrUnitMinor = 100L,
                consumablesCostPerBillableUnitMinor = 500L,
                machineCostPerBillableUnitMinor = 100L,
                labourCostPerJobMinor = 50L,
                applyVolumeDiscount = false
            ),
            paperLots = emptyList()
        )

        assertEquals(650L, quote.totalCostMinor)
        assertEquals(-550L, quote.estimatedProfitMinor)
        assertEquals(-550, quote.marginPct)
    }

    @Test
    fun smartQuoterClampsNegativeDirectCostInputsInsteadOfCreatingArtificialProfitLoss() {
        val quote = StationeryStudioEngine.quoteStationeryJob(
            input = StationeryQuoteInput(
                jobType = StationeryJobType.LAMINATION_BATCH,
                originalPages = 1L,
                copyCount = 1L,
                printSides = PrintSides.SINGLE,
                finishingUnitCostMinor = -300L,
                chargePerImpressionOrUnitMinor = 100L,
                consumablesCostPerBillableUnitMinor = -500L,
                machineCostPerBillableUnitMinor = -200L,
                labourCostPerJobMinor = -100L,
                applyVolumeDiscount = false
            ),
            paperLots = emptyList()
        )

        assertEquals(0L, quote.totalCostMinor)
        assertEquals(100L, quote.estimatedProfitMinor)
        assertEquals(100, quote.marginPct)
    }

    @Test
    fun smartQuoterFlagsInsufficientPaperStockGracefully() {
        val lots = listOf(
            PaperLotEntity(
                id = "lot-small",
                businessId = "biz-1",
                branchId = "main",
                productId = "paper-a4",
                lotNumber = "LOT-LOW",
                supplierId = "",
                supplierName = "Supplier A",
                purchaseOrderRef = "",
                invoiceNumber = "",
                purchasedReams = 1L,
                purchasedSheets = 500L,
                remainingSheets = 25L,
                consumedSheets = 475L,
                wastedSheets = 0L,
                totalCostMinor = 10_000L,
                purchaseDateEpochMs = 1_000L,
                status = PaperLotStatus.IN_USE.name
            )
        )
        val quote = StationeryStudioEngine.quoteStationeryJob(
            input = StationeryQuoteInput(
                jobType = StationeryJobType.PHOTOCOPY,
                originalPages = 50L,
                copyCount = 2L,
                printSides = PrintSides.SINGLE,
                chargePerImpressionOrUnitMinor = 50L
            ),
            paperLots = lots
        )
        assertEquals(100L, quote.totalPhysicalSheets)
        assertEquals(25L, quote.availablePaperSheets)
        assertTrue(quote.insufficientStockWarning)
    }

    @Test
    fun kitTemplateMatchesActiveInStockInventoryAndComputesBundleDiscount() {
        val products = listOf(
            Product(
                id = "p-book",
                name = "Counter Book 2Q",
                sku = "STN-CB2",
                category = "Books",
                sellingPriceMinor = 3_000L,
                stockQty = 20L,
                isActive = true
            ),
            Product(
                id = "p-pen",
                name = "Bic Ballpoint Pen Blue",
                sku = "STN-PEN",
                category = "Writing",
                sellingPriceMinor = 500L,
                stockQty = 100L,
                isActive = true
            ),
            Product(
                id = "p-pencil",
                name = "HB Pencil",
                sku = "STN-PNC",
                category = "Writing",
                sellingPriceMinor = 300L,
                stockQty = 0L, // Out of stock -> matched but not cart-ready
                isActive = true
            )
        )
        val primaryKit = StationeryStudioEngine.PREBUILT_KIT_TEMPLATES.first { it.id == "kit_primary_school" }
        val eval = StationeryStudioEngine.evaluateKitTemplate(primaryKit, products)

        assertEquals(3, eval.matchedCount)
        assertEquals(2, eval.readyCartItemsCount)
        // 6*3000 + 4*500 + 2*300 = 18000 + 2000 + 600 = 20600
        assertEquals(20_600L, eval.grossTotalMinor)
        // 5% discount = 1030 -> net = 19570
        assertEquals(1_030L, eval.discountMinor)
        assertEquals(19_570L, eval.bundleNetMinor)

        // A line must not be marked cart-ready when available stock is below the requested quantity.
        val oversizedKit = StationeryStudioEngine.evaluateKitTemplate(
            primaryKit,
            products,
            qtyOverrides = mapOf(0 to 25L)
        )
        assertFalse(oversizedKit.lines[0].isAvailableForCart)
        assertEquals(20L, oversizedKit.lines[0].availableQty)
        assertEquals(25L, oversizedKit.lines[0].qty)
    }

    @Test
    fun uniqueStationeryServicesAndCatalogHaveCompleteBilingualMetadata() {
        val services = StationeryStudioEngine.UNIQUE_STATIONERY_SERVICES
        assertTrue(services.size >= 15)
        assertEquals(services.size, services.map { it.id }.distinct().size)
        assertEquals(services.size, services.map { it.skuCode }.distinct().size)
        services.forEach { svc ->
            assertTrue(svc.nameEn.isNotBlank())
            assertTrue(svc.nameSw.isNotBlank())
            assertTrue(svc.descriptionEn.isNotBlank())
            assertTrue(svc.descriptionSw.isNotBlank())
            assertTrue(svc.unit.isNotBlank())
            assertTrue(svc.category.isNotBlank())
        }

        val catalogPresets = BusinessServiceCatalog.forProfiles(
            setOf(IndustryProfile.STATIONERY, IndustryProfile.STATIONERY_AND_SERVICES)
        )
        assertTrue(catalogPresets.any { it.name == "Thesis Hardcover & Gold Embossing" })
        assertTrue(catalogPresets.any { it.name == "TRA / BRELA / NIDA / HESLB Portal Filing" })
        assertTrue(catalogPresets.any { it.name == "NCR Serial Numbered Book Printing" })
        assertTrue(catalogPresets.any { it.name == "School Term Supply Kit Assembly" })
    }

    @Test
    fun machineMeterReconcilerDetectsUnrecordedCopiesAndBalancedShifts() {
        val unrecorded = StationeryStudioEngine.reconcileMachineMeter(
            machineName = "Ricoh MP 3055",
            startCounter = 1_000L,
            endCounter = 1_250L,
            testOrJamSheets = 10L,
            cashierRecordedImpressions = 225L,
            chargePerImpressionMinor = 100L
        )
        assertEquals(250L, unrecorded.grossMeteredImpressions)
        assertEquals(240L, unrecorded.netExpectedImpressions)
        assertEquals(15L, unrecorded.varianceImpressions)
        assertEquals(1_500L, unrecorded.estimatedLeakageMinor)
        assertEquals(MeterReconciliationStatus.UNRECORDED_COPIES_WARNING, unrecorded.status)

        val balanced = StationeryStudioEngine.reconcileMachineMeter(
            machineName = "Canon iR",
            startCounter = 500L,
            endCounter = 605L,
            testOrJamSheets = 5L,
            cashierRecordedImpressions = 100L,
            chargePerImpressionMinor = 100L
        )
        assertEquals(0L, balanced.varianceImpressions)
        assertEquals(0L, balanced.estimatedLeakageMinor)
        assertEquals(MeterReconciliationStatus.BALANCED, balanced.status)
    }

    @Test(expected = IllegalArgumentException::class)
    fun machineMeterReconcilerRejectsCounterRollback() {
        StationeryStudioEngine.reconcileMachineMeter(
            machineName = "Copier",
            startCounter = 1_000L,
            endCounter = 950L,
            cashierRecordedImpressions = 0L
        )
    }

    @Test
    fun formatCustomerQuoteSlipProducesCleanBilingualQuoteSummary() {
        val quote = StationeryStudioEngine.quoteStationeryJob(
            input = StationeryQuoteInput(
                jobType = StationeryJobType.PHOTOCOPY,
                originalPages = 50L,
                copyCount = 2L,
                printSides = PrintSides.DOUBLE,
                chargePerImpressionOrUnitMinor = 100L,
                applyVolumeDiscount = true
            ),
            paperLots = emptyList()
        )
        val enSlip = StationeryStudioEngine.formatCustomerQuoteSlip(
            businessName = "Altavox Copy Center",
            customerName = "Amina",
            quote = quote,
            currency = "TZS",
            isSwahili = false,
            extraSpecLine = "A4 · 80gsm"
        )
        assertTrue(enSlip.contains("PRO-FORMA QUOTE — Altavox Copy Center"))
        assertTrue(enSlip.contains("Customer: Amina"))
        assertTrue(enSlip.contains("A4 · 80gsm"))
        assertTrue(enSlip.contains("TZS 9,000"))

        val swSlip = StationeryStudioEngine.formatCustomerQuoteSlip(
            businessName = "Altavox Copy Center",
            customerName = "Amina",
            quote = quote,
            currency = "TZS",
            isSwahili = true
        )
        assertTrue(swSlip.contains("MAKADIRIO YA HUDUMA — Altavox Copy Center"))
        assertTrue(swSlip.contains("JUMLA YA MALIPO: TZS 9,000"))
    }
}

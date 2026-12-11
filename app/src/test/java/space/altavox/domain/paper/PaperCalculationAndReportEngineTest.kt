package space.altavox.domain.paper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.altavox.data.local.OfficeUsageEntity
import space.altavox.data.local.PaperAuditEntity
import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperMovementEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.PaperSettingsEntity
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix

class PaperCalculationAndReportEngineTest {

    @Test
    fun unitConversionConvertsReamsBoxesCartonsAndSheetsWithZeroFloatDrift() {
        assertEquals(500L, PaperCalculationEngine.toSheets(1L, PaperUnit.REAM, DEFAULT_SHEETS_PER_REAM))
        assertEquals(2500L, PaperCalculationEngine.toSheets(5L, PaperUnit.REAM, DEFAULT_SHEETS_PER_REAM))
        assertEquals(2500L, PaperCalculationEngine.toSheets(1L, PaperUnit.BOX, 500, 2500))
        assertEquals(5000L, PaperCalculationEngine.toSheets(1L, PaperUnit.CARTON, 500, 2500, 5000))
        assertEquals(1200L, PaperCalculationEngine.toSheets(4L, PaperUnit.REAM, sheetsPerReam = 300))
        assertEquals("1.50 reams (750 sheets)", PaperCalculationEngine.formatReamEquivalent(750L, 500))
    }

    @Test
    fun costAllocationIsExactAcrossNonDivisiblePricesWithZeroRoundingDrift() {
        assertEquals(24L, PaperCalculationEngine.informationalUnitCostMinor(12_000L, 500L))
        assertEquals(25L, PaperCalculationEngine.informationalUnitCostMinor(12_500L, 500L))

        // Prime non-divisible lot cost across arbitrary slice sizes must sum to exact totalCostMinor
        val totalCost = 12_333L
        val slice1 = PaperCalculationEngine.allocateCostForLotSlice(500L, totalCost, 0L, 137L)
        val slice2 = PaperCalculationEngine.allocateCostForLotSlice(500L, totalCost, 137L, 211L)
        val slice3 = PaperCalculationEngine.allocateCostForLotSlice(500L, totalCost, 348L, 152L)
        assertEquals(totalCost, slice1 + slice2 + slice3)
    }

    @Test
    fun photocopyAndPrintSheetCalculationHandlesSingleDoublePagesPerSheetAndWaste() {
        // Double-sided: 120 pages x 1 copy -> 60 physical sheets
        val duplexEven = PaperCalculationEngine.calculatePhysicalSheets(120L, 1L, PrintSides.DOUBLE, 1, 0L, null)
        assertEquals(60L, duplexEven.theoreticalTotalSheets)
        assertEquals(60L, duplexEven.actualSheetsConsumed)

        // Odd collated duplex: 3 pages x 10 copies -> ceil(3/2)=2 sheets/copy -> 20 sheets + 2 spoiled = 22
        val duplexOdd = PaperCalculationEngine.calculatePhysicalSheets(3L, 10L, PrintSides.DOUBLE, 1, 2L, null)
        assertEquals(20L, duplexOdd.theoreticalBaseSheets)
        assertEquals(22L, duplexOdd.theoreticalTotalSheets)
        assertEquals(22L, duplexOdd.actualSheetsConsumed)
        assertFalse(duplexOdd.operatorConfirmedActual)

        // 2 pages per side + duplex + operator override
        val nUp = PaperCalculationEngine.calculatePhysicalSheets(8L, 3L, PrintSides.DOUBLE, 2, 1L, 9L)
        assertEquals(6L, nUp.theoreticalBaseSheets)
        assertEquals(7L, nUp.theoreticalTotalSheets)
        assertEquals(9L, nUp.actualSheetsConsumed)
        assertEquals(2L, nUp.discrepancySheets)
        assertTrue(nUp.operatorConfirmedActual)
    }

    @Test
    fun scenariosA_B_C_andMultiLotAllocationWorkAtomically() {
        val lotA = PaperLotSnapshot(
            id = "lotA", productId = "p1", lotNumber = "LOT-001",
            purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
            totalCostMinor = 1_200_000L, purchaseDateEpochMs = 1000L, expiryOrReviewEpochMs = null,
            status = PaperLotStatus.AVAILABLE
        )

        // Scenario A: 500 - 100 = 400
        val resA = PaperCalculationEngine.planLotAllocation(listOf(lotA), 100L, PaperAllocationStrategy.FIFO).getOrThrow()
        assertEquals(400L, resA.slices.single().remainingAfter)
        assertFalse(resA.slices.single().exhaustedNow)
        assertEquals(240_000L, resA.totalAllocatedCostMinor)

        // Scenario B: 500 - 500 = 0 & exhausted
        val resB = PaperCalculationEngine.planLotAllocation(listOf(lotA), 500L, PaperAllocationStrategy.FIFO).getOrThrow()
        assertEquals(0L, resB.slices.single().remainingAfter)
        assertTrue(resB.slices.single().exhaustedNow)
        assertEquals(1_200_000L, resB.totalAllocatedCostMinor)

        // Scenario C: Requesting 520 when only 500 available is rejected
        val resC = PaperCalculationEngine.planLotAllocation(listOf(lotA), 520L, PaperAllocationStrategy.FIFO)
        assertTrue(resC.isFailure)
        assertTrue(resC.exceptionOrNull() is InsufficientPaperStockException)

        // Multi-lot split: Lot 1 (40 left @ 2400/sheet) + Lot 2 (500 left @ 2500/sheet) consuming 100 -> 40 + 60
        val smallLot1 = lotA.copy(id = "lot1", lotNumber = "LOT-001", purchasedSheets = 500L, remainingSheets = 40L, totalCostMinor = 1_200_000L, purchaseDateEpochMs = 1000L)
        val lot2 = PaperLotSnapshot(
            id = "lot2", productId = "p1", lotNumber = "LOT-002",
            purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
            totalCostMinor = 1_250_000L, purchaseDateEpochMs = 2000L, expiryOrReviewEpochMs = null,
            status = PaperLotStatus.AVAILABLE
        )
        val split = PaperCalculationEngine.planLotAllocation(listOf(smallLot1, lot2), 100L, PaperAllocationStrategy.FIFO).getOrThrow()
        assertEquals(2, split.slices.size)
        assertEquals(40L, split.slices[0].sheetsTaken)
        assertEquals(0L, split.slices[0].remainingAfter)
        assertTrue(split.slices[0].exhaustedNow)
        assertEquals(60L, split.slices[1].sheetsTaken)
        assertEquals(440L, split.slices[1].remainingAfter)
        assertEquals(40L * 2400L + 60L * 2500L, split.totalAllocatedCostMinor)
    }

    @Test
    fun accountingJournalsBalanceAndOfficeUsageHasZeroRevenue() {
        val procurement = PaperCalculationEngine.buildProcurementJournal("l1", "LOT-001", 1_200_000L, creditMode = false)!!
        assertEquals(procurement.totalDebitMinor, procurement.totalCreditMinor)
        assertEquals(1_200_000L, procurement.totalDebitMinor)

        val jobCogs = PaperCalculationEngine.buildCustomerJobPaperCostJournal("c1", "CPY-001", 240_000L)!!
        assertEquals(jobCogs.totalDebitMinor, jobCogs.totalCreditMinor)

        val officeExp = PaperCalculationEngine.buildOfficeUsageOrWastageJournal("c2", "OFF-001", isOfficeUsage = true, costMinor = 120_000L)!!
        assertEquals(officeExp.totalDebitMinor, officeExp.totalCreditMinor)
        assertTrue(officeExp.lines.none { it["accountCode"] == "4000" })

        val rev = PaperCalculationEngine.buildReversalJournal("r1", "CPY-001", PaperConsumptionType.CUSTOMER_PHOTOCOPY, 240_000L)!!
        assertEquals(rev.totalDebitMinor, rev.totalCreditMinor)
    }

    @Test
    fun rbacEnforcesPaperPermissionsCorrectlyPerRole() {
        val ownerPerms = RolePermissionMatrix.defaultPermissionsFor(PosRole.BUSINESS_OWNER)
        val cashierPerms = RolePermissionMatrix.defaultPermissionsFor(PosRole.CASHIER)
        val auditorPerms = RolePermissionMatrix.defaultPermissionsFor(PosRole.AUDITOR)

        assertTrue(PosPermission.PAPER_SETTINGS_MANAGE in ownerPerms)
        assertTrue(PosPermission.PAPER_ADJUSTMENT_APPROVE in ownerPerms)

        assertTrue(PosPermission.PAPER_INVENTORY_VIEW in cashierPerms)
        assertTrue(PosPermission.PAPER_CONSUMPTION_RECORD in cashierPerms)
        assertTrue(PosPermission.PAPER_OFFICE_USAGE_CREATE in cashierPerms)
        assertFalse(PosPermission.PAPER_ADJUSTMENT_APPROVE in cashierPerms)
        assertFalse(PosPermission.PAPER_SETTINGS_MANAGE in cashierPerms)

        assertTrue(PosPermission.PAPER_AUDIT_VIEW in auditorPerms)
        assertTrue(PosPermission.PAPER_REPORTS_VIEW in auditorPerms)
        assertFalse(PosPermission.PAPER_PURCHASE_CREATE in auditorPerms)
        assertFalse(PosPermission.PAPER_CONSUMPTION_RECORD in auditorPerms)
    }

    @Test
    fun reportEngineGeneratesAll14ReportsDashboardMetricsAlertsAndForecasts() {
        val now = 1_750_000_000_000L
        val dayMs = 24L * 60L * 60L * 1000L
        val prod = PaperProductEntity(
            id = "p1", businessId = "b1", branchId = "br1",
            name = "A4 80gsm Copy Paper", paperSize = "A4", gsmWeight = 80, paperType = "Bond",
            brand = "JK", color = "White", sku = "A4-80", barcode = "123",
            sheetsPerReam = 500, reorderThresholdSheets = 600, criticalThresholdSheets = 200
        )
        val lot1 = PaperLotEntity(
            id = "l1", businessId = "b1", branchId = "br1", productId = "p1", lotNumber = "LOT-001",
            supplierId = "s1", supplierName = "PaperCo", purchaseOrderRef = "PO-1", invoiceNumber = "INV-1",
            purchasedReams = 1, purchasedSheets = 500, remainingSheets = 0, consumedSheets = 480, wastedSheets = 20,
            totalCostMinor = 1_200_000L, purchaseDateEpochMs = now - 5 * dayMs, status = PaperLotStatus.EXHAUSTED.name,
            exhaustedEpochMs = now - 2 * dayMs
        )
        val lot2 = PaperLotEntity(
            id = "l2", businessId = "b1", branchId = "br1", productId = "p1", lotNumber = "LOT-002",
            supplierId = "s1", supplierName = "PaperCo", purchaseOrderRef = "PO-2", invoiceNumber = "INV-2",
            purchasedReams = 1, purchasedSheets = 500, remainingSheets = 350, consumedSheets = 150, wastedSheets = 0,
            totalCostMinor = 1_250_000L, purchaseDateEpochMs = now - 2 * dayMs, status = PaperLotStatus.IN_USE.name
        )
        val cons = listOf(
            PaperConsumptionEntity(
                id = "c1", businessId = "b1", branchId = "br1", productId = "p1",
                consumptionType = PaperConsumptionType.CUSTOMER_PHOTOCOPY.name, jobNumber = "CPY-1",
                originalPages = 100, copyCount = 5, printSides = PrintSides.SINGLE.name, pagesPerSheet = 1,
                theoreticalSheets = 500, wastedSheets = 20, actualSheetsConsumed = 520, operatorConfirmedActual = false,
                revenueMinor = 5_000_000L, paperCostMinor = 1_250_000L, grossMarginMinor = 3_750_000L,
                allocationStrategy = "FIFO", costingPolicy = "FIFO_LOT_ACTUAL", idempotencyKey = "k1",
                operatorUid = "u1", operatorName = "Amina", createdEpochMs = now - 3 * dayMs
            ),
            PaperConsumptionEntity(
                id = "c2", businessId = "b1", branchId = "br1", productId = "p1",
                consumptionType = PaperConsumptionType.OFFICE_USAGE.name, jobNumber = "OFF-1",
                originalPages = 130, copyCount = 1, printSides = PrintSides.SINGLE.name, pagesPerSheet = 1,
                theoreticalSheets = 130, wastedSheets = 0, actualSheetsConsumed = 130, operatorConfirmedActual = true,
                revenueMinor = 0L, paperCostMinor = 325_000L, grossMarginMinor = -325_000L,
                allocationStrategy = "FIFO", costingPolicy = "FIFO_LOT_ACTUAL", idempotencyKey = "k2",
                operatorUid = "u2", operatorName = "Benson", department = "School Admin", createdEpochMs = now - dayMs
            )
        )
        val office = listOf(
            OfficeUsageEntity(
                id = "o1", businessId = "b1", branchId = "br1", productId = "p1", consumptionId = "c2",
                category = OfficeUsageCategory.SCHOOL_ADMINISTRATION.name, department = "School Admin",
                employeeUid = "u2", employeeName = "Benson", sheetsUsed = 130, costMinor = 325_000L,
                reason = "Exam papers", notes = "", approvalStatus = "APPROVED", usageEpochMs = now - dayMs
            )
        )
        val movements = listOf(
            PaperMovementEntity(
                id = "m1", businessId = "b1", branchId = "br1", productId = "p1", lotId = "l1",
                movementType = PaperMovementType.PURCHASE.name, sheetDelta = 500, balanceBeforeSheets = 0, balanceAfterSheets = 500,
                unitCostMinor = 2400L, totalCostMinor = 1_200_000L, referenceType = "PURCHASE", referenceId = "l1",
                idempotencyKey = "mk1", performerUid = "u1", performerName = "Amina", createdEpochMs = now - 5 * dayMs
            )
        )
        val settings = PaperSettingsEntity(businessId = "b1", lowStockAlertThresholdReams = 1)

        val metrics = PaperReportEngine.computeDashboardMetrics(listOf(prod), listOf(lot1, lot2), cons, settings)
        assertEquals(2L, metrics.totalReamsPurchased)
        assertEquals(1000L, metrics.totalSheetsPurchased)
        assertEquals(350L, metrics.totalRemainingSheets)
        assertEquals(650L, metrics.totalSheetsConsumed)
        assertEquals(1, metrics.exhaustedReamsCount)
        assertEquals(1, metrics.activeReamsCount)
        assertEquals(520L, metrics.customerPhotocopySheets)
        assertEquals(130L, metrics.officeSheetsConsumed)
        assertEquals(0L, cons.filter { it.consumptionType == PaperConsumptionType.OFFICE_USAGE.name }.sumOf { it.revenueMinor })

        val alerts = PaperReportEngine.evaluateAlerts(listOf(prod), listOf(lot1, lot2), cons, emptyList<PaperAuditEntity>(), settings)
        assertTrue(alerts.any { it.type == PaperAlertType.LOW_STOCK })

        val forecast = PaperAnalyticsEngine.buildForecastForProduct(prod, listOf(lot1, lot2), cons, nowEpochMs = now)
        assertFalse(forecast.insufficientData)
        assertNotNull(forecast.estimatedDaysUntilExhaustion)

        // All 14 report types build without errors
        for (type in PaperReportType.entries) {
            val table = PaperReportEngine.buildReport(
                reportType = type,
                products = listOf(prod),
                lots = listOf(lot1, lot2),
                movements = movements,
                consumptions = cons,
                officeUsages = office,
                filter = PaperCostReportFilter(),
                currency = "TZS",
                canViewCosts = true
            )
            assertEquals(type, table.reportType)
            assertTrue("Report $type must have headers", table.headers.isNotEmpty())
        }

        // Empty forecast reports insufficientData safely
        val emptyForecast = PaperAnalyticsEngine.buildForecastForProduct(prod, emptyList(), emptyList(), nowEpochMs = now)
        assertTrue(emptyForecast.insufficientData)
        assertNull(emptyForecast.estimatedDaysUntilExhaustion)
    }

    @Test
    fun lotPurposeFilteringGuardAndAlertsWorkAcrossLifecycle() {
        val saleLot = PaperLotSnapshot(
            id = "lotSale", productId = "p1", lotNumber = "LOT-SALE",
            purchasedSheets = 500L, remainingSheets = 500L, consumedSheets = 0L, wastedSheets = 0L,
            totalCostMinor = 1_000_000L, purchaseDateEpochMs = 1000L, expiryOrReviewEpochMs = null,
            status = PaperLotStatus.AVAILABLE, stockPurpose = PaperStockPurpose.SALE_STOCK
        )
        val opsLot = PaperLotSnapshot(
            id = "lotOps", productId = "p1", lotNumber = "LOT-OPS",
            purchasedSheets = 500L, remainingSheets = 200L, consumedSheets = 300L, wastedSheets = 0L,
            totalCostMinor = 1_000_000L, purchaseDateEpochMs = 2000L, expiryOrReviewEpochMs = null,
            status = PaperLotStatus.IN_USE, stockPurpose = PaperStockPurpose.BUSINESS_OPERATION
        )

        // Filtering to BUSINESS_OPERATION + MIXED skips SALE_STOCK
        val filteredPlan = PaperCalculationEngine.planLotAllocation(
            lots = listOf(saleLot, opsLot),
            sheetsNeeded = 150L,
            allowedPurposes = setOf(PaperStockPurpose.BUSINESS_OPERATION, PaperStockPurpose.MIXED)
        ).getOrThrow()
        assertEquals("lotOps", filteredPlan.slices.single().lotId)

        // Unfiltered FIFO starting from oldest saleLot triggers SALE_STOCK guard warning
        val unfilteredPlan = PaperCalculationEngine.planLotAllocation(listOf(saleLot, opsLot), 600L).getOrThrow()
        val guard = PaperCalculationEngine.evaluateStockPurposeGuard(
            slices = unfilteredPlan.slices,
            lotsById = listOf(saleLot, opsLot).associateBy { it.id }
        )
        assertTrue(guard.warnsSaleStockUsed)
        assertEquals(500L, guard.saleStockSheets)
        assertEquals(100L, guard.operationalSheets)

        // Alert and report check on LEGACY_UNCLASSIFIED active lot vs classified lot
        val prod = PaperProductEntity(
            id = "p1", businessId = "b1", branchId = "br1",
            name = "A4 80gsm", paperSize = "A4", gsmWeight = 80, paperType = "Bond",
            brand = "JK", color = "White", sku = "A4-80", barcode = "123",
            sheetsPerReam = 500
        )
        val unclassifiedLot = PaperLotEntity(
            id = "lUn", businessId = "b1", branchId = "br1", productId = "p1", lotNumber = "LOT-OLD",
            supplierId = "s1", supplierName = "OldCo", purchaseOrderRef = "", invoiceNumber = "",
            purchasedReams = 1, purchasedSheets = 500, remainingSheets = 300, consumedSheets = 200, wastedSheets = 0,
            totalCostMinor = 1_000_000L, purchaseDateEpochMs = 1000L, status = PaperLotStatus.IN_USE.name,
            stockPurpose = PaperStockPurpose.LEGACY_UNCLASSIFIED.name
        )
        val alerts = PaperReportEngine.evaluateAlerts(
            products = listOf(prod),
            lots = listOf(unclassifiedLot),
            consumptions = emptyList(),
            auditLogs = emptyList(),
            settings = PaperSettingsEntity(businessId = "b1")
        )
        assertTrue(alerts.any { it.type == PaperAlertType.UNCLASSIFIED_LOTS })

        val lotReport = PaperReportEngine.buildReport(
            reportType = PaperReportType.LOT_LEVEL_STOCK,
            products = listOf(prod),
            lots = listOf(unclassifiedLot),
            movements = emptyList(),
            consumptions = emptyList(),
            officeUsages = emptyList(),
            filter = PaperCostReportFilter(),
            currency = "TZS",
            canViewCosts = true
        )
        assertTrue("Stock Purpose" in lotReport.headers)
        assertEquals(PaperStockPurpose.LEGACY_UNCLASSIFIED.label, lotReport.rows.single()[2])
    }
}

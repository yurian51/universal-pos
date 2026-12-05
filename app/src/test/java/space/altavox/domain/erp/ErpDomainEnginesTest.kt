package space.altavox.domain.erp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class ErpDomainEnginesTest {

    @Test
    fun `payroll statutory deductions use exact basis point rounding`() {
        val payslip = TanzaniaPayrollEngine.computeEmployeePayslip(
            EmployeeRecord(
                id = "e1",
                fullName = "Exact Payroll",
                basicSalaryMinor = 100_001L,
                allowancesMinor = 0L,
                isActive = true
            ),
            "TZS"
        )
        assertEquals(10_000L, payslip.nssfEmployeeMinor)
        assertEquals(10_000L, payslip.nssfEmployerMinor)
        assertEquals(3_500L, payslip.sdlMinor)
        assertEquals(500L, payslip.wcfMinor)
    }

    @Test
    fun `TRA PAYE brackets compute exact statutory deductions and balanced GL journal`() {
        // Band 1: <= 270,000 TZS taxable -> 0 PAYE
        assertEquals(0L, TanzaniaPayrollEngine.computeMonthlyPayeMinor(270_000L, "TZS"))

        // Band 2: 400,000 -> (400,000 - 270,000) * 8% = 10,400
        assertEquals(10_400L, TanzaniaPayrollEngine.computeMonthlyPayeMinor(400_000L, "TZS"))

        // Band 3: 600,000 -> 20,000 + (600,000 - 520,000) * 20% = 36,000
        assertEquals(36_000L, TanzaniaPayrollEngine.computeMonthlyPayeMinor(600_000L, "TZS"))

        // Band 4: 900,000 -> 68,000 + (900,000 - 760,000) * 25% = 103,000
        assertEquals(103_000L, TanzaniaPayrollEngine.computeMonthlyPayeMinor(900_000L, "TZS"))

        // Band 5: 2,000,000 -> 128,000 + (2,000,000 - 1,000,000) * 30% = 428,000
        assertEquals(428_000L, TanzaniaPayrollEngine.computeMonthlyPayeMinor(2_000_000L, "TZS"))

        val employees = listOf(
            EmployeeRecord(
                id = "e1",
                fullName = "Asha Juma",
                basicSalaryMinor = 800_000L,
                allowancesMinor = 200_000L, // Gross 1,000,000
                isActive = true
            ),
            EmployeeRecord(
                id = "e2",
                fullName = "Inactive Staff",
                basicSalaryMinor = 500_000L,
                isActive = false
            )
        )
        val summary = TanzaniaPayrollEngine.computePayrollRun("2026-12", employees, "TZS")
        assertEquals(1, summary.employeeCount)
        assertEquals(1_000_000L, summary.totalGrossMinor)
        assertEquals(100_000L, summary.totalNssfEmployeeMinor)
        assertEquals(100_000L, summary.totalNssfEmployerMinor)
        assertEquals(35_000L, summary.totalSdlMinor)
        assertEquals(5_000L, summary.totalWcfMinor)
        // Taxable = 900,000 -> PAYE = 103,000 -> Net = 1,000,000 - 100,000 - 103,000 = 797,000
        assertEquals(103_000L, summary.totalPayeMinor)
        assertEquals(797_000L, summary.totalNetPayMinor)

        val journal = TanzaniaPayrollEngine.buildPayrollJournal("pay_12345678", summary)
        assertEquals("ADJUSTMENT", journal.sourceType)
        assertEquals(journal.totalDebitMinor, journal.totalCreditMinor)
        assertTrue(journal.totalDebitMinor > 1_000_000L)
    }

    @Test
    fun `fixed asset engine computes straight line and reducing balance capped at salvage with balanced GL`() {
        val straightAsset = FixedAssetRecord(
            id = "ast1",
            name = "Thermal Printer Fleet",
            purchaseCostMinor = 1_400_000L,
            salvageValueMinor = 200_000L,
            usefulLifeMonths = 12L,
            method = "STRAIGHT_LINE"
        )
        val slComp = FixedAssetEngine.computeMonthlyDepreciation(straightAsset)
        assertEquals(100_000L, slComp.depreciationMinor)
        assertEquals(1_300_000L, slComp.newNetBookValueMinor)

        val nearSalvage = straightAsset.copy(accumulatedDepreciationMinor = 1_150_000L)
        val cappedComp = FixedAssetEngine.computeMonthlyDepreciation(nearSalvage)
        assertEquals(50_000L, cappedComp.depreciationMinor)
        assertEquals(200_000L, cappedComp.newNetBookValueMinor)

        val rbAsset = FixedAssetRecord(
            id = "ast2",
            name = "Delivery Bike",
            purchaseCostMinor = 2_400_000L,
            salvageValueMinor = 0L,
            method = "REDUCING_BALANCE",
            annualRateBps = 2000L // 20% annual -> 40,000 first month
        )
        val rbComp = FixedAssetEngine.computeMonthlyDepreciation(rbAsset)
        assertEquals(40_000L, rbComp.depreciationMinor)

        val roundingAsset = straightAsset.copy(
            purchaseCostMinor = 1_000L,
            salvageValueMinor = 1L,
            usefulLifeMonths = 6L
        )
        val roundingComp = FixedAssetEngine.computeMonthlyDepreciation(roundingAsset)
        assertEquals(167L, roundingComp.depreciationMinor)

        val depJournal = FixedAssetEngine.buildDepreciationJournal("dep_001", "2026-12", 2, 140_000L)
        assertEquals("ADJUSTMENT", depJournal.sourceType)
        assertEquals(140_000L, depJournal.totalDebitMinor)
        assertEquals(140_000L, depJournal.totalCreditMinor)
    }

    @Test
    fun `erp summary rejects 64-bit overflow instead of wrapping`() {
        assertThrows(IllegalArgumentException::class.java) {
            ErpOperationsEngine.summarizeFleet(
                vehicles = emptyList(),
                logs = listOf(
                    FleetTripLog(id = "l1", costMinor = Long.MAX_VALUE),
                    FleetTripLog(id = "l2", costMinor = 1L)
                )
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ErpOperationsEngine.summarizeProjects(
                listOf(
                    ProjectRecord(id = "p1", budgetMinor = Long.MAX_VALUE),
                    ProjectRecord(id = "p2", budgetMinor = 1L)
                )
            )
        }
    }

    @Test
    fun `erp operations engine summarizes fleet, projects and quality inspections accurately`() {
        val fleet = ErpOperationsEngine.summarizeFleet(
            vehicles = listOf(
                FleetVehicleRecord(id = "v1", currentOdometerKm = 12_500L, nextServiceOdometerKm = 12_000L, status = "AVAILABLE"),
                FleetVehicleRecord(id = "v2", currentOdometerKm = 3_000L, nextServiceOdometerKm = 10_000L, status = "MAINTENANCE")
            ),
            logs = listOf(
                FleetTripLog(id = "l1", distanceKm = 180L, fuelLiters = 22.5, costMinor = 75_000L)
            )
        )
        assertEquals(2, fleet.totalVehicles)
        assertEquals(1, fleet.activeVehicles)
        assertEquals(1, fleet.serviceDueVehicles)
        assertEquals(180L, fleet.totalDistanceKm)

        val proj = ErpOperationsEngine.summarizeProjects(
            listOf(
                ProjectRecord(id = "p1", budgetMinor = 500_000L, spentCostMinor = 650_000L, status = "ACTIVE"),
                ProjectRecord(id = "p2", budgetMinor = 1_000_000L, spentCostMinor = 400_000L, status = "COMPLETED")
            )
        )
        assertEquals(1, proj.activeProjects)
        assertEquals(1, proj.overBudgetProjects)
        assertEquals(1_050_000L, proj.totalSpentMinor)

        val qc = ErpOperationsEngine.summarizeQuality(
            listOf(
                QualityInspectionRecord(id = "q1", inspectedQty = 100L, defectQty = 2L, status = "PASSED"),
                QualityInspectionRecord(id = "q2", inspectedQty = 100L, defectQty = 8L, status = "FAILED")
            )
        )
        assertEquals(50.0, qc.passRatePct, 0.01)
        assertEquals(5.0, qc.defectRatePct, 0.01)
    }
}

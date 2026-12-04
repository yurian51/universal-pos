package space.altavox.domain.erp

data class FleetCostSummary(
    val totalVehicles: Int,
    val activeVehicles: Int,
    val serviceDueVehicles: Int,
    val totalDistanceKm: Long,
    val totalFuelLiters: Double,
    val totalOperatingCostMinor: Long
)

data class ProjectCostSummary(
    val totalProjects: Int,
    val activeProjects: Int,
    val overBudgetProjects: Int,
    val totalBudgetMinor: Long,
    val totalSpentMinor: Long,
    val totalBilledMinor: Long
)

data class QualitySummary(
    val totalInspections: Int,
    val passedCount: Int,
    val holdCount: Int,
    val failedCount: Int,
    val passRatePct: Double,
    val defectRatePct: Double
)

object ErpOperationsEngine {

    fun summarizeFleet(
        vehicles: List<FleetVehicleRecord>,
        logs: List<FleetTripLog>
    ): FleetCostSummary = FleetCostSummary(
        totalVehicles = vehicles.size,
        activeVehicles = vehicles.count { it.status == "AVAILABLE" || it.status == "IN_TRANSIT" },
        serviceDueVehicles = vehicles.count {
            it.nextServiceOdometerKm > 0L && it.currentOdometerKm >= it.nextServiceOdometerKm
        },
        totalDistanceKm = logs.sumOf { it.distanceKm.coerceAtLeast(0L) },
        totalFuelLiters = logs.sumOf { it.fuelLiters.coerceAtLeast(0.0) },
        totalOperatingCostMinor = logs.sumOf { it.costMinor.coerceAtLeast(0L) }
    )

    fun summarizeProjects(projects: List<ProjectRecord>): ProjectCostSummary = ProjectCostSummary(
        totalProjects = projects.size,
        activeProjects = projects.count { it.status == "ACTIVE" || it.status == "PLANNING" },
        overBudgetProjects = projects.count { it.budgetMinor > 0L && it.spentCostMinor > it.budgetMinor },
        totalBudgetMinor = projects.sumOf { it.budgetMinor.coerceAtLeast(0L) },
        totalSpentMinor = projects.sumOf { it.spentCostMinor.coerceAtLeast(0L) },
        totalBilledMinor = projects.sumOf { it.billedMinor.coerceAtLeast(0L) }
    )

    fun summarizeQuality(inspections: List<QualityInspectionRecord>): QualitySummary {
        val total = inspections.size
        val passed = inspections.count { it.status == "PASSED" }
        val hold = inspections.count { it.status == "HOLD" }
        val failed = inspections.count { it.status == "FAILED" }
        val totalUnits = inspections.sumOf { it.inspectedQty.coerceAtLeast(0L) }
        val totalDefects = inspections.sumOf { it.defectQty.coerceAtLeast(0L) }
        return QualitySummary(
            totalInspections = total,
            passedCount = passed,
            holdCount = hold,
            failedCount = failed,
            passRatePct = if (total > 0) (passed * 100.0) / total else 100.0,
            defectRatePct = if (totalUnits > 0L) (totalDefects * 100.0) / totalUnits else 0.0
        )
    }
}

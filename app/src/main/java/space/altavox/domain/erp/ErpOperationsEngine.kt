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

    private fun safeSum(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            total = try {
                Math.addExact(total, value)
            } catch (_: ArithmeticException) {
                throw IllegalArgumentException("ERP total exceeds the supported 64-bit range.")
            }
        }
        return total
    }

    private fun safeSum(values: Iterable<Double>): Double =
        values.fold(0.0) { total, value ->
            val next = total + value
            if (!next.isFinite()) throw IllegalArgumentException("ERP decimal total is outside the supported range.")
            next
        }

    fun summarizeFleet(
        vehicles: List<FleetVehicleRecord>,
        logs: List<FleetTripLog>
    ): FleetCostSummary = FleetCostSummary(
        totalVehicles = vehicles.size,
        activeVehicles = vehicles.count { it.status == "AVAILABLE" || it.status == "IN_TRANSIT" },
        serviceDueVehicles = vehicles.count {
            it.nextServiceOdometerKm > 0L && it.currentOdometerKm >= it.nextServiceOdometerKm
        },
        totalDistanceKm = safeSum(logs.map { it.distanceKm.coerceAtLeast(0L) }),
        totalFuelLiters = safeSum(logs.map { it.fuelLiters.coerceAtLeast(0.0) }),
        totalOperatingCostMinor = safeSum(logs.map { it.costMinor.coerceAtLeast(0L) })
    )

    fun summarizeProjects(projects: List<ProjectRecord>): ProjectCostSummary = ProjectCostSummary(
        totalProjects = projects.size,
        activeProjects = projects.count { it.status == "ACTIVE" || it.status == "PLANNING" },
        overBudgetProjects = projects.count { it.budgetMinor > 0L && it.spentCostMinor > it.budgetMinor },
        totalBudgetMinor = safeSum(projects.map { it.budgetMinor.coerceAtLeast(0L) }),
        totalSpentMinor = safeSum(projects.map { it.spentCostMinor.coerceAtLeast(0L) }),
        totalBilledMinor = safeSum(projects.map { it.billedMinor.coerceAtLeast(0L) })
    )

    fun summarizeQuality(inspections: List<QualityInspectionRecord>): QualitySummary {
        val total = inspections.size
        val passed = inspections.count { it.status == "PASSED" }
        val hold = inspections.count { it.status == "HOLD" }
        val failed = inspections.count { it.status == "FAILED" }
        val totalUnits = safeSum(inspections.map { it.inspectedQty.coerceAtLeast(0L) })
        val totalDefects = safeSum(inspections.map { it.defectQty.coerceAtLeast(0L) })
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

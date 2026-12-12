package space.altavox.domain.engines

import space.altavox.domain.model.BiSnapshot
import space.altavox.domain.model.ScenarioCaseProjection
import space.altavox.domain.model.SimulationComparisonResult
import space.altavox.domain.model.SimulationInput
import space.altavox.domain.model.SimulationType
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Engine 02: Business Digital Twin.
 * Runs non-authoritative financial & inventory scenario simulations over a clean baseline snapshot.
 * Strictly NEVER mutates live accounting ledgers or inventory quantities.
 */
object DigitalTwinEngine {

    fun runSimulation(
        input: SimulationInput,
        baseline: BiSnapshot
    ): SimulationComparisonResult {
        // Normalize baseline to requested horizonDays (assume observed baseline represents ~30 days if small,
        // or exact total scaled proportionally across horizon months).
        val months = max(1.0, input.horizonDays / 30.0)
        // Use recorded snapshot values only. Inventory-based turnover and percentage COGS
        // fallbacks fabricate financial activity and can make a projection look authoritative.
        val baseMonthlyRevenue = baseline.totalRevenueMinor.coerceAtLeast(0L).toDouble()
        val baseMonthlyCogs = baseline.totalCogsMinor.coerceAtLeast(0L).toDouble()
        val dataQualityNotes = buildList {
            if (baseline.completedSalesCount == 0 || baseline.totalRevenueMinor <= 0L) {
                add("No recorded completed-sale revenue in the baseline snapshot; revenue projections remain zero rather than being inferred from inventory.")
            }
            if (baseline.totalCogsMinor <= 0L && baseline.totalRevenueMinor > 0L) {
                add("Recorded cost of goods sold is missing or zero; gross and net profit projections are not decision-grade.")
            }
            add("The snapshot does not carry an explicit reporting-period field. Horizon scaling treats its totals as a 30-day reference; validate the source period before relying on extrapolation.")
        }
        val baseMonthlyOpex = baseline.totalExpensesMinor.toDouble()

        val baselineHorizonRevenue = (baseMonthlyRevenue * months).roundToLong()
        val baselineHorizonCogs = (baseMonthlyCogs * months).roundToLong()
        val baselineHorizonOpex = (baseMonthlyOpex * months).roundToLong()
        val baselineHorizonNet = (baselineHorizonRevenue - baselineHorizonCogs) - baselineHorizonOpex

        fun projectCase(caseLabel: String, demandMultiplier: Double, costStressMultiplier: Double): ScenarioCaseProjection {
            val branchVolumeBoost = if (input.type == SimulationType.NEW_BRANCH) 1.35 else 1.0
            val priceFactor = 1.0 + (input.priceChangePct / 100.0)
            val discountFactor = (1.0 - (input.promoDiscountPct / 100.0)).coerceIn(0.2, 1.0)
            val demandFactor = (1.0 + (input.demandVolumeChangePct / 100.0)).coerceAtLeast(0.1) *
                demandMultiplier * branchVolumeBoost

            val rev = (baseMonthlyRevenue * months * priceFactor * discountFactor * demandFactor).roundToLong().coerceAtLeast(0L)
            val cogsInflationFactor = (1.0 + (input.costInflationPct / 100.0)).coerceAtLeast(0.2) * costStressMultiplier
            val cogs = (baseMonthlyCogs * months * demandFactor * cogsInflationFactor).roundToLong().coerceAtLeast(0L)
            val gp = rev - cogs
            val opex = ((baseMonthlyOpex + input.extraMonthlyOpexMinor.toDouble()) * months).roundToLong().coerceAtLeast(0L)
            val net = gp - opex

            val workingCapitalNeeded = ((cogs - (baseline.inventoryValuationCostMinor.coerceAtLeast(0L))).coerceAtLeast(0L)) +
                input.initialCapexMinor.coerceAtLeast(0L)

            val monthlyNetGain = (net - baselineHorizonNet) / months
            val paybackMonths = if (input.initialCapexMinor > 0L && monthlyNetGain > 0.0) {
                input.initialCapexMinor / monthlyNetGain
            } else null

            val stockCoverRatio = if (cogs > 0L && baseline.inventoryValuationCostMinor > 0L) {
                baseline.inventoryValuationCostMinor.toDouble() / (cogs / months)
            } else 1.0

            val stockRisk = when {
                baseline.inventoryValuationCostMinor == 0L -> "INSUFFICIENT_INVENTORY_DATA"
                stockCoverRatio < 0.6 -> "HIGH"
                stockCoverRatio < 1.1 -> "MEDIUM"
                else -> "LOW"
            }

            return ScenarioCaseProjection(
                caseLabel = caseLabel,
                projectedRevenueMinor = rev,
                projectedCogsMinor = cogs,
                projectedGrossProfitMinor = gp,
                projectedOpexMinor = opex,
                projectedNetProfitMinor = net,
                deltaVsBaselineNetMinor = net - baselineHorizonNet,
                requiredWorkingCapitalMinor = workingCapitalNeeded,
                estimatedPaybackMonths = paybackMonths,
                stockoutRiskLevel = stockRisk
            )
        }

        return SimulationComparisonResult(
            baselineRevenueMinor = baselineHorizonRevenue,
            baselineNetProfitMinor = baselineHorizonNet,
            horizonDays = input.horizonDays,
            bestCase = projectCase("BEST", demandMultiplier = 1.15, costStressMultiplier = 0.96),
            baseCase = projectCase("BASE", demandMultiplier = 1.00, costStressMultiplier = 1.00),
            worstCase = projectCase("WORST", demandMultiplier = 0.80, costStressMultiplier = 1.06),
            dataQualityNotes = dataQualityNotes
        )
    }
}

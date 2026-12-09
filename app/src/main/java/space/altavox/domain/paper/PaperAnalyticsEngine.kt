package space.altavox.domain.paper

import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.data.local.PaperDao
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperProductEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deterministic, read-only AI-ready analytics provider backed directly by Room paper history.
 * Never fabricates stock numbers or forecasts when insufficient history exists.
 */
@Singleton
class PaperAnalyticsEngine @Inject constructor(
    private val paperDao: PaperDao
) : PaperAnalyticsProvider {

    override suspend fun getConsumptionSummary(
        businessId: String,
        filter: PaperCostReportFilter
    ): List<PaperConsumptionSummary> {
        val products = paperDao.getActiveProducts(businessId)
        val lots = paperDao.getAllLotsSnapshot(businessId)
        val consumptions = paperDao.getAllConsumptionsSnapshot(businessId)
            .filter { c ->
                c.status == "RECORDED" &&
                    (filter.startEpochMs == null || c.createdEpochMs >= filter.startEpochMs) &&
                    (filter.endEpochMs == null || c.createdEpochMs <= filter.endEpochMs) &&
                    (filter.branchId.isBlank() || c.branchId == filter.branchId) &&
                    (filter.productId.isBlank() || c.productId == filter.productId) &&
                    (filter.operatorUid.isBlank() || c.operatorUid == filter.operatorUid) &&
                    (filter.department.isBlank() || c.department.equals(filter.department, ignoreCase = true))
            }

        return products
            .filter { filter.productId.isBlank() || it.id == filter.productId }
            .map { p ->
                val pLots = lots.filter { it.productId == p.id }
                val pCons = consumptions.filter { it.productId == p.id }
                val photo = pCons.filter { it.consumptionType == PaperConsumptionType.CUSTOMER_PHOTOCOPY.name }
                val print = pCons.filter { it.consumptionType == PaperConsumptionType.CUSTOMER_PRINTING.name }
                val office = pCons.filter {
                    it.consumptionType == PaperConsumptionType.OFFICE_USAGE.name ||
                        it.consumptionType == PaperConsumptionType.ADMINISTRATIVE_USAGE.name
                }
                val waste = pCons.filter {
                    it.consumptionType == PaperConsumptionType.WASTAGE.name ||
                        it.consumptionType == PaperConsumptionType.DAMAGED_STOCK.name
                }
                PaperConsumptionSummary(
                    productId = p.id,
                    productName = p.name,
                    sheetsPerReam = p.sheetsPerReam,
                    totalPurchasedSheets = pLots.sumOf { it.purchasedSheets },
                    remainingSheets = pLots.sumOf { it.remainingSheets },
                    customerPhotocopySheets = photo.sumOf { it.actualSheetsConsumed },
                    customerPrintingSheets = print.sumOf { it.actualSheetsConsumed },
                    officeUsageSheets = office.sumOf { it.actualSheetsConsumed },
                    wastedSheets = waste.sumOf { it.actualSheetsConsumed } + photo.sumOf { it.wastedSheets } + print.sumOf { it.wastedSheets },
                    customerRevenueMinor = photo.sumOf { it.revenueMinor } + print.sumOf { it.revenueMinor },
                    customerPaperCostMinor = photo.sumOf { it.paperCostMinor } + print.sumOf { it.paperCostMinor },
                    officePaperCostMinor = office.sumOf { it.paperCostMinor },
                    wastageCostMinor = waste.sumOf { it.paperCostMinor }
                )
            }
    }

    override suspend fun getExhaustionForecast(
        businessId: String,
        productId: String
    ): PaperExhaustionForecast? {
        val product = paperDao.getProductById(productId, businessId) ?: return null
        val lots = paperDao.getLotsForProductFifo(businessId, productId)
        val consumptions = paperDao.getAllConsumptionsSnapshot(businessId)
            .filter { it.productId == productId && it.status == "RECORDED" }
        return buildForecastForProduct(product, lots, consumptions)
    }

    override suspend fun detectAnomalousConsumption(businessId: String): List<PaperConsumptionAnomaly> {
        val products = paperDao.getActiveProducts(businessId)
        val consumptions = paperDao.getAllConsumptionsSnapshot(businessId).filter { it.status == "RECORDED" }
        val settings = paperDao.getSettings(businessId)
        val multiplierPct = settings?.unexpectedConsumptionMultiplierPct ?: 200
        return detectAnomaliesSnapshot(products, consumptions, multiplierPct)
    }

    companion object {
        private const val DAY_MS = 24L * 60L * 60L * 1000L

        fun buildForecastForProduct(
            product: PaperProductEntity,
            lots: List<PaperLotEntity>,
            consumptions: List<PaperConsumptionEntity>,
            nowEpochMs: Long = System.currentTimeMillis()
        ): PaperExhaustionForecast {
            val remaining = lots.sumOf { it.remainingSheets }
            val windowStart = nowEpochMs - 30L * DAY_MS
            val recent = consumptions.filter { it.createdEpochMs >= windowStart && it.status == "RECORDED" }
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val activeDays = recent.map { fmt.format(Date(it.createdEpochMs)) }.distinct().size
            val totalRecentSheets = recent.sumOf { it.actualSheetsConsumed }
            if (activeDays < 2 || totalRecentSheets <= 0L) {
                return PaperExhaustionForecast(
                    productId = product.id,
                    productName = product.name,
                    remainingSheets = remaining,
                    avgDailyConsumptionSheets = 0L,
                    estimatedDaysUntilExhaustion = null,
                    recommendedReorderReams = if (remaining <= product.reorderThresholdSheets) 2L else 0L,
                    activeHistoryDays = activeDays,
                    insufficientData = true,
                    rationale = "Insufficient multi-day consumption history ($activeDays active day(s) in last 30d)."
                )
            }
            val avgDaily = (totalRecentSheets + activeDays - 1L) / activeDays
            val daysLeft = if (avgDaily > 0L) (remaining / avgDaily).toInt() else null
            val target14DaySheets = avgDaily * 14L
            val shortfall = (target14DaySheets - remaining).coerceAtLeast(0L)
            val sheetsPerReam = product.sheetsPerReam.coerceAtLeast(1)
            val reorderReams = if (shortfall > 0L) (shortfall + sheetsPerReam - 1L) / sheetsPerReam else 0L
            return PaperExhaustionForecast(
                productId = product.id,
                productName = product.name,
                remainingSheets = remaining,
                avgDailyConsumptionSheets = avgDaily,
                estimatedDaysUntilExhaustion = daysLeft,
                recommendedReorderReams = reorderReams,
                activeHistoryDays = activeDays,
                insufficientData = false,
                rationale = "Based on $totalRecentSheets sheets over $activeDays active day(s) in the last 30 days (~$avgDaily sheets/active day)."
            )
        }

        fun detectAnomaliesSnapshot(
            products: List<PaperProductEntity>,
            consumptions: List<PaperConsumptionEntity>,
            multiplierPct: Int = 200
        ): List<PaperConsumptionAnomaly> {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val anomalies = mutableListOf<PaperConsumptionAnomaly>()
            for (product in products) {
                val pCons = consumptions.filter { it.productId == product.id && it.status == "RECORDED" }
                if (pCons.size < 3) continue
                val dailyTotals = pCons.groupBy { fmt.format(Date(it.createdEpochMs)) }
                    .mapValues { (_, list) -> list.sumOf { it.actualSheetsConsumed } }
                if (dailyTotals.size < 3) continue
                val sortedDays = dailyTotals.keys.sorted()
                val latestDay = sortedDays.last()
                val latestSheets = dailyTotals[latestDay] ?: 0L
                val priorValues = sortedDays.dropLast(1).mapNotNull { dailyTotals[it] }
                if (priorValues.isEmpty()) continue
                val baseline = priorValues.sum() / priorValues.size
                if (baseline > 0L && latestSheets * 100L >= baseline * multiplierPct.coerceAtLeast(150)) {
                    anomalies.add(
                        PaperConsumptionAnomaly(
                            productId = product.id,
                            productName = product.name,
                            observedSheets = latestSheets,
                            baselineAvgSheets = baseline,
                            severity = if (latestSheets * 100L >= baseline * 300L) {
                                PaperAlertSeverity.CRITICAL
                            } else {
                                PaperAlertSeverity.WARNING
                            },
                            message = "$latestDay usage ($latestSheets sheets) is >=${multiplierPct}% of prior daily avg ($baseline sheets)."
                        )
                    )
                }
            }
            return anomalies
        }
    }
}

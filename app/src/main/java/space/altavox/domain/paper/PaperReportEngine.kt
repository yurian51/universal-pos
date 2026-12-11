package space.altavox.domain.paper

import space.altavox.data.local.OfficeUsageEntity
import space.altavox.data.local.PaperAllocationEntity
import space.altavox.data.local.PaperAuditEntity
import space.altavox.data.local.PaperConsumptionEntity
import space.altavox.data.local.PaperLotEntity
import space.altavox.data.local.PaperMovementEntity
import space.altavox.data.local.PaperProductEntity
import space.altavox.data.local.PaperSettingsEntity
import space.altavox.domain.finance.MoneyFormatter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object PaperReportEngine {

    fun computeDashboardMetrics(
        products: List<PaperProductEntity>,
        lots: List<PaperLotEntity>,
        consumptions: List<PaperConsumptionEntity>,
        settings: PaperSettingsEntity?
    ): PaperDashboardMetrics {
        val activeProducts = products.filter { it.isActive }
        val defaultSheetsPerReam = settings?.defaultSheetsPerReam ?: DEFAULT_SHEETS_PER_REAM
        val totalReamsPurchased = lots.sumOf { it.purchasedReams }
        val totalSheetsPurchased = lots.sumOf { it.purchasedSheets }
        val totalRemainingSheets = lots.sumOf { it.remainingSheets }
        val totalConsumedFromLots = (totalSheetsPurchased - totalRemainingSheets).coerceAtLeast(0L)
        val totalPurchaseValue = lots.sumOf { it.totalCostMinor }
        val remainingValue = lots.sumOf { lot ->
            PaperCalculationEngine.remainingLotValueMinor(
                PaperLotSnapshot(
                    id = lot.id,
                    productId = lot.productId,
                    lotNumber = lot.lotNumber,
                    purchasedSheets = lot.purchasedSheets,
                    remainingSheets = lot.remainingSheets,
                    consumedSheets = lot.consumedSheets,
                    wastedSheets = lot.wastedSheets,
                    totalCostMinor = lot.totalCostMinor,
                    purchaseDateEpochMs = lot.purchaseDateEpochMs,
                    expiryOrReviewEpochMs = lot.expiryOrReviewEpochMs,
                    status = PaperLotStatus.fromRaw(lot.status)
                )
            )
        }

        val recorded = consumptions.filter { it.status == "RECORDED" }
        val photo = recorded.filter { it.consumptionType == PaperConsumptionType.CUSTOMER_PHOTOCOPY.name }
        val print = recorded.filter { it.consumptionType == PaperConsumptionType.CUSTOMER_PRINTING.name }
        val office = recorded.filter {
            it.consumptionType == PaperConsumptionType.OFFICE_USAGE.name ||
                it.consumptionType == PaperConsumptionType.ADMINISTRATIVE_USAGE.name
        }
        val directWaste = recorded.filter {
            it.consumptionType == PaperConsumptionType.WASTAGE.name ||
                it.consumptionType == PaperConsumptionType.DAMAGED_STOCK.name
        }

        val wastedInJobs = photo.sumOf { it.wastedSheets } + print.sumOf { it.wastedSheets }
        val totalWastedSheets = directWaste.sumOf { it.actualSheetsConsumed } + wastedInJobs
        val wastageCost = directWaste.sumOf { it.paperCostMinor }

        val thresholdReams = (settings?.lowStockAlertThresholdReams ?: 2).coerceAtLeast(0)
        var lowStockCount = 0
        var outOfStockCount = 0
        for (p in activeProducts) {
            val pRemaining = lots.filter { it.productId == p.id }.sumOf { it.remainingSheets }
            val effectiveThreshold = maxOf(
                p.reorderThresholdSheets,
                thresholdReams.toLong() * p.sheetsPerReam.coerceAtLeast(1)
            )
            if (pRemaining <= 0L) {
                outOfStockCount++
            } else if (pRemaining <= effectiveThreshold) {
                lowStockCount++
            }
        }

        val avgSheetsPerReam = activeProducts.firstOrNull()?.sheetsPerReam ?: defaultSheetsPerReam

        return PaperDashboardMetrics(
            totalReamsPurchased = totalReamsPurchased,
            totalSheetsPurchased = totalSheetsPurchased,
            totalSheetsConsumed = totalConsumedFromLots,
            totalRemainingSheets = totalRemainingSheets,
            remainingReamsEquivalentFormatted = PaperCalculationEngine.formatReamEquivalent(totalRemainingSheets, avgSheetsPerReam),
            exhaustedReamsCount = lots.count { it.status == PaperLotStatus.EXHAUSTED.name || it.remainingSheets == 0L },
            activeReamsCount = lots.count { it.remainingSheets > 0L && it.status in setOf(PaperLotStatus.AVAILABLE.name, PaperLotStatus.IN_USE.name) },
            totalPaperPurchaseValueMinor = totalPurchaseValue,
            remainingInventoryValueMinor = remainingValue,
            customerPhotocopySheets = photo.sumOf { it.actualSheetsConsumed },
            customerPhotocopyRevenueMinor = photo.sumOf { it.revenueMinor },
            customerPhotocopyCostMinor = photo.sumOf { it.paperCostMinor },
            customerPrintingSheets = print.sumOf { it.actualSheetsConsumed },
            customerPrintingRevenueMinor = print.sumOf { it.revenueMinor },
            customerPrintingCostMinor = print.sumOf { it.paperCostMinor },
            officeSheetsConsumed = office.sumOf { it.actualSheetsConsumed },
            officeUsageCostMinor = office.sumOf { it.paperCostMinor },
            wastedSheetsTotal = totalWastedSheets,
            wastageCostMinor = wastageCost,
            wastageRatePct = PaperCalculationEngine.percentageInt(totalWastedSheets, totalConsumedFromLots.coerceAtLeast(1L)),
            consumptionPct = PaperCalculationEngine.percentageInt(totalConsumedFromLots, totalSheetsPurchased),
            lowStockAlertCount = lowStockCount,
            criticalOutOfStockCount = outOfStockCount
        )
    }

    fun evaluateAlerts(
        products: List<PaperProductEntity>,
        lots: List<PaperLotEntity>,
        consumptions: List<PaperConsumptionEntity>,
        auditLogs: List<PaperAuditEntity>,
        settings: PaperSettingsEntity?
    ): List<PaperAlert> {
        val alerts = mutableListOf<PaperAlert>()
        val thresholdReams = (settings?.lowStockAlertThresholdReams ?: 2).coerceAtLeast(0)
        val highWastagePct = (settings?.highWastageThresholdPct ?: 10).coerceIn(1, 100)
        val anomalyPct = (settings?.unexpectedConsumptionMultiplierPct ?: 200).coerceAtLeast(150)

        for (product in products.filter { it.isActive }) {
            val pLots = lots.filter { it.productId == product.id }
            val remaining = pLots.sumOf { it.remainingSheets }
            val effectiveThreshold = maxOf(
                product.reorderThresholdSheets,
                thresholdReams.toLong() * product.sheetsPerReam.coerceAtLeast(1)
            )
            when {
                remaining <= 0L -> alerts.add(
                    PaperAlert(
                        id = "out_${product.id}",
                        type = PaperAlertType.OUT_OF_STOCK,
                        severity = PaperAlertSeverity.CRITICAL,
                        productId = product.id,
                        productName = product.name,
                        title = "${product.name} is out of stock",
                        detail = "0 sheets remaining across ${pLots.size} lot(s). Record a paper purchase to resume jobs."
                    )
                )
                remaining <= product.criticalThresholdSheets || remaining <= effectiveThreshold -> alerts.add(
                    PaperAlert(
                        id = "low_${product.id}",
                        type = PaperAlertType.LOW_STOCK,
                        severity = if (remaining <= product.criticalThresholdSheets) PaperAlertSeverity.CRITICAL else PaperAlertSeverity.WARNING,
                        productId = product.id,
                        productName = product.name,
                        title = "Low paper stock: ${product.name}",
                        detail = "${PaperCalculationEngine.formatReamEquivalent(remaining, product.sheetsPerReam)} left (threshold $effectiveThreshold sheets)."
                    )
                )
            }

            pLots.filter { it.status == PaperLotStatus.IN_USE.name && it.remainingSheets in 1L..100L }
                .forEach { lot ->
                    alerts.add(
                        PaperAlert(
                            id = "near_${lot.id}",
                            type = PaperAlertType.NEAR_EXHAUSTION,
                            severity = PaperAlertSeverity.INFO,
                            productId = product.id,
                            productName = product.name,
                            lotId = lot.id,
                            title = "Ream lot ${lot.lotNumber} nearly exhausted",
                            detail = "${lot.remainingSheets} of ${lot.purchasedSheets} sheets left in lot ${lot.lotNumber}."
                        )
                    )
                }

            val pCons = consumptions.filter { it.productId == product.id && it.status == "RECORDED" }
            val totalUsed = pCons.sumOf { it.actualSheetsConsumed }
            val totalWasted = pCons.filter {
                it.consumptionType == PaperConsumptionType.WASTAGE.name ||
                    it.consumptionType == PaperConsumptionType.DAMAGED_STOCK.name
            }.sumOf { it.actualSheetsConsumed } + pCons.sumOf { it.wastedSheets }
            if (totalUsed >= 50L) {
                val wastePct = PaperCalculationEngine.percentageInt(totalWasted, totalUsed)
                if (wastePct >= highWastagePct) {
                    alerts.add(
                        PaperAlert(
                            id = "waste_${product.id}",
                            type = PaperAlertType.HIGH_WASTAGE,
                            severity = PaperAlertSeverity.WARNING,
                            productId = product.id,
                            productName = product.name,
                            title = "High wastage on ${product.name} ($wastePct%)",
                            detail = "$totalWasted wasted sheets out of $totalUsed consumed sheets (threshold $highWastagePct%)."
                        )
                    )
                }
            }
        }

        PaperAnalyticsEngine.detectAnomaliesSnapshot(products.filter { it.isActive }, consumptions, anomalyPct)
            .forEach { anomaly ->
                alerts.add(
                    PaperAlert(
                        id = "anomaly_${anomaly.productId}",
                        type = PaperAlertType.UNEXPECTED_CONSUMPTION,
                        severity = anomaly.severity,
                        productId = anomaly.productId,
                        productName = anomaly.productName,
                        title = "Consumption spike: ${anomaly.productName}",
                        detail = anomaly.message
                    )
                )
            }

        auditLogs.filter { it.action == "NEGATIVE_STOCK_PREVENTED" }.take(3).forEach { log ->
            alerts.add(
                PaperAlert(
                    id = "neg_${log.id}",
                    type = PaperAlertType.NEGATIVE_STOCK_PREVENTED,
                    severity = PaperAlertSeverity.WARNING,
                    productId = log.entityId,
                    productName = "Stock Guard",
                    title = "Negative stock attempt blocked",
                    detail = "${log.actorName}: ${log.reason}",
                    createdEpochMs = log.createdEpochMs
                )
            )
        }

        // Integrity reconciliation check on lots
        lots.forEach { lot ->
            val accounted = lot.remainingSheets + lot.consumedSheets + lot.wastedSheets
            if (lot.remainingSheets < 0L || accounted > lot.purchasedSheets * 2L) {
                alerts.add(
                    PaperAlert(
                        id = "recon_${lot.id}",
                        type = PaperAlertType.FAILED_RECONCILIATION,
                        severity = PaperAlertSeverity.CRITICAL,
                        productId = lot.productId,
                        productName = lot.lotNumber,
                        lotId = lot.id,
                        title = "Reconciliation alert on lot ${lot.lotNumber}",
                        detail = "Remaining ${lot.remainingSheets}, consumed ${lot.consumedSheets}, wasted ${lot.wastedSheets} vs purchased ${lot.purchasedSheets}."
                    )
                )
            }
        }

        // Legacy unclassified lot prompt
        val unclassifiedActive = lots.filter {
            it.remainingSheets > 0L &&
                it.stockPurpose == PaperStockPurpose.LEGACY_UNCLASSIFIED.name &&
                it.status != PaperLotStatus.ARCHIVED.name
        }
        if (unclassifiedActive.isNotEmpty()) {
            val totalUnclassifiedSheets = unclassifiedActive.sumOf { it.remainingSheets }
            alerts.add(
                PaperAlert(
                    id = "unclassified_lots",
                    type = PaperAlertType.UNCLASSIFIED_LOTS,
                    severity = PaperAlertSeverity.WARNING,
                    productId = unclassifiedActive.first().productId,
                    productName = "Lot Classification",
                    title = "${unclassifiedActive.size} active lot(s) need stock purpose classification",
                    detail = "$totalUnclassifiedSheets sheets across ${unclassifiedActive.size} lot(s) are marked 'Needs classification'. Assign Internal Ops, For Sale, or Mixed in Inventory & Lots."
                )
            )
        }

        return alerts.sortedBy {
            when (it.severity) {
                PaperAlertSeverity.CRITICAL -> 0
                PaperAlertSeverity.WARNING -> 1
                PaperAlertSeverity.INFO -> 2
            }
        }
    }

    fun buildReport(
        reportType: PaperReportType,
        products: List<PaperProductEntity>,
        lots: List<PaperLotEntity>,
        movements: List<PaperMovementEntity>,
        consumptions: List<PaperConsumptionEntity>,
        officeUsages: List<OfficeUsageEntity>,
        filter: PaperCostReportFilter,
        currency: String,
        canViewCosts: Boolean
    ): PaperReportTable {
        val productMap = products.associateBy { it.id }
        val lotMap = lots.associateBy { it.id }
        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply { timeZone = TimeZone.getDefault() }
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }

        fun inRange(ts: Long, branchId: String, productId: String, operatorUid: String = "", dept: String = ""): Boolean {
            if (filter.startEpochMs != null && ts < filter.startEpochMs) return false
            if (filter.endEpochMs != null && ts > filter.endEpochMs) return false
            if (filter.branchId.isNotBlank() && branchId != filter.branchId) return false
            if (filter.productId.isNotBlank() && productId != filter.productId) return false
            if (filter.operatorUid.isNotBlank() && operatorUid != filter.operatorUid) return false
            if (filter.department.isNotBlank() && !dept.equals(filter.department, ignoreCase = true)) return false
            return true
        }

        fun money(minor: Long): String = if (canViewCosts) MoneyFormatter.format(minor, currency) else "Restricted"

        val subtitle = buildString {
            append("Generated ${dateFmt.format(Date())}")
            if (filter.productId.isNotBlank()) append(" • Product: ${productMap[filter.productId]?.name ?: filter.productId}")
            if (filter.department.isNotBlank()) append(" • Dept: ${filter.department}")
        }

        val fConsumptions = consumptions.filter {
            it.status == "RECORDED" && inRange(it.createdEpochMs, it.branchId, it.productId, it.operatorUid, it.department)
        }
        val fMovements = movements.filter {
            inRange(it.createdEpochMs, it.branchId, it.productId, it.performerUid) &&
                (filter.movementType.isBlank() || it.movementType == filter.movementType)
        }
        val fLots = lots.filter {
            inRange(it.purchaseDateEpochMs, it.branchId, it.productId)
        }
        val fOffice = officeUsages.filter {
            inRange(it.usageEpochMs, it.branchId, it.productId, it.employeeUid, it.department)
        }

        return when (reportType) {
            PaperReportType.CURRENT_INVENTORY_SUMMARY -> {
                val rows = products.filter { filter.productId.isBlank() || it.id == filter.productId }.map { p ->
                    val pLots = lots.filter { it.productId == p.id }
                    val purchased = pLots.sumOf { it.purchasedSheets }
                    val remaining = pLots.sumOf { it.remainingSheets }
                    val consumed = (purchased - remaining).coerceAtLeast(0L)
                    val value = pLots.sumOf {
                        PaperCalculationEngine.remainingLotValueMinor(
                            PaperLotSnapshot(it.id, it.productId, it.lotNumber, it.purchasedSheets, it.remainingSheets, it.consumedSheets, it.wastedSheets, it.totalCostMinor, it.purchaseDateEpochMs, it.expiryOrReviewEpochMs, PaperLotStatus.fromRaw(it.status))
                        )
                    }
                    listOf(
                        p.name,
                        "${p.paperSize} ${p.gsmWeight}gsm",
                        purchased.toString(),
                        consumed.toString(),
                        remaining.toString(),
                        PaperCalculationEngine.reamsDecimalString(remaining, p.sheetsPerReam),
                        money(value)
                    )
                }
                val totalRemaining = lots.filter { filter.productId.isBlank() || it.productId == filter.productId }.sumOf { it.remainingSheets }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf(
                        "Products" to rows.size.toString(),
                        "Remaining Sheets" to totalRemaining.toString()
                    ),
                    headers = listOf("Paper Product", "Spec", "Purchased", "Consumed", "Remaining", "Reams Eq", "Remaining Value"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "", "", "", totalRemaining.toString(), "", ""),
                    rightAlignedColumns = setOf(2, 3, 4, 5, 6)
                )
            }

            PaperReportType.LOT_LEVEL_STOCK -> {
                val rows = fLots.map { l ->
                    listOf(
                        l.lotNumber,
                        productMap[l.productId]?.name ?: l.productId,
                        PaperStockPurpose.fromRaw(l.stockPurpose).label,
                        l.supplierName.ifBlank { "-" },
                        l.purchasedSheets.toString(),
                        l.remainingSheets.toString(),
                        l.status,
                        money(l.totalCostMinor)
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Lots" to rows.size.toString(), "Remaining Sheets" to fLots.sumOf { it.remainingSheets }.toString()),
                    headers = listOf("Lot #", "Product", "Stock Purpose", "Supplier", "Purchased", "Remaining", "Status", "Lot Cost"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "", "", "", fLots.sumOf { it.purchasedSheets }.toString(), fLots.sumOf { it.remainingSheets }.toString(), "", money(fLots.sumOf { it.totalCostMinor })),
                    rightAlignedColumns = setOf(4, 5, 7)
                )
            }

            PaperReportType.PHOTOCOPY_CONSUMPTION,
            PaperReportType.PRINTING_CONSUMPTION -> {
                val targetType = if (reportType == PaperReportType.PHOTOCOPY_CONSUMPTION) {
                    PaperConsumptionType.CUSTOMER_PHOTOCOPY.name
                } else {
                    PaperConsumptionType.CUSTOMER_PRINTING.name
                }
                val items = fConsumptions.filter { it.consumptionType == targetType }
                val rows = items.map { c ->
                    listOf(
                        dateFmt.format(Date(c.createdEpochMs)),
                        c.jobNumber,
                        productMap[c.productId]?.name ?: c.productId,
                        "${c.originalPages}x${c.copyCount} (${c.printSides})",
                        c.actualSheetsConsumed.toString(),
                        MoneyFormatter.format(c.revenueMinor, currency),
                        money(c.paperCostMinor),
                        money(c.grossMarginMinor)
                    )
                }
                val totalSheets = items.sumOf { it.actualSheetsConsumed }
                val totalRev = items.sumOf { it.revenueMinor }
                val totalCost = items.sumOf { it.paperCostMinor }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf(
                        "Jobs" to items.size.toString(),
                        "Sheets" to totalSheets.toString(),
                        "Revenue" to MoneyFormatter.format(totalRev, currency)
                    ),
                    headers = listOf("Date", "Job #", "Paper", "Spec", "Sheets", "Revenue", "Paper Cost", "Gross Margin"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "", "", "", totalSheets.toString(), MoneyFormatter.format(totalRev, currency), money(totalCost), money(totalRev - totalCost)),
                    rightAlignedColumns = setOf(4, 5, 6, 7)
                )
            }

            PaperReportType.OFFICE_USAGE -> {
                val rows = fOffice.map { o ->
                    listOf(
                        dateFmt.format(Date(o.usageEpochMs)),
                        OfficeUsageCategory.fromRaw(o.category).label,
                        o.department.ifBlank { "-" },
                        o.employeeName,
                        productMap[o.productId]?.name ?: o.productId,
                        o.sheetsUsed.toString(),
                        money(o.costMinor),
                        o.approvalStatus
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = "$subtitle • Zero Customer Revenue (Internal Expense Only)",
                    kpis = listOf(
                        "Entries" to fOffice.size.toString(),
                        "Sheets Used" to fOffice.sumOf { it.sheetsUsed }.toString(),
                        "Internal Cost" to money(fOffice.sumOf { it.costMinor })
                    ),
                    headers = listOf("Date", "Category", "Department", "Staff", "Paper", "Sheets", "Expense Cost", "Approval"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "", "", "", "", fOffice.sumOf { it.sheetsUsed }.toString(), money(fOffice.sumOf { it.costMinor }), ""),
                    rightAlignedColumns = setOf(5, 6)
                )
            }

            PaperReportType.WASTAGE_AND_DAMAGE -> {
                val wasteJobs = fConsumptions.filter {
                    it.consumptionType == PaperConsumptionType.WASTAGE.name ||
                        it.consumptionType == PaperConsumptionType.DAMAGED_STOCK.name ||
                        it.wastedSheets > 0L
                }
                val rows = wasteJobs.map { c ->
                    val wasted = if (c.consumptionType in setOf(PaperConsumptionType.WASTAGE.name, PaperConsumptionType.DAMAGED_STOCK.name)) {
                        c.actualSheetsConsumed
                    } else c.wastedSheets
                    listOf(
                        dateFmt.format(Date(c.createdEpochMs)),
                        c.jobNumber,
                        productMap[c.productId]?.name ?: c.productId,
                        c.consumptionType,
                        wasted.toString(),
                        money(c.paperCostMinor),
                        c.notes.ifBlank { "-" }
                    )
                }
                val totalWasted = wasteJobs.sumOf {
                    if (it.consumptionType in setOf(PaperConsumptionType.WASTAGE.name, PaperConsumptionType.DAMAGED_STOCK.name)) it.actualSheetsConsumed else it.wastedSheets
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Incidents" to rows.size.toString(), "Wasted Sheets" to totalWasted.toString()),
                    headers = listOf("Date", "Ref", "Product", "Type", "Wasted Sheets", "Cost Impact", "Reason/Notes"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "", "", "", totalWasted.toString(), "", ""),
                    rightAlignedColumns = setOf(4, 5)
                )
            }

            PaperReportType.EXHAUSTED_REAMS_HISTORY -> {
                val exhausted = fLots.filter { it.status == PaperLotStatus.EXHAUSTED.name || it.remainingSheets == 0L }
                val rows = exhausted.map { l ->
                    listOf(
                        l.lotNumber,
                        productMap[l.productId]?.name ?: l.productId,
                        dayFmt.format(Date(l.purchaseDateEpochMs)),
                        l.exhaustedEpochMs?.let { dateFmt.format(Date(it)) } ?: "-",
                        l.purchasedSheets.toString(),
                        l.consumedSheets.toString(),
                        l.wastedSheets.toString(),
                        money(l.totalCostMinor)
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Exhausted Lots" to exhausted.size.toString(), "Total Sheets" to exhausted.sumOf { it.purchasedSheets }.toString()),
                    headers = listOf("Lot #", "Product", "Purchased", "Exhausted At", "Orig Sheets", "Consumed", "Wasted", "Lot Cost"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "", "", "", exhausted.sumOf { it.purchasedSheets }.toString(), exhausted.sumOf { it.consumedSheets }.toString(), exhausted.sumOf { it.wastedSheets }.toString(), money(exhausted.sumOf { it.totalCostMinor })),
                    rightAlignedColumns = setOf(4, 5, 6, 7)
                )
            }

            PaperReportType.CONSUMPTION_BY_EMPLOYEE -> {
                val grouped = fConsumptions.groupBy { it.operatorName.ifBlank { it.operatorUid.ifBlank { "Operator" } } }
                val rows = grouped.entries.sortedByDescending { it.value.sumOf { c -> c.actualSheetsConsumed } }.map { (staff, list) ->
                    listOf(
                        staff,
                        list.size.toString(),
                        list.sumOf { it.actualSheetsConsumed }.toString(),
                        MoneyFormatter.format(list.sumOf { it.revenueMinor }, currency),
                        money(list.sumOf { it.paperCostMinor })
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Operators" to rows.size.toString(), "Sheets" to fConsumptions.sumOf { it.actualSheetsConsumed }.toString()),
                    headers = listOf("Employee", "Jobs", "Sheets Consumed", "Customer Revenue", "Paper Cost"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", fConsumptions.size.toString(), fConsumptions.sumOf { it.actualSheetsConsumed }.toString(), MoneyFormatter.format(fConsumptions.sumOf { it.revenueMinor }, currency), money(fConsumptions.sumOf { it.paperCostMinor })),
                    rightAlignedColumns = setOf(1, 2, 3, 4)
                )
            }

            PaperReportType.CONSUMPTION_BY_DEPARTMENT -> {
                val grouped = fOffice.groupBy { it.department.ifBlank { "General Office" } }
                val rows = grouped.entries.sortedByDescending { it.value.sumOf { o -> o.sheetsUsed } }.map { (dept, list) ->
                    listOf(
                        dept,
                        list.size.toString(),
                        list.sumOf { it.sheetsUsed }.toString(),
                        money(list.sumOf { it.costMinor })
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Departments" to rows.size.toString(), "Office Sheets" to fOffice.sumOf { it.sheetsUsed }.toString()),
                    headers = listOf("Department", "Records", "Sheets Used", "Expense Cost"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", fOffice.size.toString(), fOffice.sumOf { it.sheetsUsed }.toString(), money(fOffice.sumOf { it.costMinor })),
                    rightAlignedColumns = setOf(1, 2, 3)
                )
            }

            PaperReportType.PAPER_COST_VS_REVENUE -> {
                val grouped = fConsumptions.groupBy { it.productId }
                val rows = grouped.entries.map { (pid, list) ->
                    val rev = list.sumOf { it.revenueMinor }
                    val cost = list.sumOf { it.paperCostMinor }
                    listOf(
                        productMap[pid]?.name ?: pid,
                        list.sumOf { it.actualSheetsConsumed }.toString(),
                        MoneyFormatter.format(rev, currency),
                        money(cost),
                        money(rev - cost)
                    )
                }
                val totRev = fConsumptions.sumOf { it.revenueMinor }
                val totCost = fConsumptions.sumOf { it.paperCostMinor }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Revenue" to MoneyFormatter.format(totRev, currency), "Paper Cost" to money(totCost), "Net Margin" to money(totRev - totCost)),
                    headers = listOf("Product", "Sheets", "Customer Revenue", "Paper Cost", "Gross Margin"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", fConsumptions.sumOf { it.actualSheetsConsumed }.toString(), MoneyFormatter.format(totRev, currency), money(totCost), money(totRev - totCost)),
                    rightAlignedColumns = setOf(1, 2, 3, 4)
                )
            }

            PaperReportType.DAILY_TREND,
            PaperReportType.WEEKLY_TREND,
            PaperReportType.MONTHLY_TREND -> {
                val bucketFmt = when (reportType) {
                    PaperReportType.MONTHLY_TREND -> SimpleDateFormat("yyyy-MM", Locale.US)
                    PaperReportType.WEEKLY_TREND -> null
                    else -> dayFmt
                }
                val grouped = fConsumptions.groupBy { c ->
                    if (bucketFmt != null) {
                        bucketFmt.format(Date(c.createdEpochMs))
                    } else {
                        val cal = Calendar.getInstance().apply { timeInMillis = c.createdEpochMs }
                        "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR).toString().padStart(2, '0')}"
                    }
                }.toSortedMap()
                val rows = grouped.entries.map { (period, list) ->
                    val custSheets = list.filter { it.revenueMinor > 0L || it.consumptionType.startsWith("CUSTOMER") }.sumOf { it.actualSheetsConsumed }
                    val officeSheets = list.filter { it.consumptionType in setOf(PaperConsumptionType.OFFICE_USAGE.name, PaperConsumptionType.ADMINISTRATIVE_USAGE.name) }.sumOf { it.actualSheetsConsumed }
                    val wasteSheets = list.filter { it.consumptionType in setOf(PaperConsumptionType.WASTAGE.name, PaperConsumptionType.DAMAGED_STOCK.name) }.sumOf { it.actualSheetsConsumed } + list.sumOf { it.wastedSheets }
                    listOf(
                        period,
                        list.size.toString(),
                        custSheets.toString(),
                        officeSheets.toString(),
                        wasteSheets.toString(),
                        MoneyFormatter.format(list.sumOf { it.revenueMinor }, currency),
                        money(list.sumOf { it.paperCostMinor })
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Periods" to rows.size.toString(), "Total Sheets" to fConsumptions.sumOf { it.actualSheetsConsumed }.toString()),
                    headers = listOf("Period", "Jobs", "Customer", "Office", "Wastage", "Revenue", "Paper Cost"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", fConsumptions.size.toString(), "", "", "", MoneyFormatter.format(fConsumptions.sumOf { it.revenueMinor }, currency), money(fConsumptions.sumOf { it.paperCostMinor })),
                    rightAlignedColumns = setOf(1, 2, 3, 4, 5, 6)
                )
            }

            PaperReportType.MOVEMENT_AUDIT_LOG -> {
                val rows = fMovements.map { m ->
                    listOf(
                        dateFmt.format(Date(m.createdEpochMs)),
                        m.movementType,
                        productMap[m.productId]?.name ?: m.productId,
                        lotMap[m.lotId]?.lotNumber ?: m.lotId,
                        if (m.sheetDelta >= 0L) "+${m.sheetDelta}" else m.sheetDelta.toString(),
                        "${m.balanceBeforeSheets} -> ${m.balanceAfterSheets}",
                        money(m.totalCostMinor),
                        m.performerName,
                        m.notes.ifBlank { m.referenceId }
                    )
                }
                PaperReportTable(
                    reportType = reportType,
                    title = reportType.title,
                    subtitle = subtitle,
                    kpis = listOf("Movements" to rows.size.toString()),
                    headers = listOf("Time", "Type", "Product", "Lot #", "Delta", "Balance", "Cost", "Actor", "Ref / Notes"),
                    rows = rows,
                    totalsRow = listOf("TOTAL", "${rows.size} entries", "", "", "", "", "", "", ""),
                    rightAlignedColumns = setOf(4, 6)
                )
            }
        }
    }
}

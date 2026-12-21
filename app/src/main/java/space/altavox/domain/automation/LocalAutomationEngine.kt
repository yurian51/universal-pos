package space.altavox.domain.automation

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import space.altavox.data.backup.DeviceBackupRestoreManager
import space.altavox.data.local.AutomationRuleEntity
import space.altavox.data.local.AutomationRunHistoryEntity
import space.altavox.domain.engines.BusinessIntelligenceEngine
import space.altavox.domain.finance.CustomerDebtEngine
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Customer
import space.altavox.domain.model.PartyPayment
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product
import space.altavox.domain.model.PromiseToPay
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.Sale
import space.altavox.domain.model.StockMovement
import space.altavox.domain.sync.SyncHealthSnapshot

enum class LocalAutomationRuleType(
    val defaultName: String,
    val defaultCooldownMinutes: Long
) {
    LOW_STOCK_ALERT("Low Stock Threshold Alert", 120),
    OVERDUE_DEBT_REMINDER("Overdue Debt Follow-Up Trigger", 240),
    EXPIRING_BATCH_ALERT("Expiring / Expired Stock Alert", 360),
    BACKUP_HEALTH_WARNING("Device Backup Health Check", 720),
    SYNC_FAILURE_ALERT("Offline Sync Queue Failure Alert", 60),
    UNUSUAL_STOCK_ADJUSTMENT("Unusual Negative Stock Adjustment Watch", 120),
    DAILY_SUMMARY_SNAPSHOT("Daily Revenue & Margin Snapshot", 720)
}

data class LocalAutomationEvaluationInput(
    val businessId: String,
    val branchId: String,
    val currency: String,
    val actor: BusinessMember?,
    val products: List<Product>,
    val sales: List<Sale>,
    val customers: List<Customer>,
    val partyPayments: List<PartyPayment>,
    val promises: List<PromiseToPay>,
    val stockMovements: List<StockMovement>,
    val syncHealth: SyncHealthSnapshot?,
    val backupHealth: DeviceBackupRestoreManager.BackupHealthSnapshot?,
    val nowEpochMs: Long = System.currentTimeMillis(),
    val today: LocalDate = LocalDate.now()
)

data class LocalAutomationRunResult(
    val updatedRules: List<AutomationRuleEntity>,
    val historyEntries: List<AutomationRunHistoryEntity>,
    val triggeredCount: Int
)

/**
 * Offline-capable deterministic local rule engine for Universal POS.
 * Never executes automated money transfers; records auditable run history with cooldown enforcement.
 */
object LocalAutomationEngine {

    private const val DAY_MS = 24L * 60L * 60L * 1_000L

    fun canConfigureRules(member: BusinessMember?): Boolean =
        RolePermissionMatrix.hasPermission(member, PosPermission.MANAGE_SETTINGS) ||
            RolePermissionMatrix.hasPermission(member, PosPermission.MANAGE_MARKETPLACE)

    fun defaultRules(businessId: String, actorUid: String = ""): List<AutomationRuleEntity> {
        val now = System.currentTimeMillis()
        return LocalAutomationRuleType.entries.map { type ->
            AutomationRuleEntity(
                id = "rule_${businessId}_${type.name.lowercase()}",
                businessId = businessId,
                ruleType = type.name,
                title = type.defaultName,
                enabled = true,
                cooldownMinutes = type.defaultCooldownMinutes,
                lastTriggeredEpochMs = 0L,
                lastStatus = "IDLE",
                lastResultSummary = "Not run yet",
                updatedByUid = actorUid,
                updatedEpochMs = now
            )
        }
    }

    fun evaluate(
        existingRules: List<AutomationRuleEntity>,
        input: LocalAutomationEvaluationInput,
        forceManualRun: Boolean = false
    ): LocalAutomationRunResult {
        val rules = existingRules.ifEmpty {
            defaultRules(input.businessId, input.actor?.userId.orEmpty())
        }
        val updatedRules = mutableListOf<AutomationRuleEntity>()
        val histories = mutableListOf<AutomationRunHistoryEntity>()
        var triggeredCount = 0

        for (rule in rules) {
            if (!rule.enabled) {
                updatedRules.add(rule)
                continue
            }
            val cooldownMs = rule.cooldownMinutes.coerceAtLeast(1) * 60_000L
            val inCooldown = !forceManualRun &&
                rule.lastTriggeredEpochMs > 0L &&
                (input.nowEpochMs - rule.lastTriggeredEpochMs) < cooldownMs
            if (inCooldown) {
                updatedRules.add(rule)
                continue
            }

            val ruleType = LocalAutomationRuleType.entries.firstOrNull { it.name == rule.ruleType }
            if (ruleType == null) {
                updatedRules.add(rule)
                continue
            }

            val (status, summary) = evaluateSingleRule(ruleType, input)
            if (status == "TRIGGERED") {
                triggeredCount++
            }
            val updated = rule.copy(
                lastTriggeredEpochMs = input.nowEpochMs,
                lastStatus = status,
                lastResultSummary = summary,
                updatedEpochMs = input.nowEpochMs
            )
            updatedRules.add(updated)
            histories.add(
                AutomationRunHistoryEntity(
                    id = "run_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    businessId = input.businessId,
                    ruleId = rule.id,
                    ruleType = rule.ruleType,
                    status = status,
                    actionSummary = summary,
                    executedEpochMs = input.nowEpochMs
                )
            )
        }

        return LocalAutomationRunResult(
            updatedRules = updatedRules,
            historyEntries = histories,
            triggeredCount = triggeredCount
        )
    }

    private fun evaluateSingleRule(
        type: LocalAutomationRuleType,
        input: LocalAutomationEvaluationInput
    ): Pair<String, String> = when (type) {
        LocalAutomationRuleType.LOW_STOCK_ALERT -> {
            val low = input.products.filter { it.isActive && !it.isService && it.stockQty <= it.minStockLevel }
            if (low.isNotEmpty()) {
                val sample = low.take(3).joinToString(", ") { "${it.name} (${it.stockQty})" }
                "TRIGGERED" to "${low.size} SKU(s) at or below min stock: $sample"
            } else {
                "NO_ACTION" to "All active SKUs are above minimum stock levels."
            }
        }
        LocalAutomationRuleType.OVERDUE_DEBT_REMINDER -> {
            val overdue = input.customers
                .map {
                    CustomerDebtEngine.summarizeCustomerDebt(
                        customer = it,
                        sales = input.sales,
                        payments = input.partyPayments,
                        promises = input.promises,
                        today = input.today
                    )
                }
                .filter { it.overdueMinor > 0L }
            if (overdue.isNotEmpty()) {
                val totalMinor = overdue.sumOf { it.overdueMinor }
                "TRIGGERED" to "${overdue.size} customer(s) overdue totaling ${MoneyFormatter.format(totalMinor, input.currency)}."
            } else {
                "NO_ACTION" to "No overdue customer receivables."
            }
        }
        LocalAutomationRuleType.EXPIRING_BATCH_ALERT -> {
            val expiring = input.products.filter { product ->
                product.isActive && !product.isService && product.stockQty > 0L && product.expiryDateIso.isNotBlank() &&
                    runCatching { ChronoUnit.DAYS.between(input.today, LocalDate.parse(product.expiryDateIso)) <= 30L }.getOrDefault(false)
            }
            if (expiring.isNotEmpty()) {
                "TRIGGERED" to "${expiring.size} stocked item(s) expired or expiring within 30 days."
            } else {
                "NO_ACTION" to "No expiring batches within 30 days."
            }
        }
        LocalAutomationRuleType.BACKUP_HEALTH_WARNING -> {
            val bh = input.backupHealth
            when {
                bh == null -> "NO_ACTION" to "Backup status unavailable in headless context."
                bh.hasPendingRestore -> "TRIGGERED" to "Pending database restore staged; restart app to complete."
                bh.scheduledCount == 0 -> "TRIGGERED" to "No scheduled encrypted device backups found yet."
                else -> "NO_ACTION" to "${bh.scheduledCount} encrypted local backup snapshot(s) healthy."
            }
        }
        LocalAutomationRuleType.SYNC_FAILURE_ALERT -> {
            val sh = input.syncHealth
            when {
                sh == null -> "NO_ACTION" to "Sync snapshot unavailable."
                sh.totalFailuresOrDeadLetters > 0 || sh.totalReconciliationRequired > 0 ->
                    "TRIGGERED" to "${sh.totalFailuresOrDeadLetters} failed/dead-letter item(s) and ${sh.totalReconciliationRequired} needing review."
                sh.totalPending > 0 ->
                    "TRIGGERED" to "${sh.totalPending} offline item(s) pending synchronization."
                else -> "NO_ACTION" to "All 6 sync queues are clean."
            }
        }
        LocalAutomationRuleType.UNUSUAL_STOCK_ADJUSTMENT -> {
            val cutoff = input.nowEpochMs - (7L * DAY_MS)
            val losses = input.stockMovements.filter { mov ->
                val ts = mov.createdAt?.toDate()?.time ?: 0L
                ts >= cutoff &&
                    mov.quantityDelta < 0L &&
                    mov.type in setOf("ADJUSTMENT", "DAMAGED", "EXPIRED")
            }
            val totalLost = losses.sumOf { kotlin.math.abs(it.quantityDelta) }
            if (totalLost >= 10L || losses.size >= 3) {
                "TRIGGERED" to "${losses.size} negative adjustment(s) removing $totalLost unit(s) in last 7d."
            } else {
                "NO_ACTION" to "Stock adjustments within normal threshold."
            }
        }
        LocalAutomationRuleType.DAILY_SUMMARY_SNAPSHOT -> {
            val cutoff24h = input.nowEpochMs - DAY_MS
            val recentSales = input.sales.filter {
                (it.status == "COMPLETED" || it.status == "PARTIALLY_REFUNDED") &&
                    (it.createdAt?.toDate()?.time ?: 0L) >= cutoff24h
            }
            val revenue = recentSales.sumOf { (it.totalMinor - it.refundedMinor).coerceAtLeast(0L) }
            "TRIGGERED" to "Last 24h: ${recentSales.size} sale(s) • ${MoneyFormatter.format(revenue, input.currency)}"
        }
    }
}

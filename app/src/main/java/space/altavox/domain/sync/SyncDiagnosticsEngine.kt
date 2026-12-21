package space.altavox.domain.sync

import space.altavox.data.local.CachedStockTransferEntity
import space.altavox.data.local.CatalogImageJobEntity
import space.altavox.data.local.OfflineDebtPaymentQueueEntity
import space.altavox.data.local.OfflineExpenseQueueEntity
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.OutboxEventEntity

data class QueueDiagnosticRow(
    val queueKey: String,
    val label: String,
    val pendingCount: Int,
    val retryableCount: Int,
    val failedOrDeadLetterCount: Int,
    val reconciliationCount: Int,
    val latestError: String? = null,
    val nextRetryEpochMs: Long? = null
) {
    val totalActionableCount: Int
        get() = pendingCount + retryableCount + failedOrDeadLetterCount + reconciliationCount
}

data class SyncHealthSnapshot(
    val overallStatus: String, // HEALTHY, ATTENTION_NEEDED, CRITICAL_BACKLOG
    val totalPending: Int,
    val totalFailuresOrDeadLetters: Int,
    val totalReconciliationRequired: Int,
    val queues: List<QueueDiagnosticRow>,
    val lastSyncSuccessEpochMs: Long? = null
)

/**
 * Universal Sync 2.0 unified diagnostic engine aggregating status across all 6 local queues.
 */
object SyncDiagnosticsEngine {

    fun summarize(
        offlineSales: List<OfflineSaleQueueEntity>,
        offlineExpenses: List<OfflineExpenseQueueEntity>,
        offlineDebtPayments: List<OfflineDebtPaymentQueueEntity>,
        outboxEvents: List<OutboxEventEntity>,
        catalogImageJobs: List<CatalogImageJobEntity>,
        stockTransfers: List<CachedStockTransferEntity>,
        lastSyncSuccessEpochMs: Long? = null
    ): SyncHealthSnapshot {
        val saleRow = QueueDiagnosticRow(
            queueKey = "OFFLINE_SALES",
            label = "Offline Sales",
            pendingCount = offlineSales.count { it.syncStatus in setOf(OfflineSyncStates.QUEUED, OfflineSyncStates.PENDING, OfflineSyncStates.UPLOADING) },
            retryableCount = offlineSales.count { it.syncStatus == OfflineSyncStates.FAILED_RETRYABLE },
            failedOrDeadLetterCount = offlineSales.count { it.syncStatus in setOf(OfflineSyncStates.FAILED, OfflineSyncStates.FAILED_PERMANENT, OfflineSyncStates.DEAD_LETTER) },
            reconciliationCount = offlineSales.count { it.syncStatus in setOf(OfflineSyncStates.RECONCILIATION_REQUIRED, OfflineSyncStates.CONFLICT_REQUIRES_REVIEW) },
            latestError = offlineSales.firstOrNull { it.lastError.isNotBlank() && it.syncStatus != OfflineSyncStates.SYNCHRONIZED }?.lastError,
            nextRetryEpochMs = offlineSales.mapNotNull { it.nextAttemptEpochMs.takeIf { ts -> ts > 0L } }.minOrNull()
        )
        val expRow = QueueDiagnosticRow(
            queueKey = "OFFLINE_EXPENSES",
            label = "Offline Expenses",
            pendingCount = offlineExpenses.count { it.syncStatus in setOf(OfflineSyncStates.QUEUED, OfflineSyncStates.PENDING, OfflineSyncStates.UPLOADING) },
            retryableCount = offlineExpenses.count { it.syncStatus == OfflineSyncStates.FAILED_RETRYABLE },
            failedOrDeadLetterCount = offlineExpenses.count { it.syncStatus in setOf(OfflineSyncStates.FAILED, OfflineSyncStates.FAILED_PERMANENT) },
            reconciliationCount = 0,
            latestError = offlineExpenses.firstOrNull { it.lastError.isNotBlank() && it.syncStatus != OfflineSyncStates.SYNCHRONIZED }?.lastError
        )
        val debtRow = QueueDiagnosticRow(
            queueKey = "OFFLINE_DEBT_PAYMENTS",
            label = "Debt Repayments",
            pendingCount = offlineDebtPayments.count { it.syncStatus in setOf(OfflineSyncStates.QUEUED, OfflineSyncStates.PENDING, OfflineSyncStates.UPLOADING) },
            retryableCount = offlineDebtPayments.count { it.syncStatus == OfflineSyncStates.FAILED_RETRYABLE },
            failedOrDeadLetterCount = offlineDebtPayments.count { it.syncStatus in setOf(OfflineSyncStates.FAILED, OfflineSyncStates.FAILED_PERMANENT) },
            reconciliationCount = 0,
            latestError = offlineDebtPayments.firstOrNull { it.lastError.isNotBlank() && it.syncStatus != OfflineSyncStates.SYNCHRONIZED }?.lastError
        )
        val outboxRow = QueueDiagnosticRow(
            queueKey = "OUTBOX_EVENTS",
            label = "Automation Outbox",
            pendingCount = outboxEvents.count { it.status in setOf(OfflineSyncStates.QUEUED, OfflineSyncStates.UPLOADING) },
            retryableCount = outboxEvents.count { it.status == OfflineSyncStates.FAILED_RETRYABLE },
            failedOrDeadLetterCount = outboxEvents.count { it.status in setOf(OfflineSyncStates.DEAD_LETTER, OfflineSyncStates.FAILED_PERMANENT) },
            reconciliationCount = 0,
            latestError = outboxEvents.firstOrNull { it.lastError.isNotBlank() && it.status != "ACKED" }?.lastError,
            nextRetryEpochMs = outboxEvents.filter { it.status == OfflineSyncStates.FAILED_RETRYABLE && it.nextAttemptEpochMs > 0L }
                .minOfOrNull { it.nextAttemptEpochMs }
        )
        val imgRow = QueueDiagnosticRow(
            queueKey = "CATALOG_IMAGES",
            label = "Catalog Image Jobs",
            pendingCount = catalogImageJobs.count { it.status in setOf(OfflineSyncStates.QUEUED, OfflineSyncStates.UPLOADING) },
            retryableCount = catalogImageJobs.count { it.status == OfflineSyncStates.FAILED_RETRYABLE },
            failedOrDeadLetterCount = catalogImageJobs.count { it.status in setOf(OfflineSyncStates.FAILED_PERMANENT, OfflineSyncStates.DEAD_LETTER) },
            reconciliationCount = 0,
            latestError = catalogImageJobs.firstOrNull { it.lastErrorMessage.isNotBlank() && it.status != OfflineSyncStates.SYNCHRONIZED }?.lastErrorMessage,
            nextRetryEpochMs = catalogImageJobs.filter { it.nextAttemptEpochMs > 0L && it.status == OfflineSyncStates.FAILED_RETRYABLE }
                .minOfOrNull { it.nextAttemptEpochMs }
        )
        val trfRow = QueueDiagnosticRow(
            queueKey = "STOCK_TRANSFERS",
            label = "Branch Stock Transfers",
            pendingCount = stockTransfers.count { it.syncStatus in setOf(OfflineSyncStates.QUEUED, OfflineSyncStates.PENDING) },
            retryableCount = stockTransfers.count { it.syncStatus == OfflineSyncStates.FAILED_RETRYABLE },
            failedOrDeadLetterCount = stockTransfers.count { it.syncStatus == OfflineSyncStates.FAILED },
            reconciliationCount = 0
        )

        val rows = listOf(saleRow, expRow, debtRow, outboxRow, imgRow, trfRow)
        val totalPending = rows.sumOf { it.pendingCount + it.retryableCount }
        val totalFailures = rows.sumOf { it.failedOrDeadLetterCount }
        val totalRecon = rows.sumOf { it.reconciliationCount }

        val overall = when {
            totalFailures > 0 || totalRecon > 0 -> "CRITICAL_BACKLOG"
            totalPending > 0 -> "ATTENTION_NEEDED"
            else -> "HEALTHY"
        }

        return SyncHealthSnapshot(
            overallStatus = overall,
            totalPending = totalPending,
            totalFailuresOrDeadLetters = totalFailures,
            totalReconciliationRequired = totalRecon,
            queues = rows,
            lastSyncSuccessEpochMs = lastSyncSuccessEpochMs
        )
    }
}

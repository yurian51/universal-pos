package space.altavox.data.remote

import space.altavox.data.local.OfflineSyncStates

/**
 * Pure failure-classification policy for replaying queued offline sales.
 * Policy, stock, credit, and unverified external tender errors must pause in
 * `RECONCILIATION_REQUIRED` for explicit manager review rather than retrying
 * indefinitely or silently bypassing controls.
 */
internal object OfflineSaleSyncPolicy {
    const val STATUS_RECONCILIATION_REQUIRED = "RECONCILIATION_REQUIRED"

    private val reconciliationKeywords = listOf(
        "Insufficient stock",
        "payment verification",
        "PENDING_VERIFICATION",
        "credit limit",
        "not eligible for credit",
        "credit account is",
        "Manager PIN override",
        "Permission denied",
        "different checkout",
        "already exists"
    )

    fun requiresReconciliation(
        errorMessage: String,
        hasUnverifiedExternalPayment: Boolean
    ): Boolean {
        if (hasUnverifiedExternalPayment) return true
        return reconciliationKeywords.any { keyword ->
            errorMessage.contains(keyword, ignoreCase = true)
        }
    }

    fun nextStatus(
        errorMessage: String,
        hasUnverifiedExternalPayment: Boolean
    ): String = if (requiresReconciliation(errorMessage, hasUnverifiedExternalPayment)) {
        STATUS_RECONCILIATION_REQUIRED
    } else {
        OfflineSyncStates.FAILED_RETRYABLE
    }
}

/**
 * Pure helper for bounded receipt-number sequencing during offline sale replay.
 * Uses ASCII `'.'` (0x2E, immediately after `'-'` 0x2D) as the exclusive upper
 * bound so Firestore range queries read only the latest receipts for [prefix].
 */
internal object OfflineSaleReceiptSequencer {
    const val REMOTE_SCAN_LIMIT = 25L

    fun prefixLowerBound(prefix: String): String = "$prefix-"

    fun prefixUpperBound(prefix: String): String = "$prefix."

    fun computeNextSequence(
        existingReceipts: List<String>,
        prefix: String,
        localFloor: Long = 0L
    ): Long {
        val marker = prefixLowerBound(prefix)
        val maxExisting = existingReceipts.mapNotNull { receipt ->
            if (receipt.startsWith(marker)) {
                receipt.removePrefix(marker).trim().toLongOrNull()?.takeIf { it > 0L }
            } else {
                null
            }
        }.maxOrNull() ?: 0L
        return maxOf(maxExisting, localFloor.coerceAtLeast(0L)) + 1L
    }
}

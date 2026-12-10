package space.altavox.data.local

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineSyncStatesTest {
    @Test
    fun manualRetryExcludesUncertainAndInFlightSales() {
        assertTrue(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.FAILED))
        assertTrue(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.FAILED_RETRYABLE))
        assertFalse(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.RECONCILIATION_REQUIRED))
        assertFalse(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.UPLOADING))
        assertFalse(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.CONFLICT_REQUIRES_REVIEW))
        assertFalse(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.ACCEPTED))
        assertFalse(OfflineSyncStates.canManuallyRetrySale(OfflineSyncStates.SYNCHRONIZED))
    }

    @Test
    fun dismissalOnlyAllowsResolvedOrFailedSales() {
        assertTrue(OfflineSyncStates.canDismissSale(OfflineSyncStates.SYNCHRONIZED))
        assertTrue(OfflineSyncStates.canDismissSale(OfflineSyncStates.FAILED))
        assertFalse(OfflineSyncStates.canDismissSale(OfflineSyncStates.RECONCILIATION_REQUIRED))
        assertFalse(OfflineSyncStates.canDismissSale(OfflineSyncStates.UPLOADING))
        assertFalse(OfflineSyncStates.canDismissSale(OfflineSyncStates.ACCEPTED))
    }

    @Test
    fun outboxReplayIsLimitedToFailedEvents() {
        assertTrue(OfflineSyncStates.canReplayOutbox(OfflineSyncStates.FAILED_PERMANENT))
        assertTrue(OfflineSyncStates.canReplayOutbox(OfflineSyncStates.DEAD_LETTER))
        assertFalse(OfflineSyncStates.canReplayOutbox(OfflineSyncStates.FAILED_RETRYABLE))
        assertFalse(OfflineSyncStates.canReplayOutbox("ACKED"))
        assertFalse(OfflineSyncStates.canReplayOutbox(OfflineSyncStates.QUEUED))
        assertFalse(OfflineSyncStates.canReplayOutbox(OfflineSyncStates.UPLOADING))
    }

    @Test
    fun expenseRetryExcludesPermanentAndInFlightFailures() {
        assertTrue(OfflineSyncStates.canManuallyRetryExpense(OfflineSyncStates.FAILED))
        assertTrue(OfflineSyncStates.canManuallyRetryExpense(OfflineSyncStates.FAILED_RETRYABLE))
        assertTrue(OfflineSyncStates.canManuallyRetryExpense(OfflineSyncStates.QUEUED))
        assertFalse(OfflineSyncStates.canManuallyRetryExpense(OfflineSyncStates.FAILED_PERMANENT))
        assertFalse(OfflineSyncStates.canManuallyRetryExpense(OfflineSyncStates.UPLOADING))
        assertFalse(OfflineSyncStates.canManuallyRetryExpense(OfflineSyncStates.SYNCHRONIZED))
    }
}

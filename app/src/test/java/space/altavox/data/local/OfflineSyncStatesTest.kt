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
}

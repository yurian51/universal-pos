package space.altavox.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkspaceStartupPhaseTest {

    @Test
    fun bootstrappingStaysLoadingEvenWhenAnErrorIsPresent() {
        val phase = resolveWorkspaceStartupPhase(
            isBootstrapping = true,
            hasActiveBusiness = false,
            hasActiveBusinessId = false,
            errorMessage = "timeout",
        )
        assertEquals(WorkspaceStartupPhase.Loading, phase)
    }

    @Test
    fun failedBootstrapWithoutBusinessShowsRecoveryWithError() {
        val phase = resolveWorkspaceStartupPhase(
            isBootstrapping = false,
            hasActiveBusiness = false,
            hasActiveBusinessId = true,
            errorMessage = "timeout",
        )
        assertEquals(WorkspaceStartupPhase.Recovery("timeout"), phase)
    }

    @Test
    fun missingActiveBusinessIdShowsRecoveryWithoutError() {
        val phase = resolveWorkspaceStartupPhase(
            isBootstrapping = false,
            hasActiveBusiness = false,
            hasActiveBusinessId = false,
            errorMessage = null,
        )
        assertEquals(WorkspaceStartupPhase.Recovery(null), phase)
    }

    @Test
    fun activeBusinessIdWithoutErrorKeepsLoading() {
        val phase = resolveWorkspaceStartupPhase(
            isBootstrapping = false,
            hasActiveBusiness = false,
            hasActiveBusinessId = true,
            errorMessage = null,
        )
        assertEquals(WorkspaceStartupPhase.Loading, phase)
    }

    @Test
    fun loadedBusinessIsReadyEvenWhenAStaleErrorRemains() {
        val phase = resolveWorkspaceStartupPhase(
            isBootstrapping = false,
            hasActiveBusiness = true,
            hasActiveBusinessId = true,
            errorMessage = "stale",
        )
        assertEquals(WorkspaceStartupPhase.Ready, phase)
    }

    @Test
    fun classifyStartupRecoveryDetectsNetworkTimeoutAndCleansPrefix() {
        val guidance = classifyStartupRecovery(
            errorMessage = "java.net.SocketTimeoutException: Connect timeout waiting for Firestore",
            hasActiveBusinessId = true,
            isSwahili = false,
        )
        assertEquals(StartupRecoveryCategory.NETWORK_OR_TIMEOUT, guidance.category)
        assertEquals("Connection Issue", guidance.badgeLabel)
        assertEquals("Connect timeout waiting for Firestore", guidance.technicalDetail)
    }

    @Test
    fun classifyStartupRecoveryDetectsPermissionInSwahili() {
        val guidance = classifyStartupRecovery(
            errorMessage = "PERMISSION_DENIED: Missing or insufficient permissions",
            hasActiveBusinessId = true,
            isSwahili = true,
        )
        assertEquals(StartupRecoveryCategory.AUTH_OR_PERMISSION, guidance.category)
        assertEquals("Ruhusa / Akaunti", guidance.badgeLabel)
        assertEquals("Uthibitisho wa Akaunti Unahitajika", guidance.title)
    }

    @Test
    fun classifyStartupRecoveryDetectsMissingBusinessProfile() {
        val guidance = classifyStartupRecovery(
            errorMessage = null,
            hasActiveBusinessId = false,
            isSwahili = false,
        )
        assertEquals(StartupRecoveryCategory.WORKSPACE_MISSING, guidance.category)
        assertEquals("Workspace Setup", guidance.badgeLabel)
        assertEquals(null, guidance.technicalDetail)
    }

    @Test
    fun classifyStartupRecoveryDetectsStorageAndConfigErrors() {
        val guidance = classifyStartupRecovery(
            errorMessage = "SQLiteException: Room database migration failed",
            hasActiveBusinessId = true,
            isSwahili = false,
        )
        assertEquals(StartupRecoveryCategory.CONFIGURATION_OR_STORAGE, guidance.category)
        assertEquals("Storage & Config", guidance.badgeLabel)
    }

    @Test
    fun classifyStartupRecoveryFallsBackToUnknownForUnrecognizedErrors() {
        val guidance = classifyStartupRecovery(
            errorMessage = "Unexpected state invariant",
            hasActiveBusinessId = true,
            isSwahili = true,
        )
        assertEquals(StartupRecoveryCategory.UNKNOWN, guidance.category)
        assertEquals("Kosa Lisilotarajiwa", guidance.badgeLabel)
    }
}


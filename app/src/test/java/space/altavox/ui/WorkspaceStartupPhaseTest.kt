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
}

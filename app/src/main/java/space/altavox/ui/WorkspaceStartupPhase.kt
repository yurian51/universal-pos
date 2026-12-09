package space.altavox.ui

sealed interface WorkspaceStartupPhase {
    data object Loading : WorkspaceStartupPhase
    data class Recovery(val errorMessage: String?) : WorkspaceStartupPhase
    data object Ready : WorkspaceStartupPhase
}

fun resolveWorkspaceStartupPhase(
    isBootstrapping: Boolean,
    hasActiveBusiness: Boolean,
    hasActiveBusinessId: Boolean,
    errorMessage: String?,
): WorkspaceStartupPhase = when {
    isBootstrapping -> WorkspaceStartupPhase.Loading
    hasActiveBusiness -> WorkspaceStartupPhase.Ready
    errorMessage != null || !hasActiveBusinessId -> WorkspaceStartupPhase.Recovery(errorMessage)
    else -> WorkspaceStartupPhase.Loading
}

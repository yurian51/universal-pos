package space.altavox.ui

sealed interface WorkspaceStartupPhase {
    data object Loading : WorkspaceStartupPhase
    data class Recovery(val errorMessage: String?) : WorkspaceStartupPhase
    data object Ready : WorkspaceStartupPhase
}

enum class StartupRecoveryCategory {
    NETWORK_OR_TIMEOUT,
    AUTH_OR_PERMISSION,
    WORKSPACE_MISSING,
    CONFIGURATION_OR_STORAGE,
    UNKNOWN
}

data class StartupRecoveryGuidance(
    val category: StartupRecoveryCategory,
    val badgeLabel: String,
    val title: String,
    val description: String,
    val technicalDetail: String?
)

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

fun classifyStartupRecovery(
    errorMessage: String?,
    hasActiveBusinessId: Boolean,
    isSwahili: Boolean = false
): StartupRecoveryGuidance {
    val cleanError = errorMessage
        ?.trim()
        ?.lineSequence()
        ?.firstOrNull()
        ?.replace(Regex("^[a-zA-Z0-9_.]+Exception:\\s*"), "")
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.take(160)

    val normalized = cleanError?.lowercase().orEmpty()
    val category = when {
        !hasActiveBusinessId && cleanError == null -> StartupRecoveryCategory.WORKSPACE_MISSING
        listOf("network", "timeout", "timed out", "unavailable", "connect", "resolve host", "offline", "socket", "deadline")
            .any { normalized.contains(it) } -> StartupRecoveryCategory.NETWORK_OR_TIMEOUT
        listOf("permission", "unauthenticated", "auth", "denied", "token", "session", "credential", "app check", "appcheck")
            .any { normalized.contains(it) } -> StartupRecoveryCategory.AUTH_OR_PERMISSION
        !hasActiveBusinessId || listOf("workspace", "business", "profile", "not found", "missing", "activebusiness")
            .any { normalized.contains(it) } -> StartupRecoveryCategory.WORKSPACE_MISSING
        listOf("database", "room", "sqlite", "storage", "config", "firebase", "corrupt", "migration")
            .any { normalized.contains(it) } -> StartupRecoveryCategory.CONFIGURATION_OR_STORAGE
        else -> StartupRecoveryCategory.UNKNOWN
    }

    return when (category) {
        StartupRecoveryCategory.NETWORK_OR_TIMEOUT -> StartupRecoveryGuidance(
            category = category,
            badgeLabel = if (isSwahili) "Tatizo la Mtandao" else "Connection Issue",
            title = if (isSwahili) "Imeshindwa Kuunganisha Kwenye Seva" else "Connection Timed Out",
            description = if (isSwahili) {
                "Hakikisha simu ina intaneti imara kisha ubonyeze Jaribu Tena ili kupakia biashara yako."
            } else {
                "Check that your device has a stable internet connection, then tap Retry Workspace Setup."
            },
            technicalDetail = cleanError
        )
        StartupRecoveryCategory.AUTH_OR_PERMISSION -> StartupRecoveryGuidance(
            category = category,
            badgeLabel = if (isSwahili) "Ruhusa / Akaunti" else "Session / Access",
            title = if (isSwahili) "Uthibitisho wa Akaunti Unahitajika" else "Account Verification Needed",
            description = if (isSwahili) {
                "Muda wa kikao umeisha au ruhusa haijakamilika. Jaribu tena au ingia upya kwenye akaunti yako."
            } else {
                "Your sign-in session or workspace access could not be verified. Retry or sign out and sign back in."
            },
            technicalDetail = cleanError
        )
        StartupRecoveryCategory.WORKSPACE_MISSING -> StartupRecoveryGuidance(
            category = category,
            badgeLabel = if (isSwahili) "Wasifu wa Biashara" else "Workspace Setup",
            title = if (isSwahili) "Biashara Haijapatikana" else "Workspace Initialization Needed",
            description = if (isSwahili) {
                "Akaunti yako bado haijaunganishwa na biashara inayotumika. Jaribu kupakia tena au tumia akaunti nyingine."
            } else {
                "No active business workspace is linked to this session yet. Retry setup or sign in with the invited account."
            },
            technicalDetail = cleanError
        )
        StartupRecoveryCategory.CONFIGURATION_OR_STORAGE -> StartupRecoveryGuidance(
            category = category,
            badgeLabel = if (isSwahili) "Hifadhi ya Ndani" else "Storage & Config",
            title = if (isSwahili) "Hitilafu ya Usanidi au Hifadhi" else "Local Storage or Config Error",
            description = if (isSwahili) {
                "Kulikuwa na tatizo la kusoma hifadhi ya ndani au usanidi wa app. Jaribu kuanzisha upya."
            } else {
                "The app encountered a local database or configuration issue while starting. Tap Retry to re-initialize."
            },
            technicalDetail = cleanError
        )
        StartupRecoveryCategory.UNKNOWN -> StartupRecoveryGuidance(
            category = category,
            badgeLabel = if (isSwahili) "Kosa Lisilotarajiwa" else "Setup Interrupted",
            title = if (isSwahili) "Kuanzisha Kazi Hakukukamilika" else "Workspace Initialization Needed",
            description = if (isSwahili) {
                "Kuanzisha nafasi yako ya kazi kumekatika. Kagua intaneti kisha jaribu tena."
            } else {
                "Workspace setup did not finish cleanly. Check your connection and retry, or sign out to switch accounts."
            },
            technicalDetail = cleanError
        )
    }
}


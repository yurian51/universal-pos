package space.altavox.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.remote.PosRepository
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole

/**
 * Handles offline mode toggling, queued offline sync replay, connectivity probing,
 * and workspace branch/language selection extracted from [PosViewModel].
 */
internal class PosOfflineSyncDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    private val appContext: Context,
    private val localState: MutableStateFlow<PosLocalState>,
    private val uiStateFlow: StateFlow<PosUiState>,
    private val userDisplayName: String,
    private val notifyFn: (String) -> Unit
) {

    fun toggleOfflineMode(enabled: Boolean) {
        localState.update {
            it.copy(
                isOfflineMode = enabled,
                snackbarMessage = if (enabled) "Switched to Offline Mode — sales queue locally" else "Online Mode active"
            )
        }
        if (!enabled) {
            syncOfflineQueueNow()
        }
    }

    fun syncOfflineQueueNow() {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (state.isOfflineMode) {
            notifyFn("Disable Offline Mode to sync queued transactions")
            return
        }
        scope.launch {
            localState.update { it.copy(isSyncingQueue = true, syncErrorMessage = null) }
            try {
                val actorName = state.activeMember?.displayName ?: userDisplayName
                val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
                val summary = repository.syncPendingOfflineSales(
                    business = biz,
                    cashierName = actorName,
                    cashierRole = actorRole
                )
                val expenseSync = repository.syncPendingOfflineExpenses(
                    business = biz,
                    actorName = actorName,
                    actorRole = actorRole
                )
                val imageSync = repository.catalogImageLifecycleRepository.syncPendingJobs(
                    business = biz,
                    forceImmediate = true
                )
                val transferSynced = repository.syncQueuedStockTransfers(
                    business = biz,
                    actorName = actorName,
                    actorRole = actorRole
                ).getOrDefault(0)
                val debtPaymentsSynced = repository.suiteRepo.syncPendingDebtPayments(
                    business = biz,
                    actorName = actorName,
                    actorRole = actorRole
                ).getOrDefault(0)
                val hasPartialIssues =
                    summary.failedCount > 0 ||
                        summary.reconciliationCount > 0 ||
                        expenseSync.failedCount > 0 ||
                        imageSync.failedRetryableCount > 0 ||
                        imageSync.failedPermanentCount > 0
                localState.update {
                    it.copy(
                        isSyncingQueue = false,
                        lastSyncSuccessEpochMs = System.currentTimeMillis(),
                        syncErrorMessage = if (hasPartialIssues) {
                            buildList {
                                if (summary.failedCount > 0) add("${summary.failedCount} sales failed")
                                if (summary.reconciliationCount > 0) add("${summary.reconciliationCount} need review")
                                if (expenseSync.failedCount > 0) add("${expenseSync.failedCount} expenses failed")
                                val imgFail = imageSync.failedRetryableCount + imageSync.failedPermanentCount
                                if (imgFail > 0) add("$imgFail images failed")
                            }.joinToString(", ")
                        } else null,
                        snackbarMessage = buildString {
                            append("Sync complete: ${summary.syncedCount} sales, ${expenseSync.syncedCount} expenses, ${imageSync.uploadedCount} images")
                            if (transferSynced > 0) append(", $transferSynced transfers")
                            if (debtPaymentsSynced > 0) append(", $debtPaymentsSynced debt payments")
                            append(" synced")
                            if (hasPartialIssues) {
                                append(" (${summary.failedCount} sales failed, ${summary.reconciliationCount} review, ")
                                append("${expenseSync.failedCount} expenses failed, ")
                                append("${imageSync.failedRetryableCount + imageSync.failedPermanentCount} images failed)")
                            }
                        }
                    )
                }
            } catch (err: Exception) {
                localState.update {
                    it.copy(
                        isSyncingQueue = false,
                        syncErrorMessage = err.message ?: "Synchronization failed",
                        snackbarMessage = err.message ?: "Synchronization failed"
                    )
                }
            }
        }
    }

    fun requeueOfflineSale(localId: String) {
        val businessId = uiStateFlow.value.activeBusiness?.id.orEmpty()
        if (businessId.isBlank()) {
            notifyFn("Select an active business before retrying an offline sale.")
            return
        }
        scope.launch {
            repository.requeueOfflineSale(localId, businessId)
                .onSuccess {
                    notifyFn("Transaction re-queued for sync")
                    if (!uiStateFlow.value.isOfflineMode) syncOfflineQueueNow()
                }
                .onFailure { notifyFn(it.message ?: "Failed to re-queue transaction") }
        }
    }

    fun dismissOfflineQueueItem(localId: String) {
        val businessId = uiStateFlow.value.activeBusiness?.id.orEmpty()
        if (businessId.isBlank()) {
            notifyFn("Select an active business before clearing an offline sale.")
            return
        }
        scope.launch {
            repository.dismissOfflineQueueItem(localId, businessId)
                .onSuccess { notifyFn("Offline queue entry cleared") }
                .onFailure { notifyFn(it.message ?: "Failed to clear offline entry") }
        }
    }

    fun retryOfflineExpense(localId: String) {
        val state = uiStateFlow.value
        val business = state.activeBusiness
        if (business == null) {
            notifyFn("Select an active business before retrying an expense.")
            return
        }
        if (!state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
            notifyFn("Permission denied: ACCESS_FINANCIALS required to retry expenses.")
            return
        }
        if (state.isOfflineMode) {
            notifyFn("Connect and switch to Online Mode before retrying an expense.")
            return
        }
        val actorName = state.activeMember?.displayName ?: userDisplayName
        val actorRole = state.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
        scope.launch {
            repository.retryOfflineExpense(business, localId, actorName, actorRole)
                .onSuccess { notifyFn("Offline expense synchronized") }
                .onFailure { notifyFn(it.message ?: "Failed to retry offline expense") }
        }
    }

    fun switchBranch(branchId: String) {
        val state = uiStateFlow.value
        val bizId = state.activeBusiness?.id ?: return
        localState.update { it.copy(activeBranchId = branchId) }
        scope.launch {
            repository.updateUserWorkspaceSelection(bizId, branchId, state.language)
        }
    }

    fun switchLanguage(lang: String) {
        val state = uiStateFlow.value
        MoneyFormatter.setLocaleTag(lang)
        localState.update { it.copy(language = lang) }
        val businessId = state.activeBusiness?.id ?: return
        val branchId = state.activeBranch?.id.orEmpty()
        scope.launch {
            PosPreferencesStore(appContext).setPreferredLanguage(lang)
            if (businessId.isNotBlank()) {
                repository.updateUserWorkspaceSelection(businessId, branchId, lang)
            }
        }
    }

    fun isDeviceNetworkConnected(): Boolean {
        if (uiStateFlow.value.isOfflineMode) return false
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

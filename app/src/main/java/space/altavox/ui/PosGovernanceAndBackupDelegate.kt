package space.altavox.ui

import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.altavox.data.backup.BackupEntityModule
import space.altavox.data.backup.WorkspaceBackupPreview
import space.altavox.data.remote.PosRepository
import space.altavox.domain.ai.AiOrchestrator
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole

/**
 * Handles backup/restore governance, device session revocation, staff status updates,
 * and platform super-admin broadcasts/diagnostics extracted from [PosViewModel].
 */
internal class PosGovernanceAndBackupDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    private val adminAiOrchestrator: AiOrchestrator,
    private val localState: MutableStateFlow<PosLocalState>,
    private val uiStateFlow: StateFlow<PosUiState>,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val switchBusinessFn: (String) -> Unit,
    private val notifyFn: (String) -> Unit
) {

    fun askAdminCopilot(question: String) {
        val state = uiStateFlow.value
        if (!state.isPlatformAdmin) {
            notifyFn("Verified platform administrator access is required")
            return
        }
        if (question.isBlank()) {
            localState.update { it.copy(adminCopilotError = "Enter a question to continue.") }
            return
        }
        val tenantContext = buildString {
            appendLine("tenantCount=${state.businesses.size}")
            appendLine("suspendedTenantCount=${state.businesses.count { it.isSuspended }}")
            appendLine("enterpriseErpUnlockedForAll=true")
            appendLine("setupCompletedCount=${state.businesses.count { it.initialSetupComplete }}")
        }
        localState.update {
            it.copy(isAdminCopilotBusy = true, adminCopilotResponse = "", adminCopilotError = null)
        }
        scope.launch {
            adminAiOrchestrator.askPlatformAdminCopilot(
                question = question,
                platformContext = tenantContext,
                language = state.language
            ).onSuccess { response ->
                localState.update {
                    it.copy(isAdminCopilotBusy = false, adminCopilotResponse = response)
                }
            }.onFailure { error ->
                val message = AiOrchestrator.toFriendlyUserNotice(error, state.language)
                localState.update { it.copy(isAdminCopilotBusy = false, adminCopilotError = message) }
                notifyFn(message)
            }
        }
    }

    fun updateTenantEntitlements(
        businessId: String,
        subscriptionTier: String,
        isSuspended: Boolean,
        enableHrPayroll: Boolean,
        enableAssets: Boolean,
        enableFleet: Boolean,
        enableProjects: Boolean,
        enableQuality: Boolean,
        enableManufacturingBom: Boolean
    ) {
        val state = uiStateFlow.value
        if (!state.isPlatformAdmin) {
            notifyFn("Verified platform administrator access is required")
            return
        }
        if (state.businesses.none { it.id == businessId }) {
            notifyFn("Workspace is not present in the verified tenant directory")
            return
        }
        scope.launch {
            repository.updatePlatformTenantEntitlements(
                businessId = businessId,
                subscriptionTier = subscriptionTier,
                isSuspended = isSuspended,
                enableHrPayroll = enableHrPayroll,
                enableAssets = enableAssets,
                enableFleet = enableFleet,
                enableProjects = enableProjects,
                enableQuality = enableQuality,
                enableManufacturingBom = enableManufacturingBom
            ).onSuccess { notifyFn("Tenant entitlements updated") }
                .onFailure { notifyFn(it.message ?: "Failed to update tenant entitlements") }
        }
    }

    fun quickToggleTenantSuspension(business: Business) {
        updateTenantEntitlements(
            businessId = business.id,
            subscriptionTier = business.subscriptionTier.trim().uppercase()
                .takeIf { it in setOf("FREE", "STANDARD", "ENTERPRISE") } ?: "ENTERPRISE",
            isSuspended = !business.isSuspended,
            enableHrPayroll = business.enableHrPayroll,
            enableAssets = business.enableAssets,
            enableFleet = business.enableFleet,
            enableProjects = business.enableProjects,
            enableQuality = business.enableQuality,
            enableManufacturingBom = business.enableManufacturingBom
        )
    }

    fun publishPlatformRelease(
        platformId: String,
        latestVersionCode: Long,
        latestVersionName: String,
        minSupportedVersionCode: Long,
        releaseChannel: String,
        releaseNotes: String,
        downloadUrl: String,
        playStoreUrl: String
    ) {
        val state = uiStateFlow.value
        if (!state.isPlatformAdmin) {
            notifyFn("Verified platform administrator access is required")
            return
        }
        scope.launch {
            repository.publishPlatformRelease(
                platformId = platformId,
                latestVersionCode = latestVersionCode,
                latestVersionName = latestVersionName,
                minSupportedVersionCode = minSupportedVersionCode,
                releaseChannel = releaseChannel,
                releaseNotes = releaseNotes,
                downloadUrl = downloadUrl,
                playStoreUrl = playStoreUrl
            ).onSuccess { notifyFn("Published release manifest for $platformId") }
                .onFailure { notifyFn(it.message ?: "Failed to publish release manifest") }
        }
    }

    fun logBackupExport(exportType: String, summary: String) {
        val state = uiStateFlow.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS) &&
            !state.hasPermission(PosPermission.ACCESS_FINANCIALS) &&
            !state.hasPermission(PosPermission.MANAGE_ACCOUNTING)
        ) {
            notifyFn("Permission denied: backup export audit requires financial or settings access")
            return
        }
        scope.launch {
            repository.recordBackupExport(business, exportType, summary)
                .onFailure { notifyFn(it.message ?: "Failed to record backup export") }
        }
    }

    fun restoreWorkspaceBackup(
        preview: WorkspaceBackupPreview,
        selectedModules: Set<BackupEntityModule>,
        onComplete: (Result<String>) -> Unit
    ) {
        val state = uiStateFlow.value
        val business = state.activeBusiness
        if (business == null) {
            onComplete(Result.failure(IllegalStateException("Select a workspace before restoring a backup.")))
            return
        }
        if (!state.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            onComplete(Result.failure(SecurityException("MANAGE_SETTINGS permission is required to restore workspace data.")))
            return
        }
        if (preview.businessId != business.id) {
            onComplete(Result.failure(IllegalArgumentException("This backup belongs to a different workspace.")))
            return
        }
        if (state.isInspectingExternalTenant) {
            onComplete(Result.failure(SecurityException("Workspace restore is unavailable while inspecting another tenant.")))
            return
        }
        if (selectedModules.isEmpty() || !preview.availableModules.containsAll(selectedModules)) {
            onComplete(Result.failure(IllegalArgumentException("Choose one or more modules available in this backup.")))
            return
        }
        val expenseIdsAlreadyPresent = if (BackupEntityModule.EXPENSES in selectedModules) {
            val existingIds = state.expenses.map { it.id }.toSet()
            preview.parsedSnapshot.expenses
                .filter { it.id.isNotBlank() && it.id in existingIds }
                .map { it.id }
        } else {
            emptyList()
        }
        if (expenseIdsAlreadyPresent.isNotEmpty()) {
            onComplete(
                Result.failure(
                    IllegalStateException(
                        "Expense restore would duplicate ${expenseIdsAlreadyPresent.size} existing record(s); " +
                            "the current ledger does not support safe in-place expense restore."
                    )
                )
            )
            return
        }
        scope.launch {
            var completedWrites = 0
            try {
                val actorName = state.activeMember?.displayName.orEmpty().ifBlank { userDisplayName }
                val actorRole = state.activeMember?.role.orEmpty().ifBlank {
                    if (business.ownerId == state.userProfile?.userId) PosRole.BUSINESS_OWNER.name else PosRole.CASHIER.name
                }
                val snapshot = preview.parsedSnapshot
                if (BackupEntityModule.PRODUCTS in selectedModules) {
                    snapshot.products.forEach { product ->
                        repository.saveProduct(business, product, actorName, actorRole).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.CUSTOMERS in selectedModules) {
                    snapshot.customers.forEach { customer ->
                        repository.saveCustomer(business, customer).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.SUPPLIERS in selectedModules) {
                    snapshot.suppliers.forEach { supplier ->
                        repository.saveSupplier(business, supplier).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.EXPENSES in selectedModules) {
                    snapshot.expenses.forEachIndexed { index, expense ->
                        repository.recordExpense(
                            business = business,
                            branchId = expense.branchId.ifBlank { state.activeBranch?.id.orEmpty() },
                            title = expense.title,
                            category = expense.category,
                            amountMinor = expense.amountMinor,
                            paymentMethod = expense.paymentMethod,
                            notes = expense.notes,
                            actorName = actorName,
                            actorRole = actorRole,
                            idempotencyKey = "workspace_backup_${preview.sha256Checksum}_${expense.id.ifBlank { index.toString() }}",
                            taxEnabled = expense.taxEnabled,
                            taxMinor = expense.taxMinor
                        ).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.BANK_ACCOUNTS in selectedModules) {
                    snapshot.bankAccounts.forEach { account ->
                        repository.suiteRepo.saveBankAccount(business, account).getOrThrow()
                        completedWrites++
                    }
                }
                if (BackupEntityModule.SETTINGS in selectedModules) {
                    val patch = snapshot.settings
                        ?: throw IllegalArgumentException("The selected backup does not contain business settings.")
                    repository.updateBusinessSettings(
                        business.copy(
                            taxRateBps = patch.taxRateBps,
                            receiptFooter = patch.receiptFooter,
                            allowNegativeStock = patch.allowNegativeStock,
                            requireMobileMoneyRef = patch.requireMobileMoneyRef
                        )
                    ).getOrThrow()
                    completedWrites++
                }
                onComplete(Result.success("Restored $completedWrites record(s) across ${selectedModules.size} selected module(s)."))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onComplete(
                    Result.failure(
                        IllegalStateException(
                            "Restore stopped after $completedWrites write(s); earlier changes remain applied. ${e.message}",
                            e
                        )
                    )
                )
            }
        }
    }

    fun updateDeviceSessionId(deviceSessionId: String) {
        val state = uiStateFlow.value
        val business = state.activeBusiness ?: return
        val cleanId = deviceSessionId.trim()
        if (cleanId.isBlank()) {
            notifyFn("Device session ID is required")
            return
        }
        scope.launch {
            repository.staffGovernanceRepo.registerOrHeartbeatDevice(
                business = business,
                deviceId = cleanId,
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120),
                osVersion = Build.VERSION.RELEASE.orEmpty().take(80),
                appVersion = "",
                userName = state.activeMember?.displayName.orEmpty(),
                branchId = state.activeBranch?.id.orEmpty()
            ).onSuccess { notifyFn("Device session registered") }
                .onFailure { notifyFn(it.message ?: "Failed to register device session") }
        }
    }

    fun revokeDevice(deviceId: String, reason: String) {
        setDeviceRevocation(deviceId, revoke = true, reason = reason)
    }

    fun restoreDevice(deviceId: String) {
        setDeviceRevocation(deviceId, revoke = false, reason = "")
    }

    private fun setDeviceRevocation(deviceId: String, revoke: Boolean, reason: String) {
        val state = uiStateFlow.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES) &&
            !state.hasPermission(PosPermission.MANAGE_SETTINGS)
        ) {
            notifyFn("Permission denied: device management permission required")
            return
        }
        scope.launch {
            repository.staffGovernanceRepo.setDeviceRevocation(business, deviceId, revoke, reason)
                .onSuccess {
                    notifyFn(if (revoke) "Device revoked" else "Device restored")
                }
                .onFailure { notifyFn(it.message ?: "Failed to update device") }
        }
    }

    fun toggleStaffMemberActive(member: BusinessMember) {
        val state = uiStateFlow.value
        val business = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notifyFn("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        if (member.userId == business.ownerId) {
            notifyFn("Workspace owner cannot be deactivated")
            return
        }
        scope.launch {
            repository.setStaffMemberActive(business, member.userId, !member.isActive)
                .onSuccess { notifyFn(if (member.isActive) "Staff member suspended" else "Staff member restored") }
                .onFailure { notifyFn(it.message ?: "Failed to update staff status") }
        }
    }

    fun deleteStaffMember(staffUid: String) {
        val state = uiStateFlow.value
        val biz = state.activeBusiness ?: return
        if (!state.hasPermission(PosPermission.MANAGE_EMPLOYEES)) {
            notifyFn("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        scope.launch {
            repository.deleteStaffMember(biz, staffUid)
                .onSuccess { notifyFn("Staff member removed from workspace") }
                .onFailure { notifyFn(it.message ?: "Failed to remove staff member") }
        }
    }

    fun returnToOwnWorkspace() {
        val current = uiStateFlow.value
        val ownBizId = current.businesses
            .firstOrNull { it.ownerId == currentUserId || currentUserId in it.memberUids }
            ?.id
            ?: current.personalBusinessId
        if (ownBizId.isBlank()) {
            notifyFn(if (current.language == "sw") "Biashara yako haikupatikana" else "Own workspace not found")
            return
        }
        switchBusinessFn(ownBizId)
    }

    fun inspectTenantDiagnostics(businessId: String) {
        if (!uiStateFlow.value.isPlatformAdmin) return
        scope.launch {
            localState.update { it.copy(inspectingDiagnosticsBusinessId = businessId) }
            val result = withContext(Dispatchers.IO) {
                repository.fetchPlatformTenantSnapshot(businessId)
            }
            result.onSuccess { summary ->
                localState.update { cur ->
                    cur.copy(
                        inspectingDiagnosticsBusinessId = null,
                        tenantDiagnostics = cur.tenantDiagnostics + (businessId to summary)
                    )
                }
            }.onFailure { err ->
                localState.update { it.copy(inspectingDiagnosticsBusinessId = null) }
                notifyFn(err.message ?: "Failed to inspect tenant telemetry")
            }
        }
    }

    fun publishGlobalAnnouncement(
        title: String,
        message: String,
        swahiliTitle: String = "",
        swahiliMessage: String = "",
        severity: String,
        targetRoute: String
    ) {
        if (!uiStateFlow.value.isPlatformAdmin) {
            notifyFn("Platform super-admin privileges required")
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                repository.publishGlobalAnnouncement(
                    title = title,
                    message = message,
                    swahiliTitle = swahiliTitle,
                    swahiliMessage = swahiliMessage,
                    severity = severity,
                    targetRoute = targetRoute
                )
            }
            result.onSuccess {
                notifyFn(if (localState.value.language == "sw") "Tangazo limechapishwa kwa watumiaji wote" else "Global announcement published to all workspaces")
            }.onFailure { err ->
                notifyFn(err.message ?: "Failed to publish announcement")
            }
        }
    }

    fun toggleGlobalAnnouncementStatus(announcementId: String, currentStatus: String) {
        if (!uiStateFlow.value.isPlatformAdmin) return
        val nextStatus = if (currentStatus == "PUBLISHED") "ARCHIVED" else "PUBLISHED"
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.updateGlobalAnnouncementStatus(announcementId, nextStatus)
            }.onSuccess {
                notifyFn("Announcement marked $nextStatus")
            }.onFailure { err ->
                notifyFn(err.message ?: "Failed to update announcement status")
            }
        }
    }

    fun deleteGlobalAnnouncement(announcementId: String) {
        if (!uiStateFlow.value.isPlatformAdmin) return
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.deleteGlobalAnnouncement(announcementId)
            }.onSuccess {
                notifyFn("Announcement deleted")
            }.onFailure { err ->
                notifyFn(err.message ?: "Failed to delete announcement")
            }
        }
    }

    fun markGlobalAnnouncementRead(announcementId: String) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.markGlobalAnnouncementRead(announcementId)
            }
        }
    }
}

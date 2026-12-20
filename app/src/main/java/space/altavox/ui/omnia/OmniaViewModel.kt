package space.altavox.ui.omnia

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.local.OmniaActionExecutionEntity
import space.altavox.data.local.OmniaApprovalRequestEntity
import space.altavox.data.local.OmniaRecordAnnotationEntity
import space.altavox.data.local.OmniaRecordVersionEntity
import space.altavox.data.omnia.OmniaRepository
import space.altavox.domain.omnia.OmniaActionContext
import space.altavox.domain.omnia.OmniaActionDefinition
import space.altavox.domain.omnia.OmniaActionPolicyConfig
import space.altavox.domain.omnia.UniversalActionRegistry
import space.altavox.domain.omnia.OmniaActionState
import space.altavox.domain.omnia.OmniaBulkExecutionSummary
import space.altavox.domain.omnia.OmniaBulkPreview
import space.altavox.domain.omnia.OmniaEntityType
import space.altavox.domain.omnia.OmniaRecordAnnotation
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.domain.omnia.OmniaResolvedAction
import space.altavox.domain.security.HashChainVerificationResult
import javax.inject.Inject

data class OmniaMenuRequest(
    val record: OmniaRecordRef,
    val localHandlers: Map<String, () -> Unit> = emptyMap()
)

data class OmniaInspectorRequest(
    val record: OmniaRecordRef,
    val initialTab: Int = 0
)

data class OmniaConfirmRequest(
    val resolved: OmniaResolvedAction,
    val record: OmniaRecordRef,
    val localHandlers: Map<String, () -> Unit> = emptyMap(),
    val pendingPayload: Map<String, String> = emptyMap()
)

data class OmniaNoteTagRequest(
    val record: OmniaRecordRef,
    val mode: NoteTagMode
)

enum class NoteTagMode { NOTE, TAGS }

data class OmniaUiState(
    val businessId: String = "",
    val executions: List<OmniaActionExecutionEntity> = emptyList(),
    val recentVersions: List<OmniaRecordVersionEntity> = emptyList(),
    val approvals: List<OmniaApprovalRequestEntity> = emptyList(),
    val policies: Map<String, OmniaActionPolicyConfig> = emptyMap(),
    val annotationEntities: List<OmniaRecordAnnotationEntity> = emptyList(),
    val annotationsMap: Map<String, OmniaRecordAnnotation> = emptyMap(),
    val hashVerification: HashChainVerificationResult? = null,
    val isVerifyingChain: Boolean = false,
    val activeMenu: OmniaMenuRequest? = null,
    val activeInspector: OmniaInspectorRequest? = null,
    val activeConfirm: OmniaConfirmRequest? = null,
    val activeQuickEdit: OmniaRecordRef? = null,
    val activeStockAdjust: OmniaRecordRef? = null,
    val activeTransfer: OmniaRecordRef? = null,
    val activeDebtPayment: OmniaRecordRef? = null,
    val activeQrRecord: OmniaRecordRef? = null,
    val activeNoteTag: OmniaNoteTagRequest? = null,
    val activeBulkPreview: OmniaBulkPreview? = null,
    val lastBulkSummary: OmniaBulkExecutionSummary? = null,
    val bulkSelection: Map<String, OmniaRecordRef> = emptyMap(),
    val recentActionIds: List<String> = emptyList(),
    val lastUndoableExecutionId: String? = null,
    val isExecuting: Boolean = false
) {
    val pendingApprovalCount: Int
        get() = approvals.count { it.status == OmniaRepository.APPROVAL_PENDING }

    val failedExecutionCount: Int
        get() = executions.count {
            it.state == OmniaActionState.FAILED.name || it.state == OmniaActionState.REQUIRES_RETRY.name
        }

    val isBulkMode: Boolean get() = bulkSelection.isNotEmpty()
}

private data class OmniaOverlayState(
    val hashVerification: HashChainVerificationResult? = null,
    val isVerifyingChain: Boolean = false,
    val activeMenu: OmniaMenuRequest? = null,
    val activeInspector: OmniaInspectorRequest? = null,
    val activeConfirm: OmniaConfirmRequest? = null,
    val activeQuickEdit: OmniaRecordRef? = null,
    val activeStockAdjust: OmniaRecordRef? = null,
    val activeTransfer: OmniaRecordRef? = null,
    val activeDebtPayment: OmniaRecordRef? = null,
    val activeQrRecord: OmniaRecordRef? = null,
    val activeNoteTag: OmniaNoteTagRequest? = null,
    val activeBulkPreview: OmniaBulkPreview? = null,
    val lastBulkSummary: OmniaBulkExecutionSummary? = null,
    val bulkSelection: Map<String, OmniaRecordRef> = emptyMap(),
    val recentActionIds: List<String> = emptyList(),
    val lastUndoableExecutionId: String? = null,
    val isExecuting: Boolean = false
)

private data class OmniaPersistedState(
    val executions: List<OmniaActionExecutionEntity> = emptyList(),
    val recentVersions: List<OmniaRecordVersionEntity> = emptyList(),
    val approvals: List<OmniaApprovalRequestEntity> = emptyList(),
    val policies: Map<String, OmniaActionPolicyConfig> = emptyMap(),
    val annotationEntities: List<OmniaRecordAnnotationEntity> = emptyList(),
    val annotationsMap: Map<String, OmniaRecordAnnotation> = emptyMap()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OmniaViewModel @Inject constructor(
    val repository: OmniaRepository,
    val registry: UniversalActionRegistry
) : ViewModel() {

    private val activeBusinessId = MutableStateFlow("")
    private val overlay = MutableStateFlow(OmniaOverlayState())

    private val persistedFlow: Flow<OmniaPersistedState> = activeBusinessId.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(OmniaPersistedState())
        } else {
            combine(
                repository.observeExecutions(bizId).catch { emit(emptyList()) },
                repository.observeRecentVersions(bizId).catch { emit(emptyList()) },
                repository.observeApprovals(bizId).catch { emit(emptyList()) },
                repository.observePolicies(bizId).catch { emit(emptyMap()) },
                repository.observeAnnotations(bizId).catch { emit(emptyList()) },
                repository.observeAnnotationsMap(bizId).catch { emit(emptyMap()) }
            ) { arr ->
                @Suppress("UNCHECKED_CAST")
                OmniaPersistedState(
                    executions = arr[0] as List<OmniaActionExecutionEntity>,
                    recentVersions = arr[1] as List<OmniaRecordVersionEntity>,
                    approvals = arr[2] as List<OmniaApprovalRequestEntity>,
                    policies = arr[3] as Map<String, OmniaActionPolicyConfig>,
                    annotationEntities = arr[4] as List<OmniaRecordAnnotationEntity>,
                    annotationsMap = arr[5] as Map<String, OmniaRecordAnnotation>
                )
            }
        }
    }

    val uiState: StateFlow<OmniaUiState> = combine(
        activeBusinessId,
        persistedFlow,
        overlay
    ) { bizId, persisted, ov ->
        OmniaUiState(
            businessId = bizId,
            executions = persisted.executions,
            recentVersions = persisted.recentVersions,
            approvals = persisted.approvals,
            policies = persisted.policies,
            annotationEntities = persisted.annotationEntities,
            annotationsMap = persisted.annotationsMap,
            hashVerification = ov.hashVerification,
            isVerifyingChain = ov.isVerifyingChain,
            activeMenu = ov.activeMenu,
            activeInspector = ov.activeInspector,
            activeConfirm = ov.activeConfirm,
            activeQuickEdit = ov.activeQuickEdit,
            activeStockAdjust = ov.activeStockAdjust,
            activeTransfer = ov.activeTransfer,
            activeDebtPayment = ov.activeDebtPayment,
            activeQrRecord = ov.activeQrRecord,
            activeNoteTag = ov.activeNoteTag,
            activeBulkPreview = ov.activeBulkPreview,
            lastBulkSummary = ov.lastBulkSummary,
            bulkSelection = ov.bulkSelection,
            recentActionIds = ov.recentActionIds,
            lastUndoableExecutionId = ov.lastUndoableExecutionId,
            isExecuting = ov.isExecuting
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), OmniaUiState())

    fun bindBusiness(businessId: String) {
        if (activeBusinessId.value != businessId) {
            activeBusinessId.value = businessId
            overlay.update {
                OmniaOverlayState()
            }
        }
    }

    fun observeRecordVersions(entityType: OmniaEntityType, entityId: String): Flow<List<OmniaRecordVersionEntity>> {
        val bizId = activeBusinessId.value
        if (bizId.isBlank()) return flowOf(emptyList())
        return repository.observeVersionsForRecord(bizId, entityType, entityId).catch { emit(emptyList()) }
    }

    fun observeRecordExecutions(entityType: OmniaEntityType, entityId: String): Flow<List<OmniaActionExecutionEntity>> {
        val bizId = activeBusinessId.value
        if (bizId.isBlank()) return flowOf(emptyList())
        return repository.observeExecutionsForRecord(bizId, entityType, entityId).catch { emit(emptyList()) }
    }

    fun openMenu(record: OmniaRecordRef, localHandlers: Map<String, () -> Unit> = emptyMap()) {
        overlay.update { it.copy(activeMenu = OmniaMenuRequest(record, localHandlers)) }
    }

    fun dismissMenu() = overlay.update { it.copy(activeMenu = null) }

    fun openInspector(record: OmniaRecordRef, initialTab: Int = 0) {
        overlay.update { it.copy(activeMenu = null, activeInspector = OmniaInspectorRequest(record, initialTab)) }
    }

    fun dismissInspector() = overlay.update { it.copy(activeInspector = null) }

    fun openConfirm(request: OmniaConfirmRequest) {
        overlay.update { it.copy(activeMenu = null, activeConfirm = request) }
    }

    fun dismissConfirm() = overlay.update { it.copy(activeConfirm = null) }

    fun openQuickEdit(record: OmniaRecordRef) = overlay.update { it.copy(activeMenu = null, activeQuickEdit = record) }
    fun dismissQuickEdit() = overlay.update { it.copy(activeQuickEdit = null) }

    fun openStockAdjust(record: OmniaRecordRef) = overlay.update { it.copy(activeMenu = null, activeStockAdjust = record) }
    fun dismissStockAdjust() = overlay.update { it.copy(activeStockAdjust = null) }

    fun openTransfer(record: OmniaRecordRef) = overlay.update { it.copy(activeMenu = null, activeTransfer = record) }
    fun dismissTransfer() = overlay.update { it.copy(activeTransfer = null) }

    fun openDebtPayment(record: OmniaRecordRef) = overlay.update { it.copy(activeMenu = null, activeDebtPayment = record) }
    fun dismissDebtPayment() = overlay.update { it.copy(activeDebtPayment = null) }

    fun openQr(record: OmniaRecordRef) = overlay.update { it.copy(activeMenu = null, activeQrRecord = record) }
    fun dismissQr() = overlay.update { it.copy(activeQrRecord = null) }

    fun openNoteTag(record: OmniaRecordRef, mode: NoteTagMode) =
        overlay.update { it.copy(activeMenu = null, activeNoteTag = OmniaNoteTagRequest(record, mode)) }
    fun dismissNoteTag() = overlay.update { it.copy(activeNoteTag = null) }

    fun openBulkPreview(preview: OmniaBulkPreview) = overlay.update { it.copy(activeBulkPreview = preview) }
    fun dismissBulkPreview() = overlay.update { it.copy(activeBulkPreview = null) }

    fun setBulkSummary(summary: OmniaBulkExecutionSummary?) = overlay.update { it.copy(lastBulkSummary = summary) }

    fun toggleBulkSelect(record: OmniaRecordRef) {
        overlay.update { cur ->
            val key = record.compositeKey
            val next = cur.bulkSelection.toMutableMap()
            if (key in next) next.remove(key) else next[key] = record
            cur.copy(bulkSelection = next)
        }
    }

    fun clearBulkSelection() = overlay.update { it.copy(bulkSelection = emptyMap()) }

    fun markActionUsed(actionId: String, undoableExecutionId: String? = null) {
        overlay.update { cur ->
            val updatedRecent = (listOf(actionId) + cur.recentActionIds.filterNot { it == actionId }).take(8)
            cur.copy(
                recentActionIds = updatedRecent,
                lastUndoableExecutionId = undoableExecutionId ?: cur.lastUndoableExecutionId
            )
        }
    }

    fun setExecuting(running: Boolean) = overlay.update { it.copy(isExecuting = running) }

    fun verifyHashChain() {
        val bizId = activeBusinessId.value
        if (bizId.isBlank()) return
        viewModelScope.launch {
            overlay.update { it.copy(isVerifyingChain = true) }
            val result = runCatching { repository.verifyExecutionChain(bizId) }.getOrNull()
            overlay.update { it.copy(isVerifyingChain = false, hashVerification = result) }
        }
    }

    fun savePolicy(config: OmniaActionPolicyConfig, actorUid: String) {
        val bizId = activeBusinessId.value
        if (bizId.isBlank()) return
        viewModelScope.launch { repository.savePolicy(bizId, config, actorUid) }
    }

    fun resetPolicies() {
        val bizId = activeBusinessId.value
        if (bizId.isBlank()) return
        viewModelScope.launch { repository.resetPolicies(bizId) }
    }

    fun hasActiveOverlay(): Boolean {
        val ov = overlay.value
        return ov.activeMenu != null || ov.activeInspector != null || ov.activeConfirm != null ||
            ov.activeQuickEdit != null || ov.activeStockAdjust != null || ov.activeTransfer != null ||
            ov.activeDebtPayment != null || ov.activeQrRecord != null || ov.activeNoteTag != null ||
            ov.activeBulkPreview != null || ov.lastBulkSummary != null
    }

    fun dismissTopOverlay() {
        overlay.update { ov ->
            when {
                ov.activeConfirm != null -> ov.copy(activeConfirm = null)
                ov.activeBulkPreview != null -> ov.copy(activeBulkPreview = null)
                ov.lastBulkSummary != null -> ov.copy(lastBulkSummary = null)
                ov.activeQuickEdit != null -> ov.copy(activeQuickEdit = null)
                ov.activeStockAdjust != null -> ov.copy(activeStockAdjust = null)
                ov.activeTransfer != null -> ov.copy(activeTransfer = null)
                ov.activeDebtPayment != null -> ov.copy(activeDebtPayment = null)
                ov.activeNoteTag != null -> ov.copy(activeNoteTag = null)
                ov.activeQrRecord != null -> ov.copy(activeQrRecord = null)
                ov.activeInspector != null -> ov.copy(activeInspector = null)
                ov.activeMenu != null -> ov.copy(activeMenu = null)
                else -> ov
            }
        }
    }

    fun bulkActionsFor(records: List<OmniaRecordRef>): List<OmniaActionDefinition> {
        if (records.isEmpty()) return emptyList()
        val types = records.map { it.entityType }.toSet()
        return registry.allActions().filter { def ->
            def.supportsBulk && types.all { it in def.entityTypes }
        }
    }

    fun buildContext(
        posState: space.altavox.ui.PosUiState,
        hasInternet: Boolean,
        hideAmounts: Boolean,
        record: OmniaRecordRef? = null,
        duplicateHintCount: Int = 0
    ): OmniaActionContext {
        val biz = posState.activeBusiness
        val uid = posState.userProfile?.userId.orEmpty()
        val name = posState.activeMember?.displayName?.ifBlank { null }
            ?: posState.userProfile?.displayName?.ifBlank { null }
            ?: uid
        return OmniaActionContext(
            businessId = biz?.id.orEmpty(),
            branchId = posState.activeBranch?.id.orEmpty(),
            actorUid = uid,
            actorName = name,
            actorRoleRaw = posState.activeMember?.role
                ?: if (biz != null && biz.ownerId == uid) "BUSINESS_OWNER" else "",
            isOwner = biz != null && uid.isNotBlank() && biz.ownerId == uid,
            isPlatformAdmin = posState.isPlatformAdmin,
            member = posState.activeMember,
            isOfflineMode = posState.isOfflineMode,
            hasInternet = hasInternet,
            currency = biz?.currency ?: "TZS",
            language = posState.language,
            hideAmounts = hideAmounts,
            policyOverrides = uiState.value.policies,
            annotation = record?.let { uiState.value.annotationsMap[it.compositeKey] },
            duplicateHintCount = duplicateHintCount
        )
    }
}

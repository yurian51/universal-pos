package space.altavox.ui.screens.fimipay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import space.altavox.data.fimipay.FimiPayRepository
import space.altavox.data.local.FimiPayAuditLogEntity
import space.altavox.data.local.FimiPayConfigEntity
import space.altavox.data.local.FimiPayRefundEntity
import space.altavox.data.local.FimiPaySettlementEntity
import space.altavox.data.local.FimiPayTransactionEntity
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayChannel
import space.altavox.domain.finance.fimipay.FimiPayDashboardSummary
import space.altavox.domain.finance.fimipay.FimiPayInitiationRequest
import space.altavox.domain.finance.fimipay.FimiPayPurpose
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.nativebridge.services.FimiPaySyncScheduler
import java.util.UUID
import javax.inject.Inject

data class FimiPayUiState(
    val businessId: String = "",
    val config: FimiPayConfigEntity? = null,
    val transactions: List<FimiPayTransactionEntity> = emptyList(),
    val refunds: List<FimiPayRefundEntity> = emptyList(),
    val settlements: List<FimiPaySettlementEntity> = emptyList(),
    val auditLogs: List<FimiPayAuditLogEntity> = emptyList(),
    val summary: FimiPayDashboardSummary = FimiPayDashboardSummary(),
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val exportedCsv: String? = null,
    val auditCheckResult: HashChainVerificationResult? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FimiPayViewModel @Inject constructor(
    private val repository: FimiPayRepository,
    private val syncScheduler: FimiPaySyncScheduler
) : ViewModel() {

    private val activeBusinessId = MutableStateFlow("")
    private data class Ephemeral(
        val isBusy: Boolean = false,
        val statusMessage: String? = null,
        val errorMessage: String? = null,
        val exportedCsv: String? = null,
        val auditCheckResult: HashChainVerificationResult? = null
    )
    private val ephemeral = MutableStateFlow(Ephemeral())

    val uiState: StateFlow<FimiPayUiState> = activeBusinessId
        .flatMapLatest { bizId ->
            if (bizId.isBlank()) {
                flowOf(FimiPayUiState())
            } else {
                combine(
                    repository.observeConfig(bizId),
                    repository.observeTransactions(bizId),
                    repository.observeRefunds(bizId),
                    repository.observeSettlements(bizId),
                    repository.observeAuditLogs(bizId),
                    repository.observeDashboardSummary(bizId),
                    ephemeral
                ) { values ->
                    @Suppress("UNCHECKED_CAST")
                    val config = values[0] as FimiPayConfigEntity?
                    @Suppress("UNCHECKED_CAST")
                    val txs = values[1] as List<FimiPayTransactionEntity>
                    @Suppress("UNCHECKED_CAST")
                    val refunds = values[2] as List<FimiPayRefundEntity>
                    @Suppress("UNCHECKED_CAST")
                    val settlements = values[3] as List<FimiPaySettlementEntity>
                    @Suppress("UNCHECKED_CAST")
                    val audits = values[4] as List<FimiPayAuditLogEntity>
                    val summary = values[5] as FimiPayDashboardSummary
                    val eph = values[6] as Ephemeral
                    FimiPayUiState(
                        businessId = bizId,
                        config = config,
                        transactions = txs,
                        refunds = refunds,
                        settlements = settlements,
                        auditLogs = audits,
                        summary = summary,
                        isBusy = eph.isBusy,
                        statusMessage = eph.statusMessage,
                        errorMessage = eph.errorMessage,
                        exportedCsv = eph.exportedCsv,
                        auditCheckResult = eph.auditCheckResult
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FimiPayUiState())

    fun bindBusiness(businessId: String) {
        val clean = businessId.trim()
        if (clean.isBlank() || clean == activeBusinessId.value) return
        activeBusinessId.value = clean
        syncScheduler.schedulePeriodicVerification(clean)
    }

    fun clearBanner() {
        ephemeral.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun clearExportedCsv() {
        ephemeral.update { it.copy(exportedCsv = null) }
    }

    fun saveConfig(
        enabled: Boolean,
        environment: String,
        backendBaseUrl: String,
        merchantDisplayName: String,
        defaultCurrency: String,
        capabilities: FimiPayCapabilityMatrix,
        newSecretKey: String? = null,
        newWebhookSecret: String? = null,
        actorUid: String,
        actorRole: String
    ) {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            ephemeral.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = runCatching {
                repository.saveLocalAndSyncConfig(
                    businessId = bizId,
                    enabled = enabled,
                    environment = environment,
                    backendBaseUrl = backendBaseUrl,
                    merchantDisplayName = merchantDisplayName,
                    defaultCurrency = defaultCurrency,
                    capabilities = capabilities,
                    newSecretKey = newSecretKey,
                    newWebhookSecret = newWebhookSecret,
                    actorUid = actorUid,
                    actorRole = actorRole
                )
            }
            ephemeral.update {
                res.fold(
                    onSuccess = { out -> it.copy(isBusy = false, statusMessage = out.message) },
                    onFailure = { err -> it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Failed to save config") }
                )
            }
        }
    }

    fun testConnection(actorUid: String, actorRole: String) {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            ephemeral.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = repository.testConnection(bizId, actorUid, actorRole)
            ephemeral.update {
                if (res.ok) it.copy(isBusy = false, statusMessage = res.message)
                else it.copy(isBusy = false, errorMessage = res.message)
            }
        }
    }

    fun initiatePayment(
        branchId: String,
        purpose: FimiPayPurpose,
        channel: FimiPayChannel,
        amountMinor: Long,
        currency: String,
        customerPhone: String,
        customerName: String,
        description: String,
        saleId: String? = null,
        customerId: String? = null,
        actorUid: String,
        actorRole: String,
        onResult: ((FimiPayTransactionEntity?) -> Unit)? = null
    ) {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            ephemeral.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = runCatching {
                repository.initiatePayment(
                    request = FimiPayInitiationRequest(
                        businessId = bizId,
                        branchId = branchId,
                        idempotencyKey = "fp_${UUID.randomUUID()}",
                        purpose = purpose,
                        channel = channel,
                        amountMinor = amountMinor,
                        currency = currency,
                        customerId = customerId,
                        customerName = customerName.ifBlank { null },
                        customerPhone = customerPhone.ifBlank { null },
                        saleId = saleId,
                        description = description.ifBlank { "Universal POS payment" }
                    ),
                    actorUid = actorUid,
                    actorRole = actorRole
                )
            }
            res.fold(
                onSuccess = { out ->
                    syncScheduler.enqueueImmediateVerification(bizId)
                    ephemeral.update {
                        it.copy(
                            isBusy = false,
                            statusMessage = if (out.ok) out.message else null,
                            errorMessage = if (!out.ok) out.message else null
                        )
                    }
                    onResult?.invoke(out.data)
                },
                onFailure = { err ->
                    ephemeral.update { it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Initiation failed") }
                    onResult?.invoke(null)
                }
            )
        }
    }

    fun verifyTransaction(txId: String, actorUid: String, actorRole: String) {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            ephemeral.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = repository.verifyTransactionStatus(bizId, txId, actorUid, actorRole)
            ephemeral.update {
                if (res.ok) it.copy(isBusy = false, statusMessage = res.message)
                else it.copy(isBusy = false, errorMessage = res.message)
            }
        }
    }

    fun submitManualRefund(
        txId: String,
        amountMinor: Long,
        reason: String,
        evidenceReference: String,
        approveNow: Boolean,
        actorUid: String,
        actorRole: String
    ) {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            ephemeral.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = runCatching {
                repository.requestAndOptionalApproveManualRefund(
                    businessId = bizId,
                    txId = txId,
                    amountMinor = amountMinor,
                    reason = reason,
                    evidenceReference = evidenceReference,
                    approveNow = approveNow,
                    actorUid = actorUid,
                    actorRole = actorRole
                )
            }
            ephemeral.update {
                res.fold(
                    onSuccess = { out ->
                        if (out.ok) it.copy(isBusy = false, statusMessage = out.message)
                        else it.copy(isBusy = false, errorMessage = out.message)
                    },
                    onFailure = { err -> it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Refund error") }
                )
            }
        }
    }

    fun recordSettlement(
        reference: String,
        grossMinor: Long,
        feesMinor: Long,
        currency: String,
        bankHint: String,
        actorUid: String,
        actorRole: String
    ) {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            ephemeral.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val res = runCatching {
                repository.recordSettlement(bizId, reference, grossMinor, feesMinor, currency, bankHint, actorUid, actorRole)
            }
            ephemeral.update {
                res.fold(
                    onSuccess = { out -> it.copy(isBusy = false, statusMessage = out.message) },
                    onFailure = { err -> it.copy(isBusy = false, errorMessage = err.localizedMessage ?: "Settlement error") }
                )
            }
        }
    }

    fun verifyAuditChain() {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            val result = repository.verifyAuditChain(bizId)
            ephemeral.update { it.copy(auditCheckResult = result, statusMessage = result.summary) }
        }
    }

    fun exportCsv() {
        val bizId = activeBusinessId.value.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            val csv = repository.exportTransactionsCsv(bizId)
            ephemeral.update { it.copy(exportedCsv = csv, statusMessage = "CSV snapshot prepared (${csv.lines().size - 2} rows).") }
        }
    }
}

package space.altavox.data.fimipay

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.FimiPayAttemptEntity
import space.altavox.data.local.FimiPayAuditLogEntity
import space.altavox.data.local.FimiPayConfigEntity
import space.altavox.data.local.FimiPayDao
import space.altavox.data.local.FimiPayRefundEntity
import space.altavox.data.local.FimiPaySettlementEntity
import space.altavox.data.local.FimiPayTransactionEntity
import space.altavox.data.local.FimiPayWebhookEventEntity
import space.altavox.domain.finance.BuiltJournalPayload
import space.altavox.domain.finance.fimipay.FimiPayAccountingAdapter
import space.altavox.domain.finance.fimipay.FimiPayCapabilityMatrix
import space.altavox.domain.finance.fimipay.FimiPayDashboardSummary
import space.altavox.domain.finance.fimipay.FimiPayInitiationRequest
import space.altavox.domain.finance.fimipay.FimiPayPurpose
import space.altavox.domain.finance.fimipay.FimiPayStateMachine
import space.altavox.domain.finance.fimipay.FimiPayTransactionStatus
import space.altavox.domain.security.AuditHashChain
import space.altavox.domain.security.HashChainVerificationResult
import space.altavox.domain.security.HashChainedAuditEntry
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class FimiPayOperationResult<T>(
    val ok: Boolean,
    val data: T? = null,
    val message: String,
    val journalPayload: BuiltJournalPayload? = null
)

@Singleton
class FimiPayRepository @Inject constructor(
    private val dao: FimiPayDao,
    private val backendClient: FimiPayBackendClient
) {
    companion object {
        fun createStandalone(context: Context): FimiPayRepository {
            val db = AppDatabase.getInstance(context.applicationContext)
            return FimiPayRepository(db.fimiPayDao(), FimiPayBackendClient())
        }
    }

    fun observeConfig(businessId: String): Flow<FimiPayConfigEntity?> = dao.observeConfig(businessId)

    fun observeTransactions(businessId: String): Flow<List<FimiPayTransactionEntity>> =
        dao.observeTransactions(businessId)

    fun observeRefunds(businessId: String): Flow<List<FimiPayRefundEntity>> =
        dao.observeRefunds(businessId)

    fun observeSettlements(businessId: String): Flow<List<FimiPaySettlementEntity>> =
        dao.observeSettlements(businessId)

    fun observeAuditLogs(businessId: String): Flow<List<FimiPayAuditLogEntity>> =
        dao.observeAuditLogs(businessId)

    fun observeDashboardSummary(businessId: String): Flow<FimiPayDashboardSummary> =
        dao.observeTransactions(businessId, 500).map { txs ->
            computeSummary(txs, dao.getSettlements(businessId))
        }

    suspend fun computeReconciliationSummary(businessId: String): FimiPayDashboardSummary =
        computeSummary(dao.getTransactions(businessId, 500), dao.getSettlements(businessId))

    private fun computeSummary(
        txs: List<FimiPayTransactionEntity>,
        settlements: List<FimiPaySettlementEntity>
    ): FimiPayDashboardSummary {
        val collected = txs.filter {
            val st = FimiPayTransactionStatus.fromWire(it.status)
            st.isConfirmedPaid
        }.sumOf { it.amountMinor }
        val fees = txs.sumOf { it.feeMinor }
        val refunded = txs.sumOf { it.refundedMinor }
        val settledGross = settlements.filter { it.status == "SETTLED" }.sumOf { it.grossAmountMinor }
        return FimiPayDashboardSummary(
            collectedMinor = collected,
            feesMinor = fees,
            refundedMinor = refunded,
            settledGrossMinor = settledGross,
            clearingBalanceMinor = collected - fees - refunded - settledGross,
            succeededCount = txs.count { FimiPayTransactionStatus.fromWire(it.status) == FimiPayTransactionStatus.SUCCEEDED },
            pendingCount = txs.count { FimiPayTransactionStatus.fromWire(it.status).needsPolling },
            failedCount = txs.count {
                val st = FimiPayTransactionStatus.fromWire(it.status)
                st == FimiPayTransactionStatus.FAILED || st == FimiPayTransactionStatus.CANCELLED || st == FimiPayTransactionStatus.EXPIRED
            },
            reviewCount = txs.count { FimiPayTransactionStatus.fromWire(it.status) == FimiPayTransactionStatus.REQUIRES_REVIEW }
        )
    }

    suspend fun saveLocalAndSyncConfig(
        businessId: String,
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
    ): FimiPayOperationResult<FimiPayConfigEntity> {
        val cleanedUrl = backendBaseUrl.trim().trimEnd('/')
        val existing = dao.getConfig(businessId)
        var entity = FimiPayConfigEntity(
            businessId = businessId,
            enabled = enabled,
            environment = environment,
            backendBaseUrl = cleanedUrl,
            merchantDisplayName = merchantDisplayName.trim(),
            defaultCurrency = defaultCurrency.trim().uppercase().ifBlank { "TZS" },
            hasSecretKeyOnBackend = existing?.hasSecretKeyOnBackend ?: false,
            maskedSecretKey = existing?.maskedSecretKey.orEmpty(),
            hasWebhookSecretOnBackend = existing?.hasWebhookSecretOnBackend ?: false,
            mobileMoneyPushEnabled = capabilities.mobileMoneyPushEnabled,
            hostedCheckoutEnabled = capabilities.hostedCheckoutEnabled,
            paymentLinksEnabled = capabilities.paymentLinksEnabled,
            bankTransferEnabled = capabilities.bankTransferEnabled,
            cardEnabled = capabilities.cardEnabled,
            refundEnabled = capabilities.refundEnabled,
            payoutEnabled = capabilities.payoutEnabled,
            settlementReportingEnabled = capabilities.settlementReportingEnabled,
            lastConnectionTestEpochMs = existing?.lastConnectionTestEpochMs ?: 0L,
            lastConnectionTestOk = existing?.lastConnectionTestOk ?: false,
            lastError = "",
            updatedEpochMs = System.currentTimeMillis()
        )
        var message = "Saved local FimiPay configuration."
        if (cleanedUrl.isNotBlank()) {
            val remote = backendClient.saveConfig(
                baseUrl = cleanedUrl,
                businessId = businessId,
                enabled = enabled,
                environment = environment,
                merchantDisplayName = merchantDisplayName,
                defaultCurrency = defaultCurrency,
                capabilities = capabilities,
                newSecretKey = newSecretKey,
                newWebhookSecret = newWebhookSecret
            )
            if (remote.ok && remote.data != null) {
                val r = remote.data
                entity = entity.copy(
                    hasSecretKeyOnBackend = r.hasSecretKey,
                    maskedSecretKey = r.maskedSecretKey,
                    hasWebhookSecretOnBackend = r.hasWebhookSecret,
                    lastError = ""
                )
                message = "FimiPay configuration saved and synced to backend."
            } else {
                entity = entity.copy(lastError = remote.errorMessage)
                message = "Saved locally; backend sync pending (${remote.errorMessage})."
            }
        }
        dao.upsertConfig(entity)
        appendHashChainedAudit(
            businessId = businessId,
            action = "CONFIG_UPDATED",
            entityType = "CONFIG",
            entityId = businessId,
            actorUid = actorUid,
            actorRole = actorRole,
            summary = "Updated FimiPay settings (enabled=$enabled, env=$environment)"
        )
        return FimiPayOperationResult(true, entity, message)
    }

    suspend fun testConnection(
        businessId: String,
        actorUid: String,
        actorRole: String
    ): FimiPayOperationResult<String> {
        val cfg = dao.getConfig(businessId)
            ?: return FimiPayOperationResult(false, message = "Configure FimiPay backend URL first.")
        if (cfg.backendBaseUrl.isBlank()) {
            return FimiPayOperationResult(false, message = "Backend URL is required to test FimiPay.")
        }
        val res = backendClient.testConnection(cfg.backendBaseUrl, businessId)
        dao.upsertConfig(
            cfg.copy(
                lastConnectionTestEpochMs = System.currentTimeMillis(),
                lastConnectionTestOk = res.ok,
                lastError = if (res.ok) "" else res.errorMessage,
                updatedEpochMs = System.currentTimeMillis()
            )
        )
        appendHashChainedAudit(
            businessId = businessId,
            action = "CONNECTION_TEST",
            entityType = "CONFIG",
            entityId = businessId,
            actorUid = actorUid,
            actorRole = actorRole,
            summary = "Connection test ${if (res.ok) "OK" else "FAILED"}: ${res.messageIfAny()}"
        )
        return FimiPayOperationResult(res.ok, res.data, res.messageIfAny())
    }

    private fun FimiPayBackendResult<String>.messageIfAny(): String =
        if (ok) (data ?: "Connection verified.") else errorMessage.ifBlank { "Connection failed." }

    /**
     * Initiates a FimiPay payment intent offline-first and idempotently.
     * NEVER marks a payment SUCCEEDED on HTTP 200 initiation or while offline.
     */
    suspend fun initiatePayment(
        request: FimiPayInitiationRequest,
        actorUid: String,
        actorRole: String
    ): FimiPayOperationResult<FimiPayTransactionEntity> {
        FimiPayStateMachine.validateAmount(request.amountMinor, request.currency)
        val existing = dao.findByIdempotencyKey(request.businessId, request.idempotencyKey)
        if (existing != null) {
            return FimiPayOperationResult(true, existing, "Idempotent replay: returned existing transaction ${existing.internalReference}.")
        }
        val cfg = dao.getConfig(request.businessId)
        val now = System.currentTimeMillis()
        val txId = "fptx_${UUID.randomUUID()}"
        val internalRef = "UPOS-FP-${now.toString(36).uppercase()}-${UUID.randomUUID().toString().take(6).uppercase()}"
        val correlationId = "fp-${UUID.randomUUID().toString().take(12)}"

        var tx = FimiPayTransactionEntity(
            id = txId,
            businessId = request.businessId,
            branchId = request.branchId,
            idempotencyKey = request.idempotencyKey,
            internalReference = internalRef,
            purpose = request.purpose.name,
            saleId = request.saleId.orEmpty(),
            customerId = request.customerId.orEmpty(),
            invoiceId = request.invoiceId.orEmpty(),
            channel = request.channel.name,
            amountMinor = request.amountMinor,
            currency = request.currency.uppercase(),
            customerPhone = request.customerPhone.orEmpty(),
            customerName = request.customerName.orEmpty(),
            description = request.description,
            status = FimiPayTransactionStatus.PENDING_INITIATION.name,
            environment = cfg?.environment ?: "sandbox",
            createdByUid = actorUid,
            correlationId = correlationId,
            nextRetryEpochMs = now + 15_000L,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertTransaction(tx)

        var userMessage = "Queued offline (PENDING_INITIATION). Will NOT mark paid until verified."
        if (cfg != null && cfg.enabled && cfg.backendBaseUrl.isNotBlank()) {
            val remote = backendClient.initiatePayment(cfg.backendBaseUrl, request)
            dao.insertAttempt(
                FimiPayAttemptEntity(
                    id = "fpatt_${UUID.randomUUID()}",
                    businessId = request.businessId,
                    transactionId = tx.id,
                    action = "INITIATE",
                    requestId = correlationId,
                    httpStatus = remote.httpStatus,
                    outcome = when {
                        remote.ok -> "ACCEPTED"
                        remote.retryable -> "RETRYABLE_ERROR"
                        else -> "FAILED"
                    },
                    errorCode = if (remote.ok) "" else "http_${remote.httpStatus}",
                    errorMessage = remote.errorMessage
                )
            )
            if (remote.ok && remote.data != null) {
                val r = remote.data
                // Security invariant: HTTP 200 initiation NEVER sets SUCCEEDED without verification.
                val mapped = FimiPayTransactionStatus.fromWire(r.status)
                val safeStatus = if (mapped == FimiPayTransactionStatus.SUCCEEDED) {
                    FimiPayTransactionStatus.PROCESSING
                } else {
                    mapped
                }
                tx = tx.copy(
                    providerReference = r.providerReference,
                    rawProviderStatus = r.rawProviderStatus,
                    checkoutUrl = r.checkoutUrl,
                    feeMinor = r.feeMinor,
                    status = safeStatus.name,
                    failureReason = r.failureReason,
                    nextRetryEpochMs = System.currentTimeMillis() + 10_000L,
                    updatedEpochMs = System.currentTimeMillis()
                )
                userMessage = "Initiated (${safeStatus.displayLabel}). Awaiting authoritative verification."
            } else if (!remote.retryable) {
                tx = tx.copy(
                    status = FimiPayTransactionStatus.FAILED.name,
                    failureReason = remote.errorMessage,
                    updatedEpochMs = System.currentTimeMillis()
                )
                userMessage = "Initiation rejected: ${remote.errorMessage}"
            } else {
                tx = tx.copy(
                    failureReason = remote.errorMessage,
                    retryCount = tx.retryCount + 1,
                    nextRetryEpochMs = System.currentTimeMillis() + 30_000L,
                    updatedEpochMs = System.currentTimeMillis()
                )
                userMessage = "Temporary error; queued for retry (${remote.errorMessage})."
            }
            dao.upsertTransaction(tx)
        }

        appendHashChainedAudit(
            businessId = request.businessId,
            branchId = request.branchId,
            action = "PAYMENT_INITIATED",
            entityType = "TRANSACTION",
            entityId = tx.id,
            actorUid = actorUid,
            actorRole = actorRole,
            summary = "Initiated ${tx.channel} ${tx.currency} ${tx.amountMinor} -> ${tx.status}",
            correlationId = correlationId
        )
        return FimiPayOperationResult(true, tx, userMessage)
    }

    suspend fun verifyTransactionStatus(
        businessId: String,
        txId: String,
        actorUid: String,
        actorRole: String
    ): FimiPayOperationResult<FimiPayTransactionEntity> {
        val tx = dao.getTransaction(txId)
            ?: return FimiPayOperationResult(false, message = "Transaction not found.")
        val cfg = dao.getConfig(businessId)
            ?: return FimiPayOperationResult(false, tx, "FimiPay backend is not configured.")
        if (cfg.backendBaseUrl.isBlank()) {
            return FimiPayOperationResult(false, tx, "Backend URL is required for authoritative verification.")
        }
        val remote = backendClient.verifyTransaction(cfg.backendBaseUrl, businessId, tx.id)
        dao.insertAttempt(
            FimiPayAttemptEntity(
                id = "fpatt_${UUID.randomUUID()}",
                businessId = businessId,
                transactionId = tx.id,
                action = "VERIFY_STATUS",
                requestId = tx.correlationId,
                httpStatus = remote.httpStatus,
                outcome = if (remote.ok) "SUCCEEDED" else if (remote.retryable) "RETRYABLE_ERROR" else "FAILED",
                errorMessage = remote.errorMessage
            )
        )
        if (!remote.ok || remote.data == null) {
            val nextRetryDelayMs = (15_000L shl tx.retryCount.coerceAtMost(5)).coerceAtMost(900_000L)
            val updated = tx.copy(
                retryCount = tx.retryCount + 1,
                nextRetryEpochMs = System.currentTimeMillis() + nextRetryDelayMs,
                failureReason = remote.errorMessage,
                updatedEpochMs = System.currentTimeMillis()
            )
            dao.upsertTransaction(updated)
            return FimiPayOperationResult(false, updated, "Verification failed: ${remote.errorMessage}")
        }

        val currentStatus = FimiPayTransactionStatus.fromWire(tx.status)
        val newStatus = FimiPayTransactionStatus.fromWire(remote.data.status)
        val resolvedStatus = if (FimiPayStateMachine.canTransition(currentStatus, newStatus)) {
            newStatus
        } else {
            FimiPayTransactionStatus.REQUIRES_REVIEW
        }

        var journal: BuiltJournalPayload? = null
        val shouldPostJournal = resolvedStatus == FimiPayTransactionStatus.SUCCEEDED && !tx.journalPosted
        if (shouldPostJournal) {
            journal = if (tx.purpose == FimiPayPurpose.DEBT_REPAYMENT.name) {
                FimiPayAccountingAdapter.buildDebtRepaymentJournal(
                    txId = tx.id,
                    reference = tx.internalReference,
                    customerName = tx.customerName.ifBlank { "Customer" },
                    amountMinor = tx.amountMinor,
                    feeMinor = remote.data.feeMinor
                )
            } else {
                FimiPayAccountingAdapter.buildCollectionJournal(
                    txId = tx.id,
                    reference = tx.internalReference,
                    amountMinor = tx.amountMinor,
                    feeMinor = remote.data.feeMinor
                )
            }
        }

        val now = System.currentTimeMillis()
        val updated = tx.copy(
            providerReference = remote.data.providerReference.ifBlank { tx.providerReference },
            rawProviderStatus = remote.data.rawProviderStatus,
            feeMinor = if (remote.data.feeMinor > 0L) remote.data.feeMinor else tx.feeMinor,
            status = resolvedStatus.name,
            verifiedEpochMs = if (resolvedStatus == FimiPayTransactionStatus.SUCCEEDED) now else tx.verifiedEpochMs,
            journalPosted = tx.journalPosted || shouldPostJournal,
            failureReason = remote.data.failureReason,
            updatedEpochMs = now
        )
        dao.upsertTransaction(updated)
        appendHashChainedAudit(
            businessId = businessId,
            branchId = tx.branchId,
            action = "PAYMENT_VERIFIED",
            entityType = "TRANSACTION",
            entityId = tx.id,
            actorUid = actorUid,
            actorRole = actorRole,
            summary = "Verified ${tx.internalReference} -> ${resolvedStatus.name}",
            correlationId = tx.correlationId
        )
        return FimiPayOperationResult(true, updated, "Status verified: ${resolvedStatus.displayLabel}", journal)
    }

    suspend fun recordWebhookEventDedup(
        businessId: String,
        providerEventId: String,
        providerReference: String,
        eventType: String,
        signatureValid: Boolean,
        processedStatus: String,
        payloadHash: String
    ): Boolean {
        if (dao.countWebhookEvent(businessId, providerEventId) > 0) return false
        val rowId = dao.insertWebhookEvent(
            FimiPayWebhookEventEntity(
                id = "fpwh_${UUID.randomUUID()}",
                businessId = businessId,
                providerEventId = providerEventId,
                providerReference = providerReference,
                eventType = eventType,
                signatureValid = signatureValid,
                processedStatus = processedStatus,
                payloadHash = payloadHash
            )
        )
        return rowId != -1L
    }

    suspend fun requestAndOptionalApproveManualRefund(
        businessId: String,
        txId: String,
        amountMinor: Long,
        reason: String,
        evidenceReference: String?,
        approveNow: Boolean,
        actorUid: String,
        actorRole: String
    ): FimiPayOperationResult<FimiPayRefundEntity> {
        val tx = dao.getTransaction(txId)
            ?: return FimiPayOperationResult(false, message = "Transaction not found.")
        val status = FimiPayTransactionStatus.fromWire(tx.status)
        if (!status.isRefundable) {
            return FimiPayOperationResult(false, message = "Only SUCCEEDED or PARTIALLY_REFUNDED transactions can be refunded.")
        }
        FimiPayStateMachine.validateRefundCap(tx.amountMinor, tx.refundedMinor, amountMinor)
        if (approveNow && evidenceReference.isNullOrBlank()) {
            return FimiPayOperationResult(false, message = "Evidence reference is required to complete a manual refund.")
        }

        val now = System.currentTimeMillis()
        val refund = FimiPayRefundEntity(
            id = "fpref_${UUID.randomUUID()}",
            businessId = businessId,
            transactionId = tx.id,
            amountMinor = amountMinor,
            currency = tx.currency,
            reason = reason.trim(),
            mode = "MANUAL_EVIDENCE",
            status = if (approveNow) "COMPLETED" else "REQUESTED",
            evidenceReference = evidenceReference?.trim().orEmpty(),
            requestedByUid = actorUid,
            approvedByUid = if (approveNow) actorUid else "",
            journalPosted = approveNow,
            createdEpochMs = now,
            updatedEpochMs = now
        )
        dao.upsertRefund(refund)

        var journal: BuiltJournalPayload? = null
        if (approveNow) {
            val newRefunded = tx.refundedMinor + amountMinor
            val newTxStatus = if (newRefunded >= tx.amountMinor) {
                FimiPayTransactionStatus.REFUNDED
            } else {
                FimiPayTransactionStatus.PARTIALLY_REFUNDED
            }
            dao.upsertTransaction(tx.copy(refundedMinor = newRefunded, status = newTxStatus.name, updatedEpochMs = now))
            journal = FimiPayAccountingAdapter.buildRefundJournal(
                refundId = refund.id,
                reference = tx.internalReference,
                refundAmountMinor = amountMinor,
                reverseReceivable = tx.purpose == FimiPayPurpose.DEBT_REPAYMENT.name
            )
        }
        appendHashChainedAudit(
            businessId = businessId,
            branchId = tx.branchId,
            action = if (approveNow) "REFUND_COMPLETED" else "REFUND_REQUESTED",
            entityType = "REFUND",
            entityId = refund.id,
            actorUid = actorUid,
            actorRole = actorRole,
            summary = "Manual refund ${tx.currency} $amountMinor (${refund.status}) for ${tx.internalReference}"
        )
        return FimiPayOperationResult(true, refund, if (approveNow) "Manual refund completed." else "Refund request submitted.", journal)
    }

    suspend fun recordSettlement(
        businessId: String,
        settlementReference: String,
        grossAmountMinor: Long,
        feesMinor: Long,
        currency: String,
        bankAccountHint: String,
        actorUid: String,
        actorRole: String
    ): FimiPayOperationResult<FimiPaySettlementEntity> {
        require(settlementReference.isNotBlank()) { "Settlement reference is required." }
        require(grossAmountMinor > 0L) { "Settlement gross must be positive." }
        require(feesMinor in 0L..grossAmountMinor) { "Settlement fees must be within gross amount." }
        val now = System.currentTimeMillis()
        val settlement = FimiPaySettlementEntity(
            id = "fpset_${UUID.randomUUID()}",
            businessId = businessId,
            settlementReference = settlementReference.trim(),
            grossAmountMinor = grossAmountMinor,
            feesMinor = feesMinor,
            netAmountMinor = grossAmountMinor - feesMinor,
            currency = currency.uppercase(),
            status = "SETTLED",
            bankAccountHint = bankAccountHint.trim(),
            settledEpochMs = now,
            journalPosted = true,
            recordedByUid = actorUid,
            createdEpochMs = now
        )
        dao.upsertSettlement(settlement)
        val journal = FimiPayAccountingAdapter.buildSettlementJournal(
            settlementId = settlement.id,
            settlementRef = settlement.settlementReference,
            grossMinor = grossAmountMinor,
            feesMinor = feesMinor
        )
        appendHashChainedAudit(
            businessId = businessId,
            action = "SETTLEMENT_RECORDED",
            entityType = "SETTLEMENT",
            entityId = settlement.id,
            actorUid = actorUid,
            actorRole = actorRole,
            summary = "Settlement ${settlement.settlementReference} net=${settlement.currency} ${settlement.netAmountMinor}"
        )
        return FimiPayOperationResult(true, settlement, "Settlement recorded and reconciled.", journal)
    }

    suspend fun pollPendingTransactions(businessId: String): Int {
        val pending = dao.getPendingForSync(businessId, System.currentTimeMillis(), 20)
        var verified = 0
        for (tx in pending) {
            val res = verifyTransactionStatus(businessId, tx.id, "system:worker", "SYSTEM")
            if (res.ok) verified++
        }
        return verified
    }

    suspend fun verifyAuditChain(businessId: String): HashChainVerificationResult {
        val entries = dao.getAuditLogsAscending(businessId).map {
            HashChainedAuditEntry(
                id = it.id,
                businessId = it.businessId,
                branchId = it.branchId,
                action = it.action,
                entityType = it.entityType,
                entityId = it.entityId,
                actorUid = it.actorUid,
                summary = it.summary,
                createdEpochMs = it.createdEpochMs,
                prevHash = it.prevHash,
                entryHash = it.entryHash
            )
        }
        return AuditHashChain.verifyChain(entries)
    }

    suspend fun exportTransactionsCsv(businessId: String): String {
        val rows = dao.getTransactions(businessId, 500)
        val sb = StringBuilder("reference,provider_ref,purpose,channel,amount_minor,fee_minor,refunded_minor,currency,status,created_epoch_ms\n")
        for (r in rows) {
            sb.append(
                listOf(
                    r.internalReference, r.providerReference, r.purpose, r.channel,
                    r.amountMinor, r.feeMinor, r.refundedMinor, r.currency, r.status, r.createdEpochMs
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }

    private suspend fun appendHashChainedAudit(
        businessId: String,
        branchId: String = "",
        action: String,
        entityType: String,
        entityId: String,
        actorUid: String,
        actorRole: String,
        summary: String,
        correlationId: String = ""
    ) {
        val prevHash = dao.getLatestAuditLog(businessId)?.entryHash ?: AuditHashChain.GENESIS_HASH
        val now = System.currentTimeMillis()
        val entryHash = AuditHashChain.computeEntryHash(
            prevHash = prevHash,
            businessId = businessId,
            branchId = branchId,
            action = action,
            entityType = entityType,
            entityId = entityId,
            actorUid = actorUid,
            summary = summary,
            createdEpochMs = now
        )
        dao.insertAuditLog(
            FimiPayAuditLogEntity(
                id = "fpa_${UUID.randomUUID()}",
                businessId = businessId,
                branchId = branchId,
                action = action,
                entityType = entityType,
                entityId = entityId,
                actorUid = actorUid,
                actorRole = actorRole,
                summary = summary,
                correlationId = correlationId,
                prevHash = prevHash,
                entryHash = entryHash,
                createdEpochMs = now
            )
        )
    }
}

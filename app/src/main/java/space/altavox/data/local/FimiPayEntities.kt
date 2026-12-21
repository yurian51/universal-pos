package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "fimipay_configs")
data class FimiPayConfigEntity(
    @PrimaryKey val businessId: String,
    val enabled: Boolean = false,
    val environment: String = "sandbox",
    val backendBaseUrl: String = "",
    val merchantDisplayName: String = "",
    val defaultCurrency: String = "TZS",
    val hasSecretKeyOnBackend: Boolean = false,
    val maskedSecretKey: String = "",
    val hasWebhookSecretOnBackend: Boolean = false,
    val mobileMoneyPushEnabled: Boolean = false,
    val hostedCheckoutEnabled: Boolean = false,
    val paymentLinksEnabled: Boolean = false,
    val bankTransferEnabled: Boolean = false,
    val cardEnabled: Boolean = false,
    val refundEnabled: Boolean = false,
    val payoutEnabled: Boolean = false,
    val settlementReportingEnabled: Boolean = false,
    val lastConnectionTestEpochMs: Long = 0L,
    val lastConnectionTestOk: Boolean = false,
    val lastError: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fimipay_transactions",
    indices = [
        Index(value = ["businessId", "idempotencyKey"], unique = true),
        Index(value = ["businessId", "internalReference"], unique = true),
        Index(value = ["businessId", "status"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class FimiPayTransactionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val idempotencyKey: String,
    val internalReference: String,
    val providerReference: String = "",
    val purpose: String,
    val saleId: String = "",
    val customerId: String = "",
    val invoiceId: String = "",
    val channel: String,
    val amountMinor: Long,
    val feeMinor: Long = 0L,
    val refundedMinor: Long = 0L,
    val currency: String = "TZS",
    val customerPhone: String = "",
    val customerName: String = "",
    val description: String = "",
    val checkoutUrl: String = "",
    val status: String,
    val rawProviderStatus: String = "",
    val environment: String = "sandbox",
    val verifiedEpochMs: Long = 0L,
    val failureReason: String = "",
    val retryCount: Int = 0,
    val nextRetryEpochMs: Long = 0L,
    val journalPosted: Boolean = false,
    val debtSettled: Boolean = false,
    val createdByUid: String = "",
    val correlationId: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fimipay_attempts",
    indices = [
        Index(value = ["businessId", "transactionId"]),
        Index(value = ["createdEpochMs"])
    ]
)
data class FimiPayAttemptEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val transactionId: String,
    val action: String,
    val requestId: String,
    val httpStatus: Int = 0,
    val outcome: String,
    val errorCode: String = "",
    val errorMessage: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fimipay_webhook_events",
    indices = [
        Index(value = ["businessId", "providerEventId"], unique = true),
        Index(value = ["businessId", "providerReference"])
    ]
)
data class FimiPayWebhookEventEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val providerEventId: String,
    val providerReference: String = "",
    val eventType: String,
    val signatureValid: Boolean,
    val processedStatus: String,
    val payloadHash: String,
    val receivedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fimipay_refunds",
    indices = [
        Index(value = ["businessId", "transactionId"]),
        Index(value = ["businessId", "status"])
    ]
)
data class FimiPayRefundEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val transactionId: String,
    val amountMinor: Long,
    val currency: String = "TZS",
    val reason: String,
    val mode: String = "MANUAL_EVIDENCE",
    val status: String = "REQUESTED",
    val evidenceReference: String = "",
    val providerRefundReference: String = "",
    val requestedByUid: String = "",
    val approvedByUid: String = "",
    val journalPosted: Boolean = false,
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fimipay_settlements",
    indices = [
        Index(value = ["businessId", "settlementReference"], unique = true),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class FimiPaySettlementEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val settlementReference: String,
    val grossAmountMinor: Long,
    val feesMinor: Long = 0L,
    val netAmountMinor: Long,
    val currency: String = "TZS",
    val status: String = "SETTLED",
    val bankAccountHint: String = "",
    val settledEpochMs: Long = System.currentTimeMillis(),
    val journalPosted: Boolean = false,
    val recordedByUid: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "fimipay_audit_logs",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "entityId"])
    ]
)
data class FimiPayAuditLogEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val action: String,
    val entityType: String,
    val entityId: String,
    val actorUid: String = "",
    val actorRole: String = "",
    val summary: String,
    val correlationId: String = "",
    val prevHash: String,
    val entryHash: String,
    val createdEpochMs: Long = System.currentTimeMillis()
)

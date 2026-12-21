package space.altavox.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object OfflineSyncStates {
    const val QUEUED = "QUEUED"
    const val UPLOADING = "UPLOADING"
    const val ACCEPTED = "ACCEPTED"
    const val VERIFIED = "VERIFIED"
    const val RECONCILIATION_REQUIRED = "RECONCILIATION_REQUIRED"
    const val FAILED_RETRYABLE = "FAILED_RETRYABLE"
    const val FAILED_PERMANENT = "FAILED_PERMANENT"
    const val DEAD_LETTER = "DEAD_LETTER"
    const val CONFLICT_REQUIRES_REVIEW = "CONFLICT_REQUIRES_REVIEW"
    // Legacy compatibility labels preserved
    const val PENDING = "PENDING"
    const val SYNCHRONIZED = "SYNCHRONIZED"
    const val FAILED = "FAILED"

    fun canManuallyRetrySale(status: String): Boolean =
        status in setOf(QUEUED, PENDING, FAILED, FAILED_RETRYABLE)

    fun canDismissSale(status: String): Boolean =
        status in setOf(SYNCHRONIZED, VERIFIED, FAILED)

    fun canReplayOutbox(status: String): Boolean =
        status in setOf(FAILED_PERMANENT, DEAD_LETTER)

    fun canManuallyRetryExpense(status: String): Boolean =
        status in setOf(QUEUED, PENDING, FAILED, FAILED_RETRYABLE)
}

@Entity(
    tableName = "cached_products",
    indices = [Index(value = ["businessId", "isActive"])]
)
data class CachedProductEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val sku: String,
    val barcode: String,
    @ColumnInfo(defaultValue = "''") val hsnCode: String = "",
    @ColumnInfo(defaultValue = "0") val mrpMinor: Long = 0L,
    val category: String,
    val brand: String,
    val variantName: String,
    val size: String = "",
    val color: String = "",
    val weightOrMeasure: String = "",
    @ColumnInfo(defaultValue = "'PRODUCT'") val itemType: String = "PRODUCT",
    @ColumnInfo(defaultValue = "''") val description: String = "",
    val unit: String,
    @ColumnInfo(defaultValue = "''") val secondaryUnit: String = "",
    @ColumnInfo(defaultValue = "1") val unitConversionFactor: Long = 1L,
    @ColumnInfo(defaultValue = "0") val secondaryStockRemainder: Long = 0L,
    @ColumnInfo(defaultValue = "0") val openingStockQty: Long = 0L,
    @ColumnInfo(defaultValue = "'{}'") val customFieldsJson: String = "{}",
    val purchasePriceMinor: Long,
    val sellingPriceMinor: Long,
    val wholesalePriceMinor: Long,
    val taxRateBps: Long,
    @ColumnInfo(defaultValue = "'PERCENTAGE'") val taxCalculationType: String = "PERCENTAGE",
    @ColumnInfo(defaultValue = "0") val fixedTaxMinorPerUnit: Long = 0L,
    val stockQty: Long,
    val minStockLevel: Long,
    val damagedQty: Long = 0L,
    val expiredQty: Long = 0L,
    val batchNumber: String,
    val warrantyMonths: Long = 0L,
    val expiryDateIso: String,
    val requiresPrescription: Boolean = false,
    val manufacturer: String = "",
    val registrationRef: String = "",
    val isQuarantined: Boolean = false,
    @ColumnInfo(defaultValue = "''") val imageUrl: String = "",
    @ColumnInfo(defaultValue = "''") val imageStoragePath: String = "",
    @ColumnInfo(defaultValue = "''") val imageStatus: String = "",
    @ColumnInfo(defaultValue = "0") val imageUpdatedEpochMs: Long = 0L,
    @ColumnInfo(defaultValue = "''") val localStagedImagePath: String = "",
    val isActive: Boolean,
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_customers",
    indices = [Index(value = ["businessId"])]
)
data class CachedCustomerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val phone: String,
    @ColumnInfo(defaultValue = "''") val normalizedPhone: String = "",
    @ColumnInfo(defaultValue = "''") val secondaryPhone: String = "",
    val category: String,
    @ColumnInfo(defaultValue = "'RETAIL'") val customerType: String = "RETAIL",
    val priceTier: String,
    @ColumnInfo(defaultValue = "1") val creditEligible: Boolean = true,
    val creditLimitMinor: Long,
    val outstandingBalanceMinor: Long,
    val loyaltyPoints: Long,
    @ColumnInfo(defaultValue = "0") val totalPaymentsMinor: Long = 0L,
    @ColumnInfo(defaultValue = "0") val lastPaymentEpochMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val lastPurchaseEpochMs: Long = 0L,
    @ColumnInfo(defaultValue = "'WHATSAPP'") val preferredContactMethod: String = "WHATSAPP",
    @ColumnInfo(defaultValue = "'ACTIVE'") val status: String = "ACTIVE",
    @ColumnInfo(defaultValue = "'ON_TIME'") val recoveryStage: String = "ON_TIME"
)

@Entity(
    tableName = "offline_sale_queue",
    indices = [
        Index(value = ["businessId", "syncStatus"]),
        Index(value = ["businessId", "idempotencyKey"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class OfflineSaleQueueEntity(
    @PrimaryKey val localId: String,
    val businessId: String,
    val branchId: String,
    val receiptNumber: String,
    @ColumnInfo(defaultValue = "'INV'") val invoicePrefix: String = "INV",
    val idempotencyKey: String,
    val transactionId: String = "",
    val terminalId: String = "POS-01",
    val localSequence: Long = 0L,
    val payloadVersion: Int = 2,
    val cashierUid: String,
    val cashierName: String,
    val customerId: String,
    val customerName: String,
    @ColumnInfo(defaultValue = "''") val customerPhone: String = "",
    val subtotalMinor: Long,
    val discountMinor: Long,
    val cartDiscountMinor: Long = 0L,
    val cartDiscountPercent: Int = 0,
    @ColumnInfo(defaultValue = "''") val promoCode: String = "",
    @ColumnInfo(defaultValue = "'NONE'") val discountSource: String = "NONE",
    val taxMinor: Long,
    @ColumnInfo(defaultValue = "1") val taxEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "''") val additionalChargeLabel: String = "",
    @ColumnInfo(defaultValue = "0") val additionalChargeMinor: Long = 0L,
    @ColumnInfo(defaultValue = "0") val roundOffMinor: Long = 0L,
    @ColumnInfo(defaultValue = "''") val dueDateIso: String = "",
    val totalMinor: Long,
    val paidMinor: Long,
    val balanceMinor: Long,
    val costOfGoodsMinor: Long,
    val paymentSummary: String,
    val itemsJson: String,
    val paymentsJson: String,
    val notes: String = "",
    val prescriptionRef: String = "",
    val tableName: String = "",
    val syncStatus: String,
    val retryCount: Int = 0,
    val lastError: String = "",
    @ColumnInfo(defaultValue = "''") val requestFingerprint: String = "",
    @ColumnInfo(defaultValue = "''") val cashSessionId: String = "",
    @ColumnInfo(defaultValue = "0") val nextAttemptEpochMs: Long = 0L,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "offline_expense_queue",
    indices = [
        Index(value = ["businessId", "syncStatus"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class OfflineExpenseQueueEntity(
    @PrimaryKey val localId: String,
    val businessId: String,
    val branchId: String,
    val expenseNumber: String,
    val expenseDateIso: String,
    val expenseTimeLabel: String,
    val firmName: String,
    val title: String,
    val category: String,
    val taxEnabled: Boolean = false,
    val taxMinor: Long = 0L,
    val amountMinor: Long,
    val paymentMethod: String,
    val billedItemsJson: String = "[]",
    val notes: String = "",
    val recordedByUid: String,
    val syncStatus: String = OfflineSyncStates.QUEUED,
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "parked_carts",
    indices = [Index(value = ["businessId", "createdEpochMs"])]
)
data class ParkedCartEntity(
    @PrimaryKey val localId: String,
    val businessId: String,
    val branchId: String,
    val customerId: String,
    val customerName: String,
    val discountMinor: Long,
    val discountPercent: Int,
    val itemsJson: String,
    val note: String,
    @ColumnInfo(defaultValue = "''") val cashierUid: String = "",
    @ColumnInfo(defaultValue = "''") val cashierName: String = "",
    @ColumnInfo(defaultValue = "1") val taxEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "''") val additionalChargeLabel: String = "",
    @ColumnInfo(defaultValue = "0") val additionalChargeMinor: Long = 0L,
    @ColumnInfo(defaultValue = "0") val roundOffStepMinor: Long = 0L,
    @ColumnInfo(defaultValue = "0") val totalMinor: Long = 0L,
    @ColumnInfo(defaultValue = "0") val itemCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val stockReserved: Boolean = false,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "outbox_events",
    indices = [
        Index(value = ["businessId", "status", "createdEpochMs"]),
        Index(value = ["businessId", "correlationId"]),
        Index(value = ["status", "createdEpochMs"])
    ]
)
data class OutboxEventEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val eventType: String, // SALE_COMPLETED, SALE_QUEUED_OFFLINE, REFUND_ISSUED, PURCHASE_RECEIVED, STOCK_ADJUSTED, PRODUCTION_COMPLETED
    val correlationId: String,
    val payloadVersion: Int = 1,
    val payloadJson: String,
    val status: String = OfflineSyncStates.QUEUED,
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val nextAttemptEpochMs: Long = 0L
)

@Entity(
    tableName = "simulation_scenarios",
    indices = [Index(value = ["businessId", "createdEpochMs"])]
)
data class SimulationScenarioEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val scenarioType: String,
    val parametersJson: String,
    val resultJson: String,
    val createdByUid: String,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "processed_payment_callbacks",
    indices = [
        Index(
            name = "index_processed_payment_callbacks_org_provider_tx_idem",
            value = ["organizationId", "provider", "providerTxId", "idempotencyKey"],
            unique = true
        ),
        Index(
            name = "index_processed_payment_callbacks_processedEpochMs",
            value = ["processedEpochMs"]
        )
    ]
)
data class ProcessedPaymentCallbackEntity(
    @PrimaryKey val dedupKey: String,
    val organizationId: String,
    val provider: String,
    val providerTxId: String,
    val idempotencyKey: String,
    val paymentId: String,
    val outcome: String,
    val processedEpochMs: Long = System.currentTimeMillis()
)

object CatalogImageJobTypes {
    const val UPLOAD = "UPLOAD"
    const val DELETE_ORPHAN = "DELETE_ORPHAN"
}

@Entity(
    tableName = "catalog_image_jobs",
    indices = [
        Index(
            name = "index_catalog_image_jobs_businessId_status_nextAttemptEpochMs",
            value = ["businessId", "status", "nextAttemptEpochMs"]
        ),
        Index(
            name = "index_catalog_image_jobs_businessId_productId_jobType",
            value = ["businessId", "productId", "jobType"]
        )
    ]
)
data class CatalogImageJobEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val productId: String,
    val jobType: String,
    val ownerUid: String,
    val imageId: String = "",
    val stagedFilePath: String = "",
    val mimeType: String = "image/jpeg",
    val extension: String = "jpg",
    val targetStoragePath: String = "",
    val previousStoragePath: String = "",
    val status: String = OfflineSyncStates.QUEUED,
    val retryCount: Int = 0,
    val nextAttemptEpochMs: Long = 0L,
    val lastErrorCode: String = "",
    val lastErrorMessage: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cached_stock_transfers",
    indices = [
        Index(
            name = "index_cached_stock_transfers_businessId_status_requestedEpochMs",
            value = ["businessId", "status", "requestedEpochMs"]
        )
    ]
)
data class CachedStockTransferEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val ownerId: String = "",
    val transferNumber: String = "",
    val sourceBranchId: String = "",
    val sourceBranchName: String = "",
    val sourceWarehouseId: String = "",
    val targetBranchId: String = "",
    val targetBranchName: String = "",
    val targetWarehouseId: String = "",
    val status: String = "REQUESTED",
    val itemsJson: String = "[]",
    val totalRequestedQty: Long = 0L,
    val totalDispatchedQty: Long = 0L,
    val totalReceivedQty: Long = 0L,
    val reason: String = "",
    val notes: String = "",
    val discrepancyNote: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val dispatchedByUid: String = "",
    val dispatchedByName: String = "",
    val receivedByUid: String = "",
    val receivedByName: String = "",
    val cancelledOrRejectedByUid: String = "",
    val cancelledOrRejectedByName: String = "",
    val requestedEpochMs: Long = 0L,
    val dispatchedEpochMs: Long = 0L,
    val receivedEpochMs: Long = 0L,
    val syncStatus: String = OfflineSyncStates.SYNCHRONIZED,
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "debt_reminders",
    indices = [
        Index(value = ["businessId", "status", "scheduledEpochMs"]),
        Index(value = ["businessId", "customerId"])
    ]
)
data class DebtReminderEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String = "",
    val saleId: String = "",
    val receiptNumber: String = "",
    val title: String = "",
    val message: String = "",
    val channel: String = "PUSH",
    val scheduledEpochMs: Long = 0L,
    val dueDateIso: String = "",
    val amountDueMinor: Long = 0L,
    val status: String = "SCHEDULED",
    val snoozedUntilEpochMs: Long = 0L,
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "promises_to_pay",
    indices = [
        Index(value = ["businessId", "customerId", "status"]),
        Index(value = ["businessId", "promisedDateIso"])
    ]
)
data class PromiseToPayEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val saleId: String = "",
    val receiptNumber: String = "",
    val promisedAmountMinor: Long = 0L,
    val fulfilledAmountMinor: Long = 0L,
    val promisedDateIso: String = "",
    val status: String = "OPEN",
    val note: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "debt_follow_ups",
    indices = [
        Index(value = ["businessId", "customerId", "actionEpochMs"])
    ]
)
data class DebtFollowUpEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val customerId: String,
    val customerName: String,
    val saleId: String = "",
    val channel: String = "WHATSAPP",
    val outcome: String = "REMINDER_SENT",
    val recoveryStage: String = "",
    val messagePreview: String = "",
    val note: String = "",
    val performedByUid: String = "",
    val performedByName: String = "",
    val actionEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "offline_debt_payment_queue",
    indices = [
        Index(value = ["businessId", "syncStatus", "createdEpochMs"]),
        Index(value = ["businessId", "idempotencyKey"])
    ]
)
data class OfflineDebtPaymentQueueEntity(
    @PrimaryKey val localId: String,
    val businessId: String,
    val branchId: String,
    val idempotencyKey: String,
    val partyId: String,
    val partyName: String,
    val amountMinor: Long,
    val method: String,
    val bankAccountId: String = "",
    val referenceNo: String = "",
    val notes: String = "",
    val invoiceAllocationsJson: String = "[]",
    val recordedByUid: String = "",
    val recordedByName: String = "",
    val syncStatus: String = OfflineSyncStates.QUEUED,
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "security_events",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "eventType", "createdEpochMs"])
    ]
)
data class SecurityEventEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val eventType: String,
    val severity: String = "WARNING",
    val actorUid: String = "",
    val actorName: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    val prevHash: String = "",
    val entryHash: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "automation_rules",
    indices = [
        Index(value = ["businessId", "enabled"]),
        Index(value = ["businessId", "ruleType"])
    ]
)
data class AutomationRuleEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val ruleType: String,
    val title: String,
    val description: String = "",
    val enabled: Boolean = true,
    val thresholdValue: Long = 0L,
    val cooldownMinutes: Long = 60L,
    val requiresApproval: Boolean = false,
    val lastEvaluatedEpochMs: Long = 0L,
    val lastTriggeredEpochMs: Long = 0L,
    val lastStatus: String = "READY",
    val lastResultSummary: String = "",
    val updatedByUid: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "automation_run_history",
    indices = [
        Index(value = ["businessId", "executedEpochMs"]),
        Index(value = ["businessId", "ruleId", "executedEpochMs"])
    ]
)
data class AutomationRunHistoryEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val ruleId: String,
    val ruleType: String,
    val status: String,
    val matchedCount: Int = 0,
    val actionSummary: String = "",
    val errorMessage: String = "",
    val retryCount: Int = 0,
    val executedByUid: String = "",
    val executedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sms_records",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "status"]),
        Index(value = ["businessId", "category"]),
        Index(value = ["businessId", "reference"], unique = true)
    ]
)
data class SmsRecordEntity(
    @PrimaryKey val localId: String,
    val businessId: String,
    val branchId: String = "",
    val reference: String,
    val providerMessageId: String = "",
    val providerBulkId: String = "",
    val recipientPhone: String,
    val customerId: String = "",
    val customerName: String = "",
    val senderId: String = "",
    val category: String,
    val templateCode: String = "",
    val messageBody: String,
    val encoding: String = "GSM7",
    val partsCount: Int = 1,
    val creditsUsed: Int = 0,
    val estimatedCostMinor: Long = 0L,
    val status: String,
    val providerStatusRaw: String = "",
    val failureReason: String = "",
    val errorCode: String = "",
    val httpStatus: Int = 0,
    val sourceEntityType: String = "",
    val sourceEntityId: String = "",
    val retryCount: Int = 0,
    val maxRetries: Int = 3,
    val nextAttemptEpochMs: Long = 0L,
    val queuedByUid: String = "",
    val queuedByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis(),
    val sentEpochMs: Long = 0L,
    val deliveredEpochMs: Long = 0L
)

@Entity(
    tableName = "sms_templates",
    indices = [
        Index(value = ["businessId", "code"], unique = true)
    ]
)
data class SmsTemplateEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val code: String,
    val titleEn: String,
    val titleSw: String,
    val category: String,
    val bodyEn: String,
    val bodySw: String,
    val isSystemProtected: Boolean = false,
    val isActive: Boolean = true,
    val updatedByUid: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sms_automation_rules",
    indices = [
        Index(value = ["businessId", "ruleKey"], unique = true)
    ]
)
data class SmsAutomationRuleEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val ruleKey: String,
    val titleEn: String,
    val titleSw: String,
    val enabled: Boolean = false,
    val cooldownMinutes: Int = 60,
    val quietHoursStartEat: Int = 21,
    val quietHoursEndEat: Int = 7,
    val branchId: String = "",
    val recipientOverridePhone: String = "",
    val updatedByUid: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "sms_business_configs")
data class SmsBusinessConfigEntity(
    @PrimaryKey val businessId: String,
    val backendBaseUrl: String = "",
    val connected: Boolean = false,
    val providerEnabled: Boolean = false,
    val usePlatformManagedKey: Boolean = false,
    val maskedApiKey: String = "",
    val defaultSenderId: String = "",
    val senderIdsJson: String = "[]",
    val cachedBalanceCredits: Double? = null,
    val cachedBalanceFormatted: String = "",
    val cachedCurrency: String = "TZS",
    val sendingPaused: Boolean = false,
    val accountName: String = "",
    val environment: String = "",
    val lastBalanceCheckedEpochMs: Long = 0L,
    val lastVerifiedEpochMs: Long = 0L,
    val lastError: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)


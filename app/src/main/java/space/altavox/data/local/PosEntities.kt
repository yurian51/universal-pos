package space.altavox.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

object OfflineSyncStates {
    const val QUEUED = "QUEUED"
    const val UPLOADING = "UPLOADING"
    const val ACCEPTED = "ACCEPTED"
    const val VERIFIED = "VERIFIED"
    const val FAILED_RETRYABLE = "FAILED_RETRYABLE"
    const val FAILED_PERMANENT = "FAILED_PERMANENT"
    const val CONFLICT_REQUIRES_REVIEW = "CONFLICT_REQUIRES_REVIEW"
    // Legacy compatibility labels preserved
    const val PENDING = "PENDING"
    const val SYNCHRONIZED = "SYNCHRONIZED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "cached_products")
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
    val isActive: Boolean,
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_customers")
data class CachedCustomerEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val name: String,
    val phone: String,
    val category: String,
    val priceTier: String,
    val creditLimitMinor: Long,
    val outstandingBalanceMinor: Long,
    val loyaltyPoints: Long
)

@Entity(tableName = "offline_sale_queue")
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
    val subtotalMinor: Long,
    val discountMinor: Long,
    val cartDiscountMinor: Long = 0L,
    val cartDiscountPercent: Int = 0,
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
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_expense_queue")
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

@Entity(tableName = "parked_carts")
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

@Entity(tableName = "outbox_events")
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
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "simulation_scenarios")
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

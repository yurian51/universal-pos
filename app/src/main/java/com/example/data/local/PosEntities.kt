package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_products")
data class CachedProductEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val sku: String,
    val barcode: String,
    val category: String,
    val brand: String,
    val variantName: String,
    val unit: String,
    val purchasePriceMinor: Long,
    val sellingPriceMinor: Long,
    val wholesalePriceMinor: Long,
    val taxRateBps: Long,
    val stockQty: Long,
    val minStockLevel: Long,
    val damagedQty: Long = 0L,
    val expiredQty: Long = 0L,
    val batchNumber: String,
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
    val idempotencyKey: String,
    val cashierUid: String,
    val cashierName: String,
    val customerId: String,
    val customerName: String,
    val subtotalMinor: Long,
    val discountMinor: Long,
    val cartDiscountMinor: Long = 0L,
    val cartDiscountPercent: Int = 0,
    val taxMinor: Long,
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
    val syncStatus: String, // PENDING, SYNCHRONIZED, FAILED, RECONCILIATION_REQUIRED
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
    val createdEpochMs: Long = System.currentTimeMillis()
)

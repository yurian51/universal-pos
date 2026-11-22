package com.example.domain.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeBusinessId: String = "",
    val activeBranchId: String = "",
    val language: String = "en",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class UserDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val name: String = "",
    val businessType: String = "Retail",
    val industryProfiles: List<String> = emptyList(),
    val country: String = "Tanzania",
    val currency: String = "TZS",
    val baseCurrency: String = "TZS",
    val fxRatesSummary: String = "USD=2650;KES=20.5;EUR=2880",
    val fiscalPeriodLabel: String = "FY2026",
    val timezone: String = "Africa/Dar_es_Salaam",
    val dateFormat: String = "DD/MM/YYYY",
    val quantityDecimalPlaces: Long = 2L,
    val decimalSeparator: String = ".",
    val groupingSeparator: String = ",",
    val taxRateBps: Long = 1800L,
    val tinNumber: String = "",
    val vatNumber: String = "",
    val address: String = "",
    val phone: String = "",
    val logoBase64: String = "",
    val receiptHeaderNote: String = "",
    val receiptFooter: String = "Thank you for your business! Karibu tena.",
    val showLogoOnReceipt: Boolean = true,
    val showQrOnReceipt: Boolean = true,
    val receiptQrSize: String = "COMPACT",
    val printerWidthMm: Long = 80L,
    val invoiceTemplateStyle: String = "MODERN_ACCENT",
    val invoiceAccentColorHex: String = "#1D4ED8",
    val invoiceBankDetails: String = "",
    val invoiceTermsAndConditions: String = "Goods once sold are subject to return policy within 7 days.",
    val invoiceSignatureLabel: String = "Authorized Signatory",
    val invoiceShowTaxTable: Boolean = true,
    val invoiceShowAmountInWords: Boolean = true,
    val invoiceShowPartyBalance: Boolean = true,
    val enableRestaurantModule: Boolean = false,
    val enablePharmacyModule: Boolean = false,
    val taxInclusivePricing: Boolean = false,
    val allowNegativeStock: Boolean = false,
    val profitAlertMaxDiscountPct: Long = 20L,
    val profitAlertMinMarginPct: Long = 10L,
    val profitAlertCashVarianceMinor: Long = 500000L,
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Branch(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val code: String = "",
    val address: String = "",
    val phone: String = "",
    val managerName: String = "",
    val isMain: Boolean = false,
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Warehouse(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val name: String = "",
    val location: String = "",
    val isDefault: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class BusinessMember(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = PosRole.CASHIER.name,
    val branchId: String = "",
    val permissions: List<String> = emptyList(),
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val warehouseId: String = "",
    val name: String = "",
    val sku: String = "",
    val barcode: String = "",
    val hsnCode: String = "",
    val mrpMinor: Long = 0L,
    val category: String = "General",
    val brand: String = "",
    val variantName: String = "",
    val size: String = "",
    val color: String = "",
    val weightOrMeasure: String = "",
    val unit: String = "Pcs",
    val purchasePriceMinor: Long = 0L,
    val sellingPriceMinor: Long = 0L,
    val wholesalePriceMinor: Long = 0L,
    val taxRateBps: Long = 1800L,
    /** PERCENTAGE or FIXED_AMOUNT; fixed tax is charged per sold unit. */
    val taxCalculationType: String = "PERCENTAGE",
    val fixedTaxMinorPerUnit: Long = 0L,
    val stockQty: Long = 0L,
    val minStockLevel: Long = 5L,
    val damagedQty: Long = 0L,
    val expiredQty: Long = 0L,
    val batchNumber: String = "",
    val serialNumber: String = "",
    val warrantyMonths: Long = 0L,
    val expiryDateIso: String = "",
    val requiresPrescription: Boolean = false,
    val manufacturer: String = "",
    val registrationRef: String = "",
    val isQuarantined: Boolean = false,
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class StockMovement(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val branchId: String = "",
    val warehouseId: String = "",
    val targetBranchId: String = "",
    val type: String = "ADJUSTMENT",
    val quantityDelta: Long = 0L,
    val previousQty: Long = 0L,
    val newQty: Long = 0L,
    val reason: String = "",
    val referenceId: String = "",
    val batchNumber: String = "",
    val performedByUid: String = "",
    val performedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val category: String = "Retail",
    val priceTier: String = "RETAIL",
    val creditLimitMinor: Long = 0L,
    val outstandingBalanceMinor: Long = 0L,
    val loyaltyPoints: Long = 0L,
    val totalSpentMinor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val outstandingBalanceMinor: Long = 0L,
    val totalPurchasedMinor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PurchaseLineItem(
    val productId: String = "",
    val productName: String = "",
    val orderedQty: Long = 0L,
    val receivedQty: Long = 0L,
    val unitCostMinor: Long = 0L
)

@IgnoreExtraProperties
data class PurchaseOrder(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val poNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val branchId: String = "",
    val warehouseId: String = "",
    val status: String = "ORDERED",
    val totalCostMinor: Long = 0L,
    val paidAmountMinor: Long = 0L,
    val invoiceNumber: String = "",
    val notes: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Sale(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val receiptNumber: String = "",
    val idempotencyKey: String = "",
    val requestFingerprint: String = "",
    val branchId: String = "",
    val cashierUid: String = "",
    val cashierName: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val status: String = "COMPLETED",
    val subtotalMinor: Long = 0L,
    val discountMinor: Long = 0L,
    val taxMinor: Long = 0L,
    val totalMinor: Long = 0L,
    val paidMinor: Long = 0L,
    val balanceMinor: Long = 0L,
    val refundedMinor: Long = 0L,
    val costOfGoodsMinor: Long = 0L,
    val paymentSummary: String = "",
    val syncStatus: String = "SYNCHRONIZED",
    val items: List<Map<String, Any>> = emptyList(),
    val notes: String = "",
    val prescriptionRef: String = "",
    val tableName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val saleId: String = "",
    val receiptNumber: String = "",
    val method: String = "CASH",
    val amountMinor: Long = 0L,
    val status: String = "CONFIRMED",
    val providerRef: String = "",
    val providerTxId: String = "",
    val gatewayConfigured: Boolean = true,
    val isOfflineRecorded: Boolean = false,
    val branchId: String = "",
    val cashierUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class RefundRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val saleId: String = "",
    val receiptNumber: String = "",
    val branchId: String = "",
    val processedByUid: String = "",
    val reason: String = "",
    val amountMinor: Long = 0L,
    val isExchange: Boolean = false,
    val restoreInventory: Boolean = false,
    val idempotencyKey: String = "",
    val returnedItems: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "Operations",
    val amountMinor: Long = 0L,
    val paymentMethod: String = "CASH",
    val branchId: String = "",
    val recordedByUid: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class CashSession(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val terminalName: String = "POS-01",
    val cashierUid: String = "",
    val cashierName: String = "",
    val status: String = "OPEN",
    val openingBalanceMinor: Long = 0L,
    val cashSalesMinor: Long = 0L,
    val cashInMinor: Long = 0L,
    val cashOutMinor: Long = 0L,
    val expectedClosingMinor: Long = 0L,
    val actualClosingMinor: Long = 0L,
    val varianceMinor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val details: String = "",
    val branchId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class LedgerAccount(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val code: String = "",
    val name: String = "",
    val accountType: String = "ASSET", // ASSET, LIABILITY, EQUITY, REVENUE, EXPENSE
    val normalSide: String = "DEBIT",  // DEBIT, CREDIT
    val isSystem: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val entryNumber: String = "",
    val sourceType: String = "", // SALE, REFUND, PURCHASE, EXPENSE, ADJUSTMENT
    val sourceId: String = "",
    val description: String = "",
    val totalDebitMinor: Long = 0L,
    val totalCreditMinor: Long = 0L,
    val lines: List<Map<String, Any>> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@IgnoreExtraProperties
data class DiningTable(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val name: String = "",
    val seats: Long = 4L,
    val status: String = "AVAILABLE", // AVAILABLE, OCCUPIED, RESERVED
    val activeOrderSummary: String = "",
    val waiterName: String = "",
    val kitchenStatus: String = "SERVED", // QUEUED, PREPARING, READY, SERVED
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class NotificationSeverity { INFO, WARNING, CRITICAL }

data class PosNotification(
    val id: String,
    val severity: NotificationSeverity,
    val category: String,
    val title: String,
    val message: String
)

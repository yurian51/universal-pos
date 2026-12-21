package space.altavox.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val activeBusinessId: String = "",
    val activeBranchId: String = "",
    val language: String = "en",
    val photoPath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserDirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object BusinessDefaults {
    val DEFAULT_INVOICE_PREFIXES: Map<String, String> = mapOf(
        "SALE" to "INV",
        "PURCHASE" to "PUR",
        "EXPENSE" to "EXP",
        "ORDER" to "SO",
        "PROFORMA" to "PF",
        "CHALLAN" to "DC",
        "PAYMENT_IN" to "PIN",
        "PAYMENT_OUT" to "POUT"
    )

    val DEFAULT_EXPENSE_CATEGORIES: List<String> = listOf(
        "Operations",
        "Rent",
        "Utilities",
        "Salaries",
        "Transport",
        "Supplies",
        "Marketing",
        "Maintenance"
    )
}

enum class PromoCodeType { PERCENT, FIXED }

@Keep
@IgnoreExtraProperties
data class BusinessPromoCode(
    val code: String = "",
    val type: PromoCodeType = PromoCodeType.PERCENT,
    val value: Long = 0L,
    val validFrom: String = "",
    val validTo: String = "",
    val maxUses: Long = 0L
)

object BusinessPromoDefaults {
    val codes = listOf(
        BusinessPromoCode(code = "SAVE5", type = PromoCodeType.PERCENT, value = 5L),
        BusinessPromoCode(code = "VIP10", type = PromoCodeType.PERCENT, value = 10L),
        BusinessPromoCode(code = "FLAT1000", type = PromoCodeType.FIXED, value = 1000L)
    )
}

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val name: String = "",
    val businessType: String = "Retail",
    val businessCategory: String = "General Trading",
    val industryProfiles: List<String> = emptyList(),
    val country: String = "Tanzania",
    val currency: String = "TZS",
    val baseCurrency: String = "TZS",
    val fxRatesSummary: String = "USD=2650;KES=20.5;EUR=2880",
    val fiscalPeriodLabel: String = "FY2026",
    val timezone: String = "Africa/Dar_es_Salaam",
    val dateFormat: String = "DD/MM/YYYY",
    val timeFormat: String = "24H", // 12H or 24H
    val quantityDecimalPlaces: Long = 2L,
    val decimalSeparator: String = ".",
    val groupingSeparator: String = ",",
    val taxRateBps: Long = 1800L,
    val tinNumber: String = "",
    val vatNumber: String = "",
    val address: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val pincode: String = "",
    val phone: String = "",
    val secondaryPhone: String = "",
    val email: String = "",
    val description: String = "",
    val logoBase64: String = "",
    val logoUrl: String = "",
    val signatureBase64: String = "",
    val signatureUrl: String = "",
    val showSignatureOnInvoice: Boolean = true,
    val showBusinessTypeOnInvoice: Boolean = false,
    val showBusinessCategoryOnInvoice: Boolean = false,
    val enableItemModule: Boolean = true,
    val enableStockMaintenance: Boolean = true,
    val enableManufacturingBom: Boolean = false,
    val invoicePrefixes: Map<String, String> = BusinessDefaults.DEFAULT_INVOICE_PREFIXES,
    val expenseCategories: List<String> = BusinessDefaults.DEFAULT_EXPENSE_CATEGORIES,
    val syncShareCode: String = "",
    val autoBackupFrequency: String = "OFF", // OFF, DAILY, WEEKLY
    val onlineStoreSlug: String = "",
    val onlineStoreEnabled: Boolean = false,
    val reminderSmsEnabled: Boolean = false,
    val reminderWhatsappEnabled: Boolean = true,
    val reminderPushEnabled: Boolean = true,
    val debtReminderLockScreenMasked: Boolean = true,
    val debtReminderQuietStartHour: Int = 21,
    val debtReminderQuietEndHour: Int = 7,
    val debtOverdueGraceDays: Long = 0L,
    val defaultCreditTermsDays: Long = 14L,
    val debtReminderTemplateEn: String = "Hello {customerName}, friendly reminder from {businessName}: balance of {amount} for {invoiceRef} is due on {dueDate}. Thank you!",
    val debtReminderTemplateSw: String = "Habari {customerName}, ukumbusho kutoka {businessName}: salio la {amount} kwa {invoiceRef} linatakiwa tarehe {dueDate}. Asante!",
    val roundOffStepMinor: Long = 0L,
    val receiptHeaderNote: String = "",
    val receiptFooter: String = "Thank you for your business! Karibu tena.",
    val showLogoOnReceipt: Boolean = true,
    val showQrOnReceipt: Boolean = true,
    val showLogoOnQr: Boolean = false,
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
    val invoicePrintSettingsJson: String = "{}",
    val enableRestaurantModule: Boolean = false,
    val enablePharmacyModule: Boolean = false,
    val enableHrPayroll: Boolean = true,
    val enableAssets: Boolean = true,
    val enableFleet: Boolean = true,
    val enableProjects: Boolean = true,
    val enableQuality: Boolean = true,
    val subscriptionTier: String = "ENTERPRISE", // Legacy Firestore field; all features are unlocked without tiers
    val isSuspended: Boolean = false,
    val taxInclusivePricing: Boolean = false,
    val allowNegativeStock: Boolean = false,
    val requireMobileMoneyRef: Boolean = false,
    val parkedBillStaleHours: Long = 4L,
    val reserveStockForParkedBills: Boolean = false,
    val managerOverridePin: String = "",
    val cashierMaxDiscountPct: Long = 5L,
    val managerMaxDiscountPct: Long = 20L,
    val promoCodes: List<BusinessPromoCode> = BusinessPromoDefaults.codes,
    val loyaltyPointValueMinor: Long = 100L,
    val repeatVisitCouponEveryN: Long = 5L,
    val repeatVisitCouponPercent: Long = 5L,
    val couponValidityDays: Long = 30L,
    val offlineConflictPolicy: String = "RECONCILE", // RECONCILE or ACCEPT_NEGATIVE
    val profitAlertMaxDiscountPct: Long = 20L,
    val profitAlertMinMarginPct: Long = 10L,
    val profitAlertCashVarianceMinor: Long = 500000L,
    val lipaNumber: String = "",
    val lipaNetwork: String = "MPESA", // MPESA, AIRTEL_MONEY, MIXX_BY_YAS, HALOPESA
    val lipaAccountName: String = "",
    val paybillNumber: String = "",
    val paybillAccount: String = "",
    val mobileMoneyFloatTargetMinor: Long = 0L,
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val initialSetupComplete: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun prefixFor(docKey: String): String =
        invoicePrefixes[docKey]?.takeIf { it.isNotBlank() }
            ?: BusinessDefaults.DEFAULT_INVOICE_PREFIXES[docKey]
            ?: docKey.take(3)

    fun profileCompletionPercent(): Int {
        val checks = listOf(
            name.isNotBlank(),
            businessType.isNotBlank(),
            businessCategory.isNotBlank(),
            phone.isNotBlank(),
            email.isNotBlank(),
            address.isNotBlank(),
            tinNumber.isNotBlank(),
            logoBase64.isNotBlank() || logoUrl.isNotBlank(),
            signatureBase64.isNotBlank() || signatureUrl.isNotBlank(),
            description.isNotBlank()
        )
        return (checks.count { it } * 100) / checks.size
    }
}

@Keep
@IgnoreExtraProperties
data class Branch(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val code: String = "",
    val address: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyMeters: Double? = null,
    val phone: String = "",
    val managerName: String = "",
    val isMain: Boolean = false,
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Warehouse(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val name: String = "",
    val location: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyMeters: Double? = null,
    val isDefault: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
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

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val warehouseId: String = "",
    val itemType: String = "PRODUCT", // PRODUCT or SERVICE
    val name: String = "",
    val description: String = "",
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
    val secondaryUnit: String = "",
    val unitConversionFactor: Long = 1L,
    val secondaryStockRemainder: Long = 0L,
    val openingStockQty: Long = 0L,
    val customFields: Map<String, String> = emptyMap(),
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
    /** Public or Firebase Storage download URL used for product/service catalog artwork. */
    val imageUrl: String = "",
    /** Canonical Firebase Storage relative object path (without leading slash). */
    val imageStoragePath: String = "",
    /** Sync state label (NONE, SYNCED, PENDING_UPLOAD, FAILED, MISSING_REMOTE). */
    val imageStatus: String = "",
    /** Epoch ms of last confirmed catalog image update (used for Coil cache busting). */
    val imageUpdatedEpochMs: Long = 0L,
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isService: Boolean get() = itemType.equals("SERVICE", ignoreCase = true)

    fun totalAvailableSecondaryUnits(): Long {
        val factor = unitConversionFactor.coerceAtLeast(1L)
        return (stockQty.coerceAtLeast(0L) * factor) + secondaryStockRemainder.coerceIn(0L, factor - 1L)
    }

    fun formattedStockDisplay(): String {
        if (isService) return "Service"
        val factor = unitConversionFactor.coerceAtLeast(1L)
        return if (secondaryUnit.isNotBlank() && factor > 1L) {
            if (secondaryStockRemainder > 0L) "$stockQty $unit + $secondaryStockRemainder $secondaryUnit"
            else "$stockQty $unit (${stockQty * factor} $secondaryUnit)"
        } else {
            "$stockQty $unit"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class InventoryStocktakeLine(
    val productId: String = "",
    val productName: String = "",
    val expectedQty: Long = 0L,
    val countedQty: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class InventoryStocktake(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val warehouseId: String = "",
    val scheduledDateIso: String = "",
    val status: String = "PENDING_APPROVAL",
    val reason: String = "",
    val lines: List<InventoryStocktakeLine> = emptyList(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val approvedByUid: String = "",
    val approvedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val approvedAt: Timestamp? = null
)

@Keep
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
    val targetWarehouseId: String = "",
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

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String = "",
    val normalizedPhone: String = "",
    val secondaryPhone: String = "",
    val email: String = "",
    val address: String = "",
    val gstinOrTin: String = "",
    val inviteToken: String = "",
    val openingBalanceMinor: Long = 0L,
    val openingBalanceType: String = "RECEIVABLE",
    val category: String = "Retail",
    val customerType: String = "RETAIL", // RETAIL, WHOLESALE, CORPORATE, VIP, REGULAR
    val priceTier: String = "RETAIL",
    val creditEligible: Boolean = true,
    val creditLimitMinor: Long = 0L,
    val outstandingBalanceMinor: Long = 0L,
    val loyaltyPoints: Long = 0L,
    val totalSpentMinor: Long = 0L,
    val totalPaymentsMinor: Long = 0L,
    val lastPaymentEpochMs: Long = 0L,
    val lastPurchaseEpochMs: Long = 0L,
    val preferredContactMethod: String = "WHATSAPP", // WHATSAPP, SMS, CALL, IN_PERSON
    val notes: String = "",
    val status: String = "ACTIVE", // ACTIVE, ON_HOLD, SUSPENDED, DISPUTED
    val recoveryStage: String = "ON_TIME", // ON_TIME, GENTLE_REMINDER, FOLLOW_UP_CALL, PROMISE_MONITORING, CREDIT_HOLD, ESCALATED_NOTICE
    @get:PropertyName("isDisputed") @PropertyName("isDisputed") val isDisputed: Boolean = false,
    val visitCount: Long = 0L,
    val visitCountInitialized: Boolean = false,
    val source: String = "CRM",
    val marketingConsent: Boolean = false,
    val whatsappTransactionalConsent: Boolean = true,
    val whatsappOptedOut: Boolean = false,
    val whatsappPreferredLanguage: String = "hybrid", // en, sw, hybrid
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val preferredMessageLanguage: String = "sw" // sw or en; independent of application language
)

@Keep
@IgnoreExtraProperties
data class RepeatVisitCoupon(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val customerId: String = "",
    val code: String = "",
    val percent: Long = 0L,
    val issuedVisitCount: Long = 0L,
    val expiresAt: Timestamp? = null,
    val usedAt: Timestamp? = null,
    val usedBySaleId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val contactPerson: String = "",
    val phone: String = "",
    val secondaryPhone: String = "",
    val email: String = "",
    val address: String = "",
    val gstinOrTin: String = "",
    val inviteToken: String = "",
    val openingBalanceMinor: Long = 0L,
    val openingBalanceType: String = "PAYABLE",
    val outstandingBalanceMinor: Long = 0L,
    val totalPurchasedMinor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PurchaseLineItem(
    val productId: String = "",
    val productName: String = "",
    val orderedQty: Long = 0L,
    val receivedQty: Long = 0L,
    val unitCostMinor: Long = 0L
)

@Keep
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
    val dueDateIso: String = "",
    val taxEnabled: Boolean = true,
    val taxMinor: Long = 0L,
    val discountMinor: Long = 0L,
    val additionalChargeLabel: String = "",
    val additionalChargeMinor: Long = 0L,
    val roundOffMinor: Long = 0L,
    val totalCostMinor: Long = 0L,
    val paidAmountMinor: Long = 0L,
    val balanceMinor: Long = 0L,
    val invoiceNumber: String = "",
    val notes: String = "",
    val qcStatus: String = "PENDING", // PENDING, PASSED, HOLD, FAILED
    val qcNotes: String = "",
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val receivedByName: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Sale(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val receiptNumber: String = "",
    val invoicePrefix: String = "INV",
    val idempotencyKey: String = "",
    val requestFingerprint: String = "",
    val branchId: String = "",
    val cashierUid: String = "",
    val cashierName: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val repeatVisitCouponCode: String = "",
    val status: String = "COMPLETED",
    val paymentStatus: String = "PAID", // PAID, PARTIALLY_PAID, UNPAID, REFUNDED, CANCELLED
    val dueDateIso: String = "",
    val reminderAtEpochMs: Long = 0L,
    val transactionTimeLabel: String = "",
    val taxEnabled: Boolean = true,
    val subtotalMinor: Long = 0L,
    val discountMinor: Long = 0L,
    val taxMinor: Long = 0L,
    val additionalChargeLabel: String = "",
    val additionalChargeMinor: Long = 0L,
    val roundOffMinor: Long = 0L,
    val totalMinor: Long = 0L,
    val paidMinor: Long = 0L,
    @Deprecated("Use balanceDueMinor or changeDueMinor for the specific receipt amount.")
    val balanceMinor: Long = 0L,
    val balanceDueMinor: Long = 0L,
    val changeDueMinor: Long = 0L,
    val dueAmountMinor: Long = 0L,
    val refundedMinor: Long = 0L,
    val costOfGoodsMinor: Long = 0L,
    val paymentSummary: String = "",
    val syncStatus: String = "SYNCHRONIZED",
    val items: List<Map<String, Any>> = emptyList(),
    val notes: String = "",
    val prescriptionRef: String = "",
    val tableName: String = "",
    val discountAppliedBy: String = "",
    val promoCode: String = "",
    val discountSource: String = "NONE",
    val voidReason: String = "",
    val voidedByUid: String = "",
    val voidedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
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

@Keep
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

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val expenseNumber: String = "",
    val expenseDateIso: String = "",
    val expenseTimeLabel: String = "",
    val firmName: String = "",
    val title: String = "",
    val category: String = "Operations",
    val taxEnabled: Boolean = false,
    val taxMinor: Long = 0L,
    val amountMinor: Long = 0L,
    val balanceMinor: Long = 0L,
    val paymentMethod: String = "CASH",
    val branchId: String = "",
    val recordedByUid: String = "",
    val billedItems: List<Map<String, Any>> = emptyList(),
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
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

@Keep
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

@Keep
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

@Keep
@IgnoreExtraProperties
data class JournalEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val branchId: String = "",
    val entryNumber: String = "",
    val cashSessionId: String = "",
    val sourceType: String = "", // SALE, REFUND, PURCHASE, EXPENSE, ADJUSTMENT
    val sourceId: String = "",
    val description: String = "",
    val totalDebitMinor: Long = 0L,
    val totalCreditMinor: Long = 0L,
    val lines: List<Map<String, Any>> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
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
    val message: String,
    val tabType: String = "APP", // APP or TRANSACTION
    val targetRoute: String = "DASHBOARD",
    val isRead: Boolean = false
)

package space.altavox.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class SaleDocument(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val docType: String = "SALE_ORDER", // SALE_ORDER, PROFORMA, DELIVERY_CHALLAN, RECURRING_INVOICE
    val docNumber: String = "",
    val branchId: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val shippingAddress: String = "",
    val driverName: String = "",
    val vehicleNumber: String = "",
    val dueDateIso: String = "",
    val recurrenceDays: Long = 0L,
    val status: String = "OPEN", // OPEN, DELIVERED, CONVERTED, CANCELLED
    val convertedSaleId: String = "",
    val subtotalMinor: Long = 0L,
    val discountMinor: Long = 0L,
    val taxMinor: Long = 0L,
    val totalMinor: Long = 0L,
    val advancePaidMinor: Long = 0L,
    val items: List<Map<String, Any>> = emptyList(),
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartyPayment(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val direction: String = "IN", // IN (Payment-In from customer), OUT (Payment-Out to supplier)
    val partyType: String = "CUSTOMER", // CUSTOMER, SUPPLIER
    val partyId: String = "",
    val partyName: String = "",
    val branchId: String = "",
    val receiptNumber: String = "",
    val method: String = "CASH", // CASH, BANK_TRANSFER, MPESA, CHEQUE
    val bankAccountId: String = "",
    val referenceNo: String = "",
    val linkedDocId: String = "",
    val invoiceAllocations: List<Map<String, Any>> = emptyList(),
    val amountMinor: Long = 0L,
    val notes: String = "",
    val idempotencyKey: String = "",
    val status: String = "CONFIRMED", // CONFIRMED, REVERSED
    @get:PropertyName("isReversalEntry") @PropertyName("isReversalEntry") val isReversalEntry: Boolean = false,
    val reversalDocId: String = "",
    val reversedByUid: String = "",
    val reversedByName: String = "",
    val reversedAtEpochMs: Long = 0L,
    val reversalReason: String = "",
    val recordedByUid: String = "",
    val recordedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DebtReminder(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val saleId: String = "",
    val receiptNumber: String = "",
    val title: String = "",
    val message: String = "",
    val channel: String = "PUSH", // PUSH, WHATSAPP, SMS, CALL
    val scheduledEpochMs: Long = 0L,
    val dueDateIso: String = "",
    val amountDueMinor: Long = 0L,
    val status: String = "SCHEDULED", // SCHEDULED, SNOOZED, SENT, DISMISSED, CANCELLED
    val snoozedUntilEpochMs: Long = 0L,
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromiseToPay(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val customerId: String = "",
    val customerName: String = "",
    val saleId: String = "",
    val receiptNumber: String = "",
    val promisedAmountMinor: Long = 0L,
    val fulfilledAmountMinor: Long = 0L,
    val promisedDateIso: String = "",
    val status: String = "OPEN", // OPEN, KEPT, PARTIAL, MISSED, CANCELLED
    val note: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    val resolvedAtEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DebtFollowUpAction(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val customerId: String = "",
    val customerName: String = "",
    val saleId: String = "",
    val channel: String = "WHATSAPP", // CALL, SMS, WHATSAPP, IN_PERSON, NOTE, STAGE_CHANGE
    val outcome: String = "REMINDER_SENT", // REMINDER_SENT, SPOKE_WITH_CUSTOMER, PROMISE_RECORDED, NO_ANSWER, DISPUTED, ESCALATED
    val recoveryStage: String = "",
    val messagePreview: String = "",
    val note: String = "",
    val performedByUid: String = "",
    val performedByName: String = "",
    val actionEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PurchaseReturn(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val returnNumber: String = "",
    val purchaseId: String = "",
    val poNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val branchId: String = "",
    val reason: String = "",
    val totalAmountMinor: Long = 0L,
    val refundReceivedMinor: Long = 0L,
    val items: List<Map<String, Any>> = emptyList(),
    val recordedByUid: String = "",
    val recordedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val bankName: String = "",
    val accountName: String = "",
    val accountNumber: String = "",
    val branchName: String = "",
    val balanceMinor: Long = 0L,
    val openingBalanceMinor: Long = 0L,
    val isDefault: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BankTransaction(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val bankAccountId: String = "",
    val bankName: String = "",
    val type: String = "DEPOSIT", // OPENING, DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT, PAYMENT_IN, PAYMENT_OUT, CHEQUE_CLEAR
    val amountMinor: Long = 0L,
    val referenceNo: String = "",
    val description: String = "",
    val reconciled: Boolean = false,
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChequeEntry(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val chequeNumber: String = "",
    val direction: String = "RECEIVED", // RECEIVED, ISSUED
    val partyName: String = "",
    val partyId: String = "",
    val bankName: String = "",
    val bankAccountId: String = "",
    val amountMinor: Long = 0L,
    val dueDateIso: String = "",
    val status: String = "PENDING", // PENDING, CLEARED, BOUNCED
    val notes: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OtherIncome(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "Commission",
    val amountMinor: Long = 0L,
    val paymentMethod: String = "CASH",
    val bankAccountId: String = "",
    val branchId: String = "",
    val notes: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoreOrder(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val orderNumber: String = "",
    val branchId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val deliveryAddress: String = "",
    val fulfilmentType: String = "DELIVERY", // PICKUP, DELIVERY
    val status: String = "NEW", // NEW, CONFIRMED, PACKED, DISPATCHED, DELIVERED, CONVERTED, CANCELLED
    val convertedSaleId: String = "",
    val items: List<Map<String, Any>> = emptyList(),
    val totalMinor: Long = 0L,
    val paymentNote: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoanAccount(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val direction: String = "TAKEN", // TAKEN (liability) or GIVEN (asset)
    val lenderName: String = "",
    val accountName: String = "",
    val principalMinor: Long = 0L,
    val outstandingMinor: Long = 0L,
    val interestRateBps: Long = 0L,
    val tenureMonths: Long = 12L,
    val emiMinor: Long = 0L,
    val startDateIso: String = "",
    val dueDateIso: String = "",
    val installments: List<Map<String, Any>> = emptyList(),
    val status: String = "ACTIVE", // ACTIVE, CLOSED
    val notes: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartyItemRate(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val partyId: String = "",
    val partyType: String = "CUSTOMER", // CUSTOMER, SUPPLIER
    val partyName: String = "",
    val productId: String = "",
    val productName: String = "",
    val customRateMinor: Long = 0L,
    val discountBps: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PartyTransfer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val transferNumber: String = "",
    val fromPartyType: String = "CUSTOMER",
    val fromPartyId: String = "",
    val fromPartyName: String = "",
    val toPartyType: String = "SUPPLIER",
    val toPartyId: String = "",
    val toPartyName: String = "",
    val amountMinor: Long = 0L,
    val journalEntryId: String = "",
    val notes: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaxRate(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val rateBps: Long = 1800L,
    val taxType: String = "PERCENTAGE", // PERCENTAGE or FIXED
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaxGroup(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val componentRateIds: List<String> = emptyList(),
    val combinedRateBps: Long = 0L,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotificationRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val tabType: String = "APP", // APP or TRANSACTION
    val severity: String = "INFO", // INFO, WARNING, CRITICAL
    val category: String = "System",
    val title: String = "",
    val message: String = "",
    val targetRoute: String = "DASHBOARD",
    val isRead: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlobalAnnouncement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val swahiliTitle: String = "",
    val swahiliMessage: String = "",
    val severity: String = "INFO",
    val targetRoute: String = "DASHBOARD",
    val status: String = "PUBLISHED", // PUBLISHED or ARCHIVED
    val createdByUid: String = "",
    val createdByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
) {
    fun localizedTitle(isSwahili: Boolean): String =
        if (isSwahili) swahiliTitle.ifBlank { title }.ifBlank { "Tangazo la jukwaa" } else title

    fun localizedMessage(isSwahili: Boolean): String =
        if (isSwahili) swahiliMessage.ifBlank { message }.ifBlank { "Hakuna maelezo ya ziada." } else message
}

@Keep
@IgnoreExtraProperties
data class AppReleaseInfo(
    @DocumentId val id: String = "",
    val platform: String = "android",
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val minSupportedVersionCode: Long = 1L,
    val releaseChannel: String = "MAIN_CI",
    val commitSha: String = "",
    val releaseNotes: String = "",
    val downloadUrl: String = "",
    val playStoreUrl: String = "",
    val altavoxDownloadUrl: String = "",
    val portalUrl: String = "",
    val sha256Checksum: String = "",
    val aabSha256Checksum: String = "",
    val signatureVerified: Boolean = false,
    val publishedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isNewerThan(installedVersionCode: Int): Boolean =
        latestVersionCode > installedVersionCode.toLong()

    fun isBelowMinimum(installedVersionCode: Int): Boolean =
        minSupportedVersionCode > installedVersionCode.toLong()

    fun hasVerifiedSha256(): Boolean =
        sha256Checksum.trim().matches(SHA256_REGEX)

    fun shortSha256(): String =
        sha256Checksum.trim().lowercase().take(12)

    fun resolveUpdateUrl(): String =
        downloadUrl.takeIf { it.startsWith("https://") }
            ?: playStoreUrl.takeIf { it.startsWith("https://") }
            ?: altavoxDownloadUrl.takeIf { it.startsWith("https://") }
            ?: "https://play.google.com/store/apps/details?id=${AppBrand.PACKAGE_ID}"

    companion object {
        private val SHA256_REGEX = Regex("^[0-9a-fA-F]{64}$")
    }
}

data class ReturnLineItem(
    val productId: String,
    val name: String,
    val sku: String = "",
    val soldQty: Long,
    val returnedQty: Long,
    val unitPriceMinor: Long,
    val unitCostMinor: Long,
    val disposition: String = "SELLABLE" // SELLABLE, DAMAGED, EXPIRED, NO_RESTOCK
) {
    val lineRefundMinor: Long get() = (unitPriceMinor * returnedQty).coerceAtLeast(0L)
    val lineCogsRestoreMinor: Long
        get() = if (disposition == "SELLABLE") (unitCostMinor * returnedQty).coerceAtLeast(0L) else 0L

    fun toMap(): Map<String, Any> = mapOf(
        "productId" to productId,
        "name" to name.take(140),
        "sku" to sku.take(64),
        "soldQty" to soldQty,
        "returnedQty" to returnedQty,
        "unitPriceMinor" to unitPriceMinor,
        "unitCostMinor" to unitCostMinor,
        "disposition" to disposition
    )
}

data class PurchaseLineInput(
    val product: Product,
    val orderedQty: Long,
    val unitCostMinor: Long,
    val discountMinor: Long = 0L,
    val taxRateBps: Long = product.taxRateBps
)

data class GrnReceiveLineInput(
    val productId: String,
    val receiveNowQty: Long
)

data class StockCountLineInput(
    val productId: String,
    val countedQty: Long
)

@Keep
@IgnoreExtraProperties
data class BusinessVaultGoal(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val category: String = "TAX_RESERVE", // TAX_RESERVE, RESTOCK, RENT, PAYROLL, EMERGENCY, CUSTOM
    val targetAmountMinor: Long = 0L,
    val savedAmountMinor: Long = 0L,
    val unlockDateIso: String = "",
    val lockedUntilGoal: Boolean = true,
    val status: String = "ACTIVE", // ACTIVE, COMPLETED, UNLOCKED
    val lastContributionMethod: String = "MPESA",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

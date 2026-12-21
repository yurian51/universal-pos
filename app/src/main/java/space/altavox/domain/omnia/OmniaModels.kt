package space.altavox.domain.omnia

import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosPermission

/**
 * Canonical catalog of business entities supported by the Omnia Action Engine.
 */
enum class OmniaEntityType(val labelEn: String, val labelSw: String) {
    PRODUCT("Product", "Bidhaa"),
    SERVICE("Service", "Huduma"),
    SALE("Sale", "Mauzo"),
    OFFLINE_SALE("Offline Sale", "Mauzo ya Nje ya Mtandao"),
    EXPENSE("Expense", "Matumizi"),
    OFFLINE_EXPENSE("Offline Expense", "Matumizi ya Nje ya Mtandao"),
    CUSTOMER("Customer", "Mteja"),
    DEBTOR("Debtor", "Mdaiwa"),
    SUPPLIER("Supplier", "Msambazaji"),
    PURCHASE_ORDER("Purchase Order", "Oda ya Manunuzi"),
    PAYMENT("Payment", "Malipo"),
    PARTY_PAYMENT("Party Payment", "Malipo ya Mhusika"),
    STOCK_MOVEMENT("Stock Movement", "Mwendo wa Stoo"),
    STOCK_TRANSFER("Stock Transfer", "Uhamisho wa Stoo"),
    SALE_DOCUMENT("Sale Document", "Hati ya Mauzo"),
    SERVICE_ORDER("Service Order", "Oda ya Huduma"),
    EMPLOYEE("Employee", "Mfanyakazi"),
    WAREHOUSE("Warehouse", "Ghala"),
    BRANCH("Branch", "Tawi"),
    BACKUP("Backup", "Hifadhi Nakala"),
    STORE_ORDER("Online Order", "Oda ya Mtandaoni"),
    DEVICE("Device", "Kifaa");

    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn

    val isFinancialLedgerEntity: Boolean
        get() = this == SALE || this == PAYMENT || this == PARTY_PAYMENT || this == EXPENSE
}

/**
 * The ten standardized Omnia contextual action categories (A–J).
 */
enum class OmniaActionCategory(
    val code: String,
    val labelEn: String,
    val labelSw: String,
    val sortOrder: Int,
    val isDestructiveGroup: Boolean = false
) {
    VIEW_INSPECT("A", "View & Inspect", "Tazama na Kagua", 1),
    EDIT_MODIFY("B", "Edit & Modify", "Hariri na Badili", 2),
    CREATE_DUPLICATE("C", "Create & Duplicate", "Unda na Nakili", 3),
    WORKFLOW_OPERATIONS("E", "Workflow & Operations", "Mtiririko wa Kazi", 4),
    TRANSFER_MOVEMENT("F", "Transfer & Movement", "Uhamisho na Mwendo", 5),
    SHARE_EXPORT("G", "Share & Export", "Shiriki na Hamisha", 6),
    HISTORY_AUDIT("H", "History & Audit", "Historia na Ukaguzi", 7),
    SECURITY_CONTROL("I", "Security & Control", "Usalama na Udhibiti", 8),
    SYSTEM_UTILITIES("J", "Utilities & Sync", "Zana na Usawazishaji", 9),
    DELETE_LIFECYCLE("D", "Lifecycle & Delete", "Mzunguko na Kufuta", 10, isDestructiveGroup = true);

    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn
}

/**
 * Twelve-state command execution lifecycle for Omnia actions.
 */
enum class OmniaActionState(val isTerminal: Boolean) {
    CREATED(false),
    VALIDATING(false),
    AWAITING_PERMISSION(false),
    AWAITING_APPROVAL(false),
    READY(false),
    EXECUTING(false),
    COMPLETED(true),
    FAILED(false),
    CANCELLED(true),
    REQUIRES_RETRY(false),
    REQUIRES_RECONCILIATION(false),
    REVERSED(true);

    val isPending: Boolean
        get() = this == CREATED || this == VALIDATING || this == AWAITING_PERMISSION ||
            this == AWAITING_APPROVAL || this == READY || this == EXECUTING ||
            this == REQUIRES_RETRY || this == REQUIRES_RECONCILIATION
}

enum class OmniaRiskLevel(val sortOrder: Int) {
    LOW(1),
    MEDIUM(2),
    HIGH(3),
    CRITICAL(4)
}

enum class OmniaConfirmationPolicy(val severity: Int) {
    NONE(0),
    SIMPLE(1),
    REASON_REQUIRED(2),
    DOUBLE_CONFIRM(3)
}

enum class OmniaOfflineCapability {
    LOCAL_ONLY,
    OFFLINE_QUEUED,
    ONLINE_PREFERRED,
    ONLINE_REQUIRED
}

enum class OmniaRollbackStrategy {
    NONE,
    VERSION_SNAPSHOT,
    COMPENSATING_ACTION,
    STATE_TOGGLE
}

/**
 * Domain-pure icon identifiers mapped to Material icons in the UI layer.
 */
enum class OmniaActionIcon {
    VISIBILITY,
    HISTORY,
    EDIT,
    TUNE,
    CONTENT_COPY,
    ADD_SHOPPING_CART,
    INVENTORY,
    SWAP_HORIZ,
    ARCHIVE,
    RESTORE,
    DELETE,
    RECEIPT,
    SHARE,
    PRINT,
    PAYMENTS,
    UNDO,
    BLOCK,
    SYNC,
    CALL,
    CHAT,
    NOTIFICATIONS,
    CHECK_CIRCLE,
    LOCAL_SHIPPING,
    CANCEL,
    DESCRIPTION,
    TABLE_CHART,
    CODE,
    QR_CODE,
    PUSH_PIN,
    STAR,
    FLAG,
    LOCK,
    LOCK_OPEN,
    NOTE_ADD,
    LABEL,
    COPY_ALL,
    BACKUP,
    PERSON_OFF,
    PERSON,
    DASHBOARD,
    SECURITY,
    STOREFRONT,
    CLOUD_SYNC,
    ACCOUNT_BALANCE
}

sealed interface OmniaAvailability {
    data object Available : OmniaAvailability
    data object Hidden : OmniaAvailability
    data class Disabled(val reason: String) : OmniaAvailability
}

/**
 * Strongly typed identifier for a registered Universal/Omnia action (dot-separated lowercase).
 */
@JvmInline
value class UniversalActionId(val value: String) {
    init {
        require(value.isNotBlank()) { "UniversalActionId must not be blank" }
    }

    override fun toString(): String = value

    companion object {
        val VALID_PATTERN: Regex = Regex("^[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+$")
    }
}

/**
 * Declarative, inspectable preconditions evaluated before an action is shown or enabled.
 */
sealed interface OmniaActionPrecondition {
    fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability

    data object RequiresActive : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.isActive) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data object RequiresInactive : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (!record.isActive) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data object RequiresLocked : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (context.annotation?.isLocked == true) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data object RequiresUnlocked : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (context.annotation?.isLocked == true) OmniaAvailability.Hidden else OmniaAvailability.Available
    }

    data class StatusIn(val statuses: Set<String>) : OmniaActionPrecondition {
        private val normalized = statuses.mapTo(HashSet()) { it.uppercase() }
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.status.uppercase() in normalized) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data class StatusNotIn(val statuses: Set<String>) : OmniaActionPrecondition {
        private val normalized = statuses.mapTo(HashSet()) { it.uppercase() }
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.status.uppercase() in normalized) OmniaAvailability.Hidden else OmniaAvailability.Available
    }

    data class HasPhone(val includeSecondary: Boolean = true) : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability {
            val present = record.primaryPhone.isNotBlank() ||
                (includeSecondary && record.secondaryPhone.isNotBlank())
            return if (present) OmniaAvailability.Available else OmniaAvailability.Hidden
        }
    }

    data object AmountPositive : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.amountMinor > 0L) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data class AmountZero(
        val disabledEn: String,
        val disabledSw: String
    ) : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.amountMinor > 0L) {
                OmniaAvailability.Disabled(if (context.isSwahili) disabledSw else disabledEn)
            } else {
                OmniaAvailability.Available
            }
    }

    data class NumericHintPositive(val key: String) : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if ((record.numericHints[key] ?: 0L) > 0L) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data class FieldBlank(val key: String) : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.fields[key].isNullOrBlank()) OmniaAvailability.Available else OmniaAvailability.Hidden
    }

    data class NotSelf(
        val disabledEn: String,
        val disabledSw: String
    ) : OmniaActionPrecondition {
        override fun evaluate(record: OmniaRecordRef, context: OmniaActionContext): OmniaAvailability =
            if (record.ownerUid.isNotBlank() && record.ownerUid == context.actorUid) {
                OmniaAvailability.Disabled(if (context.isSwahili) disabledSw else disabledEn)
            } else {
                OmniaAvailability.Available
            }
    }
}

/**
 * Immutable lightweight snapshot representing any record passed into the Omnia menu or executor.
 */
data class OmniaRecordRef(
    val entityType: OmniaEntityType,
    val entityId: String,
    val title: String,
    val subtitle: String = "",
    val status: String = "",
    val referenceCode: String = "",
    val branchId: String = "",
    val ownerUid: String = "",
    val amountMinor: Long = 0L,
    val secondaryPhone: String = "",
    val primaryPhone: String = "",
    val createdEpochMs: Long = 0L,
    val updatedEpochMs: Long = 0L,
    val isFinalized: Boolean = false,
    val isActive: Boolean = true,
    val isOfflineQueued: Boolean = false,
    val fields: Map<String, String> = emptyMap(),
    val numericHints: Map<String, Long> = emptyMap()
) {
    val compositeKey: String get() = "${entityType.name}:$entityId"
}

data class OmniaRecordNote(
    val id: String,
    val text: String,
    val authorUid: String,
    val authorName: String,
    val createdEpochMs: Long
)

data class OmniaRecordAnnotation(
    val entityType: OmniaEntityType,
    val entityId: String,
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val isWatched: Boolean = false,
    val isLocked: Boolean = false,
    val lockedByUid: String = "",
    val lockedByName: String = "",
    val isFlagged: Boolean = false,
    val flagReason: String = "",
    val tags: List<String> = emptyList(),
    val notes: List<OmniaRecordNote> = emptyList(),
    val updatedEpochMs: Long = 0L
)

data class OmniaActionPolicyConfig(
    val actionId: String,
    val enabled: Boolean = true,
    val requireConfirmationOverride: OmniaConfirmationPolicy? = null,
    val requireApproval: Boolean = false,
    val approvalThresholdMinor: Long = 0L,
    val maxBulkItems: Int = DEFAULT_MAX_BULK_ITEMS,
    val allowSelfApproval: Boolean = false,
    val retentionDays: Int = DEFAULT_RETENTION_DAYS,
    val version: Int = 1,
    val updatedByUid: String = "",
    val updatedEpochMs: Long = 0L
) {
    companion object {
        const val DEFAULT_MAX_BULK_ITEMS = 25
        const val ABSOLUTE_MAX_BULK_ITEMS = 50
        const val DEFAULT_RETENTION_DAYS = 365
    }
}

data class OmniaActionContext(
    val businessId: String,
    val branchId: String,
    val actorUid: String,
    val actorName: String,
    val actorRoleRaw: String = "",
    val isOwner: Boolean = false,
    val isPlatformAdmin: Boolean = false,
    val member: BusinessMember? = null,
    val isOfflineMode: Boolean = false,
    val hasInternet: Boolean = true,
    val currency: String = "TZS",
    val language: String = "en",
    val hideAmounts: Boolean = false,
    val policyOverrides: Map<String, OmniaActionPolicyConfig> = emptyMap(),
    val annotation: OmniaRecordAnnotation? = null,
    val duplicateHintCount: Int = 0
) {
    val isSwahili: Boolean get() = language == "sw"
}

data class OmniaActionDefinition(
    val actionId: String,
    val moduleId: String,
    val entityTypes: Set<OmniaEntityType>,
    val category: OmniaActionCategory,
    val labelEn: String,
    val labelSw: String,
    val descriptionEn: String = "",
    val descriptionSw: String = "",
    val icon: OmniaActionIcon,
    val riskLevel: OmniaRiskLevel = OmniaRiskLevel.LOW,
    val confirmationPolicy: OmniaConfirmationPolicy = OmniaConfirmationPolicy.NONE,
    val offlineCapability: OmniaOfflineCapability = OmniaOfflineCapability.LOCAL_ONLY,
    val rollbackStrategy: OmniaRollbackStrategy = OmniaRollbackStrategy.NONE,
    val requiredPermissions: Set<PosPermission> = emptySet(),
    val anyOfPermissions: Set<PosPermission> = emptySet(),
    val isMutating: Boolean = false,
    val isDestructive: Boolean = false,
    val isOrdinaryEdit: Boolean = false,
    val isHardDelete: Boolean = false,
    val supportsBulk: Boolean = false,
    val isProtectedInvariant: Boolean = false,
    val keywords: Set<String> = emptySet(),
    val shortcutHint: String = "",
    val preconditions: List<OmniaActionPrecondition> = emptyList(),
    val availability: (OmniaRecordRef, OmniaActionContext) -> OmniaAvailability = { _, _ ->
        OmniaAvailability.Available
    }
) {
    val typedId: UniversalActionId get() = UniversalActionId(actionId)
    val allReferencedPermissions: Set<PosPermission> get() = requiredPermissions + anyOfPermissions
    fun label(isSwahili: Boolean): String = if (isSwahili) labelSw else labelEn
    fun description(isSwahili: Boolean): String = if (isSwahili) descriptionSw else descriptionEn
}

data class OmniaResolvedAction(
    val definition: OmniaActionDefinition,
    val enabled: Boolean,
    val disabledReason: String = "",
    val requiresApproval: Boolean = false,
    val approvalReason: String = "",
    val effectiveConfirmation: OmniaConfirmationPolicy = definition.confirmationPolicy,
    val isRecommended: Boolean = false,
    val recommendationReason: String = ""
)

data class OmniaActionResult(
    val executionId: String,
    val actionId: String,
    val entityType: OmniaEntityType,
    val entityId: String,
    val state: OmniaActionState,
    val message: String,
    val reversible: Boolean = false,
    val createdVersionId: String? = null,
    val approvalRequestId: String? = null,
    val errorCode: String? = null
)

enum class OmniaFieldDiffType { ADDED, REMOVED, CHANGED }

data class OmniaFieldDiff(
    val field: String,
    val beforeValue: String?,
    val afterValue: String?,
    val type: OmniaFieldDiffType
)

data class OmniaVersionDiff(
    val fromVersion: Int,
    val toVersion: Int,
    val changes: List<OmniaFieldDiff>
) {
    val isEmpty: Boolean get() = changes.isEmpty()
}

data class OmniaRecommendation(
    val actionId: String,
    val badgeEn: String,
    val badgeSw: String,
    val reasonEn: String,
    val reasonSw: String,
    val priority: Int = 10
) {
    fun badge(isSwahili: Boolean): String = if (isSwahili) badgeSw else badgeEn
    fun reason(isSwahili: Boolean): String = if (isSwahili) reasonSw else reasonEn
}

data class OmniaBulkPreview(
    val action: OmniaActionDefinition,
    val totalSelected: Int,
    val eligibleRecords: List<OmniaRecordRef>,
    val skippedRecords: List<Pair<OmniaRecordRef, String>>,
    val maxAllowed: Int,
    val truncatedCount: Int = 0
)

data class OmniaBulkItemResult(
    val record: OmniaRecordRef,
    val result: OmniaActionResult
)

data class OmniaBulkExecutionSummary(
    val actionId: String,
    val totalAttempted: Int,
    val succeeded: Int,
    val queuedForApproval: Int,
    val failed: Int,
    val results: List<OmniaBulkItemResult>
)

/**
 * Strongly typed canonical action identifiers shared across registry, advisor, dispatcher, and tests.
 */
object OmniaIds {
    // Universal (cross-entity)
    const val INSPECT_RECORD = "universal.inspect"
    const val VIEW_HISTORY = "universal.view_history"
    const val ADD_NOTE = "universal.add_note"
    const val MANAGE_TAGS = "universal.manage_tags"
    const val COPY_REFERENCE = "universal.copy_reference"
    const val SHARE_SUMMARY = "universal.share_summary"
    const val EXPORT_CSV = "universal.export_csv"
    const val EXPORT_JSON = "universal.export_json"
    const val GENERATE_QR = "universal.generate_qr"
    const val PIN_RECORD = "universal.pin"
    const val FAVORITE_RECORD = "universal.favorite"
    const val FLAG_RECORD = "universal.flag"
    const val LOCK_RECORD = "universal.lock"
    const val UNLOCK_RECORD = "universal.unlock"
    const val OPEN_ACTION_CENTER = "universal.open_action_center"

    // Products & Services
    const val PRODUCT_QUICK_EDIT = "product.quick_edit"
    const val PRODUCT_FULL_EDIT = "product.full_edit"
    const val PRODUCT_DUPLICATE = "product.duplicate"
    const val PRODUCT_ADJUST_STOCK = "product.adjust_stock"
    const val PRODUCT_TRANSFER_STOCK = "product.transfer_stock"
    const val PRODUCT_ADD_TO_CART = "product.add_to_cart"
    const val PRODUCT_ARCHIVE = "product.archive"
    const val PRODUCT_RESTORE = "product.restore"
    const val PRODUCT_SYNC_BRANCHES = "product.sync_branches"

    // Sales & Offline Queue
    const val SALE_VIEW_RECEIPT = "sale.view_receipt"
    const val SALE_SHARE_RECEIPT = "sale.share_receipt"
    const val SALE_PRINT_RECEIPT = "sale.print_receipt"
    const val SALE_COLLECT_PAYMENT = "sale.collect_payment"
    const val SALE_REFUND = "sale.refund"
    const val SALE_VOID = "sale.void"
    const val SALE_OPEN_LEDGER = "sale.open_ledger"
    const val OFFLINE_RETRY_SYNC = "offline.retry_sync"
    const val OFFLINE_DISMISS = "offline.dismiss"
    const val SYNC_QUEUE_NOW = "system.sync_queue_now"

    // Expenses
    const val EXPENSE_DUPLICATE = "expense.duplicate"
    const val EXPENSE_OPEN_FINANCE = "expense.open_finance"

    // Customers & Debtors
    const val CUSTOMER_QUICK_EDIT = "customer.quick_edit"
    const val CUSTOMER_CALL = "customer.call"
    const val CUSTOMER_WHATSAPP = "customer.whatsapp"
    const val CUSTOMER_RECORD_PAYMENT = "customer.record_payment"
    const val CUSTOMER_SCHEDULE_REMINDER = "customer.schedule_reminder"
    const val CUSTOMER_OPEN_LEDGER = "customer.open_ledger"
    const val CUSTOMER_DELETE = "customer.delete"

    // Suppliers & Purchase Orders
    const val SUPPLIER_QUICK_EDIT = "supplier.quick_edit"
    const val SUPPLIER_CALL = "supplier.call"
    const val SUPPLIER_DELETE = "supplier.delete"
    const val PO_APPROVE = "po.approve"
    const val PO_RECEIVE_GOODS = "po.receive_goods"
    const val PO_OPEN_PAYMENTS = "po.open_payments"

    // Payments
    const val PAYMENT_OPEN_RECONCILE = "payment.open_reconcile"
    const val PAYMENT_MARK_CONFIRMED = "payment.mark_confirmed"
    const val FIMIPAY_VERIFY_STATUS = "payment.fimipay.verify_status"
    const val FIMIPAY_REQUEST_REFUND = "payment.fimipay.request_refund"
    const val FIMIPAY_EXPORT_AUDIT = "payment.fimipay.export_audit"

    // Stock Transfers, Warehouses & Branches
    const val TRANSFER_APPROVE = "transfer.approve"
    const val TRANSFER_DISPATCH = "transfer.dispatch"
    const val TRANSFER_RECEIVE = "transfer.receive"
    const val TRANSFER_CANCEL = "transfer.cancel"
    const val WAREHOUSE_QUICK_EDIT = "warehouse.quick_edit"
    const val BRANCH_QUICK_EDIT = "branch.quick_edit"

    // Sale Documents & Service Orders
    const val DOC_DUPLICATE = "doc.duplicate"
    const val DOC_MARK_DELIVERED = "doc.mark_delivered"
    const val DOC_MARK_CANCELLED = "doc.mark_cancelled"
    const val SERVICE_ORDER_ADD_TO_CART = "service_order.add_to_cart"
    const val SERVICE_ORDER_MARK_READY = "service_order.mark_ready"
    const val SERVICE_ORDER_MARK_COMPLETED = "service_order.mark_completed"
    const val SERVICE_ORDER_CANCEL = "service_order.cancel"

    // Staff, Backups, Devices & Store
    const val EMPLOYEE_TOGGLE_ACTIVE = "employee.toggle_active"
    const val EMPLOYEE_DELETE = "employee.delete"
    const val BACKUP_OPEN_SETTINGS = "backup.open_settings"
    const val DEVICE_OPEN_SECURITY = "device.open_security"
    const val STORE_ORDER_OPEN = "store_order.open"
}

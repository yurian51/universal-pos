package space.altavox.domain.actions

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product

enum class ActionRecordType(val labelEn: String, val labelSw: String, val isFinancialImmutable: Boolean = false) {
    PRODUCT("Product", "Bidhaa"),
    SERVICE("Service", "Huduma"),
    SALE("Sale", "Mauzo", isFinancialImmutable = true),
    EXPENSE("Expense", "Matumizi", isFinancialImmutable = true),
    CUSTOMER("Customer", "Mteja"),
    SUPPLIER("Supplier", "Msambazaji"),
    PURCHASE_ORDER("Purchase Order", "Agizo la Manunuzi"),
    STOCK_TRANSFER("Stock Transfer", "Uhamisho wa Stoo")
}

enum class ActionCommandId {
    EDIT,
    ADJUST_STOCK,
    DUPLICATE,
    QUARANTINE_TOGGLE,
    ARCHIVE,
    RESTORE,
    LOCK,
    UNLOCK,
    ADD_NOTE,
    VIEW_VERSIONS,
    VIEW_HISTORY,
    EXPORT_JSON,
    SHARE_SUMMARY,
    OPEN_QR,
    CUSTOM
}

/**
 * Closed allowlist of safe operations admins can compose inside Action Builder.
 * Arbitrary scripts or dynamic code execution are intentionally prohibited.
 */
enum class SafeCustomOperation(
    val labelEn: String,
    val labelSw: String,
    val descriptionEn: String,
    val defaultPermission: PosPermission
) {
    ADD_INTERNAL_NOTE(
        labelEn = "Add Internal Note",
        labelSw = "Ongeza Maelezo ya Ndani",
        descriptionEn = "Posts a templated internal note into the record timeline.",
        defaultPermission = PosPermission.MANAGE_INVENTORY
    ),
    FLAG_FOR_REVIEW(
        labelEn = "Flag for Manager Review",
        labelSw = "Weka Alama ya Ukaguzi",
        descriptionEn = "Logs a high-visibility review flag and note in the audit trail.",
        defaultPermission = PosPermission.MANAGE_INVENTORY
    ),
    LOCK_RECORD(
        labelEn = "Lock Record",
        labelSw = "Funga Kumbukumbu",
        descriptionEn = "Locks the record to prevent edits until an authorized manager unlocks it.",
        defaultPermission = PosPermission.MANAGE_SETTINGS
    ),
    UNLOCK_RECORD(
        labelEn = "Unlock Record",
        labelSw = "Fungua Kumbukumbu",
        descriptionEn = "Removes an existing lock with mandatory audit logging.",
        defaultPermission = PosPermission.MANAGE_SETTINGS
    ),
    ARCHIVE_RECORD(
        labelEn = "Archive to Recycle Bin",
        labelSw = "Hifadhi Kwenye Recycle Bin",
        descriptionEn = "Soft-archives the record so it can be safely restored later.",
        defaultPermission = PosPermission.MANAGE_INVENTORY
    ),
    EXPORT_RECORD_JSON(
        labelEn = "Export Snapshot JSON",
        labelSw = "Hamisha JSON",
        descriptionEn = "Shares a structured JSON snapshot of the record with metadata.",
        defaultPermission = PosPermission.VIEW_REPORTS
    );

    companion object {
        fun fromStored(raw: String): SafeCustomOperation? =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
    }
}

enum class RecordNoteType(val labelEn: String, val labelSw: String) {
    COMMENT("Comment", "Maoni"),
    INTERNAL_NOTE("Internal Note", "Maelezo ya Ndani"),
    APPROVAL_NOTE("Approval Note", "Uthibitisho"),
    DISPUTE_NOTE("Dispute / Issue", "Malalamiko / Tatizo");

    companion object {
        fun fromStored(raw: String): RecordNoteType =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: INTERNAL_NOTE
    }
}

data class ResolvedRecordAction(
    val id: ActionCommandId,
    val labelEn: String,
    val labelSw: String,
    val enabled: Boolean = true,
    val disabledReasonEn: String = "",
    val disabledReasonSw: String = "",
    val isDestructive: Boolean = false,
    val customActionId: String? = null,
    val customOperation: SafeCustomOperation? = null
)

data class FieldDiffEntry(
    val field: String,
    val beforeValue: String,
    val afterValue: String
)

data class RecordActionContext(
    val businessId: String,
    val recordType: ActionRecordType,
    val recordId: String,
    val title: String,
    val subtitle: String = "",
    val isActive: Boolean = true,
    val isLocked: Boolean = false,
    val isQuarantined: Boolean = false,
    val snapshotJson: String = "{}",
    val shareSummaryText: String = "",
    val permissions: Set<PosPermission> = emptySet(),
    val canUnlock: Boolean = false
)

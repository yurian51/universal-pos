package space.altavox.domain.actions

import org.json.JSONArray
import org.json.JSONObject
import space.altavox.data.local.CustomActionDefinitionEntity
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.Product

/**
 * Resolves contextual actions dynamically based on record type, active/lock status,
 * financial immutability rules, RBAC permissions, and admin-defined safe custom actions.
 */
object ActionAvailabilityResolver {

    fun resolveActions(
        context: RecordActionContext,
        customActions: List<CustomActionDefinitionEntity> = emptyList()
    ): List<ResolvedRecordAction> {
        val perms = context.permissions
        val canManageRecord = when (context.recordType) {
            ActionRecordType.PRODUCT, ActionRecordType.SERVICE -> PosPermission.MANAGE_INVENTORY in perms
            ActionRecordType.SALE -> PosPermission.VOID_SALE in perms
            ActionRecordType.EXPENSE -> PosPermission.ACCESS_FINANCIALS in perms
            ActionRecordType.CUSTOMER -> PosPermission.MANAGE_CREDIT_LIMITS in perms || PosPermission.CREATE_SALES in perms
            ActionRecordType.SUPPLIER, ActionRecordType.PURCHASE_ORDER, ActionRecordType.STOCK_TRANSFER ->
                PosPermission.MANAGE_INVENTORY in perms
        }
        val canLockUnlock = context.canUnlock ||
            PosPermission.MANAGE_SETTINGS in perms ||
            PosPermission.MANAGE_EMPLOYEES in perms
        val canExport = PosPermission.VIEW_REPORTS in perms || canManageRecord
        val immutable = context.recordType.isFinancialImmutable

        val actions = mutableListOf<ResolvedRecordAction>()

        if (!immutable) {
            actions += ResolvedRecordAction(
                id = ActionCommandId.EDIT,
                labelEn = if (context.recordType == ActionRecordType.SERVICE) "Edit Service" else "Edit",
                labelSw = if (context.recordType == ActionRecordType.SERVICE) "Hariri Huduma" else "Hariri",
                enabled = canManageRecord && !context.isLocked,
                disabledReasonEn = when {
                    !canManageRecord -> "Requires permission"
                    context.isLocked -> "Locked — unlock first"
                    else -> ""
                },
                disabledReasonSw = when {
                    !canManageRecord -> "Huna ruhusa"
                    context.isLocked -> "Imefungwa — fungua kwanza"
                    else -> ""
                }
            )
        }

        if (context.recordType == ActionRecordType.PRODUCT) {
            actions += ResolvedRecordAction(
                id = ActionCommandId.ADJUST_STOCK,
                labelEn = "Adjust Stock",
                labelSw = "Rekebisha Stoo",
                enabled = canManageRecord && !context.isLocked,
                disabledReasonEn = if (context.isLocked) "Locked — unlock first" else "Requires MANAGE_INVENTORY",
                disabledReasonSw = if (context.isLocked) "Imefungwa — fungua kwanza" else "Inahitaji ruhusa ya stoo"
            )
            actions += ResolvedRecordAction(
                id = ActionCommandId.OPEN_QR,
                labelEn = "QR / Barcode",
                labelSw = "QR / Barkodi",
                enabled = true
            )
            actions += ResolvedRecordAction(
                id = ActionCommandId.QUARANTINE_TOGGLE,
                labelEn = if (context.isQuarantined) "Release Quarantine" else "Quarantine",
                labelSw = if (context.isQuarantined) "Ondoa Karantini" else "Weka Karantini",
                enabled = canManageRecord && !context.isLocked,
                disabledReasonEn = if (context.isLocked) "Locked — unlock first" else "Requires MANAGE_INVENTORY",
                disabledReasonSw = if (context.isLocked) "Imefungwa — fungua kwanza" else "Inahitaji ruhusa ya stoo"
            )
        }

        if (context.recordType == ActionRecordType.PRODUCT || context.recordType == ActionRecordType.SERVICE) {
            actions += ResolvedRecordAction(
                id = ActionCommandId.DUPLICATE,
                labelEn = "Duplicate",
                labelSw = "Nakili",
                enabled = canManageRecord,
                disabledReasonEn = "Requires MANAGE_INVENTORY",
                disabledReasonSw = "Inahitaji ruhusa ya stoo"
            )
            if (context.isActive) {
                actions += ResolvedRecordAction(
                    id = ActionCommandId.ARCHIVE,
                    labelEn = "Archive",
                    labelSw = "Hifadhi (Archive)",
                    enabled = canManageRecord && !context.isLocked,
                    disabledReasonEn = if (context.isLocked) "Locked — unlock first" else "Requires MANAGE_INVENTORY",
                    disabledReasonSw = if (context.isLocked) "Imefungwa — fungua kwanza" else "Inahitaji ruhusa ya stoo",
                    isDestructive = true
                )
            } else {
                actions += ResolvedRecordAction(
                    id = ActionCommandId.RESTORE,
                    labelEn = "Restore",
                    labelSw = "Rejesha",
                    enabled = canManageRecord && !context.isLocked,
                    disabledReasonEn = if (context.isLocked) "Locked — unlock first" else "Requires MANAGE_INVENTORY",
                    disabledReasonSw = if (context.isLocked) "Imefungwa — fungua kwanza" else "Inahitaji ruhusa ya stoo"
                )
            }
        }

        if (context.isLocked) {
            actions += ResolvedRecordAction(
                id = ActionCommandId.UNLOCK,
                labelEn = "Unlock",
                labelSw = "Fungua",
                enabled = canLockUnlock,
                disabledReasonEn = "Manager permission required",
                disabledReasonSw = "Inahitaji ruhusa ya meneja"
            )
        } else {
            actions += ResolvedRecordAction(
                id = ActionCommandId.LOCK,
                labelEn = "Lock",
                labelSw = "Funga",
                enabled = canLockUnlock,
                disabledReasonEn = "Manager permission required",
                disabledReasonSw = "Inahitaji ruhusa ya meneja"
            )
        }

        actions += ResolvedRecordAction(
            id = ActionCommandId.ADD_NOTE,
            labelEn = "Add Note",
            labelSw = "Weka Maelezo",
            enabled = true
        )
        actions += ResolvedRecordAction(
            id = ActionCommandId.VIEW_VERSIONS,
            labelEn = "Versions",
            labelSw = "Matoleo",
            enabled = true
        )
        actions += ResolvedRecordAction(
            id = ActionCommandId.VIEW_HISTORY,
            labelEn = "Activity Log",
            labelSw = "Historia",
            enabled = true
        )
        actions += ResolvedRecordAction(
            id = ActionCommandId.EXPORT_JSON,
            labelEn = "Export JSON",
            labelSw = "Hamisha JSON",
            enabled = canExport,
            disabledReasonEn = "Requires VIEW_REPORTS",
            disabledReasonSw = "Inahitaji ruhusa ya ripoti"
        )
        actions += ResolvedRecordAction(
            id = ActionCommandId.SHARE_SUMMARY,
            labelEn = "Share",
            labelSw = "Shiriki",
            enabled = true
        )

        customActions
            .filter { it.enabled && (it.entityType.equals("ALL", true) || it.entityType.equals(context.recordType.name, true)) }
            .forEach { def ->
                val safeOp = SafeCustomOperation.fromStored(def.operationType) ?: return@forEach
                val reqPerm = PosPermission.entries.firstOrNull { it.name == def.requiredPermission } ?: safeOp.defaultPermission
                val hasPerm = reqPerm in perms
                val blockedByLock = context.isLocked && safeOp in setOf(SafeCustomOperation.ARCHIVE_RECORD, SafeCustomOperation.LOCK_RECORD)
                actions += ResolvedRecordAction(
                    id = ActionCommandId.CUSTOM,
                    labelEn = def.labelEn,
                    labelSw = def.labelSw.ifBlank { def.labelEn },
                    enabled = hasPerm && !blockedByLock,
                    disabledReasonEn = when {
                        !hasPerm -> "Requires ${reqPerm.name}"
                        blockedByLock -> "Locked — unlock first"
                        else -> ""
                    },
                    disabledReasonSw = when {
                        !hasPerm -> "Huna ruhusa (${reqPerm.name})"
                        blockedByLock -> "Imefungwa — fungua kwanza"
                        else -> ""
                    },
                    isDestructive = safeOp == SafeCustomOperation.ARCHIVE_RECORD,
                    customActionId = def.id,
                    customOperation = safeOp
                )
            }

        return actions
    }
}

/**
 * Computes field-by-field diffs between two JSON snapshots and validates safe custom action configs.
 */
object RecordDiffEngine {
    fun diffSnapshots(beforeJson: String, afterJson: String): List<FieldDiffEntry> {
        val before = parseObjectSafe(beforeJson)
        val after = parseObjectSafe(afterJson)
        val keys = (before.keys().asSequence() + after.keys().asSequence()).toSortedSet()
        val changes = mutableListOf<FieldDiffEntry>()
        for (key in keys) {
            val oldVal = before.opt(key)?.toString().orEmpty()
            val newVal = after.opt(key)?.toString().orEmpty()
            if (oldVal != newVal) {
                changes += FieldDiffEntry(field = key, beforeValue = oldVal, afterValue = newVal)
            }
        }
        return changes
    }

    fun changedFieldNamesJson(beforeJson: String, afterJson: String): String {
        val arr = JSONArray()
        diffSnapshots(beforeJson, afterJson).forEach { arr.put(it.field) }
        return arr.toString()
    }

    fun buildExportEnvelopeJson(
        businessId: String,
        recordType: ActionRecordType,
        recordId: String,
        title: String,
        snapshotJson: String,
        isLocked: Boolean,
        exportedEpochMs: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject()
        root.put("schema", "universal_pos_record_export_v1")
        root.put("businessId", businessId)
        root.put("recordType", recordType.name)
        root.put("recordId", recordId)
        root.put("title", title)
        root.put("isLocked", isLocked)
        root.put("exportedEpochMs", exportedEpochMs)
        root.put("data", parseObjectSafe(snapshotJson))
        return root.toString(2)
    }

    fun validateCustomAction(
        labelEn: String,
        operationType: String
    ): String? {
        if (labelEn.trim().length < 2) return "Action label must be at least 2 characters."
        if (labelEn.trim().length > 48) return "Action label must be 48 characters or fewer."
        if (SafeCustomOperation.fromStored(operationType) == null) return "Unsupported or unsafe operation type."
        return null
    }

    private fun parseObjectSafe(raw: String): JSONObject =
        runCatching { JSONObject(raw.ifBlank { "{}" }) }.getOrDefault(JSONObject())
}

/**
 * Deterministic JSON snapshot codec for Product & Service version comparison and rollback.
 */
object ProductSnapshotCodec {
    fun toSnapshotJson(product: Product): String {
        val json = JSONObject()
        json.put("id", product.id)
        json.put("itemType", product.itemType)
        json.put("name", product.name)
        json.put("description", product.description)
        json.put("sku", product.sku)
        json.put("barcode", product.barcode)
        json.put("hsnCode", product.hsnCode)
        json.put("category", product.category)
        json.put("brand", product.brand)
        json.put("variantName", product.variantName)
        json.put("size", product.size)
        json.put("color", product.color)
        json.put("weightOrMeasure", product.weightOrMeasure)
        json.put("unit", product.unit)
        json.put("secondaryUnit", product.secondaryUnit)
        json.put("unitConversionFactor", product.unitConversionFactor)
        json.put("purchasePriceMinor", product.purchasePriceMinor)
        json.put("sellingPriceMinor", product.sellingPriceMinor)
        json.put("wholesalePriceMinor", product.wholesalePriceMinor)
        json.put("mrpMinor", product.mrpMinor)
        json.put("taxRateBps", product.taxRateBps)
        json.put("taxCalculationType", product.taxCalculationType)
        json.put("fixedTaxMinorPerUnit", product.fixedTaxMinorPerUnit)
        json.put("stockQty", product.stockQty)
        json.put("minStockLevel", product.minStockLevel)
        json.put("batchNumber", product.batchNumber)
        json.put("expiryDateIso", product.expiryDateIso)
        json.put("warrantyMonths", product.warrantyMonths)
        json.put("requiresPrescription", product.requiresPrescription)
        json.put("isQuarantined", product.isQuarantined)
        json.put("isActive", product.isActive)
        return json.toString()
    }

    /**
     * Applies a historical snapshot back onto [current], preserving identity, tenant isolation,
     * timestamps, and image storage paths so rollback never corrupts media or ownership.
     */
    fun applySnapshotToProduct(current: Product, snapshotJson: String): Product {
        val json = runCatching { JSONObject(snapshotJson) }.getOrNull() ?: return current
        return current.copy(
            itemType = json.optString("itemType", current.itemType),
            name = json.optString("name", current.name).ifBlank { current.name },
            description = json.optString("description", current.description),
            sku = json.optString("sku", current.sku).ifBlank { current.sku },
            barcode = json.optString("barcode", current.barcode),
            hsnCode = json.optString("hsnCode", current.hsnCode),
            category = json.optString("category", current.category).ifBlank { "General" },
            brand = json.optString("brand", current.brand),
            variantName = json.optString("variantName", current.variantName),
            size = json.optString("size", current.size),
            color = json.optString("color", current.color),
            weightOrMeasure = json.optString("weightOrMeasure", current.weightOrMeasure),
            unit = json.optString("unit", current.unit).ifBlank { "Pcs" },
            secondaryUnit = json.optString("secondaryUnit", current.secondaryUnit),
            unitConversionFactor = json.optLong("unitConversionFactor", current.unitConversionFactor).coerceAtLeast(1L),
            purchasePriceMinor = json.optLong("purchasePriceMinor", current.purchasePriceMinor).coerceAtLeast(0L),
            sellingPriceMinor = json.optLong("sellingPriceMinor", current.sellingPriceMinor).coerceAtLeast(0L),
            wholesalePriceMinor = json.optLong("wholesalePriceMinor", current.wholesalePriceMinor).coerceAtLeast(0L),
            mrpMinor = json.optLong("mrpMinor", current.mrpMinor).coerceAtLeast(0L),
            taxRateBps = json.optLong("taxRateBps", current.taxRateBps).coerceAtLeast(0L),
            taxCalculationType = json.optString("taxCalculationType", current.taxCalculationType),
            fixedTaxMinorPerUnit = json.optLong("fixedTaxMinorPerUnit", current.fixedTaxMinorPerUnit).coerceAtLeast(0L),
            minStockLevel = json.optLong("minStockLevel", current.minStockLevel).coerceAtLeast(0L),
            batchNumber = json.optString("batchNumber", current.batchNumber),
            expiryDateIso = json.optString("expiryDateIso", current.expiryDateIso),
            warrantyMonths = json.optLong("warrantyMonths", current.warrantyMonths).coerceAtLeast(0L),
            requiresPrescription = json.optBoolean("requiresPrescription", current.requiresPrescription),
            isQuarantined = json.optBoolean("isQuarantined", current.isQuarantined),
            isActive = json.optBoolean("isActive", current.isActive)
        )
    }
}

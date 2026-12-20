package space.altavox.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bulk_operation_batches",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "targetEntity"])
    ]
)
data class BulkOperationBatchEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String = "",
    val targetEntity: String, // PRODUCT, CUSTOMER
    val operationType: String, // PRICE_PCT, PRICE_DELTA, CATEGORY_RENAME, TAX_RATE, MIN_STOCK, ACTIVE_STATE, CREDIT_LIMIT, CUSTOMER_TYPE
    val parameterSummary: String,
    val affectedCount: Int,
    val status: String = "APPLIED", // PREVIEWED, APPLIED, ROLLED_BACK
    val diffSnapshotJson: String = "[]",
    val rollbackSnapshotJson: String = "[]",
    val executedByUid: String = "",
    val executedByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "import_migration_jobs",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "entityType"])
    ]
)
data class ImportMigrationJobEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val entityType: String, // PRODUCT, CUSTOMER, OPENING_STOCK
    val sourceFileName: String,
    val contentSha256: String,
    val duplicateStrategy: String = "SKIP", // SKIP, FLAG_CONFLICT
    val totalRows: Int,
    val acceptedRows: Int,
    val rejectedRows: Int,
    val mappingJson: String = "{}",
    val rejectionSampleJson: String = "[]",
    val status: String = "VALIDATED", // VALIDATED, IMPORTED, PARTIAL, FAILED
    val performedByUid: String = "",
    val performedByName: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "installed_plugins",
    indices = [
        Index(value = ["businessId", "pluginId"], unique = true),
        Index(value = ["businessId", "enabled"])
    ]
)
data class InstalledPluginEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val pluginId: String,
    val name: String,
    val version: String,
    val author: String = "",
    val category: String = "UTILITY", // PAYMENT, FISCAL, ACCOUNTING, ANALYTICS, MESSAGING, UTILITY
    val scopesJson: String = "[]",
    val hooksJson: String = "[]",
    val webhookUrl: String = "",
    val enabled: Boolean = false,
    val trustStatus: String = "MANIFEST_VALIDATED", // MANIFEST_VALIDATED, SANDBOX_CHECKED, DISABLED
    val manifestJson: String = "{}",
    val lastCheckNote: String = "",
    val installedByUid: String = "",
    val installedByName: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "compliance_records",
    indices = [
        Index(value = ["businessId", "controlCode"], unique = true),
        Index(value = ["businessId", "status"])
    ]
)
data class ComplianceRecordEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val framework: String, // TRA_FISCAL, PDPA_PRIVACY, FINANCIAL_AUDIT, PHARMACY_REG, GENERAL_TAX
    val controlCode: String,
    val title: String,
    val status: String = "NEEDS_EVIDENCE", // COMPLIANT, PARTIAL, NON_COMPLIANT, NEEDS_EVIDENCE
    val evidenceRef: String = "",
    val expiryDateIso: String = "",
    val ownerName: String = "",
    val notes: String = "",
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

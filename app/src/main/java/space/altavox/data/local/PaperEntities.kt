package space.altavox.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "paper_products",
    indices = [
        Index(value = ["businessId", "isActive"]),
        Index(value = ["businessId", "sku"])
    ]
)
data class PaperProductEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val name: String,
    val paperSize: String,
    val gsmWeight: Int,
    val paperType: String,
    val brand: String,
    val color: String,
    val sku: String,
    val barcode: String,
    val sheetsPerReam: Int = 500,
    val sheetsPerBox: Int = 2500,
    val defaultUnit: String = "REAM",
    val reorderThresholdSheets: Long = 1000L,
    val criticalThresholdSheets: Long = 250L,
    val defaultLotId: String = "",
    val isActive: Boolean = true,
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "paper_lots",
    foreignKeys = [
        ForeignKey(
            entity = PaperProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["businessId", "productId", "status"]),
        Index(value = ["businessId", "status", "purchaseDateEpochMs"]),
        Index(value = ["productId"])
    ]
)
data class PaperLotEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val lotNumber: String,
    val supplierId: String,
    val supplierName: String,
    val purchaseOrderRef: String,
    val invoiceNumber: String,
    val purchasedReams: Long,
    val purchasedSheets: Long,
    val remainingSheets: Long,
    val consumedSheets: Long,
    val wastedSheets: Long,
    val totalCostMinor: Long,
    val purchaseDateEpochMs: Long,
    val expiryOrReviewEpochMs: Long? = null,
    val status: String,
    val exhaustedEpochMs: Long? = null,
    val storageLocation: String = "",
    val notes: String = "",
    val createdEpochMs: Long = System.currentTimeMillis(),
    val updatedEpochMs: Long = System.currentTimeMillis(),
    val stockPurpose: String = "LEGACY_UNCLASSIFIED"
)

@Entity(
    tableName = "paper_movements",
    foreignKeys = [
        ForeignKey(
            entity = PaperProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PaperLotEntity::class,
            parentColumns = ["id"],
            childColumns = ["lotId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["businessId", "lotId", "idempotencyKey"], unique = true),
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "productId", "createdEpochMs"]),
        Index(value = ["businessId", "movementType", "createdEpochMs"]),
        Index(value = ["lotId"]),
        Index(value = ["productId"])
    ]
)
data class PaperMovementEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val lotId: String,
    val movementType: String,
    val sheetDelta: Long,
    val balanceBeforeSheets: Long,
    val balanceAfterSheets: Long,
    val unitCostMinor: Long,
    val totalCostMinor: Long,
    val referenceType: String,
    val referenceId: String,
    val idempotencyKey: String,
    val performerUid: String,
    val performerName: String,
    val approverUid: String = "",
    val approverName: String = "",
    val notes: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "paper_consumptions",
    foreignKeys = [
        ForeignKey(
            entity = PaperProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["businessId", "idempotencyKey"], unique = true),
        Index(value = ["businessId", "consumptionType", "createdEpochMs"]),
        Index(value = ["businessId", "productId", "createdEpochMs"]),
        Index(value = ["productId"])
    ]
)
data class PaperConsumptionEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val consumptionType: String,
    val jobNumber: String,
    val serviceOrderId: String = "",
    val originalPages: Long,
    val copyCount: Long,
    val printSides: String,
    val pagesPerSheet: Int,
    val theoreticalSheets: Long,
    val wastedSheets: Long,
    val actualSheetsConsumed: Long,
    val operatorConfirmedActual: Boolean,
    val revenueMinor: Long,
    val paperCostMinor: Long,
    val grossMarginMinor: Long,
    val allocationStrategy: String,
    val costingPolicy: String,
    val idempotencyKey: String,
    val status: String = "RECORDED",
    val reversedByConsumptionId: String = "",
    val operatorUid: String,
    val operatorName: String,
    val customerName: String = "",
    val department: String = "",
    val notes: String = "",
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "paper_allocations",
    foreignKeys = [
        ForeignKey(
            entity = PaperConsumptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["consumptionId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PaperLotEntity::class,
            parentColumns = ["id"],
            childColumns = ["lotId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PaperProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["consumptionId"]),
        Index(value = ["lotId"]),
        Index(value = ["productId"]),
        Index(value = ["businessId", "createdEpochMs"])
    ]
)
data class PaperAllocationEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val consumptionId: String,
    val productId: String,
    val lotId: String,
    val lotNumber: String,
    val sheetsAllocated: Long,
    val lotRemainingAfterSheets: Long,
    val allocatedCostMinor: Long,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "office_paper_usage",
    foreignKeys = [
        ForeignKey(
            entity = PaperProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = PaperConsumptionEntity::class,
            parentColumns = ["id"],
            childColumns = ["consumptionId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["businessId", "usageEpochMs"]),
        Index(value = ["businessId", "category", "usageEpochMs"]),
        Index(value = ["consumptionId"]),
        Index(value = ["productId"])
    ]
)
data class OfficeUsageEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val productId: String,
    val consumptionId: String,
    val category: String,
    val department: String,
    val employeeUid: String,
    val employeeName: String,
    val sheetsUsed: Long,
    val costMinor: Long,
    val reason: String,
    val notes: String,
    val approvalStatus: String,
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val expenseQueueLocalId: String = "",
    val usageEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "paper_audit_logs",
    indices = [
        Index(value = ["businessId", "createdEpochMs"]),
        Index(value = ["businessId", "entityType", "entityId"])
    ]
)
data class PaperAuditEntity(
    @PrimaryKey val id: String,
    val businessId: String,
    val branchId: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val actorUid: String,
    val actorName: String,
    val beforeSummary: String,
    val afterSummary: String,
    val reason: String,
    val createdEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "paper_settings")
data class PaperSettingsEntity(
    @PrimaryKey val businessId: String,
    val defaultSheetsPerReam: Int = 500,
    val defaultAllocationStrategy: String = "FIFO",
    val defaultCostingPolicy: String = "FIFO_LOT_ACTUAL",
    val autoDeductPhotocopy: Boolean = true,
    val autoDeductPrinting: Boolean = true,
    val preventNegativeStock: Boolean = true,
    val requireApprovalForManualAdjustment: Boolean = true,
    val requireApprovalForOfficeUsageOverSheets: Long = 250L,
    val lowStockAlertThresholdReams: Int = 2,
    val highWastageThresholdPct: Int = 10,
    val unexpectedConsumptionMultiplierPct: Int = 200,
    val updatedByUid: String = "",
    val updatedEpochMs: Long = System.currentTimeMillis()
)

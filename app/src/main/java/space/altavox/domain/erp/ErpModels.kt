package space.altavox.domain.erp

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class EmployeeRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val staffUid: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val phone: String = "",
    val email: String = "",
    val department: String = "Operations",
    val jobTitle: String = "Associate",
    val branchId: String = "",
    val basicSalaryMinor: Long = 0L,
    val allowancesMinor: Long = 0L,
    val tinNumber: String = "",
    val nssfNumber: String = "",
    val employmentType: String = "FULL_TIME", // FULL_TIME, PART_TIME, CONTRACT
    val isActive: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val grossPayMinor: Long get() = (basicSalaryMinor + allowancesMinor).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class AttendanceLog(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val employeeId: String = "",
    val employeeName: String = "",
    val dateIso: String = "",
    val checkInLabel: String = "08:00",
    val checkOutLabel: String = "17:00",
    val hoursWorked: Double = 8.0,
    val overtimeHours: Double = 0.0,
    val status: String = "PRESENT", // PRESENT, LATE, ABSENT, LEAVE
    val notes: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaveRequest(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val employeeId: String = "",
    val employeeName: String = "",
    val leaveType: String = "ANNUAL", // ANNUAL, SICK, MATERNITY, UNPAID
    val startDateIso: String = "",
    val endDateIso: String = "",
    val daysCount: Long = 1L,
    val reason: String = "",
    val status: String = "PENDING", // PENDING, APPROVED, REJECTED
    val reviewedByName: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PayrollRunRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val periodLabel: String = "",
    val currency: String = "TZS",
    val employeeCount: Long = 0L,
    val grossPayMinor: Long = 0L,
    val payeMinor: Long = 0L,
    val nssfEmployeeMinor: Long = 0L,
    val nssfEmployerMinor: Long = 0L,
    val sdlMinor: Long = 0L,
    val wcfMinor: Long = 0L,
    val netPayMinor: Long = 0L,
    val totalEmployerCostMinor: Long = 0L,
    val journalEntryId: String = "",
    val status: String = "POSTED",
    val runByUid: String = "",
    val runByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FixedAssetRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val assetTag: String = "",
    val name: String = "",
    val category: String = "Equipment",
    val branchId: String = "",
    val assignedToName: String = "",
    val acquisitionDateIso: String = "",
    val purchaseCostMinor: Long = 0L,
    val salvageValueMinor: Long = 0L,
    val usefulLifeMonths: Long = 60L,
    val method: String = "STRAIGHT_LINE", // STRAIGHT_LINE, REDUCING_BALANCE
    val annualRateBps: Long = 2000L, // e.g. 20% = 2000 bps for reducing balance
    val accumulatedDepreciationMinor: Long = 0L,
    val netBookValueMinor: Long = 0L,
    val lastDepreciatedPeriod: String = "",
    val status: String = "ACTIVE", // ACTIVE, MAINTENANCE, DISPOSED
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AssetMaintenanceRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val assetId: String = "",
    val assetName: String = "",
    val serviceDateIso: String = "",
    val description: String = "",
    val costMinor: Long = 0L,
    val vendorName: String = "",
    val nextDueDateIso: String = "",
    val status: String = "COMPLETED", // SCHEDULED, COMPLETED
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FleetVehicleRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val plateNumber: String = "",
    val makeModel: String = "",
    val vehicleType: String = "Delivery Van",
    val branchId: String = "",
    val driverName: String = "",
    val currentOdometerKm: Long = 0L,
    val nextServiceOdometerKm: Long = 10_000L,
    val status: String = "AVAILABLE", // AVAILABLE, IN_TRANSIT, MAINTENANCE
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FleetTripLog(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val vehicleId: String = "",
    val plateNumber: String = "",
    val logType: String = "TRIP", // TRIP, FUEL, SERVICE
    val dateIso: String = "",
    val routeOrStation: String = "",
    val distanceKm: Long = 0L,
    val fuelLiters: Double = 0.0,
    val costMinor: Long = 0L,
    val notes: String = "",
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val projectCode: String = "",
    val name: String = "",
    val clientName: String = "",
    val branchId: String = "",
    val managerName: String = "",
    val budgetMinor: Long = 0L,
    val spentCostMinor: Long = 0L,
    val billedMinor: Long = 0L,
    val startDateIso: String = "",
    val dueDateIso: String = "",
    val status: String = "ACTIVE", // PLANNING, ACTIVE, ON_HOLD, COMPLETED
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectTaskRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val projectId: String = "",
    val title: String = "",
    val assigneeName: String = "",
    val estimatedCostMinor: Long = 0L,
    val actualCostMinor: Long = 0L,
    val dueDateIso: String = "",
    val status: String = "TODO", // TODO, IN_PROGRESS, DONE
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QualityInspectionRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val inspectionType: String = "PRODUCTION_WIP", // INCOMING_GRN, PRODUCTION_WIP, FINISHED_GOODS, FIELD_CHECK
    val referenceNumber: String = "",
    val productName: String = "",
    val inspectorName: String = "",
    val inspectedQty: Long = 1L,
    val defectQty: Long = 0L,
    val status: String = "PASSED", // PASSED, HOLD, FAILED
    val findings: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

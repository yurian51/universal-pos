package space.altavox.data.remote

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.tasks.await
import space.altavox.domain.erp.AssetMaintenanceRecord
import space.altavox.domain.erp.AttendanceLog
import space.altavox.domain.erp.EmployeeRecord
import space.altavox.domain.erp.FixedAssetEngine
import space.altavox.domain.erp.FixedAssetRecord
import space.altavox.domain.erp.FleetTripLog
import space.altavox.domain.erp.FleetVehicleRecord
import space.altavox.domain.erp.LeaveRequest
import space.altavox.domain.erp.PayrollRunRecord
import space.altavox.domain.erp.PayrollRunSummary
import space.altavox.domain.erp.ProjectRecord
import space.altavox.domain.erp.ProjectTaskRecord
import space.altavox.domain.erp.QualityInspectionRecord
import space.altavox.domain.erp.TanzaniaPayrollEngine
import space.altavox.domain.model.Business
import java.util.UUID

/**
 * Firestore repository for expanded ERP modules:
 * HR/Payroll (TRA PAYE, NSSF, SDL, WCF), Fixed Assets & Depreciation,
 * Fleet Management, Projects & Task Costing, and Quality Control Inspections.
 */
class ErpModulesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val onAdminRulesFallback: () -> Unit = {}
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Authentication required.")

    private val platformAdminAllowed: Boolean
        get() = PlatformAdminSession.isPlatformAdminFor(auth.currentUser?.uid)

    private fun newDocId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { UUID.randomUUID().toString() }

    private fun <T> safeFlow(path: String, block: (String) -> Flow<List<T>>): Flow<List<T>> = flow {
        val uid = requireUid()
        emitAll(
            block(uid).catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val ex = fsErr ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    private fun <T> observeSubcollection(
        businessId: String,
        collectionName: String,
        clazz: Class<T>
    ): Flow<List<T>> = safeFlow("businesses/$businessId/$collectionName") { uid ->
        db.collection("businesses").document(businessId).collection(collectionName)
            .resilientAdminSnapshotsFlow(uid, platformAdminAllowed, onPermissionFallback = onAdminRulesFallback) {
                it.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
    }

    fun observeEmployees(businessId: String) = observeSubcollection(businessId, "employees", EmployeeRecord::class.java)
    fun observeAttendanceLogs(businessId: String) = observeSubcollection(businessId, "attendance_logs", AttendanceLog::class.java)
    fun observeLeaveRequests(businessId: String) = observeSubcollection(businessId, "leave_requests", LeaveRequest::class.java)
    fun observePayrollRuns(businessId: String) = observeSubcollection(businessId, "payroll_runs", PayrollRunRecord::class.java)
    fun observeFixedAssets(businessId: String) = observeSubcollection(businessId, "fixed_assets", FixedAssetRecord::class.java)
    fun observeAssetMaintenance(businessId: String) = observeSubcollection(businessId, "asset_maintenance", AssetMaintenanceRecord::class.java)
    fun observeFleetVehicles(businessId: String) = observeSubcollection(businessId, "fleet_vehicles", FleetVehicleRecord::class.java)
    fun observeFleetLogs(businessId: String) = observeSubcollection(businessId, "fleet_logs", FleetTripLog::class.java)
    fun observeProjects(businessId: String) = observeSubcollection(businessId, "projects", ProjectRecord::class.java)
    fun observeProjectTasks(businessId: String) = observeSubcollection(businessId, "project_tasks", ProjectTaskRecord::class.java)
    fun observeQualityInspections(businessId: String) = observeSubcollection(businessId, "quality_inspections", QualityInspectionRecord::class.java)

    private fun baseTenantMap(business: Business): MutableMap<String, Any> = mutableMapOf(
        "businessId" to business.id,
        "ownerId" to business.ownerId,
        "memberUids" to business.memberUids
    )

    private fun auditPayload(
        business: Business,
        uid: String,
        actorName: String,
        actorRole: String,
        action: String,
        entityType: String,
        entityId: String,
        details: String,
        branchId: String
    ): Map<String, Any> = mapOf(
        "businessId" to business.id,
        "ownerId" to business.ownerId,
        "memberUids" to business.memberUids,
        "actorUid" to uid,
        "actorName" to actorName.take(100),
        "actorRole" to actorRole.take(60),
        "action" to action.take(80),
        "entityType" to entityType.take(60),
        "entityId" to entityId.take(128),
        "details" to details.take(500),
        "branchId" to branchId.take(128),
        "createdAt" to FieldValue.serverTimestamp()
    )

    // -------------------------------------------------------------------------
    // HR & Tanzania Statutory Payroll
    // -------------------------------------------------------------------------
    suspend fun saveEmployee(business: Business, employee: EmployeeRecord): Result<String> = runCatching {
        requireUid()
        require(employee.fullName.trim().length >= 2) { "Employee full name is required." }
        val docId = if (employee.id.isBlank()) newDocId("emp") else sanitizeId(employee.id)
        val ref = db.collection("businesses").document(business.id).collection("employees").document(docId)
        if (employee.id.isBlank()) {
            val payload = baseTenantMap(business).apply {
                put("staffUid", employee.staffUid)
                put("employeeCode", employee.employeeCode.ifBlank { "EMP-${docId.takeLast(5).uppercase()}" }.take(32))
                put("fullName", employee.fullName.trim().take(120))
                put("phone", employee.phone.trim().take(40))
                put("email", employee.email.trim().take(160))
                put("department", employee.department.trim().ifBlank { "Operations" }.take(80))
                put("jobTitle", employee.jobTitle.trim().ifBlank { "Associate" }.take(80))
                put("branchId", employee.branchId)
                put("basicSalaryMinor", employee.basicSalaryMinor.coerceAtLeast(0L))
                put("allowancesMinor", employee.allowancesMinor.coerceAtLeast(0L))
                put("tinNumber", employee.tinNumber.trim().take(40))
                put("nssfNumber", employee.nssfNumber.trim().take(40))
                put("employmentType", employee.employmentType.ifBlank { "FULL_TIME" })
                put("isActive", employee.isActive)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            ref.set(payload).await()
        } else {
            ref.update(
                mapOf(
                    "staffUid" to employee.staffUid,
                    "employeeCode" to employee.employeeCode.take(32),
                    "fullName" to employee.fullName.trim().take(120),
                    "phone" to employee.phone.trim().take(40),
                    "email" to employee.email.trim().take(160),
                    "department" to employee.department.trim().ifBlank { "Operations" }.take(80),
                    "jobTitle" to employee.jobTitle.trim().ifBlank { "Associate" }.take(80),
                    "branchId" to employee.branchId,
                    "basicSalaryMinor" to employee.basicSalaryMinor.coerceAtLeast(0L),
                    "allowancesMinor" to employee.allowancesMinor.coerceAtLeast(0L),
                    "tinNumber" to employee.tinNumber.trim().take(40),
                    "nssfNumber" to employee.nssfNumber.trim().take(40),
                    "employmentType" to employee.employmentType.ifBlank { "FULL_TIME" },
                    "isActive" to employee.isActive,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        docId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun logAttendance(business: Business, log: AttendanceLog): Result<String> = runCatching {
        val uid = requireUid()
        require(log.employeeId.isNotBlank()) { "Select an employee." }
        val docId = newDocId("att")
        db.collection("businesses").document(business.id).collection("attendance_logs").document(docId).set(
            baseTenantMap(business).apply {
                put("employeeId", log.employeeId)
                put("employeeName", log.employeeName.take(120))
                put("dateIso", log.dateIso.take(20))
                put("checkInLabel", log.checkInLabel.take(20))
                put("checkOutLabel", log.checkOutLabel.take(20))
                put("hoursWorked", log.hoursWorked.coerceIn(0.0, 24.0))
                put("overtimeHours", log.overtimeHours.coerceIn(0.0, 16.0))
                put("status", log.status)
                put("notes", log.notes.take(240))
                put("createdByUid", uid)
                put("createdAt", FieldValue.serverTimestamp())
            }
        ).await()
        docId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun submitLeaveRequest(business: Business, req: LeaveRequest): Result<String> = runCatching {
        val uid = requireUid()
        require(req.employeeId.isNotBlank() && req.daysCount >= 1L) { "Employee and valid leave days required." }
        val docId = newDocId("lve")
        db.collection("businesses").document(business.id).collection("leave_requests").document(docId).set(
            baseTenantMap(business).apply {
                put("employeeId", req.employeeId)
                put("employeeName", req.employeeName.take(120))
                put("leaveType", req.leaveType)
                put("startDateIso", req.startDateIso.take(20))
                put("endDateIso", req.endDateIso.take(20))
                put("daysCount", req.daysCount.coerceAtLeast(1L))
                put("reason", req.reason.take(240))
                put("status", "PENDING")
                put("reviewedByName", "")
                put("createdByUid", uid)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
        ).await()
        docId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun decideLeaveRequest(
        business: Business,
        requestId: String,
        approved: Boolean,
        reviewerName: String
    ): Result<Unit> = runCatching {
        requireUid()
        db.collection("businesses").document(business.id)
            .collection("leave_requests").document(sanitizeId(requestId))
            .update(
                mapOf(
                    "status" to if (approved) "APPROVED" else "REJECTED",
                    "reviewedByName" to reviewerName.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Unit
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun postMonthlyPayrollAtomic(
        business: Business,
        summary: PayrollRunSummary,
        actorName: String,
        actorRole: String
    ): Result<String> = runCatching {
        val uid = requireUid()
        require(summary.employeeCount > 0 && summary.totalGrossMinor > 0L) {
            "At least one active salaried employee is required to post payroll."
        }
        val bizRef = db.collection("businesses").document(business.id)
        val runId = newDocId("pay")
        val jrnId = "jrn_$runId"
        val journal = TanzaniaPayrollEngine.buildPayrollJournal(runId, summary)

        db.runTransaction { tx ->
            tx.set(
                bizRef.collection("payroll_runs").document(runId),
                baseTenantMap(business).apply {
                    put("periodLabel", summary.periodLabel.take(40))
                    put("currency", summary.currency)
                    put("employeeCount", summary.employeeCount.toLong())
                    put("grossPayMinor", summary.totalGrossMinor)
                    put("payeMinor", summary.totalPayeMinor)
                    put("nssfEmployeeMinor", summary.totalNssfEmployeeMinor)
                    put("nssfEmployerMinor", summary.totalNssfEmployerMinor)
                    put("sdlMinor", summary.totalSdlMinor)
                    put("wcfMinor", summary.totalWcfMinor)
                    put("netPayMinor", summary.totalNetPayMinor)
                    put("totalEmployerCostMinor", summary.totalEmployerCostMinor)
                    put("journalEntryId", jrnId)
                    put("status", "POSTED")
                    put("runByUid", uid)
                    put("runByName", actorName.take(100))
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            tx.set(
                bizRef.collection("journal_entries").document(jrnId),
                baseTenantMap(business).apply {
                    put("branchId", "")
                    put("entryNumber", journal.entryNumber)
                    put("sourceType", journal.sourceType)
                    put("sourceId", journal.sourceId)
                    put("description", journal.description)
                    put("totalDebitMinor", journal.totalDebitMinor)
                    put("totalCreditMinor", journal.totalCreditMinor)
                    put("lines", journal.lines)
                    put("createdByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            tx.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditPayload(
                    business, uid, actorName, actorRole,
                    "POST_PAYROLL_RUN", "PAYROLL", runId,
                    "Posted ${summary.periodLabel} payroll (${summary.employeeCount} staff, gross=${summary.totalGrossMinor}, PAYE=${summary.totalPayeMinor})",
                    ""
                )
            )
            runId
        }.await()
    }.onFailure { if (it is CancellationException) throw it }

    // -------------------------------------------------------------------------
    // Fixed Assets & Monthly Depreciation GL Run
    // -------------------------------------------------------------------------
    suspend fun saveFixedAsset(business: Business, asset: FixedAssetRecord): Result<String> = runCatching {
        requireUid()
        require(asset.name.trim().length >= 2 && asset.purchaseCostMinor > 0L) {
            "Asset name and positive purchase cost are required."
        }
        val docId = if (asset.id.isBlank()) newDocId("ast") else sanitizeId(asset.id)
        val ref = db.collection("businesses").document(business.id).collection("fixed_assets").document(docId)
        val nbv = (asset.purchaseCostMinor - asset.accumulatedDepreciationMinor).coerceAtLeast(0L)
        if (asset.id.isBlank()) {
            ref.set(
                baseTenantMap(business).apply {
                    put("assetTag", asset.assetTag.ifBlank { "AST-${docId.takeLast(5).uppercase()}" }.take(32))
                    put("name", asset.name.trim().take(140))
                    put("category", asset.category.ifBlank { "Equipment" }.take(80))
                    put("branchId", asset.branchId)
                    put("assignedToName", asset.assignedToName.take(100))
                    put("acquisitionDateIso", asset.acquisitionDateIso.take(20))
                    put("purchaseCostMinor", asset.purchaseCostMinor)
                    put("salvageValueMinor", asset.salvageValueMinor.coerceAtLeast(0L))
                    put("usefulLifeMonths", asset.usefulLifeMonths.coerceAtLeast(1L))
                    put("method", asset.method.ifBlank { "STRAIGHT_LINE" })
                    put("annualRateBps", asset.annualRateBps.coerceIn(100L, 10_000L))
                    put("accumulatedDepreciationMinor", asset.accumulatedDepreciationMinor.coerceAtLeast(0L))
                    put("netBookValueMinor", nbv)
                    put("lastDepreciatedPeriod", asset.lastDepreciatedPeriod)
                    put("status", asset.status.ifBlank { "ACTIVE" })
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
            ).await()
        } else {
            ref.update(
                mapOf(
                    "name" to asset.name.trim().take(140),
                    "category" to asset.category.ifBlank { "Equipment" }.take(80),
                    "assignedToName" to asset.assignedToName.take(100),
                    "accumulatedDepreciationMinor" to asset.accumulatedDepreciationMinor.coerceAtLeast(0L),
                    "netBookValueMinor" to nbv,
                    "status" to asset.status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        docId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun runMonthlyDepreciationAtomic(
        business: Business,
        periodLabel: String,
        assets: List<FixedAssetRecord>,
        actorName: String,
        actorRole: String
    ): Result<Int> = runCatching {
        val uid = requireUid()
        val eligible = assets
            .filter { it.status == "ACTIVE" && it.lastDepreciatedPeriod != periodLabel }
            .map { it to FixedAssetEngine.computeMonthlyDepreciation(it) }
            .filter { it.second.depreciationMinor > 0L }
        require(eligible.isNotEmpty()) { "No eligible active assets need depreciation for $periodLabel." }

        val totalDep = eligible.sumOf { it.second.depreciationMinor }
        val runRefId = "dep_${periodLabel.replace(Regex("[^A-Za-z0-9]"), "")}_${UUID.randomUUID().toString().take(6)}"
        val journal = FixedAssetEngine.buildDepreciationJournal(runRefId, periodLabel, eligible.size, totalDep)
        val bizRef = db.collection("businesses").document(business.id)

        db.runTransaction { tx ->
            eligible.forEach { (asset, comp) ->
                tx.update(
                    bizRef.collection("fixed_assets").document(asset.id),
                    mapOf(
                        "accumulatedDepreciationMinor" to comp.newAccumulatedMinor,
                        "netBookValueMinor" to comp.newNetBookValueMinor,
                        "lastDepreciatedPeriod" to periodLabel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.set(
                bizRef.collection("journal_entries").document("jrn_$runRefId"),
                baseTenantMap(business).apply {
                    put("branchId", "")
                    put("entryNumber", journal.entryNumber)
                    put("sourceType", journal.sourceType)
                    put("sourceId", journal.sourceId)
                    put("description", journal.description)
                    put("totalDebitMinor", journal.totalDebitMinor)
                    put("totalCreditMinor", journal.totalCreditMinor)
                    put("lines", journal.lines)
                    put("createdByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            tx.set(
                bizRef.collection("audit_logs").document(newDocId("aud")),
                auditPayload(
                    business, uid, actorName, actorRole,
                    "POST_DEPRECIATION", "FIXED_ASSET", runRefId,
                    "Depreciated ${eligible.size} assets for $periodLabel (total=$totalDep)",
                    ""
                )
            )
            eligible.size
        }.await()
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun logAssetMaintenance(business: Business, record: AssetMaintenanceRecord): Result<String> = runCatching {
        val uid = requireUid()
        require(record.assetId.isNotBlank() && record.description.isNotBlank()) { "Asset and service notes required." }
        val docId = newDocId("mnt")
        db.collection("businesses").document(business.id).collection("asset_maintenance").document(docId).set(
            baseTenantMap(business).apply {
                put("assetId", record.assetId)
                put("assetName", record.assetName.take(120))
                put("serviceDateIso", record.serviceDateIso.take(20))
                put("description", record.description.take(240))
                put("costMinor", record.costMinor.coerceAtLeast(0L))
                put("vendorName", record.vendorName.take(120))
                put("nextDueDateIso", record.nextDueDateIso.take(20))
                put("status", record.status)
                put("recordedByUid", uid)
                put("createdAt", FieldValue.serverTimestamp())
            }
        ).await()
        docId
    }.onFailure { if (it is CancellationException) throw it }

    // -------------------------------------------------------------------------
    // Fleet Management
    // -------------------------------------------------------------------------
    suspend fun saveFleetVehicle(business: Business, vehicle: FleetVehicleRecord): Result<String> = runCatching {
        requireUid()
        require(vehicle.plateNumber.trim().length >= 2) { "Vehicle plate number is required." }
        val docId = if (vehicle.id.isBlank()) newDocId("veh") else sanitizeId(vehicle.id)
        val ref = db.collection("businesses").document(business.id).collection("fleet_vehicles").document(docId)
        if (vehicle.id.isBlank()) {
            ref.set(
                baseTenantMap(business).apply {
                    put("plateNumber", vehicle.plateNumber.trim().uppercase().take(32))
                    put("makeModel", vehicle.makeModel.trim().take(100))
                    put("vehicleType", vehicle.vehicleType.ifBlank { "Delivery Van" }.take(60))
                    put("branchId", vehicle.branchId)
                    put("driverName", vehicle.driverName.trim().take(100))
                    put("currentOdometerKm", vehicle.currentOdometerKm.coerceAtLeast(0L))
                    put("nextServiceOdometerKm", vehicle.nextServiceOdometerKm.coerceAtLeast(0L))
                    put("status", vehicle.status.ifBlank { "AVAILABLE" })
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
            ).await()
        } else {
            ref.update(
                mapOf(
                    "driverName" to vehicle.driverName.trim().take(100),
                    "currentOdometerKm" to vehicle.currentOdometerKm.coerceAtLeast(0L),
                    "nextServiceOdometerKm" to vehicle.nextServiceOdometerKm.coerceAtLeast(0L),
                    "status" to vehicle.status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        docId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun logFleetTripOrFuelAtomic(
        business: Business,
        vehicle: FleetVehicleRecord,
        log: FleetTripLog
    ): Result<String> = runCatching {
        val uid = requireUid()
        val bizRef = db.collection("businesses").document(business.id)
        val logId = newDocId("flg")
        val vehRef = bizRef.collection("fleet_vehicles").document(vehicle.id)
        db.runTransaction { tx ->
            val snap = tx.get(vehRef)
            val curOdo = snap.getLong("currentOdometerKm") ?: vehicle.currentOdometerKm
            tx.set(
                bizRef.collection("fleet_logs").document(logId),
                baseTenantMap(business).apply {
                    put("vehicleId", vehicle.id)
                    put("plateNumber", vehicle.plateNumber)
                    put("logType", log.logType)
                    put("dateIso", log.dateIso.take(20))
                    put("routeOrStation", log.routeOrStation.take(140))
                    put("distanceKm", log.distanceKm.coerceAtLeast(0L))
                    put("fuelLiters", log.fuelLiters.coerceAtLeast(0.0))
                    put("costMinor", log.costMinor.coerceAtLeast(0L))
                    put("notes", log.notes.take(240))
                    put("recordedByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
            )
            if (log.distanceKm > 0L || log.logType == "SERVICE") {
                val updates = mutableMapOf<String, Any>(
                    "currentOdometerKm" to curOdo + log.distanceKm.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (log.logType == "SERVICE") {
                    updates["nextServiceOdometerKm"] = curOdo + 10_000L
                    updates["status"] = "AVAILABLE"
                }
                tx.update(vehRef, updates)
            }
            logId
        }.await()
    }.onFailure { if (it is CancellationException) throw it }

    // -------------------------------------------------------------------------
    // Projects & Tasks
    // -------------------------------------------------------------------------
    suspend fun saveProject(business: Business, project: ProjectRecord): Result<String> = runCatching {
        requireUid()
        require(project.name.trim().length >= 2) { "Project name is required." }
        val docId = if (project.id.isBlank()) newDocId("prj") else sanitizeId(project.id)
        val ref = db.collection("businesses").document(business.id).collection("projects").document(docId)
        if (project.id.isBlank()) {
            ref.set(
                baseTenantMap(business).apply {
                    put("projectCode", project.projectCode.ifBlank { "PRJ-${docId.takeLast(5).uppercase()}" }.take(32))
                    put("name", project.name.trim().take(140))
                    put("clientName", project.clientName.trim().take(120))
                    put("branchId", project.branchId)
                    put("managerName", project.managerName.trim().take(100))
                    put("budgetMinor", project.budgetMinor.coerceAtLeast(0L))
                    put("spentCostMinor", project.spentCostMinor.coerceAtLeast(0L))
                    put("billedMinor", project.billedMinor.coerceAtLeast(0L))
                    put("startDateIso", project.startDateIso.take(20))
                    put("dueDateIso", project.dueDateIso.take(20))
                    put("status", project.status.ifBlank { "ACTIVE" })
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
            ).await()
        } else {
            ref.update(
                mapOf(
                    "name" to project.name.trim().take(140),
                    "clientName" to project.clientName.trim().take(120),
                    "budgetMinor" to project.budgetMinor.coerceAtLeast(0L),
                    "spentCostMinor" to project.spentCostMinor.coerceAtLeast(0L),
                    "billedMinor" to project.billedMinor.coerceAtLeast(0L),
                    "status" to project.status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        docId
    }.onFailure { if (it is CancellationException) throw it }

    suspend fun saveProjectTaskAndUpdateSpend(
        business: Business,
        project: ProjectRecord,
        task: ProjectTaskRecord
    ): Result<String> = runCatching {
        requireUid()
        require(task.title.trim().length >= 2) { "Task title is required." }
        val bizRef = db.collection("businesses").document(business.id)
        val taskId = if (task.id.isBlank()) newDocId("tsk") else sanitizeId(task.id)
        val taskRef = bizRef.collection("project_tasks").document(taskId)
        val projRef = bizRef.collection("projects").document(project.id)

        db.runTransaction { tx ->
            val projSnap = tx.get(projRef)
            val prevSpent = projSnap.getLong("spentCostMinor") ?: project.spentCostMinor
            val prevTaskSnap = if (task.id.isNotBlank()) tx.get(taskRef) else null
            val oldActual = prevTaskSnap?.getLong("actualCostMinor") ?: 0L
            val spendDelta = task.actualCostMinor.coerceAtLeast(0L) - oldActual

            if (task.id.isBlank()) {
                tx.set(
                    taskRef,
                    baseTenantMap(business).apply {
                        put("projectId", project.id)
                        put("title", task.title.trim().take(160))
                        put("assigneeName", task.assigneeName.trim().take(100))
                        put("estimatedCostMinor", task.estimatedCostMinor.coerceAtLeast(0L))
                        put("actualCostMinor", task.actualCostMinor.coerceAtLeast(0L))
                        put("dueDateIso", task.dueDateIso.take(20))
                        put("status", task.status.ifBlank { "TODO" })
                        put("createdAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                )
            } else {
                tx.update(
                    taskRef,
                    mapOf(
                        "title" to task.title.trim().take(160),
                        "assigneeName" to task.assigneeName.trim().take(100),
                        "actualCostMinor" to task.actualCostMinor.coerceAtLeast(0L),
                        "status" to task.status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (spendDelta != 0L) {
                tx.update(
                    projRef,
                    mapOf(
                        "spentCostMinor" to (prevSpent + spendDelta).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            taskId
        }.await()
    }.onFailure { if (it is CancellationException) throw it }

    // -------------------------------------------------------------------------
    // Quality Control Inspections
    // -------------------------------------------------------------------------
    suspend fun saveQualityInspection(business: Business, record: QualityInspectionRecord): Result<String> = runCatching {
        val uid = requireUid()
        require(record.inspectedQty >= 1L && record.defectQty >= 0L) { "Inspected qty must be >= 1." }
        val docId = if (record.id.isBlank()) newDocId("qc") else sanitizeId(record.id)
        val ref = db.collection("businesses").document(business.id)
            .collection("quality_inspections").document(docId)
        if (record.id.isBlank()) {
            ref.set(
                baseTenantMap(business).apply {
                    put("inspectionType", record.inspectionType)
                    put("referenceNumber", record.referenceNumber.take(64))
                    put("productName", record.productName.take(140))
                    put("inspectorName", record.inspectorName.take(100))
                    put("inspectedQty", record.inspectedQty.coerceAtLeast(1L))
                    put("defectQty", record.defectQty.coerceAtLeast(0L))
                    put("status", record.status)
                    put("findings", record.findings.take(300))
                    put("createdByUid", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
            ).await()
        } else {
            ref.update(
                mapOf(
                    "inspectionType" to record.inspectionType,
                    "referenceNumber" to record.referenceNumber.take(64),
                    "productName" to record.productName.take(140),
                    "inspectorName" to record.inspectorName.take(100),
                    "inspectedQty" to record.inspectedQty.coerceAtLeast(1L),
                    "defectQty" to record.defectQty.coerceAtLeast(0L),
                    "status" to record.status,
                    "findings" to record.findings.take(300),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        docId
    }.onFailure { if (it is CancellationException) throw it }
}

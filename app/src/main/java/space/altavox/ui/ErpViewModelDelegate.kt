package space.altavox.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import space.altavox.data.remote.PosRepository
import space.altavox.domain.erp.AssetMaintenanceRecord
import space.altavox.domain.erp.AttendanceLog
import space.altavox.domain.erp.EmployeeRecord
import space.altavox.domain.erp.FixedAssetRecord
import space.altavox.domain.erp.FleetTripLog
import space.altavox.domain.erp.FleetVehicleRecord
import space.altavox.domain.erp.LeaveRequest
import space.altavox.domain.erp.PayrollRunRecord
import space.altavox.domain.erp.ProjectRecord
import space.altavox.domain.erp.ProjectTaskRecord
import space.altavox.domain.erp.QualityInspectionRecord
import space.altavox.domain.erp.TanzaniaPayrollEngine
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole

data class ErpUiState(
    val employees: List<EmployeeRecord> = emptyList(),
    val attendanceLogs: List<AttendanceLog> = emptyList(),
    val leaveRequests: List<LeaveRequest> = emptyList(),
    val payrollRuns: List<PayrollRunRecord> = emptyList(),
    val fixedAssets: List<FixedAssetRecord> = emptyList(),
    val assetMaintenance: List<AssetMaintenanceRecord> = emptyList(),
    val fleetVehicles: List<FleetVehicleRecord> = emptyList(),
    val fleetLogs: List<FleetTripLog> = emptyList(),
    val projects: List<ProjectRecord> = emptyList(),
    val projectTasks: List<ProjectTaskRecord> = emptyList(),
    val qualityInspections: List<QualityInspectionRecord> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class ErpViewModelDelegate(
    private val scope: CoroutineScope,
    private val repository: PosRepository,
    activeBizIdFlow: StateFlow<String>,
    private val baseStateFlow: StateFlow<PosUiState>,
    private val notifyFn: (String) -> Unit
) {
    private val erpRepo = repository.erpRepo

    private fun <T> safeStream(defaultVal: T, factory: () -> Flow<T>): Flow<T> =
        factory().catch { emit(defaultVal) }

    private val canViewPayrollFlow: Flow<Boolean> = baseStateFlow
        .let { stateFlow ->
            kotlinx.coroutines.flow.flow {
                var last: Boolean? = null
                stateFlow.collect { s ->
                    val allowed = s.hasPermission(PosPermission.MANAGE_EMPLOYEES) ||
                        s.hasPermission(PosPermission.MANAGE_ACCOUNTING) ||
                        s.hasPermission(PosPermission.ACCESS_FINANCIALS)
                    if (last != allowed) {
                        last = allowed
                        emit(allowed)
                    }
                }
            }
        }

    val state: StateFlow<ErpUiState> = activeBizIdFlow.flatMapLatest { bizId ->
        if (bizId.isBlank()) {
            flowOf(ErpUiState())
        } else {
            val payrollFlow = canViewPayrollFlow.flatMapLatest { allowed ->
                if (allowed) {
                    safeStream(emptyList()) { erpRepo.observePayrollRuns(bizId) }
                } else {
                    flowOf(emptyList())
                }
            }
            val hrFlow = combine(
                safeStream(emptyList()) { erpRepo.observeEmployees(bizId) },
                safeStream(emptyList()) { erpRepo.observeAttendanceLogs(bizId) },
                safeStream(emptyList()) { erpRepo.observeLeaveRequests(bizId) },
                payrollFlow
            ) { emps, att, leave, pay -> listOf(emps, att, leave, pay) }

            val assetFleetFlow = combine(
                safeStream(emptyList()) { erpRepo.observeFixedAssets(bizId) },
                safeStream(emptyList()) { erpRepo.observeAssetMaintenance(bizId) },
                safeStream(emptyList()) { erpRepo.observeFleetVehicles(bizId) },
                safeStream(emptyList()) { erpRepo.observeFleetLogs(bizId) }
            ) { assets, maint, veh, flogs -> listOf(assets, maint, veh, flogs) }

            val projQcFlow = combine(
                safeStream(emptyList()) { erpRepo.observeProjects(bizId) },
                safeStream(emptyList()) { erpRepo.observeProjectTasks(bizId) },
                safeStream(emptyList()) { erpRepo.observeQualityInspections(bizId) }
            ) { projs, tasks, qc -> Triple(projs, tasks, qc) }

            combine(hrFlow, assetFleetFlow, projQcFlow) { hr, af, pq ->
                @Suppress("UNCHECKED_CAST")
                ErpUiState(
                    employees = (hr[0] as List<EmployeeRecord>).sortedBy { it.fullName },
                    attendanceLogs = (hr[1] as List<AttendanceLog>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    leaveRequests = (hr[2] as List<LeaveRequest>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    payrollRuns = (hr[3] as List<PayrollRunRecord>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    fixedAssets = (af[0] as List<FixedAssetRecord>).sortedBy { it.name },
                    assetMaintenance = (af[1] as List<AssetMaintenanceRecord>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    fleetVehicles = (af[2] as List<FleetVehicleRecord>).sortedBy { it.plateNumber },
                    fleetLogs = (af[3] as List<FleetTripLog>).sortedByDescending { it.createdAt?.seconds ?: 0L },
                    projects = pq.first.sortedBy { it.name },
                    projectTasks = pq.second.sortedBy { it.title },
                    qualityInspections = pq.third.sortedByDescending { it.createdAt?.seconds ?: 0L }
                )
            }
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ErpUiState()
    )

    private fun actorInfo(): Pair<String, String> {
        val base = baseStateFlow.value
        val name = base.activeMember?.displayName ?: base.userProfile?.displayName ?: "Staff"
        val role = base.activeMember?.role ?: PosRole.BUSINESS_OWNER.name
        return name to role
    }

    fun saveEmployee(emp: EmployeeRecord) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_EMPLOYEES) && !base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        scope.launch {
            erpRepo.saveEmployee(biz, emp)
                .onSuccess { notifyFn("Employee ${emp.fullName} saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save employee") }
        }
    }

    fun logAttendance(log: AttendanceLog) {
        val biz = baseStateFlow.value.activeBusiness ?: return
        scope.launch {
            erpRepo.logAttendance(biz, log)
                .onSuccess { notifyFn("Attendance logged (${log.status})") }
                .onFailure { notifyFn(it.message ?: "Failed to log attendance") }
        }
    }

    fun submitLeaveRequest(req: LeaveRequest) {
        val biz = baseStateFlow.value.activeBusiness ?: return
        scope.launch {
            erpRepo.submitLeaveRequest(biz, req)
                .onSuccess { notifyFn("Leave request submitted") }
                .onFailure { notifyFn(it.message ?: "Failed to submit leave") }
        }
    }

    fun decideLeaveRequest(requestId: String, approved: Boolean) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_EMPLOYEES) && !base.hasPermission(PosPermission.MANAGE_SETTINGS)) {
            notifyFn("Permission denied: MANAGE_EMPLOYEES required")
            return
        }
        val (actorName, _) = actorInfo()
        scope.launch {
            erpRepo.decideLeaveRequest(biz, requestId, approved, actorName)
                .onSuccess { notifyFn(if (approved) "Leave approved" else "Leave rejected") }
                .onFailure { notifyFn(it.message ?: "Failed to update leave") }
        }
    }

    fun postMonthlyPayroll(periodLabel: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        val allowed = base.hasPermission(PosPermission.MANAGE_EMPLOYEES) ||
            base.hasPermission(PosPermission.MANAGE_ACCOUNTING) ||
            base.hasPermission(PosPermission.ACCESS_FINANCIALS)
        if (!allowed) {
            notifyFn("Permission denied: Payroll/Accounting permission required")
            return
        }
        val summary = TanzaniaPayrollEngine.computePayrollRun(
            periodLabel = periodLabel,
            employees = state.value.employees,
            currency = biz.currency
        )
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            erpRepo.postMonthlyPayrollAtomic(biz, summary, actorName, actorRole)
                .onSuccess { notifyFn("Payroll $periodLabel posted to GL (${summary.employeeCount} staff)") }
                .onFailure { notifyFn(it.message ?: "Failed to post payroll") }
        }
    }

    fun saveFixedAsset(asset: FixedAssetRecord) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY) &&
            !base.hasPermission(PosPermission.MANAGE_ACCOUNTING) &&
            !base.hasPermission(PosPermission.MANAGE_SETTINGS)
        ) {
            notifyFn("Permission denied: Asset management permission required")
            return
        }
        scope.launch {
            erpRepo.saveFixedAsset(biz, asset)
                .onSuccess { notifyFn("Asset ${asset.name} saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save asset") }
        }
    }

    fun runMonthlyDepreciation(periodLabel: String) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY) &&
            !base.hasPermission(PosPermission.MANAGE_ACCOUNTING) &&
            !base.hasPermission(PosPermission.MANAGE_SETTINGS)
        ) {
            notifyFn("Permission denied: Accounting/Asset permission required")
            return
        }
        val (actorName, actorRole) = actorInfo()
        scope.launch {
            erpRepo.runMonthlyDepreciationAtomic(biz, periodLabel, state.value.fixedAssets, actorName, actorRole)
                .onSuccess { count -> notifyFn("Depreciated $count asset(s) for $periodLabel & posted GL journal") }
                .onFailure { notifyFn(it.message ?: "Failed to run depreciation") }
        }
    }

    fun logAssetMaintenance(record: AssetMaintenanceRecord) {
        val biz = baseStateFlow.value.activeBusiness ?: return
        scope.launch {
            erpRepo.logAssetMaintenance(biz, record)
                .onSuccess { notifyFn("Maintenance logged for ${record.assetName}") }
                .onFailure { notifyFn(it.message ?: "Failed to log maintenance") }
        }
    }

    fun saveFleetVehicle(vehicle: FleetVehicleRecord) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_INVENTORY) &&
            !base.hasPermission(PosPermission.MANAGE_SETTINGS) &&
            !base.hasPermission(PosPermission.MANAGE_PRODUCTION)
        ) {
            notifyFn("Permission denied: Fleet management permission required")
            return
        }
        scope.launch {
            erpRepo.saveFleetVehicle(biz, vehicle)
                .onSuccess { notifyFn("Vehicle ${vehicle.plateNumber} saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save vehicle") }
        }
    }

    fun logFleetActivity(vehicle: FleetVehicleRecord, log: FleetTripLog) {
        val biz = baseStateFlow.value.activeBusiness ?: return
        scope.launch {
            erpRepo.logFleetTripOrFuelAtomic(biz, vehicle, log)
                .onSuccess { notifyFn("${log.logType} logged for ${vehicle.plateNumber}") }
                .onFailure { notifyFn(it.message ?: "Failed to log fleet activity") }
        }
    }

    fun saveProject(project: ProjectRecord) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_PRODUCTION) &&
            !base.hasPermission(PosPermission.MANAGE_SETTINGS) &&
            !base.hasPermission(PosPermission.MANAGE_ACCOUNTING)
        ) {
            notifyFn("Permission denied: Project management permission required")
            return
        }
        scope.launch {
            erpRepo.saveProject(biz, project)
                .onSuccess { notifyFn("Project ${project.name} saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save project") }
        }
    }

    fun saveProjectTask(project: ProjectRecord, task: ProjectTaskRecord) {
        val biz = baseStateFlow.value.activeBusiness ?: return
        scope.launch {
            erpRepo.saveProjectTaskAndUpdateSpend(biz, project, task)
                .onSuccess { notifyFn("Task '${task.title}' saved") }
                .onFailure { notifyFn(it.message ?: "Failed to save task") }
        }
    }

    fun saveQualityInspection(record: QualityInspectionRecord) {
        val base = baseStateFlow.value
        val biz = base.activeBusiness ?: return
        if (!base.hasPermission(PosPermission.MANAGE_PRODUCTION) &&
            !base.hasPermission(PosPermission.MANAGE_INVENTORY) &&
            !base.hasPermission(PosPermission.MANAGE_SETTINGS)
        ) {
            notifyFn("Permission denied: Quality inspection permission required")
            return
        }
        scope.launch {
            erpRepo.saveQualityInspection(biz, record)
                .onSuccess { notifyFn("QC inspection saved (${record.status})") }
                .onFailure { notifyFn(it.message ?: "Failed to save QC inspection") }
        }
    }
}

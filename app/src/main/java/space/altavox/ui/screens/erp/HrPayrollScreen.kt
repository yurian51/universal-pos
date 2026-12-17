package space.altavox.ui.screens.erp

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.erp.AttendanceLog
import space.altavox.domain.erp.EmployeeRecord
import space.altavox.domain.erp.LeaveRequest
import space.altavox.domain.erp.TanzaniaPayrollEngine
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.PosPermission
import space.altavox.ui.ErpUiState
import space.altavox.ui.ErpViewModelDelegate
import space.altavox.ui.PosUiState
import space.altavox.ui.components.PosPageHeader
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HrPayrollScreen(
    posState: PosUiState,
    erpState: ErpUiState,
    erpDelegate: ErpViewModelDelegate,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val sw = posState.language == "sw"
    val haptic = LocalHapticFeedback.current
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val posColors = LocalPosColors.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long, cur: String = currency): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, cur), effectiveHide)
    val scale = MoneyFormatter.minorUnitScale(currency)
    var selectedTab by remember { mutableIntStateOf(0) }
    var periodLabel by remember { mutableStateOf(YearMonth.now().toString()) }
    var showAddEmployee by remember { mutableStateOf(false) }
    var showAddAttendance by remember { mutableStateOf(false) }
    var showAddLeave by remember { mutableStateOf(false) }

    val canManageHr = posState.hasPermission(PosPermission.MANAGE_EMPLOYEES) ||
        posState.hasPermission(PosPermission.MANAGE_SETTINGS)
    val canPostPayroll = canManageHr ||
        posState.hasPermission(PosPermission.MANAGE_ACCOUNTING) ||
        posState.hasPermission(PosPermission.ACCESS_FINANCIALS)

    val liveSummary = remember(erpState.employees, periodLabel, currency) {
        TanzaniaPayrollEngine.computePayrollRun(periodLabel, erpState.employees, currency)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).testTag("hr_payroll_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PosPageHeader(
            title = if (sw) "Wafanyakazi & Mishahara (TRA)" else "HR & Tanzania Payroll",
            subtitle = if (sw) "PAYE, NSSF 10%/10%, SDL 3.5%, WCF 0.5%, Mahudhurio & Likizo" else "TRA PAYE brackets, NSSF, SDL, WCF, attendance & leave",
            actions = {
                PrivacyBalanceToggleButton(
                    hidden = effectiveHide,
                    isSw = sw,
                    onToggle = {
                        val next = !effectiveHide
                        localHideOverride = next
                        onToggleHideAmounts?.invoke(next)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    tag = "hr_privacy_toggle_button"
                )
                if (canManageHr) {
                    Button(onClick = { showAddEmployee = true }, modifier = Modifier.testTag("add_employee_button")) {
                        Text(if (sw) "+ Mfanyakazi" else "+ Employee")
                    }
                }
            }
        )

        SecondaryScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 0
                },
                modifier = Modifier.testTag("hr_tab_staff"),
                text = { Text(if (sw) "Orodha (${erpState.employees.size})" else "Staff (${erpState.employees.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 1
                },
                modifier = Modifier.testTag("hr_tab_payroll"),
                text = { Text(if (sw) "Mishahara & TRA" else "Payroll Run") }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = {
                    if (selectedTab != 2) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 2
                },
                modifier = Modifier.testTag("hr_tab_attendance"),
                text = { Text(if (sw) "Mahudhurio" else "Attendance") }
            )
            Tab(
                selected = selectedTab == 3,
                onClick = {
                    if (selectedTab != 3) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 3
                },
                modifier = Modifier.testTag("hr_tab_leave"),
                text = { Text(if (sw) "Likizo (${erpState.leaveRequests.count { it.status == "PENDING" }})" else "Leave (${erpState.leaveRequests.count { it.status == "PENDING" }})") }
            )
        }

        when (selectedTab) {
            0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (erpState.employees.isEmpty()) {
                    item {
                        EmptyErpCard(if (sw) "Bofya '+ Mfanyakazi' kuongeza wafanyakazi na mishahara yao." else "Tap '+ Employee' to add employees and monthly salaries.")
                    }
                } else {
                    items(erpState.employees, key = { it.id }) { emp ->
                        val slip = TanzaniaPayrollEngine.computeEmployeePayslip(emp, currency)
                        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${emp.employeeCode} • ${emp.fullName}", fontWeight = FontWeight.Bold)
                                    Text(emp.department, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                                }
                                Text("${emp.jobTitle} • ${emp.employmentType}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                Text(
                                    "${if (sw) "Jumla" else "Gross"}: ${displayMoney(slip.grossPayMinor)} | PAYE: ${displayMoney(slip.payeMinor)} | NSSF: ${displayMoney(slip.nssfEmployeeMinor)} | ${if (sw) "Halisi" else "Net"}: ${displayMoney(slip.netPayMinor)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
            1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = periodLabel,
                                onValueChange = { periodLabel = it },
                                label = { Text(if (sw) "Mwezi wa Malipo (YYYY-MM)" else "Payroll Period (YYYY-MM)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("payroll_period_input")
                            )
                            Text(if (sw) "Wafanyakazi Hai: ${liveSummary.employeeCount}" else "Active Staff: ${liveSummary.employeeCount}", style = MaterialTheme.typography.labelMedium)
                            SummaryRow(if (sw) "Jumla ya Mishahara Ghafi" else "Total Gross Pay", displayMoney(liveSummary.totalGrossMinor))
                            SummaryRow(if (sw) "Kodi ya PAYE (TRA)" else "TRA PAYE Tax", displayMoney(liveSummary.totalPayeMinor))
                            SummaryRow(
                                if (sw) "NSSF (10% Mfanyakazi + 10% Mwajiri)" else "NSSF (10% Emp + 10% Employer)",
                                "${displayMoney(liveSummary.totalNssfEmployeeMinor)} + ${displayMoney(liveSummary.totalNssfEmployerMinor)}"
                            )
                            SummaryRow(
                                if (sw) "SDL (3.5%) & WCF (0.5%)" else "SDL (3.5%) & WCF (0.5%)",
                                "${displayMoney(liveSummary.totalSdlMinor)} + ${displayMoney(liveSummary.totalWcfMinor)}"
                            )
                            SummaryRow(if (sw) "Jumla ya Mshahara Halisi" else "Total Net Pay", displayMoney(liveSummary.totalNetPayMinor))
                            SummaryRow(if (sw) "Gharama Jumla ya Mwajiri" else "Total Employer Cost", displayMoney(liveSummary.totalEmployerCostMinor))
                            if (canPostPayroll) {
                                Button(
                                    onClick = { erpDelegate.postMonthlyPayroll(periodLabel) },
                                    enabled = liveSummary.employeeCount > 0,
                                    modifier = Modifier.fillMaxWidth().testTag("post_payroll_button")
                                ) {
                                    Text(if (sw) "Chapisha Mishahara kwenye GL" else "Post Monthly Payroll to GL")
                                }
                            }
                        }
                    }
                }
                if (erpState.payrollRuns.isNotEmpty()) {
                    item { Text(if (sw) "Historia ya Malipo" else "Posted Payroll History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                    items(erpState.payrollRuns, key = { it.id }) { run ->
                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${run.periodLabel} (${run.employeeCount} staff)", fontWeight = FontWeight.Bold)
                                    Text(run.status, style = MaterialTheme.typography.labelSmall, color = posColors.success)
                                }
                                Text("${if (sw) "Halisi" else "Net"}: ${displayMoney(run.netPayMinor, run.currency)} • PAYE: ${displayMoney(run.payeMinor, run.currency)}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            2 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(
                        onClick = { showAddAttendance = true },
                        enabled = erpState.employees.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().testTag("log_attendance_button")
                    ) { Text(if (sw) "+ Andika Mahudhurio ya Leo" else "+ Log Daily Attendance") }
                }
                items(erpState.attendanceLogs, key = { it.id }) { att ->
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(att.employeeName, fontWeight = FontWeight.Bold)
                                Text("${att.dateIso} • ${att.checkInLabel}-${att.checkOutLabel} (${att.hoursWorked}h)", style = MaterialTheme.typography.labelSmall)
                            }
                            Text(att.status, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(
                        onClick = { showAddLeave = true },
                        enabled = erpState.employees.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().testTag("request_leave_button")
                    ) { Text(if (sw) "+ Omba Likizo" else "+ Submit Leave Request") }
                }
                items(erpState.leaveRequests, key = { it.id }) { req ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${req.employeeName} (${req.leaveType})", fontWeight = FontWeight.Bold)
                                Text(req.status, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Text("${req.startDateIso} → ${req.endDateIso} (${req.daysCount} days)", style = MaterialTheme.typography.bodySmall)
                            if (req.status == "PENDING" && canManageHr) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { erpDelegate.decideLeaveRequest(req.id, true) }, modifier = Modifier.testTag("approve_leave_${req.id}")) {
                                        Text(if (sw) "Kubali" else "Approve")
                                    }
                                    OutlinedButton(onClick = { erpDelegate.decideLeaveRequest(req.id, false) }, modifier = Modifier.testTag("reject_leave_${req.id}")) {
                                        Text(if (sw) "Kataa" else "Reject")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddEmployee) {
        var fullName by remember { mutableStateOf("") }
        var department by remember { mutableStateOf("Sales & POS") }
        var jobTitle by remember { mutableStateOf("Cashier") }
        var salaryStr by remember { mutableStateOf("") }
        var allowancesStr by remember { mutableStateOf("0") }
        var tin by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddEmployee = false },
            title = { Text(if (sw) "Ongeza Mfanyakazi" else "Add Employee") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.testTag("employee_name_input"))
                    OutlinedTextField(value = department, onValueChange = { department = it }, label = { Text("Department") }, singleLine = true)
                    OutlinedTextField(value = jobTitle, onValueChange = { jobTitle = it }, label = { Text("Job Title") }, singleLine = true)
                    OutlinedTextField(
                        value = salaryStr,
                        onValueChange = { salaryStr = it },
                        label = { Text("Basic Salary ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.testTag("employee_salary_input")
                    )
                    OutlinedTextField(
                        value = allowancesStr,
                        onValueChange = { allowancesStr = it },
                        label = { Text("Monthly Allowances ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(value = tin, onValueChange = { tin = it }, label = { Text("TRA TIN (Optional)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        erpDelegate.saveEmployee(
                            EmployeeRecord(
                                fullName = fullName,
                                department = department,
                                jobTitle = jobTitle,
                                branchId = posState.activeBranch?.id.orEmpty(),
                                basicSalaryMinor = (salaryStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L,
                                allowancesMinor = (allowancesStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L,
                                tinNumber = tin
                            )
                        )
                        showAddEmployee = false
                    },
                    modifier = Modifier.testTag("save_employee_button")
                ) { Text(if (sw) "Hifadhi" else "Save") }
            },
            dismissButton = { TextButton(onClick = { showAddEmployee = false }) { Text(if (sw) "Ghairi" else "Cancel") } }
        )
    }

    if (showAddAttendance && erpState.employees.isNotEmpty()) {
        var selectedEmp by remember { mutableStateOf(erpState.employees.first()) }
        var status by remember { mutableStateOf("PRESENT") }
        AlertDialog(
            onDismissRequest = { showAddAttendance = false },
            title = { Text(if (sw) "Andika Mahudhurio" else "Log Attendance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        erpState.employees.take(3).forEach { e ->
                            FilterChip(selected = selectedEmp.id == e.id, onClick = { selectedEmp = e }, label = { Text(e.fullName.take(14)) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PRESENT", "LATE", "ABSENT").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    erpDelegate.logAttendance(
                        AttendanceLog(
                            employeeId = selectedEmp.id,
                            employeeName = selectedEmp.fullName,
                            dateIso = LocalDate.now().toString(),
                            status = status
                        )
                    )
                    showAddAttendance = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddAttendance = false }) { Text("Cancel") } }
        )
    }

    if (showAddLeave && erpState.employees.isNotEmpty()) {
        var selectedEmp by remember { mutableStateOf(erpState.employees.first()) }
        var daysStr by remember { mutableStateOf("3") }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddLeave = false },
            title = { Text(if (sw) "Omba Likizo" else "Request Leave") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        erpState.employees.take(3).forEach { e ->
                            FilterChip(selected = selectedEmp.id == e.id, onClick = { selectedEmp = e }, label = { Text(e.fullName.take(14)) })
                        }
                    }
                    OutlinedTextField(value = daysStr, onValueChange = { daysStr = it }, label = { Text("Days Count") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val today = LocalDate.now()
                    val days = (daysStr.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                    erpDelegate.submitLeaveRequest(
                        LeaveRequest(
                            employeeId = selectedEmp.id,
                            employeeName = selectedEmp.fullName,
                            startDateIso = today.toString(),
                            endDateIso = today.plusDays(days - 1L).toString(),
                            daysCount = days,
                            reason = reason
                        )
                    )
                    showAddLeave = false
                }) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showAddLeave = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalPosColors.current.mutedText)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun EmptyErpCard(text: String) {
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Text(text, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = LocalPosColors.current.mutedText)
    }
}

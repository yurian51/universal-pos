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
import androidx.compose.material3.SecondaryTabRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import space.altavox.domain.erp.ErpOperationsEngine
import space.altavox.domain.erp.FleetTripLog
import space.altavox.domain.erp.FleetVehicleRecord
import space.altavox.domain.erp.ProjectRecord
import space.altavox.domain.erp.ProjectTaskRecord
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FleetProjectsScreen(
    posState: PosUiState,
    erpState: ErpUiState,
    erpDelegate: ErpViewModelDelegate,
    hideAmounts: Boolean = false,
    onToggleHideAmounts: ((Boolean) -> Unit)? = null
) {
    val sw = posState.language == "sw"
    val haptic = LocalHapticFeedback.current
    val currency = posState.activeBusiness?.currency ?: "TZS"
    val scale = MoneyFormatter.minorUnitScale(currency)
    val posColors = LocalPosColors.current
    var localHideOverride by remember(hideAmounts) { mutableStateOf<Boolean?>(null) }
    val effectiveHide = localHideOverride ?: hideAmounts
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), effectiveHide)
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var loggingVehicle by remember { mutableStateOf<FleetVehicleRecord?>(null) }
    var showAddProject by remember { mutableStateOf(false) }
    var addingTaskProject by remember { mutableStateOf<ProjectRecord?>(null) }

    val canEdit = posState.hasPermission(PosPermission.MANAGE_PRODUCTION) ||
        posState.hasPermission(PosPermission.MANAGE_INVENTORY) ||
        posState.hasPermission(PosPermission.MANAGE_SETTINGS)

    val fleetSummary = remember(erpState.fleetVehicles, erpState.fleetLogs) {
        ErpOperationsEngine.summarizeFleet(erpState.fleetVehicles, erpState.fleetLogs)
    }
    val projectSummary = remember(erpState.projects) {
        ErpOperationsEngine.summarizeProjects(erpState.projects)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).testTag("fleet_projects_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PosPageHeader(
            title = if (sw) "Magari & Miradi (ERP)" else "Fleet & Projects ERP",
            subtitle = if (sw) "Safari, mafuta, huduma ya magari, bajeti ya miradi & kazi" else "Delivery fleet odometer/fuel tracking and project budget costing",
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
                    tag = "fleet_privacy_toggle_button"
                )
                if (canEdit) {
                    Button(
                        onClick = { if (selectedTab == 0) showAddVehicle = true else showAddProject = true },
                        modifier = Modifier.testTag("add_fleet_or_project_button")
                    ) {
                        Text(
                            if (selectedTab == 0) {
                                if (sw) "+ Gari" else "+ Vehicle"
                            } else {
                                if (sw) "+ Mradi" else "+ Project"
                            }
                        )
                    }
                }
            }
        )

        SecondaryTabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    if (selectedTab != 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 0
                },
                modifier = Modifier.testTag("tab_fleet"),
                text = { Text(if (sw) "Magari (${fleetSummary.totalVehicles})" else "Fleet (${fleetSummary.totalVehicles})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    if (selectedTab != 1) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedTab = 1
                },
                modifier = Modifier.testTag("tab_projects"),
                text = { Text(if (sw) "Miradi (${projectSummary.totalProjects})" else "Projects (${projectSummary.totalProjects})") }
            )
        }

        if (selectedTab == 0) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${if (sw) "Umbali" else "Distance"}: ${fleetSummary.totalDistanceKm} km • ${if (sw) "Mafuta" else "Fuel"}: ${"%.1f".format(fleetSummary.totalFuelLiters)} L",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                "${if (sw) "Gharama" else "Cost"}: ${displayMoney(fleetSummary.totalOperatingCostMinor)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                items(erpState.fleetVehicles, key = { it.id }) { v ->
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${v.plateNumber} • ${v.makeModel}", fontWeight = FontWeight.Bold)
                                Text(v.status, style = MaterialTheme.typography.labelSmall, color = posColors.accentBlue)
                            }
                            Text("Driver: ${v.driverName.ifBlank { "Unassigned" }} • Odometer: ${v.currentOdometerKm} km (Service @ ${v.nextServiceOdometerKm} km)", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { loggingVehicle = v }, modifier = Modifier.testTag("log_fleet_${v.id}")) {
                                Text(if (sw) "+ Safari / Mafuta" else "+ Log Trip / Fuel / Service")
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${if (sw) "Hai" else "Active"}: ${projectSummary.activeProjects} • ${if (sw) "Zaidi ya bajeti" else "Over budget"}: ${projectSummary.overBudgetProjects}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                "${if (sw) "Iliyotumika" else "Spent"}: ${displayMoney(projectSummary.totalSpentMinor)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                items(erpState.projects, key = { it.id }) { proj ->
                    val tasks = erpState.projectTasks.filter { it.projectId == proj.id }
                    val overBudget = proj.budgetMinor > 0L && proj.spentCostMinor > proj.budgetMinor
                    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), border = BorderStroke(1.dp, posColors.border)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${proj.projectCode} • ${proj.name}", fontWeight = FontWeight.Bold)
                                Text(proj.status, style = MaterialTheme.typography.labelSmall, color = if (overBudget) posColors.danger else posColors.success)
                            }
                            Text(
                                "${if (sw) "Mteja" else "Client"}: ${proj.clientName} • ${if (sw) "Bajeti" else "Budget"}: ${displayMoney(proj.budgetMinor)} • ${if (sw) "Iliyotumika" else "Spent"}: ${displayMoney(proj.spentCostMinor)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            tasks.take(3).forEach { t ->
                                Text("• ${t.title} [${t.status}] (${displayMoney(t.actualCostMinor)})", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                            OutlinedButton(onClick = { addingTaskProject = proj }, modifier = Modifier.testTag("add_task_${proj.id}")) {
                                Text(if (sw) "+ Kazi ya Mradi" else "+ Add Task / Cost")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddVehicle) {
        var plate by remember { mutableStateOf("") }
        var make by remember { mutableStateOf("") }
        var driver by remember { mutableStateOf("") }
        var odo by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddVehicle = false },
            title = { Text("Add Fleet Vehicle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = plate, onValueChange = { plate = it }, label = { Text("Plate Number (e.g. T 123 ABC)") }, singleLine = true, modifier = Modifier.testTag("vehicle_plate_input"))
                    OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text("Make & Model") }, singleLine = true)
                    OutlinedTextField(value = driver, onValueChange = { driver = it }, label = { Text("Driver Name") }, singleLine = true)
                    OutlinedTextField(value = odo, onValueChange = { odo = it }, label = { Text("Current Odometer (km)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    erpDelegate.saveFleetVehicle(
                        FleetVehicleRecord(
                            plateNumber = plate,
                            makeModel = make,
                            branchId = posState.activeBranch?.id.orEmpty(),
                            driverName = driver,
                            currentOdometerKm = (odo.toLongOrNull() ?: 0L).coerceAtLeast(0L)
                        )
                    )
                    showAddVehicle = false
                }, modifier = Modifier.testTag("save_vehicle_button")) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddVehicle = false }) { Text("Cancel") } }
        )
    }

    loggingVehicle?.let { veh ->
        var logType by remember { mutableStateOf("TRIP") }
        var route by remember { mutableStateOf("") }
        var distStr by remember { mutableStateOf("0") }
        var fuelStr by remember { mutableStateOf("0") }
        var costStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { loggingVehicle = null },
            title = { Text("Log ${veh.plateNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TRIP", "FUEL", "SERVICE").forEach { t ->
                            FilterChip(selected = logType == t, onClick = { logType = t }, label = { Text(t) })
                        }
                    }
                    OutlinedTextField(value = route, onValueChange = { route = it }, label = { Text("Route / Fuel Station / Garage") }, singleLine = true)
                    OutlinedTextField(value = distStr, onValueChange = { distStr = it }, label = { Text("Distance (km)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    OutlinedTextField(value = fuelStr, onValueChange = { fuelStr = it }, label = { Text("Fuel (Liters)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = costStr, onValueChange = { costStr = it }, label = { Text("Cost ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    erpDelegate.logFleetActivity(
                        veh,
                        FleetTripLog(
                            vehicleId = veh.id,
                            plateNumber = veh.plateNumber,
                            logType = logType,
                            dateIso = LocalDate.now().toString(),
                            routeOrStation = route,
                            distanceKm = (distStr.toLongOrNull() ?: 0L).coerceAtLeast(0L),
                            fuelLiters = (fuelStr.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                            costMinor = (costStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L
                        )
                    )
                    loggingVehicle = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { loggingVehicle = null }) { Text("Cancel") } }
        )
    }

    if (showAddProject) {
        var name by remember { mutableStateOf("") }
        var client by remember { mutableStateOf("") }
        var budgetStr by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddProject = false },
            title = { Text("Create Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, singleLine = true, modifier = Modifier.testTag("project_name_input"))
                    OutlinedTextField(value = client, onValueChange = { client = it }, label = { Text("Client / Site") }, singleLine = true)
                    OutlinedTextField(value = budgetStr, onValueChange = { budgetStr = it }, label = { Text("Budget ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    erpDelegate.saveProject(
                        ProjectRecord(
                            name = name,
                            clientName = client,
                            branchId = posState.activeBranch?.id.orEmpty(),
                            budgetMinor = (budgetStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L,
                            startDateIso = LocalDate.now().toString()
                        )
                    )
                    showAddProject = false
                }, modifier = Modifier.testTag("save_project_button")) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddProject = false }) { Text("Cancel") } }
        )
    }

    addingTaskProject?.let { proj ->
        var title by remember { mutableStateOf("") }
        var costStr by remember { mutableStateOf("0") }
        var status by remember { mutableStateOf("IN_PROGRESS") }
        AlertDialog(
            onDismissRequest = { addingTaskProject = null },
            title = { Text("Task for ${proj.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task Title") }, singleLine = true)
                    OutlinedTextField(value = costStr, onValueChange = { costStr = it }, label = { Text("Actual Cost ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TODO", "IN_PROGRESS", "DONE").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    erpDelegate.saveProjectTask(
                        proj,
                        ProjectTaskRecord(
                            projectId = proj.id,
                            title = title,
                            actualCostMinor = (costStr.toDoubleOrNull()?.times(scale))?.toLong() ?: 0L,
                            status = status
                        )
                    )
                    addingTaskProject = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { addingTaskProject = null }) { Text("Cancel") } }
        )
    }
}

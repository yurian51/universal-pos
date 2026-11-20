package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.security.AndroidKeystoreVault
import com.example.data.security.PosLocalPreferences
import com.example.data.security.PosPreferencesStore
import com.example.domain.engines.BusinessDnaEngine
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.AppBrand
import com.example.domain.model.Business
import com.example.domain.model.BusinessMember
import com.example.domain.model.IndustryProfile
import com.example.domain.model.PosPermission
import com.example.domain.model.PosRole
import com.example.domain.model.RolePermissionMatrix
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.hardware.ThermalPrinterDevice
import com.example.ui.hardware.ThermalPrinterManager
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalPosColors
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun SettingsScreen(
    state: PosUiState,
    viewModel: PosViewModel,
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onOpenAbout: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddBranch by remember { mutableStateOf(false) }
    var showCreateBusiness by remember { mutableStateOf(false) }
    var showStaffDialog by remember { mutableStateOf(false) }
    var editingStaff by remember { mutableStateOf<BusinessMember?>(null) }

    val posColors = LocalPosColors.current
    val tz = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Business") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text(state.strings.branches) })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text(state.strings.employees) })
            Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text(state.strings.auditLogs) })
            Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Security & Printer") })
        }

        when (selectedTab) {
            0 -> {
                val biz = state.activeBusiness
                if (biz != null) {
                    BusinessSettingsEditor(
                        biz = biz,
                        allBusinesses = state.businesses,
                        canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS),
                        onSwitchBusiness = { viewModel.switchBusiness(it) },
                        onOpenCreateBusiness = { showCreateBusiness = true },
                        onSave = { viewModel.updateBusinessSettings(it) }
                    )
                }
            }
            1 -> {
                val canManageSettings = state.hasPermission(PosPermission.MANAGE_SETTINGS)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Branches (${state.branches.size}) & Warehouses (${state.warehouses.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (canManageSettings) {
                        Button(onClick = { showAddBranch = true }, modifier = Modifier.testTag("add_branch_button")) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Branch")
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.branches, key = { it.id }) { br ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${br.name} (${br.code}) ${if (br.isMain) "• HQ" else ""}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text("${br.address} • ${br.phone} • Mgr: ${br.managerName}", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                            }
                        }
                    }
                }
            }
            2 -> {
                val canManageStaff = state.hasPermission(PosPermission.MANAGE_EMPLOYEES)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Staff & 14-Role RBAC (${state.members.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (canManageStaff) {
                        Button(onClick = { editingStaff = null; showStaffDialog = true }, modifier = Modifier.testTag("add_staff_button")) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Staff")
                        }
                    }
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.members, key = { it.id }) { m ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${m.displayName} (${m.role})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("${m.email} • Active: ${m.isActive} • ${m.permissions.size} permissions", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                if (canManageStaff) {
                                    IconButton(onClick = { editingStaff = m; showStaffDialog = true }) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit staff role")
                                    }
                                }
                            }
                        }
                    }
                }
            }
            3 -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.auditLogs, key = { it.id }) { log ->
                        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${log.action} • ${log.entityType}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(MoneyFormatter.formatTimestamp(log.createdAt, tz), style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                                Text("Actor: ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                            }
                        }
                    }
                }
            }
            else -> {
                SecurityPrinterBackupTab(
                    state = state,
                    prefs = prefs,
                    prefsStore = prefsStore,
                    onOpenAbout = onOpenAbout
                )
            }
        }
    }

    if (showAddBranch) {
        var name by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var address by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var manager by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBranch = false },
            title = { Text("Create Branch & Warehouse") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Branch Name*") }, singleLine = true)
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code (e.g. ARU-02)") }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(value = manager, onValueChange = { manager = it }, label = { Text("Manager Name") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    viewModel.createBranch(name.trim(), code.trim(), address.trim(), phone.trim(), manager.trim())
                    showAddBranch = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddBranch = false }) { Text("Cancel") } }
        )
    }

    if (showStaffDialog) {
        StaffRoleDialog(
            existing = editingStaff,
            branches = state.branches,
            onDismiss = { showStaffDialog = false },
            onSave = { uid, name, email, role, branchId, perms, active ->
                viewModel.saveStaffMember(uid, name, email, role, branchId, perms, active)
                showStaffDialog = false
            }
        )
    }

    if (showCreateBusiness) {
        var newBizName by remember { mutableStateOf("") }
        var newBizCurrency by remember { mutableStateOf(state.activeBusiness?.currency ?: "TZS") }
        var newBizCountry by remember { mutableStateOf(state.activeBusiness?.country ?: "Tanzania") }
        var newProfile by remember { mutableStateOf(IndustryProfile.RETAIL) }
        AlertDialog(
            onDismissRequest = { showCreateBusiness = false },
            title = { Text("Create Business Workspace") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newBizName, onValueChange = { newBizName = it }, label = { Text("Business Name*") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("new_business_name_input"))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = newBizCountry, onValueChange = { newBizCountry = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = newBizCurrency, onValueChange = { newBizCurrency = it.uppercase() }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Text("Primary Industry DNA:", style = MaterialTheme.typography.labelMedium)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IndustryProfile.entries.forEach { prof ->
                            FilterChip(selected = newProfile == prof, onClick = { newProfile = prof }, label = { Text(prof.displayName) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = newBizName.isNotBlank(),
                    modifier = Modifier.testTag("confirm_create_business_button"),
                    onClick = {
                        viewModel.createAdditionalBusiness(
                            name = newBizName.trim(),
                            businessType = newProfile.displayName,
                            industryProfiles = listOf(newProfile.name),
                            currency = newBizCurrency.trim().ifBlank { "TZS" },
                            country = newBizCountry.trim().ifBlank { "Tanzania" }
                        )
                        showCreateBusiness = false
                    }
                ) { Text("Create Workspace") }
            },
            dismissButton = { TextButton(onClick = { showCreateBusiness = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusinessSettingsEditor(
    biz: Business,
    allBusinesses: List<Business>,
    canManageSettings: Boolean,
    onSwitchBusiness: (String) -> Unit,
    onOpenCreateBusiness: () -> Unit,
    onSave: (Business) -> Unit
) {
    var name by remember(biz.id) { mutableStateOf(biz.name) }
    var bizType by remember(biz.id) { mutableStateOf(biz.businessType) }
    var activeProfiles by remember(biz.id) { mutableStateOf(BusinessDnaEngine.activeProfiles(biz)) }
    var country by remember(biz.id) { mutableStateOf(biz.country) }
    var currency by remember(biz.id) { mutableStateOf(biz.currency) }
    var fxSummary by remember(biz.id) { mutableStateOf(biz.fxRatesSummary) }
    var fiscalPeriod by remember(biz.id) { mutableStateOf(biz.fiscalPeriodLabel) }
    var timezone by remember(biz.id) { mutableStateOf(biz.timezone) }
    var taxPct by remember(biz.id) { mutableStateOf((biz.taxRateBps / 100.0).toString()) }
    var tin by remember(biz.id) { mutableStateOf(biz.tinNumber) }
    var vat by remember(biz.id) { mutableStateOf(biz.vatNumber) }
    var address by remember(biz.id) { mutableStateOf(biz.address) }
    var phone by remember(biz.id) { mutableStateOf(biz.phone) }
    var footer by remember(biz.id) { mutableStateOf(biz.receiptFooter) }
    var widthMm by remember(biz.id) { mutableStateOf(biz.printerWidthMm) }
    var enableRestaurant by remember(biz.id) { mutableStateOf(biz.enableRestaurantModule) }
    var enablePharmacy by remember(biz.id) { mutableStateOf(biz.enablePharmacyModule) }
    var taxInclusive by remember(biz.id) { mutableStateOf(biz.taxInclusivePricing) }
    var maxDiscPct by remember(biz.id) { mutableStateOf(biz.profitAlertMaxDiscountPct.toString()) }
    var minMarginPct by remember(biz.id) { mutableStateOf(biz.profitAlertMinMarginPct.toString()) }
    var cashVarLimit by remember(biz.id) { mutableStateOf(biz.profitAlertCashVarianceMinor.toString()) }

    val posColors = LocalPosColors.current

    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Multi-Business Workspaces Card
        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Business, contentDescription = null, tint = posColors.accentBlue)
                        Text("Business Workspaces (${allBusinesses.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(onClick = onOpenCreateBusiness, modifier = Modifier.testTag("settings_create_business_button")) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("New Business")
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allBusinesses.forEach { b ->
                        FilterChip(
                            selected = b.id == biz.id,
                            onClick = { onSwitchBusiness(b.id) },
                            label = { Text("${b.name} (${b.currency})") }
                        )
                    }
                }
            }
        }

        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        // Engine 04: Universal Business DNA (15 Simultaneous Industry Profiles)
        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Universal Business DNA (${activeProfiles.size}/15 Active)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Activate any combination of industry profiles simultaneously without hard-coded silos.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IndustryProfile.entries.forEach { prof ->
                        val selected = activeProfiles.contains(prof)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected && activeProfiles.size > 1) activeProfiles - prof else activeProfiles + prof
                                activeProfiles = next
                                if (next.contains(IndustryProfile.RESTAURANT) || next.contains(IndustryProfile.HOSPITALITY)) enableRestaurant = true
                                if (next.contains(IndustryProfile.PHARMACY) || next.contains(IndustryProfile.HEALTHCARE)) enablePharmacy = true
                            },
                            label = { Text(prof.displayName, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("dna_profile_${prof.name}")
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = currency, onValueChange = { currency = it.uppercase() }, label = { Text("Base Currency (TZS/USD)") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = fxSummary, onValueChange = { fxSummary = it }, label = { Text("FX Rates (e.g. USD=2650)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = fiscalPeriod, onValueChange = { fiscalPeriod = it }, label = { Text("Fiscal Period") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = timezone, onValueChange = { timezone = it }, label = { Text("Timezone") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = taxPct, onValueChange = { taxPct = it }, label = { Text("VAT / Tax %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = tin, onValueChange = { tin = it }, label = { Text("TIN Number") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = vat, onValueChange = { vat = it }, label = { Text("VAT / VRN") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("Receipt Footer") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        // Engine 03: Profit Protection Thresholds
        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Profit Protection Guardrail Thresholds", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = maxDiscPct, onValueChange = { maxDiscPct = it.filter { c -> c.isDigit() } }, label = { Text("Max Discount %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = minMarginPct, onValueChange = { minMarginPct = it.filter { c -> c.isDigit() } }, label = { Text("Min Margin %") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = cashVarLimit, onValueChange = { cashVarLimit = it.filter { c -> c.isDigit() } }, label = { Text("Cash Var Limit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Thermal Paper:", style = MaterialTheme.typography.bodyMedium)
            FilterChip(selected = widthMm == 58L, onClick = { widthMm = 58L }, label = { Text("58mm") })
            FilterChip(selected = widthMm == 80L, onClick = { widthMm = 80L }, label = { Text("80mm") })
        }
        Card(shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Configurable Industry Modules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Restaurant & Hospitality (Tables & KDS)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = enableRestaurant, onCheckedChange = { enableRestaurant = it }, modifier = Modifier.testTag("toggle_restaurant_module"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pharmacy & Medical (Rx, FEFO, Quarantine)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = enablePharmacy, onCheckedChange = { enablePharmacy = it }, modifier = Modifier.testTag("toggle_pharmacy_module"))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Tax-Inclusive Catalog Pricing", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = taxInclusive, onCheckedChange = { taxInclusive = it })
                }
            }
        }
        Button(
            enabled = canManageSettings,
            onClick = {
                val bps = ((taxPct.toDoubleOrNull() ?: 18.0) * 100.0).toLong().coerceIn(0L, 5000L)
                onSave(
                    biz.copy(
                        name = name.trim(),
                        businessType = bizType,
                        industryProfiles = activeProfiles.map { it.name },
                        country = country.trim(),
                        currency = currency.trim().ifBlank { "TZS" },
                        baseCurrency = currency.trim().ifBlank { "TZS" },
                        fxRatesSummary = fxSummary.trim(),
                        fiscalPeriodLabel = fiscalPeriod.trim().ifBlank { "FY2026" },
                        timezone = timezone.trim().ifBlank { "Africa/Dar_es_Salaam" },
                        taxRateBps = bps,
                        tinNumber = tin.trim(),
                        vatNumber = vat.trim(),
                        address = address.trim(),
                        phone = phone.trim(),
                        receiptFooter = footer.trim(),
                        printerWidthMm = widthMm,
                        enableRestaurantModule = enableRestaurant,
                        enablePharmacyModule = enablePharmacy,
                        taxInclusivePricing = taxInclusive,
                        profitAlertMaxDiscountPct = maxDiscPct.toLongOrNull()?.coerceIn(1L, 90L) ?: 15L,
                        profitAlertMinMarginPct = minMarginPct.toLongOrNull()?.coerceIn(0L, 80L) ?: 5L,
                        profitAlertCashVarianceMinor = cashVarLimit.toLongOrNull()?.coerceAtLeast(0L) ?: 5000L
                    )
                )
            },
            modifier = Modifier.fillMaxWidth().testTag("save_business_settings_button")
        ) {
            Text(if (canManageSettings) "Save Business Configuration" else "View-Only (MANAGE_SETTINGS Required)")
        }
        AltavoxAttributionFooter()
    }
}

@Composable
private fun AltavoxAttributionFooter() {
    val uriHandler = LocalUriHandler.current
    val posColors = LocalPosColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = AppBrand.DEVELOPER_ATTRIBUTION,
            style = MaterialTheme.typography.labelSmall,
            color = posColors.mutedText,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("settings_developer_attribution")
        )
        Text(
            text = AppBrand.OFFICIAL_WEBSITE,
            style = MaterialTheme.typography.labelSmall,
            color = posColors.accentBlue,
            textDecoration = TextDecoration.Underline,
            modifier = Modifier
                .clickable { uriHandler.openUri(AppBrand.OFFICIAL_WEBSITE) }
                .testTag("settings_website_link")
        )
    }
}

@Composable
private fun SecurityPrinterBackupTab(
    state: PosUiState,
    prefs: PosLocalPreferences,
    prefsStore: PosPreferencesStore?,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    var discoveredPrinters by remember { mutableStateOf(ThermalPrinterManager.listAvailablePrinters(context)) }
    var statusText by remember { mutableStateOf<String?>(null) }

    val btLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            discoveredPrinters = ThermalPrinterManager.listAvailablePrinters(context)
            statusText = "Found ${discoveredPrinters.size} paired Bluetooth/USB printer(s)."
        } else {
            statusText = "Bluetooth permission denied."
        }
    }

    val encryptedBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val biz = state.activeBusiness
            val snapshotJson = JSONObject().apply {
                put("businessName", biz?.name ?: "Universal POS")
                put("businessId", biz?.id ?: "")
                put("currency", biz?.currency ?: "TZS")
                put("productsCount", state.products.size)
                put("salesCount", state.sales.size)
                put("customersCount", state.customers.size)
                put("expensesCount", state.expenses.size)
                put("queuedOfflineSales", state.offlineQueue.size)
            }.toString()
            val sealed = AndroidKeystoreVault.sealBackupEnvelope(
                businessId = biz?.id ?: "workspace",
                businessName = biz?.name ?: AppBrand.APP_NAME,
                jsonPayload = snapshotJson
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(sealed.toByteArray()) }
            }.onSuccess {
                statusText = "Encrypted Keystore AES-256-GCM backup exported."
            }.onFailure { err ->
                statusText = "Backup export failed: ${err.message}"
            }
        }
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        statusText?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = posColors.accentBlue)
        }

        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Print, contentDescription = null, tint = posColors.accentBlue)
                    Text("Thermal Printer (Bluetooth & USB ESC/POS)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Active Printer: ${prefs.preferredPrinterName.ifBlank { "Auto-detect / System Print" }}",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    onClick = {
                        if (!ThermalPrinterManager.hasBluetoothPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            btLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            discoveredPrinters = ThermalPrinterManager.listAvailablePrinters(context)
                            statusText = "Found ${discoveredPrinters.size} paired Bluetooth/USB printer(s)."
                        }
                    }
                ) {
                    Text("Scan Paired Bluetooth & USB Printers")
                }
                if (discoveredPrinters.isEmpty()) {
                    Text("No paired ESC/POS printers found yet. Pair in Android Bluetooth settings or connect USB printer.", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                } else {
                    discoveredPrinters.forEach { dev: ThermalPrinterDevice ->
                        FilterChip(
                            selected = prefs.preferredPrinterAddress == dev.id,
                            onClick = {
                                scope.launch {
                                    prefsStore?.setPreferredPrinter(dev.id, dev.name)
                                    statusText = "Selected ${dev.name} (${dev.transport})"
                                }
                            },
                            label = { Text("${dev.name} (${dev.transport})") }
                        )
                    }
                }
            }
        }

        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Security, contentDescription = null, tint = posColors.success)
                    Text("Android Keystore, Session & Encrypted Backup", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = AndroidKeystoreVault.getKeystoreStatusSummary(),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFamily
                )
                Text(
                    text = "Device Session ID: ${prefs.deviceSessionId.ifBlank { "Initializing..." }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val nextId = prefsStore?.rotateDeviceSessionId()
                                statusText = "Rotated terminal session key: $nextId"
                            }
                        }
                    ) { Text("Rotate Session") }
                    Button(
                        onClick = {
                            encryptedBackupLauncher.launch("universal_pos_encrypted_backup.json")
                        }
                    ) { Text("Encrypted Backup") }
                }
            }
        }

        HybridBridgeDiagnosticsCard(
            queuedOfflineCount = state.offlineQueue.size
        )

        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = posColors.accentBlue)
                    Text("Developer & Application Information", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider()
                OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth().testTag("settings_open_about_button")) {
                    Text("Open Full About & Licensing Page")
                }
                AltavoxAttributionFooter()
            }
        }
    }
}

@Composable
private fun HybridBridgeDiagnosticsCard(queuedOfflineCount: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    val coordinator = remember { com.example.nativebridge.pigeon.BridgeOperationCoordinator() }
    val deviceBridge = remember(context) {
        com.example.nativebridge.services.AndroidDeviceManagementBridge(context.applicationContext, coordinator)
    }
    val scannerBridge = remember(context) {
        com.example.nativebridge.hardware.AndroidScannerBridge(context.applicationContext, coordinator)
    }
    val nfcBridge = remember(context) {
        com.example.nativebridge.hardware.AndroidNfcBridge(context.applicationContext, coordinator)
    }
    val bioBridge = remember(context) {
        com.example.nativebridge.hardware.AndroidBiometricBridge(context.applicationContext, coordinator)
    }
    var diagSummary by remember {
        mutableStateOf<String?>(null)
    }

    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Hybrid Kotlin Engine & Pigeon Bridges (${com.example.nativebridge.pigeon.PigeonChannelNames.allChannels.size} Channels)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Printers • Scanner • Cash Drawer • NFC • Payment Terminal • Device • Biometrics • Background Sync ($queuedOfflineCount queued) • Encrypted Vault",
                style = MaterialTheme.typography.labelSmall,
                color = posColors.mutedText
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val dev = deviceBridge.getDiagnostics(
                            com.example.nativebridge.pigeon.DeviceDiagnosticsRequest(operationId = "ui-diag-dev")
                        )
                        val scan = scannerBridge.getCapabilities(
                            com.example.nativebridge.pigeon.ScannerCapabilityRequest(operationId = "ui-diag-scan")
                        )
                        val nfc = nfcBridge.getCapabilities(
                            com.example.nativebridge.pigeon.NfcCapabilityRequest(operationId = "ui-diag-nfc")
                        )
                        val bio = bioBridge.checkCapabilities(
                            com.example.nativebridge.pigeon.BiometricCapabilityRequest(operationId = "ui-diag-bio")
                        )
                        diagSummary = buildString {
                            appendLine("${dev.deviceModel} • ${dev.osVersion}")
                            appendLine("Network: ${if (dev.connectivity.online) "ONLINE" else "OFFLINE"} (${dev.connectivity.transport})")
                            appendLine("Camera: ${scan.cameraAvailable} (Perm=${scan.cameraPermissionGranted}) • USB HID: ${scan.usbHidScannerAttached}")
                            appendLine("NFC: HW=${nfc.hardwarePresent}, Enabled=${nfc.nfcEnabled} • Bio/Lock: ${bio.biometricHardwareAvailable}/${bio.deviceSecureLockEnabled}")
                            append("Keystore: ${dev.capabilities.keystoreSupported} • Battery: ${dev.batteryPercent}%")
                        }
                    }
                },
                modifier = Modifier.testTag("run_bridge_diagnostics_button")
            ) {
                Text("Run Hardware & Bridge Diagnostics")
            }
            diagSummary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFamily,
                    modifier = Modifier.testTag("bridge_diagnostics_output")
                )
            }
        }
    }
}

@Composable
private fun StaffRoleDialog(
    existing: BusinessMember?,
    branches: List<com.example.domain.model.Branch>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, PosRole, String, List<String>, Boolean) -> Unit
) {
    var uid by remember { mutableStateOf(existing?.userId ?: "staff_${(100..999).random()}") }
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var role by remember { mutableStateOf(PosRole.entries.firstOrNull { it.name == existing?.role } ?: PosRole.CASHIER) }
    var branchId by remember { mutableStateOf(existing?.branchId ?: (branches.firstOrNull()?.id ?: "")) }
    var selectedPerms by remember {
        mutableStateOf(
            existing?.permissions?.toSet() ?: RolePermissionMatrix.defaultPermissionsFor(role).map { it.name }.toSet()
        )
    }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Staff Member" else "Edit Staff & Permissions") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = uid, onValueChange = { uid = it }, enabled = existing == null, label = { Text("Firebase User UID*") }, singleLine = true)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name*") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                Text("Role", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PosRole.entries.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = {
                                role = r
                                selectedPerms = RolePermissionMatrix.defaultPermissionsFor(r).map { it.name }.toSet()
                            },
                            label = { Text(r.label) }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Account Active")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                Text("Granular Permissions", style = MaterialTheme.typography.labelMedium)
                PosPermission.entries.forEach { perm ->
                    val checked = selectedPerms.contains(perm.name)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { c ->
                                selectedPerms = if (c) selectedPerms + perm.name else selectedPerms - perm.name
                            }
                        )
                        Text(perm.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = uid.isNotBlank() && name.isNotBlank(), onClick = {
                onSave(uid.trim(), name.trim(), email.trim(), role, branchId, selectedPerms.toList(), isActive)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

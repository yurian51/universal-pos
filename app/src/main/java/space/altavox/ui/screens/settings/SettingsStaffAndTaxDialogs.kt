package space.altavox.ui.screens.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale
import space.altavox.domain.model.Branch
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.CoreRolePreset
import space.altavox.domain.model.CustomRoleTemplate
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.domain.model.TaxGroup
import space.altavox.domain.model.TaxRate
import space.altavox.domain.model.UserDirectoryEntry
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StaffRoleDialog(
    existing: BusinessMember?,
    ownerId: String,
    branches: List<Branch>,
    roleTemplates: List<CustomRoleTemplate> = emptyList(),
    onLookupEmail: (String, (Result<UserDirectoryEntry?>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String, PosRole, String, List<String>, Boolean) -> Unit
) {
    val posColors = LocalPosColors.current
    val isEditingOwner = existing != null && existing.userId == ownerId
    var uid by remember { mutableStateOf(existing?.userId ?: "") }
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var isLookingUp by remember { mutableStateOf(false) }
    var lookupFeedback by remember { mutableStateOf<String?>(null) }
    var lookupFound by remember { mutableStateOf(false) }
    var role by remember { mutableStateOf(RolePermissionMatrix.resolveRole(existing?.role) ?: PosRole.CASHIER) }
    var branchId by remember { mutableStateOf(existing?.branchId ?: (branches.firstOrNull()?.id ?: "")) }
    var selectedPerms by remember {
        mutableStateOf(
            if (existing != null) {
                RolePermissionMatrix.effectivePermissions(existing).map { it.name }.toSet()
            } else {
                RolePermissionMatrix.defaultPermissionsFor(role).map { it.name }.toSet()
            }
        )
    }
    var isActive by remember { mutableStateOf(existing?.isActive ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Assign Staff Role" else "Edit Staff & Permissions") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it; lookupFeedback = null },
                        label = { Text("Account Email") },
                        placeholder = { Text("cashier@company.com") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("staff_email_input")
                    )
                    if (existing == null) {
                        FilledTonalButton(
                            enabled = email.contains("@") && !isLookingUp,
                            onClick = {
                                isLookingUp = true
                                lookupFeedback = null
                                onLookupEmail(email.trim()) { res ->
                                    isLookingUp = false
                                    res.onSuccess { entry ->
                                        if (entry != null && entry.userId.isNotBlank()) {
                                            uid = entry.userId
                                            if (name.isBlank()) name = entry.displayName
                                            if (email.isBlank()) email = entry.email
                                            lookupFound = true
                                            lookupFeedback = "Verified user ${entry.displayName} (${entry.userId.take(10)}...)"
                                        } else {
                                            lookupFound = false
                                            lookupFeedback = "No signed-in user directory record yet. Paste their Firebase UID below."
                                        }
                                    }.onFailure { err ->
                                        lookupFound = false
                                        lookupFeedback = err.message ?: "Lookup failed"
                                    }
                                }
                            },
                            modifier = Modifier.testTag("staff_email_lookup_button")
                        ) {
                            if (isLookingUp) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = "Lookup account", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Find")
                            }
                        }
                    }
                }
                lookupFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (lookupFound) posColors.success else posColors.warning
                    )
                }
                OutlinedTextField(
                    value = uid,
                    onValueChange = { uid = it },
                    enabled = existing == null,
                    label = { Text("Firebase User UID*") },
                    placeholder = { Text("Auto-filled via Find or paste UID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("staff_uid_input")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name*") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("staff_name_input")
                )
                if (roleTemplates.isNotEmpty() && !isEditingOwner) {
                    Text("Custom Role Templates", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        roleTemplates.forEach { tpl ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    role = RolePermissionMatrix.resolveRole(tpl.baseRole) ?: PosRole.CASHIER
                                    selectedPerms = tpl.permissions.toSet()
                                },
                                label = { Text(tpl.name) }
                            )
                        }
                    }
                }
                Text("Core Role Presets (Quick Assign)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                val activePreset = CoreRolePreset.fromPosRole(role)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CoreRolePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = activePreset == preset,
                            enabled = !isEditingOwner,
                            onClick = {
                                role = preset.mappedRole
                                selectedPerms = RolePermissionMatrix.defaultPermissionsFor(preset.mappedRole).map { it.name }.toSet()
                            },
                            label = { Text(preset.label) },
                            modifier = Modifier.testTag("core_preset_${preset.name}")
                        )
                    }
                }
                Text(
                    activePreset.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText
                )
                Text("All Workspace Roles (${PosRole.entries.size} Granular)", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PosRole.entries.filterNot { it == PosRole.PLATFORM_SUPER_ADMIN || it == PosRole.ORGANIZATION_OWNER }.forEach { r ->
                        FilterChip(
                            selected = role == r,
                            enabled = !isEditingOwner || r == PosRole.BUSINESS_OWNER,
                            onClick = {
                                role = r
                                selectedPerms = RolePermissionMatrix.defaultPermissionsFor(r).map { it.name }.toSet()
                            },
                            label = { Text(r.label) },
                            modifier = Modifier.testTag("all_role_chip_${r.name}")
                        )
                    }
                }
                if (branches.isNotEmpty()) {
                    Text("Assigned Branch", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = branchId.isBlank(),
                            onClick = { branchId = "" },
                            label = { Text("All Branches") }
                        )
                        branches.forEach { br ->
                            FilterChip(
                                selected = branchId == br.id,
                                onClick = { branchId = br.id },
                                label = { Text(br.name) }
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Account Active")
                        if (isEditingOwner) {
                            Text("Owner cannot be deactivated", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Switch(checked = isActive, enabled = !isEditingOwner, onCheckedChange = { isActive = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Granular Permissions (${selectedPerms.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = {
                        selectedPerms = RolePermissionMatrix.defaultPermissionsFor(role).map { it.name }.toSet()
                    }) {
                        Text("Reset defaults")
                    }
                }
                PosPermission.entries.filter { it != PosPermission.SMS_MANAGE_RESELLER }.forEach { perm ->
                    val checked = selectedPerms.contains(perm.name)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = checked,
                            enabled = !isEditingOwner,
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
            Button(
                enabled = uid.isNotBlank() && name.isNotBlank(),
                onClick = {
                    onSave(uid.trim(), name.trim(), email.trim(), role, branchId, selectedPerms.toList(), isActive)
                },
                modifier = Modifier.testTag("save_staff_role_button")
            ) { Text("Save Role") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaxRateEditorDialog(
    existing: TaxRate?,
    onDismiss: () -> Unit,
    onSave: (TaxRate) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var ratePctText by remember(existing?.id) {
        mutableStateOf(if (existing != null) (existing.rateBps / 100.0).toString() else "18.0")
    }
    var taxType by remember(existing?.id) { mutableStateOf(existing?.taxType ?: "PERCENTAGE") }
    var isDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
    var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
    val parsedBps = remember(ratePctText) {
        val v = ratePctText.toDoubleOrNull()
        if (v == null || v < 0.0 || v > 50.0) null else (v * 100.0).toLong()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Tax Rate" else "Edit Tax Rate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Tax Name (e.g. VAT 18%, Zero-Rated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tax_rate_name_input")
                )
                OutlinedTextField(
                    value = ratePctText,
                    onValueChange = { ratePctText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Rate % (0 - 50)") },
                    isError = parsedBps == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tax_rate_pct_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("PERCENTAGE", "FIXED").forEach { mode ->
                        FilterChip(
                            selected = taxType == mode,
                            onClick = { taxType = mode },
                            label = { Text(mode) }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Set as default tax rate", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && parsedBps != null,
                onClick = {
                    val base = existing ?: TaxRate()
                    onSave(
                        base.copy(
                            name = name.trim(),
                            rateBps = parsedBps ?: 0L,
                            taxType = taxType,
                            isDefault = isDefault,
                            isActive = isActive
                        )
                    )
                },
                modifier = Modifier.testTag("save_tax_rate_button")
            ) { Text("Save Tax Rate") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
internal fun TaxGroupEditorDialog(
    existing: TaxGroup?,
    availableRates: List<TaxRate>,
    onDismiss: () -> Unit,
    onSave: (TaxGroup) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.name ?: "") }
    var selectedRateIds by remember(existing?.id) {
        mutableStateOf(existing?.componentRateIds?.toSet() ?: emptySet())
    }
    var isDefault by remember(existing?.id) { mutableStateOf(existing?.isDefault ?: false) }
    var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }
    val combinedBps = remember(selectedRateIds, availableRates) {
        availableRates.filter { it.id in selectedRateIds }.sumOf { it.rateBps }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Tax Group" else "Edit Tax Group") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group Name (e.g. VAT + Tourism Levy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("tax_group_name_input")
                )
                Text(
                    "Combined Rate: ${"%.2f".format(combinedBps / 100.0)}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                if (availableRates.isEmpty()) {
                    Text(
                        "Create individual Tax Rates first before combining them into a group.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    availableRates.forEach { rate ->
                        val checked = rate.id in selectedRateIds
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                selectedRateIds = if (checked) selectedRateIds - rate.id else selectedRateIds + rate.id
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    selectedRateIds = if (c) selectedRateIds + rate.id else selectedRateIds - rate.id
                                }
                            )
                            Text("${rate.name} (${"%.2f".format(rate.rateBps / 100.0)}%)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Set as default group", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Active", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selectedRateIds.isNotEmpty(),
                onClick = {
                    val base = existing ?: TaxGroup()
                    onSave(
                        base.copy(
                            name = name.trim(),
                            componentRateIds = selectedRateIds.toList(),
                            combinedRateBps = combinedBps,
                            isDefault = isDefault,
                            isActive = isActive
                        )
                    )
                },
                modifier = Modifier.testTag("save_tax_group_button")
            ) { Text("Save Tax Group") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

internal data class BusinessLocationDetails(
    val address: String,
    val country: String
)

@SuppressLint("MissingPermission")
internal fun requestCurrentBusinessLocation(
    context: Context,
    onResult: (Location?) -> Unit
) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (manager == null) {
        onResult(null)
        return
    }

    val hasFineLocation = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val providers = (if (hasFineLocation) {
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
    } else {
        listOf(LocationManager.NETWORK_PROVIDER)
    }).filter { provider ->
        runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
    }
    if (providers.isEmpty()) {
        onResult(null)
        return
    }

    val now = System.currentTimeMillis()
    val recentLastKnownLocation = providers
        .mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
        .filter { location -> now - location.time in 0L..120_000L }
        .maxByOrNull { it.time }
    if (recentLastKnownLocation != null) {
        onResult(recentLastKnownLocation)
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val handler = Handler(Looper.getMainLooper())
        var completed = false
        var remainingProviders = providers.size
        lateinit var timeout: Runnable
        fun complete(location: Location?) {
            if (completed) return
            completed = true
            handler.removeCallbacks(timeout)
            onResult(location)
        }
        timeout = Runnable { complete(null) }
        handler.postDelayed(timeout, 25_000L)
        providers.forEach { provider ->
            runCatching {
                manager.getCurrentLocation(provider, null, context.mainExecutor) { location ->
                    if (location != null) {
                        complete(location)
                    } else {
                        remainingProviders -= 1
                        if (remainingProviders == 0) complete(null)
                    }
                }
            }.onFailure {
                remainingProviders -= 1
                if (remainingProviders == 0) complete(null)
            }
        }
        return
    }

    val handler = Handler(Looper.getMainLooper())
    var completed = false
    lateinit var listener: LocationListener
    lateinit var timeout: Runnable
    fun complete(location: Location?) {
        if (completed) return
        completed = true
        handler.removeCallbacks(timeout)
        runCatching { manager.removeUpdates(listener) }
        onResult(location)
    }
    listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = complete(location)
    }
    timeout = Runnable { complete(null) }
    handler.postDelayed(timeout, 25_000L)
    var remainingProviders = providers.size
    providers.forEach { provider ->
        runCatching {
            manager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
        }.onFailure {
            remainingProviders -= 1
            if (remainingProviders == 0) complete(null)
        }
    }
}

@Suppress("DEPRECATION")
internal fun resolveBusinessLocation(context: Context, location: Location): BusinessLocationDetails {
    val place = if (Geocoder.isPresent()) {
        runCatching {
            Geocoder(context, Locale.getDefault())
                .getFromLocation(location.latitude, location.longitude, 1)
                ?.firstOrNull()
        }.getOrNull()
    } else {
        null
    }
    val address = listOfNotNull(
        place?.subLocality,
        place?.locality,
        place?.subAdminArea,
        place?.adminArea,
        place?.countryName
    ).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3).joinToString(", ")
    val coordinateFallback = String.format(Locale.US, "%.5f, %.5f", location.latitude, location.longitude)
    return BusinessLocationDetails(
        address = address.ifBlank { coordinateFallback },
        country = place?.countryName.orEmpty()
    )
}

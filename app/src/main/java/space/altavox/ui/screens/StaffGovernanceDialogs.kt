package space.altavox.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.altavox.domain.model.Branch
import space.altavox.domain.model.CoreRolePreset
import space.altavox.domain.model.CustomRoleTemplate
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.PosRole
import space.altavox.domain.model.RegisteredDevice
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.ui.components.PosStatusBadge
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StaffInviteDialog(
    branches: List<Branch>,
    roleTemplates: List<CustomRoleTemplate>,
    isOwner: Boolean,
    language: String,
    onDismiss: () -> Unit,
    onSendInvite: (email: String, name: String, role: PosRole, branchId: String, permissions: List<String>) -> Unit
) {
    val posColors = LocalPosColors.current
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(PosRole.CASHIER) }
    var branchId by remember { mutableStateOf(branches.firstOrNull()?.id.orEmpty()) }
    var selectedPerms by remember {
        mutableStateOf(RolePermissionMatrix.defaultPermissionsFor(PosRole.CASHIER).map { it.name }.toSet())
    }
    val assignableRoles = remember(isOwner) {
        PosRole.entries.filter {
            it != PosRole.PLATFORM_SUPER_ADMIN &&
                it != PosRole.ORGANIZATION_OWNER &&
                it != PosRole.BUSINESS_OWNER &&
                (isOwner || it != PosRole.ADMIN)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 620.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.MailOutline, contentDescription = null, tint = posColors.accentBlue)
                    Text(
                        if (language == "sw") "Alika Mfanyakazi kwa Barua Pepe" else "Invite Staff by Email",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(if (language == "sw") "Barua pepe ya Google*" else "Google Account Email*") },
                        placeholder = { Text("cashier@company.co.tz") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("invite_email_input")
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (language == "sw") "Jina Kamili" else "Staff Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("invite_name_input")
                    )

                    if (roleTemplates.isNotEmpty()) {
                        Text(
                            if (language == "sw") "Violezo vya Majukumu" else "Custom Role Templates",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            roleTemplates.forEach { tpl ->
                                val parsed = RolePermissionMatrix.resolveRole(tpl.baseRole) ?: PosRole.CASHIER
                                val allowedTpl = isOwner || (
                                    parsed != PosRole.ADMIN &&
                                        PosPermission.MANAGE_EMPLOYEES.name !in tpl.permissions &&
                                        PosPermission.MANAGE_SETTINGS.name !in tpl.permissions
                                    )
                                FilterChip(
                                    selected = false,
                                    enabled = allowedTpl,
                                    onClick = {
                                        role = parsed
                                        selectedPerms = tpl.permissions.toSet()
                                    },
                                    label = { Text(tpl.name) },
                                    modifier = Modifier.testTag("invite_template_chip_${tpl.id}")
                                )
                            }
                        }
                    }

                    Text(
                        if (language == "sw") "Jukumu la Msingi" else "Role",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        assignableRoles.forEach { r ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    val defaults = RolePermissionMatrix.defaultPermissionsFor(r).map { it.name }.toSet()
                                    selectedPerms = if (isOwner) {
                                        defaults
                                    } else {
                                        defaults - setOf(
                                            PosPermission.MANAGE_EMPLOYEES.name,
                                            PosPermission.MANAGE_SETTINGS.name
                                        )
                                    }
                                },
                                label = { Text(r.label) },
                                modifier = Modifier.testTag("invite_role_chip_${r.name}")
                            )
                        }
                    }

                    if (branches.isNotEmpty()) {
                        Text(
                            if (language == "sw") "Tawi" else "Branch",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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

                    Text(
                        if (language == "sw") "Ruhusa (${selectedPerms.size})" else "Permissions (${selectedPerms.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    PosPermission.entries.forEach { perm ->
                        val restricted = !isOwner && (
                            perm == PosPermission.MANAGE_EMPLOYEES ||
                                perm == PosPermission.MANAGE_SETTINGS
                            )
                        val checked = selectedPerms.contains(perm.name)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = checked,
                                enabled = !restricted,
                                onCheckedChange = { c ->
                                    selectedPerms = if (c) selectedPerms + perm.name else selectedPerms - perm.name
                                }
                            )
                            Text(perm.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(if (language == "sw") "Ghairi" else "Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = email.trim().contains("@") && email.trim().length >= 5,
                        onClick = {
                            onSendInvite(
                                email.trim().lowercase(),
                                name.trim(),
                                role,
                                branchId,
                                selectedPerms.toList()
                            )
                        },
                        modifier = Modifier.testTag("confirm_send_invite_button")
                    ) {
                        Text(if (language == "sw") "Tuma Mwaliko" else "Send Invite")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoleTemplateEditorDialog(
    existing: CustomRoleTemplate?,
    isOwner: Boolean,
    language: String,
    onDismiss: () -> Unit,
    onSave: (templateId: String, name: String, description: String, baseRole: PosRole, permissions: List<String>) -> Unit
) {
    val posColors = LocalPosColors.current
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var baseRole by remember {
        mutableStateOf(
            RolePermissionMatrix.resolveRole(existing?.baseRole)
                ?.takeIf { it != PosRole.BUSINESS_OWNER && it != PosRole.ORGANIZATION_OWNER && it != PosRole.PLATFORM_SUPER_ADMIN }
                ?: PosRole.CASHIER
        )
    }
    var selectedPerms by remember {
        mutableStateOf(
            if (existing != null) existing.permissions.toSet()
            else RolePermissionMatrix.defaultPermissionsFor(baseRole).map { it.name }.toSet()
        )
    }
    val assignableRoles = remember(isOwner) {
        PosRole.entries.filter {
            it != PosRole.PLATFORM_SUPER_ADMIN &&
                it != PosRole.ORGANIZATION_OWNER &&
                it != PosRole.BUSINESS_OWNER &&
                (isOwner || it != PosRole.ADMIN)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = 620.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = posColors.accentBlue)
                    Text(
                        if (existing == null) {
                            if (language == "sw") "Unda Kiolezo cha Jukumu" else "New Custom Role Template"
                        } else {
                            if (language == "sw") "Hariri Kiolezo cha Jukumu" else "Edit Role Template"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(if (language == "sw") "Jina la Kiolezo*" else "Template Name*") },
                        placeholder = { Text("Senior Cashier / Shift Lead") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("role_template_name_input")
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(if (language == "sw") "Maelezo" else "Description") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("role_template_desc_input")
                    )
                    Text("Base Role", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        assignableRoles.forEach { r ->
                            FilterChip(
                                selected = baseRole == r,
                                onClick = {
                                    baseRole = r
                                    val defaults = RolePermissionMatrix.defaultPermissionsFor(r).map { it.name }.toSet()
                                    selectedPerms = if (isOwner) defaults else defaults - setOf(
                                        PosPermission.MANAGE_EMPLOYEES.name,
                                        PosPermission.MANAGE_SETTINGS.name
                                    )
                                },
                                label = { Text(r.label) }
                            )
                        }
                    }
                    Text(
                        "Permissions (${selectedPerms.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    PosPermission.entries.forEach { perm ->
                        val restricted = !isOwner && (
                            perm == PosPermission.MANAGE_EMPLOYEES ||
                                perm == PosPermission.MANAGE_SETTINGS
                            )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = selectedPerms.contains(perm.name),
                                enabled = !restricted,
                                onCheckedChange = { checked ->
                                    selectedPerms = if (checked) selectedPerms + perm.name else selectedPerms - perm.name
                                }
                            )
                            Text(perm.label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(if (language == "sw") "Ghairi" else "Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = name.trim().length >= 2,
                        onClick = {
                            onSave(
                                existing?.id.orEmpty(),
                                name.trim(),
                                description.trim(),
                                baseRole,
                                selectedPerms.toList()
                            )
                        },
                        modifier = Modifier.testTag("save_role_template_button")
                    ) {
                        Text(if (language == "sw") "Hifadhi Kiolezo" else "Save Template")
                    }
                }
            }
        }
    }
}

@Composable
fun RegisteredDevicesCard(
    devices: List<RegisteredDevice>,
    currentDeviceSessionId: String,
    canManageDevices: Boolean,
    language: String,
    onRevokeDevice: (deviceId: String, reason: String) -> Unit,
    onRestoreDevice: (deviceId: String) -> Unit
) {
    val posColors = LocalPosColors.current
    var revokingTarget by remember { mutableStateOf<RegisteredDevice?>(null) }
    var revokeReason by remember { mutableStateOf("") }
    val timeFormatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, posColors.border),
        modifier = Modifier.fillMaxWidth().testTag("registered_devices_card")
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Devices, contentDescription = null, tint = posColors.accentBlue)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (language == "sw") "Vifaa Vilivyosajiliwa (${devices.size})" else "Registered Workspace Devices (${devices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (language == "sw") "Simamia na sitisha vifaa vya mauzo kwa wakati halisi" else "Live terminal registry with instant session revocation",
                        style = MaterialTheme.typography.labelSmall,
                        color = posColors.mutedText
                    )
                }
            }
            if (devices.isEmpty()) {
                Text(
                    if (language == "sw") "Hakuna kifaa kilichosajiliwa bado." else "No terminals synced yet. Active sessions register automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
            } else {
                devices.forEachIndexed { idx, dev ->
                    if (idx > 0) HorizontalDivider(color = posColors.border.copy(alpha = 0.6f))
                    val isThisDevice = dev.deviceId == currentDeviceSessionId
                    val lastSeenText = if (dev.lastActiveEpochMs > 0L) {
                        timeFormatter.format(Date(dev.lastActiveEpochMs))
                    } else "Recent"
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    dev.deviceName.ifBlank { dev.deviceId },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (isThisDevice) {
                                    PosStatusBadge(
                                        label = "THIS DEVICE",
                                        foreground = posColors.accentBlue,
                                        container = posColors.accentBlueContainer
                                    )
                                }
                                PosStatusBadge(
                                    label = if (dev.isRevoked) "REVOKED" else "ACTIVE",
                                    foreground = if (dev.isRevoked) posColors.danger else posColors.success,
                                    container = if (dev.isRevoked) posColors.dangerContainer else posColors.successContainer
                                )
                            }
                            Text(
                                "${dev.userName.ifBlank { dev.userId.take(10) }} • ${dev.osVersion.ifBlank { "Android" }} • $lastSeenText",
                                style = MaterialTheme.typography.labelSmall,
                                color = posColors.mutedText
                            )
                            Text(
                                dev.deviceId,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = posColors.mutedText
                            )
                            if (dev.isRevoked && dev.revokedReason.isNotBlank()) {
                                Text(
                                    "Reason: ${dev.revokedReason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.danger
                                )
                            }
                        }
                        if (canManageDevices) {
                            if (dev.isRevoked) {
                                OutlinedButton(
                                    onClick = { onRestoreDevice(dev.deviceId) },
                                    modifier = Modifier.testTag("restore_device_${dev.deviceId}")
                                ) {
                                    Text(if (language == "sw") "Rejesha" else "Restore")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        revokingTarget = dev
                                        revokeReason = ""
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = posColors.danger),
                                    modifier = Modifier.testTag("revoke_device_${dev.deviceId}")
                                ) {
                                    Text(if (language == "sw") "Sitisha" else "Revoke")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    revokingTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { revokingTarget = null },
            title = { Text(if (language == "sw") "Sitisha Kifaa?" else "Revoke Terminal Access?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Revoke ${target.deviceName} (${target.deviceId})? This terminal will immediately lose workspace access until restored.")
                    OutlinedTextField(
                        value = revokeReason,
                        onValueChange = { revokeReason = it },
                        label = { Text("Reason (optional)") },
                        placeholder = { Text("Lost device, shift ended, suspicious session") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("revoke_device_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRevokeDevice(target.deviceId, revokeReason.trim())
                        revokingTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_revoke_device_button")
                ) {
                    Text(if (language == "sw") "Sitisha" else "Revoke")
                }
            },
            dismissButton = {
                TextButton(onClick = { revokingTarget = null }) {
                    Text(if (language == "sw") "Ghairi" else "Cancel")
                }
            }
        )
    }
}

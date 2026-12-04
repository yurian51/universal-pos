package space.altavox.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.data.backup.BackupEntityModule
import space.altavox.data.backup.WorkspaceBackupPreview
import space.altavox.ui.theme.LocalPosColors
import java.text.DateFormat
import java.util.Date

@Composable
fun SelectiveBackupExportDialog(
    isSwahili: Boolean,
    productCount: Int,
    customerCount: Int,
    supplierCount: Int,
    expenseCount: Int,
    bankCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (Set<BackupEntityModule>) -> Unit
) {
    val selected = remember {
        mutableStateMapOf<BackupEntityModule, Boolean>().apply {
            BackupEntityModule.entries.forEach { put(it, true) }
        }
    }
    val activeModules = BackupEntityModule.entries.filter { selected[it] == true }.toSet()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isSwahili) "Hifadhi Chaguo za Biashara (JSON)" else "Selective Entity Backup Export")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    if (isSwahili) {
                        "Chagua moduli za kujumuisha kwenye faili ya JSON yenye uhakiki wa SHA-256."
                    } else {
                        "Choose which business modules to include in the checksum-verified workspace snapshot."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                BackupEntityModule.entries.forEach { mod ->
                    val countLabel = when (mod) {
                        BackupEntityModule.PRODUCTS -> "$productCount"
                        BackupEntityModule.CUSTOMERS -> "$customerCount"
                        BackupEntityModule.SUPPLIERS -> "$supplierCount"
                        BackupEntityModule.EXPENSES -> "$expenseCount"
                        BackupEntityModule.BANK_ACCOUNTS -> "$bankCount"
                        BackupEntityModule.SETTINGS -> "1"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Checkbox(
                                checked = selected[mod] == true,
                                onCheckedChange = { selected[mod] = it },
                                modifier = Modifier.testTag("export_module_checkbox_${mod.key}")
                            )
                            Text(
                                text = if (isSwahili) mod.labelSw else mod.labelEn,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            text = countLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = activeModules.isNotEmpty(),
                onClick = { onConfirm(activeModules) },
                modifier = Modifier.testTag("confirm_selective_export_button")
            ) {
                Text(if (isSwahili) "Hamisha (${activeModules.size})" else "Export (${activeModules.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isSwahili) "Ghairi" else "Cancel")
            }
        }
    )
}

@Composable
fun WorkspaceRestoreDiffDialog(
    preview: WorkspaceBackupPreview,
    currentBusinessId: String,
    isSwahili: Boolean,
    onDismiss: () -> Unit,
    onConfirmRestore: (Set<BackupEntityModule>) -> Unit
) {
    val posColors = LocalPosColors.current
    val selected = remember(preview.sha256Checksum) {
        mutableStateMapOf<BackupEntityModule, Boolean>().apply {
            preview.availableModules.forEach { put(it, true) }
        }
    }
    val chosenModules = preview.availableModules.filter { selected[it] == true }.toSet()
    val businessMismatch = preview.businessId.isNotBlank() &&
        currentBusinessId.isNotBlank() &&
        preview.businessId != currentBusinessId
    val formattedDate = remember(preview.exportedAtEpochMs) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(preview.exportedAtEpochMs))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isSwahili) "Hakiki Tofauti Kabla ya Kurejesha" else "Restore Diff Preview")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (preview.checksumVerified) posColors.successContainer else posColors.warningContainer,
                    modifier = Modifier.fillMaxWidth().testTag("restore_checksum_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (preview.checksumVerified) Icons.Filled.VerifiedUser else Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = if (preview.checksumVerified) posColors.success else posColors.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (preview.checksumVerified) "SHA-256 Checksum Verified (v${preview.schemaVersion})"
                                else "Legacy v1 Snapshot (No SHA-256 Checksum)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${preview.businessName.ifBlank { "Workspace" }} • $formattedDate",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                if (businessMismatch) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().testTag("restore_business_mismatch_warning")
                    ) {
                        Text(
                            text = if (isSwahili) {
                                "Tahadhari: Nakala hii ilitoka biashara tofauti (${preview.businessName}). Rekodi zitaingizwa kwenye biashara yako ya sasa."
                            } else {
                                "Warning: Backup originated from '${preview.businessName}' (${preview.businessId}). Selected records will be re-scoped into your current workspace."
                            },
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                HorizontalDivider()
                Text(
                    if (isSwahili) "Chagua moduli za kurejesha:" else "Select modules to restore:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )

                preview.availableModules.forEach { mod ->
                    val diffText = when (mod) {
                        BackupEntityModule.PRODUCTS -> "+${preview.productsNew} new, ~${preview.productsUpdated} update"
                        BackupEntityModule.CUSTOMERS -> "+${preview.customersNew} new, ~${preview.customersUpdated} update"
                        BackupEntityModule.SUPPLIERS -> "+${preview.suppliersNew} new, ~${preview.suppliersUpdated} update"
                        BackupEntityModule.EXPENSES -> "+${preview.expensesNew} new, ~${preview.expensesUpdated} update"
                        BackupEntityModule.BANK_ACCOUNTS -> "+${preview.banksNew} new, ~${preview.banksUpdated} update"
                        BackupEntityModule.SETTINGS -> if (preview.hasSettingsPatch) "Apply tax & receipt policy" else "No changes"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Checkbox(
                                checked = selected[mod] == true,
                                onCheckedChange = { selected[mod] = it },
                                modifier = Modifier.testTag("restore_module_checkbox_${mod.key}")
                            )
                            Column {
                                Text(
                                    text = if (isSwahili) mod.labelSw else mod.labelEn,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = diffText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.accentBlue
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = chosenModules.isNotEmpty(),
                onClick = { onConfirmRestore(chosenModules) },
                modifier = Modifier.testTag("confirm_selective_restore_button")
            ) {
                Text(if (isSwahili) "Rejesha (${chosenModules.size})" else "Apply Restore (${chosenModules.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isSwahili) "Ghairi" else "Cancel")
            }
        }
    )
}

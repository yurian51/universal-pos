package space.altavox.ui.screens.actions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import space.altavox.data.local.CustomActionDefinitionEntity
import space.altavox.domain.actions.ActionRecordType
import space.altavox.domain.actions.SafeCustomOperation
import space.altavox.domain.model.PosPermission
import space.altavox.ui.theme.LocalPosColors

@Composable
fun CustomActionBuilderDialog(
    isSw: Boolean,
    defaultRecordType: ActionRecordType,
    existingActions: List<CustomActionDefinitionEntity>,
    onCreateAction: (
        entityType: String,
        labelEn: String,
        labelSw: String,
        operation: SafeCustomOperation,
        permission: PosPermission,
        requiresReason: Boolean,
        noteTemplate: String
    ) -> Unit,
    onToggleEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeleteAction: (id: String) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    var labelEn by remember { mutableStateOf("") }
    var labelSw by remember { mutableStateOf("") }
    var selectedScope by remember { mutableStateOf(defaultRecordType.name) }
    var selectedOp by remember { mutableStateOf(SafeCustomOperation.ADD_INTERNAL_NOTE) }
    var requiresReason by remember { mutableStateOf(false) }
    var noteTemplate by remember { mutableStateOf("") }

    val validLabel = labelEn.trim().length in 2..48

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (isSw) "Kitengeneza Vitendo Maalum" else "Custom Action Builder",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                Text(
                    if (isSw) {
                        "Unda vitendo salama bila kubadilisha msimbo wa app."
                    } else {
                        "Compose reusable actions from predefined safe operations — no arbitrary code."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = posColors.mutedText
                )
                OutlinedTextField(
                    value = labelEn,
                    onValueChange = { labelEn = it.take(48) },
                    label = { Text(if (isSw) "Jina la Kitendo (EN)" else "Action Label (EN)") },
                    singleLine = true,
                    isError = labelEn.isNotEmpty() && !validLabel,
                    modifier = Modifier.fillMaxWidth().testTag("action_builder_label_en")
                )
                OutlinedTextField(
                    value = labelSw,
                    onValueChange = { labelSw = it.take(48) },
                    label = { Text(if (isSw) "Jina la Kitendo (SW)" else "Action Label (SW, optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("action_builder_label_sw")
                )
                Text(
                    if (isSw) "Wigo wa Kumbukumbu" else "Applies To",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL" to (if (isSw) "Zote" else "All"), defaultRecordType.name to (if (isSw) defaultRecordType.labelSw else defaultRecordType.labelEn)).forEach { (key, label) ->
                        FilterChip(
                            selected = selectedScope == key,
                            onClick = { selectedScope = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
                Text(
                    if (isSw) "Operesheni Salama" else "Safe Operation",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SafeCustomOperation.entries.forEach { op ->
                        FilterChip(
                            selected = selectedOp == op,
                            onClick = { selectedOp = op },
                            label = { Text(if (isSw) op.labelSw else op.labelEn, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("action_builder_op_${op.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = selectedOp.descriptionEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.accentBlue
                )
                if (selectedOp == SafeCustomOperation.ADD_INTERNAL_NOTE || selectedOp == SafeCustomOperation.FLAG_FOR_REVIEW) {
                    OutlinedTextField(
                        value = noteTemplate,
                        onValueChange = { noteTemplate = it.take(240) },
                        label = { Text(if (isSw) "Kiolezo cha maelezo" else "Default note template") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("action_builder_note_template")
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Checkbox(
                        checked = requiresReason,
                        onCheckedChange = { requiresReason = it },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                    Text(
                        if (isSw) "Lazimisha sababu kabla ya kutekeleza" else "Require reason before executing",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (existingActions.isNotEmpty()) {
                    HorizontalDivider(color = posColors.border)
                    Text(
                        if (isSw) "Vitendo Vilivyopo (${existingActions.size})" else "Saved Custom Actions (${existingActions.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    existingActions.forEach { def ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isSw) def.labelSw.ifBlank { def.labelEn } else def.labelEn,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${def.entityType} • ${def.operationType.replace('_', ' ')}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText
                                    )
                                }
                                Switch(
                                    checked = def.enabled,
                                    onCheckedChange = { onToggleEnabled(def.id, it) }
                                )
                                IconButton(
                                    onClick = { onDeleteAction(def.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = if (isSw) "Futa kitendo" else "Delete custom action",
                                        tint = posColors.danger
                                    )
                                }
                            }
                        }
                    }
                }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Text(if (isSw) "Funga" else "Close")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        enabled = validLabel,
                        onClick = {
                            onCreateAction(
                                selectedScope,
                                labelEn.trim(),
                                labelSw.trim().ifBlank { labelEn.trim() },
                                selectedOp,
                                selectedOp.defaultPermission,
                                requiresReason,
                                noteTemplate.trim()
                            )
                            labelEn = ""
                            labelSw = ""
                            noteTemplate = ""
                            requiresReason = false
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("action_builder_save_button")
                    ) {
                        Text(if (isSw) "Hifadhi Kitendo" else "Save Action")
                    }
                }
            }
        }
    }
}

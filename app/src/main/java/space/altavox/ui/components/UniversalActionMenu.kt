package space.altavox.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag

data class UniversalActionItem(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val isDestructive: Boolean = false,
    val enabled: Boolean = true,
    val dividerBefore: Boolean = false,
    val confirmTitle: String? = null,
    val confirmMessage: String? = null,
    val onClick: () -> Unit
)

/**
 * Reusable enterprise three-dot contextual action menu enforcing:
 * - Minimum 48.dp touch target via Material 3 IconButton
 * - Optional confirmation dialog for destructive or sensitive actions
 * - Automated filtering of invisible/unauthorized actions (caller supplies authorized list)
 */
@Composable
fun UniversalActionMenu(
    actions: List<UniversalActionItem>,
    contentDescription: String = "More actions",
    testTag: String = "universal_action_menu",
    isSwahili: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (actions.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    var pendingConfirm by remember { mutableStateOf<UniversalActionItem?>(null) }

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            actions.forEach { action ->
                if (action.dividerBefore) {
                    HorizontalDivider()
                }
                val itemColor = when {
                    !action.enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    action.isDestructive -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
                DropdownMenuItem(
                    text = { Text(action.label, color = itemColor) },
                    leadingIcon = action.icon?.let { iconVec ->
                        {
                            Icon(
                                imageVector = iconVec,
                                contentDescription = null,
                                tint = itemColor
                            )
                        }
                    },
                    enabled = action.enabled,
                    onClick = {
                        expanded = false
                        if (action.confirmTitle != null && action.confirmMessage != null) {
                            pendingConfirm = action
                        } else {
                            action.onClick()
                        }
                    },
                    modifier = Modifier.testTag("${testTag}_${action.id}")
                )
            }
        }
    }

    pendingConfirm?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingConfirm = null },
            title = { Text(action.confirmTitle ?: action.label) },
            text = { Text(action.confirmMessage.orEmpty()) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingConfirm = null
                        action.onClick()
                    },
                    modifier = Modifier.testTag("${testTag}_confirm_${action.id}")
                ) {
                    Text(
                        text = if (isSwahili) "Thibitisha" else "Confirm",
                        color = if (action.isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirm = null }) {
                    Text(if (isSwahili) "Ghairi" else "Cancel")
                }
            }
        )
    }
}

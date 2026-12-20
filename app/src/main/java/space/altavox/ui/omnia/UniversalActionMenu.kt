package space.altavox.ui.omnia

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import space.altavox.domain.omnia.OmniaActionDefinition
import space.altavox.domain.omnia.OmniaActionIcon
import space.altavox.domain.omnia.OmniaRecordAnnotation
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.ui.theme.LocalPosColors

/**
 * Scaffold-scoped controller allowing any record card to trigger the Omnia Action Engine
 * without threading callback props through intermediate screens.
 */
interface OmniaActionController {
    val isBulkMode: Boolean
    val selectedRecords: List<OmniaRecordRef>
    fun openMenu(record: OmniaRecordRef, localHandlers: Map<String, () -> Unit> = emptyMap())
    fun openInspector(record: OmniaRecordRef, initialTab: Int = 0)
    fun toggleBulkSelect(record: OmniaRecordRef)
    fun isSelected(record: OmniaRecordRef): Boolean
    fun clearBulkSelection()
    fun previewBulkAction(action: OmniaActionDefinition)
    fun annotationFor(record: OmniaRecordRef): OmniaRecordAnnotation?
}

val LocalOmniaActionController = compositionLocalOf<OmniaActionController?> { null }

/**
 * Standardized 48dp three-dot trigger for opening the Omnia contextual menu on any record.
 */
@Composable
fun UniversalActionMenuButton(
    record: OmniaRecordRef,
    modifier: Modifier = Modifier,
    localHandlers: Map<String, () -> Unit> = emptyMap(),
    contentDescription: String = "More actions",
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    testTagOverride: String? = null
) {
    val controller = LocalOmniaActionController.current ?: return
    val posColors = LocalPosColors.current
    val annotation = controller.annotationFor(record)
    val badgeColor = when {
        annotation?.isLocked == true -> posColors.warning
        annotation?.isFlagged == true -> posColors.danger
        annotation?.isPinned == true -> MaterialTheme.colorScheme.primary
        else -> null
    }
    IconButton(
        onClick = { controller.openMenu(record, localHandlers) },
        modifier = modifier.testTag(testTagOverride ?: "omnia_menu_${record.entityType.name.lowercase()}_${record.entityId}")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = contentDescription,
                tint = tint
            )
            if (badgeColor != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                )
            }
        }
    }
}

/**
 * Attaches long-press contextual menu support (with haptic feedback) while preserving normal tap.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.omniaContextMenu(
    record: OmniaRecordRef,
    localHandlers: Map<String, () -> Unit> = emptyMap(),
    onClick: () -> Unit = {}
): Modifier = composed {
    val controller = LocalOmniaActionController.current
    val haptic = LocalHapticFeedback.current
    if (controller == null) {
        this
    } else {
        combinedClickable(
            onClick = {
                if (controller.isBulkMode) {
                    controller.toggleBulkSelect(record)
                } else {
                    onClick()
                }
            },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                controller.openMenu(record, localHandlers)
            }
        )
    }
}

/**
 * Sticky bottom toolbar shown whenever one or more records are selected for bulk operations.
 */
@Composable
fun OmniaBulkActionToolbar(
    selectedCount: Int,
    actions: List<OmniaActionDefinition>,
    isSwahili: Boolean,
    onActionClick: (OmniaActionDefinition) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("omnia_bulk_toolbar"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isSwahili) "$selectedCount zimechaguliwa" else "$selectedCount selected",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.inverseOnSurface
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions.take(6).forEach { def ->
                    AssistChip(
                        onClick = { onActionClick(def) },
                        label = { Text(def.label(isSwahili), maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = def.icon.toImageVector(),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("omnia_bulk_action_${def.actionId}")
                    )
                }
            }
            Spacer(Modifier.width(2.dp))
            IconButton(
                onClick = onClear,
                modifier = Modifier.testTag("omnia_bulk_clear")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = if (isSwahili) "Futa uteuzi" else "Clear selection",
                    tint = MaterialTheme.colorScheme.inverseOnSurface
                )
            }
        }
    }
}

fun OmniaActionIcon.toImageVector(): ImageVector = when (this) {
    OmniaActionIcon.VISIBILITY -> Icons.Filled.Visibility
    OmniaActionIcon.HISTORY -> Icons.Filled.History
    OmniaActionIcon.EDIT -> Icons.Filled.Edit
    OmniaActionIcon.TUNE -> Icons.Filled.Tune
    OmniaActionIcon.CONTENT_COPY -> Icons.Filled.ContentCopy
    OmniaActionIcon.ADD_SHOPPING_CART -> Icons.Filled.AddShoppingCart
    OmniaActionIcon.INVENTORY -> Icons.Filled.Inventory2
    OmniaActionIcon.SWAP_HORIZ -> Icons.Filled.SwapHoriz
    OmniaActionIcon.ARCHIVE -> Icons.Filled.Archive
    OmniaActionIcon.RESTORE -> Icons.Filled.Restore
    OmniaActionIcon.DELETE -> Icons.Filled.Delete
    OmniaActionIcon.RECEIPT -> Icons.Filled.Receipt
    OmniaActionIcon.SHARE -> Icons.Filled.Share
    OmniaActionIcon.PRINT -> Icons.Filled.Print
    OmniaActionIcon.PAYMENTS -> Icons.Filled.Payments
    OmniaActionIcon.UNDO -> Icons.AutoMirrored.Filled.Undo
    OmniaActionIcon.BLOCK -> Icons.Filled.Block
    OmniaActionIcon.SYNC -> Icons.Filled.Sync
    OmniaActionIcon.CALL -> Icons.Filled.Call
    OmniaActionIcon.CHAT -> Icons.Filled.Chat
    OmniaActionIcon.NOTIFICATIONS -> Icons.Filled.Notifications
    OmniaActionIcon.CHECK_CIRCLE -> Icons.Filled.CheckCircle
    OmniaActionIcon.LOCAL_SHIPPING -> Icons.Filled.LocalShipping
    OmniaActionIcon.CANCEL -> Icons.Filled.Cancel
    OmniaActionIcon.DESCRIPTION -> Icons.Filled.Description
    OmniaActionIcon.TABLE_CHART -> Icons.Filled.TableChart
    OmniaActionIcon.CODE -> Icons.Filled.Code
    OmniaActionIcon.QR_CODE -> Icons.Filled.QrCode2
    OmniaActionIcon.PUSH_PIN -> Icons.Filled.PushPin
    OmniaActionIcon.STAR -> Icons.Filled.Star
    OmniaActionIcon.FLAG -> Icons.Filled.Flag
    OmniaActionIcon.LOCK -> Icons.Filled.Lock
    OmniaActionIcon.LOCK_OPEN -> Icons.Filled.LockOpen
    OmniaActionIcon.NOTE_ADD -> Icons.Filled.NoteAdd
    OmniaActionIcon.LABEL -> Icons.Filled.Label
    OmniaActionIcon.COPY_ALL -> Icons.Filled.CopyAll
    OmniaActionIcon.BACKUP -> Icons.Filled.Backup
    OmniaActionIcon.PERSON_OFF -> Icons.Filled.PersonOff
    OmniaActionIcon.PERSON -> Icons.Filled.Person
    OmniaActionIcon.DASHBOARD -> Icons.Filled.Dashboard
    OmniaActionIcon.SECURITY -> Icons.Filled.Security
    OmniaActionIcon.STOREFRONT -> Icons.Filled.Storefront
    OmniaActionIcon.CLOUD_SYNC -> Icons.Filled.CloudSync
    OmniaActionIcon.ACCOUNT_BALANCE -> Icons.Filled.AccountBalance
}

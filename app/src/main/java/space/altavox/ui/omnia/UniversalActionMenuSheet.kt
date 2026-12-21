package space.altavox.ui.omnia

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.domain.omnia.OmniaActionCategory
import space.altavox.domain.omnia.OmniaRecordAnnotation
import space.altavox.domain.omnia.OmniaRecordRef
import space.altavox.domain.omnia.OmniaRecommendation
import space.altavox.domain.omnia.OmniaResolvedAction
import space.altavox.ui.theme.LocalPosColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalActionMenuSheet(
    record: OmniaRecordRef,
    annotation: OmniaRecordAnnotation?,
    resolvedActions: List<OmniaResolvedAction>,
    recommendations: List<OmniaRecommendation>,
    recentActionIds: List<String>,
    isSwahili: Boolean,
    isBulkSelected: Boolean,
    onToggleBulkSelect: () -> Unit,
    onSelectAction: (OmniaResolvedAction) -> Unit,
    onDismiss: () -> Unit
) {
    val posColors = LocalPosColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember(record.compositeKey) { mutableStateOf("") }
    val needle = query.trim().lowercase()

    val filtered = remember(resolvedActions, needle) {
        if (needle.isEmpty()) resolvedActions
        else resolvedActions.filter { ra ->
            val d = ra.definition
            d.labelEn.lowercase().contains(needle) ||
                d.labelSw.lowercase().contains(needle) ||
                d.descriptionEn.lowercase().contains(needle) ||
                d.category.labelEn.lowercase().contains(needle) ||
                d.keywords.any { it.lowercase().contains(needle) }
        }
    }

    val grouped: List<Pair<OmniaActionCategory, List<OmniaResolvedAction>>> = remember(filtered, recentActionIds) {
        val recentRank = recentActionIds.withIndex().associate { it.value to it.index }
        filtered
            .groupBy { it.definition.category }
            .entries
            .sortedBy { it.key.sortOrder }
            .map { (cat, list) ->
                cat to list.sortedWith(
                    compareByDescending<OmniaResolvedAction> { it.enabled }
                        .thenByDescending { it.isRecommended }
                        .thenBy { recentRank[it.definition.actionId] ?: Int.MAX_VALUE }
                        .thenBy { it.definition.label(isSwahili).lowercase() }
                )
            }
    }

    val recResolved = remember(recommendations, resolvedActions) {
        val byId = resolvedActions.associateBy { it.definition.actionId }
        recommendations.mapNotNull { rec ->
            val resolved = byId[rec.actionId]
            if (resolved != null && resolved.enabled) rec to resolved else null
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("omnia_action_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = record.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            record.entityType.label(isSwahili),
                            record.subtitle.takeIf { it.isNotBlank() }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = posColors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("omnia_sheet_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = if (isSwahili) "Funga menyu" else "Close menu"
                    )
                }
            }

            // Status / annotation chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (record.status.isNotBlank()) {
                    OmniaMiniTag(record.status.replace('_', ' '))
                }
                if (record.isFinalized) {
                    OmniaMiniTag(if (isSwahili) "Rekodi Rasmi" else "Finalized")
                }
                if (annotation?.isPinned == true) {
                    OmniaMiniTag(if (isSwahili) "Imebandikwa" else "Pinned", icon = Icons.Filled.PushPin)
                }
                if (annotation?.isFavorite == true) {
                    OmniaMiniTag(if (isSwahili) "Pendwa" else "Favorite", icon = Icons.Filled.Star)
                }
                if (annotation?.isLocked == true) {
                    OmniaMiniTag(if (isSwahili) "Imefungwa" else "Locked", icon = Icons.Filled.Lock)
                }
                if (annotation?.isFlagged == true) {
                    OmniaMiniTag(if (isSwahili) "Alama ya Ukaguzi" else "Flagged", icon = Icons.Filled.Flag)
                }
                AssistChip(
                    onClick = {
                        onToggleBulkSelect()
                        onDismiss()
                    },
                    label = {
                        Text(
                            if (isBulkSelected) {
                                if (isSwahili) "Ondoa uteuzi" else "Unselect"
                            } else {
                                if (isSwahili) "Chagua kwa wingi" else "Select"
                            }
                        )
                    },
                    modifier = Modifier.testTag("omnia_toggle_bulk_select")
                )
            }

            // Search input
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(if (isSwahili) "Tafuta hatua..." else "Search actions...")
                },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 8.dp)
                    .testTag("omnia_sheet_search")
            )

            // Recommended next actions strip (deterministic, never auto-executes)
            if (needle.isEmpty() && recResolved.isNotEmpty()) {
                Text(
                    text = if (isSwahili) "INAYOPENDEKEZWA" else "SUGGESTED NEXT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    recResolved.forEach { (rec, resolved) ->
                        Surface(
                            onClick = { onSelectAction(resolved) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier.testTag("omnia_rec_${resolved.definition.actionId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = resolved.definition.icon.toImageVector(),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = resolved.definition.label(isSwahili),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = rec.badge(isSwahili),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Grouped actions list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .testTag("omnia_sheet_list"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                grouped.forEach { (category, actions) ->
                    item(key = "header_${category.name}") {
                        if (category.isDestructiveGroup) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = posColors.border)
                        }
                        Text(
                            text = category.label(isSwahili).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (category.isDestructiveGroup) posColors.danger else posColors.mutedText,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 4.dp)
                        )
                    }
                    items(actions, key = { it.definition.actionId }) { resolved ->
                        OmniaActionRow(
                            resolved = resolved,
                            isSwahili = isSwahili,
                            onClick = { if (resolved.enabled) onSelectAction(resolved) }
                        )
                    }
                }
                if (grouped.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = if (isSwahili) "Hakuna hatua inayolingana." else "No matching actions found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = posColors.mutedText,
                            modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OmniaActionRow(
    resolved: OmniaResolvedAction,
    isSwahili: Boolean,
    onClick: () -> Unit
) {
    val posColors = LocalPosColors.current
    val def = resolved.definition
    val contentTint = when {
        !resolved.enabled -> posColors.mutedText
        def.isDestructive -> posColors.danger
        else -> MaterialTheme.colorScheme.onSurface
    }
    val subtitle = when {
        !resolved.enabled -> resolved.disabledReason
        resolved.requiresApproval -> resolved.approvalReason.ifBlank {
            if (isSwahili) "Inahitaji idhini" else "Requires approval"
        }
        else -> def.description(isSwahili)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = resolved.enabled, onClick = onClick)
            .alpha(if (resolved.enabled) 1f else 0.55f)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag("omnia_action_${def.actionId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = def.icon.toImageVector(),
            contentDescription = null,
            tint = contentTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = def.label(isSwahili),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (resolved.isRecommended) FontWeight.SemiBold else FontWeight.Normal,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!resolved.enabled || resolved.requiresApproval) posColors.warning else posColors.mutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (resolved.requiresApproval && resolved.enabled) {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = if (isSwahili) "Idhini inahitajika" else "Approval required",
                tint = posColors.warning,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun OmniaMiniTag(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

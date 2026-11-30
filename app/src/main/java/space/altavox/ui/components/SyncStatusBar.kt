package space.altavox.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.ui.theme.LocalPosColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SyncStatusKind {
    SYNCED,
    SYNCING,
    OFFLINE,
    PENDING_QUEUE,
    ERROR
}

data class SyncStatusUiModel(
    val kind: SyncStatusKind,
    val title: String,
    val subtitle: String,
    val pendingCount: Int,
    val actionLabel: String
)

fun resolveSyncStatus(
    hasInternet: Boolean,
    isOfflineMode: Boolean,
    isSyncing: Boolean,
    pendingCount: Int,
    syncErrorMessage: String? = null,
    lastSyncEpochMs: Long? = null,
    language: String = "en"
): SyncStatusUiModel {
    val safePending = pendingCount.coerceAtLeast(0)
    val isSw = language == "sw"

    if (isSyncing) {
        return SyncStatusUiModel(
            kind = SyncStatusKind.SYNCING,
            title = if (isSw) "Inasawazisha..." else "Syncing",
            subtitle = if (safePending > 0) {
                if (isSw) "Inatuma miamala $safePending..." else "Uploading $safePending pending item(s)..."
            } else {
                if (isSw) "Inapakia data ya wingu..." else "Updating from cloud..."
            },
            pendingCount = safePending,
            actionLabel = if (isSw) "Foleni" else "Queue"
        )
    }

    if (isOfflineMode || !hasInternet) {
        val title = when {
            isOfflineMode && isSw -> "Hali ya Nje ya Mtandao"
            isOfflineMode -> "Offline Mode"
            isSw -> "Hakuna Intaneti (Nje ya Mtandao)"
            else -> "Offline"
        }
        val subtitle = when {
            safePending > 0 && isSw -> "Miamala $safePending inasubiri kusawazishwa"
            safePending > 0 -> "$safePending queued locally"
            isSw -> "Miamala itahifadhiwa kwenye kifaa"
            else -> "Changes saved locally until online"
        }
        val action = when {
            isOfflineMode && isSw -> "Washa Mtandao"
            isOfflineMode -> "Go Online"
            isSw -> "Foleni"
            else -> "Queue"
        }
        return SyncStatusUiModel(
            kind = SyncStatusKind.OFFLINE,
            title = title,
            subtitle = subtitle,
            pendingCount = safePending,
            actionLabel = action
        )
    }

    if (!syncErrorMessage.isNullOrBlank()) {
        return SyncStatusUiModel(
            kind = SyncStatusKind.ERROR,
            title = if (isSw) "Tatizo la Usawazishaji" else "Sync Issue",
            subtitle = syncErrorMessage.take(72),
            pendingCount = safePending,
            actionLabel = if (isSw) "Jaribu Tena" else "Retry"
        )
    }

    if (safePending > 0) {
        return SyncStatusUiModel(
            kind = SyncStatusKind.PENDING_QUEUE,
            title = if (isSw) "Inasubiri Usawazishaji" else "Sync Needed",
            subtitle = if (isSw) "Miamala $safePending bado haijapakiwa" else "$safePending item(s) waiting to sync",
            pendingCount = safePending,
            actionLabel = if (isSw) "Sawazisha" else "Sync Now"
        )
    }

    val lastTimeStr = lastSyncEpochMs?.let { epoch ->
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epoch))
    }
    return SyncStatusUiModel(
        kind = SyncStatusKind.SYNCED,
        title = if (isSw) "Imesawazishwa" else "Synced",
        subtitle = if (lastTimeStr != null) {
            if (isSw) "Imesasishwa $lastTimeStr" else "Cloud up to date · $lastTimeStr"
        } else {
            if (isSw) "Data zote ziko sawa na wingu" else "Cloud connected · Up to date"
        },
        pendingCount = 0,
        actionLabel = if (isSw) "Hali" else "Details"
    )
}

@Composable
fun SyncStatusBar(
    hasInternet: Boolean,
    isOfflineMode: Boolean,
    isSyncing: Boolean,
    pendingCount: Int,
    syncErrorMessage: String? = null,
    lastSyncEpochMs: Long? = null,
    language: String = "en",
    onBarClick: () -> Unit,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    val status = resolveSyncStatus(
        hasInternet = hasInternet,
        isOfflineMode = isOfflineMode,
        isSyncing = isSyncing,
        pendingCount = pendingCount,
        syncErrorMessage = syncErrorMessage,
        lastSyncEpochMs = lastSyncEpochMs,
        language = language
    )

    val targetBg = when (status.kind) {
        SyncStatusKind.SYNCED -> posColors.successContainer.copy(alpha = 0.52f)
        SyncStatusKind.SYNCING -> posColors.accentBlueContainer.copy(alpha = 0.7f)
        SyncStatusKind.OFFLINE -> posColors.warningContainer.copy(alpha = 0.72f)
        SyncStatusKind.PENDING_QUEUE -> posColors.accentBlueContainer.copy(alpha = 0.65f)
        SyncStatusKind.ERROR -> posColors.dangerContainer.copy(alpha = 0.75f)
    }
    val targetAccent = when (status.kind) {
        SyncStatusKind.SYNCED -> posColors.success
        SyncStatusKind.SYNCING -> posColors.accentBlue
        SyncStatusKind.OFFLINE -> posColors.warning
        SyncStatusKind.PENDING_QUEUE -> posColors.accentBlue
        SyncStatusKind.ERROR -> posColors.danger
    }

    val containerBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = spring(),
        label = "sync_bar_bg"
    )
    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = spring(),
        label = "sync_bar_accent"
    )

    Surface(
        color = containerBg,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sync_status_bar")
    ) {
        androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onBarClick)
                    .padding(start = 14.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status.kind == SyncStatusKind.SYNCING) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                    } else {
                        val icon = when (status.kind) {
                            SyncStatusKind.SYNCED -> Icons.Filled.CloudDone
                            SyncStatusKind.OFFLINE -> Icons.Filled.CloudOff
                            SyncStatusKind.PENDING_QUEUE -> Icons.Filled.CloudUpload
                            SyncStatusKind.ERROR -> Icons.Filled.SyncProblem
                            SyncStatusKind.SYNCING -> Icons.Filled.CloudUpload
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = status.title,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = status.title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                .testTag("sync_status_label")
                        )
                    }

                    Text(
                        text = status.subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (status.pendingCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accentColor
                        ) {
                            Text(
                                text = "${status.pendingCount}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(6.dp))

                TextButton(
                    onClick = onActionClick,
                    enabled = status.kind != SyncStatusKind.SYNCING,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("sync_status_action_button")
                ) {
                    Text(
                        text = status.actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1
                    )
                }
            }
            HorizontalDivider(color = posColors.border.copy(alpha = 0.6f), thickness = 0.5.dp)
        }
    }
}

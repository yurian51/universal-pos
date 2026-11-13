package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.NotificationSeverity
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.screens.CrmSupplyScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PosTerminalScreen
import com.example.ui.screens.ReceiptPreviewDialog
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LocalPosColors

enum class PosNavDestination(val icon: ImageVector) {
    DASHBOARD(Icons.Filled.Dashboard),
    POS(Icons.Filled.PointOfSale),
    INVENTORY(Icons.Filled.Inventory2),
    CRM_SUPPLY(Icons.Filled.Groups),
    FINANCE(Icons.Filled.AccountBalance),
    REPORTS(Icons.Filled.Assessment),
    SETTINGS(Icons.Filled.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosAppScaffold(
    state: PosUiState,
    viewModel: PosViewModel,
    onSignOut: () -> Unit
) {
    var activeDest by remember { mutableStateOf(PosNavDestination.DASHBOARD) }
    var showBranchMenu by remember { mutableStateOf(false) }
    var showSyncQueueDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val posColors = LocalPosColors.current

    if (activeDest != PosNavDestination.DASHBOARD) {
        BackHandler { activeDest = PosNavDestination.DASHBOARD }
    }

    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    fun labelFor(dest: PosNavDestination): String = when (dest) {
        PosNavDestination.DASHBOARD -> state.strings.dashboard
        PosNavDestination.POS -> state.strings.pos
        PosNavDestination.INVENTORY -> state.strings.inventory
        PosNavDestination.CRM_SUPPLY -> state.strings.contacts
        PosNavDestination.FINANCE -> state.strings.finance
        PosNavDestination.REPORTS -> state.strings.reports
        PosNavDestination.SETTINGS -> state.strings.settings
    }

    val pendingSyncCount = state.offlineQueue.count {
        it.syncStatus == "PENDING" || it.syncStatus == "FAILED" || it.syncStatus == "RECONCILIATION_REQUIRED"
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = posColors.headerNavy,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box {
                            Surface(
                                onClick = { showBranchMenu = true },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                modifier = Modifier.testTag("branch_switcher_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Filled.Store, contentDescription = "Branch", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                    Text(
                                        text = state.activeBranch?.name ?: "Branch",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                            DropdownMenu(expanded = showBranchMenu, onDismissRequest = { showBranchMenu = false }) {
                                state.branches.forEach { branch ->
                                    DropdownMenuItem(
                                        text = { Text("${branch.name} (${branch.code})") },
                                        onClick = {
                                            viewModel.switchBranch(branch.id)
                                            showBranchMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    Surface(
                        onClick = { showSyncQueueDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        color = if (state.isOfflineMode) posColors.warningContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.14f),
                        modifier = Modifier.testTag("sync_status_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isOfflineMode) Icons.Filled.CloudOff else Icons.Filled.CloudQueue,
                                contentDescription = "Sync status",
                                tint = if (state.isOfflineMode) posColors.warning else posColors.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (pendingSyncCount > 0) "$pendingSyncCount" else if (state.isOfflineMode) "Offline" else "Sync",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.isOfflineMode) posColors.warning else MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Surface(
                        onClick = { showNotificationsDialog = true },
                        shape = RoundedCornerShape(8.dp),
                        color = if (state.notifications.any { it.severity == NotificationSeverity.CRITICAL }) {
                            posColors.dangerContainer
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.14f)
                        },
                        modifier = Modifier.testTag("notifications_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = "Notifications Center",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${state.notifications.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    TextButton(
                        onClick = { viewModel.switchLanguage(if (state.language == "en") "sw" else "en") },
                        modifier = Modifier.testTag("language_toggle_button")
                    ) {
                        Text(
                            text = state.language.uppercase(),
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_button")) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                    }
                }
            )
        },
        bottomBar = {
            BoxWithConstraints {
                if (maxWidth < 720.dp) {
                    NavigationBar {
                        PosNavDestination.entries.take(5).forEach { dest ->
                            NavigationBarItem(
                                selected = activeDest == dest,
                                onClick = { activeDest = dest },
                                icon = { Icon(dest.icon, contentDescription = labelFor(dest)) },
                                label = { Text(labelFor(dest), maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val isWide = maxWidth >= 720.dp
            Row(modifier = Modifier.fillMaxSize()) {
                if (isWide) {
                    NavigationRail {
                        PosNavDestination.entries.forEach { dest ->
                            NavigationRailItem(
                                selected = activeDest == dest,
                                onClick = { activeDest = dest },
                                icon = { Icon(dest.icon, contentDescription = labelFor(dest)) },
                                label = { Text(labelFor(dest), maxLines = 1) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (!isWide) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = activeDest == PosNavDestination.REPORTS,
                                onClick = { activeDest = PosNavDestination.REPORTS },
                                label = { Text(state.strings.reports) }
                            )
                            FilterChip(
                                selected = activeDest == PosNavDestination.SETTINGS,
                                onClick = { activeDest = PosNavDestination.SETTINGS },
                                label = { Text(state.strings.settings) }
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (activeDest) {
                            PosNavDestination.DASHBOARD -> DashboardScreen(
                                state = state,
                                onNavigateToPos = { activeDest = PosNavDestination.POS },
                                onNavigateToInventory = { activeDest = PosNavDestination.INVENTORY },
                                onViewReceipt = { viewModel.showReceiptPreview(it) }
                            )
                            PosNavDestination.POS -> PosTerminalScreen(state = state, viewModel = viewModel)
                            PosNavDestination.INVENTORY -> InventoryScreen(state = state, viewModel = viewModel)
                            PosNavDestination.CRM_SUPPLY -> CrmSupplyScreen(state = state, viewModel = viewModel)
                            PosNavDestination.FINANCE -> FinanceScreen(state = state, viewModel = viewModel)
                            PosNavDestination.REPORTS -> ReportsScreen(state = state)
                            PosNavDestination.SETTINGS -> SettingsScreen(state = state, viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }

    state.lastCompletedSale?.let { receiptSale ->
        ReceiptPreviewDialog(
            business = state.activeBusiness,
            branch = state.activeBranch,
            sale = receiptSale,
            onDismiss = { viewModel.dismissLastReceipt() }
        )
    }

    if (showSyncQueueDialog) {
        AlertDialog(
            onDismissRequest = { showSyncQueueDialog = false },
            title = { Text("Offline Mode & Sync Queue") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Offline Terminal Mode", style = MaterialTheme.typography.bodyMedium)
                        androidx.compose.material3.Switch(
                            checked = state.isOfflineMode,
                            onCheckedChange = { viewModel.toggleOfflineMode(it) }
                        )
                    }
                    if (state.offlineQueue.isEmpty()) {
                        Text("All transactions are synchronized.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.offlineQueue.take(8).forEach { q ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text("${q.receiptNumber} • ${MoneyFormatter.format(q.totalMinor, state.activeBusiness?.currency ?: "TZS")}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("Status: ${q.syncStatus} (retries: ${q.retryCount})", style = MaterialTheme.typography.labelSmall)
                                    if (q.lastError.isNotBlank()) {
                                        Text(q.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.syncOfflineQueueNow() }) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sync Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSyncQueueDialog = false }) { Text("Close") }
            }
        )
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifications Center (${state.notifications.size})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.notifications.isEmpty()) {
                        Text("All operational checks normal. No active alerts.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.notifications.forEach { n ->
                            val bg = when (n.severity) {
                                NotificationSeverity.CRITICAL -> posColors.dangerContainer
                                NotificationSeverity.WARNING -> posColors.warningContainer
                                NotificationSeverity.INFO -> MaterialTheme.colorScheme.surfaceVariant
                            }
                            val fg = when (n.severity) {
                                NotificationSeverity.CRITICAL -> posColors.danger
                                NotificationSeverity.WARNING -> posColors.warning
                                NotificationSeverity.INFO -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = bg, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${n.category} • ${n.title}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = fg)
                                    Text(n.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("Close") }
            }
        )
    }
}

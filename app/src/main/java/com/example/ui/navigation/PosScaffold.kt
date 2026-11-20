package com.example.ui.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.security.PosLocalPreferences
import com.example.data.security.PosPreferencesStore
import com.example.domain.engines.ScannedCodeKind
import com.example.domain.engines.ScannedCodeParser
import com.example.domain.finance.MoneyFormatter
import com.example.domain.model.NotificationSeverity
import com.example.ui.PosUiState
import com.example.ui.PosViewModel
import com.example.ui.components.BusinessLogoBadge
import com.example.ui.hardware.BarcodeScannerDialog
import com.example.ui.hardware.rememberCameraPermissionForScanner
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.BarcodeTransactionScreen
import com.example.ui.screens.CrmSupplyScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PosTerminalScreen
import com.example.ui.screens.ReceiptPreviewDialog
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.automation.AutomationCenterScreen
import com.example.ui.screens.engines.CommandCenterScreen
import com.example.ui.screens.engines.DigitalTwinScreen
import com.example.ui.screens.engines.GlobalCommandSearchDialog
import com.example.ui.screens.engines.HealthAndMarketplaceScreen
import com.example.ui.screens.engines.IdentityHubScreen
import com.example.ui.screens.engines.IntelligenceScreen
import com.example.ui.screens.engines.OperationsHubScreen
import com.example.ui.screens.engines.ProfitProtectionScreen
import com.example.ui.screens.engines.VoiceCommerceDialog
import com.example.ui.theme.LocalPosColors
import kotlinx.coroutines.launch

enum class NavGroup(val title: String) {
    WORKSPACE("WORKSPACE"),
    COMMERCE("COMMERCE"),
    OPERATIONS("OPERATIONS"),
    FINANCE("FINANCE"),
    INTELLIGENCE("INTELLIGENCE"),
    COMMUNICATION("COMMUNICATION"),
    PLATFORM("PLATFORM")
}

enum class PosNavDestination(
    val icon: ImageVector,
    val group: NavGroup,
    val shortTitle: String
) {
    DASHBOARD(Icons.Filled.Dashboard, NavGroup.WORKSPACE, "Home"),
    POS(Icons.Filled.PointOfSale, NavGroup.COMMERCE, "POS"),
    SCAN_CHECKOUT(Icons.Filled.QrCodeScanner, NavGroup.COMMERCE, "Scan & Sell"),
    INVENTORY(Icons.Filled.Inventory2, NavGroup.OPERATIONS, "Stock"),
    OPERATIONS_HUB(Icons.Filled.Factory, NavGroup.OPERATIONS, "BOM & Restock"),
    CRM_SUPPLY(Icons.Filled.Groups, NavGroup.OPERATIONS, "CRM & Supply"),
    FINANCE(Icons.Filled.AccountBalance, NavGroup.FINANCE, "Finance"),
    REPORTS(Icons.Filled.Assessment, NavGroup.FINANCE, "Reports"),
    INTELLIGENCE(Icons.Filled.AutoAwesome, NavGroup.INTELLIGENCE, "Intel"),
    DIGITAL_TWIN(Icons.Filled.Science, NavGroup.INTELLIGENCE, "Digital Twin"),
    PROFIT_PROTECTION(Icons.Filled.Shield, NavGroup.INTELLIGENCE, "Risk Guard"),
    COMMAND_CENTER(Icons.Filled.Forum, NavGroup.COMMUNICATION, "Chat"),
    HEALTH_MARKET(Icons.Filled.Favorite, NavGroup.PLATFORM, "Health & Apps"),
    IDENTITY_HUB(Icons.Filled.QrCode2, NavGroup.PLATFORM, "QR & Warranty"),
    AUTOMATION(Icons.Filled.Hub, NavGroup.PLATFORM, "n8n Automation"),
    SETTINGS(Icons.Filled.Settings, NavGroup.PLATFORM, "Settings"),
    ABOUT(Icons.Filled.Info, NavGroup.PLATFORM, "About")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosAppScaffold(
    state: PosUiState,
    viewModel: PosViewModel,
    isDarkTheme: Boolean = false,
    hasInternet: Boolean = false,
    onToggleDarkTheme: () -> Unit = {},
    prefs: PosLocalPreferences = PosLocalPreferences(),
    prefsStore: PosPreferencesStore? = null,
    onSignOut: () -> Unit
) {
    var activeDest by remember { mutableStateOf(PosNavDestination.DASHBOARD) }
    var showBusinessMenu by remember { mutableStateOf(false) }
    var showBranchMenu by remember { mutableStateOf(false) }
    var showSyncQueueDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showGlobalScanner by remember { mutableStateOf(false) }

    val launchGlobalScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showGlobalScanner = true }
    )

    val engineState by viewModel.engines.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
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
        else -> dest.shortTitle
    }

    fun navigateByRouteName(route: String) {
        activeDest = when (route.uppercase()) {
            "POS" -> PosNavDestination.POS
            "SCAN_CHECKOUT", "BARCODE_CHECKOUT" -> PosNavDestination.SCAN_CHECKOUT
            "INVENTORY" -> PosNavDestination.INVENTORY
            "OPERATIONS_HUB" -> PosNavDestination.OPERATIONS_HUB
            "CRM_SUPPLY" -> PosNavDestination.CRM_SUPPLY
            "FINANCE" -> PosNavDestination.FINANCE
            "REPORTS" -> PosNavDestination.REPORTS
            "INTELLIGENCE" -> PosNavDestination.INTELLIGENCE
            "DIGITAL_TWIN" -> PosNavDestination.DIGITAL_TWIN
            "PROFIT_PROTECTION" -> PosNavDestination.PROFIT_PROTECTION
            "COMMAND_CENTER" -> PosNavDestination.COMMAND_CENTER
            "HEALTH_SCORE", "MARKETPLACE", "HEALTH_MARKET" -> PosNavDestination.HEALTH_MARKET
            "IDENTITY_HUB" -> PosNavDestination.IDENTITY_HUB
            "AUTOMATION", "N8N" -> PosNavDestination.AUTOMATION
            "SETTINGS" -> PosNavDestination.SETTINGS
            "ABOUT" -> PosNavDestination.ABOUT
            else -> PosNavDestination.DASHBOARD
        }
    }

    val pendingSyncCount = state.offlineQueue.count {
        it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED"
    }
    val pendingOutboxCount = engineState.outboxEvents.count { it.status != "ACKED" }

    val primaryBottomTabs = remember {
        listOf(
            PosNavDestination.DASHBOARD,
            PosNavDestination.POS,
            PosNavDestination.INVENTORY,
            PosNavDestination.INTELLIGENCE,
            PosNavDestination.COMMAND_CENTER
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet {
                GroupedNavigationSidebar(
                    activeDest = activeDest,
                    labelFor = ::labelFor,
                    onSelect = { dest ->
                        activeDest = dest
                        scope.launch { drawerState.close() }
                    },
                    modifier = Modifier.width(268.dp)
                )
            }
        }
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        actionIconContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("drawer_menu_button")
                        ) {
                            Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Business Switcher
                            Box {
                                Surface(
                                    onClick = { showBusinessMenu = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.testTag("business_switcher_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val bizLogo = state.activeBusiness?.logoBase64.orEmpty()
                                        if (bizLogo.isNotBlank()) {
                                            BusinessLogoBadge(
                                                logoBase64 = bizLogo,
                                                businessName = state.activeBusiness?.name ?: "Business",
                                                sizeDp = 18.dp,
                                                cornerRadius = 4.dp
                                            )
                                        } else {
                                            Icon(Icons.Filled.Business, contentDescription = "Business", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onPrimary)
                                        }
                                        Text(
                                            text = (state.activeBusiness?.name ?: "Business").take(14),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                                DropdownMenu(expanded = showBusinessMenu, onDismissRequest = { showBusinessMenu = false }) {
                                    state.businesses.forEach { b ->
                                        DropdownMenuItem(
                                            text = { Text("${b.name} (${b.currency})") },
                                            onClick = {
                                                viewModel.switchBusiness(b.id)
                                                showBusinessMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            // Branch Switcher
                            Box {
                                Surface(
                                    onClick = { showBranchMenu = true },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.testTag("branch_switcher_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Filled.Store, contentDescription = "Branch", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            text = (state.activeBranch?.name ?: "Branch").take(12),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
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
                        IconButton(onClick = { showSearchDialog = true }, modifier = Modifier.testTag("global_search_button")) {
                            Icon(Icons.Filled.Search, contentDescription = "Global command search")
                        }
                        IconButton(onClick = { showVoiceDialog = true }, modifier = Modifier.testTag("voice_commerce_button")) {
                            Icon(Icons.Filled.Mic, contentDescription = "Voice commerce")
                        }
                        Surface(
                            onClick = { showSyncQueueDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            color = if (state.isOfflineMode) posColors.warningContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("sync_status_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (state.isOfflineMode || !hasInternet) Icons.Filled.CloudOff else Icons.Filled.CloudQueue,
                                    contentDescription = "Sync status",
                                    tint = if (state.isOfflineMode || !hasInternet) posColors.warning else posColors.success,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (pendingSyncCount + pendingOutboxCount > 0) "${pendingSyncCount + pendingOutboxCount}" else if (state.isOfflineMode) "Off" else if (!hasInternet) "No net" else "Sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.isOfflineMode || !hasInternet) posColors.warning else MaterialTheme.colorScheme.onSurface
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
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = "Notifications", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurface)
                                Text(text = "${state.notifications.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        IconButton(onClick = onToggleDarkTheme, modifier = Modifier.testTag("theme_toggle_button")) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to light theme" else "Switch to dark theme"
                            )
                        }
                        TextButton(
                            onClick = { viewModel.switchLanguage(if (state.language == "en") "sw" else "en") },
                            modifier = Modifier.testTag("language_toggle_button")
                        ) {
                            Text(text = state.language.uppercase(), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_button")) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                        }
                    }
                )
            },
            bottomBar = {
                BoxWithConstraints {
                    if (maxWidth < 840.dp) {
                        NavigationBar {
                            primaryBottomTabs.forEach { dest ->
                                NavigationBarItem(
                                    selected = activeDest == dest,
                                    onClick = { activeDest = dest },
                                    icon = { Icon(dest.icon, contentDescription = labelFor(dest)) },
                                    label = { Text(dest.shortTitle, maxLines = 1) }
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
                val isWide = maxWidth >= 840.dp
                Row(modifier = Modifier.fillMaxSize()) {
                    if (isWide) {
                        GroupedNavigationSidebar(
                            activeDest = activeDest,
                            labelFor = ::labelFor,
                            onSelect = { activeDest = it },
                            modifier = Modifier.width(224.dp).fillMaxHeight()
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (activeDest) {
                            PosNavDestination.DASHBOARD -> DashboardScreen(
                                state = state,
                                hasInternet = hasInternet,
                                onNavigateToPos = { activeDest = PosNavDestination.POS },
                                onNavigateToInventory = { activeDest = PosNavDestination.INVENTORY },
                                onViewReceipt = { viewModel.showReceiptPreview(it) },
                                onOpenQrScanner = launchGlobalScanner
                            )
                            PosNavDestination.POS -> PosTerminalScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenScanCheckout = { activeDest = PosNavDestination.SCAN_CHECKOUT }
                            )
                            PosNavDestination.SCAN_CHECKOUT -> BarcodeTransactionScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenFullPos = { activeDest = PosNavDestination.POS }
                            )
                            PosNavDestination.INVENTORY -> InventoryScreen(state = state, viewModel = viewModel)
                            PosNavDestination.OPERATIONS_HUB -> OperationsHubScreen(
                                posState = state,
                                engineState = engineState,
                                viewModel = viewModel,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.CRM_SUPPLY -> CrmSupplyScreen(state = state, viewModel = viewModel)
                            PosNavDestination.FINANCE -> FinanceScreen(state = state, viewModel = viewModel)
                            PosNavDestination.REPORTS -> ReportsScreen(state = state)
                            PosNavDestination.INTELLIGENCE -> IntelligenceScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.DIGITAL_TWIN -> DigitalTwinScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.PROFIT_PROTECTION -> ProfitProtectionScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.COMMAND_CENTER -> CommandCenterScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines,
                                onOpenLinkedEntity = { eType, _ ->
                                    when (eType) {
                                        "RISK_ALERT" -> activeDest = PosNavDestination.PROFIT_PROTECTION
                                        "SALE" -> activeDest = PosNavDestination.IDENTITY_HUB
                                        "REPORT" -> activeDest = PosNavDestination.INTELLIGENCE
                                    }
                                }
                            )
                            PosNavDestination.HEALTH_MARKET -> HealthAndMarketplaceScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.IDENTITY_HUB -> IdentityHubScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines,
                                onOpenReceipt = { viewModel.showReceiptPreview(it) }
                            )
                            PosNavDestination.AUTOMATION -> AutomationCenterScreen(
                                posState = state,
                                outboxEvents = engineState.outboxEvents
                            )
                            PosNavDestination.SETTINGS -> SettingsScreen(
                                state = state,
                                viewModel = viewModel,
                                prefs = prefs,
                                prefsStore = prefsStore,
                                onOpenAbout = { activeDest = PosNavDestination.ABOUT }
                            )
                            PosNavDestination.ABOUT -> AboutScreen(
                                deviceSessionId = prefs.deviceSessionId,
                                preferredPrinterName = prefs.preferredPrinterName
                            )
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
            preferredPrinterAddress = prefs.preferredPrinterAddress,
            onDismiss = { viewModel.dismissLastReceipt() }
        )
    }

    if (showVoiceDialog) {
        VoiceCommerceDialog(
            posState = state,
            engineState = engineState,
            viewModel = viewModel,
            onNavigateRoute = ::navigateByRouteName,
            onDismiss = { showVoiceDialog = false }
        )
    }

    if (showSearchDialog) {
        GlobalCommandSearchDialog(
            posState = state,
            engineState = engineState,
            onJumpToRoute = ::navigateByRouteName,
            onAddProductToCart = { viewModel.addProductToCart(it) },
            onOpenScanner = launchGlobalScanner,
            onDismiss = { showSearchDialog = false }
        )
    }

    if (showGlobalScanner) {
        fun handleUniversalScan(rawCode: String) {
            showGlobalScanner = false
            val parsed = ScannedCodeParser.parse(rawCode)
            if (parsed.kind == ScannedCodeKind.RECEIPT_QR) {
                val sale = viewModel.findSaleByScannedCode(rawCode)
                if (sale != null) {
                    viewModel.showReceiptPreview(sale)
                    viewModel.notify("Loaded receipt ${sale.receiptNumber}")
                } else {
                    activeDest = PosNavDestination.IDENTITY_HUB
                    viewModel.notify("Receipt '${parsed.receiptNumber.ifBlank { rawCode }}' not in local ledger")
                }
            } else {
                val prod = viewModel.findProductByScannedCode(rawCode)
                if (prod != null) {
                    viewModel.addProductToCart(prod)
                    activeDest = PosNavDestination.POS
                    viewModel.notify("Added ${prod.name} to POS cart")
                } else {
                    activeDest = PosNavDestination.INVENTORY
                    viewModel.notify("No catalog match for '${parsed.primaryLookupCode}'. Open Scan & Load in Inventory to add it.")
                }
            }
        }

        BarcodeScannerDialog(
            title = "Universal QR / Barcode Scanner",
            products = state.products,
            sales = state.sales,
            currency = state.activeBusiness?.currency ?: "TZS",
            onBarcodeDetected = ::handleUniversalScan,
            onScanResult = { res -> handleUniversalScan(res.rawValue) },
            onDismiss = { showGlobalScanner = false }
        )
    }

    if (showSyncQueueDialog) {
        SyncAndOutboxDialog(
            state = state,
            outboxEvents = engineState.outboxEvents,
            onToggleOffline = { viewModel.toggleOfflineMode(it) },
            onSyncNow = { viewModel.syncOfflineQueueNow() },
            onRetryQueueItem = { viewModel.requeueOfflineSale(it) },
            onDismissQueueItem = { viewModel.dismissOfflineQueueItem(it) },
            onDismiss = { showSyncQueueDialog = false }
        )
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifications Center (${state.notifications.size})") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

@Composable
private fun GroupedNavigationSidebar(
    activeDest: PosNavDestination,
    labelFor: (PosNavDestination) -> String,
    onSelect: (PosNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = "UNIVERSAL POS",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "BUSINESS WORKSPACE",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = posColors.mutedText
            )
        }
        HorizontalDivider(color = posColors.border, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        NavGroup.entries.forEach { group ->
            val items = PosNavDestination.entries.filter { it.group == group }
            if (items.isNotEmpty()) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.labelSmall,
                    color = posColors.mutedText,
                    modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp)
                )
                items.forEach { dest ->
                    val selected = activeDest == dest
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(dest) }
                            .testTag("nav_dest_${dest.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = dest.icon,
                                contentDescription = labelFor(dest),
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = labelFor(dest),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncAndOutboxDialog(
    state: PosUiState,
    outboxEvents: List<com.example.data.local.OutboxEventEntity>,
    onToggleOffline: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRetryQueueItem: (String) -> Unit,
    onDismissQueueItem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var syncTab by remember { mutableIntStateOf(0) }
    val posColors = LocalPosColors.current
    val currency = state.activeBusiness?.currency ?: "TZS"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Offline Queue & Outbox") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Offline Terminal Mode", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.isOfflineMode, onCheckedChange = onToggleOffline)
                }
                TabRow(selectedTabIndex = syncTab) {
                    Tab(selected = syncTab == 0, onClick = { syncTab = 0 }, text = { Text("Sales (${state.offlineQueue.size})") })
                    Tab(selected = syncTab == 1, onClick = { syncTab = 1 }, text = { Text("Outbox (${outboxEvents.size})") })
                }
                if (syncTab == 0) {
                    if (state.offlineQueue.isEmpty()) {
                        Text("All offline sales are synchronized.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        state.offlineQueue.take(12).forEach { q ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${q.receiptNumber} • ${MoneyFormatter.format(q.totalMinor, currency)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("State: ${q.syncStatus} (seq #${q.localSequence}, retries: ${q.retryCount})", style = MaterialTheme.typography.labelSmall)
                                    if (q.lastError.isNotBlank()) {
                                        Text(q.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (q.syncStatus != "SYNCHRONIZED") {
                                            TextButton(
                                                onClick = { onRetryQueueItem(q.localId) },
                                                modifier = Modifier.testTag("retry_offline_${q.localId}")
                                            ) {
                                                Text("Retry")
                                            }
                                        }
                                        if (q.syncStatus == "SYNCHRONIZED" || q.syncStatus == "RECONCILIATION_REQUIRED" || q.syncStatus == "FAILED") {
                                            TextButton(
                                                onClick = { onDismissQueueItem(q.localId) },
                                                modifier = Modifier.testTag("dismiss_offline_${q.localId}")
                                            ) {
                                                Text(if (q.syncStatus == "SYNCHRONIZED") "Clear" else "Acknowledge")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (outboxEvents.isEmpty()) {
                        Text("No local outbox events logged.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        outboxEvents.take(10).forEach { ev ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(8.dp)) {
                                    Text("${ev.eventType} • ${ev.status}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("Corr: ${ev.correlationId} • v${ev.payloadVersion} • Retries: ${ev.retryCount}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSyncNow) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sync Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

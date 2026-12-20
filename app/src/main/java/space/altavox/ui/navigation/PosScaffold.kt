package space.altavox.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.BorderStroke
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Factory
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VerifiedUser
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.security.PosLocalPreferences
import space.altavox.data.security.PosPreferencesStore
import space.altavox.domain.engines.ScannedCodeKind
import space.altavox.domain.engines.ScannedCodeParser
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.NotificationSeverity
import space.altavox.domain.model.PosPermission
import space.altavox.domain.model.RolePermissionMatrix
import space.altavox.ui.PosUiState
import space.altavox.ui.PosViewModel
import space.altavox.ui.automation.AutomationViewModel
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.SyncStatusBar
import space.altavox.ui.components.SyncStatusKind
import space.altavox.ui.components.UserProfileAvatar
import space.altavox.ui.components.resolveSyncStatus
import space.altavox.ui.hardware.BarcodeScannerDialog
import space.altavox.ui.hardware.rememberCameraPermissionForScanner
import space.altavox.ui.screens.AboutScreen
import space.altavox.ui.screens.BarcodeTransactionScreen
import space.altavox.ui.screens.BusinessProfileScreen
import space.altavox.ui.screens.CrmSupplyScreen
import space.altavox.ui.screens.DashboardScreen
import space.altavox.ui.screens.DesktopAppScreen
import space.altavox.ui.screens.ExpenseTemplateStudioScreen
import space.altavox.ui.screens.FinanceScreen
import space.altavox.ui.screens.HomeTransactionsScreen
import space.altavox.ui.screens.InventoryScreen
import space.altavox.ui.screens.InvoiceTemplateSelectionScreen
import space.altavox.ui.screens.MenuHubScreen
import space.altavox.ui.screens.MpesaBusinessHubScreen
import space.altavox.ui.screens.OnlineStoreScreen
import space.altavox.ui.screens.PlatformAdminScreen
import space.altavox.ui.screens.PosTerminalScreen
import space.altavox.ui.screens.ReceiptPreviewDialog
import space.altavox.ui.screens.ReportsScreen
import space.altavox.ui.screens.SaleDocumentsScreen
import space.altavox.ui.screens.SettingsScreen
import space.altavox.ui.screens.ServiceOrdersScreen
import space.altavox.ui.screens.automation.AutomationCenterScreen
import space.altavox.ui.screens.engines.CommandCenterScreen
import space.altavox.ui.screens.engines.DigitalTwinScreen
import space.altavox.ui.screens.engines.GlobalCommandSearchDialog
import space.altavox.ui.screens.engines.HealthAndMarketplaceScreen
import space.altavox.ui.screens.engines.IdentityHubScreen
import space.altavox.ui.screens.engines.IntelligenceScreen
import space.altavox.ui.screens.engines.OperationsHubScreen
import space.altavox.ui.screens.engines.QhseCenterScreen
import space.altavox.ui.screens.engines.ProfitProtectionScreen
import space.altavox.ui.screens.engines.PulseStudioScreen
import space.altavox.ui.screens.erp.FixedAssetsScreen
import space.altavox.ui.screens.erp.FleetProjectsScreen
import space.altavox.ui.screens.erp.HrPayrollScreen
import space.altavox.BuildConfig
import space.altavox.ui.screens.engines.TreasuryCommandScreen
import space.altavox.ui.screens.engines.UniversalCreativeStudioScreen
import space.altavox.ui.screens.engines.CertificateStudioScreen
import space.altavox.ui.screens.engines.VoiceCommerceDialog
import space.altavox.ui.screens.paper.PaperManagementScreen
import space.altavox.ui.screens.paper.PaperViewModel
import space.altavox.ui.screens.paper.StationeryHubScreen
import space.altavox.ui.screens.sms.SmsCenterScreen
import space.altavox.ui.screens.trust.TrustScreenSection
import space.altavox.ui.screens.trust.UniversalTrustHostScreen
import space.altavox.ui.theme.LocalPosColors
import space.altavox.ui.update.AppUpdateCoordinator
import space.altavox.ui.update.PlayUpdateStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NavGroup(val titleEn: String, val titleSw: String) {
    ADMIN("SUPER ADMIN", "ADMIN MKUU"),
    WORKSPACE("WORKSPACE", "BIASHARA"),
    COMMERCE("COMMERCE", "BIASHARA NA MAUZO"),
    OPERATIONS("OPERATIONS", "SHUGHULI"),
    ERP("ENTERPRISE ERP", "ERP YA BIASHARA"),
    FINANCE("FINANCE", "FEDHA"),
    INTELLIGENCE("INTELLIGENCE", "UCHAMBUZI"),
    COMMUNICATION("COMMUNICATION", "MAWASILIANO"),
    PLATFORM("PLATFORM", "JUKWAA");

    fun localizedTitle(language: String): String = if (language == "sw") titleSw else titleEn
}

enum class PosNavDestination(
    val icon: ImageVector,
    val group: NavGroup,
    val shortTitle: String
) {
    PLATFORM_ADMIN(Icons.Filled.AdminPanelSettings, NavGroup.ADMIN, "Admin Console"),
    HOME(Icons.Filled.Home, NavGroup.WORKSPACE, "Home"),
    DASHBOARD(Icons.Filled.Dashboard, NavGroup.WORKSPACE, "Dashboard"),
    MENU(Icons.Filled.Menu, NavGroup.WORKSPACE, "Menu"),
    DESKTOP_APP(Icons.Filled.DesktopWindows, NavGroup.WORKSPACE, "Desktop App"),
    POS(Icons.Filled.PointOfSale, NavGroup.COMMERCE, "POS"),
    SCAN_CHECKOUT(Icons.Filled.QrCodeScanner, NavGroup.COMMERCE, "Scan & Sell"),
    DOCUMENTS(Icons.AutoMirrored.Filled.ReceiptLong, NavGroup.COMMERCE, "Bills & Orders"),
    ONLINE_STORE(Icons.Filled.Storefront, NavGroup.COMMERCE, "Online Store"),
    INVENTORY(Icons.Filled.Inventory2, NavGroup.OPERATIONS, "Items"),
    SERVICE_ORDERS(Icons.Filled.Print, NavGroup.OPERATIONS, "Service Orders"),
    STATIONERY_STUDIO(Icons.Filled.MenuBook, NavGroup.OPERATIONS, "Stationery Hub"),
    PAPER_MANAGEMENT(Icons.Filled.Description, NavGroup.OPERATIONS, "Paper & Reams"),
    OPERATIONS_HUB(Icons.Filled.Factory, NavGroup.OPERATIONS, "BOM & Restock"),
    QHSE_CENTER(Icons.Filled.Shield, NavGroup.OPERATIONS, "QHSE & Safety"),
    CRM_SUPPLY(Icons.Filled.Groups, NavGroup.OPERATIONS, "CRM & Supply"),
    HR_PAYROLL(Icons.Filled.Badge, NavGroup.ERP, "HR & Payroll"),
    FIXED_ASSETS(Icons.Filled.BusinessCenter, NavGroup.ERP, "Fixed Assets"),
    FLEET_PROJECTS(Icons.Filled.LocalShipping, NavGroup.ERP, "Fleet & Projects"),
    ENTERPRISE_OPS(Icons.Filled.BusinessCenter, NavGroup.ERP, "Enterprise Ops"),
    ENTERPRISE_CONTROL_V4(Icons.Filled.Shield, NavGroup.ERP, "Control V4"),
    ENTERPRISE_V4_STUDIO(Icons.Filled.AutoAwesome, NavGroup.ERP, "V4 Studio"),
    FINANCE(Icons.Filled.AccountBalance, NavGroup.FINANCE, "Finance"),
    MPESA_HUB(Icons.Filled.Payments, NavGroup.FINANCE, "M-Pesa Hub"),
    TREASURY(Icons.Filled.Payments, NavGroup.FINANCE, "Treasury 30d"),
    EXPENSE_TEMPLATES(Icons.Filled.TableChart, NavGroup.FINANCE, "Expense Templates"),
    REPORTS(Icons.Filled.Assessment, NavGroup.FINANCE, "Reports"),
    INTELLIGENCE(Icons.Filled.AutoAwesome, NavGroup.INTELLIGENCE, "Intel"),
    PULSE_STUDIO(Icons.Filled.Flag, NavGroup.INTELLIGENCE, "Pulse Studio"),
    DIGITAL_TWIN(Icons.Filled.Science, NavGroup.INTELLIGENCE, "Digital Twin"),
    PROFIT_PROTECTION(Icons.Filled.Shield, NavGroup.INTELLIGENCE, "Risk Guard"),
    COMMAND_CENTER(Icons.Filled.Forum, NavGroup.COMMUNICATION, "Chat"),
    SMS_CENTER(Icons.Filled.Sms, NavGroup.COMMUNICATION, "SMS Center"),
    HEALTH_MARKET(Icons.Filled.Favorite, NavGroup.PLATFORM, "Health & Apps"),
    IDENTITY_HUB(Icons.Filled.QrCode2, NavGroup.PLATFORM, "QR & Warranty"),
    CREATIVE_STUDIO(Icons.Filled.AutoAwesome, NavGroup.PLATFORM, "Creative Studio"),
    CERTIFICATE_STUDIO(Icons.Filled.CheckCircle, NavGroup.PLATFORM, "Certificate Studio"),
    UNIVERSAL_TRUST(Icons.Filled.VerifiedUser, NavGroup.PLATFORM, "Universal Trust"),
    AUTOMATION(Icons.Filled.Hub, NavGroup.PLATFORM, "n8n Automation"),
    BUSINESS_PROFILE(Icons.Filled.Business, NavGroup.PLATFORM, "Business Profile"),
    SETTINGS(Icons.Filled.Settings, NavGroup.PLATFORM, "Settings"),
    INVOICE_TEMPLATES(Icons.AutoMirrored.Filled.ReceiptLong, NavGroup.PLATFORM, "Invoice Themes"),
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
    pendingNotificationRoute: String? = null,
    onConsumeNotificationRoute: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val useRtlLayout = remember(state.language) {
        val currentLocale = java.util.Locale.forLanguageTag(state.language)
        val rtlLanguages = setOf("ar", "fa", "he", "ur", "ps", "yi")
        currentLocale.script.equals("Arab", ignoreCase = true) ||
            currentLocale.script.equals("Hebr", ignoreCase = true) || currentLocale.language in rtlLanguages
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides if (useRtlLayout) LayoutDirection.Rtl else LayoutDirection.Ltr
    ) {
    var activeDest by remember { mutableStateOf(PosNavDestination.HOME) }
    var settingsInitialSection by remember { mutableIntStateOf(0) }
    var requestedReportKey by remember { mutableStateOf<String?>(null) }
    var requestedInventoryFilter by remember { mutableStateOf<String?>(null) }
    var requestedFinanceTab by remember { mutableIntStateOf(0) }
    var requestedPaymentDirection by remember { mutableStateOf<String?>(null) }
    var requestedTrustSection by remember { mutableStateOf<TrustScreenSection?>(null) }
    var requestedSmsTab by remember { mutableIntStateOf(0) }
    var showWorkspaceMenu by remember { mutableStateOf(false) }
    var showHeaderMoreMenu by remember { mutableStateOf(false) }
    var showSyncQueueDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showGlobalScanner by remember { mutableStateOf(false) }
    var requestedChatConversationId by remember(state.activeBusiness?.id) { mutableStateOf<String?>(null) }
    var visibleChatConversationId by remember(state.activeBusiness?.id) { mutableStateOf<String?>(null) }
    var smartAlertsPrimed by remember(state.activeBusiness?.id) { mutableStateOf(false) }
    var seenSmartAlertIds by remember(state.activeBusiness?.id) { mutableStateOf<Set<String>>(emptySet()) }
    var lastChatPopupEpochMs by remember(state.activeBusiness?.id) {
        mutableStateOf(System.currentTimeMillis())
    }

    val launchGlobalScanner = rememberCameraPermissionForScanner(
        onLaunchScanner = { showGlobalScanner = true }
    )

    val engineState by viewModel.engines.state.collectAsStateWithLifecycle()
    val erpState by viewModel.erp.state.collectAsStateWithLifecycle()
    val serviceOrders by viewModel.serviceOrders.collectAsStateWithLifecycle()
    val suiteState by viewModel.suite.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val paperViewModel: PaperViewModel = hiltViewModel()
    LaunchedEffect(state.activeBusiness?.id) {
        state.activeBusiness?.id?.takeIf { it.isNotBlank() }?.let { bizId ->
            paperViewModel.bindBusiness(bizId)
            viewModel.engines.ensureAndRunLocalAutomation(context, forceManualRun = false)
        }
    }
    val paperState by paperViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val posColors = LocalPosColors.current
    var playUpdateStatus by remember { mutableStateOf(PlayUpdateStatus()) }
    var dismissedUpdateVersion by remember { mutableStateOf(0L) }
    val playUpdateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            scope.launch {
                playUpdateStatus = AppUpdateCoordinator.queryPlayUpdateStatus(context)
            }
        }
    }
    LaunchedEffect(Unit) {
        playUpdateStatus = AppUpdateCoordinator.queryPlayUpdateStatus(context)
    }
    // Let the global workspace bar collapse while a screen's scroll container moves.
    // This returns vertical space to inventory/settings lists without removing navigation.
    val topAppBarScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    LaunchedEffect(activeDest) {
        if (activeDest != PosNavDestination.SETTINGS) settingsInitialSection = 0
    }
    val inventoryMonitorScheduler = remember(context) {
        space.altavox.nativebridge.services.InventoryMonitorScheduler(context.applicationContext)
    }
    val debtReminderScheduler = remember(context) {
        space.altavox.nativebridge.services.DebtReminderScheduler(context.applicationContext)
    }
    LaunchedEffect(
        state.activeBusiness?.id,
        state.activeBusiness?.name,
        state.activeBusiness?.currency,
        state.activeBusiness?.debtReminderLockScreenMasked,
        state.activeBusiness?.debtReminderQuietStartHour,
        state.activeBusiness?.debtReminderQuietEndHour,
        prefs.lowStockNotificationsEnabled,
        prefs.lowStockThresholdOverride,
        state.language
    ) {
        val biz = state.activeBusiness ?: return@LaunchedEffect
        val canPostNotifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (prefs.lowStockNotificationsEnabled && canPostNotifications) {
            withContext(Dispatchers.IO) {
                runCatching {
                    inventoryMonitorScheduler.schedulePeriodicMonitor(
                        businessId = biz.id,
                        businessName = biz.name,
                        thresholdOverride = prefs.lowStockThresholdOverride,
                        language = state.language
                    )
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching { inventoryMonitorScheduler.cancelMonitor(biz.id) }
            }
        }
        if (canPostNotifications) {
            withContext(Dispatchers.IO) {
                runCatching {
                    debtReminderScheduler.schedulePeriodicReminders(
                        businessId = biz.id,
                        businessName = biz.name,
                        currency = biz.currency,
                        notificationsEnabled = true,
                        lockScreenMasked = biz.debtReminderLockScreenMasked,
                        quietStartHour = biz.debtReminderQuietStartHour,
                        quietEndHour = biz.debtReminderQuietEndHour
                    )
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                runCatching { debtReminderScheduler.cancel(biz.id) }
            }
        }
    }

    if (activeDest != PosNavDestination.HOME) {
        BackHandler { activeDest = PosNavDestination.HOME }
    }

    LaunchedEffect(state.snackbarMessage, state.errorMessage) {
        val msg = state.snackbarMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val haptic = LocalHapticFeedback.current
    fun labelFor(dest: PosNavDestination): String = when (dest) {
        PosNavDestination.PLATFORM_ADMIN -> if (state.language == "sw") "Utawala Mkuu" else "Admin Console"
        PosNavDestination.HOME -> if (state.language == "sw") "Nyumbani" else "Home"
        PosNavDestination.DASHBOARD -> state.strings.dashboard
        PosNavDestination.MENU -> if (state.language == "sw") "Menyu" else "Menu"
        PosNavDestination.DESKTOP_APP -> if (state.language == "sw") "Pata App ya Kompyuta" else "Get Desktop App"
        PosNavDestination.POS -> state.strings.pos
        PosNavDestination.DOCUMENTS -> state.strings.documents
        PosNavDestination.ONLINE_STORE -> state.strings.onlineStore
        PosNavDestination.INVENTORY -> state.strings.inventory
        PosNavDestination.SERVICE_ORDERS -> if (state.language == "sw") "Oda za Huduma" else "Service Orders"
        PosNavDestination.STATIONERY_STUDIO -> if (state.language == "sw") "Kituo cha Stationary" else "Stationery Hub"
        PosNavDestination.PAPER_MANAGEMENT -> if (state.language == "sw") "Karatasi & Rimu" else "Paper & Reams"
        PosNavDestination.CRM_SUPPLY -> state.strings.contacts
        PosNavDestination.QHSE_CENTER -> if (state.language == "sw") "QHSE na Usalama" else "QHSE & Safety"
        PosNavDestination.HR_PAYROLL -> if (state.language == "sw") "Wafanyakazi & Mishahara" else "HR & Payroll"
        PosNavDestination.FIXED_ASSETS -> if (state.language == "sw") "Mali za Kudumu" else "Fixed Assets"
        PosNavDestination.FLEET_PROJECTS -> if (state.language == "sw") "Magari & Miradi" else "Fleet & Projects"
        PosNavDestination.ENTERPRISE_OPS -> if (state.language == "sw") "Operesheni za V3" else "Enterprise Ops"
        PosNavDestination.ENTERPRISE_CONTROL_V4 -> if (state.language == "sw") "Udhibiti wa V4" else "Control Center V4"
        PosNavDestination.ENTERPRISE_V4_STUDIO -> if (state.language == "sw") "Studio ya V4 & AI" else "V4 Studio & Copilot"
        PosNavDestination.FINANCE -> state.strings.finance
        PosNavDestination.MPESA_HUB -> if (state.language == "sw") "Kituo cha M-Pesa" else "M-Pesa Hub"
        PosNavDestination.TREASURY -> if (state.language == "sw") "Hazina & Kodi 30d" else "Treasury & Audit"
        PosNavDestination.EXPENSE_TEMPLATES -> if (state.language == "sw") "Template za Matumizi" else "Expense Templates"
        PosNavDestination.REPORTS -> state.strings.reports
        PosNavDestination.PULSE_STUDIO -> if (state.language == "sw") "Mdundo wa Biashara" else "Pulse Studio"
        PosNavDestination.UNIVERSAL_TRUST -> if (state.language == "sw") "Universal Trust (KYC/KYB)" else "Universal Trust"
        PosNavDestination.SMS_CENTER -> if (state.language == "sw") "Kituo cha SMS (UPESI)" else "SMS Center"
        PosNavDestination.SETTINGS -> state.strings.settings
        PosNavDestination.INVOICE_TEMPLATES -> if (state.language == "sw") "Muundo wa Ankara" else "Invoice Themes"
        else -> dest.shortTitle
    }

    fun navigateByRouteName(route: String) {
        val parts = route.trim().split(":", limit = 2)
        val base = parts.first().uppercase()
        val param = parts.getOrNull(1)
        if (base == "REPORTS") requestedReportKey = param
        if (base in setOf("INVENTORY", "ITEMS")) {
            requestedInventoryFilter = param?.uppercase()?.takeIf { it in setOf("LOW", "OUT", "ALL") }
        }
        if (base == "SETTINGS") {
            settingsInitialSection = when (param?.uppercase()) {
                "PLAN", "SUBSCRIPTION", "TIERS", "OVERVIEW" -> 0
                "BUSINESS", "MODULES" -> 1
                "BRANCHES" -> 2
                "PEOPLE", "STAFF" -> 3
                "AUDIT" -> 4
                "SECURITY", "DEVICES" -> 5
                "TEMPLATES" -> 6
                "INTEGRATIONS" -> 7
                else -> 0
            }
        }
        if (base == "FINANCE") {
            val financeSection = param?.uppercase()
            requestedFinanceTab = when (financeSection) {
                "EXPENSES" -> 1
                "PAYMENTS", "PAYMENT_IN", "PAYMENT_OUT" -> 2
                else -> 0
            }
            requestedPaymentDirection = when (financeSection) {
                "PAYMENT_IN" -> "IN"
                "PAYMENT_OUT" -> "OUT"
                else -> null
            }
        }
        if (base in setOf("UNIVERSAL_TRUST", "TRUST", "KYC", "KYB", "COMPLIANCE")) {
            requestedTrustSection = when (param?.uppercase() ?: base) {
                "KYC" -> TrustScreenSection.KYC_REGISTRATION
                "KYB" -> TrustScreenSection.KYB_REGISTRATION
                "DOCUMENTS", "ID_DOCS" -> TrustScreenSection.IDENTITY_DOCUMENTS
                "OWNERSHIP", "UBO" -> TrustScreenSection.BUSINESS_OWNERSHIP
                "CAPTURE", "OCR" -> TrustScreenSection.DOCUMENT_CAPTURE
                "STATUS" -> TrustScreenSection.VERIFICATION_STATUS
                "REVIEW", "MANUAL_REVIEW" -> TrustScreenSection.MANUAL_REVIEW
                "RISK" -> TrustScreenSection.RISK_ASSESSMENT
                "COMPLIANCE", "PDPA" -> TrustScreenSection.COMPLIANCE
                "AUDIT" -> TrustScreenSection.AUDIT_HISTORY
                "EXPIRY" -> TrustScreenSection.DOCUMENT_EXPIRY
                "SETTINGS" -> TrustScreenSection.TRUST_SETTINGS
                else -> TrustScreenSection.DASHBOARD
            }
        }
        if (base in setOf("SMS_CENTER", "UPESI_SMS", "SMS")) {
            requestedSmsTab = when (param?.uppercase()) {
                "SEND", "COMPOSE" -> 1
                "BULK" -> 2
                "HISTORY", "LOGS", "FAILED" -> 3
                "TEMPLATES", "RULES" -> 4
                "CONNECT", "SETTINGS", "CONFIG" -> 5
                else -> 0
            }
        }
        activeDest = when (base) {
            "PLATFORM_ADMIN", "SUPER_ADMIN", "ADMIN_CONSOLE" -> {
                if (state.isPlatformAdmin) PosNavDestination.PLATFORM_ADMIN else PosNavDestination.DASHBOARD
            }
            "HOME" -> PosNavDestination.HOME
            "DASHBOARD" -> PosNavDestination.DASHBOARD
            "MENU" -> PosNavDestination.MENU
            "DESKTOP_APP" -> PosNavDestination.DESKTOP_APP
            "BUSINESS_PROFILE" -> PosNavDestination.BUSINESS_PROFILE
            "POS" -> PosNavDestination.POS
            "SCAN_CHECKOUT", "BARCODE_CHECKOUT" -> PosNavDestination.SCAN_CHECKOUT
            "DOCUMENTS", "SALE_ORDERS", "BILLS" -> PosNavDestination.DOCUMENTS
            "ONLINE_STORE", "STORE" -> PosNavDestination.ONLINE_STORE
            "INVENTORY", "ITEMS" -> PosNavDestination.INVENTORY
            "SERVICE_ORDERS", "PRINT_ORDERS", "SERVICE_JOBS" -> PosNavDestination.SERVICE_ORDERS
            "STATIONERY_STUDIO", "STATIONERY_HUB", "STATIONERY" -> PosNavDestination.STATIONERY_STUDIO
            "PAPER_MANAGEMENT", "PAPER", "REAMS", "PAPER_USAGE" -> PosNavDestination.PAPER_MANAGEMENT
            "OPERATIONS_HUB" -> PosNavDestination.OPERATIONS_HUB
            "QHSE_CENTER", "FIELD_SAFETY" -> PosNavDestination.QHSE_CENTER
            "CRM_SUPPLY", "CRM_DEBTS" -> PosNavDestination.CRM_SUPPLY
            "HR_PAYROLL" -> PosNavDestination.HR_PAYROLL
            "FIXED_ASSETS" -> PosNavDestination.FIXED_ASSETS
            "FLEET_PROJECTS" -> PosNavDestination.FLEET_PROJECTS
            "ENTERPRISE_OPS", "LOYALTY", "SUBSCRIPTIONS", "RISK_CASES", "CASH_COUNTS" -> PosNavDestination.ENTERPRISE_OPS
            "ENTERPRISE_CONTROL_V4", "BUSINESS_RULES", "PERIOD_CLOSE", "EXCEPTIONS", "APPROVALS", "FEATURE_HEALTH" -> PosNavDestination.ENTERPRISE_CONTROL_V4
            "ENTERPRISE_V4_STUDIO", "BULK_OPS", "IMPORT_STUDIO", "BI_COPILOT", "PLUGIN_SDK", "COMPLIANCE_CENTER" -> PosNavDestination.ENTERPRISE_V4_STUDIO
            "FINANCE" -> PosNavDestination.FINANCE
            "MPESA_HUB", "MPESA", "MOBILE_MONEY" -> PosNavDestination.MPESA_HUB
            "TREASURY", "RUNWAY", "CASHFLOW_AUDIT" -> PosNavDestination.TREASURY
            "EXPENSE_TEMPLATES", "EXPENSE_BULK" -> PosNavDestination.EXPENSE_TEMPLATES
            "REPORTS" -> PosNavDestination.REPORTS
            "INTELLIGENCE" -> PosNavDestination.INTELLIGENCE
            "PULSE_STUDIO", "SMART_PULSE", "GOALS" -> PosNavDestination.PULSE_STUDIO
            "DIGITAL_TWIN" -> PosNavDestination.DIGITAL_TWIN
            "PROFIT_PROTECTION" -> PosNavDestination.PROFIT_PROTECTION
            "COMMAND_CENTER" -> PosNavDestination.COMMAND_CENTER
            "SMS_CENTER", "UPESI_SMS", "SMS" -> PosNavDestination.SMS_CENTER
            "HEALTH_SCORE", "MARKETPLACE", "HEALTH_MARKET" -> PosNavDestination.HEALTH_MARKET
            "IDENTITY_HUB" -> PosNavDestination.IDENTITY_HUB
            "CREATIVE_STUDIO", "UNIVERSAL_CREATIVE_STUDIO" -> PosNavDestination.CREATIVE_STUDIO
            "CERTIFICATE_STUDIO", "CERTIFICATES" -> PosNavDestination.CERTIFICATE_STUDIO
            "UNIVERSAL_TRUST", "TRUST", "KYC", "KYB", "COMPLIANCE" -> PosNavDestination.UNIVERSAL_TRUST
            "AUTOMATION", "N8N" -> PosNavDestination.AUTOMATION
            "SETTINGS" -> PosNavDestination.SETTINGS
            "INVOICE_TEMPLATES", "TEMPLATES", "INVOICE_THEMES" -> PosNavDestination.INVOICE_TEMPLATES
            "ABOUT" -> PosNavDestination.ABOUT
            else -> PosNavDestination.DASHBOARD
        }
    }

    LaunchedEffect(pendingNotificationRoute) {
        val route = pendingNotificationRoute?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        navigateByRouteName(route)
        onConsumeNotificationRoute()
    }

    val pendingSyncCount = state.offlineQueue.count {
        it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED"
    }
    val pendingOfflineExpenses = state.offlineExpenses.count {
        it.syncStatus != "SYNCHRONIZED" && it.syncStatus != "VERIFIED"
    }
    val pendingOutboxCount = engineState.outboxEvents.count { it.status != "ACKED" }
    val totalPendingSync = pendingSyncCount + pendingOfflineExpenses + pendingOutboxCount + state.pendingOfflineTransferCount

    var didInitConnectivityNotice by remember { mutableStateOf(false) }
    LaunchedEffect(hasInternet, state.isOfflineMode) {
        if (!didInitConnectivityNotice) {
            didInitConnectivityNotice = true
            return@LaunchedEffect
        }
        val status = resolveSyncStatus(
            hasInternet = hasInternet,
            isOfflineMode = state.isOfflineMode,
            isSyncing = state.isSyncingQueue || state.isDashboardRefreshing,
            pendingCount = totalPendingSync,
            syncErrorMessage = state.syncErrorMessage,
            lastSyncEpochMs = state.lastSyncSuccessEpochMs ?: state.lastDashboardSyncEpochMs,
            language = state.language
        )
        when (status.kind) {
            SyncStatusKind.OFFLINE -> {
                val res = snackbarHostState.showSnackbar(
                    message = if (state.language == "sw") {
                        "Upo nje ya mtandao — miamala itahifadhiwa kwenye foleni."
                    } else {
                        "You're offline — transactions will queue locally."
                    },
                    actionLabel = if (state.language == "sw") "Foleni" else "Queue",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) showSyncQueueDialog = true
            }
            SyncStatusKind.PENDING_QUEUE -> {
                val res = snackbarHostState.showSnackbar(
                    message = if (state.language == "sw") {
                        "Mtandao umerudi — miamala $totalPendingSync inasubiri."
                    } else {
                        "Back online — $totalPendingSync pending item(s) ready to sync."
                    },
                    actionLabel = if (state.language == "sw") "Sawazisha" else "Sync Now",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) viewModel.syncOfflineQueueNow()
            }
            else -> Unit
        }
    }

    val primaryBottomTabs = remember {
        listOf(
            PosNavDestination.HOME,
            PosNavDestination.DASHBOARD,
            PosNavDestination.INVENTORY,
            PosNavDestination.COMMAND_CENTER,
            PosNavDestination.MENU
        )
    }
    fun bottomTabLabel(dest: PosNavDestination): String = when (dest) {
        PosNavDestination.HOME -> if (state.language == "sw") "Nyumbani" else "Home"
        PosNavDestination.DASHBOARD -> if (state.language == "sw") "Muhtasari" else "Overview"
        PosNavDestination.INVENTORY -> if (state.language == "sw") "Stoo" else "Stock"
        PosNavDestination.COMMAND_CENTER -> if (state.language == "sw") "Chat" else "Chats"
        PosNavDestination.MENU -> if (state.language == "sw") "Menyu" else "Menu"
        else -> labelFor(dest)
    }
    val currentUidForChat = state.userProfile?.userId ?: state.activeMember?.userId.orEmpty()
    val unreadChatCount = if (currentUidForChat.isBlank()) 0 else engineState.teamMessages.count { message ->
        message.senderUid != currentUidForChat &&
            message.readByUids.isNotEmpty() &&
            currentUidForChat !in message.readByUids
    }
    val mutedConversationIds = engineState.mutedConversationIds

    LaunchedEffect(activeDest, state.activeBusiness?.id) {
        if (activeDest != PosNavDestination.COMMAND_CENTER) visibleChatConversationId = null
    }

    LaunchedEffect(
        state.activeBusiness?.id,
        state.isBootstrapping,
        state.notifications,
        engineState.teamMessages,
        activeDest,
        currentUidForChat,
        visibleChatConversationId,
        mutedConversationIds
    ) {
        if (state.isBootstrapping) return@LaunchedEffect
        val newestMessageTime = engineState.teamMessages.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull()
        if (!smartAlertsPrimed) {
            seenSmartAlertIds = state.notifications.map { it.id }.toSet()
            smartAlertsPrimed = true
            if (newestMessageTime != null) lastChatPopupEpochMs = maxOf(lastChatPopupEpochMs, newestMessageTime)
            return@LaunchedEffect
        }

        val baselineMessageTime = lastChatPopupEpochMs
        val incoming = newestUnreadIncomingMessage(
            messages = engineState.teamMessages,
            currentUid = currentUidForChat,
            afterEpochMs = baselineMessageTime,
            mutedConversationIds = mutedConversationIds
        )
        if (newestMessageTime != null && newestMessageTime > baselineMessageTime) {
            lastChatPopupEpochMs = newestMessageTime
        }

        val alert = mostUrgentUnseenNotification(state.notifications, seenSmartAlertIds)
        seenSmartAlertIds = seenSmartAlertIds + state.notifications.map { it.id }
        if (alert != null) {
            val result = snackbarHostState.showSnackbar(
                message = "${alert.title}: ${alert.message.take(110)}",
                actionLabel = if (state.language == "sw") "Fungua" else "Open",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) navigateByRouteName(alert.targetRoute)
            return@LaunchedEffect
        }

        if (incoming != null &&
            (activeDest != PosNavDestination.COMMAND_CENTER || visibleChatConversationId != incoming.conversationId) &&
            state.hasPermission(space.altavox.domain.model.PosPermission.USE_COMMAND_CENTER)
        ) {
            val incomingChannel = engineState.conversations.firstOrNull { it.id == incoming.conversationId }
            val directMemberUids = incomingChannel
                ?.takeIf { it.channelType == "DM" && it.memberUids.size == 2 }
                ?.memberUids
                ?: incoming.memberUids.takeIf { incoming.conversationType == "DM" && it.size == 2 }
            val directPeerUid = directMemberUids?.firstOrNull { it != currentUidForChat }
            val channelName = if (directPeerUid != null) {
                state.members.firstOrNull { it.userId == directPeerUid && it.isActive }
                    ?.let { it.displayName.ifBlank { it.email } }
                    ?.ifBlank { if (state.language == "sw") "Ujumbe binafsi" else "Direct message" }
                    ?: if (directPeerUid == state.activeBusiness?.ownerId) {
                        if (state.language == "sw") "Mmiliki wa biashara" else "Business owner"
                    } else if (state.language == "sw") "Ujumbe binafsi" else "Direct message"
            } else {
                incomingChannel?.name ?: if (state.language == "sw") "Mawasiliano" else "Chats"
            }
            val result = snackbarHostState.showSnackbar(
                message = "${incoming.senderName} · $channelName: ${incoming.body.take(90)}",
                actionLabel = if (state.language == "sw") "Fungua chat" else "Open chat",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                requestedChatConversationId = incoming.conversationId
                viewModel.engines.selectConversation(incoming.conversationId)
                activeDest = PosNavDestination.COMMAND_CENTER
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet {
                GroupedNavigationSidebar(
                    activeDest = activeDest,
                    isPlatformAdmin = state.isPlatformAdmin,
                    canAccessSmsCenter = state.hasPermission(PosPermission.SMS_VIEW) ||
                        state.hasPermission(PosPermission.SMS_SEND) ||
                        state.hasPermission(PosPermission.SMS_MANAGE_SETTINGS),
                    activeBusiness = state.activeBusiness,
                    labelFor = ::labelFor,
                    language = state.language,
                    workspaceName = state.activeBusiness?.name ?: "Universal POS",
                    branchName = state.activeBranch?.name.orEmpty(),
                    workspaceLogoBase64 = state.activeBusiness?.logoBase64.orEmpty(),
                    workspaceLogoUrl = state.activeBusiness?.logoUrl.orEmpty(),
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
            modifier = Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.fillMaxWidth().testTag("smart_popup_host")
                ) { snackbarData ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag("smart_popup_notification"),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.inverseSurface,
                        tonalElevation = 7.dp,
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.inversePrimary
                            )
                            Text(
                                snackbarData.visuals.message,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.inverseOnSurface
                            )
                            snackbarData.visuals.actionLabel?.let { actionLabel ->
                                TextButton(onClick = { snackbarData.performAction() }) {
                                    Text(actionLabel, color = MaterialTheme.colorScheme.inversePrimary)
                                }
                            }
                            IconButton(onClick = { snackbarData.dismiss() }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = if (state.language == "sw") "Funga taarifa" else "Dismiss notification",
                                    tint = MaterialTheme.colorScheme.inverseOnSurface
                                )
                            }
                        }
                    }
                }
            },
            topBar = {
                Column {
                TopAppBar(
                    scrollBehavior = topAppBarScrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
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
                        Box {
                            Surface(
                                onClick = { showWorkspaceMenu = true },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, posColors.border),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("workspace_switcher_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val bizLogo = state.activeBusiness?.logoBase64.orEmpty()
                                    val bizLogoUrl = state.activeBusiness?.logoUrl.orEmpty()
                                    if (bizLogo.isNotBlank() || bizLogoUrl.isNotBlank()) {
                                        BusinessLogoBadge(
                                            logoBase64 = bizLogo,
                                            businessName = state.activeBusiness?.name ?: "Business",
                                            logoUrl = bizLogoUrl,
                                            sizeDp = 28.dp
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Business,
                                            contentDescription = "Business workspace",
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = state.activeBusiness?.name ?: "Universal POS",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = state.activeBranch?.name ?: "Main Branch",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.mutedText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            DropdownMenu(
                                expanded = showWorkspaceMenu,
                                onDismissRequest = { showWorkspaceMenu = false }
                            ) {
                                Text(
                                    text = if (state.isPlatformAdmin) {
                                        "ALL PLATFORM BUSINESSES (${state.businesses.size})"
                                    } else {
                                        "BUSINESSES"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                                val currentUid = state.userProfile?.userId.orEmpty()
                                state.businesses.forEach { b ->
                                    val roleTag = if (state.isPlatformAdmin) {
                                        if (b.ownerId == currentUid || currentUid in b.memberUids) " · Yours" else " · Tenant"
                                    } else ""
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${b.name} (${b.currency})$roleTag",
                                                fontWeight = if (b.id == state.activeBusiness?.id) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Filled.Business, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            viewModel.switchBusiness(b.id)
                                            showWorkspaceMenu = false
                                        },
                                        modifier = Modifier.testTag("business_switcher_button_${b.id}")
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "BRANCHES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = posColors.mutedText,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                                state.branches.forEach { branch ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${branch.name} (${branch.code})",
                                                fontWeight = if (branch.id == state.activeBranch?.id) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Filled.Store, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            viewModel.switchBranch(branch.id)
                                            showWorkspaceMenu = false
                                        },
                                        modifier = Modifier.testTag("branch_switcher_button_${branch.id}")
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        if (state.isPlatformAdmin) {
                            val onAdminScreen = activeDest == PosNavDestination.PLATFORM_ADMIN
                            Surface(
                                onClick = { activeDest = PosNavDestination.PLATFORM_ADMIN },
                                shape = RoundedCornerShape(10.dp),
                                color = if (onAdminScreen) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("admin_console_header_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.AdminPanelSettings,
                                        contentDescription = "Super Admin Console",
                                        tint = if (onAdminScreen) {
                                            MaterialTheme.colorScheme.onTertiary
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "ADMIN",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (onAdminScreen) {
                                            MaterialTheme.colorScheme.onTertiary
                                        } else {
                                            MaterialTheme.colorScheme.onTertiaryContainer
                                        }
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = { showSearchDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("global_search_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = "Global Go-To command search",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Go",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Surface(
                            onClick = { showNotificationsDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            color = if (state.notifications.any { it.severity == NotificationSeverity.CRITICAL }) {
                                posColors.dangerContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("notifications_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Notifications,
                                    contentDescription = "Notifications",
                                    modifier = Modifier.size(20.dp),
                                    tint = if (state.notifications.any { it.severity == NotificationSeverity.CRITICAL }) {
                                        posColors.danger
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (state.notifications.isNotEmpty()) {
                                    Text(
                                        text = "${state.notifications.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (state.notifications.any { it.severity == NotificationSeverity.CRITICAL }) {
                                            posColors.danger
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                settingsInitialSection = 5
                                activeDest = PosNavDestination.SETTINGS
                            },
                            modifier = Modifier.testTag("profile_photo_settings_button")
                        ) {
                            UserProfileAvatar(
                                userId = state.userProfile?.userId.orEmpty(),
                                photoPath = state.userProfile?.photoPath.orEmpty(),
                                displayName = state.userProfile?.displayName.orEmpty(),
                                sizeDp = 32.dp,
                                contentDescription = if (state.language == "sw") "Fungua mipangilio ya picha ya akaunti" else "Open account profile settings"
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showHeaderMoreMenu = true },
                                modifier = Modifier.testTag("dashboard_header_more_menu")
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More workspace actions")
                            }
                            DropdownMenu(
                                expanded = showHeaderMoreMenu,
                                onDismissRequest = { showHeaderMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Voice Commerce") },
                                    leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null) },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        showVoiceDialog = true
                                    },
                                    modifier = Modifier.testTag("voice_commerce_button")
                                )
                                val syncCount = pendingSyncCount + pendingOutboxCount
                                val syncLabel = when {
                                    syncCount > 0 -> "Sync Queue ($syncCount pending)"
                                    state.isOfflineMode -> "Sync: Offline Mode"
                                    !hasInternet -> "Sync: No Internet"
                                    else -> "Sync Status: Connected"
                                }
                                DropdownMenuItem(
                                    text = { Text(syncLabel) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (state.isOfflineMode || !hasInternet) Icons.Filled.CloudOff else Icons.Filled.CloudQueue,
                                            contentDescription = null,
                                            tint = if (state.isOfflineMode || !hasInternet) posColors.warning else posColors.success
                                        )
                                    },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        showSyncQueueDialog = true
                                    },
                                    modifier = Modifier.testTag("sync_status_button")
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text(if (isDarkTheme) "Switch to Light Theme" else "Switch to Dark Theme") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        onToggleDarkTheme()
                                    },
                                    modifier = Modifier.testTag("theme_toggle_button")
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.language == "sw") {
                                                "Lugha: SW → EN"
                                            } else {
                                                "Language: ${state.language.uppercase()} → ${if (state.language == "en") "SW" else "EN"}"
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        Surface(
                                            modifier = Modifier.size(34.dp),
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Filled.Language,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        viewModel.switchLanguage(if (state.language == "en") "sw" else "en")
                                    },
                                    modifier = Modifier.testTag("language_toggle_button")
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = { Text("Sign Out", color = posColors.danger) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = posColors.danger) },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        onSignOut()
                                    },
                                    modifier = Modifier.testTag("sign_out_button")
                                )
                            }
                        }
                    }
                )
                AnimatedVisibility(
                    visible = topAppBarScrollBehavior.state.collapsedFraction < 0.5f
                ) {
                                    SyncStatusBar(
                                        hasInternet = hasInternet,
                                        isOfflineMode = state.isOfflineMode,
                                        isSyncing = state.isSyncingQueue || state.isDashboardRefreshing,
                                        pendingCount = totalPendingSync,
                                        syncErrorMessage = state.syncErrorMessage,
                                        lastSyncEpochMs = state.lastSyncSuccessEpochMs ?: state.lastDashboardSyncEpochMs,
                                        language = state.language,
                                        onBarClick = { showSyncQueueDialog = true },
                                        onActionClick = {
                                            when {
                                                state.isOfflineMode -> viewModel.toggleOfflineMode(false)
                                                hasInternet && totalPendingSync > 0 -> viewModel.syncOfflineQueueNow()
                                                hasInternet && !state.syncErrorMessage.isNullOrBlank() -> viewModel.syncOfflineQueueNow()
                                                else -> showSyncQueueDialog = true
                                            }
                                        }
                                    )
                }
                if (state.isInspectingExternalTenant) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("admin_inspection_mode_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (state.language == "sw") {
                                        "UKAGUZI WA ADMIN · ${state.activeBusiness?.name.orEmpty()}"
                                    } else {
                                        "ADMIN INSPECTION MODE · ${state.activeBusiness?.name.orEmpty()}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { viewModel.returnToOwnWorkspace() },
                                modifier = Modifier.testTag("admin_return_workspace_button")
                            ) {
                                Text(
                                    text = if (state.language == "sw") "Rudi Yangu" else "My Workspace",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
                val manifestRelease = state.androidRelease
                val hasManifestUpdate = manifestRelease?.isNewerThan(BuildConfig.VERSION_CODE) == true
                val hasPlayUpdate = playUpdateStatus.isPlayUpdateAvailable || playUpdateStatus.isDownloadedReadyToInstall
                val availableVersionCode = maxOf(
                    manifestRelease?.latestVersionCode ?: 0L,
                    playUpdateStatus.availableVersionCode.toLong()
                )
                val forceRequired = manifestRelease?.isBelowMinimum(BuildConfig.VERSION_CODE) == true
                AnimatedVisibility(
                    visible = (hasManifestUpdate || hasPlayUpdate) && (forceRequired || availableVersionCode > dismissedUpdateVersion)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("app_update_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.SystemUpdate,
                                contentDescription = if (state.language == "sw") "Sasisho jipya linapatikana" else "New version available",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            val verName = manifestRelease?.latestVersionName?.takeIf { it.isNotBlank() }
                            Text(
                                text = when {
                                    playUpdateStatus.isDownloadedReadyToInstall ->
                                        if (state.language == "sw") "Sasisho liko tayari · Anzisha upya" else "Update downloaded · Restart to install"
                                    verName != null ->
                                        if (state.language == "sw") "Toleo jipya v$verName linapatikana" else "New update v$verName available"
                                    else ->
                                        if (state.language == "sw") "Toleo jipya linapatikana" else "New app update available"
                                },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    AppUpdateCoordinator.triggerUpdateAction(
                                        context = context,
                                        releaseInfo = manifestRelease,
                                        playStatus = playUpdateStatus,
                                        playUpdateLauncher = playUpdateLauncher,
                                        onStatusMessage = viewModel::notify
                                    )
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("app_update_banner_button")
                            ) {
                                Text(
                                    text = if (state.language == "sw") "Sasisha" else "Update",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (!forceRequired) {
                                IconButton(
                                    onClick = { dismissedUpdateVersion = availableVersionCode },
                                    modifier = Modifier.minimumInteractiveComponentSize().testTag("app_update_dismiss_button")
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = if (state.language == "sw") "Funga arifa ya sasisho" else "Dismiss update banner",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                AnimatedVisibility(visible = state.activeBusiness?.isSuspended == true) {
                    Surface(
                        color = posColors.dangerContainer,
                        modifier = Modifier.fillMaxWidth().testTag("workspace_suspended_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = if (state.language == "sw") "Biashara imesimamishwa" else "Workspace suspended",
                                tint = posColors.danger,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (state.language == "sw") {
                                    "Biashara hii imesimamishwa kwa muda. Mauzo mapya yamezuiwa hadi irejeshwe."
                                } else {
                                    "This workspace is temporarily suspended. Checkout is disabled until reactivated."
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = posColors.danger,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                HorizontalDivider(color = posColors.border)
                }
            },
            bottomBar = {
                BoxWithConstraints {
                    if (maxWidth < 840.dp) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(vertical = 0.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                ),
                                tonalElevation = 1.dp,
                                shadowElevation = 5.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    primaryBottomTabs.forEach { dest ->
                                        val selected = activeDest == dest
                                        val pillWidth by animateDpAsState(
                                            targetValue = if (selected) 48.dp else 32.dp,
                                            animationSpec = tween(durationMillis = 200),
                                            label = "bottom_tab_pill_width"
                                        )
                                        val pillColor by animateColorAsState(
                                            targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f) else Color.Transparent,
                                            animationSpec = tween(durationMillis = 200),
                                            label = "bottom_tab_pill_color"
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(14.dp))
                                                .selectable(
                                                    selected = selected,
                                                    onClick = {
                                                        if (!selected) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            activeDest = dest
                                                        }
                                                    },
                                                    role = Role.Tab
                                                )
                                                .testTag("bottom_tab_${dest.name.lowercase()}")
                                                .padding(vertical = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = pillWidth, height = 26.dp)
                                                    .background(
                                                        color = pillColor,
                                                        shape = RoundedCornerShape(14.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                            Icon(
                                                imageVector = dest.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(19.dp),
                                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (dest == PosNavDestination.POS && state.cartItems.isNotEmpty()) {
                                                Surface(
                                                    modifier = Modifier.align(Alignment.TopEnd),
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary
                                                ) {
                                                    Text(
                                                        if (state.cartItems.size > 99) "99+" else state.cartItems.size.toString(),
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 8.sp,
                                                        color = MaterialTheme.colorScheme.onPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            if (dest == PosNavDestination.COMMAND_CENTER && unreadChatCount > 0) {
                                                Surface(
                                                    modifier = Modifier.align(Alignment.TopEnd),
                                                    shape = CircleShape,
                                                    color = posColors.danger
                                                ) {
                                                    Text(
                                                        if (unreadChatCount > 99) "99+" else unreadChatCount.toString(),
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontSize = 8.sp,
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                            Text(
                                                text = bottomTabLabel(dest),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 10.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (state.activeBusiness?.isSuspended == true) {
                    Surface(
                        color = posColors.dangerContainer,
                        border = BorderStroke(1.dp, posColors.danger.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag("suspended_workspace_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = if (state.language == "sw") "Biashara imesitishwa" else "Workspace suspended",
                                tint = posColors.danger,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (state.language == "sw") {
                                    "Biashara hii imesitishwa kwa muda. Miamala mipya ya wingu imesimamishwa; historia inabaki salama."
                                } else {
                                    "Workspace suspended: new cloud transactions are paused while historical records stay readable."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = posColors.danger,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    val isWide = maxWidth >= 840.dp
                    Row(modifier = Modifier.fillMaxSize()) {
                    if (isWide) {
                        GroupedNavigationSidebar(
                            activeDest = activeDest,
                            isPlatformAdmin = state.isPlatformAdmin,
                            canAccessSmsCenter = state.hasPermission(PosPermission.SMS_VIEW) ||
                                state.hasPermission(PosPermission.SMS_SEND) ||
                                state.hasPermission(PosPermission.SMS_MANAGE_SETTINGS),
                            activeBusiness = state.activeBusiness,
                            labelFor = ::labelFor,
                            language = state.language,
                            workspaceName = state.activeBusiness?.name ?: "Universal POS",
                            branchName = state.activeBranch?.name.orEmpty(),
                            workspaceLogoBase64 = state.activeBusiness?.logoBase64.orEmpty(),
                            workspaceLogoUrl = state.activeBusiness?.logoUrl.orEmpty(),
                            onSelect = {
                                if (activeDest != it) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    activeDest = it
                                }
                            },
                            modifier = Modifier.width(224.dp).fillMaxHeight()
                        )
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(posColors.border)
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        AnimatedContent(
                            targetState = activeDest,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                            label = "pos_scaffold_destination"
                        ) { targetDest ->
                        when (targetDest) {
                            PosNavDestination.PLATFORM_ADMIN -> PlatformAdminScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenWorkspaceDashboard = { activeDest = PosNavDestination.DASHBOARD }
                            )
                            PosNavDestination.HOME -> HomeTransactionsScreen(
                                state = state,
                                suiteState = suiteState,
                                viewModel = viewModel,
                                onNavigateToPos = { activeDest = PosNavDestination.POS },
                                onNavigateRoute = ::navigateByRouteName,
                                prefs = prefs,
                                prefsStore = prefsStore
                            )
                            PosNavDestination.DASHBOARD -> DashboardScreen(
                                state = state,
                                engineState = engineState,
                                suiteState = suiteState,
                                prefs = prefs,
                                hasInternet = hasInternet,
                                onNavigateToPos = { activeDest = PosNavDestination.POS },
                                onNavigateToInventory = { activeDest = PosNavDestination.INVENTORY },
                                onViewReceipt = { viewModel.showReceiptPreview(it) },
                                onOpenQrScanner = launchGlobalScanner,
                                onNavigateRoute = ::navigateByRouteName,
                                onRefreshDashboard = { viewModel.refreshDashboardFromFirestore() },
                                onMarkAnnouncementRead = { viewModel.markGlobalAnnouncementRead(it) },
                                onCreatePurchaseOrder = { recommendation ->
                                    val product = state.products.firstOrNull { it.id == recommendation.productId }
                                    val supplier = state.suppliers.firstOrNull {
                                        it.id == recommendation.recommendedSupplierId
                                    }
                                    if (product != null && supplier != null) {
                                        viewModel.createPurchaseOrder(
                                            supplier = supplier,
                                            product = product,
                                            qty = recommendation.suggestedOrderQty,
                                            unitCostMinor = recommendation.estimatedUnitCostMinor,
                                            paidMinor = 0L,
                                            invoiceNumber = "AUTO-${recommendation.sku.take(6)}",
                                            receiveImmediately = false,
                                            targetBranchId = recommendation.branchId
                                        )
                                    } else {
                                        navigateByRouteName("OPERATIONS_HUB")
                                    }
                                },
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                },
                                onUpdateDashboardWidgets = { next ->
                                    scope.launch {
                                        prefsStore?.setDashboardWidgets(
                                            showFinancialPulse = next.showFinancialPulse,
                                            showSyncAndBackupHealth = next.showSyncAndBackupHealth,
                                            showAlertsAndTasks = next.showAlertsAndTasks,
                                            showBiHighlights = next.showBiHighlights,
                                            showQuickActions = next.showQuickActions
                                        )
                                    }
                                }
                            )
                            PosNavDestination.MENU -> MenuHubScreen(
                                state = state,
                                unreadNotifications = state.notifications.size + suiteState.appNotifications.count { !it.isRead },
                                onNavigateRoute = { route ->
                                    if (!route.startsWith("SETTINGS:", ignoreCase = true)) {
                                        scope.launch { prefsStore?.recordRecentMenuRoute(route) }
                                    }
                                    navigateByRouteName(route)
                                },
                                onOpenNotifications = { showNotificationsDialog = true },
                                recentRoutes = prefs.recentMenuRoutes
                            )
                            PosNavDestination.DESKTOP_APP -> DesktopAppScreen(
                                state = state,
                                hasInternet = hasInternet,
                                pendingOutboxCount = pendingOutboxCount,
                                viewModel = viewModel
                            )
                            PosNavDestination.BUSINESS_PROFILE -> BusinessProfileScreen(
                                state = state,
                                onSaveBusiness = { updated, onResult -> viewModel.updateBusinessProfile(updated, onResult) },
                                onBack = { activeDest = PosNavDestination.MENU }
                            )
                            PosNavDestination.POS -> PosTerminalScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenScanCheckout = { activeDest = PosNavDestination.SCAN_CHECKOUT },
                                onOpenInventoryItem = { activeDest = PosNavDestination.INVENTORY },
                                prefs = prefs,
                                prefsStore = prefsStore
                            )
                            PosNavDestination.SCAN_CHECKOUT -> BarcodeTransactionScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenFullPos = { activeDest = PosNavDestination.POS },
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.DOCUMENTS -> SaleDocumentsScreen(
                                state = state,
                                suiteState = suiteState,
                                viewModel = viewModel,
                                onNavigateToPos = { activeDest = PosNavDestination.POS },
                                onOpenInvoiceTemplates = { activeDest = PosNavDestination.INVOICE_TEMPLATES },
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.ONLINE_STORE -> OnlineStoreScreen(
                                state = state,
                                suiteState = suiteState,
                                viewModel = viewModel,
                                onNavigateToPos = { activeDest = PosNavDestination.POS },
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.SERVICE_ORDERS -> ServiceOrdersScreen(
                                services = state.products.filter { it.isService && it.isActive },
                                orders = serviceOrders,
                                currency = state.activeBusiness?.currency ?: "TZS",
                                onCreateOrder = viewModel::createServiceOrder,
                                onUpdateStatus = viewModel::updateServiceOrderStatus,
                                onOpenServiceCatalog = { activeDest = PosNavDestination.INVENTORY },
                                paperProducts = paperState.products,
                                onRecordOrderPaper = viewModel::recordPaperForServiceOrder,
                                onOpenPaperManagement = { activeDest = PosNavDestination.PAPER_MANAGEMENT },
                                onChargeInPos = { order ->
                                    viewModel.addServiceOrderToPosCart(order)
                                    activeDest = PosNavDestination.POS
                                },
                                isSwahili = state.language == "sw",
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.STATIONERY_STUDIO -> StationeryHubScreen(
                                posState = state,
                                serviceOrders = serviceOrders,
                                paperViewModel = paperViewModel,
                                onSaveServicePreset = viewModel::saveProduct,
                                onCreateServiceOrder = viewModel::createServiceOrder,
                                onAddKitToCart = { items ->
                                    items.forEach { (product, qty) -> viewModel.addProductQtyToCart(product, qty) }
                                    activeDest = PosNavDestination.POS
                                },
                                onSettleServiceOrderInPos = { order ->
                                    viewModel.addServiceOrderToPosCart(order)
                                    activeDest = PosNavDestination.POS
                                },
                                onNotify = viewModel::notify,
                                onNavigateRoute = ::navigateByRouteName,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.PAPER_MANAGEMENT -> PaperManagementScreen(
                                posState = state,
                                viewModel = paperViewModel
                            )
                            PosNavDestination.INVENTORY -> InventoryScreen(
                                state = state,
                                viewModel = viewModel,
                                prefs = prefs,
                                prefsStore = prefsStore,
                                initialStockHealthFilter = requestedInventoryFilter,
                                onConsumeInitialStockHealthFilter = { requestedInventoryFilter = null },
                                onOpenPurchaseOrders = { activeDest = PosNavDestination.CRM_SUPPLY }
                            )
                            PosNavDestination.OPERATIONS_HUB -> OperationsHubScreen(
                                posState = state,
                                engineState = engineState,
                                erpState = erpState,
                                viewModel = viewModel,
                                engineDelegate = viewModel.engines,
                                erpDelegate = viewModel.erp
                            )
                            PosNavDestination.QHSE_CENTER -> QhseCenterScreen(
                                posState = state,
                                engineState = engineState,
                                onCreateReport = viewModel.engines::reportQhseEvent,
                                onUpdateEventStatus = viewModel.engines::updateQhseEventStatus
                            )
                            PosNavDestination.CRM_SUPPLY -> CrmSupplyScreen(
                                state = state,
                                viewModel = viewModel,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.HR_PAYROLL -> HrPayrollScreen(
                                posState = state,
                                erpState = erpState,
                                erpDelegate = viewModel.erp,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.FIXED_ASSETS -> FixedAssetsScreen(
                                posState = state,
                                erpState = erpState,
                                erpDelegate = viewModel.erp,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.FLEET_PROJECTS -> FleetProjectsScreen(
                                posState = state,
                                erpState = erpState,
                                erpDelegate = viewModel.erp,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.FINANCE -> FinanceScreen(
                                state = state,
                                viewModel = viewModel,
                                initialTab = requestedFinanceTab,
                                initialPaymentDirection = requestedPaymentDirection,
                                onPaymentDirectionConsumed = { requestedPaymentDirection = null },
                                onOpenExpenseTemplates = { activeDest = PosNavDestination.EXPENSE_TEMPLATES },
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.MPESA_HUB -> MpesaBusinessHubScreen(
                                state = state,
                                suiteState = suiteState,
                                viewModel = viewModel,
                                onNavigateRoute = ::navigateByRouteName,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.TREASURY -> TreasuryCommandScreen(
                                state = state,
                                suiteState = suiteState,
                                onCollectCustomerPayment = { cust, amtMinor, method, notes ->
                                    viewModel.suite.recordPartyPayment(
                                        direction = "IN",
                                        partyType = "CUSTOMER",
                                        partyId = cust.id,
                                        partyName = cust.name,
                                        amountMinor = amtMinor,
                                        method = method,
                                        notes = notes
                                    )
                                },
                                onAddDeadStockToPos = { prod ->
                                    viewModel.addProductToCart(prod)
                                    activeDest = PosNavDestination.POS
                                },
                                onNavigateRoute = ::navigateByRouteName,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.EXPENSE_TEMPLATES -> ExpenseTemplateStudioScreen(
                                state = state,
                                onImportExpenses = { candidates -> viewModel.importExpenses(candidates) },
                                onBack = { activeDest = PosNavDestination.FINANCE },
                                onNotify = { msg -> viewModel.notify(msg) }
                            )
                            PosNavDestination.REPORTS -> ReportsScreen(
                                state = state,
                                suiteState = suiteState,
                                initialReportKey = requestedReportKey,
                                onExportFirestoreWorkbook = { uri, selection, branchId, cb ->
                                    viewModel.exportFirestoreWorkbookToUri(context, uri, selection, branchId, cb)
                                },
                                onExportFinancialStatementsPdf = { uri, selection, branchId, cb ->
                                    viewModel.exportFinancialStatementsPdfToUri(context, uri, selection, branchId, cb)
                                },
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                },
                                onRefresh = { viewModel.refreshDashboardFromFirestore() }
                            )
                            PosNavDestination.INTELLIGENCE -> IntelligenceScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines,
                                bankAccounts = suiteState.bankAccounts,
                                hideAmounts = prefs.hideFinancialAmounts,
                                onToggleHideAmounts = { hidden ->
                                    scope.launch { prefsStore?.setHideFinancialAmounts(hidden) }
                                }
                            )
                            PosNavDestination.PULSE_STUDIO -> PulseStudioScreen(
                                state = state,
                                prefs = prefs,
                                prefsStore = prefsStore,
                                onNavigateToPos = { activeDest = PosNavDestination.POS }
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
                                },
                                requestedConversationId = requestedChatConversationId,
                                onConversationRequestConsumed = { requestedChatConversationId = null },
                                onVisibleConversationChanged = { visibleChatConversationId = it }
                            )
                            PosNavDestination.SMS_CENTER -> SmsCenterScreen(
                                posState = state,
                                initialTab = requestedSmsTab,
                                onConsumeInitialTab = { requestedSmsTab = 0 }
                            )
                            PosNavDestination.ENTERPRISE_OPS -> space.altavox.ui.screens.enterprise.EnterpriseOpsHubScreen(
                                state = state,
                                onNotify = viewModel::notify
                            )
                            PosNavDestination.ENTERPRISE_CONTROL_V4 -> space.altavox.ui.screens.v4.EnterpriseControlV4Screen(
                                state = state,
                                onNotify = viewModel::notify
                            )
                            PosNavDestination.ENTERPRISE_V4_STUDIO -> space.altavox.ui.screens.v4p1.EnterpriseV4StudioScreen(
                                state = state,
                                onNavigateRoute = { route -> navigateByRouteName(route) },
                                onNotify = viewModel::notify
                            )
                            PosNavDestination.HEALTH_MARKET -> HealthAndMarketplaceScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.CREATIVE_STUDIO -> UniversalCreativeStudioScreen(state = state)
                            PosNavDestination.CERTIFICATE_STUDIO -> CertificateStudioScreen(state = state)
                            PosNavDestination.UNIVERSAL_TRUST -> UniversalTrustHostScreen(
                                posState = state,
                                initialSection = requestedTrustSection,
                                onConsumeInitialSection = { requestedTrustSection = null }
                            )
                            PosNavDestination.IDENTITY_HUB -> IdentityHubScreen(
                                posState = state,
                                engineState = engineState,
                                engineDelegate = viewModel.engines,
                                onOpenReceipt = { viewModel.showReceiptPreview(it) }
                            )
                            PosNavDestination.AUTOMATION -> AutomationCenterScreen(
                                posState = state,
                                outboxEvents = engineState.outboxEvents,
                                engineState = engineState,
                                engineDelegate = viewModel.engines
                            )
                            PosNavDestination.SETTINGS -> SettingsScreen(
                                state = state,
                                viewModel = viewModel,
                                suiteState = suiteState,
                                initialSection = settingsInitialSection,
                                prefs = prefs,
                                prefsStore = prefsStore,
                                onOpenAbout = { activeDest = PosNavDestination.ABOUT },
                                onOpenInvoiceTemplates = { activeDest = PosNavDestination.INVOICE_TEMPLATES },
                                onOpenCreativeStudio = { activeDest = PosNavDestination.CREATIVE_STUDIO },
                                onOpenCertificateStudio = { activeDest = PosNavDestination.CERTIFICATE_STUDIO },
                                onOpenBusinessProfile = { activeDest = PosNavDestination.BUSINESS_PROFILE },
                                onOpenSmsCenter = { navigateByRouteName("SMS_CENTER:CONNECT") }
                            )
                            PosNavDestination.INVOICE_TEMPLATES -> InvoiceTemplateSelectionScreen(
                                state = state,
                                suiteState = suiteState,
                                onSaveBusiness = { updated -> viewModel.updateBusinessSettings(updated) },
                                onBack = { activeDest = PosNavDestination.SETTINGS }
                            )
                            PosNavDestination.ABOUT -> AboutScreen(
                                deviceSessionId = prefs.deviceSessionId,
                                preferredPrinterName = prefs.preferredPrinterName,
                                androidRelease = state.androidRelease,
                                isPlayUpdateAvailable = playUpdateStatus.isPlayUpdateAvailable,
                                isPlayUpdateDownloaded = playUpdateStatus.isDownloadedReadyToInstall,
                                isSwahili = state.language == "sw",
                                onTriggerUpdate = {
                                    AppUpdateCoordinator.triggerUpdateAction(
                                        context = context,
                                        releaseInfo = state.androidRelease,
                                        playStatus = playUpdateStatus,
                                        playUpdateLauncher = playUpdateLauncher,
                                        onStatusMessage = viewModel::notify
                                    )
                                },
                                onCheckUpdate = {
                                    scope.launch {
                                        playUpdateStatus = AppUpdateCoordinator.queryPlayUpdateStatus(context)
                                        val newer = state.androidRelease?.isNewerThan(BuildConfig.VERSION_CODE) == true ||
                                            playUpdateStatus.isPlayUpdateAvailable
                                        if (!newer) {
                                            viewModel.notify(
                                                if (state.language == "sw") {
                                                    "Una toleo la hivi karibuni (v${BuildConfig.VERSION_NAME})."
                                                } else {
                                                    "You're on the latest version (v${BuildConfig.VERSION_NAME})."
                                                }
                                            )
                                        }
                                    }
                                }
                            )
                        }
                        }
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
            preferredPrinterName = prefs.preferredPrinterName,
            prefsStore = prefsStore,
            onDismiss = { viewModel.dismissLastReceipt() },
            pendingSyncCount = totalPendingSync,
            isSwahili = state.language == "sw",
            onNewSale = {
                viewModel.dismissLastReceipt()
                activeDest = PosNavDestination.POS
            }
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
            onShowReceipt = { viewModel.showReceiptPreview(it) },
            onDismiss = { showSearchDialog = false },
            suiteState = suiteState
        )
    }

    if (showGlobalScanner) {
        val localProducts by viewModel.localProducts.collectAsStateWithLifecycle()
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
                if (viewModel.scanBarcodeOrSku(rawCode)) {
                    activeDest = PosNavDestination.POS
                } else {
                    activeDest = PosNavDestination.INVENTORY
                    viewModel.notify("No catalog match for '${parsed.primaryLookupCode}'. Open Scan & Load in Inventory to add it.")
                }
            }
        }

        BarcodeScannerDialog(
            title = "Universal QR / Barcode Scanner",
            products = state.products,
            localProducts = localProducts,
            sales = state.sales,
            currency = state.activeBusiness?.currency ?: "TZS",
            cartItemCount = state.cartItems.sumOf { it.qty }.toInt(),
            cartTotalFormatted = MoneyFormatter.format(state.cartTotals.totalMinor, state.activeBusiness?.currency ?: "TZS"),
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
            onRetryExpense = { viewModel.retryOfflineExpense(it) },
            onRetryQueueItem = { viewModel.requeueOfflineSale(it) },
            onDismissQueueItem = { viewModel.dismissOfflineQueueItem(it) },
            onDismiss = { showSyncQueueDialog = false },
            hideAmounts = prefs.hideFinancialAmounts
        )
    }

    if (showNotificationsDialog) {
        val isSw = state.language == "sw"
        var notifTab by remember { mutableIntStateOf(0) } // 0 = App, 1 = Transactions
        val appAlerts = state.notifications.filter { it.tabType != "TRANSACTION" }
        val txAlerts = state.notifications.filter { it.tabType == "TRANSACTION" }
        val persistentFiltered = suiteState.appNotifications.filter {
            if (notifTab == 0) it.tabType != "TRANSACTION" else it.tabType == "TRANSACTION"
        }

        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                    Text(if (isSw) "Arifa" else "Notifications", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecondaryTabRow(selectedTabIndex = notifTab) {
                        Tab(
                            selected = notifTab == 0,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                notifTab = 0
                            },
                            text = { Text("${if (isSw) "Programu" else "App"} (${appAlerts.size})") }
                        )
                        Tab(
                            selected = notifTab == 1,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                notifTab = 1
                            },
                            text = { Text("${if (isSw) "Miamala" else "Transactions"} (${txAlerts.size})") }
                        )
                    }
                    val activeList = if (notifTab == 0) appAlerts else txAlerts
                    if (activeList.isEmpty() && persistentFiltered.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = posColors.successContainer.copy(alpha = 0.72f)
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = posColors.success)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(if (isSw) "Uko sawa kabisa" else "You're all caught up", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(if (isSw) "Hakuna arifa kwenye kichupo hiki sasa." else "No alerts in this tab right now.", style = MaterialTheme.typography.bodySmall, color = posColors.mutedText)
                                }
                            }
                        }
                    } else {
                        activeList.forEach { n ->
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
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = bg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNotificationsDialog = false
                                        navigateByRouteName(n.targetRoute)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${n.category} • ${n.title}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = fg)
                                    Text(n.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        persistentFiltered.forEach { rec ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.suite.markNotificationRead(rec.id)
                                        showNotificationsDialog = false
                                        navigateByRouteName(rec.targetRoute)
                                    }
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${rec.category} • ${rec.title}${if (!rec.isRead) " (NEW)" else ""}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (rec.isRead) FontWeight.Normal else FontWeight.Bold
                                    )
                                    Text(rec.message, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text(if (isSw) "Funga" else "Close") }
            }
        )
    }
    }
}

@Composable
private fun GroupedNavigationSidebar(
    activeDest: PosNavDestination,
    isPlatformAdmin: Boolean,
    canAccessSmsCenter: Boolean = true,
    activeBusiness: space.altavox.domain.model.Business?,
    labelFor: (PosNavDestination) -> String,
    language: String,
    workspaceName: String,
    branchName: String,
    workspaceLogoBase64: String,
    workspaceLogoUrl: String,
    onSelect: (PosNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val posColors = LocalPosColors.current
    var navigationSearch by remember { mutableStateOf("") }
    val normalizedSearch = navigationSearch.trim()
    var expandedGroups by remember(activeDest.group, isPlatformAdmin) {
        mutableStateOf(
            NavGroup.entries.associateWith { group ->
                group == NavGroup.ADMIN || group == NavGroup.WORKSPACE || group == activeDest.group
            }
        )
    }
    val visibleGroups = NavGroup.entries
        .filter { it != NavGroup.ADMIN || isPlatformAdmin }
        .mapNotNull { group ->
            val items = PosNavDestination.entries.filter { destination ->
                destination.group == group &&
                    (destination != PosNavDestination.SMS_CENTER || canAccessSmsCenter) &&
                    (normalizedSearch.isBlank() ||
                        labelFor(destination).contains(normalizedSearch, ignoreCase = true) ||
                        destination.shortTitle.contains(normalizedSearch, ignoreCase = true))
            }
            group.takeIf { items.isNotEmpty() }?.let { it to items }
        }
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "UNIVERSAL POS",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BusinessLogoBadge(
                        logoBase64 = workspaceLogoBase64,
                        logoUrl = workspaceLogoUrl,
                        businessName = workspaceName,
                        sizeDp = 38.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            workspaceName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            branchName.ifBlank { if (language == "sw") "Hakuna tawi" else "No branch selected" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (isPlatformAdmin) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.testTag("drawer_super_admin_badge")
                ) {
                    Text(
                        text = "SUPER ADMIN MODE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = posColors.border, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
        OutlinedTextField(
            value = navigationSearch,
            onValueChange = { navigationSearch = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).testTag("navigation_drawer_search"),
            singleLine = true,
            label = { Text(if (language == "sw") "Tafuta sehemu" else "Search navigation") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (navigationSearch.isNotBlank()) {
                    IconButton(onClick = { navigationSearch = "" }) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = if (language == "sw") "Futa utafutaji" else "Clear search"
                        )
                    }
                }
            }
        )
        if (normalizedSearch.isNotBlank() && visibleGroups.isEmpty()) {
            Text(
                if (language == "sw") "Hakuna sehemu iliyopatikana." else "No matching destinations.",
                style = MaterialTheme.typography.bodySmall,
                color = posColors.mutedText,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp).testTag("navigation_drawer_empty")
            )
        }
        visibleGroups.forEach { (group, items) ->
                val isExpanded = normalizedSearch.isNotBlank() || (expandedGroups[group] ?: true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(enabled = normalizedSearch.isBlank(), role = Role.Button) {
                            expandedGroups = expandedGroups + (group to !isExpanded)
                        }
                        .testTag("nav_group_${group.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = group.localizedTitle(language),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (items.any { it == activeDest }) MaterialTheme.colorScheme.primary else posColors.mutedText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 2.dp)
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (language == "sw") {
                            if (isExpanded) "Funga ${group.localizedTitle(language)}" else "Panua ${group.localizedTitle(language)}"
                        } else {
                            if (isExpanded) "Collapse ${group.localizedTitle(language)}" else "Expand ${group.localizedTitle(language)}"
                        },
                        tint = posColors.mutedText,
                        modifier = Modifier.padding(end = 6.dp).size(18.dp)
                    )
                }
                if (isExpanded) items.forEach { dest ->
                    val selected = activeDest == dest
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = selected, onClick = { onSelect(dest) }, role = Role.Button)
                            .heightIn(min = 48.dp)
                            .testTag("nav_dest_${dest.name}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(24.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            )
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
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncAndOutboxDialog(
    state: PosUiState,
    outboxEvents: List<space.altavox.data.local.OutboxEventEntity>,
    onToggleOffline: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onRetryExpense: (String) -> Unit,
    onRetryQueueItem: (String) -> Unit,
    onDismissQueueItem: (String) -> Unit,
    onDismiss: () -> Unit,
    hideAmounts: Boolean = false
) {
    val isSw = state.language == "sw"
    val haptic = LocalHapticFeedback.current
    var syncTab by remember { mutableIntStateOf(0) }
    var failedQueueItemToClear by remember { mutableStateOf<String?>(null) }
    var outboxEventToReplay by remember { mutableStateOf<space.altavox.data.local.OutboxEventEntity?>(null) }
    val automationViewModel: AutomationViewModel = hiltViewModel()
    val posColors = LocalPosColors.current
    val currency = state.activeBusiness?.currency ?: "TZS"
    fun displayMoney(minor: Long): String = DashboardDisplayHelper.maskIfHidden(
        MoneyFormatter.format(minor, currency),
        hideAmounts
    )
    val canManageAutomation = RolePermissionMatrix.hasPermission(
        state.activeMember,
        PosPermission.MANAGE_MARKETPLACE
    )
    val pendingOutboxEvents = remember(outboxEvents) {
        outboxEvents.filter { it.status != "ACKED" }
    }
    val syncHealthSnapshot = remember(
        state.offlineQueue,
        state.offlineExpenses,
        outboxEvents,
        state.catalogImageJobs,
        state.pendingOfflineTransferCount,
        state.lastSyncSuccessEpochMs
    ) {
        space.altavox.domain.sync.SyncDiagnosticsEngine.summarize(
            offlineSales = state.offlineQueue,
            offlineExpenses = state.offlineExpenses,
            offlineDebtPayments = emptyList(),
            outboxEvents = outboxEvents,
            catalogImageJobs = state.catalogImageJobs,
            stockTransfers = emptyList(),
            lastSyncSuccessEpochMs = state.lastSyncSuccessEpochMs
        )
    }
    val offlineExpensesByPriority = remember(state.offlineExpenses) {
        state.offlineExpenses.sortedBy {
            it.syncStatus == space.altavox.data.local.OfflineSyncStates.SYNCHRONIZED ||
                it.syncStatus == space.altavox.data.local.OfflineSyncStates.VERIFIED
        }
    }
    val offlineSalesByPriority = remember(state.offlineQueue) {
        state.offlineQueue.sortedBy {
            it.syncStatus == space.altavox.data.local.OfflineSyncStates.SYNCHRONIZED ||
                it.syncStatus == space.altavox.data.local.OfflineSyncStates.VERIFIED
        }
    }
    LaunchedEffect(state.activeBusiness?.id, state.activeBranch?.id, outboxEvents) {
        automationViewModel.bindTenant(
            state.activeBusiness?.id.orEmpty(),
            state.activeBranch?.id.orEmpty(),
            outboxEvents
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSw) "Foleni & Uchunguzi wa Usawazishaji" else "Sync Diagnostics & Outbox") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when (syncHealthSnapshot.overallStatus) {
                        "CRITICAL_BACKLOG" -> posColors.dangerContainer
                        "ATTENTION_NEEDED" -> posColors.warningContainer
                        else -> posColors.successContainer
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sync_diagnostics_summary_card")
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = when (syncHealthSnapshot.overallStatus) {
                                "CRITICAL_BACKLOG" -> if (isSw) "Hali ya Usawazishaji: Inahitaji Uangalizi" else "Sync Status: Action Required"
                                "ATTENTION_NEEDED" -> if (isSw) "Hali ya Usawazishaji: Foleni Inasubiri" else "Sync Status: Pending Queue"
                                else -> if (isSw) "Hali ya Usawazishaji: Safi" else "Sync Status: Healthy"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isSw) {
                                "Zinazosubiri: ${syncHealthSnapshot.totalPending} • Hitilafu: ${syncHealthSnapshot.totalFailuresOrDeadLetters} • Uhakiki: ${syncHealthSnapshot.totalReconciliationRequired} • Uhamisho: ${state.pendingOfflineTransferCount}"
                            } else {
                                "Pending: ${syncHealthSnapshot.totalPending} • Failed/Dead-letter: ${syncHealthSnapshot.totalFailuresOrDeadLetters} • Review: ${syncHealthSnapshot.totalReconciliationRequired} • Transfers: ${state.pendingOfflineTransferCount}"
                            },
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (!state.syncErrorMessage.isNullOrBlank()) {
                            Text(state.syncErrorMessage, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isSw) "Hali ya Nje ya Mtandao" else "Offline Terminal Mode", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.isOfflineMode, onCheckedChange = onToggleOffline)
                }
                SecondaryTabRow(selectedTabIndex = syncTab) {
                    val queueCount = offlineSalesByPriority.count {
                        it.syncStatus != OfflineSyncStates.SYNCHRONIZED && it.syncStatus != OfflineSyncStates.VERIFIED
                    } + if (state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
                        offlineExpensesByPriority.count {
                            it.syncStatus != OfflineSyncStates.SYNCHRONIZED && it.syncStatus != OfflineSyncStates.VERIFIED
                        }
                    } else 0
                    Tab(
                        selected = syncTab == 0,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            syncTab = 0
                        },
                        text = { Text("${if (isSw) "Foleni" else "Queue"} ($queueCount)") }
                    )
                    Tab(
                        selected = syncTab == 1,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            syncTab = 1
                        },
                        text = { Text("Outbox (${if (canManageAutomation) pendingOutboxEvents.size else 0})") }
                    )
                }
                if (syncTab == 0) {
                    if (state.offlineQueue.isEmpty() && state.offlineExpenses.isEmpty()) {
                        Text(
                            if (isSw) "Mauzo na matumizi yote ya nje ya mtandao yamesawazishwa." else "All offline sales & expenses are synchronized.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        if (state.hasPermission(PosPermission.ACCESS_FINANCIALS)) {
                            offlineExpensesByPriority.take(6).forEach { exp ->
                                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${exp.expenseNumber} • Expense: ${exp.title}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                        Text("${displayMoney(exp.amountMinor)} • State: ${exp.syncStatus}", style = MaterialTheme.typography.labelSmall)
                                        if (exp.lastError.isNotBlank()) {
                                            Text(exp.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                        }
                                        if (space.altavox.data.local.OfflineSyncStates.canManuallyRetryExpense(exp.syncStatus)) {
                                            TextButton(
                                                onClick = { onRetryExpense(exp.localId) },
                                                enabled = !state.isOfflineMode && !state.isSyncingQueue,
                                                modifier = Modifier.testTag("retry_offline_expense_${exp.localId}")
                                            ) {
                                                Text("Retry expense")
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (state.offlineExpenses.isNotEmpty()) {
                            Text(
                                "Expense recovery requires the ACCESS_FINANCIALS permission.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        offlineSalesByPriority.take(12).forEach { q ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${q.receiptNumber} • ${displayMoney(q.totalMinor)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("State: ${q.syncStatus} (seq #${q.localSequence}, retries: ${q.retryCount})", style = MaterialTheme.typography.labelSmall)
                                    if (q.lastError.isNotBlank()) {
                                        Text(q.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                    }
                                    if (q.syncStatus == space.altavox.data.local.OfflineSyncStates.RECONCILIATION_REQUIRED) {
                                        Text(
                                            "Reconciliation required. Verify transaction, payment, stock, and server records before taking further action. This item is retained.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = posColors.warning
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (space.altavox.data.local.OfflineSyncStates.canManuallyRetrySale(q.syncStatus)) {
                                            TextButton(
                                                onClick = { onRetryQueueItem(q.localId) },
                                                modifier = Modifier.testTag("retry_offline_${q.localId}")
                                            ) {
                                                Text("Retry")
                                            }
                                        }
                                        if (space.altavox.data.local.OfflineSyncStates.canDismissSale(q.syncStatus)) {
                                            TextButton(
                                                onClick = {
                                                    if (q.syncStatus == "FAILED") {
                                                        failedQueueItemToClear = q.localId
                                                    } else {
                                                        onDismissQueueItem(q.localId)
                                                    }
                                                },
                                                modifier = Modifier.testTag("dismiss_offline_${q.localId}")
                                            ) {
                                                Text(if (q.syncStatus == "FAILED") "Remove" else "Clear")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (!canManageAutomation) {
                        Text(
                            "Automation recovery requires the MANAGE_MARKETPLACE permission.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else if (pendingOutboxEvents.isEmpty()) {
                        Text("No pending or failed automation events.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        pendingOutboxEvents.take(12).forEach { ev ->
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(8.dp)) {
                                    Text("${ev.eventType} • ${ev.status}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("Corr: ${ev.correlationId} • v${ev.payloadVersion} • Retries: ${ev.retryCount}", style = MaterialTheme.typography.labelSmall)
                                    if (ev.lastError.isNotBlank()) {
                                        Text(ev.lastError, style = MaterialTheme.typography.labelSmall, color = posColors.warning)
                                    }
                                    if (OfflineSyncStates.canReplayOutbox(ev.status)) {
                                        TextButton(
                                            onClick = { outboxEventToReplay = ev },
                                            modifier = Modifier.testTag("replay_outbox_${ev.id}")
                                        ) {
                                            Text("Review & replay")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (syncTab == 0) onSyncNow() else automationViewModel.flushOutbox(state.activeMember, state.isOfflineMode)
                },
                enabled = syncTab == 0 || canManageAutomation
            ) {
                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (syncTab == 0) "Sync Now" else "Flush Outbox")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    failedQueueItemToClear?.let { localId ->
        AlertDialog(
            onDismissRequest = { failedQueueItemToClear = null },
            title = { Text("Remove failed offline sale?") },
            text = {
                Text("This permanently removes the failed sale from this device's recovery queue. It cannot be removed while reconciliation is required.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissQueueItem(localId)
                        failedQueueItemToClear = null
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { failedQueueItemToClear = null }) {
                    Text("Keep")
                }
            }
        )
    }

    outboxEventToReplay?.let { event ->
        AlertDialog(
            onDismissRequest = { outboxEventToReplay = null },
            title = { Text("Replay failed business event?") },
            text = {
                Text(
                    "${event.eventType} (${event.status}) will be sent again to the configured automation endpoint. " +
                        "Confirm that the downstream workflow can safely process correlation ${event.correlationId}."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        automationViewModel.replayDeadLetter(state.activeMember, event.id)
                        outboxEventToReplay = null
                    }
                ) {
                    Text("Replay")
                }
            },
            dismissButton = {
                TextButton(onClick = { outboxEventToReplay = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

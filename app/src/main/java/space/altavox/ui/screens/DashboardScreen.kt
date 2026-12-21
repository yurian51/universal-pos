package space.altavox.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.altavox.data.backup.DeviceBackupRestoreManager
import space.altavox.data.security.PosLocalPreferences
import space.altavox.domain.engines.BusinessPulseEngine
import space.altavox.domain.engines.TreasuryAndRunwayEngine
import space.altavox.domain.finance.DashboardDisplayHelper
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.ReplenishmentRecommendation
import space.altavox.domain.model.Sale
import space.altavox.domain.sync.SyncDiagnosticsEngine
import space.altavox.ui.DailyChartPoint
import space.altavox.ui.EngineUiState
import space.altavox.ui.PosUiState
import space.altavox.ui.BusinessSuiteUiState
import space.altavox.ui.components.BusinessLogoBadge
import space.altavox.ui.components.PrivacyBalanceToggleButton
import space.altavox.ui.screens.dashboard.DailySalesTrend30DayCard
import space.altavox.ui.screens.dashboard.DashboardWidgetToggleRow
import space.altavox.ui.screens.dashboard.DataListCard
import space.altavox.ui.screens.dashboard.EmptyState
import space.altavox.ui.screens.dashboard.KpiCard
import space.altavox.ui.screens.dashboard.LegendDot
import space.altavox.ui.screens.dashboard.QuickActionTile
import space.altavox.ui.screens.dashboard.RankedRow
import space.altavox.ui.screens.dashboard.SectionHeading
import space.altavox.ui.screens.dashboard.SyncStatusPill
import space.altavox.ui.screens.engines.RadialGoalArcGauge
import space.altavox.ui.theme.BrandDeepGreen
import space.altavox.ui.theme.BrandDeepGreenMid
import space.altavox.ui.theme.BrandDeepNavy
import space.altavox.ui.theme.BrandEmerald
import space.altavox.ui.theme.BrandGold
import space.altavox.ui.theme.BrandOnDark
import space.altavox.ui.theme.BrandOnDarkVariant
import space.altavox.ui.theme.BrandWhite
import space.altavox.ui.theme.JetBrainsMonoFamily
import space.altavox.ui.theme.LocalPosColors
import java.time.LocalTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: PosUiState,
    engineState: EngineUiState? = null,
    suiteState: BusinessSuiteUiState = BusinessSuiteUiState(),
    prefs: PosLocalPreferences = PosLocalPreferences(),
    hasInternet: Boolean = false,
    onNavigateToPos: () -> Unit,
    onNavigateToInventory: () -> Unit,
    onViewReceipt: (Sale) -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onNavigateRoute: (String) -> Unit = {},
    onRefreshDashboard: () -> Unit = {},
    onMarkAnnouncementRead: (String) -> Unit = {},
    onCreatePurchaseOrder: (ReplenishmentRecommendation) -> Unit = {},
    onToggleHideAmounts: ((Boolean) -> Unit)? = null,
    onUpdateDashboardWidgets: ((PosLocalPreferences) -> Unit)? = null
) {
    val context = LocalContext.current
    val currency = state.activeBusiness?.currency ?: "TZS"
    val metrics = state.dashboard
    val strings = state.strings
    val posColors = LocalPosColors.current
    val isSw = state.language == "sw"
    var showAllKpis by remember { mutableStateOf(false) }
    var showCustomizeDashboardDialog by remember { mutableStateOf(false) }
    var localPrefsOverride by remember(
        prefs.showFinancialPulse,
        prefs.showSyncAndBackupHealth,
        prefs.showAlertsAndTasks,
        prefs.showBiHighlights,
        prefs.showQuickActions
    ) { mutableStateOf<PosLocalPreferences?>(null) }
    val activeWidgetPrefs = localPrefsOverride ?: prefs
    var localHideOverride by remember(prefs.hideFinancialAmounts) { mutableStateOf<Boolean?>(null) }
    val hideAmounts = localHideOverride ?: prefs.hideFinancialAmounts
    val greetingHour = remember { LocalTime.now().hour }
    val greetingText = remember(greetingHour, state.userProfile?.displayName, state.userProfile?.email, isSw) {
        DashboardDisplayHelper.formatGreetingWithName(
            hourOfDay = greetingHour,
            rawDisplayName = state.userProfile?.displayName?.ifBlank { state.userProfile.email },
            isSw = isSw
        )
    }
    fun displayMoney(amountMinor: Long): String =
        DashboardDisplayHelper.maskIfHidden(MoneyFormatter.format(amountMinor, currency), hideAmounts)
    val pulse = remember(
        state.sales,
        state.expenses,
        state.products,
        metrics.todaySalesMinor,
        metrics.monthSalesMinor,
        prefs.dailyRevenueGoalMinor,
        prefs.monthlyRevenueGoalMinor,
        state.activeBusiness?.timezone
    ) {
        BusinessPulseEngine.compute(
            sales = state.sales,
            expenses = state.expenses,
            products = state.products,
            todaySalesMinor = metrics.todaySalesMinor,
            monthSalesMinor = metrics.monthSalesMinor,
            dailyGoalOverrideMinor = prefs.dailyRevenueGoalMinor,
            monthlyGoalOverrideMinor = prefs.monthlyRevenueGoalMinor,
            timezoneId = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
        )
    }

    PullToRefreshBox(
        isRefreshing = state.isDashboardRefreshing,
        onRefresh = onRefreshDashboard,
        modifier = Modifier.fillMaxSize()
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("dashboard_lazy_list"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_hero_card"),
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, BrandEmerald.copy(alpha = 0.28f)),
                shadowElevation = 4.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(BrandDeepGreen, BrandDeepGreenMid, BrandDeepNavy)
                            )
                        )
                        .drawBehind {
                            drawCircle(
                                color = BrandEmerald.copy(alpha = 0.14f),
                                radius = size.height * 0.68f,
                                center = Offset(size.width * 0.94f, size.height * 0.10f)
                            )
                            drawCircle(
                                color = BrandGold.copy(alpha = 0.11f),
                                radius = size.height * 0.44f,
                                center = Offset(size.width * 0.80f, size.height * 0.98f)
                            )
                        }
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val bizLogo = state.activeBusiness?.logoBase64.orEmpty()
                            val bizLogoUrl = state.activeBusiness?.logoUrl.orEmpty()
                            if (bizLogo.isNotBlank() || bizLogoUrl.isNotBlank()) {
                                BusinessLogoBadge(
                                    logoBase64 = bizLogo,
                                    businessName = state.activeBusiness?.name ?: "Universal POS",
                                    logoUrl = bizLogoUrl,
                                    sizeDp = 48.dp
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = BrandWhite.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, BrandWhite.copy(alpha = 0.18f)),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.Store,
                                            contentDescription = null,
                                            tint = BrandGold,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = greetingText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandGold,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = state.activeBusiness?.name ?: "Universal POS",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = BrandWhite,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${state.activeBranch?.name ?: "Main Branch"} · $currency",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = BrandOnDarkVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Prominent Today's Revenue spotlight with privacy toggle
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = BrandWhite.copy(alpha = 0.09f),
                            border = BorderStroke(1.dp, BrandWhite.copy(alpha = 0.14f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = if (isSw) "Mapato ya leo" else "Today's revenue",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = BrandOnDarkVariant
                                    )
                                    Text(
                                        text = displayMoney(metrics.todaySalesMinor),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = BrandWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("dashboard_hero_today_revenue")
                                    )
                                    Text(
                                        text = if (isSw) {
                                            "${metrics.todayTransactionCount} mauzo leo · Vuta chini kusasisha"
                                        } else {
                                            "${metrics.todayTransactionCount} sales today · Pull down to refresh"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BrandOnDarkVariant.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                PrivacyBalanceToggleButton(
                                    hidden = hideAmounts,
                                    isSw = isSw,
                                    onToggle = {
                                        val next = !hideAmounts
                                        localHideOverride = next
                                        onToggleHideAmounts?.invoke(next)
                                    },
                                    containerColor = BrandWhite.copy(alpha = 0.14f),
                                    contentColor = BrandWhite
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
                                SyncStatusPill(
                                    isOffline = state.isOfflineMode,
                                    hasInternet = hasInternet,
                                    isRefreshing = state.isDashboardRefreshing,
                                    lastSyncMs = state.lastDashboardSyncEpochMs,
                                    isSw = isSw,
                                    onDarkHero = true
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalIconButton(
                                    onClick = onRefreshDashboard,
                                    enabled = !state.isDashboardRefreshing,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("dashboard_refresh_firestore_button"),
                                    colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = BrandWhite.copy(alpha = 0.14f),
                                        contentColor = BrandWhite,
                                        disabledContentColor = BrandOnDark.copy(alpha = 0.6f)
                                    )
                                ) {
                                    if (state.isDashboardRefreshing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = BrandWhite
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Sync,
                                            contentDescription = "Refresh dashboard from Firestore",
                                            tint = BrandWhite,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                FilledTonalIconButton(
                                    onClick = onOpenQrScanner,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("dashboard_scan_qr_button"),
                                    colors = androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = BrandWhite.copy(alpha = 0.14f),
                                        contentColor = BrandWhite
                                    )
                                ) {
                                    Icon(
                                        Icons.Filled.QrCodeScanner,
                                        contentDescription = "Scan QR or barcode",
                                        tint = BrandWhite,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Button(
                                    onClick = onNavigateToPos,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("dashboard_open_pos_button"),
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = BrandEmerald,
                                        contentColor = BrandDeepNavy
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Filled.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.pos, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (state.isPlatformAdmin) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth().testTag("dashboard_super_admin_banner")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.AdminPanelSettings,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            Text(
                                                text = if (isSw) {
                                                    "SUPER ADMIN · Biashara ${state.businesses.size}"
                                                } else {
                                                    "SUPER ADMIN · ${state.businesses.size} Workspaces"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                            Text(
                                                text = state.userProfile?.email.orEmpty(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = { onNavigateRoute("PLATFORM_ADMIN") },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_open_admin_console_button")
                                    ) {
                                        Text(if (isSw) "Fungua Admin" else "Admin Console")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSw) {
                        "Upeo: ${state.activeBranch?.name ?: "Matawi Yote"} · $currency"
                    } else {
                        "Scope: ${state.activeBranch?.name ?: "All Branches"} · $currency"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = posColors.mutedText
                )
                TextButton(
                    onClick = { showCustomizeDashboardDialog = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_customize_widgets_button")
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSw) "Panga Wijeti" else "Customize")
                }
            }
        }

        if (activeWidgetPrefs.showSyncAndBackupHealth) {
            item {
                val syncHealth = remember(
                    state.offlineQueue,
                    state.offlineExpenses,
                    suiteState.offlineDebtPayments,
                    engineState?.outboxEvents,
                    state.catalogImageJobs,
                    state.lastSyncSuccessEpochMs
                ) {
                    SyncDiagnosticsEngine.summarize(
                        offlineSales = state.offlineQueue,
                        offlineExpenses = state.offlineExpenses,
                        offlineDebtPayments = suiteState.offlineDebtPayments,
                        outboxEvents = engineState?.outboxEvents.orEmpty(),
                        catalogImageJobs = state.catalogImageJobs,
                        stockTransfers = emptyList(),
                        lastSyncSuccessEpochMs = state.lastSyncSuccessEpochMs
                    )
                }
                val backupHealth = remember(context, state.lastDashboardSyncEpochMs) {
                    DeviceBackupRestoreManager.getBackupHealthSnapshot(context)
                }
                val syncAccent = when (syncHealth.overallStatus) {
                    "CRITICAL_BACKLOG" -> posColors.danger
                    "ATTENTION_NEEDED" -> posColors.warning
                    else -> posColors.success
                }
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_sync_backup_health_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, syncAccent.copy(alpha = 0.35f))
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionHeading(
                                if (isSw) "Afya ya Sync & Chelezo" else "Sync 2.0 & Backup Health",
                                if (isSw) "Foleni 6 za kifaa na hifadhi ya usalama" else "Unified 6-queue diagnostics & encrypted backups"
                            )
                            Surface(shape = RoundedCornerShape(8.dp), color = syncAccent.copy(alpha = 0.14f)) {
                                Text(
                                    text = syncHealth.overallStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = syncAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isSw) {
                                "Sync inasubiri: ${syncHealth.totalPending} • Imeshindwa/DLQ: ${syncHealth.totalFailuresOrDeadLetters} • Uhakiki: ${syncHealth.totalReconciliationRequired}"
                            } else {
                                "Pending sync: ${syncHealth.totalPending} • Failed/DLQ: ${syncHealth.totalFailuresOrDeadLetters} • Review: ${syncHealth.totalReconciliationRequired}"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = if (isSw) {
                                "Chelezo ya Kifaa: ${backupHealth.integrityStatus} (${backupHealth.scheduledCount} faili)"
                            } else {
                                "Device Backup: ${backupHealth.integrityStatus} (${backupHealth.scheduledCount} encrypted snapshots)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = posColors.mutedText
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onNavigateRoute("SETTINGS:BACKUP") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(if (isSw) "Chelezo" else "Backups")
                            }
                            TextButton(
                                onClick = { onNavigateRoute("AUTOMATION") },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(if (isSw) "Otomatiki" else "Automation")
                            }
                        }
                    }
                }
            }
        }

        val unreadAnnouncements = state.globalAnnouncements.filter {
            it.status == "PUBLISHED" && it.id !in state.globalAnnouncementReadIds
        }
        if (activeWidgetPrefs.showAlertsAndTasks && unreadAnnouncements.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    unreadAnnouncements.take(3).forEach { ann ->
                        val accent = when (ann.severity) {
                            "CRITICAL" -> posColors.danger
                            "WARNING" -> posColors.warning
                            else -> posColors.accentBlue
                        }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth().testTag("dashboard_announcement_card_${ann.id}")
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.Campaign, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = ann.localizedTitle(isSw),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(shape = RoundedCornerShape(6.dp), color = accent.copy(alpha = 0.14f)) {
                                        Text(
                                            text = ann.severity,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = ann.localizedMessage(isSw),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = { onMarkAnnouncementRead(ann.id) },
                                        modifier = Modifier.testTag("dismiss_announcement_${ann.id}")
                                    ) {
                                        Text(if (isSw) "Ondoa" else "Dismiss")
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            onMarkAnnouncementRead(ann.id)
                                            onNavigateRoute(ann.targetRoute)
                                        },
                                        modifier = Modifier.testTag("open_announcement_${ann.id}")
                                    ) {
                                        Text(if (isSw) "Fungua" else "Open")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeWidgetPrefs.showFinancialPulse) {
            item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_core_overview_grid"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeading(
                        if (isSw) "Muhtasari wa utendaji" else "Performance snapshot",
                        if (isSw) "Mauzo ya leo, miamala na hali ya stoo" else "Daily sales, total transactions & stock health"
                    )
                    TextButton(
                        onClick = { showAllKpis = !showAllKpis },
                        modifier = Modifier.testTag("toggle_more_kpis_button")
                    ) {
                        Text(
                            if (showAllKpis) {
                                if (isSw) "Pungufu" else "Fewer KPIs"
                            } else {
                                if (isSw) "Zaidi" else "More KPIs"
                            }
                        )
                    }
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val columns = when {
                        maxWidth >= 1100.dp -> 4
                        maxWidth >= 620.dp -> 3
                        else -> 2
                    }
                    val totalLowStockCount = metrics.lowStockProducts.size + metrics.outOfStockProducts.size
                    Column(Modifier.fillMaxWidth()) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        maxItemsInEachRow = columns
                    ) {
                        KpiCard(
                            title = strings.todaySales,
                            value = displayMoney(metrics.todaySalesMinor),
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            accent = posColors.success,
                            subtitle = if (isSw) "${metrics.todayTransactionCount} miamala leo" else "${metrics.todayTransactionCount} sales today",
                            onClick = { onNavigateRoute("REPORTS:SALE_SUMMARY") },
                            modifier = Modifier.weight(1f).testTag("dashboard_kpi_daily_sales")
                        )
                        KpiCard(
                            title = strings.transactions,
                            value = "${metrics.transactionCount}",
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            accent = MaterialTheme.colorScheme.tertiary,
                            subtitle = if (isSw) "${metrics.todayTransactionCount} leo" else "${metrics.todayTransactionCount} today",
                            onClick = { onNavigateRoute("HOME") },
                            modifier = Modifier.weight(1f).testTag("dashboard_kpi_total_transactions")
                        )
                        KpiCard(
                            title = strings.lowStockAlerts,
                            value = "$totalLowStockCount",
                            icon = Icons.Filled.WarningAmber,
                            accent = if (metrics.outOfStockProducts.isNotEmpty()) posColors.danger else posColors.warning,
                            subtitle = if (isSw) {
                                "${metrics.lowStockProducts.size} chini · ${metrics.outOfStockProducts.size} zimeisha"
                            } else {
                                "${metrics.lowStockProducts.size} low · ${metrics.outOfStockProducts.size} out"
                            },
                            onClick = onNavigateToInventory,
                            modifier = Modifier.weight(1f).testTag("dashboard_kpi_low_stock_alerts")
                        )
                        KpiCard(
                            title = strings.netProfit,
                            value = displayMoney(metrics.netProfitMinor),
                            icon = Icons.Filled.Storefront,
                            accent = if (metrics.netProfitMinor >= 0) posColors.success else posColors.danger,
                            subtitle = if (metrics.netProfitMinor >= 0) {
                                if (isSw) "Faida" else "In profit"
                            } else {
                                if (isSw) "Hasara" else "Running at a loss"
                            },
                            onClick = { onNavigateRoute("REPORTS:PROFIT_AND_LOSS") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    AnimatedVisibility(
                        visible = showAllKpis,
                        enter = fadeIn(tween(220)) + expandVertically(spring()),
                        exit = fadeOut(tween(180)) + shrinkVertically(spring())
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            maxItemsInEachRow = columns
                        ) {
                            KpiCard(strings.monthSales, displayMoney(metrics.monthSalesMinor), Icons.Filled.AttachMoney, posColors.accentBlue, Modifier.weight(1f), onClick = { onNavigateRoute("REPORTS:SALE_SUMMARY") })
                            KpiCard(strings.grossProfit, displayMoney(metrics.grossProfitMinor), Icons.AutoMirrored.Filled.TrendingUp, posColors.success, Modifier.weight(1f), onClick = { onNavigateRoute("REPORTS:PROFIT_AND_LOSS") })
                            KpiCard(strings.expenses, displayMoney(metrics.totalExpensesMinor), Icons.AutoMirrored.Filled.TrendingDown, posColors.warning, Modifier.weight(1f), onClick = { onNavigateRoute("FINANCE:EXPENSES") })
                            KpiCard(strings.inventoryValuation, displayMoney(metrics.inventoryValuationMinor), Icons.Filled.Inventory2, MaterialTheme.colorScheme.secondary, Modifier.weight(1f), onClick = onNavigateToInventory)
                        }
                    }
                    }
                }
            }
        }

        item {
            val receivablesDue = metrics.receivablesMinor
            val payablesDue = metrics.payablesMinor
            val momSign = if (metrics.momGrowthPercent >= 0.0) "+" else ""
            val momText = if (metrics.prevMonthSalesMinor == 0L && metrics.monthSalesMinor == 0L) {
                ""
            } else {
                "$momSign${metrics.momGrowthPercent.roundToInt()}% MoM"
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        onClick = { onNavigateRoute("CRM_SUPPLY") },
                        modifier = Modifier.weight(1f).testTag("dashboard_you_will_get_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = posColors.successContainer.copy(alpha = 0.72f)),
                        border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isSw) "Utapokea (Madeni)" else "You'll Get", style = MaterialTheme.typography.labelMedium, color = posColors.success, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = posColors.success, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                displayMoney(receivablesDue),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = posColors.success,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(if (isSw) "Kutoka kwa wateja" else "Customer receivables", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                    Card(
                        onClick = { onNavigateRoute("CRM_SUPPLY") },
                        modifier = Modifier.weight(1f).testTag("dashboard_you_will_give_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = posColors.warningContainer.copy(alpha = 0.72f)),
                        border = BorderStroke(1.dp, posColors.warning.copy(alpha = 0.25f))
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isSw) "Utalipa (Madeni)" else "You'll Give", style = MaterialTheme.typography.labelMedium, color = posColors.warning, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, tint = posColors.warning, modifier = Modifier.size(16.dp))
                            }
                            Text(
                                displayMoney(payablesDue),
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = posColors.warning,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(if (isSw) "Kwa wasambazaji" else "Supplier payables", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                        }
                    }
                }

                // Current month sales + MoM growth comparison banner
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_month_sales_overview_card"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, posColors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (isSw) "Mauzo ya Mwezi Huu" else "Sales Overview (This Month)", style = MaterialTheme.typography.labelMedium, color = posColors.mutedText)
                            Text(displayMoney(metrics.monthSalesMinor), style = MaterialTheme.typography.titleLarge, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold)
                            Text(
                                (if (isSw) "Mwezi uliopita: " else "Prev month: ") + displayMoney(metrics.prevMonthSalesMinor),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = posColors.mutedText
                            )
                        }
                        if (momText.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (metrics.momGrowthPercent >= 0.0) posColors.successContainer else posColors.dangerContainer
                            ) {
                                Text(
                                    text = momText,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (metrics.momGrowthPercent >= 0.0) posColors.success else posColors.danger,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { TodayVsYesterdayCard(metrics = metrics, currency = currency, isSw = isSw) }

        item {
            Card(
                onClick = { onNavigateRoute("PULSE_STUDIO") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_pulse_studio_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeading(
                            if (isSw) "Studio ya Malengo & Ramani ya Mauzo" else "Goal Arcs & Weekly Pulse",
                            if (isSw) "Fuatilia malengo ya siku, break-even na saa za kilele" else "Track daily goals, break-even velocity & peak hours"
                        )
                        FilledTonalButton(
                            onClick = { onNavigateRoute("PULSE_STUDIO") },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_open_pulse_studio_button")
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Fungua" else "Pulse")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RadialGoalArcGauge(
                            progress = pulse.dailyProgress,
                            title = if (isSw) "Leo" else "Today",
                            currentFormatted = MoneyFormatter.format(pulse.todaySalesMinor, currency),
                            goalFormatted = MoneyFormatter.format(pulse.dailyGoalMinor, currency),
                            accentStart = MaterialTheme.colorScheme.primary,
                            accentEnd = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        RadialGoalArcGauge(
                            progress = pulse.breakEvenRatio,
                            title = if (isSw) "Break-Even" else "Break-Even",
                            currentFormatted = MoneyFormatter.format(pulse.monthGrossProfitMinor, currency),
                            goalFormatted = MoneyFormatter.format(pulse.monthExpensesMinor.coerceAtLeast(1L), currency),
                            accentStart = if (pulse.isBreakEvenReached) posColors.success else posColors.warning,
                            accentEnd = posColors.accentBlue,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val treasuryQuick = remember(
                        state.products,
                        state.sales,
                        state.purchases,
                        state.expenses,
                        state.customers,
                        state.suppliers,
                        suiteState.bankAccounts,
                        suiteState.chequeEntries,
                        suiteState.loanAccounts,
                        state.payments,
                        state.openCashSession,
                        state.trialBalance,
                        state.balanceSheet
                    ) {
                        TreasuryAndRunwayEngine.compute(
                            products = state.products,
                            sales = state.sales,
                            purchases = state.purchases,
                            expenses = state.expenses,
                            customers = state.customers,
                            suppliers = state.suppliers,
                            bankAccounts = suiteState.bankAccounts,
                            cheques = suiteState.chequeEntries,
                            loans = suiteState.loanAccounts,
                            payments = state.payments,
                            openCashSession = state.openCashSession,
                            trialBalance = state.trialBalance,
                            balanceSheet = state.balanceSheet,
                            timezoneId = state.activeBusiness?.timezone ?: "Africa/Dar_es_Salaam"
                        )
                    }
                    Surface(
                        onClick = { onNavigateRoute("TREASURY") },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        modifier = Modifier.fillMaxWidth().testTag("dashboard_treasury_runway_banner")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.Payments, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(
                                        if (isSw) "Hazina, Runway 30d & Kodi (VAT)" else "Treasury 30d Runway & Audit",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        (if (isSw) "Runway: " else "Runway: ") +
                                            (if (treasuryQuick.runwayDays >= 999) "30d+" else "${treasuryQuick.runwayDays}d") +
                                            " · " +
                                            (if (isSw) "Mtaji uliolala: " else "Idle stock: ") +
                                            MoneyFormatter.format(treasuryQuick.totalDeadStockCapitalMinor, currency),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = posColors.mutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                if (isSw) "Fungua →" else "Open →",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
        }

        if (activeWidgetPrefs.showQuickActions) {
        item {
            val lipaSet = state.activeBusiness?.lipaNumber?.isNotBlank() == true
            val vaultCount = suiteState.vaultGoals.size
            val pendingMobileCount = state.payments.count {
                (it.status == "PENDING_VERIFICATION" || it.status == "RECONCILIATION_REQUIRED")
            }
            Card(
                onClick = { onNavigateRoute("MPESA_HUB") },
                modifier = Modifier.fillMaxWidth().testTag("dashboard_mpesa_hub_card"),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.success.copy(alpha = 0.35f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeading(
                            if (isSw) "M-Pesa Biashara & Lipa Namba" else "M-Pesa Business & Lipa Namba",
                            if (lipaSet) {
                                if (isSw) "Lipa: ${state.activeBusiness?.lipaNumber} · Vibubu $vaultCount" else "Till ${state.activeBusiness?.lipaNumber} · $vaultCount vault(s)"
                            } else {
                                if (isSw) "Weka Lipa Namba QR, Kibubu cha Kodi & Hakiki SMS" else "Lipa QR counter display, SMS match & tax vaults"
                            }
                        )
                        FilledTonalButton(
                            onClick = { onNavigateRoute("MPESA_HUB") },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("dashboard_open_mpesa_hub_button")
                        ) {
                            Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSw) "Fungua" else "Hub")
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 4
                    ) {
                        QuickActionTile(
                            label = if (isSw) "Lipa QR" else "Lipa QR",
                            icon = Icons.Filled.QrCode2,
                            highlighted = true,
                            onClick = { onNavigateRoute("MPESA_HUB") },
                            modifier = Modifier.weight(1f).testTag("dashboard_mpesa_qr_tile")
                        )
                        QuickActionTile(
                            label = if (isSw) "Hakiki SMS" else "Verify SMS",
                            icon = Icons.Filled.Sms,
                            badge = pendingMobileCount,
                            onClick = { onNavigateRoute("MPESA_HUB") },
                            modifier = Modifier.weight(1f).testTag("dashboard_mpesa_sms_tile")
                        )
                        QuickActionTile(
                            label = if (isSw) "Kibubu" else "Vaults",
                            icon = Icons.Filled.Savings,
                            badge = vaultCount,
                            onClick = { onNavigateRoute("MPESA_HUB") },
                            modifier = Modifier.weight(1f).testTag("dashboard_mpesa_vault_tile")
                        )
                        QuickActionTile(
                            label = if (isSw) "Lipa Msamb." else "Pay Supplier",
                            icon = Icons.Filled.SwapHoriz,
                            onClick = { onNavigateRoute("FINANCE:PAYMENT_OUT") },
                            modifier = Modifier.weight(1f).testTag("dashboard_mpesa_pay_supplier_tile")
                        )
                    }
                }
            }
        }
        }

        if (activeWidgetPrefs.showBiHighlights) {
            item { WeekOverWeekCard(metrics = metrics, currency = currency, isSw = isSw) }

            item { SmartInsightsCard(metrics = metrics, currency = currency, isSw = isSw) }
        }

        if (activeWidgetPrefs.showQuickActions) {
        item {
            val totalExp = metrics.monthExpensesTotalMinor
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_month_expenses_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionHeading(
                            if (isSw) "Matumizi ya Mwezi Huu" else "Expenses This Month",
                            if (isSw) "Mgawanyo kwa makundi" else "Category breakdown"
                        )
                        Text(MoneyFormatter.format(totalExp, currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = posColors.warning)
                    }
                    if (metrics.monthExpensesByCategory.isEmpty()) {
                        EmptyState(
                            if (isSw) "Hakuna matumizi mwezi huu" else "No expenses recorded this month",
                            if (isSw) "Matumizi yatakayoingizwa yataonekana hapa kwa makundi." else "Expenses entered will summarize by category here."
                        )
                    } else {
                        metrics.monthExpensesByCategory.take(5).forEach { (cat, amt) ->
                            val frac = if (totalExp > 0L) (amt.toFloat() / totalExp.toFloat()).coerceIn(0f, 1f) else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(cat, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${(frac * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                    Text(MoneyFormatter.format(amt, currency), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                                androidx.compose.material3.LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = posColors.warning,
                                    trackColor = posColors.warningContainer
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = { onNavigateRoute("FINANCE:EXPENSES") },
                        modifier = Modifier.testTag("dashboard_open_expenses_button")
                    ) {
                        Text(if (isSw) "Fungua matumizi" else "Manage expenses")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_most_used_reports_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading(
                        if (isSw) "Ripoti Zinazotumika Zaidi" else "Most Used Reports",
                        if (isSw) "Fungua muhtasari wa fedha moja kwa moja" else "Quick jump to Sales, Purchases, Balance Sheet & P&L"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:SALE_SUMMARY") },
                            modifier = Modifier.testTag("dashboard_report_sales")
                        ) { Text(if (isSw) "Ripoti ya Mauzo" else "Sales Report") }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:PURCHASE_SUMMARY") },
                            modifier = Modifier.testTag("dashboard_report_purchases")
                        ) { Text(if (isSw) "Ripoti ya Manunuzi" else "Purchase Report") }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:BALANCE_SHEET") },
                            modifier = Modifier.testTag("dashboard_report_balance_sheet")
                        ) { Text(if (isSw) "Mizania" else "Balance Sheet") }
                        FilledTonalButton(
                            onClick = { onNavigateRoute("REPORTS:PROFIT_AND_LOSS") },
                            modifier = Modifier.testTag("dashboard_report_pnl")
                        ) { Text(if (isSw) "Faida na Hasara" else "Profit & Loss") }
                    }
                }
            }
        }

        item {
            val pendingCheques = suiteState.chequeEntries.count { it.status == "PENDING" }
            val pendingOrders = suiteState.storeOrders.count { it.status in setOf("NEW", "CONFIRMED", "PACKING") }
            val totalAlertCount = metrics.lowStockProducts.size + metrics.outOfStockProducts.size
            Card(
                modifier = Modifier.fillMaxWidth().testTag("dashboard_business_pulse_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading(
                        if (isSw) "Moduli za Haraka" else "Business Pulse & Quick Modules",
                        if (isSw) "Hundi $pendingCheques zinasubiri · oda $pendingOrders za mtandaoni" else "$pendingCheques pending cheques · $pendingOrders online orders"
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        maxItemsInEachRow = 3
                    ) {
                        QuickActionTile(
                            label = if (isSw) "Mauzo mapya" else "New sale",
                            icon = Icons.Filled.Add,
                            highlighted = true,
                            onClick = onNavigateToPos,
                            modifier = Modifier.weight(1f).testTag("dashboard_quick_new_sale")
                        )
                        QuickActionTile(
                            label = if (isSw) "Oda & Ankara" else "Bills & Orders",
                            icon = Icons.Filled.Description,
                            onClick = { onNavigateRoute("DOCUMENTS") },
                            modifier = Modifier.weight(1f).testTag("dashboard_quick_docs")
                        )
                        QuickActionTile(
                            label = if (isSw) "Duka la Mtandaoni" else "Online Store",
                            icon = Icons.Filled.Storefront,
                            badge = pendingOrders,
                            onClick = { onNavigateRoute("ONLINE_STORE") },
                            modifier = Modifier.weight(1f).testTag("dashboard_quick_store")
                        )
                        QuickActionTile(
                            label = if (isSw) "Oda za huduma" else "Service Orders",
                            icon = Icons.Filled.Build,
                            onClick = { onNavigateRoute("SERVICE_ORDERS") },
                            modifier = Modifier.weight(1f).testTag("dashboard_quick_service_orders")
                        )
                        QuickActionTile(
                            label = if (isSw) "Muundo wa Ankara" else "Invoice Themes",
                            icon = Icons.Filled.Palette,
                            onClick = { onNavigateRoute("INVOICE_TEMPLATES") },
                            modifier = Modifier.weight(1f).testTag("dashboard_quick_templates")
                        )
                        QuickActionTile(
                            label = if (isSw) "Stoo" else "Inventory",
                            icon = Icons.Filled.Inventory2,
                            badge = totalAlertCount,
                            onClick = onNavigateToInventory,
                            modifier = Modifier.weight(1f).testTag("dashboard_quick_inventory")
                        )
                    }
                }
            }
        }
        }

        if (activeWidgetPrefs.showBiHighlights) {
            item {
                DailySalesTrend30DayCard(
                    thirtyDayPoints = metrics.thirtyDayTrend.ifEmpty { metrics.sevenDayTrend },
                    sevenDayPoints = metrics.sevenDayTrend,
                    currency = currency,
                    isSw = state.language == "sw"
                )
            }

            item { PeakHoursCard(metrics = metrics, currency = currency, isSw = isSw) }

            item { PaymentMixCard(metrics = metrics, isSw = isSw) }

            item { TopCustomersCard(metrics = metrics, currency = currency, isSw = isSw) }

            item { SlowMovingStockCard(metrics = metrics, currency = currency, isSw = isSw) }
        }

        if (activeWidgetPrefs.showAlertsAndTasks) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionHeading(strings.lowStockAlerts, if (isSw) "Bidhaa zinazohitaji uangalizi" else "Items that need attention")
                        OutlinedButton(onClick = onNavigateToInventory) { Text(if (isSw) "Angalia stoo" else "View stock") }
                    }
                    val alerts = (metrics.outOfStockProducts + metrics.lowStockProducts).take(6)
                    if (alerts.isEmpty()) {
                        EmptyState(
                            if (isSw) "Viwango vya stoo ni salama" else "Stock levels look healthy",
                            if (isSw) "Hakuna bidhaa iliyo chini ya kiwango cha chini." else "No products are currently below their configured minimum."
                        )
                    } else {
                        alerts.forEachIndexed { index, prod ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = if (prod.stockQty <= 0) posColors.dangerContainer else posColors.warningContainer, modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Inventory2, contentDescription = null, tint = if (prod.stockQty <= 0) posColors.danger else posColors.warning)
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(prod.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("SKU ${prod.sku}  ·  ${if (isSw) "Kiwango cha chini" else "Minimum"} ${prod.minStockLevel}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${prod.stockQty} ${prod.unit}", style = MaterialTheme.typography.labelLarge, color = if (prod.stockQty <= 0) posColors.danger else posColors.warning)
                                    Text(
                                        if (prod.stockQty <= 0) {
                                            if (isSw) "IMEISHA" else "OUT OF STOCK"
                                        } else {
                                            if (isSw) "INAKARIBIA KUISHA" else "LOW STOCK"
                                        },
                                        style = MaterialTheme.typography.labelSmall, color = posColors.mutedText)
                                }
                            }
                            if (index != alerts.lastIndex) HorizontalDivider(color = posColors.border)
                        }
                    }
                }
            }
        }
        }

        if (activeWidgetPrefs.showBiHighlights) {
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val columns = if (maxWidth >= 720.dp) 2 else 1
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    maxItemsInEachRow = columns
                ) {
                    DataListCard(
                        title = if (isSw) "Bidhaa zinazouzwa zaidi" else "Best-selling products",
                        subtitle = if (isSw) "Kwa mpangilio wa mauzo" else "Ranked by recorded sales",
                        modifier = Modifier.weight(1f),
                        empty = "Complete sales to see product rankings."
                    ) {
                        if (metrics.topProducts.isEmpty()) {
                            EmptyState(
                                if (isSw) "Bado hakuna orodha" else "No product rankings yet",
                                if (isSw) "Mauzo yatakayorekodiwa yataunda orodha hii." else "Recorded sales will build this list."
                            )
                        }
                        val topProducts = metrics.topProducts.take(5)
                        val maxRevenue = topProducts.maxOfOrNull { it.revenueMinor }?.coerceAtLeast(1L) ?: 1L
                        topProducts.forEachIndexed { index, product ->
                            RankedRow(
                                rank = index + 1,
                                label = product.name,
                                detail = "${product.qtySold} ${if (isSw) "zimeuzwa" else "sold"}",
                                value = MoneyFormatter.format(product.revenueMinor, currency),
                                fraction = (product.revenueMinor.toFloat() / maxRevenue.toFloat()).coerceIn(0f, 1f)
                            )
                        }
                    }
                    DataListCard(
                        title = if (isSw) "Utendaji wa matawi" else "Branch performance",
                        subtitle = if (isSw) "Mauzo kwa kila tawi" else "Sales by active branch",
                        modifier = Modifier.weight(1f),
                        empty = "Branch activity will appear when recorded."
                    ) {
                        if (metrics.branchPerformance.isEmpty()) {
                            EmptyState(
                                if (isSw) "Hakuna shughuli za tawi bado" else "No branch activity yet",
                                if (isSw) "Mauzo ya matawi yataonekana hapa." else "Recorded branch sales will appear here."
                            )
                        }
                        val branches = metrics.branchPerformance.take(5)
                        val maxSales = branches.maxOfOrNull { it.salesMinor }?.coerceAtLeast(1L) ?: 1L
                        branches.forEachIndexed { index, branch ->
                            RankedRow(
                                rank = index + 1,
                                label = branch.branchName,
                                detail = "${branch.txCount} ${if (isSw) "miamala" else "transactions"}",
                                value = MoneyFormatter.format(branch.salesMinor, currency),
                                fraction = (branch.salesMinor.toFloat() / maxSales.toFloat()).coerceIn(0f, 1f)
                            )
                        }
                    }
                }
            }
        }
        }

        if (activeWidgetPrefs.showAlertsAndTasks) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = androidx.compose.foundation.BorderStroke(1.dp, posColors.border)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading(
                        if (isSw) "Miamala ya hivi karibuni" else "Recent transactions",
                        if (isSw) "Shughuli za mwisho zilizokamilika" else "Latest completed activity"
                    )
                    val recent = state.sales.take(6)
                    if (recent.isEmpty()) {
                        EmptyState(
                            if (isSw) "Hakuna miamala bado" else "No transactions yet",
                            if (isSw) "Mauzo yaliyokamilika yataonekana hapa." else "Completed sales will appear here."
                        )
                    } else {
                        recent.forEachIndexed { index, sale ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(38.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = posColors.accentBlue)
                                    }
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(sale.receiptNumber, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${sale.customerName}  ·  ${sale.paymentSummary}", style = MaterialTheme.typography.labelSmall, color = posColors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(MoneyFormatter.format(sale.totalMinor, currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    androidx.compose.material3.TextButton(onClick = { onViewReceipt(sale) }) { Text(if (isSw) "Risiti" else "Receipt") }
                                }
                            }
                            if (index != recent.lastIndex) HorizontalDivider(color = posColors.border)
                        }
                    }
                }
            }
        }
        }
    }
    }

    if (showCustomizeDashboardDialog) {
        var draftPulse by remember(activeWidgetPrefs) { mutableStateOf(activeWidgetPrefs.showFinancialPulse) }
        var draftSync by remember(activeWidgetPrefs) { mutableStateOf(activeWidgetPrefs.showSyncAndBackupHealth) }
        var draftAlerts by remember(activeWidgetPrefs) { mutableStateOf(activeWidgetPrefs.showAlertsAndTasks) }
        var draftBi by remember(activeWidgetPrefs) { mutableStateOf(activeWidgetPrefs.showBiHighlights) }
        var draftQuick by remember(activeWidgetPrefs) { mutableStateOf(activeWidgetPrefs.showQuickActions) }
        AlertDialog(
            onDismissRequest = { showCustomizeDashboardDialog = false },
            title = { Text(if (isSw) "Panga Wijeti za Dashibodi" else "Customize Dashboard Widgets") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DashboardWidgetToggleRow(
                        label = if (isSw) "Muhtasari wa Fedha & Malengo" else "Financial Pulse, KPIs & Treasury",
                        checked = draftPulse,
                        onCheckedChange = { draftPulse = it },
                        testTag = "widget_toggle_financial_pulse"
                    )
                    DashboardWidgetToggleRow(
                        label = if (isSw) "Afya ya Sync & Chelezo" else "Sync 2.0 & Backup Health",
                        checked = draftSync,
                        onCheckedChange = { draftSync = it },
                        testTag = "widget_toggle_sync_backup"
                    )
                    DashboardWidgetToggleRow(
                        label = if (isSw) "Arifa, Stoo Chini & Miamala" else "Alerts, Low Stock & Recent Sales",
                        checked = draftAlerts,
                        onCheckedChange = { draftAlerts = it },
                        testTag = "widget_toggle_alerts_tasks"
                    )
                    DashboardWidgetToggleRow(
                        label = if (isSw) "Uchambuzi wa BI & Mienendo" else "BI Trends, Peak Hours & Rankings",
                        checked = draftBi,
                        onCheckedChange = { draftBi = it },
                        testTag = "widget_toggle_bi_highlights"
                    )
                    DashboardWidgetToggleRow(
                        label = if (isSw) "Njia za Haraka, M-Pesa & Ripoti" else "Quick Modules, M-Pesa & Reports",
                        checked = draftQuick,
                        onCheckedChange = { draftQuick = it },
                        testTag = "widget_toggle_quick_actions"
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val updated = activeWidgetPrefs.copy(
                            showFinancialPulse = draftPulse,
                            showSyncAndBackupHealth = draftSync,
                            showAlertsAndTasks = draftAlerts,
                            showBiHighlights = draftBi,
                            showQuickActions = draftQuick
                        )
                        localPrefsOverride = updated
                        onUpdateDashboardWidgets?.invoke(updated)
                        showCustomizeDashboardDialog = false
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("save_dashboard_widgets_button")
                ) { Text(if (isSw) "Hifadhi" else "Save Layout") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCustomizeDashboardDialog = false },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) { Text(if (isSw) "Funga" else "Cancel") }
            }
        )
    }
}



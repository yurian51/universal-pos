package space.altavox.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Product
import space.altavox.domain.finance.MoneyFormatter
import space.altavox.domain.model.Sale
import space.altavox.ui.components.SyncStatusBar
import space.altavox.ui.components.SyncStatusKind
import space.altavox.ui.components.resolveSyncStatus
import space.altavox.ui.screens.DashboardScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncStatusAndDashboardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `resolveSyncStatus accurately maps offline syncing error pending and synced states`() {
        val syncing = resolveSyncStatus(
            hasInternet = true,
            isOfflineMode = false,
            isSyncing = true,
            pendingCount = 3
        )
        assertEquals(SyncStatusKind.SYNCING, syncing.kind)
        assertEquals("Syncing", syncing.title)

        val offline = resolveSyncStatus(
            hasInternet = false,
            isOfflineMode = false,
            isSyncing = false,
            pendingCount = 2
        )
        assertEquals(SyncStatusKind.OFFLINE, offline.kind)
        assertEquals("Offline", offline.title)
        assertEquals(2, offline.pendingCount)

        val offlineManual = resolveSyncStatus(
            hasInternet = true,
            isOfflineMode = true,
            isSyncing = false,
            pendingCount = 1
        )
        assertEquals(SyncStatusKind.OFFLINE, offlineManual.kind)
        assertEquals("Offline Mode", offlineManual.title)
        assertEquals("Go Online", offlineManual.actionLabel)

        val error = resolveSyncStatus(
            hasInternet = true,
            isOfflineMode = false,
            isSyncing = false,
            pendingCount = 1,
            syncErrorMessage = "Stock mismatch on SKU-01"
        )
        assertEquals(SyncStatusKind.ERROR, error.kind)
        assertEquals("Retry", error.actionLabel)

        val pending = resolveSyncStatus(
            hasInternet = true,
            isOfflineMode = false,
            isSyncing = false,
            pendingCount = 4
        )
        assertEquals(SyncStatusKind.PENDING_QUEUE, pending.kind)
        assertEquals("Sync Now", pending.actionLabel)

        val synced = resolveSyncStatus(
            hasInternet = true,
            isOfflineMode = false,
            isSyncing = false,
            pendingCount = 0,
            lastSyncEpochMs = 1_700_000_000_000L
        )
        assertEquals(SyncStatusKind.SYNCED, synced.kind)
        assertEquals("Synced", synced.title)
    }

    @Test
    fun `SyncStatusBar displays label and triggers action click`() {
        var actionClicks = 0
        composeRule.setContent {
            MaterialTheme {
                SyncStatusBar(
                    hasInternet = true,
                    isOfflineMode = false,
                    isSyncing = false,
                    pendingCount = 2,
                    onBarClick = {},
                    onActionClick = { actionClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sync_status_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_status_label", useUnmergedTree = true).assertTextEquals("Sync Needed")
        composeRule.onNodeWithTag("sync_status_action_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, actionClicks)
    }

    @Test
    fun `DashboardScreen always shows Daily Sales Total Transactions Low Stock Alerts and Firestore refresh`() {
        var refreshTapped = false
        var navigatedRoute = ""
        val lowProd = Product(id = "p1", name = "Paper Ream", stockQty = 2L, minStockLevel = 5L, isActive = true)
        val outProd = Product(id = "p2", name = "Toner", stockQty = 0L, minStockLevel = 3L, isActive = true)
        val state = PosUiState(
            activeBusiness = Business(id = "b1", name = "Mwanza Stationery", currency = "TZS"),
            activeBranch = Branch(id = "br1", name = "Main"),
            dashboard = DashboardMetrics(
                todaySalesMinor = 125_000L,
                transactionCount = 14,
                todayTransactionCount = 3,
                lowStockProducts = listOf(lowProd),
                outOfStockProducts = listOf(outProd)
            ),
            sales = listOf(
                Sale(id = "s1", receiptNumber = "INV-101", customerName = "Walk-in", totalMinor = 50_000L)
            )
        )

        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    state = state,
                    hasInternet = true,
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onViewReceipt = {},
                    onNavigateRoute = { navigatedRoute = it },
                    onRefreshDashboard = { refreshTapped = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_refresh_firestore_button"))
        composeRule.onNodeWithTag("dashboard_refresh_firestore_button").assertIsDisplayed().performClick()
        assertTrue(refreshTapped)
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_core_overview_grid"))
        composeRule.onNodeWithTag("dashboard_core_overview_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_kpi_daily_sales").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_kpi_total_transactions").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_kpi_low_stock_alerts").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_open_expenses_button"))
        composeRule.onNodeWithTag("dashboard_open_expenses_button").performClick()
        assertEquals("FINANCE:EXPENSES", navigatedRoute)
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_quick_service_orders"))
        composeRule.onNodeWithTag("dashboard_quick_service_orders").performClick()
        assertEquals("SERVICE_ORDERS", navigatedRoute)
    }

    @Test
    fun `peak hours chart exposes hourly sales to screen readers in English`() {
        val salesByHour = List(24) { hour -> if (hour == 9) 35_000L else 0L }
        val state = PosUiState(
            dashboard = DashboardMetrics(hourlySalesToday = salesByHour, peakHourToday = 9)
        )

        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    state = state,
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onViewReceipt = {}
                )
            }
        }

        val expectedAmount = MoneyFormatter.format(35_000L, "TZS")
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_peak_hours_card"))
        composeRule.onNodeWithTag("dashboard_peak_hours_chart")
            .assertContentDescriptionEquals("Sales by hour. 09:00: $expectedAmount. Peak hour: 09:00")
    }

    @Test
    fun `peak hours chart exposes hourly values in Swahili`() {
        val salesByHour = List(24) { hour -> if (hour == 9) 1_000L else 0L }
        val state = PosUiState(
            language = "sw",
            dashboard = DashboardMetrics(hourlySalesToday = salesByHour, peakHourToday = 9)
        )

        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    state = state,
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onViewReceipt = {}
                )
            }
        }

        val expectedAmount = MoneyFormatter.format(1_000L, "TZS")
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_peak_hours_card"))
        composeRule.onNodeWithTag("dashboard_peak_hours_chart")
            .assertContentDescriptionEquals("Mauzo kwa saa. 09:00: $expectedAmount. Saa yenye mauzo mengi: 09:00")
    }

    @Test
    fun `peak hours chart exposes Swahili empty state and ignores invalid peak index`() {
        val state = PosUiState(
            language = "sw",
            dashboard = DashboardMetrics(peakHourToday = 99)
        )

        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    state = state,
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onViewReceipt = {}
                )
            }
        }

        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_peak_hours_card"))
        composeRule.onNodeWithTag("dashboard_peak_hours_chart")
            .assertContentDescriptionEquals("Mauzo kwa saa. Hakuna mauzo yaliyorekodiwa.")
        composeRule.onNodeWithText("Hakuna mauzo yaliyorekodiwa leo")
            .assertIsDisplayed()
    }

    @Test
    fun `DashboardScreen disables Firestore refresh button while refreshing`() {
        val state = PosUiState(
            activeBusiness = Business(id = "b1", name = "Mwanza Stationery", currency = "TZS"),
            isDashboardRefreshing = true
        )
        composeRule.setContent {
            MaterialTheme {
                DashboardScreen(
                    state = state,
                    hasInternet = true,
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onViewReceipt = {},
                    onRefreshDashboard = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_refresh_firestore_button").assertIsNotEnabled()
    }
}

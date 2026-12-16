package space.altavox.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.content.ContextCompat
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import space.altavox.R
import space.altavox.data.local.AppDatabase
import space.altavox.data.local.CachedProductEntity
import space.altavox.data.local.OfflineSaleQueueEntity
import space.altavox.data.local.OfflineSyncStates
import space.altavox.data.local.ParkedCartEntity
import space.altavox.data.local.Product
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.model.Branch
import space.altavox.domain.model.Business
import space.altavox.domain.model.Sale
import space.altavox.ui.auth.AppCheckCoordinator
import space.altavox.ui.auth.AuthScreenContent
import space.altavox.ui.auth.AuthUiState
import space.altavox.ui.auth.AuthUiStatus
import space.altavox.ui.auth.resolveFirebaseAuthErrorMessage
import space.altavox.ui.components.UniversalPosLaunchSplash
import space.altavox.ui.components.WorkspaceLoadingScreen as PrimaryWorkspaceLoadingScreen
import space.altavox.ui.screens.DashboardScreen
import space.altavox.ui.screens.WorkspaceLoadingScreen
import space.altavox.ui.theme.UniversalPosTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class StartupAndAppDatabaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appDatabase_opensCleanlyAndSupportsCoreDaoRoundTrips() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.productDao().insert(
                Product(name = "A4 Ream", sku = "SKU-A4", price = 14_500.0, barcode = "6201001", stockQuantity = 12)
            )
            assertEquals(1, db.productDao().observeAll().first().size)

            db.productCacheDao().upsertAll(
                listOf(
                    CachedProductEntity(
                        id = "prod_1",
                        businessId = "biz_1",
                        branchId = "br_1",
                        name = "A4 Colour Copy",
                        sku = "SRV-01",
                        barcode = "88001",
                        category = "Printing",
                        brand = "Altavox",
                        variantName = "A4",
                        unit = "Copy",
                        purchasePriceMinor = 100L,
                        sellingPriceMinor = 500L,
                        wholesalePriceMinor = 400L,
                        taxRateBps = 1800L,
                        stockQty = 100L,
                        minStockLevel = 5L,
                        batchNumber = "",
                        expiryDateIso = "",
                        isActive = true
                    )
                )
            )
            assertEquals(1, db.productCacheDao().observeProducts("biz_1").first().size)

            db.offlineSaleQueueDao().upsert(
                OfflineSaleQueueEntity(
                    localId = "loc_1",
                    businessId = "biz_1",
                    branchId = "br_1",
                    receiptNumber = "OFF-001",
                    idempotencyKey = "idem_1",
                    cashierUid = "uid_1",
                    cashierName = "Cashier",
                    customerId = "",
                    customerName = "Walk-in",
                    subtotalMinor = 500L,
                    discountMinor = 0L,
                    taxMinor = 0L,
                    totalMinor = 500L,
                    paidMinor = 500L,
                    balanceMinor = 0L,
                    costOfGoodsMinor = 100L,
                    paymentSummary = "CASH",
                    itemsJson = "[]",
                    paymentsJson = "[]",
                    syncStatus = OfflineSyncStates.QUEUED
                )
            )
            assertEquals(1, db.offlineSaleQueueDao().getPendingItems("biz_1").size)

            db.parkedCartDao().upsert(
                ParkedCartEntity(
                    localId = "park_1",
                    businessId = "biz_1",
                    branchId = "br_1",
                    customerId = "",
                    customerName = "Walk-in",
                    discountMinor = 0L,
                    discountPercent = 0,
                    itemsJson = "[]",
                    note = "Table 1"
                )
            )
            assertEquals(1, db.parkedCartDao().observeParkedCarts("biz_1").first().size)

            db.serviceOrderDao().upsert(
                ServiceOrderEntity(
                    id = "so_1",
                    businessId = "biz_1",
                    branchId = "br_1",
                    orderNumber = "SO-001",
                    customerId = "",
                    customerName = "Amina",
                    customerPhone = "+255700000001",
                    serviceProductId = "prod_1",
                    serviceName = "Binding",
                    serviceCategory = "Binding",
                    quantity = 2L,
                    unit = "Book",
                    paperSize = "A4",
                    paperType = "80gsm",
                    printSides = "Single-sided",
                    colourMode = "Color",
                    pageCount = 20L,
                    copyCount = 2L,
                    finishingJson = "[]",
                    eventDateIso = "",
                    dueDateIso = "2026-12-01",
                    designNotes = "",
                    customerInstructions = "",
                    quotedAmountMinor = 10_000L,
                    depositAmountMinor = 5_000L,
                    balanceAmountMinor = 5_000L,
                    status = "RECEIVED",
                    statusNote = "",
                    createdEpochMs = 1_000L,
                    updatedEpochMs = 1_000L
                )
            )
            assertEquals(1, db.serviceOrderDao().observeForBusiness("biz_1").first().size)

            val firstSeq = db.documentSequenceDao().allocateNext("biz_1", "br_1", "SALE", "2026-27", "INV")
            val secondSeq = db.documentSequenceDao().allocateNext("biz_1", "br_1", "SALE", "2026-27", "INV")
            assertEquals(1L, firstSeq)
            assertEquals(2L, secondSeq)
        } finally {
            db.close()
        }
    }

    @Test
    fun authScreenContent_displaysGoogleSignInAndSurfacesErrorBannerOnFailure() {
        var signInClicks = 0
        val errorText = "Google Sign-In was cancelled or blocked by Google Play Services."
        composeRule.setContent {
            UniversalPosTheme {
                AuthScreenContent(
                    authState = AuthUiState(
                        status = AuthUiStatus.Unauthenticated,
                        isLoading = false,
                        errorMessage = errorText
                    ),
                    onGoogleSignIn = { signInClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("auth_error_banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText(errorText).assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertTrue(signInClicks == 1)
    }

    @Test
    fun authScreenContent_exposesGoogleSignInExclusively() {
        composeRule.setContent {
            UniversalPosTheme {
                AuthScreenContent(
                    authState = AuthUiState(status = AuthUiStatus.Unauthenticated),
                    onGoogleSignIn = {}
                )
            }
        }

        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Sign in with Google").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("Universal POS").get(1).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Developed by Altavox Tech").performScrollTo().assertIsDisplayed()

        listOf(
            "auth_method_email",
            "auth_method_phone",
            "auth_tab_sign_in",
            "auth_tab_sign_up",
            "auth_email_input",
            "auth_password_input",
            "auth_confirm_password_input",
            "email_password_auth_button",
            "auth_forgot_password",
            "auth_phone_input",
            "auth_phone_otp_input",
            "auth_phone_send_code_button",
            "auth_phone_verify_button",
            "provider_sign_in_github",
            "provider_sign_in_facebook",
            "provider_sign_in_microsoft",
            "provider_sign_in_apple",
            "provider_sign_in_twitter",
            "oauth_handler_toggle"
        ).forEach { removedTag ->
            composeRule.onAllNodes(hasTestTag(removedTag)).assertCountEquals(0)
        }
    }

    @Test
    fun authScreenContent_showsBrandedIdentityProgressDuringGoogleSignIn() {
        composeRule.setContent {
            UniversalPosTheme {
                AuthScreenContent(
                    authState = AuthUiState(
                        status = AuthUiStatus.SigningIn,
                        isLoading = true
                    ),
                    onGoogleSignIn = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("VERIFYING IDENTITY")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Please wait...").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo()
        composeRule.onNodeWithTag("google_sign_in_progress_indicator", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun dashboardScreen_rendersAt360dpWithoutErrors() {
        val state = PosUiState(
            isBootstrapping = false,
            activeBusiness = Business(id = "biz_1", name = "Kariakoo Stationery", currency = "TZS"),
            activeBranch = Branch(id = "br_1", name = "HQ-01"),
            dashboard = DashboardMetrics(
                todaySalesMinor = 45_000L,
                transactionCount = 5,
                todayTransactionCount = 2
            ),
            sales = listOf(
                Sale(id = "s1", receiptNumber = "INV-001", customerName = "Walk-in", totalMinor = 45_000L)
            )
        )
        composeRule.setContent {
            UniversalPosTheme {
                DashboardScreen(
                    state = state,
                    hasInternet = true,
                    onNavigateToPos = {},
                    onNavigateToInventory = {},
                    onViewReceipt = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_lazy_list")
            .performScrollToNode(hasTestTag("dashboard_core_overview_grid"))
        composeRule.onNodeWithTag("dashboard_core_overview_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_kpi_daily_sales").assertIsDisplayed()
    }

    @Test
    fun authErrors_mapGoogleSignInCodesWithoutOAuthHandlerUrl() {
        val blockedMsg = resolveFirebaseAuthErrorMessage(
            IllegalStateException("ERROR_APP_NOT_AUTHORIZED"),
            "Google"
        )
        assertTrue(blockedMsg.contains("SHA-1/SHA-256"))

        val networkMsg = resolveFirebaseAuthErrorMessage(
            IllegalStateException("Network issue").let { it },
            "Google"
        )
        assertTrue(networkMsg.isNotBlank())

        val disabledMsg = resolveFirebaseAuthErrorMessage(
            IllegalStateException("ERROR_OPERATION_NOT_ALLOWED"),
            "Google"
        )
        assertTrue(disabledMsg.contains("Sign-in method"))
        assertTrue(!disabledMsg.contains("firebaseapp.com/__/auth/handler"))
    }

    @Test
    fun workspaceLoadingScreen_andAppCheckCoordinator_renderAndCompleteCleanly() {
        runBlocking {
            AppCheckCoordinator.awaitAppCheckReady()
        }
        composeRule.setContent {
            UniversalPosTheme {
                WorkspaceLoadingScreen(isSwahili = false, isSavingSetup = false)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_loading_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_loading_brand_logo").assertIsDisplayed()
        composeRule.onAllNodesWithText("UP").assertCountEquals(0)
    }

    @Test
    fun primaryWorkspaceLoadingScreen_displaysBrandLogoWithoutMonogram() {
        composeRule.setContent {
            UniversalPosTheme {
                PrimaryWorkspaceLoadingScreen(isSwahili = true, isSavingSetup = false)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("workspace_loading_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("workspace_loading_brand_logo").assertIsDisplayed()
        composeRule.onAllNodesWithText("UP").assertCountEquals(0)
    }

    @Test
    fun brandIdentityResources_andLaunchSplash_areConfiguredCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Universal POS", context.getString(R.string.app_name))
        assertTrue(
            context.resources.getIdentifier("Theme.UniversalPos.Splash", "style", context.packageName) != 0
        )

        listOf(
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_background,
            R.drawable.ic_launcher_monochrome,
            R.drawable.ic_universal_pos_flat,
            R.drawable.ic_universal_pos_monochrome,
            R.drawable.ic_splash_emblem,
            R.drawable.img_universal_pos_emblem_3d,
            R.drawable.img_universal_pos_icon_3d_fg,
            R.drawable.img_universal_pos_splash_bg,
            R.mipmap.ic_launcher,
            R.mipmap.ic_launcher_round
        ).forEach { resId ->
            assertNotNull("Expected drawable resource ${context.resources.getResourceName(resId)} to resolve", ContextCompat.getDrawable(context, resId))
        }

        listOf(R.font.montserrat, R.font.poppins).forEach { fontId ->
            val bytes = context.resources.openRawResource(fontId).use { it.readBytes() }
            assertTrue("Expected font resource ${context.resources.getResourceName(fontId)} to be non-empty", bytes.isNotEmpty())
        }

        composeRule.setContent {
            UniversalPosTheme {
                UniversalPosLaunchSplash(isSwahili = false)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("launch_loading_content").assertIsDisplayed()
        composeRule.onNodeWithTag("splash_brand_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("launch_loading_indicator").assertIsDisplayed()
    }
}

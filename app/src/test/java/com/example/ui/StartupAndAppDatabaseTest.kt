package com.example.ui

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.CachedProductEntity
import com.example.data.local.OfflineSaleQueueEntity
import com.example.data.local.OfflineSyncStates
import com.example.data.local.ParkedCartEntity
import com.example.data.local.Product
import com.example.data.local.ServiceOrderEntity
import com.example.domain.model.Branch
import com.example.domain.model.Business
import com.example.domain.model.Sale
import com.example.ui.auth.AuthScreenContent
import com.example.ui.auth.AuthLoadingMethod
import com.example.ui.auth.AuthUiState
import com.example.ui.auth.AuthUiStatus
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.UniversalPosTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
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
    fun authScreenContent_showsBrandedIdentityProgressDuringGoogleSignIn() {
        composeRule.setContent {
            UniversalPosTheme {
                AuthScreenContent(
                    authState = AuthUiState(
                        status = AuthUiStatus.SigningIn,
                        isLoading = true,
                        loadingMethod = AuthLoadingMethod.GOOGLE
                    ),
                    onGoogleSignIn = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("VERIFYING IDENTITY")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Signing in...").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_progress_indicator")
            .performScrollTo()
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
        composeRule.onNodeWithTag("dashboard_core_overview_grid").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_kpi_daily_sales").assertIsDisplayed()
    }
}

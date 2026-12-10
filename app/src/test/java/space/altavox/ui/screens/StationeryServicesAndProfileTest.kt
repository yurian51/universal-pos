package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import space.altavox.data.local.ServiceOrderEntity
import space.altavox.domain.engines.BusinessDnaEngine
import space.altavox.domain.model.Business
import space.altavox.domain.model.IndustryProfile
import space.altavox.domain.model.Product
import space.altavox.ui.PosUiState
import space.altavox.ui.components.BusinessLogoUtils
import space.altavox.ui.theme.UniversalPosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp")
class StationeryServicesAndProfileTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun businessDnaEngine_resolvesStationeryAndStationaryAliases() {
        assertEquals(
            IndustryProfile.STATIONERY_AND_SERVICES,
            BusinessDnaEngine.findMatchingProfile("Stationery & Services")
        )
        assertEquals(
            IndustryProfile.STATIONERY_AND_SERVICES,
            BusinessDnaEngine.findMatchingProfile("Stationary & Printing Services")
        )
        assertEquals(
            IndustryProfile.STATIONERY,
            BusinessDnaEngine.findMatchingProfile("Stationery & Bookshop")
        )
        val profiles = BusinessDnaEngine.activeProfiles(
            Business(id = "b1", name = "Kariakoo Print", businessType = "Stationary & Services")
        )
        assertTrue(BusinessDnaEngine.supportsStationeryAndServices(profiles))
    }

    @Test
    fun serviceOrdersScreen_showsEmptyCatalogButton_whenNoServicesExist() {
        var openedCatalog = false
        composeRule.setContent {
            UniversalPosTheme {
                ServiceOrdersScreen(
                    services = emptyList(),
                    orders = emptyList(),
                    currency = "TZS",
                    onCreateOrder = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onUpdateStatus = { _, _, _ -> },
                    onOpenServiceCatalog = { openedCatalog = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_orders_open_catalog_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertTrue(openedCatalog)
    }

    @Test
    fun serviceOrdersScreen_unitDropdownAllowsSelectingStationeryUnit() {
        val sampleService = Product(
            id = "srv_print",
            name = "A4 Colour Printing",
            category = "Printing",
            unit = "Page",
            itemType = "SERVICE",
            sellingPriceMinor = 500L,
            isActive = true
        )
        composeRule.setContent {
            UniversalPosTheme {
                ServiceOrdersScreen(
                    services = listOf(sampleService),
                    orders = emptyList(),
                    currency = "TZS",
                    onCreateOrder = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ -> },
                    onUpdateStatus = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("service_order_unit_dropdown")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copy").assertIsDisplayed()
    }

    @Test
    fun businessProfileScreen_supportsStationeryAndServicesChipAndSavesProfile() {
        var saved: Business? = null
        val state = PosUiState(
            activeBusiness = Business(
                id = "biz_stn",
                name = "Mlimani Stationery",
                businessType = "Trading",
                businessCategory = "Office supplies",
                tinNumber = "TIN-123",
                vatNumber = "VAT-456",
                phone = "+255700000001",
                secondaryPhone = "+255700000002",
                email = "hello@example.com",
                address = "Mbezi, Dar es Salaam",
                pincode = "14112",
                description = "Stationery and printing",
                showBusinessTypeOnInvoice = true,
                showBusinessCategoryOnInvoice = true,
                showSignatureOnInvoice = false
            )
        )
        composeRule.setContent {
            UniversalPosTheme {
                BusinessProfileScreen(
                    state = state,
                    onSaveBusiness = { business, onResult ->
                        saved = business
                        onResult(Result.success(Unit))
                    },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("business_profile_screen")
            .performScrollToNode(hasText("Stationery & Services"))
        composeRule.onNodeWithText("Stationery & Services")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("business_profile_screen")
            .performScrollToNode(hasTestTag("save_business_profile_button"))
        composeRule.onNodeWithTag("save_business_profile_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals("Mlimani Stationery", saved?.name)
        assertEquals("Stationery & Services", saved?.businessType)
        assertEquals("Office supplies", saved?.businessCategory)
        assertEquals("TIN-123", saved?.tinNumber)
        assertEquals("VAT-456", saved?.vatNumber)
        assertEquals("+255700000001", saved?.phone)
        assertEquals("+255700000002", saved?.secondaryPhone)
        assertEquals("hello@example.com", saved?.email)
        assertEquals("Mbezi, Dar es Salaam", saved?.address)
        assertEquals("14112", saved?.pincode)
        assertEquals("Stationery and printing", saved?.description)
        assertFalse(saved?.showSignatureOnInvoice ?: true)
        assertTrue(saved?.showBusinessTypeOnInvoice == true)
        assertTrue(saved?.showBusinessCategoryOnInvoice == true)
        assertTrue(saved?.industryProfiles?.contains(IndustryProfile.STATIONERY_AND_SERVICES.name) == true)
        composeRule.onNodeWithText("Save Business Profile").assertIsDisplayed()
    }

    @Test
    fun serviceOrderQueue_filtersByStageAndCustomerDetails() {
        val active = serviceOrder(id = "SO-1", customerName = "Amina M", status = "IN_PRODUCTION")
        val ready = serviceOrder(id = "SO-2", customerName = "Juma K", phone = "+255700123456", status = "READY")
        val orders = listOf(active, ready)

        assertEquals(listOf(active), filterServiceOrders(orders, "amina", "ACTIVE"))
        assertEquals(listOf(ready), filterServiceOrders(orders, "255700", "READY"))
        assertEquals(emptyList<ServiceOrderEntity>(), filterServiceOrders(orders, "missing", "ALL"))
    }

    @Test
    fun serviceOrderDraft_requiresPositiveQuantityAndQuote_andDepositWithinQuote() {
        assertTrue(isValidServiceOrderDraft("Amina", 2L, 10_000L, 5_000L))
        assertFalse(isValidServiceOrderDraft("Amina", 0L, 10_000L, 0L))
        assertFalse(isValidServiceOrderDraft("Amina", 1L, 0L, 0L))
        assertFalse(isValidServiceOrderDraft("Amina", 1L, 10_000L, 10_001L))
        assertFalse(isValidServiceOrderDraft(" ", 1L, 10_000L, 0L))
    }

    @Test
    fun businessProfileScreen_drawSignatureOpensFullscreenPad() {
        val state = PosUiState(
            activeBusiness = Business(id = "biz_sig", name = "Altavox Print")
        )
        composeRule.setContent {
            UniversalPosTheme {
                BusinessProfileScreen(
                    state = state,
                    onSaveBusiness = { _, onResult -> onResult(Result.success(Unit)) },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("business_profile_screen")
            .performScrollToNode(hasTestTag("profile_draw_signature_button"))
        composeRule.onNodeWithTag("profile_draw_signature_button")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("signature_pad_fullscreen").assertIsDisplayed()
        composeRule.onNodeWithTag("signature_pad_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("signature_pad_save_button").assertIsDisplayed()
    }

    @Test
    fun trimSignatureMargin_cropsExcessWhitespaceAroundInkStroke() {
        val canvasBitmap = Bitmap.createBitmap(600, 400, Bitmap.Config.ARGB_8888)
        canvasBitmap.eraseColor(Color.WHITE)
        for (x in 250..350) {
            val y = 180 + ((x - 250) * 40) / 100
            for (dy in -2..2) {
                canvasBitmap.setPixel(x, y + dy, Color.BLACK)
            }
        }

        val trimmed = BusinessLogoUtils.trimSignatureMargin(canvasBitmap, targetPaddingPx = 12)
        try {
            assertTrue("Trimmed width (${trimmed.width}) must be tightly cropped around 101px stroke", trimmed.width in 105..140)
            assertTrue("Trimmed height (${trimmed.height}) must be tightly cropped around 45px stroke", trimmed.height in 48..80)
        } finally {
            canvasBitmap.recycle()
            trimmed.recycle()
        }
    }

    private fun serviceOrder(
        id: String,
        customerName: String,
        phone: String = "",
        status: String
    ) = ServiceOrderEntity(
        id = id,
        businessId = "biz-1",
        branchId = "branch-1",
        orderNumber = id,
        customerId = "",
        customerName = customerName,
        customerPhone = phone,
        serviceProductId = "service-1",
        serviceName = "Colour Printing",
        serviceCategory = "Printing",
        quantity = 1L,
        unit = "Page",
        paperSize = "A4",
        paperType = "80gsm",
        printSides = "Single-sided",
        colourMode = "Colour",
        pageCount = 1L,
        copyCount = 1L,
        finishingJson = "",
        eventDateIso = "",
        dueDateIso = "",
        designNotes = "",
        customerInstructions = "",
        quotedAmountMinor = 10_000L,
        depositAmountMinor = 0L,
        balanceAmountMinor = 10_000L,
        status = status,
        statusNote = "",
        createdEpochMs = 0L,
        updatedEpochMs = 0L
    )
}

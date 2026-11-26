package com.example.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.domain.engines.BusinessDnaEngine
import com.example.domain.model.Business
import com.example.domain.model.IndustryProfile
import com.example.domain.model.Product
import com.example.ui.PosUiState
import com.example.ui.theme.UniversalPosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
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
                businessType = "Trading"
            )
        )
        composeRule.setContent {
            UniversalPosTheme {
                BusinessProfileScreen(
                    state = state,
                    onSaveBusiness = { saved = it },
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
        assertEquals("Stationery & Services", saved?.businessType)
        assertTrue(saved?.industryProfiles?.contains(IndustryProfile.STATIONERY_AND_SERVICES.name) == true)
    }
}

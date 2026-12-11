package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.domain.model.Business
import space.altavox.domain.model.SubscriptionPlanCatalog
import space.altavox.domain.model.SubscriptionTierCode
import space.altavox.ui.PosUiState
import space.altavox.ui.components.LockedEnterpriseModuleScreen
import space.altavox.ui.components.SubscriptionPlanComparisonCard
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class MerchantTierVisibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun subscriptionPlanCatalog_resolvesTiersAndErpEntitlements() {
        val standardBiz = Business(
            id = "b1",
            name = "Kariakoo Shop",
            subscriptionTier = "STANDARD",
            enableHrPayroll = false,
            enableAssets = false,
            enableFleet = false,
            enableProjects = true
        )
        assertEquals(SubscriptionTierCode.STANDARD, SubscriptionPlanCatalog.tierOf(standardBiz))
        assertFalse(SubscriptionPlanCatalog.isErpRouteEntitled(standardBiz, "HR_PAYROLL"))
        assertFalse(SubscriptionPlanCatalog.isErpRouteEntitled(standardBiz, "FIXED_ASSETS"))
        assertTrue(SubscriptionPlanCatalog.isErpRouteEntitled(standardBiz, "FLEET_PROJECTS"))

        val freeBiz = Business(id = "b2", subscriptionTier = "free")
        assertEquals(SubscriptionTierCode.FREE, SubscriptionPlanCatalog.tierOf(freeBiz))

        val blankBiz = Business(id = "b3", subscriptionTier = "")
        assertEquals(SubscriptionTierCode.STANDARD, SubscriptionPlanCatalog.tierOf(blankBiz))
    }

    @Test
    fun regularMerchant_seesTierBadgeAndLockedErpTilesInMenuHub() {
        var navigatedRoute: String? = null
        val merchantState = PosUiState(
            isPlatformAdmin = false,
            language = "en",
            activeBusiness = Business(
                id = "biz-1",
                name = "Mlimani Mini Mart",
                subscriptionTier = "STANDARD",
                enableHrPayroll = false,
                enableAssets = true,
                enableFleet = false,
                enableProjects = false
            )
        )

        composeRule.setContent {
            UniversalPosTheme {
                MenuHubScreen(
                    state = merchantState,
                    unreadNotifications = 0,
                    onNavigateRoute = { navigatedRoute = it },
                    onOpenNotifications = {}
                )
            }
        }

        composeRule.onNodeWithTag("menu_tier_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_view_plan_button").performClick()
        assertEquals("SETTINGS:PLAN", navigatedRoute)

        composeRule.onNodeWithTag("menu_hub_screen").performScrollToNode(hasTestTag("menu_tile_HR_PAYROLL"))
        composeRule.onNodeWithTag("menu_tile_HR_PAYROLL").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_hub_screen").performScrollToNode(hasTestTag("menu_tile_FIXED_ASSETS"))
        composeRule.onNodeWithTag("menu_tile_FIXED_ASSETS").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_hub_screen").performScrollToNode(hasTestTag("menu_tile_FLEET_PROJECTS"))
        composeRule.onNodeWithTag("menu_tile_FLEET_PROJECTS").assertIsDisplayed()
    }

    @Test
    fun subscriptionPlanComparisonCard_allowsInspectingAllThreeTiersAndEntitlements() {
        val enterpriseBiz = Business(
            id = "biz-ent",
            name = "Apex Logistics",
            subscriptionTier = "ENTERPRISE",
            enableHrPayroll = true,
            enableAssets = true,
            enableFleet = true,
            enableProjects = false,
            enableQuality = true,
            enableManufacturingBom = true,
            enableRestaurantModule = false,
            enablePharmacyModule = false
        )

        composeRule.setContent {
            UniversalPosTheme {
                SubscriptionPlanComparisonCard(
                    business = enterpriseBiz,
                    isSw = false
                )
            }
        }

        composeRule.onNodeWithTag("settings_active_tier_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_tier_tab_FREE").assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_tier_tab_STANDARD").assertIsDisplayed()
        composeRule.onNodeWithTag("subscription_tier_tab_ENTERPRISE").assertIsDisplayed()

        composeRule.onNodeWithTag("subscription_tier_tab_FREE").performClick()
        composeRule.onNodeWithTag("subscription_tier_detail_FREE").assertIsDisplayed()
        composeRule.onNodeWithText("Free Starter").assertIsDisplayed()

        composeRule.onNodeWithTag("module_entitlement_chip_HR_PAYROLL").assertTextContains("ACTIVE", substring = true)
        composeRule.onNodeWithTag("module_entitlement_chip_PROJECTS").assertTextContains("LOCKED", substring = true)
    }

    @Test
    fun lockedEnterpriseModuleScreen_showsPlansButtonAndNavigates() {
        var openedPlans = false
        composeRule.setContent {
            UniversalPosTheme {
                LockedEnterpriseModuleScreen(
                    moduleTitle = "HR & Tanzania Payroll",
                    moduleDescription = "Automated statutory payroll",
                    highlights = listOf("PAYE, NSSF, SDL & WCF"),
                    currentTier = SubscriptionTierCode.FREE,
                    isSw = false,
                    onViewPlans = { openedPlans = true },
                    onBackToMenu = {}
                )
            }
        }

        composeRule.onNodeWithTag("locked_enterprise_module_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_module_view_plans_button").performClick()
        assertTrue(openedPlans)
    }
}

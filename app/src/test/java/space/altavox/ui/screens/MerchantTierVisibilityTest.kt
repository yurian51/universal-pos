package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.PosRole
import space.altavox.ui.PosUiState
import space.altavox.ui.screens.engines.canAccessCommandRoute
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class MerchantTierVisibilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun businessDefaults_unlockAllEnterpriseErpModulesWithoutTiers() {
        val defaultBiz = Business(id = "b1", name = "Kariakoo Shop")
        assertTrue(defaultBiz.enableHrPayroll)
        assertTrue(defaultBiz.enableAssets)
        assertTrue(defaultBiz.enableFleet)
        assertTrue(defaultBiz.enableProjects)
        assertTrue(defaultBiz.enableQuality)
        assertEquals("ENTERPRISE", defaultBiz.subscriptionTier)
    }

    @Test
    fun regularMerchant_seesNoTierBadgesOrLocks_andCanOpenAllErpTilesInMenuHub() {
        val navigatedRoutes = mutableListOf<String>()
        val legacyFreeMerchantState = PosUiState(
            isPlatformAdmin = false,
            language = "en",
            activeBusiness = Business(
                id = "biz-legacy-free",
                name = "Mlimani Mini Mart",
                subscriptionTier = "FREE",
                enableHrPayroll = false,
                enableAssets = false,
                enableFleet = false,
                enableProjects = false,
                enableQuality = false
            )
        )

        composeRule.setContent {
            UniversalPosTheme {
                MenuHubScreen(
                    state = legacyFreeMerchantState,
                    unreadNotifications = 0,
                    onNavigateRoute = { navigatedRoutes.add(it) },
                    onOpenNotifications = {}
                )
            }
        }

        composeRule.onNodeWithTag("menu_tier_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("menu_view_plan_button").assertDoesNotExist()

        listOf("HR_PAYROLL", "FIXED_ASSETS", "FLEET_PROJECTS").forEach { route ->
            composeRule.onNodeWithTag("menu_hub_screen").performScrollToNode(hasTestTag("menu_tile_$route"))
            composeRule.onNodeWithTag("menu_tile_$route").assertIsDisplayed()
            composeRule.onNodeWithTag("menu_tile_lock_$route").assertDoesNotExist()
            composeRule.onNodeWithTag("menu_tile_$route").performClick()
        }

        assertEquals(listOf("HR_PAYROLL", "FIXED_ASSETS", "FLEET_PROJECTS"), navigatedRoutes)
    }

    @Test
    fun unlockedErpRoutes_preserveRbacInGlobalCommandSearch() {
        val salesperson = PosUiState(
            activeBusiness = Business(id = "b1", subscriptionTier = "FREE", enableHrPayroll = false),
            activeMember = BusinessMember(role = PosRole.SALESPERSON.name, isActive = true)
        )
        assertFalse(salesperson.canAccessCommandRoute("HR_PAYROLL"))
        assertFalse(salesperson.canAccessCommandRoute("FIXED_ASSETS"))
        assertFalse(salesperson.canAccessCommandRoute("FLEET_PROJECTS"))
        assertFalse(salesperson.canAccessCommandRoute("OPERATIONS_HUB"))

        val owner = PosUiState(
            activeBusiness = Business(id = "b1", subscriptionTier = "FREE", enableHrPayroll = false),
            activeMember = BusinessMember(role = PosRole.BUSINESS_OWNER.name, isActive = true)
        )
        assertTrue(owner.canAccessCommandRoute("HR_PAYROLL"))
        assertTrue(owner.canAccessCommandRoute("FIXED_ASSETS"))
        assertTrue(owner.canAccessCommandRoute("FLEET_PROJECTS"))
        assertTrue(owner.canAccessCommandRoute("OPERATIONS_HUB"))
    }
}

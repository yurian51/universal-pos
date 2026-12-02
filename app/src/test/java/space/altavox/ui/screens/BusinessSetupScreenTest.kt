package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import space.altavox.domain.model.Business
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
@Config(sdk = [36], qualifiers = "w360dp-h640dp")
class BusinessSetupScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun setupRequiresBusinessTypeAndSavesEssentialChoicesBeforeOpeningPos() {
        var savedBusiness: Business? = null
        val startingBusiness = Business(
            id = "business-setup-test",
            name = "Amina Enterprise",
            country = "Tanzania",
            currency = "TZS",
            taxRateBps = 1800L,
            initialSetupComplete = false
        )

        composeRule.setContent {
            UniversalPosTheme {
                BusinessSetupScreen(
                    business = startingBusiness,
                    isSwahili = true,
                    onSaveBusiness = { business, onResult ->
                        savedBusiness = business
                        onResult(Result.success(Unit))
                    }
                )
            }
        }

        composeRule.onNodeWithTag("setup_continue_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("business_setup_screen")
            .performScrollToNode(hasTestTag("business_type_restaurant"))
        composeRule.onNodeWithTag("business_type_restaurant")
            .performClick()
            .assertIsSelected()

        composeRule.onNodeWithTag("business_setup_screen")
            .performScrollToNode(hasTestTag("business_category_choose"))
        composeRule.onNodeWithTag("business_category_choose").performClick()
        composeRule.onNodeWithTag("business_category_search").performTextInput("wakala wa pesa")
        composeRule.onNodeWithText("Wakala wa pesa kwa simu").performClick()

        composeRule.onNodeWithTag("business_setup_screen")
            .performScrollToNode(hasTestTag("setup_market_kes"))
        composeRule.onNodeWithTag("setup_market_kes").performClick()

        composeRule.onNodeWithTag("business_setup_screen")
            .performScrollToNode(hasTestTag("setup_tax_inclusive"))
        composeRule.onNodeWithTag("setup_tax_inclusive").performClick()

        composeRule.onNodeWithTag("setup_continue_button")
            .assertIsEnabled()
            .performClick()

        val saved = requireNotNull(savedBusiness)
        assertEquals("Restaurant", saved.businessType)
        assertEquals("Mobile Money Agency", saved.businessCategory)
        assertEquals("Kenya", saved.country)
        assertEquals("KES", saved.currency)
        assertEquals(1600L, saved.taxRateBps)
        assertTrue(saved.taxInclusivePricing)
        assertTrue(saved.enableRestaurantModule)
        assertTrue(saved.initialSetupComplete)
        composeRule.onNodeWithTag("setup_syncing_screen").assertIsDisplayed()
    }

    @Test
    fun olderBusinessRecordsAreTreatedAsAlreadySetUp() {
        assertTrue(Business(id = "legacy-business").initialSetupComplete)
        assertFalse(Business(id = "new-business", initialSetupComplete = false).initialSetupComplete)
    }
}

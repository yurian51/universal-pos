package space.altavox.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Sale
import space.altavox.domain.model.UserProfile
import space.altavox.ui.PosUiState
import space.altavox.ui.export.UniversalInvoiceTemplateStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InvoiceTemplateSelectionScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun categoryFilters_showMatchingTemplateCards_andHideNonMatching() {
        val business = Business(id = "biz1", ownerId = "u1", name = "Dar Hardware Ltd", currency = "TZS")
        composeRule.setContent {
            MaterialTheme {
                InvoiceTemplateSelectionScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "u1", displayName = "Owner"),
                        activeBusiness = business,
                        sales = emptyList()
                    ),
                    onSaveBusiness = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Default sample wireframe badge visible when no sales exist
        composeRule.onNodeWithText("SAMPLE LAYOUT PREVIEW").performScrollTo().assertIsDisplayed()

        // Filter Professional -> shows MODERN_ACCENT, EXECUTIVE_SIDEBAR, CORPORATE_CLASSIC, EXECUTIVE_DARK, TEAL_WAVE
        composeRule.onNodeWithTag("tpl_cat_PROFESSIONAL").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tpl_card_MODERN_ACCENT").assertExists()
        composeRule.onNodeWithTag("tpl_card_EXECUTIVE_SIDEBAR").assertExists()
        composeRule.onNodeWithTag("tpl_card_CORPORATE_CLASSIC").assertExists()
        composeRule.onNodeWithTag("tpl_card_EXECUTIVE_DARK").assertExists()
        composeRule.onNodeWithTag("tpl_card_TEAL_WAVE").assertExists()
        composeRule.onNodeWithTag("tpl_card_TALLY_DOUBLE_BORDER").assertDoesNotExist()

        // Filter Premium -> shows PREMIUM_GRADIENT, PREMIUM_GOLD, PREMIUM_ACK
        composeRule.onNodeWithTag("tpl_cat_PREMIUM").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tpl_card_PREMIUM_GRADIENT").assertExists()
        composeRule.onNodeWithTag("tpl_card_PREMIUM_GOLD").assertExists()
        composeRule.onNodeWithTag("tpl_card_PREMIUM_ACK").assertExists()

        // Filter Minimal -> shows MINIMAL_ELEGANT, THERMAL_80MM
        composeRule.onNodeWithTag("tpl_cat_MINIMAL").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tpl_card_MINIMAL_ELEGANT").assertExists()
        composeRule.onNodeWithTag("tpl_card_THERMAL_80MM").assertExists()
        composeRule.onNodeWithTag("tpl_card_MODERN_ACCENT").assertDoesNotExist()

        // Filter Tax Focused -> shows CLASSIC_GST, TALLY_DOUBLE_BORDER
        composeRule.onNodeWithTag("tpl_cat_TAX_FOCUSED").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tpl_card_CLASSIC_GST").assertExists()
        composeRule.onNodeWithTag("tpl_card_TALLY_DOUBLE_BORDER").assertExists()
        composeRule.onNodeWithTag("tpl_card_MINIMAL_ELEGANT").assertDoesNotExist()
    }

    @Test
    fun selectTemplate_toggleLogoAndQr_savePersistsExpectedBusinessFields() {
        val business = Business(
            id = "biz1",
            ownerId = "owner_1",
            name = "Arusha Traders",
            currency = "TZS",
            invoiceTemplateStyle = UniversalInvoiceTemplateStyle.MODERN_ACCENT.code,
            invoiceAccentColorHex = "#1D4ED8",
            showLogoOnReceipt = true,
            showQrOnReceipt = true,
            receiptQrSize = "COMPACT"
        )
        val realSale = Sale(
            id = "sale1",
            businessId = "biz1",
            receiptNumber = "INV-1001",
            customerName = "Amina Juma",
            totalMinor = 15_000L,
            subtotalMinor = 15_000L,
            paidMinor = 15_000L,
            items = listOf(mapOf("name" to "Cooking Oil 5L", "qty" to 1L, "netLineMinor" to 15_000L))
        )
        var savedBusiness: Business? = null
        var backCalled = false

        composeRule.setContent {
            MaterialTheme {
                InvoiceTemplateSelectionScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "owner_1", displayName = "Owner"),
                        activeBusiness = business,
                        sales = listOf(realSale)
                    ),
                    onSaveBusiness = { savedBusiness = it },
                    onBack = { backCalled = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("LIVE SALE PREVIEW").performScrollTo().assertIsDisplayed()

        // Switch to Tax Focused category & select TALLY_DOUBLE_BORDER
        composeRule.onNodeWithTag("tpl_cat_TAX_FOCUSED").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tpl_card_TALLY_DOUBLE_BORDER").performScrollTo().performClick()

        // Choose Emerald accent preset
        composeRule.onNodeWithTag("tpl_accent_047857").performScrollTo().performClick()

        // Toggle logo off
        composeRule.onNodeWithTag("tpl_toggle_logo").performScrollTo().performClick()

        // Save
        composeRule.onNodeWithTag("invoice_templates_save_button").performClick()
        composeRule.waitForIdle()

        val saved = savedBusiness
        assertEquals(UniversalInvoiceTemplateStyle.TALLY_DOUBLE_BORDER.code, saved?.invoiceTemplateStyle)
        assertEquals("#047857", saved?.invoiceAccentColorHex)
        assertFalse(saved?.showLogoOnReceipt ?: true)
        assertTrue(saved?.showQrOnReceipt ?: false)

        // Reset restores initial style & Back invokes onBack
        composeRule.onNodeWithTag("invoice_templates_reset_button").performClick()
        composeRule.onNodeWithTag("invoice_templates_back_button").performClick()
        composeRule.waitForIdle()
        assertTrue(backCalled)
    }

    @Test
    fun premiumGoldTemplate_canBeSelectedAndSavedForBusiness() {
        val business = Business(
            id = "biz_gold",
            ownerId = "owner_gold",
            name = "Kilimanjaro Supplies",
            currency = "TZS"
        )
        var savedBusiness: Business? = null

        composeRule.setContent {
            MaterialTheme {
                InvoiceTemplateSelectionScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "owner_gold", displayName = "Owner"),
                        activeBusiness = business,
                        sales = emptyList()
                    ),
                    onSaveBusiness = { savedBusiness = it },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tpl_cat_PREMIUM").performScrollTo().performClick()
        composeRule.onNodeWithTag("tpl_card_PREMIUM_GOLD").performScrollTo().performClick()
        composeRule.onNodeWithTag("invoice_templates_save_button").performClick()
        composeRule.waitForIdle()

        assertEquals(UniversalInvoiceTemplateStyle.PREMIUM_GOLD.code, savedBusiness?.invoiceTemplateStyle)
        assertEquals("#A66B16", savedBusiness?.invoiceAccentColorHex)
    }

    @Test
    fun cashierWithoutManageSettingsPermission_cannotSaveTemplate() {
        val business = Business(id = "biz1", ownerId = "owner_1", name = "Arusha Traders")
        val cashier = BusinessMember(
            userId = "cashier_1",
            displayName = "Carol",
            role = "CASHIER",
            permissions = listOf("VIEW_SALES", "CREATE_SALES"),
            isActive = true
        )
        composeRule.setContent {
            MaterialTheme {
                InvoiceTemplateSelectionScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "cashier_1", displayName = "Carol"),
                        activeBusiness = business,
                        activeMember = cashier
                    ),
                    onSaveBusiness = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("invoice_templates_save_button").assertIsNotEnabled()
    }
}

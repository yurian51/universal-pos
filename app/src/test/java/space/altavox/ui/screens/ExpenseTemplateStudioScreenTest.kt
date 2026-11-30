package space.altavox.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import space.altavox.domain.finance.ExpenseCategoryCatalog
import space.altavox.domain.finance.ExpenseImportCandidate
import space.altavox.domain.model.Business
import space.altavox.domain.model.BusinessMember
import space.altavox.domain.model.Expense
import space.altavox.domain.model.UserProfile
import space.altavox.ui.PosUiState
import space.altavox.ui.theme.UniversalPosTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExpenseTemplateStudioScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersUnifiedBrandSchemaPreview_andTogglesCategoriesGuide() {
        val business = Business(
            id = "biz_st",
            ownerId = "u1",
            name = "Stationery & Print Ltd",
            currency = "TZS",
            invoiceAccentColorHex = "#047857"
        )
        val existingExpense = Expense(
            id = "exp_1",
            businessId = "biz_st",
            expenseNumber = "EXP-1001",
            title = "Shop Rent",
            category = ExpenseCategoryCatalog.RENT,
            paymentMethod = "BANK_TRANSFER",
            amountMinor = 250_000L
        )
        var backCalled = false

        composeRule.setContent {
            UniversalPosTheme {
                ExpenseTemplateStudioScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "u1", displayName = "Owner"),
                        activeBusiness = business,
                        expenses = listOf(existingExpense)
                    ),
                    onImportExpenses = {},
                    onBack = { backCalled = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("expense_template_studio_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Expense Template Studio").assertIsDisplayed()

        // Step 1 schema & download buttons
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("studio_download_template_xlsx"))
        composeRule.onNodeWithTag("studio_download_template_xlsx").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_download_template_csv").assertIsDisplayed()
        composeRule.onNodeWithTag("expense_template_schema_preview").assertIsDisplayed()

        // Toggle categories guide and select a category
        composeRule.onNodeWithTag("studio_toggle_categories_guide").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("expense_categories_guide_panel"))
        composeRule.onNodeWithTag("expense_categories_guide_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("guide_cat_OFFICE_SUPPLIES").performClick()

        // Step 3 export controls
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("studio_export_pdf_button"))
        composeRule.onNodeWithTag("studio_export_xlsx_button").assertIsEnabled()
        composeRule.onNodeWithTag("studio_export_csv_button").assertIsEnabled()
        composeRule.onNodeWithTag("studio_export_pdf_button").assertIsEnabled()

        // Back callback
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("expense_template_back_button"))
        composeRule.onNodeWithTag("expense_template_back_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun stagingRowBuilder_validatesInvalidAndValidRows_andPostsAcceptedBatch() {
        val business = Business(id = "biz_1", ownerId = "u1", name = "Amani Stationery", currency = "TZS")
        val posted = mutableListOf<ExpenseImportCandidate>()

        composeRule.setContent {
            UniversalPosTheme {
                ExpenseTemplateStudioScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "u1", displayName = "Owner"),
                        activeBusiness = business
                    ),
                    onImportExpenses = { posted.addAll(it) },
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Scroll to Quick Row Builder and submit empty row -> flagged as REJECTED
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("staging_add_row_button"))
        composeRule.onNodeWithTag("staging_add_row_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("staging_row_card_0"))
        composeRule.onNodeWithText("REJECTED").assertIsDisplayed()
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("studio_post_bulk_expenses_button"))
        composeRule.onNodeWithTag("studio_post_bulk_expenses_button").assertIsNotEnabled()

        // Compose a valid row with MPESA payment method
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("staging_title_input"))
        composeRule.onNodeWithTag("staging_title_input").performTextInput("A4 Paper Cartons")
        composeRule.onNodeWithTag("staging_firm_input").performTextInput("Paper Hub")
        composeRule.onNodeWithTag("staging_amount_input").performTextInput("45000")
        composeRule.onNodeWithTag("staging_method_MPESA").performClick()
        composeRule.onNodeWithTag("staging_add_row_button").performClick()
        composeRule.waitForIdle()

        // Remove the first invalid row, then post the remaining valid row
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("staging_remove_row_0"))
        composeRule.onNodeWithTag("staging_remove_row_0").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("studio_post_bulk_expenses_button"))
        composeRule.onNodeWithTag("studio_post_bulk_expenses_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(1, posted.size)
        assertEquals("A4 Paper Cartons", posted.first().title)
        assertEquals("Paper Hub", posted.first().firmName)
        assertEquals(45_000L, posted.first().amountMinor)
        assertEquals("MPESA", posted.first().paymentMethod)
    }

    @Test
    fun cashierWithoutFinancePermission_showsWarning_andCannotPost() {
        val business = Business(id = "biz_2", ownerId = "owner_2", name = "Retail Mart", currency = "TZS")
        val cashier = BusinessMember(
            userId = "cashier_1",
            displayName = "Sam",
            role = "CASHIER",
            permissions = listOf("VIEW_SALES", "CREATE_SALES"),
            isActive = true
        )

        composeRule.setContent {
            UniversalPosTheme {
                ExpenseTemplateStudioScreen(
                    state = PosUiState(
                        userProfile = UserProfile(userId = "cashier_1", displayName = "Sam"),
                        activeBusiness = business,
                        activeMember = cashier
                    ),
                    onImportExpenses = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("expense_studio_permission_warning").assertIsDisplayed()
        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("studio_load_sample_rows_button"))
        composeRule.onNodeWithTag("studio_load_sample_rows_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("expense_template_studio_screen")
            .performScrollToNode(hasTestTag("studio_post_bulk_expenses_button"))
        composeRule.onNodeWithTag("studio_post_bulk_expenses_button").assertIsNotEnabled()
    }
}

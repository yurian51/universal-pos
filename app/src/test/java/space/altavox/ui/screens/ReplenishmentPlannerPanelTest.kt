package space.altavox.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.firebase.Timestamp
import space.altavox.domain.model.Product
import space.altavox.domain.model.Sale
import space.altavox.domain.model.PurchaseOrder
import space.altavox.domain.model.Supplier
import space.altavox.ui.PosUiState
import space.altavox.ui.screens.engines.ReplenishmentPlannerPanel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReplenishmentPlannerPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `planner horizon updates suggested quantity and urgency filter narrows cards`() {
        val state = plannerState()

        composeRule.setContent {
            MaterialTheme {
                ReplenishmentPlannerPanel(posState = state, onCreateDraft = {})
            }
        }

        composeRule.onNodeWithTag("replenishment_horizon_14").assertIsSelected()
        composeRule.onNodeWithTag("replenishment_order_qty_critical")
            .assertTextContains("20")

        composeRule.onNodeWithTag("replenishment_horizon_30").performClick()
        composeRule.onNodeWithTag("replenishment_order_qty_critical")
            .assertTextContains("25")

        composeRule.onNodeWithTag("replenishment_filter_critical").performClick()
        composeRule.onNodeWithTag("replenishment_card_critical").assertIsDisplayed()
        composeRule.onNodeWithTag("replenishment_card_high").assertDoesNotExist()
    }

    @Test
    fun `search category supplier and sort controls refine recommendations`() {
        val state = plannerState()
        composeRule.setContent {
            MaterialTheme {
                ReplenishmentPlannerPanel(posState = state, onCreateDraft = {})
            }
        }

        composeRule.onNodeWithTag("replenishment_search_field")
            .performScrollTo()
            .performTextInput("LOW-01")
        composeRule.onNodeWithTag("replenishment_card_high").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("replenishment_card_critical").assertDoesNotExist()

        composeRule.onNodeWithTag("replenishment_clear_search").performClick()
        composeRule.onNodeWithTag("replenishment_category_filter_button")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("replenishment_category_filter_option_snacks").performClick()
        composeRule.onNodeWithTag("replenishment_card_high").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("replenishment_card_critical").assertDoesNotExist()

        composeRule.onNodeWithTag("replenishment_reset_filters").performScrollTo().performClick()
        composeRule.onNodeWithTag("replenishment_supplier_filter_button")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("replenishment_supplier_filter_option_supplier-two").performClick()
        composeRule.onNodeWithTag("replenishment_card_high").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("replenishment_card_critical").assertDoesNotExist()

        composeRule.onNodeWithTag("replenishment_reset_filters").performScrollTo().performClick()
        composeRule.onNodeWithTag("replenishment_sort_low_cover")
            .performScrollTo()
            .performClick()
            .assertIsSelected()
    }

    @Test
    fun `recommendations explain the observed 30 day demand signal`() {
        val saleTimestamp = Timestamp(Date(System.currentTimeMillis() - 86_400_000L))
        val state = plannerState().copy(
            sales = listOf(
                Sale(
                    id = "recent-demand",
                    items = listOf(mapOf("productId" to "critical", "qty" to 30L)),
                    createdAt = saleTimestamp
                )
            )
        )
        composeRule.setContent {
            MaterialTheme {
                ReplenishmentPlannerPanel(posState = state, onCreateDraft = {})
            }
        }

        composeRule.onNodeWithTag("replenishment_demand_signal_critical")
            .performScrollTo()
            .assertTextContains("net of returns")
            .assertTextContains("30 sold")
            .assertTextContains("1.0 per day")
    }

    @Test
    fun `selected recommendations show combined comparison total`() {
        val state = plannerState()
        composeRule.setContent {
            MaterialTheme {
                ReplenishmentPlannerPanel(posState = state, onCreateDraft = {})
            }
        }

        composeRule.onNodeWithTag("replenishment_select_critical").performScrollTo().performClick()
        composeRule.onNodeWithTag("replenishment_selection_summary")
            .assertIsDisplayed()
            .assertTextContains("100,000")

        composeRule.onNodeWithTag("replenishment_toggle_select_visible")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("replenishment_selection_summary")
            .assertTextContains("136,000")

        composeRule.onNodeWithTag("replenishment_clear_selection").performClick()
        composeRule.onNodeWithTag("replenishment_selection_summary").assertDoesNotExist()
    }
}

private fun plannerState() = PosUiState(
    products = listOf(
        Product(
            id = "critical",
            name = "Out of stock",
            sku = "OUT-01",
            category = "Drinks",
            purchasePriceMinor = 5_000L,
            stockQty = 0L,
            minStockLevel = 10L
        ),
        Product(
            id = "high",
            name = "Low stock",
            sku = "LOW-01",
            category = "Snacks",
            purchasePriceMinor = 2_000L,
            stockQty = 2L,
            minStockLevel = 10L
        )
    ),
    suppliers = listOf(
        Supplier(id = "supplier-one", name = "Alpha Supply"),
        Supplier(id = "supplier-two", name = "Tanga Supplies")
    ),
    purchases = listOf(
        PurchaseOrder(
            id = "draft-order",
            supplierId = "supplier-two",
            supplierName = "Tanga Supplies",
            status = "DRAFT",
            items = listOf(mapOf("productId" to "high"))
        )
    )
)

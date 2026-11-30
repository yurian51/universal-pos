package space.altavox.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import space.altavox.domain.model.Product
import space.altavox.ui.PosUiState
import space.altavox.ui.screens.engines.ReplenishmentPlannerPanel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ReplenishmentPlannerPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `planner horizon updates suggested quantity and urgency filter narrows cards`() {
        val state = PosUiState(
            products = listOf(
                Product(id = "critical", name = "Out of stock", sku = "OUT-01", stockQty = 0L, minStockLevel = 10L),
                Product(id = "high", name = "Low stock", sku = "LOW-01", stockQty = 2L, minStockLevel = 10L)
            )
        )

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
}

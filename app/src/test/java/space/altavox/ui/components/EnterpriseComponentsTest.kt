package space.altavox.ui.components

import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EnterpriseComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pageHeader_displaysTitleSubtitle_andKeepsActionInteractive() {
        var actionClicked = false

        composeRule.setContent {
            MaterialTheme {
                PosPageHeader(
                    title = "Inventory",
                    subtitle = "120 products • 8 stock movements"
                ) {
                    Button(onClick = { actionClicked = true }) {
                        Text("Add product")
                    }
                }
            }
        }

        composeRule.onNodeWithText("Inventory").assertIsDisplayed()
        composeRule.onNodeWithText("120 products • 8 stock movements").assertIsDisplayed()
        composeRule.onNodeWithText("Add product").assertIsDisplayed().performClick()

        composeRule.runOnIdle {
            assertTrue(actionClicked)
        }
    }

    @Test
    fun sectionHeading_displaysSupportingContext() {
        composeRule.setContent {
            MaterialTheme {
                PosSectionHeading(
                    title = "Recent transactions",
                    supportingText = "Latest completed sales"
                )
            }
        }

        composeRule.onNodeWithText("Recent transactions").assertIsDisplayed()
        composeRule.onNodeWithText("Latest completed sales").assertIsDisplayed()
    }

    @Test
    fun statusBadge_displaysItsStateLabel() {
        composeRule.setContent {
            MaterialTheme {
                PosStatusBadge(
                    label = "SYNCED",
                    foreground = MaterialTheme.colorScheme.primary,
                    container = MaterialTheme.colorScheme.primaryContainer
                )
            }
        }

        composeRule.onNodeWithText("SYNCED").assertIsDisplayed()
    }
}

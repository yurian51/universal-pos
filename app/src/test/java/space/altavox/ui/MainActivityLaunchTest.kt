package space.altavox.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.MainActivity
import space.altavox.testing.TestFirebaseBootstrap

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp")
class MainActivityLaunchTest {

    @get:Rule(order = 0)
    val firebaseInitRule = object : ExternalResource() {
        override fun before() {
            TestFirebaseBootstrap.ensureInitialized(ApplicationProvider.getApplicationContext())
        }
    }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_launchesAndTransitionsToAuthScreenWithoutStalling() {
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            composeRule.onAllNodesWithTag("google_sign_in_button")
                .fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("session_check_placeholder")
                    .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.waitUntil(timeoutMillis = 15_000L) {
            composeRule.onAllNodesWithTag("google_sign_in_button")
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
        check(
            composeRule.onAllNodesWithTag("email_password_auth_button")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "w1024dp-h768dp")
    fun mainActivity_rendersWideTabletAuthShowcaseCleanly() {
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            composeRule.onAllNodesWithTag("google_sign_in_button")
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("auth_language_toggle")
            .assertIsDisplayed()
    }
}

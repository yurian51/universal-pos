package space.altavox.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.AppNavigation
import space.altavox.data.local.SmsBusinessConfigEntity
import space.altavox.ui.screens.CloudSetupGuideScreen
import space.altavox.ui.screens.sms.SmsCenterUiState
import space.altavox.ui.screens.sms.SmsConnectSettingsPanel
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudSetupGuideUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appNavigation_whenFirebaseMissing_displaysGuidedOfflineFirstSetupScreen() {
        composeRule.setContent {
            UniversalPosTheme(darkTheme = false) {
                AppNavigation(isFirebaseInitialized = false)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("offline_storage_readiness_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("firebase_setup_recheck_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun cloudSetupGuideScreen_recheckButtonInvokesCallback() {
        var recheckClicks = 0
        composeRule.setContent {
            UniversalPosTheme(darkTheme = false) {
                CloudSetupGuideScreen(
                    isSwahili = false,
                    onRecheckConfig = { recheckClicks++ }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("firebase_setup_recheck_button")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(1, recheckClicks)
    }

    @Test
    fun smsConnectSettingsPanel_togglesGuidedCloudRunChecklist() {
        composeRule.setContent {
            UniversalPosTheme(darkTheme = false) {
                SmsConnectSettingsPanel(
                    businessId = "b1",
                    businessName = "Karibu Stationery",
                    timezone = "Africa/Dar_es_Salaam",
                    isSwahili = false,
                    canManageSettings = true,
                    canSendSms = true,
                    state = SmsCenterUiState(
                        config = SmsBusinessConfigEntity(
                            businessId = "b1",
                            connected = false
                        )
                    ),
                    onConnect = { _, _, _, _ -> },
                    onSaveSettings = { _, _, _, _, _ -> },
                    onRefreshBalanceAndSenders = {},
                    onDisconnect = {},
                    onSendTestSms = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sms_cloud_run_checklist_card").assertIsDisplayed()
        check(
            composeRule.onAllNodesWithText("1. Deploy Cloud Run Gateway URL")
                .fetchSemanticsNodes().isNotEmpty()
        )

        composeRule.onNodeWithTag("sms_checklist_toggle_button").performClick()
        composeRule.waitForIdle()

        check(
            composeRule.onAllNodesWithText("1. Deploy Cloud Run Gateway URL")
                .fetchSemanticsNodes().isEmpty()
        )
    }
}

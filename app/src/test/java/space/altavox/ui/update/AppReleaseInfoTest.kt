package space.altavox.ui.update

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import space.altavox.BuildConfig
import space.altavox.domain.model.AppBrand
import space.altavox.domain.model.AppReleaseInfo
import space.altavox.ui.screens.AboutScreen
import space.altavox.ui.theme.UniversalPosTheme

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppReleaseInfoTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appReleaseInfo_evaluatesVersionsAndRejectsNonHttpsUrls() {
        val release = AppReleaseInfo(
            latestVersionCode = 10L,
            latestVersionName = "1.1.10",
            minSupportedVersionCode = 4L,
            downloadUrl = "http://insecure.example.com/app.apk",
            playStoreUrl = "https://play.google.com/store/apps/details?id=${AppBrand.PACKAGE_ID}"
        )

        assertTrue(release.isNewerThan(9))
        assertFalse(release.isNewerThan(10))
        assertTrue(release.isBelowMinimum(3))
        assertFalse(release.isBelowMinimum(4))
        assertEquals(
            "https://play.google.com/store/apps/details?id=${AppBrand.PACKAGE_ID}",
            release.resolveUpdateUrl()
        )

        val directHttpsRelease = release.copy(
            downloadUrl = "https://github.com/altavox/universal-pos/releases/tag/main-latest"
        )
        assertEquals(
            "https://github.com/altavox/universal-pos/releases/tag/main-latest",
            directHttpsRelease.resolveUpdateUrl()
        )
    }

    @Test
    fun aboutScreen_showsCheckButtonWhenCurrentAndUpdateButtonWhenNewerReleaseArrives() {
        var checkClicked = 0
        composeRule.setContent {
            UniversalPosTheme {
                AboutScreen(
                    androidRelease = AppReleaseInfo(
                        latestVersionCode = BuildConfig.VERSION_CODE.toLong(),
                        latestVersionName = BuildConfig.VERSION_NAME
                    ),
                    onCheckUpdate = { checkClicked++ }
                )
            }
        }

        composeRule.onNodeWithTag("about_updates_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("about_check_update_button").performScrollTo().performClick()
        assertEquals(1, checkClicked)
    }

    @Test
    fun aboutScreen_displaysNewReleaseDetailsAndTriggersUpdateCallback() {
        var updateClicked = 0
        val remoteRelease = AppReleaseInfo(
            latestVersionCode = BuildConfig.VERSION_CODE + 5L,
            latestVersionName = "1.2.5",
            releaseChannel = "MAIN_CI",
            releaseNotes = "Automated main release build",
            downloadUrl = "https://github.com/altavox/universal-pos/releases/tag/main-latest"
        )

        composeRule.setContent {
            UniversalPosTheme {
                AboutScreen(
                    androidRelease = remoteRelease,
                    onTriggerUpdate = { updateClicked++ }
                )
            }
        }

        composeRule.onNodeWithText("New update available").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Automated main release build").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("about_update_now_button").performScrollTo().performClick()
        assertEquals(1, updateClicked)
    }
}

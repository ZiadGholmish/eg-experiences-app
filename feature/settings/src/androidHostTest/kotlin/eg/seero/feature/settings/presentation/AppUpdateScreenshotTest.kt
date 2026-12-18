package eg.seero.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MU-M1 × {ar, en}: the forced update (full screen), the offered update's banner over the bottom of a tab, and (Android's
 * flexible update) "The update is ready"; the forced screen also in dark. Then the wiring: "Update", "My tickets", "Not
 * now" each reach their callback.
 *
 * Record: `./gradlew :feature:settings:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h740dp-xhdpi")
class AppUpdateScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun requiredArabic() = shot("update_required", AppLanguage.ARABIC) { Required() }

    @Test
    fun requiredEnglish() = shot("update_required", AppLanguage.ENGLISH) { Required() }

    @Test
    fun requiredDarkArabic() = shot("update_required_dark", AppLanguage.ARABIC, SeeroThemeName.Dark) { Required() }

    @Test
    fun offeredArabic() = shot("update_offered", AppLanguage.ARABIC) { Banner(UpdateBannerKind.Offer) }

    @Test
    fun offeredEnglish() = shot("update_offered", AppLanguage.ENGLISH) { Banner(UpdateBannerKind.Offer) }

    @Test
    fun readyArabic() = shot("update_ready", AppLanguage.ARABIC) { Banner(UpdateBannerKind.Ready) }

    @Test
    fun readyEnglish() = shot("update_ready", AppLanguage.ENGLISH) { Banner(UpdateBannerKind.Ready) }

    @Test
    fun `the forced screen's buttons reach their callbacks`() {
        val taps = mutableListOf<String>()
        compose.setContent {
            Themed(AppLanguage.ENGLISH) { UpdateRequiredScreen(onUpdate = { taps += "update" }, onMyTickets = { taps += "tickets" }) }
        }
        compose.onNodeWithTag(UPDATE_REQUIRED_ACTION_TAG).performClick()
        compose.onNodeWithTag(UPDATE_REQUIRED_TICKETS_TAG).performClick()

        assertEquals(listOf("update", "tickets"), taps)
    }

    @Test
    fun `the banner's buttons reach their callbacks`() {
        val taps = mutableListOf<String>()
        compose.setContent {
            Themed(AppLanguage.ARABIC) {
                UpdateBanner(kind = UpdateBannerKind.Offer, onAction = { taps += "update" }, onDismiss = { taps += "later" })
            }
        }
        compose.onNodeWithTag(UPDATE_BANNER_DISMISS_TAG).performClick()
        compose.onNodeWithTag(UPDATE_BANNER_ACTION_TAG).performClick()

        assertEquals(listOf("later", "update"), taps)
    }

    @Composable
    private fun Required() = UpdateRequiredScreen(onUpdate = {}, onMyTickets = {})

    /** The banner where the app puts it: at the bottom of a tab's root, over the page's ground. */
    @Composable
    private fun Banner(kind: UpdateBannerKind) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            UpdateBanner(
                kind = kind,
                onAction = {},
                onDismiss = if (kind == UpdateBannerKind.Offer) ({}) else null,
                modifier = Modifier.align(Alignment.BottomCenter).padding(SeeroSpacing.lg),
            )
        }
    }

    private fun shot(
        prefix: String,
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        compose.setContent { Themed(language, theme, content) }
        compose.waitForIdle()
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                content()
            }
        }
    }
}

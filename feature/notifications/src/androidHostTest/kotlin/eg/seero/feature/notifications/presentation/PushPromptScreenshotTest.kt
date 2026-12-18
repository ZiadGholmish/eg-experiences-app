package eg.seero.feature.notifications.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.notifications.navigation.PushPromptReason
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The push pre-prompt sheet (M3-M5, handoff §3; the prototype's "Pre-prompt sheet") × {ar, en} × {light, dark}. The
 * sheet's inside at the foot of the screen, as it rises (a sheet is a second window the tests cannot draw).
 *
 * Record: `./gradlew :feature:notifications:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class PushPromptScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun arabic() = shoot("push_prompt", AppLanguage.ARABIC)

    @Test
    fun english() = shoot("push_prompt", AppLanguage.ENGLISH)

    @Test
    fun darkArabic() = shoot("push_prompt_dark", AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun darkEnglish() = shoot("push_prompt_dark", AppLanguage.ENGLISH, SeeroThemeName.Dark)

    /** On a hold just placed (M3-M7): the reminder's own copy. */
    @Test
    fun holdArabic() = shoot("push_prompt_hold", AppLanguage.ARABIC, reason = PushPromptReason.HoldReminder)

    @Test
    fun holdEnglish() = shoot("push_prompt_hold", AppLanguage.ENGLISH, reason = PushPromptReason.HoldReminder)

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        reason: PushPromptReason = PushPromptReason.WaitingList,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = theme,
                    reducedMotion = true,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.BottomCenter) {
                        PushPromptContent(reason = reason)
                    }
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }
}

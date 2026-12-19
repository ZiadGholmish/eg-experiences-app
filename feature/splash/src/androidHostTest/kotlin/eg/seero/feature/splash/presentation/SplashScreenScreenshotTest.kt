package eg.seero.feature.splash.presentation

import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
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

/**
 * LOGO-M1: the splash route, the Route mark centred on the brand teal × {ar, en} × {light, dark}. Dark shows the same
 * teal (logoGround is not themed), as the system launch screen before it is. The route has one state.
 *
 * Record: `./gradlew :feature:splash:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h780dp-xhdpi")
class SplashScreenScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun arabic() = shot(AppLanguage.ARABIC, SeeroThemeName.LakeBurullus)

    @Test
    fun english() = shot(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus)

    @Test
    fun darkArabic() = shot(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun darkEnglish() = shot(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    private fun shot(
        language: AppLanguage,
        theme: SeeroThemeName,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    SplashScreen(onReady = {})
                }
            }
        }
        val mode = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("splash$mode${if (arabic) "_ar" else "_en"}")
    }
}

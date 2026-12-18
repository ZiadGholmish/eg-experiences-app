package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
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

/**
 * M6-M4: the no-connection state (SeeroNoConnectionView), the traveller still as under reduced motion, in
 * {ar, en} x {light, dark}, plus the HighContrast theme; and the picture's frames side by side (start, a
 * third, two thirds, the resting frame) in light and dark, so the moving parts' colours and the still frame
 * are checked in both. The resting frame is the one reduced motion shows: the whole scene.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class SeeroNoConnectionScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun viewArabic() = view(AppLanguage.ARABIC, SeeroThemeName.LakeBurullus, "no_connection_view")

    @Test
    fun viewEnglish() = view(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, "no_connection_view")

    @Test
    fun viewDarkArabic() = view(AppLanguage.ARABIC, SeeroThemeName.Dark, "no_connection_view_dark")

    @Test
    fun viewDarkEnglish() = view(AppLanguage.ENGLISH, SeeroThemeName.Dark, "no_connection_view_dark")

    @Test
    fun viewHighContrast() = view(AppLanguage.ENGLISH, SeeroThemeName.HighContrast, "no_connection_view_high_contrast")

    @Test
    fun frames() = frames(SeeroThemeName.LakeBurullus, "no_connection_frames")

    @Test
    fun framesDark() = frames(SeeroThemeName.Dark, "no_connection_frames_dark")

    private fun view(
        language: AppLanguage,
        theme: SeeroThemeName,
        prefix: String,
    ) {
        compose.setContent {
            Themed(language, theme) {
                SeeroNoConnectionView(onRetry = {}, modifier = Modifier.background(MaterialTheme.colorScheme.surface))
            }
        }
        compose.waitUntilLottiesDraw()
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun frames(
        theme: SeeroThemeName,
        prefix: String,
    ) {
        compose.setContent {
            Themed(AppLanguage.ENGLISH, theme) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(SeeroSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
                ) {
                    FRAMES.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
                            row.forEach { progress ->
                                SeeroLottie(
                                    Modifier.weight(1f),
                                    SeeroLottie.Props(SeeroLottie.Animation.NoConnection, SeeroLottie.Playback.Loop),
                                    fixedProgress = progress,
                                )
                            }
                        }
                    }
                    // The resting frame as reduced motion picks it (null progress: SeeroTheme.reducedMotion is on).
                    SeeroNoConnectionArt()
                }
            }
        }
        compose.waitUntilLottiesDraw(count = FRAMES.size + 1)
        compose.captureScreenshot("${prefix}_en")
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: SeeroThemeName,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(
                locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                theme = theme,
                reducedMotion = true,
                content = content,
            )
        }
    }

    private companion object {
        /** The loop's start, a third and two thirds in (the boat at either end of its rock), and its end. */
        val FRAMES = listOf(0f, 1f / 3, 2f / 3, 1f)
    }
}

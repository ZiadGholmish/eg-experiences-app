package eg.bahr.core.designsystem.components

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
import eg.bahr.core.common.locale.AppLanguage
import eg.bahr.core.designsystem.theme.BahrLocale
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.designsystem.theme.BahrThemeName
import eg.bahr.core.localization.ProvideAppLanguage
import eg.bahr.core.testing.captureScreenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * M6-M4: the no-connection state (BahrNoConnectionView), the traveller still as under reduced motion, in
 * {ar, en} x {light, dark}, plus the HighContrast theme; and the picture's frames side by side (start, a
 * third, two thirds, the resting frame) in light and dark, so the moving parts' colours and the still frame
 * are checked in both. The resting frame is the one reduced motion shows: the whole scene.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class BahrNoConnectionScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun viewArabic() = view(AppLanguage.ARABIC, BahrThemeName.LakeBurullus, "no_connection_view")

    @Test
    fun viewEnglish() = view(AppLanguage.ENGLISH, BahrThemeName.LakeBurullus, "no_connection_view")

    @Test
    fun viewDarkArabic() = view(AppLanguage.ARABIC, BahrThemeName.Dark, "no_connection_view_dark")

    @Test
    fun viewDarkEnglish() = view(AppLanguage.ENGLISH, BahrThemeName.Dark, "no_connection_view_dark")

    @Test
    fun viewHighContrast() = view(AppLanguage.ENGLISH, BahrThemeName.HighContrast, "no_connection_view_high_contrast")

    @Test
    fun frames() = frames(BahrThemeName.LakeBurullus, "no_connection_frames")

    @Test
    fun framesDark() = frames(BahrThemeName.Dark, "no_connection_frames_dark")

    private fun view(
        language: AppLanguage,
        theme: BahrThemeName,
        prefix: String,
    ) {
        compose.setContent {
            Themed(language, theme) {
                BahrNoConnectionView(onRetry = {}, modifier = Modifier.background(MaterialTheme.colorScheme.surface))
            }
        }
        compose.waitUntilLottiesDraw()
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun frames(
        theme: BahrThemeName,
        prefix: String,
    ) {
        compose.setContent {
            Themed(AppLanguage.ENGLISH, theme) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(BahrSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(BahrSpacing.md),
                ) {
                    FRAMES.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
                            row.forEach { progress ->
                                BahrLottie(
                                    Modifier.weight(1f),
                                    BahrLottie.Props(BahrLottie.Animation.NoConnection, BahrLottie.Playback.Loop),
                                    fixedProgress = progress,
                                )
                            }
                        }
                    }
                    // The resting frame as reduced motion picks it (null progress: BahrTheme.reducedMotion is on).
                    BahrNoConnectionArt()
                }
            }
        }
        compose.waitUntilLottiesDraw(count = FRAMES.size + 1)
        compose.captureScreenshot("${prefix}_en")
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: BahrThemeName,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            BahrTheme(
                locale = if (language == AppLanguage.ARABIC) BahrLocale.Arabic else BahrLocale.English,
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

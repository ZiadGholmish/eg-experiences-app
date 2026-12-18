package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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
 * MP-M4: the like pill at rest × {ar, en} × {light, dark}. Each row is one count (0, 1, 9, 10, 24, 120), liked and not,
 * in the card size and the hero size; the top half on a plain surface, the bottom half over a stand-in photo under the
 * top scrim the trip page draws. MP-M6: the pill hugs its count, so 0 is a circle and each extra digit widens it.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h760dp-xhdpi")
class SeeroLikeButtonScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun pillsArabic() = snap(AppLanguage.ARABIC)

    @Test
    fun pillsEnglish() = snap(AppLanguage.ENGLISH)

    @Test
    fun pillsDarkArabic() = snap(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun pillsDarkEnglish() = snap(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    private fun snap(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        Pills(Modifier.padding(SeeroSpacing.gutter))
                        // A stand-in photo: a bright sky over dark water, the hardest ground for the translucent pill.
                        val c = MaterialTheme.colorScheme
                        Box(Modifier.fillMaxWidth()) {
                            ImageGround(Modifier.matchParentSize(), scrimTop = true) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(Brush.verticalGradient(listOf(c.primaryContainer, c.primary, c.onPrimaryContainer))),
                                )
                            }
                            Pills(Modifier.padding(SeeroSpacing.gutter))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.captureScreenshot("like_pills${if (theme == SeeroThemeName.Dark) "_dark" else ""}_${language.tag}")
    }

    @Composable
    private fun Pills(modifier: Modifier = Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            COUNTS.forEach { count ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                    SeeroLikeButton(props = SeeroLikeButton.Props(liked = false, count = count))
                    SeeroLikeButton(props = SeeroLikeButton.Props(liked = true, count = count))
                    SeeroLikeButton(props = SeeroLikeButton.Props(liked = count % 2 == 0, count = count, size = SeeroLikeButton.Size.Hero))
                }
            }
        }
    }

    private companion object {
        val COUNTS = listOf(0, 1, 9, 10, 24, 120)
    }
}

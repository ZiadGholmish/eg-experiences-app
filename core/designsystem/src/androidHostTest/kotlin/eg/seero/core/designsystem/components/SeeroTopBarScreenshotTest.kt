package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSize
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
 * The pinned top bar (2026-12-18) × {ar, en} × {light, dark}, one bar per row:
 * 1. plain, at rest: the list pages' bar, no surface;
 * 2. plain, scrolled: surface and hairline, no title, a plain Share at the end (MDL-M1: the collection and host pages);
 * 3. collapsing half way: the title and its small leading tile half risen;
 * 4. collapsed: surface, leading tile and title;
 * 5. over a photo at rest: floating Back, then the floating Share and the heart (the trip page, MDL-M1), no surface;
 * 6. over a photo, the hero gone: surface and the title between Back and the actions.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest --tests '*SeeroTopBar*'`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h760dp-xhdpi")
class SeeroTopBarScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun barsArabic() = snap(AppLanguage.ARABIC)

    @Test
    fun barsEnglish() = snap(AppLanguage.ENGLISH)

    @Test
    fun barsDarkArabic() = snap(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun barsDarkEnglish() = snap(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    private fun snap(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus"
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    Column(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                    ) {
                        SeeroTopBar(props = SeeroTopBar.Props())
                        SeeroTopBar(
                            props = SeeroTopBar.Props(),
                            surface = { 1f },
                            actions = { SeeroShareButton(props = SeeroShareButton.Props()) },
                        )
                        SeeroTopBar(props = SeeroTopBar.Props(title = title), surface = { 1f }, reveal = { HALF }, leading = { Tile() })
                        SeeroTopBar(props = SeeroTopBar.Props(title = title), surface = { 1f }, reveal = { 1f }, leading = { Tile() })
                        OverPhoto {
                            SeeroTopBar(
                                props = SeeroTopBar.Props(title = title, style = SeeroTopBar.Style.OverImage),
                                actions = {
                                    SeeroShareButton(props = SeeroShareButton.Props(style = SeeroTopBar.Style.OverImage))
                                    Heart()
                                },
                            )
                        }
                        OverPhoto {
                            SeeroTopBar(
                                props = SeeroTopBar.Props(title = title, style = SeeroTopBar.Style.OverImage),
                                surface = { 1f },
                                actions = {
                                    SeeroShareButton(props = SeeroShareButton.Props(style = SeeroTopBar.Style.OverImage))
                                    Heart()
                                },
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.captureScreenshot("top_bars${if (theme == SeeroThemeName.Dark) "_dark" else ""}_${language.tag}")
    }

    /** A stand-in photo under the top scrim, as the trip page's hero: a bright sky over dark water. */
    @Composable
    private fun OverPhoto(content: @Composable () -> Unit) {
        val c = MaterialTheme.colorScheme
        Box(Modifier.fillMaxWidth()) {
            ImageGround(Modifier.matchParentSize(), scrimTop = true) {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(c.primaryContainer, c.primary, c.onPrimaryContainer))))
            }
            content()
        }
    }

    @Composable
    private fun Tile() {
        Box(Modifier.size(SeeroSize.avatarSmall).clip(SeeroTheme.shapes.small).background(MaterialTheme.colorScheme.primaryContainer))
    }

    @Composable
    private fun Heart() {
        SeeroLikeButton(props = SeeroLikeButton.Props(liked = true, count = LIKES, size = SeeroLikeButton.Size.Hero))
    }

    private companion object {
        const val HALF = .5f
        const val LIKES = 12
    }
}

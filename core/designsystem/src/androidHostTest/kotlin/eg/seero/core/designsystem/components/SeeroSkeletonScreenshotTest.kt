package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The skeleton blocks (M3-M14) × {ar, en} × {light, dark, HighContrast}, each at the pulse's faintest
 * frame (alpha .5, the frame they start on), which is the one that must stay legible; plus the
 * pulse's brightest frame and the still frame under reduced motion.
 *
 * The clock's own contract (frames only while a placeholder is attached) is SeeroShimmerClockTest's.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class SeeroSkeletonScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    @Before
    fun setUp() {
        deviceLocale = Locale.getDefault()
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    @Test
    fun light() = snapEach("skeleton_blocks", SeeroThemeName.LakeBurullus)

    @Test
    fun dark() = snapEach("skeleton_blocks_dark", SeeroThemeName.Dark)

    @Test
    fun highContrast() = snapEach("skeleton_blocks_high_contrast", SeeroThemeName.HighContrast)

    /** Half a cycle in: every block at its brightest (.9), all in step. */
    @Test
    fun pulsePeak() {
        compose.mainClock.autoAdvance = false
        compose.setContent { Blocks(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SeeroMotion.Shimmer / 2L)
        compose.captureScreenshot("skeleton_blocks_peak_en")
    }

    /** Reduced motion: still, at the pulse's middle. */
    @Test
    fun reducedMotionIsStillAndIdle() {
        compose.setContent { Blocks(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, reducedMotion = true) }
        compose.waitForIdle()
        compose.captureScreenshot("skeleton_blocks_reduced_motion_en")
    }

    /** For screen readers a skeleton is one "Loading", as the spinner it replaces was. */
    @Test
    fun skeletonSaysLoading() {
        compose.mainClock.autoAdvance = false
        compose.setContent { SeeroTheme(locale = SeeroLocale.English) { SeeroSkeleton { SeeroSkeletonLine() } } }
        compose.waitForIdle()
        compose.onNodeWithTag(SEERO_SKELETON_TAG).assertContentDescriptionEquals("Loading")
    }

    private fun snapEach(
        prefix: String,
        theme: SeeroThemeName,
    ) {
        compose.mainClock.autoAdvance = false
        var language by mutableStateOf(AppLanguage.ARABIC)
        compose.setContent { Blocks(language, theme) }
        AppLanguage.entries.forEach { shot ->
            compose.runOnUiThread { language = shot }
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            compose.captureScreenshot("${prefix}_${shot.tag}")
        }
    }

    /** A known title drawn as text over a card of placeholders, as a loading list item is. */
    @Composable
    private fun Blocks(
        language: AppLanguage,
        theme: SeeroThemeName,
        reducedMotion: Boolean = false,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(
                locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                theme = theme,
                reducedMotion = reducedMotion,
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(SeeroSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
                ) {
                    Text(
                        text = if (language == AppLanguage.ARABIC) "رحلات مميزة" else "Featured trips",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    SeeroSkeleton {
                        SeeroSkeletonCard {
                            SeeroSkeletonBlock(Modifier.fillMaxWidth().aspectRatio(PHOTO_RATIO))
                            Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                                ) {
                                    SeeroSkeletonCircle(props = SeeroSkeletonCircle.Props(size = SeeroSize.avatarSmall))
                                    SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = NAME_WIDTH))
                                }
                                SeeroSkeletonLine()
                                SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = LAST_LINE_WIDTH))
                            }
                        }
                        SeeroSkeletonBlock(
                            modifier = Modifier.fillMaxWidth().aspectRatio(BANNER_RATIO),
                            props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.hero),
                        )
                    }
                }
            }
        }
    }

    private companion object {
        const val PHOTO_RATIO = 2f
        const val BANNER_RATIO = 3f
        const val NAME_WIDTH = .4f
        const val LAST_LINE_WIDTH = .6f
    }
}

package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
 * SeeroLottie (M3-M8): each shipped animation (MV-M5's booking-confirmed one on its header gradient) re-tinted for {light, dark, HighContrast}, on a fixed frame:
 *  - still (reduced motion: the last whole frame, where a played-once animation stops, or the frame the
 *    animation names), in ar and en (the animation itself is not mirrored);
 *  - mid-animation, to show the moving parts' colours (the bell's rings, the boat between two rocks, the
 *    check's halo, the map's pin popping up, the cat mid-breath).
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class SeeroLottieScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun restingArabic() = shoot("lottie_resting", AppLanguage.ARABIC, SeeroThemeName.LakeBurullus)

    @Test
    fun restingEnglish() = shoot("lottie_resting", AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus)

    @Test
    fun restingDarkArabic() = shoot("lottie_resting_dark", AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun restingDarkEnglish() = shoot("lottie_resting_dark", AppLanguage.ENGLISH, SeeroThemeName.Dark)

    @Test
    fun restingHighContrast() = shoot("lottie_resting_high_contrast", AppLanguage.ENGLISH, SeeroThemeName.HighContrast)

    @Test
    fun midAnimation() = shoot("lottie_mid", AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, MID_PROGRESS)

    @Test
    fun midAnimationDark() = shoot("lottie_mid_dark", AppLanguage.ENGLISH, SeeroThemeName.Dark, MID_PROGRESS)

    @Test
    fun midAnimationHighContrast() = shoot("lottie_mid_high_contrast", AppLanguage.ENGLISH, SeeroThemeName.HighContrast, MID_PROGRESS)

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        theme: SeeroThemeName,
        progress: Float? = null,
    ) {
        compose.setContent { Sample(language, theme, progress) }
        // M6-M4's no-connection traveller has its own sheet (SeeroNoConnectionScreenshotTest): this one is full.
        compose.waitUntilLottiesDraw(count = SeeroLottie.Animation.entries.count { it != SeeroLottie.Animation.NoConnection })
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    /** Each animation on a `surface` ground: Alerts' page, the sign-in card, the sheets. */
    @Composable
    private fun Sample(
        language: AppLanguage,
        theme: SeeroThemeName,
        progress: Float?,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(
                locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                theme = theme,
                reducedMotion = true,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(SeeroSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
                        SeeroLottie(Modifier.width(SeeroSize.lottieState), SeeroLottie.Props(SeeroLottie.Animation.Bell), progress)
                        SeeroLottie(Modifier.height(SeeroSize.lottieHero), SeeroLottie.Props(SeeroLottie.Animation.Sailboat), progress)
                    }
                    // M3-M8b: the done moment's check, and the empty states' map (My trips, since 2026-11-12) and magnifier.
                    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                        SeeroLottie(Modifier.width(SeeroSize.lottieMoment), SeeroLottie.Props(SeeroLottie.Animation.SuccessCheck), progress)
                        SeeroLottie(Modifier.width(SeeroSize.lottieMoment), SeeroLottie.Props(SeeroLottie.Animation.MapRoute), progress)
                        SeeroLottie(Modifier.width(SeeroSize.lottieMoment), SeeroLottie.Props(SeeroLottie.Animation.Magnifier), progress)
                    }
                    // MV-M5: the confirmation's celebration, on the header gradient it is drawn for.
                    val x = SeeroTheme.colors
                    Box(
                        Modifier.background(Brush.linearGradient(listOf(x.heroStart, x.heroMid, x.heroEnd))).padding(SeeroSpacing.md),
                    ) {
                        SeeroLottie(
                            Modifier.width(SeeroSize.lottieCelebration),
                            SeeroLottie.Props(SeeroLottie.Animation.BookingConfirmed),
                            progress,
                        )
                    }
                    // MP-M3: the private profile's sleeping cat, on the page's `background` as it is drawn there.
                    Box(Modifier.background(MaterialTheme.colorScheme.background).padding(SeeroSpacing.md)) {
                        SeeroLottie(
                            Modifier.width(SeeroSize.stateHalo),
                            SeeroLottie.Props(SeeroLottie.Animation.SleepingCat, ground = SeeroLottie.Ground.Background),
                            progress,
                        )
                    }
                    Text(
                        text = if (language == AppLanguage.ARABIC) "مفيش إشعارات لسه" else "No notifications yet",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    private companion object {
        /** A third in: the bell swinging with its rings out, the boat mid-rock, the check's halo out. */
        const val MID_PROGRESS = .3f
    }
}

/**
 * Waits until [count] SeeroLotties draw. The file is read and parsed off the main thread, so idle is
 * not enough; a screenshot taken earlier would show the empty box the animation reserves.
 */
internal fun androidx.compose.ui.test.junit4.ComposeContentTestRule.waitUntilLottiesDraw(count: Int = 1) {
    waitUntil(timeoutMillis = LOTTIE_LOAD_TIMEOUT_MS) {
        onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().size >= count
    }
    waitForIdle()
}

private const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L

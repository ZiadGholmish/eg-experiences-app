package eg.seero.feature.booking.presentation

import androidx.compose.runtime.Composable
import platform.UIKit.UIScreen

/**
 * `UIScreen.brightness`: the whole phone's, kept after the app is left, so [FullBrightnessWhileShown] puts it back on
 * pause as well as when the code leaves the screen. The main screen is the one the app draws on (no external display).
 */
@Composable
internal actual fun rememberScreenBrightness(): ScreenBrightness = MainScreenBrightness

private object MainScreenBrightness : ScreenBrightness {
    override fun raise(): () -> Unit {
        val screen = UIScreen.mainScreen
        val before = screen.brightness
        screen.brightness = FULL_BRIGHTNESS
        return { screen.brightness = before }
    }

    /** `UIScreen.brightness` runs from 0 to 1. */
    private const val FULL_BRIGHTNESS = 1.0
}

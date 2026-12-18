package eg.seero.feature.booking.presentation

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect

/**
 * The screen at full brightness while the boarding QR is on the page and the app is in front (M5-M4), so a host's
 * camera reads it in sun or in a dark bus. "On the page", not "in view": the card sits in the ticket's plain scrolling
 * column, so it stays composed (and the screen bright) while scrolled out of view; the code is first under the header,
 * so it is in view when the page opens. Put back as it was when the code leaves the screen or the app goes to the
 * background: on iOS the brightness is the whole phone's and stays after the app is left, so restoring on pause
 * (not only when the code leaves) matters there.
 */
@Composable
internal fun FullBrightnessWhileShown() {
    val screen = rememberScreenBrightness()
    LifecycleResumeEffect(screen) {
        val restore = screen.raise()
        onPauseOrDispose { restore() }
    }
}

/** The platform's screen brightness. */
internal fun interface ScreenBrightness {
    /** Turns the screen to full brightness; the answer puts it back as it was. */
    fun raise(): () -> Unit
}

/** Android: the activity window's own brightness override. iOS: `UIScreen.brightness`. */
@Composable
internal expect fun rememberScreenBrightness(): ScreenBrightness

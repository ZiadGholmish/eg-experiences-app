package eg.seero.feature.booking.presentation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * The activity window's brightness override (`WindowManager.LayoutParams.screenBrightness`): it applies only while this
 * window is in front, so the phone's own setting is never changed and needs no permission. Outside an activity (a
 * preview) there is no window, and nothing changes.
 */
@Composable
internal actual fun rememberScreenBrightness(): ScreenBrightness {
    val context = LocalContext.current
    return remember(context) { WindowBrightness(context.findActivity()?.window) }
}

private class WindowBrightness(
    private val window: Window?,
) : ScreenBrightness {
    override fun raise(): () -> Unit {
        val window = window ?: return {}
        val before = window.attributes.screenBrightness
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
        return { window.attributes = window.attributes.apply { screenBrightness = before } }
    }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

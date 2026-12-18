package eg.seero.feature.booking.presentation

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import co.touchlab.kermit.Logger

@Composable
internal actual fun rememberDirectionsOpener(): DirectionsOpener {
    val context = LocalContext.current
    return remember(context) { IntentDirectionsOpener(context) }
}

/**
 * `geo:lat,lng?q=lat,lng`: the point as a pin in whatever maps app the phone has (directions are one tap there). With no
 * app for `geo:` (resolving first would need a `<queries>` entry since Android 11), Google Maps' web link in the
 * browser; with neither, nothing opens and the ticket stays as it is.
 */
private class IntentDirectionsOpener(
    private val context: Context,
) : DirectionsOpener {
    override fun open(point: MeetingPoint) {
        if (start(geoUri(point))) return
        if (!start(point.webDirectionsUrl())) Logger.withTag(LOG_TAG).w { "No maps app or browser for the directions" }
    }

    private fun start(uri: String): Boolean =
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri.toUri()).apply {
                    // Outside an Activity (never expected from a screen) a new task is the only way to start one.
                    if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

    private companion object {
        const val LOG_TAG = "Directions"
    }
}

/** The pin's own query repeats the point, so maps apps drop a marker there instead of only centring the map. */
internal fun geoUri(point: MeetingPoint): String = "geo:${point.lat},${point.lng}?q=${point.lat},${point.lng}"

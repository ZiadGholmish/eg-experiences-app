package eg.seero.feature.booking.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler

/** Apple Maps' directions link (`daddr`, the destination): the system opens it in Maps, which is always installed. */
@Composable
internal actual fun rememberDirectionsOpener(): DirectionsOpener {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) { DirectionsOpener { uriHandler.openUri(appleMapsUrl(it)) } }
}

internal fun appleMapsUrl(point: MeetingPoint): String = "https://maps.apple.com/?daddr=${point.lat},${point.lng}"

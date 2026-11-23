package eg.bahr.feature.booking.presentation

import androidx.compose.runtime.Composable
import eg.bahr.feature.booking.model.BookingDto

/** Where the bus leaves (`Booking.departure.lat`/`lng`): served with every booking and kept on the phone with it. */
internal data class MeetingPoint(
    val lat: Double,
    val lng: Double,
)

/** The booking's meeting point, or null when the server sent no place or no point for it. */
internal fun BookingDto.meetingPoint(): MeetingPoint? {
    val place = departure ?: return null
    return MeetingPoint(lat = place.lat ?: return null, lng = place.lng ?: return null)
}

/**
 * "Directions to the meeting point" (MO-M3): handed to a maps app on the phone. Only that app is opened, no request of
 * the app's own, so it works offline exactly as the maps app does (its saved maps, the phone's location).
 */
internal fun interface DirectionsOpener {
    fun open(point: MeetingPoint)
}

/**
 * The platform's [DirectionsOpener], tied to the screen. Android: a `geo:` intent, which any installed maps app takes
 * (Google Maps, or an offline one such as OsmAnd), Google Maps' web link only if none does (review #4). iOS: Apple Maps,
 * always installed.
 */
@Composable
internal expect fun rememberDirectionsOpener(): DirectionsOpener

/** Google Maps' documented cross-platform directions link: the last resort when no app takes the platform's own. */
internal fun MeetingPoint.webDirectionsUrl(): String = "https://www.google.com/maps/dir/?api=1&destination=$lat,$lng"

package eg.seero.feature.booking.presentation

import androidx.compose.runtime.Composable
import eg.seero.feature.booking.model.BookingDto

/** Where the bus leaves (`Booking.departure.lat`/`lng`): served with every booking and kept on the phone with it. */
internal data class MeetingPoint(
    val lat: Double,
    val lng: Double,
)

/**
 * The booking's meeting point, or null when the server sent no place or no point for it. Its own pickup's (MK-M1) when
 * it names one; the server puts the same place in `departure`, which stands in for a booking without one.
 */
internal fun BookingDto.meetingPoint(): MeetingPoint? {
    pickup?.let { return MeetingPoint(lat = it.lat, lng = it.lng) }
    val lat = departure?.lat
    val lng = departure?.lng
    return if (lat != null && lng != null) MeetingPoint(lat = lat, lng = lng) else null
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

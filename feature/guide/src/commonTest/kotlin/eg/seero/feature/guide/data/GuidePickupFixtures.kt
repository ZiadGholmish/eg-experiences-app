package eg.seero.feature.guide.data

import eg.seero.feature.guide.model.GuideDepartureDto
import eg.seero.feature.guide.model.GuideDeparturePickupDto
import eg.seero.feature.guide.model.GuidePickupDto

/*
 * MK-M1: the sample date with two pickup points (openapi `GuideDeparture.pickups`): Sidi Gaber at 05:00 with Mona (no
 * pickup named, counted at the first) and Hoda, Smouha at 05:30 with Karim's party of four.
 */

internal val SIDI_GABER =
    GuidePickupDto(
        id = "pk-sidi-gaber",
        placeName = "Sidi Gaber station",
        city = "Alexandria",
        lat = 31.2185,
        lng = 29.9420,
        offsetMinutes = 0,
        timeLocal = "05:00",
        position = 0,
    )

internal val SMOUHA =
    GuidePickupDto(
        id = "pk-smouha",
        placeName = "Green Plaza",
        city = "Smouha",
        lat = 31.2063,
        lng = 29.9640,
        offsetMinutes = 30,
        timeLocal = "05:30",
        position = 1,
    )

internal fun sampleDepartureWithPickups(): GuideDepartureDto {
    val base = sampleDeparture()
    val bookings =
        base.bookings.map {
            when (it.ref) {
                "BRL-3N8Q5W2R" -> it.copy(pickupId = SMOUHA.id)
                "BRL-9T2V6Y4K" -> it.copy(pickupId = SIDI_GABER.id)
                else -> it
            }
        }
    return base.copy(
        bookings = bookings,
        pickups =
            listOf(
                GuideDeparturePickupDto(SIDI_GABER, bookings = 2, seats = 3),
                GuideDeparturePickupDto(SMOUHA, bookings = 1, seats = 4),
            ),
    )
}

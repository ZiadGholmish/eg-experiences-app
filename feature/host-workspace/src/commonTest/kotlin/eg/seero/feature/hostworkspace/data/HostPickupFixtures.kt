package eg.seero.feature.hostworkspace.data

import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDeparturePickupDto
import eg.seero.feature.hostworkspace.model.HostPickupDto

/*
 * MK-M1: the sample date with two pickup points (openapi `HostDeparturePickup` / `Pickup`): Tahrir at 05:00 with Nada
 * (2) and the guest who deleted their account (1, no pickup named: counted at the first), Nasr City at 05:30 with the two
 * manual bookings (4 + 2).
 */

internal val TAHRIR_PICKUP =
    HostPickupDto(
        id = "pk-tahrir",
        placeName = "ميدان التحرير",
        city = "القاهرة",
        lat = 30.0444,
        lng = 31.2357,
        offsetMinutes = 0,
        timeLocal = "05:00",
        position = 0,
    )

internal val NASR_CITY_PICKUP =
    HostPickupDto(
        id = "pk-nasr",
        placeName = "سيتي ستارز",
        city = "مدينة نصر",
        lat = 30.0731,
        lng = 31.3456,
        offsetMinutes = 30,
        timeLocal = "05:30",
        position = 1,
    )

internal fun sampleDepartureWithPickups(): HostDepartureDto {
    val travellers =
        sampleTravellers().map {
            when (it.ref) {
                "SEERO-7K2M9QXA" -> it.copy(pickupId = TAHRIR_PICKUP.id)
                "SEERO-3H8N2RTB", "SEERO-9P4W6YCD" -> it.copy(pickupId = NASR_CITY_PICKUP.id)
                else -> it
            }
        }
    return sampleDeparture(bookings = travellers).copy(
        pickups =
            listOf(
                HostDeparturePickupDto(TAHRIR_PICKUP, bookings = 2, seats = 3),
                HostDeparturePickupDto(NASR_CITY_PICKUP, bookings = 2, seats = 6),
            ),
    )
}

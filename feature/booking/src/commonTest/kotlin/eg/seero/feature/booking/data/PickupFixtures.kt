package eg.seero.feature.booking.data

import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.DeparturePickupTimeDto
import eg.seero.feature.booking.model.PickupDto

/**
 * MK-M1: the dawn trip with two pickup points, Tahrir (+0) and Nasr City (+30), as `getTrip` serves them (openapi
 * `Pickup`, `DeparturePickupTime`). The trip's own dates carry each pickup's time; the live list does not.
 */
internal object PickupFixtures {
    val TAHRIR =
        PickupDto(
            id = "pk-tahrir",
            placeName = "ميدان التحرير",
            city = "القاهرة",
            lat = 30.0444,
            lng = 31.2357,
            offsetMinutes = 0,
            timeLocal = "05:00",
            position = 0,
        )
    val NASR_CITY =
        PickupDto(
            id = "pk-nasr",
            placeName = "سيتي ستارز",
            city = "مدينة نصر",
            lat = 30.0731,
            lng = 31.3456,
            offsetMinutes = 30,
            timeLocal = "05:30",
            position = 1,
        )

    /** [dates] with each pickup's time on that date, as `getTrip`'s `dates` carry them. */
    fun withTimes(dates: List<BookingDepartureDto>): List<BookingDepartureDto> =
        dates.map { date ->
            date.copy(
                pickupTimes =
                    listOf(
                        DeparturePickupTimeDto(TAHRIR.id, "05:00"),
                        DeparturePickupTimeDto(NASR_CITY.id, "05:30"),
                    ),
            )
        }

    fun twoPickups(trip: BookingTripDto = BookingFixtures.trip()): BookingTripDto =
        trip.copy(pickups = listOf(TAHRIR, NASR_CITY), dates = withTimes(trip.dates))

    fun onePickup(trip: BookingTripDto = BookingFixtures.trip()): BookingTripDto = trip.copy(pickups = listOf(TAHRIR))
}

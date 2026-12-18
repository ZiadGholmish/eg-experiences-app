package eg.seero.feature.booking.presentation

import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.PickupDto
import kotlinx.datetime.LocalTime

/**
 * One pickup point as a screen offers it on one date (MK-M1): the place, and when the bus is there that day. [time] is
 * "HH:mm" Cairo time, null when no time is known; [nextDay] when that time is on the day after the departure's date (a
 * pickup past midnight), which the screen says beside it.
 */
internal data class PickupChoice(
    val id: String,
    val placeName: String?,
    val city: String?,
    val time: String?,
    val nextDay: Boolean,
)

/** The trip's pickup points that can still be chosen, in route order. */
internal fun BookingTripDto.livePickups(): List<PickupDto> = pickups.filter { it.removed != true }.sortedBy { it.position }

/**
 * The trip's pickups with their times on [departure] (the trip's usual times with none). The date's own times come from
 * the trip's `dates` (`pickupTimes`, served by `getTrip` only): the live list (`listTripDepartures`) has none, so a date
 * missing from the trip's list works its times out as the server does, its start plus each pickup's offset.
 */
internal fun BookingTripDto.pickupChoices(departure: BookingDepartureDto?): List<PickupChoice> {
    val dateTimes = departure?.let { live -> dates.firstOrNull { it.id == live.id }?.pickupTimes ?: live.pickupTimes }
    return livePickups().map { pickup ->
        val served = dateTimes?.firstOrNull { it.pickupId == pickup.id }
        val clock =
            when {
                served != null -> PickupClock(served.timeLocal, served.dayOffset == NEXT_DAY)
                departure != null -> pickupClock(departure.departTime, pickup.offsetMinutes)
                else -> pickup.timeLocal?.let { PickupClock(it, pickup.dayOffset == NEXT_DAY) }
            }
        pickup.choice(clock)
    }
}

/** [this] pickup with the time it carries itself: a booking's own pickup, whose time is already that date's. */
internal fun PickupDto.choice(clock: PickupClock? = timeLocal?.let { PickupClock(it, dayOffset == NEXT_DAY) }): PickupChoice =
    PickupChoice(
        id = id,
        placeName = placeName?.takeIf { it.isNotBlank() },
        city = city?.takeIf { it.isNotBlank() },
        time = clock?.time,
        nextDay = clock?.nextDay == true,
    )

/** A wall-clock time and whether it is on the day after its date. */
internal data class PickupClock(
    val time: String,
    val nextDay: Boolean,
)

/**
 * The bus's time at a pickup [offsetMinutes] after [departTime] ("HH:mm"), as the server works it out (`departTime`
 * plus the offset): past midnight it is the next day's time. Null when the start time is missing or unreadable.
 */
internal fun pickupClock(
    departTime: String?,
    offsetMinutes: Int,
): PickupClock? {
    val start = departTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
    val total = start.hour * MINUTES_PER_HOUR + start.minute + offsetMinutes
    val inDay = total % MINUTES_PER_DAY
    val time = LocalTime(inDay / MINUTES_PER_HOUR, inDay % MINUTES_PER_HOUR)
    return PickupClock(time.toString(), nextDay = total >= MINUTES_PER_DAY)
}

/** openapi `Pickup.dayOffset` / `DeparturePickupTime.dayOffset`: the only value it takes, the day after. */
internal const val NEXT_DAY = 1

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR

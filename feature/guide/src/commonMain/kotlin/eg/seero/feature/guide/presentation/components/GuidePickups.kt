package eg.seero.feature.guide.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eg.seero.core.designsystem.components.SeeroStopHeader
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.host_pickup_counts
import eg.seero.core.localization.generated.resources.host_seats_count
import eg.seero.core.localization.generated.resources.pickup_time_next_day
import eg.seero.core.localization.generated.resources.ticket_value_comma
import eg.seero.feature.guide.model.GuideDepartureDto
import eg.seero.feature.guide.model.GuideDeparturePickupDto
import eg.seero.feature.guide.model.GuidePickupDto
import eg.seero.feature.guide.model.GuideTravellerDto
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Guide mode's pickup points (MK-M1): the manifest-lite grouped by where each party boards, and the scan's "boards at".
 * Host mode has its own copy (features share no code); the heading itself is core:designsystem's SeeroStopHeader.
 */

/** One pickup of the date and the bookings boarding there, in the manifest's order. */
internal data class GuidePickupGroup(
    val pickup: GuideDeparturePickupDto,
    val travellers: List<GuideTravellerDto>,
)

/**
 * The bookings by pickup in route order; one naming no pickup (or one the list lacks) boards at the first, as the server
 * counts it. Null with fewer than two pickups: nothing to group.
 */
internal fun GuideDepartureDto.pickupGroups(): List<GuidePickupGroup>? {
    if (pickups.size < 2) return null
    val first = pickups.first().pickup.id
    val known = pickups.mapTo(HashSet()) { it.pickup.id }
    val byPickup = bookings.groupBy { traveller -> traveller.pickupId?.takeIf { it in known } ?: first }
    return pickups.map { GuidePickupGroup(it, byPickup[it.pickup.id].orEmpty()) }
}

/** "06:30", or past midnight "00:15 · Sun 11 Oct" (the next day of [date]), left to right; null with no time. */
@Composable
internal fun pickupTime(
    pickup: GuidePickupDto,
    date: LocalDate?,
): String? {
    val time = pickup.timeLocal?.takeIf { it.isNotBlank() }?.let(SeeroFormat::ltr) ?: return null
    if (pickup.dayOffset != NEXT_DAY) return time
    return if (date != null) {
        stringResource(Res.string.format_pair, time, SeeroFormat.date(date.plus(NEXT_DAY, DateTimeUnit.DAY)))
    } else {
        stringResource(Res.string.pickup_time_next_day, time)
    }
}

/** "Nasr City, City Stars": the city, then the place; either alone if the other is missing. */
@Composable
internal fun pickupPlace(pickup: GuidePickupDto): String {
    val place = pickup.placeName?.takeIf { it.isNotBlank() }
    val city = pickup.city?.takeIf { it.isNotBlank() }
    return if (place != null && city != null) stringResource(Res.string.ticket_value_comma, city, place) else place ?: city.orEmpty()
}

/** "Nasr City, City Stars · 06:30". */
@Composable
internal fun pickupLine(
    pickup: GuidePickupDto,
    date: LocalDate?,
): String {
    val place = pickupPlace(pickup)
    val time = pickupTime(pickup, date) ?: return place
    return stringResource(Res.string.format_pair, place, time)
}

/** A pickup's heading over its bookings: where, the server's counts, and the bus's time there. */
@Composable
internal fun GuidePickupHeader(
    group: GuideDeparturePickupDto,
    date: LocalDate?,
    modifier: Modifier = Modifier,
) {
    val seats = pluralStringResource(Res.plurals.host_seats_count, group.seats, group.seats)
    SeeroStopHeader(
        modifier = modifier,
        props =
            SeeroStopHeader.Props(
                place = pickupPlace(group.pickup),
                detail = pluralStringResource(Res.plurals.host_pickup_counts, group.bookings, group.bookings, seats),
                time = pickupTime(group.pickup, date),
                testTag = guidePickupHeaderTag(group.pickup.id),
            ),
    )
}

/** For tests (MK-M1). */
internal fun guidePickupHeaderTag(id: String): String = "guide_pickup_header_$id"

/** openapi `Pickup.dayOffset`: the only value it takes. */
private const val NEXT_DAY = 1

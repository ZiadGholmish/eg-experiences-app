package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import eg.seero.core.designsystem.components.SeeroStopHeader
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.host_pickup_counts
import eg.seero.core.localization.generated.resources.host_seats_count
import eg.seero.core.localization.generated.resources.pickup_time_next_day
import eg.seero.core.localization.generated.resources.ticket_value_comma
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDeparturePickupDto
import eg.seero.feature.hostworkspace.model.HostPickupDto
import eg.seero.feature.hostworkspace.model.HostTravellerDto
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** One pickup point of the date and the bookings boarding there (MK-M1), in the manifest's own order (newest first). */
internal data class PickupGroup(
    val pickup: HostDeparturePickupDto,
    val travellers: List<HostTravellerDto>,
)

/**
 * The manifest grouped by pickup (MK-M1): each of the server's pickups in route order with its bookings. A booking that
 * names no pickup (made before the trip had several) or one the list does not have boards at the first, as the server
 * counts it. Null when the trip has fewer than two pickups: there is nothing to group.
 */
internal fun HostDepartureDto.pickupGroups(): List<PickupGroup>? {
    if (pickups.size < 2) return null
    val first = pickups.first().pickup.id
    val known = pickups.mapTo(HashSet()) { it.pickup.id }
    val byPickup = bookings.groupBy { traveller -> traveller.pickupId?.takeIf { it in known } ?: first }
    return pickups.map { PickupGroup(it, byPickup[it.pickup.id].orEmpty()) }
}

/** "06:30", or past midnight "00:15 · Sun 11 Oct" with the date's next day ([date] the departure's), left to right. */
@Composable
internal fun pickupTime(
    pickup: HostPickupDto,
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
internal fun pickupPlace(pickup: HostPickupDto): String {
    val place = pickup.placeName?.takeIf { it.isNotBlank() }
    val city = pickup.city?.takeIf { it.isNotBlank() }
    return if (place != null && city != null) stringResource(Res.string.ticket_value_comma, city, place) else place ?: city.orEmpty()
}

/** "Nasr City, City Stars · 06:30": where and when, for a sheet's line or a scan's result. */
@Composable
internal fun pickupLine(
    pickup: HostPickupDto,
    date: LocalDate?,
): String {
    val place = pickupPlace(pickup)
    val time = pickupTime(pickup, date) ?: return place
    return stringResource(Res.string.format_pair, place, time)
}

/** A pickup's heading over its bookings on the manifest (MK-M1): where, the server's counts, and the bus's time there. */
@Composable
internal fun PickupHeader(
    group: HostDeparturePickupDto,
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
                testTag = pickupHeaderTag(group.pickup.id),
            ),
    )
}

/** One choice of a pickup picker: [id] null for "everyone"; [enabled] false for a pickup nobody boards at. */
internal data class PickupOption(
    val id: String?,
    val title: String,
    val detail: String? = null,
    val enabled: Boolean = true,
)

/** A pickup picker in a sheet (MK-M1): radio rows, one per [options], under [label]. */
@Composable
internal fun PickupChoices(
    label: String,
    options: List<PickupOption>,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    enabled: Boolean = true,
    error: String? = null,
) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = SeeroTheme.colors.onSurfaceSecondary)
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                val on = enabled && option.enabled
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = SeeroSize.touchTarget)
                            .selectable(
                                selected = option.id == selectedId,
                                enabled = on,
                                role = Role.RadioButton,
                                onClick = { onSelect(option.id) },
                            ).testTag(pickupOptionTag(option.id)),
                ) {
                    RadioButton(
                        selected = option.id == selectedId,
                        onClick = null,
                        enabled = on,
                        colors = RadioButtonDefaults.colors(selectedColor = c.primary),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            option.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (on) c.onSurface else SeeroTheme.colors.onSurfaceDisabled,
                        )
                        option.detail?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (on) c.onSurfaceVariant else SeeroTheme.colors.onSurfaceDisabled,
                            )
                        }
                    }
                }
            }
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.error) }
    }
}

/** For tests (MK-M1): a picker's row; "everyone" is `all`. */
internal fun pickupOptionTag(id: String?): String = "host_pickup_option_${id ?: "all"}"

/** For tests (MK-M1): a pickup's heading on the manifest. */
internal fun pickupHeaderTag(id: String): String = "host_pickup_header_$id"

/** openapi `Pickup.dayOffset`: the only value it takes, the day after the date. */
private const val NEXT_DAY = 1

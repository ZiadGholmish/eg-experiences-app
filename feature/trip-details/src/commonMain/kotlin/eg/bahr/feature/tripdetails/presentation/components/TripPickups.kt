package eg.bahr.feature.tripdetails.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import eg.bahr.core.catalog.presentation.components.SectionTitle
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.pickup_time_next_day
import eg.bahr.core.localization.generated.resources.trip_pickups_map
import eg.bahr.core.localization.generated.resources.trip_pickups_note
import eg.bahr.core.localization.generated.resources.trip_pickups_title
import eg.bahr.feature.tripdetails.model.TripPickupDto
import org.jetbrains.compose.resources.stringResource

/**
 * "Pickup points" (MK-M1), on a trip with several: each stop in route order with its usual time, and a pin that opens the
 * place in the phone's maps app. The handoff has no design for it: drawn as the day's panel is, one row per stop. The
 * note says each date's own times are shown when booking (the date + party step works them out for the date picked).
 */
@Composable
internal fun TripPickups(
    pickups: List<TripPickupDto>,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
        SectionTitle(stringResource(Res.string.trip_pickups_title))
        Text(
            text = stringResource(Res.string.trip_pickups_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(
            modifier =
                Modifier
                    .padding(top = BahrSpacing.sm)
                    .fillMaxWidth()
                    .clip(BahrTheme.shapes.card)
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag(TRIP_PICKUPS_TAG),
        ) {
            pickups.forEachIndexed { index, pickup ->
                // A phone with nothing to open a web link would throw: then the tap does nothing.
                PickupRow(pickup, onOpenMap = { runCatching { uriHandler.openUri(mapUrl(pickup)) } })
                if (index < pickups.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun PickupRow(
    pickup: TripPickupDto,
    onOpenMap: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val place = pickup.placeName?.takeIf { it.isNotBlank() } ?: pickup.city.orEmpty()
    val mapLabel = stringResource(Res.string.trip_pickups_map, place)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = BahrSize.touchTarget)
                .clickable(role = Role.Button, onClickLabel = mapLabel, onClick = onOpenMap)
                .padding(horizontal = BahrSpacing.lg, vertical = BahrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        Icon(BahrIcons.PinDrop.filled(), contentDescription = null, tint = c.primary, modifier = Modifier.size(BahrSize.iconMedium))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
            Text(text = place, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            pickup.city?.takeIf { it.isNotBlank() && pickup.placeName?.isNotBlank() == true }?.let {
                Text(text = it, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
        }
        pickupTime(pickup)?.let { Text(text = it, style = MaterialTheme.typography.titleSmall, color = c.primary) }
    }
}

/** The usual time, left to right; past midnight "00:15 (next day)". Null with no time. */
@Composable
private fun pickupTime(pickup: TripPickupDto): String? {
    val time = pickup.timeLocal?.takeIf { it.isNotBlank() }?.let(BahrFormat::ltr) ?: return null
    return if (pickup.dayOffset == NEXT_DAY) stringResource(Res.string.pickup_time_next_day, time) else time
}

/**
 * Google Maps' documented cross-platform search link, which the maps app takes where it is installed (Android) and the
 * browser otherwise. A pin at the point, from where directions are one tap.
 */
internal fun mapUrl(pickup: TripPickupDto): String = "https://www.google.com/maps/search/?api=1&query=${pickup.lat},${pickup.lng}"

/** The trip's pickups that can be chosen, in route order: shown only when there are several. */
internal val List<TripPickupDto>.shown: List<TripPickupDto>
    get() = filter { it.removed != true }.sortedBy { it.position }.takeIf { it.size > 1 }.orEmpty()

/** For tests (MK-M1). */
internal const val TRIP_PICKUPS_TAG = "trip_pickups"

private const val NEXT_DAY = 1

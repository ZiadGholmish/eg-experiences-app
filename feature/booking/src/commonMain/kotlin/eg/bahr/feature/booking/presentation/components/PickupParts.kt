package eg.bahr.feature.booking.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.designsystem.theme.BahrBorder
import eg.bahr.core.designsystem.theme.BahrElevation
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.designsystem.theme.bahrShadow
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.booking_pickup_title
import eg.bahr.core.localization.generated.resources.format_pair
import eg.bahr.core.localization.generated.resources.pickup_time_next_day
import eg.bahr.core.localization.generated.resources.ticket_value_comma
import eg.bahr.feature.booking.presentation.PickupChoice
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource

/**
 * "Pickup point", then one radio row per pickup (MK-M1): the place, and the bus's time there on the date picked. Drawn
 * as the date rows are (the handoff has no pickup design): the same ring, fill and radio. A trip with one pickup shows
 * it picked, so the traveller sees where and when they board; a trip with none shows nothing.
 */
@Composable
internal fun PickupRows(
    choices: List<PickupChoice>,
    selectedId: String?,
    date: LocalDate?,
    onSelect: (String) -> Unit,
) {
    if (choices.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(BahrSpacing.md)) {
        SectionLabel(stringResource(Res.string.booking_pickup_title))
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(BahrSpacing.sm)) {
            choices.forEach { choice ->
                PickupRow(choice, date, selected = choice.id == selectedId, onSelect = { onSelect(choice.id) })
            }
        }
    }
}

/** One pickup: `primaryContainer` ringed in `primary` when picked, else `surface` on `elevation.level1`. */
@Composable
internal fun PickupRow(
    choice: PickupChoice,
    date: LocalDate?,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val x = BahrTheme.colors
    val shape = BahrTheme.shapes.extraLarge
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (!selected) Modifier.bahrShadow(BahrElevation.Level1, shape, x) else Modifier)
                .clip(shape)
                .background(if (selected) c.primaryContainer else c.surface)
                .then(if (selected) Modifier.border(BahrBorder.selected, c.primary, shape) else Modifier)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = BahrSpacing.minTouch)
                .testTag(pickupRowTag(choice.id))
                .padding(horizontal = BahrSpacing.lg, vertical = BahrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        Radio(selected = selected, open = true)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
            Text(
                text = choice.placeName ?: choice.city.orEmpty(),
                style = MaterialTheme.typography.titleMedium,
                color = c.onSurface,
            )
            choice.city?.takeIf { choice.placeName != null }?.let {
                Text(text = it, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
            }
        }
        pickupTimeText(choice, date)?.let {
            Text(text = it, style = MaterialTheme.typography.titleSmall, color = c.primary)
        }
    }
}

/**
 * The bus's time at a pickup, left to right: "06:30"; past midnight with the next day beside it, "00:15 · Sun 11 Oct"
 * on a known [date], else "00:15 (next day)". Null when no time is known.
 */
@Composable
internal fun pickupTimeText(
    choice: PickupChoice,
    date: LocalDate?,
): String? {
    val time = choice.time?.let(BahrFormat::ltr) ?: return null
    if (!choice.nextDay) return time
    return if (date != null) {
        stringResource(Res.string.format_pair, time, BahrFormat.date(date.plus(1, DateTimeUnit.DAY)))
    } else {
        stringResource(Res.string.pickup_time_next_day, time)
    }
}

/** "Nasr City, City Stars gate 3": the city, then the place; either alone if the other is missing. */
@Composable
internal fun pickupPlaceText(choice: PickupChoice): String? {
    val place = choice.placeName
    val city = choice.city
    return if (place != null && city != null) stringResource(Res.string.ticket_value_comma, city, place) else place ?: city
}

/** For tests (MK-M1): one pickup's row. */
internal fun pickupRowTag(id: String): String = "booking_pickup_$id"

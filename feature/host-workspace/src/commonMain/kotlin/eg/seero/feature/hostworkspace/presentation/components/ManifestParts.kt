package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import eg.seero.core.designsystem.components.Overline
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.colors
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.host_boarded_at
import eg.seero.core.localization.generated.resources.host_call_guest
import eg.seero.core.localization.generated.resources.host_mark_paid
import eg.seero.core.localization.generated.resources.host_note_a11y
import eg.seero.core.localization.generated.resources.host_note_collapse
import eg.seero.core.localization.generated.resources.host_note_expand
import eg.seero.core.localization.generated.resources.host_paid
import eg.seero.core.localization.generated.resources.host_party
import eg.seero.core.localization.generated.resources.host_ref_booked
import eg.seero.core.localization.generated.resources.host_source_manual
import eg.seero.core.localization.generated.resources.host_unpaid
import eg.seero.feature.hostworkspace.model.HostTravellerDto
import eg.seero.feature.hostworkspace.presentation.parseInstant
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/**
 * One of the handoff's two stat tiles (§7): an icon, an overline, a big figure and a small one after it, on a tinted
 * `extraLarge` panel. Booked seats on `primaryContainer`, the money collected on `secondaryContainer`.
 */
@Composable
internal fun StatTile(
    icon: SeeroIcons,
    label: String,
    figure: String,
    after: String?,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clip(SeeroTheme.shapes.extraLarge)
                .background(container)
                .padding(SeeroSpacing.md)
                // One sentence for a screen reader: "Seats booked, 14 / 18".
                .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Icon(icon.filled(), contentDescription = null, tint = content, modifier = Modifier.size(SeeroSize.iconLarge))
        Overline(label)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(text = figure, style = MaterialTheme.typography.headlineMedium, color = content, maxLines = 1)
            after?.let { Text(text = it, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1) }
        }
    }
}

/**
 * The handoff's seat bar (§7): one cell per seat, booked in `primary`, held (not paid yet: they lapse unless paid) in
 * `seatHeld` (amber; the handoff's `tertiaryContainer` all but vanished on the track, M6-M6), free in `track`. Past [MAX_CELLS] seats the cells would be slivers, so the
 * bar becomes three plain segments of the same colours. Drawn in one pass, start to end (it mirrors in RTL). Hidden
 * from screen readers: [description] (the legend's words) is read instead; `null` leaves it silent, for a caller whose
 * own text already says the counts (one description per card, M6-M6).
 *
 * [compact] (M6-M6, each date of "Your dates"; the handoff has none): a thin pill ([SeeroSize.seatBarCompact]) that is
 * always proportional segments, never cells. At that height cells read as dashes, a 60-seat bus would draw 3px
 * slivers, and a list mixing an 18-seat boat with a 60-seat bus should compare fill, not cell counts. [muted] (a
 * called-off date) draws the taken seats in the disabled ink, so the date reads as no longer running at a glance;
 * booked and held merge there, which costs nothing, since a called-off date has no live holds.
 */
@Composable
internal fun SeatBar(
    booked: Int,
    held: Int,
    capacity: Int,
    description: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    muted: Boolean = false,
) {
    val bookedColor = if (muted) SeeroTheme.colors.onSurfaceDisabled else MaterialTheme.colorScheme.primary
    val heldColor = if (muted) SeeroTheme.colors.onSurfaceDisabled else SeeroTheme.colors.seatHeld
    val freeColor = SeeroTheme.colors.track
    val total = capacity.coerceAtLeast(1)
    val bookedCells = booked.coerceIn(0, total)
    val heldCells = held.coerceIn(0, total - bookedCells)
    val shape = if (compact) SeeroTheme.shapes.full else null
    val corner = SeeroTheme.shapes.extraSmall.topStart
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(if (compact) SeeroSize.seatBarCompact else SeeroSize.seatBar)
                // The compact pill rounds the bar as a whole, so its segments are plain rectangles with no notch between.
                .then(if (shape != null) Modifier.clip(shape) else Modifier)
                .clearAndSetSemantics { description?.let { contentDescription = it } }
                .drawWithCache {
                    val rtl = layoutDirection == LayoutDirection.Rtl
                    if (compact) {
                        // Booked then held, from the start edge, over the free track: a full date is one solid bar.
                        val bookedWidth = size.width * bookedCells / total
                        val heldWidth = size.width * heldCells / total
                        val bookedStart = if (rtl) size.width - bookedWidth else 0f
                        val heldStart = if (rtl) size.width - bookedWidth - heldWidth else bookedWidth
                        return@drawWithCache onDrawBehind {
                            drawRect(freeColor)
                            if (bookedWidth > 0f) drawRect(bookedColor, Offset(bookedStart, 0f), Size(bookedWidth, size.height))
                            if (heldWidth > 0f) drawRect(heldColor, Offset(heldStart, 0f), Size(heldWidth, size.height))
                        }
                    }
                    val radius = CornerRadius(corner.toPx(Size(SeeroSize.seatBar.toPx(), SeeroSize.seatBar.toPx()), this))
                    onDrawBehind {
                        fun colorAt(index: Int) =
                            when {
                                index < bookedCells -> bookedColor
                                index < bookedCells + heldCells -> heldColor
                                else -> freeColor
                            }
                        if (total <= MAX_CELLS) {
                            val gap = SeeroSize.seatBarGap.toPx()
                            val cell = (size.width - gap * (total - 1)) / total
                            for (i in 0 until total) {
                                val x = i * (cell + gap)
                                val start = if (rtl) size.width - x - cell else x
                                drawRoundRect(colorAt(i), Offset(start, 0f), Size(cell, size.height), radius)
                            }
                        } else {
                            // Three segments, each as wide as its share of the seats.
                            var x = 0f
                            listOf(bookedCells to bookedColor, heldCells to heldColor, (total - bookedCells - heldCells) to freeColor)
                                .filter { it.first > 0 }
                                .forEach { (seats, color) ->
                                    val width = size.width * seats / total
                                    val start = if (rtl) size.width - x - width else x
                                    drawRoundRect(color, Offset(start, 0f), Size(width, size.height), radius)
                                    x += width
                                }
                        }
                    }
                },
    )
}

/** Above this many seats the bar draws segments, not cells. */
internal const val MAX_CELLS = 40

/**
 * One booking on the bus (§7): the coloured initial, the name, the phone (left to right; a tap calls it) and when it was
 * booked, the reference, the seats, and PAID / UNPAID. A booking the host entered says so, and an unpaid one of those
 * offers "Mark paid" while the date is open and the server named the booking ([HostTravellerDto.id], M5-B5).
 */
@Composable
internal fun TravellerRow(
    traveller: HostTravellerDto,
    tone: SeeroBadge.Tone,
    canMarkPaid: Boolean,
    onCall: (phone: String) -> Unit,
    onMarkPaid: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(horizontal = SeeroSpacing.md, vertical = SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            val (container, content) = tone.colors()
            InitialDisc(name = traveller.name, size = SeeroSize.methodDisc, container = container, content = content)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    text = traveller.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val booked = parseInstant(traveller.bookedAt)?.let { cairoMoment(it) }
                Text(
                    text =
                        booked?.let { stringResource(Res.string.host_ref_booked, SeeroFormat.ltr(traveller.ref), it) }
                            ?: SeeroFormat.ltr(traveller.ref),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                traveller.boardedAt?.let(::parseInstant)?.let { at -> Boarded(at) }
                // MW2-M1: the group link was queued to this booking (never "received": the server cannot know that).
                traveller.groupLinkSentAt?.let(::parseInstant)?.let { at -> GroupLinkQueued(at) }
            }
            Text(
                text = stringResource(Res.string.host_party, traveller.partySize),
                style = MaterialTheme.typography.labelLarge,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
            SeeroBadge(
                props =
                    if (traveller.paid) {
                        SeeroBadge.Props(stringResource(Res.string.host_paid), SeeroBadge.Tone.Success)
                    } else {
                        SeeroBadge.Props(stringResource(Res.string.host_unpaid), SeeroBadge.Tone.Tertiary)
                    },
            )
        }
        // MN-M1: the guest's note (or the host's own on a hand booking), under the name, the row's whole width.
        traveller.note?.takeIf { it.isNotBlank() }?.let { TravellerNote(note = it, ref = traveller.ref) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            traveller.phone?.let { phone ->
                val call = stringResource(Res.string.host_call_guest, traveller.name)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
                    modifier =
                        Modifier
                            .heightIn(min = SeeroSize.touchTarget)
                            .clip(SeeroTheme.shapes.full)
                            .clickable(role = Role.Button, onClick = { onCall(phone) })
                            .padding(horizontal = SeeroSpacing.sm)
                            .clearAndSetSemantics {
                                contentDescription = call
                                onClick(label = call) {
                                    onCall(phone)
                                    true
                                }
                            }.testTag(callTag(traveller.ref)),
                ) {
                    Icon(
                        SeeroIcons.Smartphone.outlined(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(SeeroSize.iconSmall),
                    )
                    // A phone reads left to right inside Arabic too.
                    Text(
                        text = SeeroFormat.ltr(phone),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            if (traveller.manual) {
                Text(
                    text = stringResource(Res.string.host_source_manual),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canMarkPaid) {
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onMarkPaid,
                    modifier = Modifier.heightIn(min = SeeroSize.touchTarget).testTag(markPaidTag(traveller.ref)),
                ) {
                    Text(
                        stringResource(Res.string.host_mark_paid),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * A traveller's note (MN-M1): the note icon and the first [NOTE_COLLAPSED_LINES] lines; a tap shows all of it, another
 * folds it again. Folded by default so a manifest of 30 rows stays a list of names; open per booking ([ref]) across a
 * rotation or a trip to the scanner. Read out as "Note from the guest" and the note, with the tap's action named.
 */
@Composable
private fun TravellerNote(
    note: String,
    ref: String,
) {
    var expanded by rememberSaveable(ref) { mutableStateOf(false) }
    val described = stringResource(Res.string.host_note_a11y, note)
    val action = stringResource(if (expanded) Res.string.host_note_collapse else Res.string.host_note_expand)
    Row(
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .clip(SeeroTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(onClickLabel = action, role = Role.Button) { expanded = !expanded }
                .padding(SeeroSpacing.sm)
                // "Note from the guest: …", the words included: a description alone would stand in for the note's text.
                .semantics(mergeDescendants = true) { contentDescription = described }
                .testTag(noteTag(ref)),
    ) {
        Icon(
            SeeroIcons.StickyNote.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(
            text = note,
            // The guest's own words, in their own direction (an English note in the Arabic app, or the other way).
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else NOTE_COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A folded note's lines: enough to tell "kids" from "vegetarian" at a glance. */
private const val NOTE_COLLAPSED_LINES = 2

/**
 * A boarded traveller's mark (M5-M5): a green tick and "Boarded 05:12" (Cairo time, left to right). In words as well as
 * colour, so it does not rest on the green alone.
 */
@Composable
private fun Boarded(at: Instant) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        modifier =
            Modifier
                .clip(SeeroTheme.shapes.full)
                .background(SeeroTheme.colors.successContainer)
                .padding(horizontal = SeeroSpacing.sm, vertical = SeeroSpacing.xs)
                .semantics(mergeDescendants = true) {},
    ) {
        Icon(
            SeeroIcons.CheckCircle.filled(),
            contentDescription = null,
            tint = SeeroTheme.colors.success,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(
            text = stringResource(Res.string.host_boarded_at, SeeroFormat.ltr(cairoTime(at))),
            style = MaterialTheme.typography.labelMedium,
            color = SeeroTheme.colors.onSuccessContainer,
        )
    }
}

/** The avatar tints of the handoff's list, in turn. */
internal val AVATAR_TONES =
    listOf(
        SeeroBadge.Tone.Primary,
        SeeroBadge.Tone.Secondary,
        SeeroBadge.Tone.Quaternary,
        SeeroBadge.Tone.Tertiary,
        SeeroBadge.Tone.Success,
    )

internal fun callTag(ref: String) = "host_call_$ref"

internal fun markPaidTag(ref: String) = "host_mark_paid_$ref"

internal fun noteTag(ref: String) = "host_note_$ref"

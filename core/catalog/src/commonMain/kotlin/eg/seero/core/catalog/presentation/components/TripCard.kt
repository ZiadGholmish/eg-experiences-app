package eg.seero.core.catalog.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import eg.seero.core.catalog.data.LikeState
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.model.isMultiDay
import eg.seero.core.designsystem.components.ImageGround
import eg.seero.core.designsystem.components.SeatBadge
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroLikeButton
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.components.SeeroSkeletonCard
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.seeroLikeButtonWidestWidth
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.trip_nights_badge
import eg.seero.core.localization.generated.resources.waitlist_tag
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One trip in the list (handoff: "Trip cards"): photo with the trip's badge at the top start, then
 * title, the day's times with the next date, and the price with the next date's seats.
 *
 * A [SeeroCard], so it gets the `card` radius, `level1` elevation and the HighContrast outline.
 * The text sits inside the card's padding: laid flush against the card's edge, the rounded
 * corner clipped the price's first digit (M0-M2 review).
 *
 * Laid out with `start`/`end` throughout, never `left`/`right`: Arabic is the default locale, so
 * this card is mirrored for most users.
 *
 * A multi-day trip (M4-B0b) also carries a "1 night" badge at the photo's top end.
 *
 * [compact] is the card in a Home row (M4-M1a): the caller gives it a width, the title always takes
 * two lines so a row's cards line up, and the seats pill goes under the price instead of beside it,
 * where it would crowd the price on a narrow card.
 *
 * [waitlisted] (M4-M5) adds a small "Waiting list" tag beside the seats pill: the device is on the
 * waiting list of the sold-out date this card shows (see `WaitlistTags` for exactly when).
 *
 * Not [enabled] (M4-M6): the card belongs to a list being replaced (a filter switch, a new search)
 * and is drawn dimmed by its caller; it cannot be opened, and is not announced as a button.
 *
 * [like] (MP-M1) draws the heart at the photo's top end, with the trip's like count, as `TripLikes` has it; [onLike] is
 * its tap. The trip's badge and a multi-day trip's nights badge stack at the top start.
 */
@Composable
fun TripCard(
    trip: TripCardDto,
    perPersonLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    waitlisted: Boolean = false,
    enabled: Boolean = true,
    like: LikeState? = null,
    onLike: () -> Unit = {},
) {
    SeeroCard(modifier = modifier.fillMaxWidth(), onClick = if (enabled) onClick else null) {
        Box {
            CoverImage(trip)
            PhotoCorners(
                // The photo's own size: the badges never spill onto the text under it.
                modifier = Modifier.matchParentSize(),
                // The badges keep their places whatever the count does (MP-M6): see [PhotoCorners].
                heartReserve = like?.let { seeroLikeButtonWidestWidth() },
                heart =
                    like?.let {
                        {
                            SeeroLikeButton(
                                // The 48dp touch target around the drawn heart makes up the rest of the corner's gap.
                                modifier = Modifier.padding(HeartPadding),
                                props = SeeroLikeButton.Props(liked = it.liked, count = it.count, enabled = enabled, onToggle = onLike),
                            )
                        }
                    },
            ) {
                trip.badge?.label?.let { label -> SeeroBadge(props = SeeroBadge.Props(text = label, tone = badgeTone(trip.badge.tone))) }
                if (trip.isMultiDay) {
                    SeeroBadge(
                        props =
                            SeeroBadge.Props(
                                text = pluralStringResource(Res.plurals.trip_nights_badge, trip.nights, trip.nights),
                                tone = SeeroBadge.Tone.Secondary,
                            ),
                    )
                }
            }
        }

        Column(
            modifier = Modifier.padding(SeeroSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            Text(
                text = trip.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = TITLE_LINES,
                minLines = if (compact) TITLE_LINES else 1,
                overflow = TextOverflow.Ellipsis,
            )
            ScheduleRow(durationLabel = trip.durationLabel, timeRange = !trip.isMultiDay, next = trip.nextDeparture)
            val seats = trip.nextDeparture?.seatsLeft()
            Row(verticalAlignment = Alignment.CenterVertically) {
                // A narrow card (Home's card grid, MH-M1) puts "per person" under the price rather than breaking it mid-word.
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
                ) {
                    Text(
                        text =
                            SeeroFormat.money(
                                trip.price.amount,
                                trip.price.amountPiastres,
                                trip.price.currencyCode,
                                SeeroTheme.locale.isArabic,
                            ),
                        style = SeeroTheme.type.price,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        text = perPersonLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                }
                if (!compact) AvailabilityTags(seats, waitlisted)
            }
            if (compact) AvailabilityTags(seats, waitlisted)
        }
    }
}

private const val TITLE_LINES = 2

/** Around the heart's touch target, to the photo's edges. */
internal val HeartPadding = SeeroSpacing.xs

/** How far inside its box the card's heart is drawn, top and bottom: its padding, and the 48dp touch target around the 34dp pill. */
private val HeartSlop = HeartPadding + (SeeroSize.touchTarget - SeeroSize.likeButton) / 2

/**
 * The same at its sides: its padding only. Right for the widest pill the badges are laid out against (two digits, wider
 * than the 48dp target), where the target adds nothing at the sides and a badge beside it keeps its gap from the drawn
 * pill. A narrower pill (MP-M6: the round one at 0, drawn at the target's end) only leaves the badge more room.
 */
private val HeartSideSlop = HeartPadding

/**
 * What sits over a card's photo (MP-M1): the [heart] at the top end, and the [badges] (the trip's, then a multi-day
 * trip's nights) down the start, each kept whole wherever it can be (MP-M1 review round 2):
 * - a badge that fits beside the heart goes there, the badges stacking down the start;
 * - one that does not goes under the heart, across the photo, if the photo has the room (a Home grid's narrow card);
 * - only when neither works does it go beside the heart and end in "…".
 * Never below the photo: the layout is the photo's size ([BoxScope.matchParentSize] by the caller). A Layout rather
 * than a `BoxWithConstraints`: cards are lazy-list items, where subcomposition is costly.
 *
 * The badges are laid out against the heart's [heartReserve] (the button's widest below 100 likes, see [heartRoom]) or its live width if that is
 * wider, never against a narrower live width: the pill hugs its count and grows with a like (MP-M6), and a badge must
 * not hop from beside it to under it, or re-ellipsize, mid-animation.
 */
@Composable
private fun PhotoCorners(
    heart: (@Composable () -> Unit)?,
    heartReserve: Dp?,
    modifier: Modifier = Modifier,
    badges: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(badges, heart ?: {}),
        modifier = modifier,
    ) { (badgeMeasurables, heartMeasurables), constraints ->
        val inset = SeeroSpacing.md.roundToPx()
        val gap = SeeroSpacing.xs.roundToPx()
        val width = constraints.maxWidth
        val bottom = if (constraints.hasBoundedHeight) constraints.maxHeight - gap else Int.MAX_VALUE
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val heartPlaceable = heartMeasurables.firstOrNull()?.measure(loose)
        val heartWidth = heartPlaceable?.width ?: 0
        val heartRoom = heartRoom(heartWidth, heartReserve)
        val heartHeight = heartPlaceable?.height ?: 0
        val full = (width - 2 * inset).coerceAtLeast(0)
        // The heart's box is its touch target: the drawn pill sits [HeartSlop] inside it. Badges keep a gap from the pill
        // itself, not from the invisible target, so they may reach into the slop.
        val slop = if (heartPlaceable == null) 0 else HeartSlop.roundToPx()
        val sideSlop = if (heartPlaceable == null) 0 else HeartSideSlop.roundToPx()
        val beside = if (heartPlaceable == null) full else (width - inset - heartRoom + sideSlop - gap).coerceAtLeast(0)
        var besideY = inset
        var belowY = if (heartPlaceable == null) 0 else heartHeight - slop + gap
        val placed =
            badgeMeasurables.map { badge ->
                val wanted = badge.maxIntrinsicWidth(Constraints.Infinity)
                val tall = badge.minIntrinsicHeight(wanted)
                val under = maxOf(belowY, besideY)
                val goesUnder = wanted > beside && under + tall <= bottom
                val placeable = badge.measure(loose.copy(maxWidth = if (goesUnder) full else beside))
                val at = if (goesUnder) under else besideY
                if (goesUnder) belowY = at + placeable.height + gap else besideY += placeable.height + gap
                placeable to at
            }
        layout(width, if (constraints.hasBoundedHeight) constraints.maxHeight else maxOf(heartHeight, besideY, belowY)) {
            placed.forEach { (placeable, at) -> placeable.placeRelative(inset, at) }
            heartPlaceable?.placeRelative(width - heartWidth, 0)
        }
    }
}

/**
 * The room the badges leave the heart's box ([live]: the button and its [HeartPadding]): its widest below 100 likes
 * ([widest], the button alone), or [live] if that is wider (past 99). The padding is added in whole pixels per side, as
 * `Modifier.padding` rounds it, so at 10 to 99 likes the two agree to the pixel at any density (at 420dpi an `xs` side
 * is 10.5px: 11 + 11 laid out, 21 if added in dp first) and a badge never moves between 9 and 10 (MP-M6 review #1).
 */
internal fun Density.heartRoom(
    live: Int,
    widest: Dp?,
): Int = maxOf(live, widest?.let { it.roundToPx() + 2 * HeartPadding.roundToPx() } ?: 0)

/**
 * A [TripCard] still loading (M3-M14): the card itself, its photo's reserved room and a line where
 * each of its rows goes (title, schedule, price), at the loaded card's padding and gaps, so the cards
 * land where their skeletons were. [compact] as on [TripCard]: two title lines, as a Home row's card
 * always takes. Use it inside a `SeeroSkeleton`, which says "Loading" for the whole group.
 */
@Composable
fun TripCardSkeleton(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    SeeroSkeletonCard(modifier = modifier) {
        SeeroSkeletonBlock(Modifier.fillMaxWidth().aspectRatio(CoverAspectRatio))
        Column(
            modifier = Modifier.padding(SeeroSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_TITLE_WIDTH))
            if (compact) SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_TITLE_SECOND_WIDTH))
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_SCHEDULE_WIDTH))
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_PRICE_WIDTH))
        }
    }
}

// The skeleton's line lengths, as shares of the card's text width: a title, its wrapped second
// line, the schedule row and the price.
private const val SKELETON_TITLE_WIDTH = .8f
private const val SKELETON_TITLE_SECOND_WIDTH = .5f
private const val SKELETON_SCHEDULE_WIDTH = .6f
private const val SKELETON_PRICE_WIDTH = .35f

/**
 * The seats pill ("Sold out" on a full date), and after it the waiting-list tag when [waitlisted].
 * The tag uses the badge's tertiary tone, the sold-out ground, since it only ever sits on a sold-out
 * date; coral itself is for actions.
 */
@Composable
private fun AvailabilityTags(
    seats: Int?,
    waitlisted: Boolean,
) {
    if (seats == null && !waitlisted) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        seats?.let { SeatBadge(left = it) }
        if (waitlisted) {
            SeeroBadge(
                modifier = Modifier.testTag(WAITLIST_TAG),
                props = SeeroBadge.Props(text = stringResource(Res.string.waitlist_tag), tone = SeeroBadge.Tone.Tertiary),
            )
        }
    }
}

/** For tests: the "Waiting list" tag on a card. */
internal const val WAITLIST_TAG = "trip_card_waitlist_tag"

/**
 * The card photo, or its LQIP, or the bare ground. The size is reserved by the aspect ratio
 * before anything loads, so title and price never move when the photo arrives.
 */
@Composable
private fun CoverImage(trip: TripCardDto) {
    val image = trip.cardImage ?: trip.heroImage
    ImageGround(modifier = Modifier.fillMaxWidth().aspectRatio(CoverAspectRatio)) {
        // Two layers rather than Coil's `placeholder`: the LQIP is a ~1 KB `data:` URI that Coil
        // decodes locally, and it stays under the real photo, which simply draws over it.
        image?.lqip?.let { lqip ->
            AsyncImage(
                model = lqip,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        image?.let {
            AsyncImage(
                model = it.url,
                contentDescription = it.alt,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * The day's times at the start, the next date at the end. Either may be missing. [timeRange] is false
 * on a multi-day trip, whose label is words (`2 days · 1 night`), not a time range.
 */
@Composable
private fun ScheduleRow(
    durationLabel: String,
    timeRange: Boolean,
    next: NextDepartureDto?,
) {
    val date = next?.date
    if (durationLabel.isBlank() && date == null) return
    val style = MaterialTheme.typography.labelLarge
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Wraps its content rather than taking the row's free space: an LTR text box aligns its
        // text to the left, which in an Arabic row is the far end, next to the date.
        Text(
            text = durationLabel,
            // "05:00 → 22:00" comes from the server in both languages. In an RTL line the bidi
            // algorithm would draw it as "22:00 → 05:00"; times stay LTR inside RTL. A multi-day
            // label is words in the reader's language, so it keeps the line's own direction.
            style = if (timeRange) style.copy(textDirection = TextDirection.Ltr) else style,
            color = color,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        date?.let {
            Text(text = SeeroFormat.date(it), style = style, color = color, maxLines = 1)
        }
    }
}

/** Seats to show on the pill: 0 when sold out, null (no pill) when the server sent no count. */
fun NextDepartureDto.seatsLeft(): Int? = if (soldOut == true) 0 else seatsRemaining

/**
 * The contract's lowercase `Tone` to the badge's tone. A tone this build does not know (or none)
 * is the primary tint rather than a decode failure. Shared with Home's hero slides (M4-M7).
 */
fun badgeTone(tone: String?): SeeroBadge.Tone =
    when (tone) {
        "secondary" -> SeeroBadge.Tone.Secondary
        "tertiary" -> SeeroBadge.Tone.Tertiary
        "quaternary" -> SeeroBadge.Tone.Quaternary
        "success" -> SeeroBadge.Tone.Success
        else -> SeeroBadge.Tone.Primary
    }

/**
 * The handoff's card photo is 186px tall on a 390px screen, with a gutter either side. A ratio, not
 * a height, so the reserved space scales with the screen width; derived from [SeeroSpacing.gutter] so
 * it follows the token if the gutter changes.
 */
private const val HANDOFF_SCREEN_WIDTH = 390f
private const val HANDOFF_CARD_PHOTO_HEIGHT = 186f
private val CoverAspectRatio = (HANDOFF_SCREEN_WIDTH - 2 * SeeroSpacing.gutter.value) / HANDOFF_CARD_PHOTO_HEIGHT

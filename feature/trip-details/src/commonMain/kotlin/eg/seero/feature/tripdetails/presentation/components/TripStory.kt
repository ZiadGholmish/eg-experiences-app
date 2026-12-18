package eg.seero.feature.tripdetails.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import eg.seero.core.catalog.presentation.components.InitialAvatar
import eg.seero.core.catalog.presentation.components.ReviewCard
import eg.seero.core.catalog.presentation.components.SectionTitle
import eg.seero.core.catalog.presentation.components.SeeAllReviewsLink
import eg.seero.core.catalog.presentation.components.Tint
import eg.seero.core.catalog.presentation.components.colors
import eg.seero.core.catalog.presentation.components.hostSharedKey
import eg.seero.core.catalog.presentation.components.showsSeeAllReviews
import eg.seero.core.catalog.presentation.components.symbolIcon
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroSkeletonCircle
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroSharedBounds
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.host_open
import eg.seero.core.localization.generated.resources.trip_best_time
import eg.seero.core.localization.generated.resources.trip_day_note
import eg.seero.core.localization.generated.resources.trip_host_trips_run
import eg.seero.core.localization.generated.resources.trip_host_verified
import eg.seero.core.localization.generated.resources.trip_itinerary
import eg.seero.core.localization.generated.resources.trip_look_out_for
import eg.seero.core.localization.generated.resources.trip_reviews
import eg.seero.core.localization.generated.resources.trip_time_approximate
import eg.seero.core.localization.generated.resources.trip_what_to_bring
import eg.seero.core.localization.generated.resources.trip_what_to_know
import eg.seero.feature.tripdetails.model.HostDto
import eg.seero.feature.tripdetails.model.ItineraryStopDto
import eg.seero.feature.tripdetails.model.ReviewsDto
import eg.seero.feature.tripdetails.model.TipDto
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The day, in order (item 6): `time | dot | text` rows on a white panel (the handoff's `surfaceLow`, M4-M12), the dots joined by a
 * line. A stop the server marks `approximate` prints its time as "≈12:15", and the note above says
 * what the mark means. The prototype's note ("times after 12:00…") was this trip's copy; the
 * contract carries the flag per stop instead.
 */
@Composable
internal fun TripItinerary(
    stops: List<ItineraryStopDto>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        SectionTitle(stringResource(Res.string.trip_itinerary))
        if (stops.any { it.approximate }) {
            Text(
                text = stringResource(Res.string.trip_day_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(
            modifier =
                Modifier
                    .padding(top = SeeroSpacing.sm)
                    .fillMaxWidth()
                    .clip(SeeroTheme.shapes.card)
                    // The handoff's `surfaceLow` panel was a tint on a white page; on the off-white
                    // page (M4-M12) it is white, like everything raised off the page.
                    .background(ItineraryPanelColor)
                    .padding(start = SeeroSpacing.lg, end = SeeroSpacing.lg, top = SeeroSpacing.lg),
        ) {
            stops.forEachIndexed { index, stop -> StopRow(stop, isLast = index == stops.lastIndex) }
        }
    }
}

/**
 * The day while the trip loads (MV-M7): the heading is fixed copy, so it is text, and the panel is drawn for real with
 * [StopRow]-shaped rows shimmering in it (time, dot, text). The number of stops is a guess, under the heading and below
 * the fold.
 */
@Composable
internal fun TripItinerarySkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        SectionTitle(stringResource(Res.string.trip_itinerary))
        Column(
            modifier =
                Modifier
                    .padding(top = SeeroSpacing.sm)
                    .fillMaxWidth()
                    .clip(SeeroTheme.shapes.card)
                    .background(ItineraryPanelColor)
                    .padding(start = SeeroSpacing.lg, end = SeeroSpacing.lg, top = SeeroSpacing.lg),
        ) {
            repeat(ITINERARY_SKELETON_STOPS) {
                Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                    LinesSkeleton(
                        MaterialTheme.typography.labelLarge,
                        Modifier.width(timeColumnWidth()).padding(top = SeeroSpacing.xs),
                    )
                    SeeroSkeletonCircle(props = SeeroSkeletonCircle.Props(size = SeeroSize.marker))
                    LinesSkeleton(
                        MaterialTheme.typography.bodyMedium,
                        Modifier.weight(1f).padding(top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
                        widthFraction = STOP_SKELETON_FRACTION,
                    )
                }
            }
        }
    }
}

/**
 * The itinerary's time column (MV-M13, the MV-M11 follow-up): [SeeroSize.timeColumn] at the default text size, wider in
 * step with a larger one, as the date cards are (`dateCardWidth`). At a fixed 52dp the Pixel's 1.3 text size wrapped
 * "≈10:30" onto two lines. Never narrower than the default; the skeleton's column is the same width, so a stop's
 * placeholder sits where its time will.
 */
@Composable
@ReadOnlyComposable
private fun timeColumnWidth(): Dp = SeeroSize.timeColumn * LocalDensity.current.fontScale.coerceAtLeast(1f)

private const val ITINERARY_SKELETON_STOPS = 4
private const val STOP_SKELETON_FRACTION = 0.7f

@Composable
private fun StopRow(
    stop: ItineraryStopDto,
    isLast: Boolean,
) {
    val (dot, onDot) = stop.kindColors()
    Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        val time = stop.time?.let { if (stop.approximate) stringResource(Res.string.trip_time_approximate, it) else it }
        Text(
            text = time.orEmpty(),
            // Clock times stay left-to-right inside Arabic.
            style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.Ltr),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(timeColumnWidth()).padding(top = SeeroSpacing.xs),
        )
        Column(modifier = Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Marker(symbolIcon(stop.icon).filled(), dot, onDot)
            // The line runs into the next stop's dot; it is the spine of the day.
            Box(
                Modifier
                    .width(SeeroSize.connector)
                    .weight(1f)
                    // The last stop's segment is painted out in the panel's own colour.
                    .background(if (isLast) ItineraryPanelColor else MaterialTheme.colorScheme.outlineVariant),
            )
        }
        Text(
            text = stop.text.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).padding(top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
        )
    }
}

/**
 * Dot colours by the stop's kind, the seed's rule: transit stops (leaving, arriving) in the coral
 * family, meals gold, the rest teal. Coral itself is reserved for actions, so transit uses the coral
 * container's ink, `onTertiaryContainer`.
 */
@Composable
private fun ItineraryStopDto.kindColors() =
    when (kind) {
        "transit" -> MaterialTheme.colorScheme.onTertiaryContainer to MaterialTheme.colorScheme.onPrimary
        "meal" -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary
        else -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
    }

/**
 * The host card (item 8): avatar, name with the verified mark, "role · N trips run", then the host's
 * tips as tinted panels. Name and photo only: the host's phone is never on the public page, it comes
 * with a paid booking (product decision D4), so there is no call or chat button here.
 *
 * M4-M10: the host's row opens their page ([onHostClick]) when the server sent the host's slug (older
 * servers do not; the row is then not tappable), with a forward arrow saying so. The row is the
 * shared element that grows into the host page's header ([hostSharedKey]).
 */
@Composable
internal fun TripHostCard(
    host: HostDto?,
    tips: List<TipDto>,
    modifier: Modifier = Modifier,
    onHostClick: ((HostDto) -> Unit)? = null,
) {
    SeeroCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            host?.let { shown ->
                val open = onHostClick?.takeIf { shown.slug != null }
                HostRow(shown, onClick = open?.let { { it(shown) } })
            }
            tips.forEach { TipPanel(it) }
        }
    }
}

@Composable
private fun HostRow(
    host: HostDto,
    onClick: (() -> Unit)?,
) {
    val openLabel = stringResource(Res.string.host_open)
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .seeroSharedBounds(host.slug?.let(::hostSharedKey))
                .then(
                    if (onClick != null) {
                        Modifier
                            .clip(SeeroTheme.shapes.large)
                            .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onClick)
                    } else {
                        Modifier
                    },
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        InitialAvatar(
            name = host.name,
            tint = Tint.Teal,
            size = SeeroSize.avatar,
            image = host.avatar?.url,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                host.name?.let { Text(text = it, style = MaterialTheme.typography.titleMedium.byContent()) }
                if (host.verified) {
                    Icon(
                        imageVector = SeeroIcons.Verified.filled(),
                        contentDescription = stringResource(Res.string.trip_host_verified),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(SeeroSize.iconSmall),
                    )
                }
            }
            // Hidden at 0 like the host page and the hosts directory: "0 trips run" reads as a warning (GAP-M3).
            val tripsRun = host.tripsRun?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.trip_host_trips_run, it, it) }
            val meta =
                when {
                    host.role != null && tripsRun != null -> stringResource(Res.string.format_pair, host.role, tripsRun)
                    else -> host.role ?: tripsRun
                }
            meta?.let {
                Text(text = it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClick != null) {
            // Mirrored by the drawable itself in Arabic (SeeroIcons), so it always points "forward".
            Icon(
                imageVector = SeeroIcons.ArrowForward.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
        }
    }
}

/** One tip, tinted and iconed by its key, as in the prototype. An unknown key is a teal "know". */
@Composable
private fun TipPanel(tip: TipDto) {
    val (tint, icon, fallbackTitle) = tipStyle(tip.key)
    val colors = tint.colors()
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(colors.container)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Icon(icon.filled(), contentDescription = null, tint = colors.icon, modifier = Modifier.size(SeeroSize.iconMedium))
            Text(
                text = tip.title ?: stringResource(fallbackTitle),
                style = MaterialTheme.typography.labelLarge,
                color = colors.content,
            )
        }
        tip.body?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = colors.content) }
    }
}

private fun tipStyle(key: String?): Triple<Tint, SeeroIcons, StringResource> =
    when (key) {
        "bring" -> Triple(Tint.Teal, SeeroIcons.Backpack, Res.string.trip_what_to_bring)
        "best_time" -> Triple(Tint.Gold, SeeroIcons.Sunny, Res.string.trip_best_time)
        "look_out" -> Triple(Tint.Magenta, SeeroIcons.Visibility, Res.string.trip_look_out_for)
        else -> Triple(Tint.Green, SeeroIcons.Info, Res.string.trip_what_to_know)
    }

/**
 * Reviews (item 9): a "★ 4.8 · 37" pill, then one card per review with a tinted initial, the
 * author, the date and the text. The server sends the average and count it wants shown.
 *
 * M4-M11: "See all reviews" under the cards ([onSeeAll]) when there are more reviews than the preview
 * shows ([showsSeeAllReviews]). Never with the number (user decision 2026-10-12).
 */
@Composable
internal fun TripReviews(
    reviews: ReviewsDto,
    modifier: Modifier = Modifier,
    onSeeAll: (() -> Unit)? = null,
    onAuthorClick: ((publicId: String?) -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(stringResource(Res.string.trip_reviews))
            Spacer(Modifier.weight(1f))
            reviews.average?.let { average -> ReviewsPill(SeeroFormat.rating(average), reviews.count) }
        }
        // MP-M2: a reviewer whose profile is public has a tappable name.
        reviews.items.forEach { ReviewCard(it, onAuthorClick = onAuthorClick) }
        if (onSeeAll != null && showsSeeAllReviews(count = reviews.count ?: 0, previewed = reviews.items.size)) SeeAllReviewsLink(onSeeAll)
    }
}

@Composable
private fun ReviewsPill(
    average: String,
    count: Int?,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .clip(SeeroTheme.shapes.full)
                .background(c.secondaryContainer)
                .padding(horizontal = SeeroSpacing.md, vertical = SeeroSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Icon(SeeroIcons.Star.filled(), contentDescription = null, tint = c.secondary, modifier = Modifier.size(SeeroSize.iconSmall))
        Text(
            text = if (count != null) stringResource(Res.string.format_pair, average, count.toString()) else average,
            style = MaterialTheme.typography.labelLarge,
            color = c.onSecondaryContainer,
        )
    }
}

/**
 * Names arrive as typed ("Mahmoud A."): a Latin name inside an Arabic page must read in its own
 * direction, or the bidi algorithm moves its trailing period to the front.
 */
private fun TextStyle.byContent() = copy(textDirection = TextDirection.Content)

/** The itinerary panel's ground, which the last stop's connector also takes to hide itself. */
private val ItineraryPanelColor: Color
    @Composable get() = MaterialTheme.colorScheme.surface

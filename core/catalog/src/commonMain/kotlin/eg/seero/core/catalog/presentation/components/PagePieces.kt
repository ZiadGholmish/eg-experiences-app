package eg.seero.core.catalog.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.SeeroTopBar
import eg.seero.core.designsystem.components.animateTopBarSurface
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme

/*
 * Page parts two or more of the trip-area features share (moved from feature:trips when it was split, M3-M16,
 * unchanged): the list pages' back bar, a paragraph's skeleton lines, the round initial avatar, and the host's
 * shared-element key that joins the trip page's host row to the host page's header.
 */

/**
 * The app bar of a list opened from Home: a round back button, and [actions] at the end when given (MC-M1). The
 * list's title sits in the larger heading under it. Carries the status-bar inset itself (edge-to-edge; each screen handles its own
 * top inset). Since 2026-12-18 it is the design system's pinned [SeeroTopBar]: put above the list, it stays while the list
 * scrolls, and once [scrolled] says the list has moved under it, its surface and hairline divider ease in.
 *
 * Collapsing header: given a [title] (and a [leading] tile or photo), the bar shows it as the page's own header goes up
 * under the bar, [collapse] being how far it has gone (see [headerCollapse]), so the header reads as moving into the bar.
 */
@Composable
fun ListTopBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // MC-M1: buttons at the end side (a campaign's Share); none by default, so every other list's bar is unchanged.
    actions: (@Composable RowScope.() -> Unit)? = null,
    // Read here, not by the caller, so only the bar recomposes when the list starts or stops being scrolled.
    scrolled: () -> Boolean = { false },
    title: String? = null,
    collapse: () -> Float = { 0f },
    leading: (@Composable () -> Unit)? = null,
) {
    val currentScrolled by rememberUpdatedState(scrolled)
    val raised by remember { derivedStateOf { currentScrolled() } }
    SeeroTopBar(
        modifier = modifier,
        props = SeeroTopBar.Props(onBack = onBack, title = title?.takeIf { it.isNotBlank() }),
        surface = animateTopBarSurface(raised),
        reveal = collapse,
        leading = leading,
        actions = actions,
    )
}

/**
 * How far the list's first item, its header, has scrolled up under a pinned bar: 0 at rest, 1 once it has gone. A
 * plain read of the scroll position and layout: call it where the bar reads its progress (the draw phase), not in
 * composition, so scrolling never recomposes the page.
 */
fun LazyListState.headerCollapse(): Float {
    if (firstVisibleItemIndex > 0) return 1f
    val header = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return 0f
    return if (header > 0) (firstVisibleItemScrollOffset.toFloat() / header).coerceIn(0f, 1f) else 0f
}

/** Skeleton text lines, for the deck and the itinerary while they load. */
@Composable
fun TextSkeleton(
    lines: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        repeat(lines) { line ->
            // The last line is shorter, as a paragraph's is.
            val width = if (line == lines - 1) LAST_LINE_FRACTION else 1f
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = width))
        }
    }
}

/**
 * A round avatar: the photo when there is one, over the person's initial on a tinted ground (which
 * is also what shows while the photo loads, or when the backend serves none, as today for hosts).
 */
@Composable
fun InitialAvatar(
    name: String?,
    tint: Tint,
    size: Dp,
    modifier: Modifier = Modifier,
    image: String? = null,
) {
    val colors = tint.colors()
    Box(
        modifier = modifier.size(size).clip(SeeroTheme.shapes.full).background(colors.container),
        contentAlignment = Alignment.Center,
    ) {
        name?.firstOrNull()?.let {
            Text(text = it.uppercase(), style = MaterialTheme.typography.labelLarge, color = colors.content)
        }
        image?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * The shared-element key of a host's avatar and name: the trip page's host row and the host page's
 * header carry the same one, so the row grows into the header on the way in (M4-M6 motion, M4-M10).
 */
fun hostSharedKey(slug: String): String = "host:$slug"

private const val LAST_LINE_FRACTION = .6f

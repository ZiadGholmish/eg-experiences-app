package eg.seero.feature.tripdetails.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eg.seero.core.catalog.presentation.components.Photo
import eg.seero.core.catalog.presentation.media.ViewerMedia
import eg.seero.core.catalog.presentation.media.opensMediaViewer
import eg.seero.core.designsystem.components.ImageGround
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.media_video
import eg.seero.core.localization.generated.resources.trip_photo_counter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The image slider at the top of the trip page (HANDOFF screen 3, item 1): full-bleed, under the
 * status bar, with a top scrim so the bar's icons and the pinned top bar's buttons read on any photo, and a photo
 * counter at the bottom end. [items] empty leaves the reserved ground, shimmering while the trip [loading].
 *
 * Parallax (user, 2026-12-18): as the page scrolls ([scrolled], the pixels of the hero already scrolled off the top),
 * the photos move up at half the page's speed and fade toward the page's ground, clipped to the hero's box so they
 * never slide over the title. Under reduce motion they only fade: iOS's Reduce Motion asks for no parallax.
 *
 * Opened from a list (MV-M7), the card's photo (its `heroImage`, the trip's first gallery item, LQIP first) is the one
 * item until the trip lands, drawn through the same scrim and pager as the loaded gallery: when the trip arrives the
 * pager only gains pages, so the picture, the box and the scrim stay where they are. While [loading] a tap opens nothing:
 * the viewer pages through the whole gallery, which is not known yet.
 *
 * Since MV-M3 the slider is the trip's whole gallery, photos and videos in the server's order (`media`, M5-B4; M5-M2): a
 * video shows as its poster with a play badge and its running time, and never plays here. A tap on any item opens it
 * full screen, in the same order; closing the viewer turns the slider to the item the reader closed on, so the page
 * flies back to it.
 *
 * The back button and the heart (MP-M1) are not part of the hero since 2026-12-18: they are the page's pinned
 * [eg.seero.core.designsystem.components.SeeroTopBar], which stays when the hero scrolls away.
 *
 * Share is not drawn. It needs the platform share sheet (an Intent on Android, `UIActivityViewController` on iOS), i.e.
 * an expect/actual this module does not have yet, though `shareUrl` is served since M1-B5.
 */
@Composable
internal fun TripHero(
    items: List<ViewerMedia>,
    loading: Boolean,
    modifier: Modifier = Modifier,
    scrolled: () -> Int = { 0 },
) {
    val reduced = SeeroTheme.reducedMotion
    val parallax =
        Modifier.graphicsLayer {
            val offset = scrolled().toFloat()
            if (!reduced) translationY = offset * PARALLAX_SPEED
            val gone = if (size.height > 0f) (offset / size.height).coerceIn(0f, 1f) else 0f
            alpha = 1f - gone * (1f - FADED_ALPHA)
        }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(HERO_ASPECT_RATIO)
                .clipToBounds()
                .testTag(TRIP_HERO_TAG),
    ) {
        if (items.isEmpty() && loading) {
            SeeroSkeletonBlock(Modifier.fillMaxSize().then(parallax))
        } else {
            val pager = rememberPagerState { items.size }
            val scope = rememberCoroutineScope()
            val turnTo: (Int) -> Unit = { page -> scope.launch { pager.scrollToPage(page) } }
            ImageGround(modifier = Modifier.fillMaxSize().then(parallax), scrimTop = true) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    val opens = if (loading) Modifier else Modifier.opensMediaViewer(items, page, onDismiss = turnTo)
                    Box(Modifier.fillMaxSize().then(opens), contentAlignment = Alignment.Center) {
                        when (val item = items[page]) {
                            is ViewerMedia.Photo -> Photo(item.image)
                            is ViewerMedia.Video -> VideoItem(item)
                        }
                    }
                }
            }
            if (items.size > 1) {
                Text(
                    // "2 / 6" reads left to right in Arabic too: numbers stay LTR inside RTL.
                    text = SeeroFormat.ltr(stringResource(Res.string.trip_photo_counter, pager.currentPage + 1, items.size)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier =
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(SeeroSpacing.md)
                            .clip(SeeroTheme.shapes.full)
                            .background(SeeroTheme.colors.scrim)
                            .padding(horizontal = SeeroSpacing.md, vertical = SeeroSpacing.xs),
                )
            }
        }
    }
}

/**
 * A video in the slider (M5-M2): its poster (LQIP first) cropped as the photos are, a play badge in the middle and the
 * running time under it. Read out as "<alt>, Video, 0:08".
 */
@Composable
private fun BoxScope.VideoItem(item: ViewerMedia.Video) {
    // The contract always sends a poster with a video; without one the ground shows. Its alt is said once, below.
    item.poster?.let { Photo(it.copy(lqip = it.lqip ?: item.lqip, alt = null)) }
    val duration = item.durationSeconds?.let { SeeroFormat.duration(it.toLong()) }
    val spoken = listOfNotNull(item.alt, duration?.let { stringResource(Res.string.media_video, it) }).joinToString(", ")
    Column(
        modifier = Modifier.align(Alignment.Center).semantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Box(
            modifier =
                Modifier
                    .size(SeeroSize.mediaPlayBadge)
                    .clip(SeeroTheme.shapes.full)
                    .background(SeeroTheme.colors.scrim),
            contentAlignment = Alignment.Center,
        ) {
            Icon(SeeroIcons.PlayArrow.filled(), contentDescription = null, tint = SeeroTheme.colors.onMediaGround)
        }
        duration?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelMedium,
                color = SeeroTheme.colors.onMediaGround,
                modifier =
                    Modifier
                        .clip(SeeroTheme.shapes.full)
                        .background(SeeroTheme.colors.scrim)
                        .padding(horizontal = SeeroSpacing.sm, vertical = SeeroSpacing.xs)
                        .testTag(TRIP_HERO_VIDEO_DURATION_TAG),
            )
        }
    }
}

/** For tests (MV-M7): the slider's box, whose bounds must not move while the page loads. */
internal const val TRIP_HERO_TAG = "trip_hero"

/** For tests: a video's running time in the slider. */
internal const val TRIP_HERO_VIDEO_DURATION_TAG = "trip_hero_video_duration"

/** The handoff's hero is a 390x330 crop. */
private const val HERO_ASPECT_RATIO = 390f / 330f

/** The photos move at this share of the page's scroll: half speed, so they seem to lie further back. */
private const val PARALLAX_SPEED = .5f

/** How visible the photos still are when the hero has scrolled all the way off. */
private const val FADED_ALPHA = .3f

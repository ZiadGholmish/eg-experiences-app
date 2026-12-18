package eg.seero.feature.home.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import eg.seero.core.catalog.data.TripLikes
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.presentation.WaitlistTags
import eg.seero.core.catalog.presentation.components.CategoryTile
import eg.seero.core.catalog.presentation.components.Photo
import eg.seero.core.catalog.presentation.components.SectionTitle
import eg.seero.core.catalog.presentation.components.badgeTone
import eg.seero.core.catalog.presentation.components.knownSymbolIcon
import eg.seero.core.designsystem.components.ImageGround
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroAlpha
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroSharedBounds
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.home_banner_price_from
import eg.seero.core.localization.generated.resources.trips_see_all
import eg.seero.feature.home.model.HomeBannerDto
import eg.seero.feature.home.model.HomeNoteDto
import eg.seero.feature.home.model.SeeAllType
import eg.seero.feature.home.model.TripsSectionDto
import eg.seero.feature.home.navigation.HomeAction
import eg.seero.feature.home.presentation.CardsBlock
import eg.seero.feature.home.presentation.ChipsBlock
import eg.seero.feature.home.presentation.HomeBlock
import eg.seero.feature.home.presentation.showsForward
import eg.seero.feature.home.presentation.toHomeAction
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/*
 * Home's server-driven sections (PLAN §5c, M4-M1a; MH-M1: drawn by layout). Each section is a title line over
 * its layout's renderer, picked from the registry in HomeLayouts.kt. Rows scroll from the start edge, so from
 * the right in Arabic: LazyRow and HorizontalPager follow the layout direction.
 */

/**
 * One section: its optional title (with "See all" when it leads somewhere: a trips section only) over its
 * layout. The callbacks are bundled once per change into the [HomeSectionContext] the renderers read.
 */
@Composable
internal fun HomeSection(
    section: HomeBlock,
    perPersonLabel: String,
    waitlistTags: WaitlistTags,
    onTripClick: (slug: String) -> Unit,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    likes: TripLikes? = null,
    onLike: (TripCardDto) -> Unit = {},
) {
    val context =
        remember(perPersonLabel, waitlistTags, onTripClick, onAction, likes, onLike) {
            HomeSectionContext(perPersonLabel, waitlistTags, onTripClick, onAction, likes, onLike)
        }
    val seeAll = (section as? CardsBlock)?.seeAll
    Titled(
        section.title,
        modifier,
        seeAll = seeAll?.let { action -> { onAction(action) } },
        // Only a title that leads to a trip list morphs into its header (M4-M6); the hosts directory has no
        // heading to morph into (MV-M1).
        titleSharedKey = seeAll?.takeUnless { it is HomeAction.OpenHosts }?.let { rowTitleSharedKey(section.id) },
    ) {
        HomeLayoutContent(section, context)
    }
}

/** A section's content type in Home's list (M3-M11, Compose audit M1): see [HomeBlock.contentType]. */
internal fun homeSectionContentType(section: HomeBlock): String = section.contentType

/**
 * A section under its title. [seeAll], when there is one, is a "See all" link at the end of the
 * title line (primary, not coral: coral is for the screen's primary action only). [titleSharedKey]
 * lets the title morph into the opened page's heading (M4-M6).
 */
@Composable
private fun Titled(
    title: String?,
    modifier: Modifier = Modifier,
    seeAll: (() -> Unit)? = null,
    titleSharedKey: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        val heading = title?.takeIf { it.isNotBlank() }
        if (heading != null || seeAll != null) {
            Row(
                // The link's own touch padding stands in for most of the end gutter.
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = SeeroSpacing.gutter, end = if (seeAll != null) SeeroSpacing.sm else SeeroSpacing.gutter),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { heading?.let { SectionTitle(it, Modifier.seeroSharedBounds(titleSharedKey)) } }
                seeAll?.let { SeeAllLink(it) }
            }
        }
        content()
    }
}

/** "See all", at the 44dp touch minimum. */
@Composable
private fun SeeAllLink(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = SeeroSpacing.minTouch)) {
        Text(
            text = stringResource(Res.string.trips_see_all),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * Where this row's "See all" leads, or null when there is no more to see: only when the whole list
 * ([TripsSectionDto.totalItems]) is longer than the row, and the server said where it leads in a way
 * this build knows. A category row opens the category page; any other row its own list.
 */
internal fun TripsSectionDto.seeAllAction(): HomeAction? {
    val target = seeAll ?: return null
    if ((totalItems ?: 0) <= items.size || target.value.isBlank()) return null
    return when (target.type) {
        SeeAllType.CATEGORY -> HomeAction.OpenCategory(target.value, title, rowTitleSharedKey(id))
        SeeAllType.SECTION -> HomeAction.OpenSection(target.value, title, rowTitleSharedKey(id))
        SeeAllType.COLLECTION -> HomeAction.OpenCollection(target.value, title, rowTitleSharedKey(id))
        else -> null
    }
}

/**
 * The carousel: one banner a page, advancing every [SeeroMotion.CarouselAdvance] ms. A finger on it
 * holds it still (the timer starts over when it lifts), and a swipe restarts the timer from the page
 * it settles on. Dots only when there is more than one banner.
 *
 * Endless (M4-M9): the pager holds [CAROUSEL_LAPS] laps of the banners and starts mid-way, so after
 * the last slide the next one is the first again, reached going forward like every other step, not
 * by scrolling back across every slide. Either way a swipe also wraps. A page's banner is its index
 * modulo the banner count; the dots and their "Slide n of N" labels count banners, not pages.
 */
@Composable
internal fun BannerCarousel(
    banners: List<HomeBannerDto>,
    ratio: Float,
    onAction: (HomeAction) -> Unit,
) {
    val count = banners.size
    // A new banner count is a new pager: the laps are counted in banners.
    key(count) {
        val laps = carouselLaps(count)
        val pager = rememberPagerState(initialPage = carouselStartPage(count)) { count * laps }
        val scope = rememberCoroutineScope()
        var touched by remember { mutableStateOf(false) }
        if (count > 1) {
            LaunchedEffect(pager.settledPage, touched) {
                if (touched) return@LaunchedEffect
                delay(SeeroMotion.CarouselAdvance)
                val next = pager.settledPage + 1
                // Hours of idle advancing reach the last lap: back to the same banner mid-way, unseen.
                if (next >= pager.pageCount) pager.scrollToPage(carouselStartPage(count) + pager.settledPage % count)
                pager.animateScrollToPage(pager.currentPage + 1)
            }
        }
        Column(
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = SeeroSpacing.gutter),
                pageSpacing = SeeroSpacing.sm,
                // The same banner shows once a lap, so the lap is part of the key.
                key = { page -> "${banners[page % count].id}#${page / count}" },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .testTag(HOME_CAROUSEL_TAG)
                        // Screen readers hear the banners, not the laps: the pager's own collection info
                        // counts every page of every lap (M4-M9 review #3). Outermost on this node, so it
                        // wins over the pager's.
                        .semantics { collectionInfo = CollectionInfo(rowCount = 1, columnCount = count) }
                        // Watches touches on the Initial pass without consuming them, so the pager
                        // still scrolls and a banner still takes its tap. A drag alone would miss a
                        // finger resting on a slide to read it.
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                touched = true
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                } while (event.changes.any { it.pressed })
                                touched = false
                            }
                        },
            ) { page ->
                Banner(banners[page % count], ratio, onAction)
            }
            if (count > 1) {
                // A tap on a dot goes to its slide in the current lap; the timer starts over from there
                // (keyed on settledPage).
                // The dots read the live scroll position only while drawing (M4-M14), so a swipe does
                // not recompose the carousel frame by frame.
                PagerDots(
                    count = count,
                    current = pager.currentPage % count,
                    page = { pager.currentPage },
                    offset = { pager.currentPageOffsetFraction },
                ) { banner ->
                    scope.launch { pager.animateScrollToPage(pager.currentPage - pager.currentPage % count + banner) }
                }
            }
        }
    }
}

/** How many laps of [count] banners the pager holds: one when there is nothing to wrap. */
internal fun carouselLaps(count: Int): Int = if (count > 1) CAROUSEL_LAPS else 1

/** The first page shown: the first banner, half-way through the laps, so either way has room. */
internal fun carouselStartPage(count: Int): Int = count * (carouselLaps(count) / 2)

/**
 * One banner: the image at [ratio], LQIP first, with its title over a bottom scrim when it has one.
 * Tappable only when its action leads somewhere ([toHomeAction]); `none` is not a button.
 *
 * A hero slide (M4-B4 fields, HANDOFF Home → hero slider) adds its tinted badge at the top start and,
 * under the title, a white "from" price pill, the meta line and the coral forward circle at the end.
 * Each is drawn only when the server sent it; a slide without any is the plain picture with its
 * title. The forward circle is drawn only on a slide that is a button: it does what a tap on the
 * slide does, so it is part of the slide's one target rather than a second, smaller one.
 */
@Composable
private fun Banner(
    banner: HomeBannerDto,
    ratio: Float,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val action = banner.action.toHomeAction()
    val title = banner.title?.takeIf { it.isNotBlank() }
    val meta = banner.meta?.takeIf { it.isNotBlank() }
    val forward = banner.showsForward()
    val footer = banner.price != null || meta != null || forward
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(SeeroTheme.shapes.hero)
                .then(if (action != null) Modifier.clickable(role = Role.Button) { onAction(action) } else Modifier),
    ) {
        ImageGround(modifier = Modifier.matchParentSize(), scrimBottom = title != null || footer) { Photo(banner.image) }
        banner.badge?.label?.takeIf { it.isNotBlank() }?.let { label ->
            SeeroBadge(
                modifier = Modifier.align(Alignment.TopStart).padding(SeeroSpacing.md),
                props = SeeroBadge.Props(text = label, tone = badgeTone(banner.badge.tone)),
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(SeeroSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            title?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = BANNER_TITLE_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (footer) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                    banner.price?.let {
                        PricePill(
                            SeeroFormat.money(it.amount, it.amountPiastres, it.currencyCode, SeeroTheme.locale.isArabic),
                        )
                    }
                    if (meta != null) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = SeeroAlpha.onImageSecondary),
                            maxLines = BANNER_META_LINES,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        // Keeps the forward circle at the end edge.
                        Spacer(Modifier.weight(1f))
                    }
                    if (forward) ForwardCircle()
                }
            }
        }
    }
}

/** The hero slide's white price pill: "From 450 EGP" (the server's "from" price, formatted only). */
@Composable
private fun PricePill(money: String) {
    Text(
        text = stringResource(Res.string.home_banner_price_from, money),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = BANNER_PRICE_LINES,
        modifier =
            Modifier
                .clip(SeeroTheme.shapes.full)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = SeeroSpacing.md, vertical = SeeroSpacing.xs),
    )
}

/**
 * The hero slide's coral forward circle. Decorative: the whole slide is the button, and the arrow
 * mirrors itself in RTL (SeeroIcons.ArrowForward is auto-mirrored).
 */
@Composable
private fun ForwardCircle() {
    Box(
        modifier =
            Modifier
                .size(SeeroSize.heroForward)
                .clip(SeeroTheme.shapes.full)
                .background(MaterialTheme.colorScheme.tertiary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            SeeroIcons.ArrowForward.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
    }
}

/**
 * `note` (M4-M7, HANDOFF Home footer note): a primary-container panel with the server's text, after
 * the note's icon when this build has it. An unknown or absent icon is left out and the text takes
 * the full width: a stand-in dot would read as a bullet.
 */
@Composable
internal fun NotePanel(
    note: HomeNoteDto,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.lg),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        knownSymbolIcon(note.icon)?.let { icon ->
            Icon(
                icon.filled(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
        }
        Text(
            text = note.body,
            style = MaterialTheme.typography.bodyMedium,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
    }
}

/**
 * `categories`: the handoff's category row, one tinted tile per category with its caption under it,
 * scrolling from the start edge. The tile's colour is the category's `tone`. A tap opens that
 * category's page (M4-M1b), with the caption as its title until the page's facets arrive, and the
 * tile grows into the page's header (M4-M6).
 */
@Composable
internal fun CategoryTiles(
    section: ChipsBlock,
    onAction: (HomeAction) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = SeeroSpacing.gutter),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        items(section.categories, key = { it.key }, contentType = { CONTENT_CATEGORY }) { category ->
            val sharedKey = categoryTileSharedKey(section.id, category.key)
            Column(
                modifier =
                    Modifier
                        .clip(SeeroTheme.shapes.medium)
                        .clickable(role = Role.Button) { onAction(HomeAction.OpenCategory(category.key, category.label, sharedKey)) }
                        .padding(SeeroSpacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
            ) {
                CategoryTile(icon = category.icon, tone = category.tone, modifier = Modifier.seeroSharedBounds(sharedKey))
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Shared-element keys (M4-M6): one per tappable element on Home, so two elements that open the same
 * page (a category's tile and a category row's title) never claim the same key.
 */
internal fun rowTitleSharedKey(sectionId: String): String = "home-row-title:$sectionId"

internal fun categoryTileSharedKey(
    sectionId: String,
    category: String,
): String = "home-category-tile:$sectionId:$category"

// Each row holds one kind of item; named for clarity, as every lazy list here names its types.
internal const val CONTENT_BANNER = "banner"
private const val CONTENT_CATEGORY = "category"

/** For tests: Home's banner carousel (the pager). */
internal const val HOME_CAROUSEL_TAG = "home_carousel"

/**
 * Laps of the banners in the endless carousel. At one slide per [SeeroMotion.CarouselAdvance] ms, half of
 * them lasts hours even with two banners; a lap is cheap, the pager only composes the pages on screen.
 */
private const val CAROUSEL_LAPS = 1000

/** A row shows one item and a peek of the next, so it reads as scrollable. */
internal const val ROW_ITEM_WIDTH_FRACTION = .72f
private const val BANNER_TITLE_LINES = 2

/** A hero slide's meta line and price pill stay on one line each, so the forward circle keeps its place. */
private const val BANNER_META_LINES = 1
private const val BANNER_PRICE_LINES = 1

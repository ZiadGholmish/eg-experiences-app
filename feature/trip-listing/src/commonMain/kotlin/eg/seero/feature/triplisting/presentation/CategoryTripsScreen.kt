package eg.seero.feature.triplisting.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.catalog.model.FacetDto
import eg.seero.core.catalog.presentation.components.CategoryTile
import eg.seero.core.catalog.presentation.components.FacetFilterChips
import eg.seero.core.catalog.presentation.components.ListHeading
import eg.seero.core.catalog.presentation.components.ListTopBar
import eg.seero.core.catalog.presentation.components.PagedListStatus
import eg.seero.core.catalog.presentation.components.RefreshBarBelow
import eg.seero.core.catalog.presentation.components.headerCollapse
import eg.seero.core.catalog.presentation.components.listBody
import eg.seero.core.catalog.presentation.components.rememberListMotion
import eg.seero.core.catalog.presentation.components.rememberQueryStatus
import eg.seero.core.catalog.presentation.components.selectedOrder
import eg.seero.core.catalog.presentation.heartTap
import eg.seero.core.catalog.presentation.rememberThrottled
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.seeroSharedBounds
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.trip_per_person
import eg.seero.core.localization.generated.resources.trips_all_title
import eg.seero.core.localization.generated.resources.trips_empty
import eg.seero.core.localization.generated.resources.trips_filter_empty
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The category page (M4-M1b), opened from a Home category chip, a `category` banner or a category
 * row's "See all": a header with the category's tinted tile, label and trip count, the filter chips
 * (wrapping, as the handoff's Home chips do), then the trips, paged.
 *
 * [title] is the opener's label for the category, shown until the facets name it. If the server
 * turns the category down (a stale key) the page becomes "All trips" rather than an error.
 *
 * M4-M6: a chip switch keeps the cards on screen, dimmed, under a thin progress bar until the new
 * ones slide in from the tapped chip's side; the header crossfades when the category changes (the
 * facets name it, or the fallback to "All trips"). [sharedKey] is the Home element (a chip, a row's
 * title) that morphs into the header on the way in.
 */
@Composable
internal fun CategoryTripsScreen(
    category: String,
    title: String?,
    onBack: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    modifier: Modifier = Modifier,
    sharedKey: String? = null,
    onSignIn: () -> Unit = {},
    viewModel: CategoryTripsViewModel = koinViewModel(key = "category:$category") { parametersOf(category, title) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A heart tapped by a guest opens the sign-in sheet (MP-M1).
    val onLike = remember(viewModel, onSignIn) { heartTap(viewModel::toggleLike, onSignIn) }
    val trips = viewModel.trips.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    val perPersonLabel = stringResource(Res.string.trip_per_person)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SeeroSpacing.xl
    val status = trips.rememberQueryStatus()
    val chips = state.filterChips
    val motion =
        rememberListMotion(status, switchKey = state.category to state.filter, order = selectedOrder(chips, state::isSelected))
    val appendRetry = rememberThrottled(trips::retry)

    val label =
        when {
            state.category == null -> stringResource(Res.string.trips_all_title)
            else -> state.categoryFacet?.label ?: state.fallbackTitle
        }
    val facet = state.categoryFacet
    // Collapsing header (user, 2026-12-18), as the host page's: the tile and label rise into the pinned bar as the header
    // scrolls up under it. "All trips" has no tile: the label alone.
    val collapse = remember(listState) { { listState.headerCollapse() } }

    Column(modifier = modifier.fillMaxSize()) {
        ListTopBar(
            onBack = onBack,
            scrolled = { listState.canScrollBackward },
            title = label,
            collapse = collapse,
            leading = facet?.let { { CategoryTile(icon = it.icon, tone = it.tone, compact = true) } },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).testTag(CATEGORY_LIST_TAG),
            contentPadding = PaddingValues(bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(LIST_GAP),
        ) {
            val refreshing = status == PagedListStatus.Refreshing
            item(key = KEY_HEADER, contentType = KEY_HEADER) {
                // The bar goes under the chips; with none yet, under the header.
                RefreshBarBelow(visible = refreshing && chips.isEmpty(), gap = LIST_GAP) {
                    CategoryHeader(
                        facet = facet,
                        label = label,
                        totalItems = state.totalItems,
                        stale = status == PagedListStatus.Refreshing,
                        modifier = Modifier.padding(horizontal = SeeroSpacing.gutter).seeroSharedBounds(sharedKey),
                    )
                }
            }
            if (chips.isNotEmpty()) {
                item(key = KEY_CHIPS, contentType = KEY_CHIPS) {
                    RefreshBarBelow(visible = refreshing, gap = LIST_GAP) {
                        FacetFilterChips(chips, isSelected = state::isSelected, onSelect = viewModel::selectFilter)
                    }
                }
            }
            listBody(
                trips = trips,
                status = status,
                motion = motion,
                perPersonLabel = perPersonLabel,
                waitlistTags = state.waitlistTags,
                likes = state.likes,
                onLike = onLike,
                emptyMessage = { stringResource(if (state.filter != null) Res.string.trips_filter_empty else Res.string.trips_empty) },
                onRetry = viewModel::retry,
                onAppendRetry = appendRetry,
                onTripClick = onTripClick,
            )
        }
    }
}

/**
 * The category's tile (its icon on its tone's tint, the handoff's category tile), its label and the
 * trip count. The tile waits for the facets; the label can come from the opener before them.
 *
 * When the category changes (its facet arrives, or the page falls back to "All trips"), the tile and
 * label crossfade into the new ones (M4-M6); the count crossfades on its own in [ListHeading].
 */
@Composable
private fun CategoryHeader(
    facet: FacetDto?,
    label: String?,
    totalItems: Long?,
    stale: Boolean,
    modifier: Modifier = Modifier,
) {
    val fade = seeroTween<Float>()
    AnimatedContent(
        targetState = CategoryTitle(facet, label),
        // The count changes on its own: only a new tile or label crossfades the header.
        contentKey = { it.facet?.key to it.label },
        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) using SizeTransform(clip = false) },
        modifier = modifier,
    ) { title ->
        CategoryTitleRow(title.facet, title.label, totalItems, stale)
    }
}

/** What the header names: the category's facet (its tile) and label. */
private data class CategoryTitle(
    val facet: FacetDto?,
    val label: String?,
)

@Composable
private fun CategoryTitleRow(
    facet: FacetDto?,
    label: String?,
    totalItems: Long?,
    stale: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        if (facet != null) CategoryTile(icon = facet.icon, tone = facet.tone)
        ListHeading(label = label, totalItems = totalItems, stale = stale)
    }
}

/** For tests: the category page's list. */
internal const val CATEGORY_LIST_TAG = "category_list"

/** The gap between the page's items; the refresh bar is drawn in the middle of the one under the chips. */
private val LIST_GAP = SeeroSpacing.lg

// Keys of the single items, each also its item's content type (one drawing each, M3-M11).
private const val KEY_HEADER = "header"
private const val KEY_CHIPS = "chips"

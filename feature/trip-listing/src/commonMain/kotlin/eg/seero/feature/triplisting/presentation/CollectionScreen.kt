package eg.seero.feature.triplisting.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.presentation.components.ListHeading
import eg.seero.core.catalog.presentation.components.ListTopBar
import eg.seero.core.catalog.presentation.components.Photo
import eg.seero.core.catalog.presentation.components.headerCollapse
import eg.seero.core.catalog.presentation.components.listBody
import eg.seero.core.catalog.presentation.components.rememberListMotion
import eg.seero.core.catalog.presentation.components.rememberQueryStatus
import eg.seero.core.catalog.presentation.heartTap
import eg.seero.core.catalog.presentation.rememberThrottled
import eg.seero.core.designsystem.components.ImageGround
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.platform.rememberShareSheet
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroSharedBounds
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_share
import eg.seero.core.localization.generated.resources.collection_back_home
import eg.seero.core.localization.generated.resources.collection_empty
import eg.seero.core.localization.generated.resources.collection_ended_body
import eg.seero.core.localization.generated.resources.collection_ended_title
import eg.seero.core.localization.generated.resources.collection_title_fallback
import eg.seero.core.localization.generated.resources.trip_per_person
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * A campaign's page (MC-M1): the back bar with Share, then the hero picture, the title with the trip count and the
 * short text, then the trips as cards, paged, in the order staff put them. Pull to refresh reads it again from the
 * first page. A campaign the server no longer serves (NOT_FOUND: unpublished, over, or a link to none) is "This
 * campaign has ended" with a way back to Home ([onHome]). [sharedKey]: the Home row title that morphs into the heading
 * on the way in from "See all" (M4-M6).
 *
 * Text first (rule 8): the title and the cards never wait on the hero, whose space is laid out from its size before
 * it loads, LQIP first.
 */
@Composable
internal fun CollectionScreen(
    slug: String,
    title: String?,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    modifier: Modifier = Modifier,
    sharedKey: String? = null,
    onSignIn: () -> Unit = {},
    viewModel: CollectionViewModel = koinViewModel(key = "collection:$slug") { parametersOf(slug, title) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val trips = viewModel.trips.collectAsLazyPagingItems()
    val sharer = rememberShareSheet()
    // Only once the server gave the link, and never for a campaign that has ended: its link opens nothing.
    val shareUrl = state.shareUrl?.takeUnless { state.ended }
    // Here, not in the body, so the pinned bar can tell when the list has moved under it.
    val listState = rememberLazyListState()
    Column(modifier = modifier.fillMaxSize()) {
        ListTopBar(
            onBack = onBack,
            actions = if (shareUrl != null) ({ ShareButton(onClick = { anchor -> sharer.shareLink(shareUrl, anchor) }) }) else null,
            scrolled = { listState.canScrollBackward },
            // Collapsing header (2026-12-18): the campaign's title rises into the bar once its header (hero and title) has
            // scrolled up under it.
            title = state.title,
            collapse = { listState.headerCollapse() },
        )
        CollectionBody(
            state = state,
            trips = trips,
            onRefresh = viewModel::refresh,
            onRetry = viewModel::retry,
            onLike = remember(viewModel, onSignIn) { heartTap(viewModel::toggleLike, onSignIn) },
            onHome = onHome,
            onTripClick = onTripClick,
            sharedKey = sharedKey,
            listState = listState,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CollectionBody(
    state: CollectionUiState,
    trips: LazyPagingItems<TripCardDto>,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLike: (TripCardDto) -> Unit,
    onHome: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    sharedKey: String?,
    listState: LazyListState,
    modifier: Modifier = Modifier,
) {
    val perPersonLabel = stringResource(Res.string.trip_per_person)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SeeroSpacing.xl
    val status = trips.rememberQueryStatus()
    // One list, never switched: no chip order to slide from.
    val motion = rememberListMotion(status, switchKey = Unit, order = 0)
    val appendRetry = rememberThrottled(trips::retry)
    // The ended state is inside the pull too (it scrolls), so a campaign published again can be pulled back.
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        if (state.ended) {
            SeeroErrorView(
                title = stringResource(Res.string.collection_ended_title),
                message = stringResource(Res.string.collection_ended_body),
                retryLabel = stringResource(Res.string.collection_back_home),
                onRetry = onHome,
                modifier = Modifier.testTag(COLLECTION_ENDED_TAG),
            )
            return@PullToRefreshBox
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
        ) {
            // The hero is part of the header item, not an item of its own: it arrives with the first page, and an item
            // inserted above the first visible one would be scrolled out of view (the list keeps its anchor by key).
            item(key = KEY_HEADER, contentType = KEY_HEADER) {
                Header(state, sharedKey)
            }
            listBody(
                trips = trips,
                status = status,
                motion = motion,
                perPersonLabel = perPersonLabel,
                waitlistTags = state.waitlistTags,
                likes = state.likes,
                onLike = onLike,
                emptyMessage = { stringResource(Res.string.collection_empty) },
                onRetry = onRetry,
                onAppendRetry = appendRetry,
                onTripClick = onTripClick,
            )
        }
    }
}

/** The hero, then the title (the opener's until the server's arrives) with the trip count and the campaign's short text. */
@Composable
private fun Header(
    state: CollectionUiState,
    sharedKey: String?,
) {
    // A served title is required by the contract; a blank one still names the page once it has loaded.
    val label = state.title?.takeIf { it.isNotBlank() } ?: state.totalItems?.let { stringResource(Res.string.collection_title_fallback) }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg)) {
        state.hero?.let { Hero(it) }
        Column(
            modifier = Modifier.padding(horizontal = SeeroSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            // No count on an empty campaign: the empty line under it already says there are no trips (review #5).
            ListHeading(label = label, totalItems = state.totalItems?.takeIf { it > 0 }, modifier = Modifier.seeroSharedBounds(sharedKey))
            state.text?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * The campaign's picture at its own proportions (within [HERO_RATIO_MIN]..[HERO_RATIO_MAX], so a tall upload cannot
 * push the title off screen), on the ground colour until the LQIP and the photo land: its space never moves.
 */
@Composable
private fun Hero(image: ImageDto) {
    val ratio =
        if (image.width > 0 && image.height > 0) {
            (image.width.toFloat() / image.height).coerceIn(HERO_RATIO_MIN, HERO_RATIO_MAX)
        } else {
            HERO_RATIO_DEFAULT
        }
    Box(
        modifier =
            Modifier
                .padding(horizontal = SeeroSpacing.gutter)
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(SeeroTheme.shapes.hero),
    ) {
        ImageGround(modifier = Modifier.matchParentSize()) { Photo(image) }
    }
}

/**
 * Share, styled as the back button beside it (a round `primaryContainer` button): not coral, it is no booking step.
 * [onClick] gets the button's bounds in the root, for the iPad popover's arrow. Kept in a plain holder written at
 * placement, so a layout pass never recomposes anything.
 */
@Composable
private fun ShareButton(onClick: (anchor: Rect?) -> Unit) {
    val bounds = remember { BoundsHolder() }
    Box(
        modifier =
            Modifier
                .size(SeeroSpacing.minTouch)
                .onPlaced { bounds.rect = it.boundsInRoot() }
                .clip(SeeroTheme.shapes.full)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(role = Role.Button, onClick = { onClick(bounds.rect) })
                .testTag(COLLECTION_SHARE_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = SeeroIcons.IosShare.outlined(),
            contentDescription = stringResource(Res.string.action_share),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
    }
}

/** Where the Share button was last placed; read only when it is tapped. */
private class BoundsHolder {
    var rect: Rect? = null
}

internal const val COLLECTION_ENDED_TAG = "collection:ended"
internal const val COLLECTION_SHARE_TAG = "collection:share"

// Keys of the single items, each also its item's content type (one drawing each, M3-M11).
private const val KEY_HEADER = "header"

/** A hero's width over its height: no taller than square, no flatter than a 3:1 strip; 16:9 when the size is missing. */
private const val HERO_RATIO_MIN = 1f
private const val HERO_RATIO_MAX = 3f
private const val HERO_RATIO_DEFAULT = 16f / 9f

package eg.seero.feature.host.presentation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.presentation.components.ListHeading
import eg.seero.core.catalog.presentation.components.RatingSummary
import eg.seero.core.catalog.presentation.components.ReviewCard
import eg.seero.core.catalog.presentation.components.SeeAllReviewsLink
import eg.seero.core.catalog.presentation.components.listBody
import eg.seero.core.catalog.presentation.components.rememberListMotion
import eg.seero.core.catalog.presentation.components.rememberQueryStatus
import eg.seero.core.catalog.presentation.components.showsSeeAllReviews
import eg.seero.core.catalog.presentation.heartTap
import eg.seero.core.catalog.presentation.rememberThrottled
import eg.seero.core.designsystem.components.SeeroEmptyView
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroShareButton
import eg.seero.core.designsystem.components.SeeroTopBar
import eg.seero.core.designsystem.components.animateTopBarSurface
import eg.seero.core.designsystem.platform.rememberShareSheet
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.host_not_available
import eg.seero.core.localization.generated.resources.host_trips_empty
import eg.seero.core.localization.generated.resources.host_trips_heading
import eg.seero.core.localization.generated.resources.trip_per_person
import eg.seero.core.localization.generated.resources.trips_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.host.presentation.components.HostBarAvatar
import eg.seero.feature.host.presentation.components.HostHeader
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The host page (M4-M10), opened from the trip page's host card: the header (photo, name, verified
 * mark, person or company, member since, trips run), the rating summary and the newest reviews, then
 * the host's trips, paged (tap → the trip page). The handoff has no host page; it follows the trip
 * page's host card and reviews and the category page's list.
 *
 * M4-M11: "See all reviews" under the previews ([onSeeAllReviews], with the host's name) when the summary
 * counts more reviews than they show.
 *
 * Text first: the name and photo the card showed are drawn at once; the facts and the rating shimmer
 * until `getHost` answers, and the trips load beside it. The back button stays in every state, the
 * error and "not available" included: the tab bar is hidden here, and iOS has no system Back.
 *
 * Collapsing header (user, 2026-12-18): the bar is pinned, and as the header scrolls up under it the host's small photo
 * and name rise into the bar while the header's photo fades out; the bar's surface eases in once the list has moved.
 */
@Composable
internal fun HostProfileScreen(
    slug: String,
    name: String?,
    avatar: String?,
    onBack: () -> Unit,
    onTripClick: (slug: String) -> Unit,
    modifier: Modifier = Modifier,
    onSeeAllReviews: ((name: String) -> Unit)? = null,
    onSignIn: () -> Unit = {},
    onTravellerClick: ((publicId: String?) -> Unit)? = null,
    viewModel: HostProfileViewModel = koinViewModel(key = "host:$slug") { parametersOf(slug, name, avatar) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A heart tapped by a guest opens the sign-in sheet (MP-M1).
    val onLike = remember(viewModel, onSignIn) { heartTap(viewModel::toggleLike, onSignIn) }
    val trips = viewModel.trips.collectAsLazyPagingItems()
    val error = state.error
    val page =
        when {
            state.notAvailable -> HostPage.NotAvailable
            error != null && state.profile == null -> HostPage.Failed
            else -> HostPage.Shown
        }

    // Here, not in the list, so the bar can follow it: the list is one of the crossfading states below.
    val listState = rememberLazyListState()
    val collapseRange = with(LocalDensity.current) { SeeroSize.avatarLarge.toPx() }
    // How far the header's photo row has gone up under the bar: 0 at rest, 1 once it is gone.
    val collapse =
        remember(listState, collapseRange) {
            {
                if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / collapseRange).coerceIn(0f, 1f)
            }
        }
    val raised by remember(listState) { derivedStateOf { listState.canScrollBackward } }

    val sharer = rememberShareSheet()
    Column(modifier = modifier.fillMaxSize()) {
        val name = state.name
        // Share (MDL-M1): the server's link, once the profile has it; never on the error or "not available" page.
        val shareUrl = state.shareUrl?.takeIf { page == HostPage.Shown }
        SeeroTopBar(
            props = SeeroTopBar.Props(onBack = onBack, title = name.takeIf { page == HostPage.Shown }),
            surface = animateTopBarSurface(raised && page == HostPage.Shown),
            reveal = collapse,
            leading = { HostBarAvatar(name, state.avatar) },
            actions =
                if (shareUrl != null) {
                    {
                        SeeroShareButton(
                            modifier = Modifier.testTag(HOST_SHARE_TAG),
                            props = SeeroShareButton.Props(onClick = { anchor -> sharer.shareLink(shareUrl, anchor) }),
                        )
                    }
                } else {
                    null
                },
        )
        // The states crossfade, so a 404 landing after the card's name was drawn does not jump.
        val fade = seeroTween<Float>()
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
            modifier = Modifier.weight(1f),
        ) { shown ->
            when (shown) {
                HostPage.NotAvailable ->
                    SeeroEmptyView(
                        message = stringResource(Res.string.host_not_available),
                        modifier = Modifier.testTag(HOST_NOT_AVAILABLE_TAG),
                    )

                HostPage.Failed ->
                    when {
                        error == null -> Box(Modifier.fillMaxSize())
                        // M6-M4: the host's page could not be read for want of a network.
                        error.isOffline -> SeeroNoConnectionView(onRetry = viewModel::retry, ground = SeeroLottie.Ground.Background)
                        else ->
                            SeeroErrorView(
                                message = error.localizedMessage(),
                                retryLabel = stringResource(Res.string.action_retry),
                                onRetry = if (error.isRetryable) viewModel::retry else null,
                            )
                    }

                HostPage.Shown ->
                    HostPageList(
                        slug,
                        state,
                        trips,
                        listState,
                        collapse,
                        onTripClick,
                        viewModel::retryTrips,
                        onSeeAllReviews,
                        onLike,
                        onTravellerClick,
                    )
            }
        }
    }
}

/** What fills the page under the back button. */
private enum class HostPage { Shown, Failed, NotAvailable }

@Composable
private fun HostPageList(
    slug: String,
    state: HostProfileUiState,
    trips: LazyPagingItems<TripCardDto>,
    listState: LazyListState,
    collapse: () -> Float,
    onTripClick: (slug: String) -> Unit,
    onRetryTrips: () -> Unit,
    onSeeAllReviews: ((name: String) -> Unit)?,
    onLike: (TripCardDto) -> Unit,
    onTravellerClick: ((publicId: String?) -> Unit)?,
) {
    val perPersonLabel = stringResource(Res.string.trip_per_person)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + SeeroSpacing.xl
    val status = trips.rememberQueryStatus()
    // One list, never switched: no chip order to slide from.
    val motion = rememberListMotion(status, switchKey = slug, order = 0)
    val appendRetry = rememberThrottled(trips::retry)
    val padded = Modifier.padding(horizontal = SeeroSpacing.gutter)
    val profile = state.profile

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag(HOST_PAGE_TAG),
        contentPadding = PaddingValues(bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
    ) {
        item(key = KEY_HEADER, contentType = KEY_HEADER) { HostHeader(slug, state.name, state.avatar, profile, padded, collapse) }
        if (profile != null) {
            item(key = KEY_RATING, contentType = KEY_RATING) { RatingSummary(profile.rating, padded.padding(top = SeeroSpacing.sm)) }
            // Keyed by position: a review has no id in the contract (see ReviewsScreen). itemsIndexed
            // rather than a `withIndex()` copy of the list on every pass (Compose audit L2).
            itemsIndexed(
                profile.reviews,
                key = { index, _ -> "$KEY_REVIEW$index" },
                contentType = { _, _ -> CONTENT_REVIEW },
            ) { _, review ->
                Box(padded) { ReviewCard(review, onAuthorClick = onTravellerClick) }
            }
            // M4-M11, M4-M12: only under a full preview, when the summary counts more than it shows.
            if (onSeeAllReviews != null && showsSeeAllReviews(count = profile.rating.count, previewed = profile.reviews.size)) {
                item(key = KEY_SEE_ALL_REVIEWS, contentType = KEY_SEE_ALL_REVIEWS) {
                    SeeAllReviewsLink(onClick = { onSeeAllReviews(profile.name) }, modifier = padded)
                }
            }
        }
        item(key = KEY_TRIPS_HEADING, contentType = KEY_TRIPS_HEADING) {
            ListHeading(
                label = state.name?.let { stringResource(Res.string.host_trips_heading, it) } ?: stringResource(Res.string.trips_title),
                totalItems = state.totalTrips,
                modifier = padded.padding(top = SeeroSpacing.lg),
            )
        }
        listBody(
            trips = trips,
            status = status,
            motion = motion,
            perPersonLabel = perPersonLabel,
            waitlistTags = state.waitlistTags,
            likes = state.likes,
            onLike = onLike,
            emptyMessage = { stringResource(Res.string.host_trips_empty) },
            onRetry = onRetryTrips,
            onAppendRetry = appendRetry,
            onTripClick = onTripClick,
        )
    }
}

/** For tests: the host page's list, its "not available" state and the bar's Share button. */
internal const val HOST_PAGE_TAG = "host_page"
internal const val HOST_NOT_AVAILABLE_TAG = "host_not_available"
internal const val HOST_SHARE_TAG = "host_share"

/** Prefixed: a LazyColumn key must be unique across the header, the reviews and the trips (`trip:<slug>`). */
private const val KEY_HEADER = "host-header"
private const val KEY_RATING = "host-rating"
private const val KEY_REVIEW = "host-review:"
private const val KEY_TRIPS_HEADING = "host-trips-heading"
private const val KEY_SEE_ALL_REVIEWS = "host-see-all-reviews"

/** The single items' content types are their keys (one drawing each, M3-M11); the reviews share this one. */
private const val CONTENT_REVIEW = "review"

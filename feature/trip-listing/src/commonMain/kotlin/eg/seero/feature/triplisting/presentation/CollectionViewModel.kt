package eg.seero.feature.triplisting.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import eg.seero.core.catalog.data.FIRST_PAGE
import eg.seero.core.catalog.data.TripHearts
import eg.seero.core.catalog.data.TripLikes
import eg.seero.core.catalog.data.TripPagingConfig
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.presentation.Throttle
import eg.seero.core.catalog.presentation.WaitlistTags
import eg.seero.core.catalog.presentation.collectTripLikes
import eg.seero.core.catalog.presentation.collectWaitlistTags
import eg.seero.core.catalog.presentation.distinctTrips
import eg.seero.core.catalog.presentation.toggle
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.triplisting.data.CollectionTripsPagingSource
import eg.seero.feature.triplisting.data.TripListingRepository
import eg.seero.feature.triplisting.model.CollectionDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A campaign's page (MC-M1). [title] is the opener's (a Home row's) until the first page names the campaign; a banner
 * or a link knows none. [text], [hero] and [shareUrl] arrive with the first page; Share shows once [shareUrl] is known.
 *
 * [ended]: the server said NOT_FOUND, which for a campaign means it is not live (unpublished, over, not started) or the
 * link names none. The page then says "This campaign has ended" with a way back to Home, whatever cards it had.
 * [refreshing]: a pull to refresh is under way, until the first page answers.
 */
internal data class CollectionUiState(
    val title: String?,
    val text: String? = null,
    val hero: ImageDto? = null,
    val shareUrl: String? = null,
    val totalItems: Long? = null,
    val ended: Boolean = false,
    val refreshing: Boolean = false,
    val waitlistTags: WaitlistTags = WaitlistTags.None,
    /** The hearts on the cards (MP-M1), as every screen shows them. */
    val likes: TripLikes = TripLikes.None,
)

/** Every trip of one campaign ([slug]), paged, in the order staff put them. */
internal class CollectionViewModel(
    slug: String,
    title: String?,
    repository: TripListingRepository,
    waitlists: WaitlistMemory,
    // The hearts (MP-M1): the app's TripLikeStore; none in tests that do not look at them.
    private val hearts: TripHearts = TripHearts.None,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CollectionUiState(title = title))
    val uiState: StateFlow<CollectionUiState> = _uiState.asStateFlow()

    /** Lets [retry] and [refresh] load the list again from page 0: each invalidation makes a fresh source. */
    private val sources =
        InvalidatingPagingSourceFactory {
            CollectionTripsPagingSource(repository, slug, ::onAnswer)
        }

    /** A burst of Retry taps is one request (M4-M6). */
    private val retries = Throttle(viewModelScope)

    val trips: Flow<PagingData<TripCardDto>> =
        // A lambda, not the factory itself: common metadata does not see the factory as a function type.
        Pager(TripPagingConfig, pagingSourceFactory = { sources() })
            .flow
            .distinctTrips()
            .cachedIn(viewModelScope)

    /** Retry, from the first page's error: loads the list again. Throttled. */
    fun retry() = retries.attempt { sources.invalidate() }

    /** Pull to refresh: the campaign again from its first page; the indicator stays until that page answers. */
    fun refresh() {
        _uiState.update { it.copy(refreshing = true) }
        sources.invalidate()
    }

    /** A tap on [trip]'s heart; false for a guest, whom the screen offers the sign-in sheet (MP-M1). */
    fun toggleLike(trip: TripCardDto): Boolean = hearts.toggle(trip, _uiState.value.likes)

    private fun onAnswer(
        page: Int,
        result: AppResult<CollectionDto>,
    ) {
        when {
            // The header is the same on every page; page 0's is the one read after each (re)load. A live answer
            // after "ended" (republished, then pulled) shows the campaign again.
            result is AppResult.Success && page == FIRST_PAGE ->
                _uiState.update {
                    val collection = result.data
                    it.copy(
                        title = collection.title,
                        text = collection.text?.takeIf(String::isNotBlank),
                        hero = collection.hero,
                        shareUrl = collection.shareUrl.takeIf(String::isNotBlank),
                        totalItems = collection.trips.totalItems,
                        ended = false,
                        refreshing = false,
                    )
                }

            // On any page: a next page that 404s would otherwise offer a retry that can never succeed.
            result is AppResult.Failure && result.error.isNotFound() -> _uiState.update { it.copy(ended = true, refreshing = false) }

            page == FIRST_PAGE -> _uiState.update { it.copy(refreshing = false) }
        }
    }

    init {
        collectWaitlistTags(waitlists) { tags -> _uiState.update { it.copy(waitlistTags = tags) } }
        collectTripLikes(hearts) { likes -> _uiState.update { it.copy(likes = likes) } }
    }
}

/** Branch on the contract's code, never the status or the message (mobile-app CLAUDE.md rule 5). */
private fun AppError.isNotFound(): Boolean = this is AppError.Api && code == ApiErrorCodes.NOT_FOUND

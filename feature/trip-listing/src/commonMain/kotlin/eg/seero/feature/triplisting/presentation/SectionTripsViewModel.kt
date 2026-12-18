package eg.seero.feature.triplisting.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import eg.seero.core.catalog.data.TripHearts
import eg.seero.core.catalog.data.TripLikes
import eg.seero.core.catalog.data.TripPagingConfig
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.presentation.Throttle
import eg.seero.core.catalog.presentation.WaitlistTags
import eg.seero.core.catalog.presentation.collectTripLikes
import eg.seero.core.catalog.presentation.collectWaitlistTags
import eg.seero.core.catalog.presentation.distinctTrips
import eg.seero.core.catalog.presentation.toggle
import eg.seero.core.common.result.AppResult
import eg.seero.feature.triplisting.data.SectionTripsPagingSource
import eg.seero.feature.triplisting.data.TripListingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A Home row's "See all" (M4-M1b). [title] is the row's, carried through navigation because
 * `GET /home/sections/{id}/trips` does not return it; [totalItems] is the list's length from its
 * first page.
 */
internal data class SectionTripsUiState(
    val title: String?,
    val totalItems: Long? = null,
    val waitlistTags: WaitlistTags = WaitlistTags.None,
    /** The hearts on the cards (MP-M1), as every screen shows them. */
    val likes: TripLikes = TripLikes.None,
)

/** Every trip of one Home `trips` section, paged, in the row's order. */
internal class SectionTripsViewModel(
    sectionId: String,
    title: String?,
    repository: TripListingRepository,
    waitlists: WaitlistMemory,
    // The hearts (MP-M1): the app's TripLikeStore; none in tests that do not look at them.
    private val hearts: TripHearts = TripHearts.None,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SectionTripsUiState(title = title))
    val uiState: StateFlow<SectionTripsUiState> = _uiState.asStateFlow()

    /** Lets [retry] load the list again from page 0: each invalidation makes a fresh source. */
    private val sources =
        InvalidatingPagingSourceFactory {
            SectionTripsPagingSource(repository, sectionId) { result ->
                if (result is AppResult.Success) _uiState.update { it.copy(totalItems = result.data.totalItems) }
            }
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

    /** A tap on [trip]'s heart; false for a guest, whom the screen offers the sign-in sheet (MP-M1). */
    fun toggleLike(trip: TripCardDto): Boolean = hearts.toggle(trip, _uiState.value.likes)

    init {
        collectWaitlistTags(waitlists) { tags -> _uiState.update { it.copy(waitlistTags = tags) } }
        collectTripLikes(hearts) { likes -> _uiState.update { it.copy(likes = likes) } }
    }
}

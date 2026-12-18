package eg.seero.feature.triplisting.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import co.touchlab.kermit.Logger
import eg.seero.core.catalog.data.TripHearts
import eg.seero.core.catalog.data.TripLikes
import eg.seero.core.catalog.data.TripListPagingSource
import eg.seero.core.catalog.data.TripPagingConfig
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.catalog.model.FILTER_ALL
import eg.seero.core.catalog.model.FacetDto
import eg.seero.core.catalog.model.FacetType
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.catalog.presentation.Throttle
import eg.seero.core.catalog.presentation.WaitlistTags
import eg.seero.core.catalog.presentation.collectTripLikes
import eg.seero.core.catalog.presentation.collectWaitlistTags
import eg.seero.core.catalog.presentation.distinctTrips
import eg.seero.core.catalog.presentation.isValidationFailure
import eg.seero.core.catalog.presentation.toggle
import eg.seero.core.common.result.AppResult
import eg.seero.feature.triplisting.data.TripListingRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * The category page (M4-M1b): `GET /trips?category=<key>&filter=<key>`, paged.
 *
 * [category] is the category asked for, or null once the server has turned it down (a stale key, see
 * [CategoryTripsViewModel]); [filter] is the active filter chip's key, null for "all". [facets] and
 * [totalItems] come from the current query's first page, and stay from the previous query until the
 * new one answers, so the chips do not blink out on every tap.
 *
 * [fallbackTitle] is what the opener already knew (a chip's label, a row's title), shown until the
 * facets name the category. [categoryAccepted] is true once a page of [category] has loaded, so a
 * later 400 can only be about the filter.
 */
internal data class CategoryTripsUiState(
    val category: String?,
    val filter: String? = null,
    val facets: List<FacetDto> = emptyList(),
    val totalItems: Long? = null,
    val fallbackTitle: String? = null,
    val categoryAccepted: Boolean = false,
    val waitlistTags: WaitlistTags = WaitlistTags.None,
    /** The hearts on the cards (MP-M1), as every screen shows them. */
    val likes: TripLikes = TripLikes.None,
) {
    /** The category's own chip: its label, icon and tone make the header. Matched on type and key. */
    val categoryFacet: FacetDto?
        get() = category?.let { key -> facets.firstOrNull { it.type == FacetType.CATEGORY && it.key == key } }

    /** The filter chips, in the served order. Category chips are not drawn here: the page is one category. */
    val filterChips: List<FacetDto>
        get() = facets.filter { it.type == FacetType.FILTER && !it.key.isNullOrBlank() }

    /** Whether [chip] is the active filter. Local, so a tap shows at once, before the server confirms it. */
    fun isSelected(chip: FacetDto): Boolean = chip.key == (filter ?: FILTER_ALL)
}

/** What one query asks `GET /trips` for. */
private data class CategoryQuery(
    val category: String?,
    val filter: String?,
)

/** One load of a query: [attempt] goes up on Retry, so the same query loads again from page 0. */
private data class CategoryLoad(
    val query: CategoryQuery,
    val attempt: Int,
)

/**
 * A stale or unknown key (a banner or link authored before a category was removed) is answered with
 * 400 VALIDATION_FAILED, which does not say which key it refused (and the message is never parsed).
 * Once the category has loaded, only the filter can be the stale one, so only the filter is dropped;
 * before that, both are, and the page shows every trip instead of an error. Each step drops
 * something, so it ends after at most two retries with the unfiltered list (or its error).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CategoryTripsViewModel(
    category: String,
    title: String?,
    private val repository: TripListingRepository,
    waitlists: WaitlistMemory,
    // The hearts (MP-M1): the app's TripLikeStore; none in tests that do not look at them.
    private val hearts: TripHearts = TripHearts.None,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CategoryTripsUiState(category = category, fallbackTitle = title))
    val uiState: StateFlow<CategoryTripsUiState> = _uiState.asStateFlow()

    /** Bumped by [retry]: the failed first page loads again. */
    private val attempts = MutableStateFlow(0)

    /** A burst of Retry taps is one request (M4-M6). */
    private val retries = Throttle(viewModelScope)

    /**
     * The trips of the current query, a page at a time. A new query (a chip tap, the fallback) starts
     * a new Pager, so the list starts over at page 0. The same query twice is not asked again
     * (`distinctUntilChanged`); taps faster than the answers collapse to the last one, whose Pager
     * replaces (and cancels) the one before (`flatMapLatest`).
     */
    val trips: Flow<PagingData<TripCardDto>> =
        combine(_uiState.map { CategoryQuery(it.category, it.filter) }, attempts, ::CategoryLoad)
            .distinctUntilChanged()
            .flatMapLatest { (query, _) ->
                Pager(TripPagingConfig) {
                    TripListPagingSource(repository, query.category, query.filter) { onFirstPage(query, it) }
                }.flow
                // Paging's presenter keeps the previous query's cards until the new first page arrives;
                // the screen shows them dimmed under a progress bar until then, and then the new cards
                // or the error with its retry (see `PagedListStatus`).
            }.distinctTrips()
            .cachedIn(viewModelScope)

    /** A tap on [trip]'s heart; false for a guest, whom the screen offers the sign-in sheet (MP-M1). */
    fun toggleLike(trip: TripCardDto): Boolean = hearts.toggle(trip, _uiState.value.likes)

    init {
        collectWaitlistTags(waitlists) { tags -> _uiState.update { it.copy(waitlistTags = tags) } }
        collectTripLikes(hearts) { likes -> _uiState.update { it.copy(likes = likes) } }
    }

    /** Retry, from the first page's error: loads the current query again. Throttled. */
    fun retry() = retries.attempt { attempts.update { it + 1 } }

    /** A filter chip tapped. Tapping the active one (or "all") clears the filter. */
    fun selectFilter(key: String) {
        _uiState.update { state ->
            val cleared = key == FILTER_ALL || key == state.filter
            val filter = if (cleared) null else key
            // The count belongs to the query; the chips stay (with their old counts) until it answers.
            if (filter == state.filter) state else state.copy(filter = filter, totalItems = null)
        }
    }

    private fun onFirstPage(
        query: CategoryQuery,
        result: AppResult<TripPageDto>,
    ) {
        _uiState.update { state ->
            // An answer for a query the user has already moved on from changes nothing.
            if (CategoryQuery(state.category, state.filter) != query) return@update state
            when (result) {
                is AppResult.Success ->
                    state.copy(
                        facets = result.data.facets,
                        totalItems = result.data.totalItems,
                        categoryAccepted = state.categoryAccepted || query.category != null,
                    )

                is AppResult.Failure ->
                    when {
                        // Any other failure is the list's error state, with its retry.
                        !result.error.isValidationFailure() -> state

                        // The category has loaded before, so the server refused the filter: drop just that.
                        query.filter != null && state.categoryAccepted -> {
                            log.w { "Filter ${query.filter} refused; showing the whole category" }
                            state.copy(filter = null, totalItems = null)
                        }

                        query.category != null || query.filter != null -> {
                            log.w { "Category ${query.category} / filter ${query.filter} refused; showing every trip" }
                            state.copy(category = null, filter = null, totalItems = null)
                        }

                        // Nothing left to drop: the unfiltered list's error, never another request.
                        else -> state
                    }
            }
        }
    }

    private companion object {
        val log = Logger.withTag("CategoryTrips")
    }
}

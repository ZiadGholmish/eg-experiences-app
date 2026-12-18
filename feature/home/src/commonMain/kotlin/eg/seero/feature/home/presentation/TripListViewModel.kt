package eg.seero.feature.home.presentation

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
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.home.data.HomeRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Home: the server-driven [sections] (M4-M1a: banners, trip rows, categories; M4-M7: notes; MH-M1: hosts, departures,
 * reviews, each drawn by its layout; in the server's order,
 * only the ones this build draws) above the full list of trips, which is paged
 * ([TripListViewModel.trips], M4-M1b) and so carries its own loading and error states.
 *
 * The two reads are independent. Home's sections are extra, so a failed `/home` only leaves them out
 * (and is logged), and never takes the list down with it.
 *
 * M4-M1: the list has the handoff's filter chips. [filter] is the active chip's key (null for "all");
 * [facets] and [totalItems] come from the current filter's first page, and stay from the previous one
 * until the new one answers, so the chips do not blink out on every tap. [listAnswered] is true once a
 * first page has loaded: from then on a loading or failed list is drawn inside the page (under the
 * chips, so a filter can always be changed back), never as the whole screen.
 *
 * MH-M2: [refreshing] is a pull to refresh under way, until both `/home` and the list's first page have answered
 * (never set by the first load). [keepsCards]: the list's current read was started by a pull over cards that are the
 * current filter's own answer, so the screen keeps them on screen while it loads and if it fails, rather than dimming
 * them or replacing them with the error. [cardsAreCurrent] says whether they are (review #1): Paging still holds an
 * earlier filter's cards while a chip's first page loads or after it failed, and those must never show under the new
 * chip, so a pull then reloads as a chip does (dimmed, or the error with its Retry).
 */
internal data class TripListUiState(
    val awaitingHome: Boolean = true,
    /** Home's sections as drawn (MH-M1: layout resolved and checked, see [parseHomeSections]). */
    val sections: List<HomeBlock> = emptyList(),
    /** Which cards carry the "Waiting list" tag (M4-M5), in the rows and the list alike. */
    val waitlistTags: WaitlistTags = WaitlistTags.None,
    /** The hearts on the cards (MP-M1), as every screen shows them. */
    val likes: TripLikes = TripLikes.None,
    val filter: String? = null,
    val facets: List<FacetDto> = emptyList(),
    val totalItems: Long? = null,
    val listAnswered: Boolean = false,
    val refreshing: Boolean = false,
    val keepsCards: Boolean = false,
    val cardsAreCurrent: Boolean = false,
) {
    /** The filter chips, in the served order. Category facets are Home's category tiles, not chips. */
    val filterChips: List<FacetDto>
        get() = facets.filter { it.type == FacetType.FILTER && !it.key.isNullOrBlank() }

    /** Whether [chip] is the active filter. Local, so a tap shows at once, before the server confirms it. */
    fun isSelected(chip: FacetDto): Boolean = chip.key == (filter ?: FILTER_ALL)
}

/**
 * How long a loaded list waits for Home's sections before it shows without them. Long enough for
 * `/home` on a normal connection (it is a small read run alongside `/trips`), short next to the
 * request timeout a slow one would otherwise cost.
 *
 * One loading state covers both reads, which run in parallel, so sections usually land with the list
 * rather than pushing it down after it shows; [TripListUiState.awaitingHome] holds it for at most
 * this long, so a slow `/home` cannot keep a list that has arrived behind a spinner (text first on a
 * slow network). Sections that come later are inserted above the list.
 */
internal const val HOME_WAIT_MILLIS = 1_200L

/**
 * A pull to refresh in flight (MH-M2): which of its two reads have answered, and the first failure among them,
 * so one pull says at most one thing however many reads failed.
 */
private data class PullProgress(
    val homeAnswered: Boolean = false,
    val listAnswered: Boolean = false,
    val error: AppError? = null,
) {
    val done: Boolean get() = homeAnswered && listAnswered
}

/** One load of the list: [filter] (null = all), [attempt] going up on Retry so the same filter loads again. */
private data class HomeListLoad(
    val filter: String?,
    val attempt: Int,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class TripListViewModel(
    private val repository: HomeRepository,
    waitlists: WaitlistMemory,
    // The hearts (MP-M1): the app's TripLikeStore; none in tests that do not look at them.
    private val hearts: TripHearts = TripHearts.None,
    // Where a failed pull to refresh says so (MH-M2): the app's one outlet, injected by homeModule. A private one in
    // tests that do not look at it, whose messages go nowhere.
    private val errors: AppErrorController = AppErrorController(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(TripListUiState())
    val uiState: StateFlow<TripListUiState> = _uiState.asStateFlow()

    /** Bumped by [refresh]: the list starts over from page 0, on the same filter. */
    private val attempts = MutableStateFlow(0)

    /**
     * "All trips", a page at a time (AndroidX Paging). Its own flow rather than a field of [uiState]:
     * Paging's presenter, in the screen, is what turns it into items and load states.
     *
     * A new filter (a chip tap) starts a new Pager, so the list starts over at page 0. The same load
     * twice is not asked again (`distinctUntilChanged`); taps faster than the answers collapse to the
     * last one, whose Pager replaces (and cancels) the one before (`flatMapLatest`), as on the
     * category page (M4-M6).
     */
    val trips: Flow<PagingData<TripCardDto>> =
        combine(_uiState.map { it.filter }, attempts, ::HomeListLoad)
            .distinctUntilChanged()
            .flatMapLatest { load ->
                Pager(TripPagingConfig) {
                    TripListPagingSource(repository, filter = load.filter) { onFirstPage(load.filter, it) }
                }.flow
            }.distinctTrips()
            .cachedIn(viewModelScope)

    /** Ends the wait for `/home` after [HOME_WAIT_MILLIS]; cancelled when `/home` answers first. */
    private var homeWait: Job? = null

    /** The `/home` read in flight. A newer [refresh] cancels it, so a stale answer cannot land last. */
    private var homeRead: Job? = null

    /** The pull to refresh under way, or null (MH-M2). Read and written on the main thread, as the jobs above. */
    private var pull: PullProgress? = null

    /** A tap on [trip]'s heart; false for a guest, whom the screen offers the sign-in sheet (MP-M1). */
    fun toggleLike(trip: TripCardDto): Boolean = hearts.toggle(trip, _uiState.value.likes)

    init {
        loadHome()
        viewModelScope.launch {
            // Home opens on every start, so an email left on a date that has since run is not kept on
            // the device just because its trip page was never opened again (nor an older build's phone
            // joins, which this also erases: M4-M13).
            waitlists.forgetPassed()
        }
        collectWaitlistTags(waitlists) { tags -> _uiState.update { it.copy(waitlistTags = tags) } }
        collectTripLikes(hearts) { likes -> _uiState.update { it.copy(likes = likes) } }
    }

    /** A burst of Retry taps is one reload (M4-M6). */
    private val retries = Throttle(viewModelScope)

    /**
     * Retry, from the list's error: reads Home again and starts the list over, on the same filter.
     * Throttled.
     */
    fun refresh() =
        retries.attempt {
            _uiState.update { it.copy(keepsCards = false) }
            attempts.update { it + 1 }
            loadHome()
        }

    /**
     * Pull to refresh (MH-M2): `/home` again (every section is in it, rails included) and "All trips" from its first
     * page, on the same filter. Not behind Retry's throttle, which would leave the indicator turning with nothing
     * loading; a second pull while one is under way is ignored instead. What is shown stays until the answers replace
     * it, and a failure keeps it and says so once, through the app's message host.
     */
    fun pullToRefresh() {
        if (_uiState.value.refreshing) return
        pull = PullProgress()
        _uiState.update { it.copy(refreshing = true, keepsCards = it.cardsAreCurrent) }
        attempts.update { it + 1 }
        loadHome()
    }

    /**
     * A filter chip tapped. Tapping the active one (or "all") clears the filter. Only the list reloads:
     * Home's sections stay as they are, and the list does not wait for `/home` again.
     */
    fun selectFilter(key: String) {
        _uiState.update { state ->
            val cleared = key == FILTER_ALL || key == state.filter
            val filter = if (cleared) null else key
            // The count belongs to the filter; the chips stay (with their old counts) until it answers. A new filter's
            // cards are the chip's to show (dimmed, then sliding in), not a pull's.
            if (filter == state.filter) {
                state
            } else {
                state.copy(filter = filter, totalItems = null, keepsCards = false, cardsAreCurrent = false)
            }
        }
    }

    private fun onFirstPage(
        filter: String?,
        result: AppResult<TripPageDto>,
    ) {
        // A refused filter is not an answer: the list loads again without it, and that read answers the pull.
        val refusedFilter = filter != null && result is AppResult.Failure && result.error.isValidationFailure()
        // Before the filter check below: a chip tapped during a pull still ends it, with that chip's first page.
        if (!refusedFilter) answerPull { it.copy(listAnswered = true, error = it.error ?: result.errorOrNull()) }
        _uiState.update { state ->
            // An answer for a filter the user has already moved on from changes nothing.
            if (state.filter != filter) return@update state
            when (result) {
                is AppResult.Success ->
                    state.copy(
                        facets = result.data.facets,
                        totalItems = result.data.totalItems,
                        listAnswered = true,
                        cardsAreCurrent = true,
                    )

                // A filter key the server no longer knows (chips come from its own facets, so only
                // across a deploy): show every trip rather than an error. Without a filter there is
                // nothing to drop, and the error stays the list's.
                is AppResult.Failure ->
                    if (filter != null && result.error.isValidationFailure()) {
                        log.w { "Filter $filter refused; showing every trip" }
                        state.copy(filter = null, totalItems = null, keepsCards = false, cardsAreCurrent = false)
                    } else if (state.keepsCards) {
                        // A pull's reload failed: the cards on screen are still this filter's earlier answer.
                        state
                    } else {
                        // The list's error replaces whatever Paging holds.
                        state.copy(cardsAreCurrent = false)
                    }
            }
        }
    }

    private fun loadHome() {
        homeRead?.cancel()
        homeWait?.cancel()
        // The list waits for `/home` only before it has first shown. After that a reload (Retry under
        // the chips) keeps the page as it is, and the sections are swapped in when they arrive.
        if (_uiState.value.listAnswered) {
            homeWait = null
        } else {
            _uiState.update { it.copy(awaitingHome = true) }
            homeWait = launchHomeWait()
        }
        homeRead =
            viewModelScope.launch {
                val result = repository.home()
                homeWait?.cancel()
                when (result) {
                    is AppResult.Success -> {
                        val sections = parseHomeSections(result.data.sections) { log.w { it } }
                        _uiState.update { it.copy(awaitingHome = false, sections = sections) }
                    }

                    is AppResult.Failure -> {
                        // Not shown to the user: the list below is the page, the sections are extra.
                        // Whatever sections were already on screen stay.
                        log.w { "Home sections not loaded: ${result.error}" }
                        _uiState.update { it.copy(awaitingHome = false) }
                    }
                }
                // Any `/home` answer after a pull began is that pull's: a Retry in between cancels the pull's read
                // and its own answers instead.
                answerPull { it.copy(homeAnswered = true, error = it.error ?: result.errorOrNull()) }
            }
    }

    /** Records one of the pull's answers; on the last one the indicator stops, and a failure says so (once). */
    private fun answerPull(answer: (PullProgress) -> PullProgress) {
        val before = pull ?: return
        val after = answer(before)
        if (!after.done) {
            pull = after
            return
        }
        pull = null
        _uiState.update { it.copy(refreshing = false) }
        // The error's own line, so no route to the server reads as the app's usual "No connection".
        after.error?.let(errors::show)
    }

    private fun launchHomeWait(): Job =
        viewModelScope.launch {
            delay(HOME_WAIT_MILLIS)
            _uiState.update { it.copy(awaitingHome = false) }
        }

    private companion object {
        val log = Logger.withTag("Home")
    }
}

private fun AppResult<*>.errorOrNull(): AppError? = (this as? AppResult.Failure)?.error

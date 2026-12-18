package eg.seero.feature.hostworkspace.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.Pager
import androidx.paging.PagingData
import androidx.paging.cachedIn
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.hostworkspace.data.HostPayoutsPagingSource
import eg.seero.feature.hostworkspace.data.HostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.PayoutPagingConfig
import eg.seero.feature.hostworkspace.model.HostPayoutDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Earnings tab (M6-M2). [statement] is the last month that came back, kept on screen while another month loads so
 * the balance and terms at the top (the same in every month's answer) do not blink; [period] is the month asked for.
 * [thisMonth] is the server's, from the first answer (asked without a period): the app never takes "this month" from
 * the device clock, and there is nothing to read after it.
 */
internal data class HostEarningsUiState(
    val thisMonth: String? = null,
    val period: String? = null,
    val statement: HostStatementDto? = null,
    val loading: Boolean = true,
    val error: AppError? = null,
) {
    /** The month on show is the one asked for (else it is still loading, or failed). */
    val current: Boolean get() = statement != null && (period == null || statement.period == period)

    /** Open while a month loads too: the month left behind is cancelled, so a quick double tap lands where it points. */
    val canGoBack: Boolean get() = (period ?: thisMonth) != null

    val canGoForward: Boolean get() {
        val shown = period ?: return false
        val now = thisMonth ?: return false
        return shown < now
    }
}

/**
 * Reads `getHostStatement` for one Cairo month at a time and pages `listHostPayouts`. Read only: there is no money
 * action here, and every figure is the server's. A suspended host may read both (M6-B8b), so this works for them too.
 *
 * It lives as long as host mode's screen, across a sign-out and the next sign-in on it, so it follows host mode's own
 * session: each sign-in starts over (this month, payouts from page 0) and a sign-out drops what the last host saw.
 */
internal class HostEarningsViewModel(
    private val repository: HostWorkspaceRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HostEarningsUiState())
    val uiState: StateFlow<HostEarningsUiState> = _uiState.asStateFlow()

    /** Which sign-in the payouts belong to; null while signed out. A new value starts a new pager. */
    private val signIn = MutableStateFlow<Int?>(null)
    private var signIns = 0

    /** Newest sent first; the screen refreshes it with the statement ("Try again", a return to the app). */
    @OptIn(ExperimentalCoroutinesApi::class)
    val payouts: Flow<PagingData<HostPayoutDto>> =
        signIn.flatMapLatest(::payoutPages).cachedIn(viewModelScope)

    private var loading: Job? = null

    /** A sign-in's own pager from page 0; a settled empty list while signed out ([signIn] null). */
    private fun payoutPages(signInNumber: Int?): Flow<PagingData<HostPayoutDto>> =
        signInNumber?.let { Pager(PayoutPagingConfig) { HostPayoutsPagingSource(repository) }.flow }
            ?: flowOf(PagingData.empty(SIGNED_OUT))

    init {
        viewModelScope.launch {
            repository.session
                // A token refresh is the same sign-in; only in and out matter here.
                .map { it is SessionState.SignedIn }
                .distinctUntilChanged()
                .collect { signedIn ->
                    loading?.cancel()
                    _uiState.value = HostEarningsUiState(loading = signedIn)
                    if (signedIn) {
                        signIn.value = ++signIns
                        load(period = null)
                    } else {
                        signIn.value = null
                    }
                }
        }
    }

    /** Reads the month on show again ("Try again", a return to the app). */
    fun refresh() = load(_uiState.value.period)

    fun previousMonth() {
        val state = _uiState.value
        if (!state.canGoBack) return
        (state.period ?: state.thisMonth)?.let { load(shiftMonth(it, -1)) }
    }

    fun nextMonth() {
        val state = _uiState.value
        if (!state.canGoForward) return
        state.period?.let { load(shiftMonth(it, 1)) }
    }

    private fun load(period: String?) {
        // A slow answer for the month left behind must not overwrite the one asked for now.
        loading?.cancel()
        _uiState.update { it.copy(period = period, loading = true, error = null) }
        loading =
            viewModelScope.launch {
                when (val result = repository.statement(period)) {
                    is AppResult.Success ->
                        _uiState.update {
                            it.copy(
                                // The first answer (no period asked) is this month, as the server counts it in Cairo.
                                thisMonth = if (period == null) result.data.period else it.thisMonth,
                                period = result.data.period,
                                statement = result.data,
                                loading = false,
                            )
                        }
                    is AppResult.Failure -> _uiState.update { it.copy(loading = false, error = result.error) }
                }
            }
    }
}

/** Nothing to page while signed out, and nothing coming: a settled empty list, never one still loading. */
private val SIGNED_OUT =
    LoadStates(refresh = LoadState.NotLoading(true), prepend = LoadState.NotLoading(true), append = LoadState.NotLoading(true))

private const val MONTHS = 12
private const val PERIOD_PARTS = 2

/**
 * `YYYY-MM` moved by [delta] months (calendar arithmetic, not money). A period that does not parse stays as it is: the
 * server sent it, and asking it again is harmless.
 */
internal fun shiftMonth(
    period: String,
    delta: Int,
): String {
    val parts = period.split('-')
    val year = parts.getOrNull(0)?.toIntOrNull()
    val month = parts.getOrNull(1)?.toIntOrNull()
    if (parts.size != PERIOD_PARTS || year == null || month == null) return period
    val index = year * MONTHS + (month - 1) + delta
    val newMonth = (index % MONTHS + 1).toString().padStart(PERIOD_PARTS, '0')
    return "${index / MONTHS}-$newMonth"
}

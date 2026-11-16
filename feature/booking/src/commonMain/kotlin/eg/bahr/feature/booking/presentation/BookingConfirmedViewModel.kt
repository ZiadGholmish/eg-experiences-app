package eg.bahr.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.bahr.core.common.result.AppError
import eg.bahr.core.common.result.AppResult
import eg.bahr.feature.booking.data.BookingRepository
import eg.bahr.feature.booking.data.NO_TICKET_CODES
import eg.bahr.feature.booking.model.BookingDto
import eg.bahr.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class BookingConfirmedUiState(
    val isLoading: Boolean = true,
    /** openapi `Booking` (the contract shape since MV-M4; see [BookingDto]). */
    val booking: BookingDto? = null,
    val error: AppError? = null,
    /** The ticket's boarding QR (M5-M4). Shown without [booking] too: kept on the phone, with the booking not reachable. */
    val boarding: BoardingCode = BoardingCode.None,
)

/** The boarding QR's part of the ticket (M5-M4, openapi `getBookingTicket`). */
internal sealed interface BoardingCode {
    /** No code asked for: the booking is not a ticket for a bus ahead (the screen says why from its status), or unknown. */
    data object None : BoardingCode

    /** A confirmed booking's code is being read. */
    data object Loading : BoardingCode

    /** The code to draw; [saved] when it is the one kept on the phone because the server was not reached. */
    data class Shown(
        val code: TicketCodeDto,
        val saved: Boolean = false,
    ) : BoardingCode

    /** A confirmed booking the server has no code for (409 `TICKET_NOT_AVAILABLE`: its date has passed, say). */
    data object Unavailable : BoardingCode

    /** Not reached, and no code kept for this booking. */
    data class Failed(
        val error: AppError,
    ) : BoardingCode
}

internal class BookingConfirmedViewModel(
    private val ref: String,
    private val repository: BookingRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BookingConfirmedUiState())
    val uiState: StateFlow<BookingConfirmedUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    private var refreshJob: Job? = null

    fun load() {
        refreshJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            coroutineScope {
                // Asked alongside the booking, not after it: at the bus, on a weak signal, every round trip shows.
                val ticket = async { repository.ticket(ref) }
                when (val result = repository.bookingByRef(ref)) {
                    is AppResult.Success -> {
                        val boarding = boardingFor(result.data, ticket, shown = null)
                        _uiState.update { it.copy(isLoading = false, booking = result.data, boarding = boarding) }
                    }

                    is AppResult.Failure -> {
                        ticket.cancel()
                        // No signal at the bus: the code kept from an earlier visit still shows, with the reference.
                        val saved = if (result.error.isOffline) repository.savedTicket(ref) else null
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = result.error,
                                boarding = saved?.let { code -> BoardingCode.Shown(code, saved = true) } ?: BoardingCode.None,
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * The screen is back in front (MV-M13: from the review page, the calendar, the app brought forward): the booking is
     * read again quietly, so a review just sent takes "Rate your trip" away and a status that moved shows. No skeleton:
     * the ticket stays as it is until the new read lands, and stays as it was if that read fails. With nothing shown
     * yet (still loading, or an error on screen) it is the full [load] or nothing.
     *
     * The boarding code is read again with it (the contract: re-read it whenever the booking is re-read), so a booking
     * cancelled or moved meanwhile drops its old code; a code on screen stays if only that read fails. A booking shown
     * as no ticket for a bus ahead is read first and its code asked for only if it now is one: no 409 on every return
     * to a past ticket (M5-M4 review #9).
     *
     * This cancels a "Try again" still on its way ([retryBoarding]); if this read then fails, the code's placeholder is
     * not left on screen for good: it becomes the kept code (no signal) or "Try again" (M5-M4 review #1).
     */
    fun refresh() {
        val state = _uiState.value
        if (state.isLoading) return
        val shownBooking = state.booking ?: return load()
        refreshJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                coroutineScope {
                    val early = if (shownBooking.ticketState == TicketState.Confirmed) async { repository.ticket(ref) } else null
                    when (val result = repository.bookingByRef(ref)) {
                        is AppResult.Success -> {
                            val boarding = boardingFor(result.data, early, shown = _uiState.value.boarding as? BoardingCode.Shown)
                            _uiState.update { it.copy(booking = result.data, boarding = boarding) }
                        }

                        is AppResult.Failure -> {
                            early?.cancel()
                            if (_uiState.value.boarding == BoardingCode.Loading) {
                                val boarding = fallback(result.error, shown = null)
                                _uiState.update { it.copy(boarding = boarding) }
                            }
                        }
                    }
                }
            }
    }

    /** "Try again" under a code that could not be read: only the code is read again, the ticket stays. */
    fun retryBoarding() {
        val booking = _uiState.value.booking ?: return load()
        refreshJob?.cancel()
        _uiState.update { it.copy(boarding = BoardingCode.Loading) }
        refreshJob =
            viewModelScope.launch {
                coroutineScope {
                    val boarding = boardingFor(booking, ticket = null, shown = null)
                    _uiState.update { it.copy(boarding = boarding) }
                }
            }
    }

    /**
     * What the ticket shows for [booking]'s code. Only a confirmed booking whose date stands has one; any other
     * forgets a code kept for it, so a cancelled booking's code never shows offline later. [ticket] is the code's read
     * already on its way, or null to read it now (only for a confirmed booking).
     */
    private suspend fun boardingFor(
        booking: BookingDto,
        ticket: Deferred<AppResult<TicketCodeDto>>?,
        shown: BoardingCode.Shown?,
    ): BoardingCode {
        if (booking.ticketState != TicketState.Confirmed) {
            ticket?.cancel()
            repository.forgetTicket(ref)
            return BoardingCode.None
        }
        return when (val result = ticket?.await() ?: repository.ticket(ref)) {
            is AppResult.Success -> BoardingCode.Shown(result.data)
            is AppResult.Failure ->
                when {
                    // The repository has already forgotten a kept code on these.
                    (result.error as? AppError.Api)?.code in NO_TICKET_CODES -> BoardingCode.Unavailable
                    shown != null && !shown.saved -> shown
                    else -> fallback(result.error, shown)
                }
        }
    }

    /**
     * The code could not be read ([error]): with no signal the kept one, saying so (never on another failure, where
     * "you're offline" would not be true); else the one on screen, else "Try again".
     */
    private suspend fun fallback(
        error: AppError,
        shown: BoardingCode.Shown?,
    ): BoardingCode {
        val saved = if (error.isOffline) repository.savedTicket(ref)?.let { BoardingCode.Shown(it, saved = true) } else null
        return saved ?: shown ?: BoardingCode.Failed(error)
    }

    private val AppError.isOffline: Boolean
        get() = this == AppError.Network || this == AppError.Timeout
}

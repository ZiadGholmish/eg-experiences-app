package eg.bahr.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.bahr.core.common.result.AppError
import eg.bahr.core.common.result.AppResult
import eg.bahr.core.network.ApiErrorCodes
import eg.bahr.core.network.ApiErrorReasons
import eg.bahr.feature.guide.data.GuideRefusal
import eg.bahr.feature.guide.data.GuideScan
import eg.bahr.feature.guide.data.GuideWorkRepository
import eg.bahr.feature.guide.data.guideRefusal
import eg.bahr.feature.guide.data.outcomeUnclear
import eg.bahr.feature.guide.model.GuideBoardedBookingDto
import eg.bahr.feature.guide.model.GuideBoardingDto
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// The scan's state machine is host mode's (M5-M5 HostScanViewModel, reviewed twice) on the guide's routes (MG-B3
// `boardTravellerAsGuide` / `undoBoardingAsGuide`, the same rules and results): kept in feature:guide, not core, because
// what a result means is boarding business and a shared core module for it would be a new module (a plan change, MG-M2
// report). The camera and the page are core:designsystem's TicketScanner.

/** Why a code or reference of this date does not board (openapi `GuideBoarding.reason`); [Unknown]: none, or a new one. */
internal enum class NotValidReason { Unreadable, Revoked, NotToday, Unknown }

/** What the server said about one scan (`boardTraveller`'s `result`). */
internal sealed interface ScanOutcome {
    /** Green: boarded now (by this guide). [booking] says who (null only from a server that broke the contract). */
    data class Boarded(
        val booking: GuideBoardedBookingDto?,
        val at: Instant?,
    ) : ScanOutcome

    /** Amber: boarded before, at [at] (the first scan's time). */
    data class AlreadyBoarded(
        val booking: GuideBoardedBookingDto?,
        val at: Instant?,
    ) : ScanOutcome

    /** Red: not for this date ("not for this trip"); the server says nothing else, and neither does the app. */
    data object WrongDeparture : ScanOutcome

    /** Red: a code that is not ours, or one of this date that does not board. */
    data class NotValid(
        val reason: NotValidReason,
    ) : ScanOutcome
}

/** A scan the server did not judge. */
internal sealed interface ScanProblem {
    /** No clear answer (network, timeout, 5xx): "Try again" sends the same scan with the same key. */
    data object NoAnswer : ScanProblem

    /** RATE_LIMITED: [at] from `retryAfter`, null when the server gave none. */
    data class TooMany(
        val at: Instant?,
    ) : ScanProblem

    /** GUIDE_NOT_ASSIGNED (or NOT_FOUND): no longer one of the guide's accepted dates. */
    data object NotAssigned : ScanProblem

    data object Suspended : ScanProblem

    data class Other(
        val error: AppError,
    ) : ScanProblem
}

/** Why an undo was refused. */
internal sealed interface UndoProblem {
    /** BOARDING_UNDO_CLOSED: a boarding is undone on the departure's day only. */
    data object Closed : UndoProblem

    /** NOT_FOUND / FORBIDDEN: the booking is not on this date (any more). */
    data object NotAvailable : UndoProblem

    /** Anything else (no answer included): undoing is safe to send again. */
    data class Other(
        val error: AppError,
    ) : UndoProblem
}

internal sealed interface ScanPhase {
    /** The camera is looking for a code. */
    data object Looking : ScanPhase

    data object Checking : ScanPhase

    data class Result(
        val outcome: ScanOutcome,
        val undoing: Boolean = false,
        val undoProblem: UndoProblem? = null,
    ) : ScanPhase

    data class Failed(
        val problem: ScanProblem,
    ) : ScanPhase

    /** The boarding of [name] was undone: they read as not boarded on the manifest again. */
    data class Undone(
        val name: String?,
    ) : ScanPhase
}

internal enum class RefProblem { Missing, TooLong, Rejected }

/** "Type the reference" (the fallback when a code will not scan, or the camera is refused). */
internal data class RefForm(
    val text: String = "",
    val problem: RefProblem? = null,
)

internal data class GuideScanUiState(
    val phase: ScanPhase = ScanPhase.Looking,
    val torchOn: Boolean = false,
    val ref: RefForm? = null,
    /** The sign-in ended while scanning: the screen goes back. */
    val signedOut: Boolean = false,
) {
    /** A scan or an undo is waiting for its answer: nothing new may start until it lands. */
    val busy: Boolean get() = phase == ScanPhase.Checking || (phase as? ScanPhase.Result)?.undoing == true

    /** Whether a code the camera reads now is taken: only while nothing else is on screen. */
    val looking: Boolean get() = phase == ScanPhase.Looking && ref == null
}

/**
 * Scanning tickets on a date the guide accepted (MG-M2, `boardTravellerAsGuide` / `undoBoardingAsGuide`), as host mode
 * does on the host's (M5-M5).
 *
 * - **One `Idempotency-Key` per scan**, made when the scan is first sent; "Try again" after an answer that never came
 *   sends the same scan with the same key (the server then answers what it answered the first time), and a new scan
 *   (another code, the same code again after "Scan next", a typed reference) gets a new key. Never retried on its own.
 * - The camera reads a code many times a second: a code is taken only while [GuideScanUiState.looking], and after
 *   "Scan next" the code just shown is ignored for [SAME_CODE_PAUSE], so a ticket still in front of the camera is not
 *   scanned again at once (it would read ALREADY_BOARDED).
 * - Codes longer than the contract's 512 are not ours: NOT_VALID / unreadable without a request.
 */
internal class GuideScanViewModel(
    private val departureId: String,
    private val repository: GuideWorkRepository,
    private val clock: Clock = Clock.System,
    private val newKey: () -> String = ::newScanKey,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideScanUiState())
    val uiState: StateFlow<GuideScanUiState> = _uiState.asStateFlow()

    /** The scan on screen (or being sent) and its key: what "Try again" sends. */
    private var current: GuideScan? = null
    private var currentKey: String? = null
    private var sending: Job? = null

    /** The code last judged, and until when the camera ignores it. */
    private var pausedCode: String? = null
    private var pausedUntil: Instant? = null

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                if (out) _uiState.update { it.copy(signedOut = true) }
            }
        }
    }

    /** A code the camera read (any number of times a second). */
    fun onCode(payload: String) {
        if (!_uiState.value.looking || payload.isBlank()) return
        val until = pausedUntil
        if (payload == pausedCode && until != null && clock.now() < until) return
        pausedCode = payload
        if (payload.length > QR_PAYLOAD_MAX) {
            // Not one of ours (a long URL, a Wi-Fi code): no request needed to say so.
            current = null
            _uiState.update { it.copy(phase = ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Unreadable))) }
            return
        }
        send(GuideScan.Code(payload), newKey())
    }

    fun toggleTorch() = _uiState.update { it.copy(torchOn = !it.torchOn) }

    /**
     * The torch is off: the camera has none, or the app left the screen (M5-M5 review #6: a camera opened again comes
     * back dark on both platforms, so the toggle must not still say "on").
     */
    fun torchOff() = _uiState.update { it.copy(torchOn = false) }

    // ---------- typing a reference ----------

    fun openRef() {
        // Not while a scan or an undo is under way: its answer belongs to the result on screen (review #1).
        if (_uiState.value.busy) return
        _uiState.update { it.copy(ref = RefForm(), phase = ScanPhase.Looking) }
    }

    fun onRefText(value: String) =
        _uiState.update { state -> state.copy(ref = state.ref?.copy(text = value.take(REF_INPUT_MAX), problem = null)) }

    fun closeRef() = _uiState.update { it.copy(ref = null) }

    fun submitRef() {
        val form = _uiState.value.ref ?: return
        // Spaces from a pasted or dictated reference are not part of it; the server matches case-insensitively.
        val ref = form.text.filterNot { it.isWhitespace() }
        val problem =
            when {
                ref.isEmpty() -> RefProblem.Missing
                ref.length > REF_MAX -> RefProblem.TooLong
                else -> null
            }
        if (problem != null) {
            _uiState.update { it.copy(ref = form.copy(problem = problem)) }
            return
        }
        _uiState.update { it.copy(ref = null) }
        pausedCode = null
        send(GuideScan.Typed(ref), newKey())
    }

    // ---------- after a result ----------

    /** "Try again" after no answer: the same scan, the same key. */
    fun retry() {
        val scan = current ?: return
        val key = currentKey ?: return
        if (_uiState.value.phase != ScanPhase.Failed(ScanProblem.NoAnswer)) return
        send(scan, key)
    }

    /** "Scan next": back to the camera; the code just shown is ignored for a moment. */
    fun next() {
        if (_uiState.value.phase == ScanPhase.Checking) return
        val result = _uiState.value.phase as? ScanPhase.Result
        if (result?.undoing == true) return
        current = null
        currentKey = null
        pausedUntil = clock.now() + SAME_CODE_PAUSE
        _uiState.update { it.copy(phase = ScanPhase.Looking) }
    }

    /** Undoes the boarding just shown (BOARDED or ALREADY_BOARDED). Safe to send again: undoing twice is one undo. */
    fun undo() {
        val result = _uiState.value.phase as? ScanPhase.Result ?: return
        if (result.undoing) return
        val booking =
            when (val outcome = result.outcome) {
                is ScanOutcome.Boarded -> outcome.booking
                is ScanOutcome.AlreadyBoarded -> outcome.booking
                else -> null
            } ?: return
        val pending = result.copy(undoing = true, undoProblem = null)
        _uiState.update { it.copy(phase = pending) }

        // The answer lands only on the result it undid: if anything else is on screen by then, it is a newer scan's and
        // stays (review #1). The undo itself still happened on the server; the manifest shows it on the way back.
        fun land(phase: ScanPhase) = _uiState.update { if (it.phase == pending) it.copy(phase = phase) else it }
        viewModelScope.launch {
            when (val answer = repository.undoBoarding(departureId, booking.ref)) {
                is AppResult.Success -> land(ScanPhase.Undone(booking.name))
                is AppResult.Failure -> {
                    val error = answer.error
                    val api = error as? AppError.Api
                    if (error.guideRefusal() == GuideRefusal.Suspended) {
                        land(ScanPhase.Failed(ScanProblem.Suspended))
                        return@launch
                    }
                    val problem =
                        when {
                            api?.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.BOARDING_UNDO_CLOSED -> UndoProblem.Closed
                            error.guideRefusal() == GuideRefusal.NotAssigned -> UndoProblem.NotAvailable
                            else -> UndoProblem.Other(error)
                        }
                    land(result.copy(undoing = false, undoProblem = problem))
                }
            }
        }
    }

    // ---------- internals ----------

    private fun send(
        scan: GuideScan,
        key: String,
    ) {
        current = scan
        currentKey = key
        _uiState.update { it.copy(phase = ScanPhase.Checking) }
        sending?.cancel()
        sending =
            viewModelScope.launch {
                val phase =
                    when (val answer = repository.board(departureId, key, scan)) {
                        is AppResult.Success -> ScanPhase.Result(answer.data.toOutcome())
                        is AppResult.Failure -> failure(answer.error, scan) ?: return@launch
                    }
                _uiState.update { it.copy(phase = phase) }
            }
    }

    /** The phase a refused scan leads to; null when the typed reference itself was refused (its form opens again). */
    private fun failure(
        error: AppError,
        scan: GuideScan,
    ): ScanPhase? {
        val api = error as? AppError.Api
        return when {
            api?.code == ApiErrorCodes.VALIDATION_FAILED ->
                when (scan) {
                    // The server would not read the code: it is not one of ours.
                    is GuideScan.Code -> ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Unreadable))
                    is GuideScan.Typed -> {
                        _uiState.update {
                            it.copy(phase = ScanPhase.Looking, ref = RefForm(text = scan.ref, problem = RefProblem.Rejected))
                        }
                        null
                    }
                }
            api?.code == ApiErrorCodes.RATE_LIMITED ->
                ScanPhase.Failed(ScanProblem.TooMany(api.retryAfterSeconds?.let { clock.now() + it.seconds }))
            error.guideRefusal() == GuideRefusal.Suspended -> ScanPhase.Failed(ScanProblem.Suspended)
            error.guideRefusal() == GuideRefusal.NotAssigned -> ScanPhase.Failed(ScanProblem.NotAssigned)
            // IDEMPOTENCY_KEY_REUSED cannot come from one key per scan; if it did, a new scan (new key) is the way on.
            api?.reason == ApiErrorReasons.IDEMPOTENCY_KEY_REUSED -> ScanPhase.Failed(ScanProblem.Other(error))
            error.outcomeUnclear() -> ScanPhase.Failed(ScanProblem.NoAnswer)
            else -> ScanPhase.Failed(ScanProblem.Other(error))
        }
    }

    private fun GuideBoardingDto.toOutcome(): ScanOutcome {
        val at = parseInstant(boardedAt)
        return when (result) {
            GuideBoardingDto.BOARDED -> ScanOutcome.Boarded(booking, at)
            GuideBoardingDto.ALREADY_BOARDED -> ScanOutcome.AlreadyBoarded(booking, at)
            GuideBoardingDto.WRONG_DEPARTURE -> ScanOutcome.WrongDeparture
            // NOT_VALID, and a result this build does not know: it did not board.
            else ->
                ScanOutcome.NotValid(
                    when (reason) {
                        GuideBoardingDto.REASON_UNREADABLE -> NotValidReason.Unreadable
                        GuideBoardingDto.REASON_REVOKED -> NotValidReason.Revoked
                        GuideBoardingDto.REASON_NOT_TODAY -> NotValidReason.NotToday
                        else -> NotValidReason.Unknown
                    },
                )
        }
    }

    companion object {
        /** openapi `boardTravellerAsGuide.qrPayload.maxLength`. */
        const val QR_PAYLOAD_MAX = 512

        /** openapi `boardTravellerAsGuide.ref.maxLength`. */
        const val REF_MAX = 32

        /** Typing past [REF_MAX] still shows (the field says "too long") rather than being cut silently. */
        private const val REF_INPUT_MAX = REF_MAX * 2

        /** How long the code just shown is ignored after "Scan next" (the ticket is usually still in front of the camera). */
        val SAME_CODE_PAUSE = 3.seconds
    }
}

/** One `Idempotency-Key` per scan (a UUID will do, openapi). */
@OptIn(ExperimentalUuidApi::class)
internal fun newScanKey(): String = Uuid.random().toString()

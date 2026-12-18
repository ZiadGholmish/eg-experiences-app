package eg.seero.core.boarding

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * Scanning tickets onto one departure (M5-M5's state machine, reviewed twice; shared by host and guide mode since MG-M3).
 * A plain class run in its owner's [scope] (a view model's): each mode's view model is a thin wrapper that builds a
 * [BoardingPort] for its routes and forwards the user's actions here.
 *
 * - **One `Idempotency-Key` per scan**, made when the scan is first sent; "Try again" after an answer that never came
 *   sends the same scan with the same key (the server then answers what it answered the first time), and a new scan
 *   (another code, the same code again after "Scan next", a typed reference) gets a new key. Never retried on its own.
 * - The camera reads a code many times a second: a code is taken only while [ScanUiState.looking], and after
 *   "Scan next" the code just shown is ignored for [SAME_CODE_PAUSE], so a ticket still in front of the camera is not
 *   scanned again at once (it would read ALREADY_BOARDED).
 * - Codes longer than the contract's 512 are not ours: NOT_VALID / unreadable without a request.
 * - An answer that comes back under another sign-in than the one it was sent under is dropped (MG-M2 review #4).
 */
class ScanEngine<B : BoardedTraveller>(
    private val port: BoardingPort<B>,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    private val newKey: () -> String = ::newScanKey,
) {
    private val _state = MutableStateFlow(ScanUiState<B>())
    val state: StateFlow<ScanUiState<B>> = _state.asStateFlow()

    /** The scan on screen (or being sent) and its key: what "Try again" sends. */
    private var current: BoardingScan? = null
    private var currentKey: String? = null
    private var sending: Job? = null

    /** The code last judged, and until when the camera ignores it. */
    private var pausedCode: String? = null
    private var pausedUntil: Instant? = null

    init {
        scope.launch {
            port.signedOut.collect { out ->
                if (out) _state.update { it.copy(signedOut = true) }
            }
        }
    }

    /** A code the camera read (any number of times a second). */
    fun onCode(payload: String) {
        if (!_state.value.looking || payload.isBlank()) return
        val until = pausedUntil
        if (payload == pausedCode && until != null && clock.now() < until) return
        pausedCode = payload
        if (payload.length > QR_PAYLOAD_MAX) {
            // Not one of ours (a long URL, a Wi-Fi code): no request needed to say so.
            current = null
            _state.update { it.copy(phase = ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Unreadable))) }
            return
        }
        send(BoardingScan.Code(payload), newKey())
    }

    fun toggleTorch() = _state.update { it.copy(torchOn = !it.torchOn) }

    /**
     * The torch is off: the camera has none, or the app left the screen (M5-M5 review #6: a camera opened again comes
     * back dark on both platforms, so the toggle must not still say "on").
     */
    fun torchOff() = _state.update { it.copy(torchOn = false) }

    // ---------- typing a reference ----------

    fun openRef() {
        // Not while a scan or an undo is under way: its answer belongs to the result on screen (M5-M5 review #1).
        if (_state.value.busy) return
        _state.update { it.copy(ref = RefForm(), phase = ScanPhase.Looking) }
    }

    fun onRefText(value: String) =
        _state.update { state -> state.copy(ref = state.ref?.copy(text = value.take(REF_INPUT_MAX), problem = null)) }

    fun closeRef() = _state.update { it.copy(ref = null) }

    fun submitRef() {
        val form = _state.value.ref ?: return
        // Spaces from a pasted or dictated reference are not part of it; the server matches case-insensitively.
        val ref = form.text.filterNot { it.isWhitespace() }
        val problem =
            when {
                ref.isEmpty() -> RefProblem.Missing
                ref.length > REF_MAX -> RefProblem.TooLong
                else -> null
            }
        if (problem != null) {
            _state.update { it.copy(ref = form.copy(problem = problem)) }
            return
        }
        _state.update { it.copy(ref = null) }
        pausedCode = null
        send(BoardingScan.Typed(ref), newKey())
    }

    // ---------- after a result ----------

    /** "Try again" after no answer: the same scan, the same key. */
    fun retry() {
        val scan = current ?: return
        val key = currentKey ?: return
        if (_state.value.phase != ScanPhase.Failed(ScanProblem.NoAnswer)) return
        send(scan, key)
    }

    /** "Scan next": back to the camera; the code just shown is ignored for a moment. */
    fun next() {
        if (_state.value.busy) return
        current = null
        currentKey = null
        pausedUntil = clock.now() + SAME_CODE_PAUSE
        _state.update { it.copy(phase = ScanPhase.Looking) }
    }

    /** Undoes the boarding just shown (BOARDED or ALREADY_BOARDED). Safe to send again: undoing twice is one undo. */
    fun undo() {
        val result = _state.value.phase as? ScanPhase.Result ?: return
        if (result.undoing) return
        val booking =
            when (val outcome = result.outcome) {
                is ScanOutcome.Boarded -> outcome.booking
                is ScanOutcome.AlreadyBoarded -> outcome.booking
                else -> null
            } ?: return
        val pending = result.copy(undoing = true, undoProblem = null)
        _state.update { it.copy(phase = pending) }

        // The answer lands only on the result it undid: if anything else is on screen by then, it is a newer scan's and
        // stays (M5-M5 review #1). The undo itself still happened on the server; the manifest shows it on the way back.
        fun land(phase: ScanPhase<B>) = _state.update { if (it.phase == pending) it.copy(phase = phase) else it }
        val signIn = port.currentSignIn
        scope.launch {
            val answer = port.undo(booking.ref)
            if (signIn != port.currentSignIn) {
                // Another sign-in's screen now: its answer is not shown, and the camera is free again.
                land(ScanPhase.Looking)
                return@launch
            }
            when (answer) {
                is AppResult.Success -> land(ScanPhase.Undone(booking.name))
                is AppResult.Failure -> land(undoFailure(answer.error, result))
            }
        }
    }

    // ---------- internals ----------

    private fun send(
        scan: BoardingScan,
        key: String,
    ) {
        current = scan
        currentKey = key
        _state.update { it.copy(phase = ScanPhase.Checking) }
        sending?.cancel()
        val signIn = port.currentSignIn
        sending =
            scope.launch {
                val answer = port.board(key, scan)
                if (signIn != port.currentSignIn) {
                    // Sent under a sign-in that has ended (MG-M2 review #4): its answer, and "Try again" with its key,
                    // belong to nobody on screen now.
                    current = null
                    currentKey = null
                    _state.update { it.copy(phase = ScanPhase.Looking) }
                    return@launch
                }
                val phase =
                    when (answer) {
                        is AppResult.Success -> ScanPhase.Result(answer.data.toOutcome())
                        is AppResult.Failure -> failure(answer.error, scan) ?: return@launch
                    }
                _state.update { it.copy(phase = phase) }
            }
    }

    /** The phase a refused scan leads to; null when the typed reference itself was refused (its form opens again). */
    private fun failure(
        error: AppError,
        scan: BoardingScan,
    ): ScanPhase<B>? {
        val api = error as? AppError.Api
        val refusal = port.refusal(error)
        // The order matters: a mode may read a code as a refusal (host: any FORBIDDEN) that is also a rate limit or a
        // validation error only by its code, so those are looked at first.
        return when {
            api?.code == ApiErrorCodes.VALIDATION_FAILED ->
                when (scan) {
                    // The server would not read the code: it is not one of ours.
                    is BoardingScan.Code -> ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Unreadable))
                    is BoardingScan.Typed -> {
                        _state.update {
                            it.copy(phase = ScanPhase.Looking, ref = RefForm(text = scan.ref, problem = RefProblem.Rejected))
                        }
                        null
                    }
                }
            api?.code == ApiErrorCodes.RATE_LIMITED ->
                ScanPhase.Failed(ScanProblem.TooMany(api.retryAfterSeconds?.let { clock.now() + it.seconds }))
            refusal == BoardingRefusal.Suspended -> ScanPhase.Failed(ScanProblem.Suspended)
            refusal == BoardingRefusal.NotAvailable -> ScanPhase.Failed(ScanProblem.NotAvailable)
            // IDEMPOTENCY_KEY_REUSED cannot come from one key per scan; if it did, a new scan (new key) is the way on.
            api?.reason == ApiErrorReasons.IDEMPOTENCY_KEY_REUSED -> ScanPhase.Failed(ScanProblem.Other(error))
            error.outcomeUnclear() -> ScanPhase.Failed(ScanProblem.NoAnswer)
            else -> ScanPhase.Failed(ScanProblem.Other(error))
        }
    }

    /** The phase a refused undo leads to: a suspension replaces the result; anything else is told under it. */
    private fun undoFailure(
        error: AppError,
        result: ScanPhase.Result<B>,
    ): ScanPhase<B> {
        val api = error as? AppError.Api
        val refusal = port.refusal(error)
        if (refusal == BoardingRefusal.Suspended) return ScanPhase.Failed(ScanProblem.Suspended)
        val problem =
            when {
                api?.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.BOARDING_UNDO_CLOSED -> UndoProblem.Closed
                refusal == BoardingRefusal.NotAvailable -> UndoProblem.NotAvailable
                else -> UndoProblem.Other(error)
            }
        return result.copy(undoing = false, undoProblem = problem)
    }

    private fun BoardingAnswer<B>.toOutcome(): ScanOutcome<B> {
        val at = boardedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        return when (result) {
            BoardingAnswer.BOARDED -> ScanOutcome.Boarded(booking, at)
            BoardingAnswer.ALREADY_BOARDED -> ScanOutcome.AlreadyBoarded(booking, at)
            BoardingAnswer.WRONG_DEPARTURE -> ScanOutcome.WrongDeparture
            // NOT_VALID, and a result this build does not know: it did not board.
            else -> {
                val why =
                    when (reason) {
                        BoardingAnswer.REASON_UNREADABLE -> NotValidReason.Unreadable
                        BoardingAnswer.REASON_REVOKED -> NotValidReason.Revoked
                        BoardingAnswer.REASON_NOT_TODAY -> NotValidReason.NotToday
                        else -> NotValidReason.Unknown
                    }
                // MR-B1: only a revoked code says where its booking went; an unreadable date says nothing rather than fail.
                val moved = movedTo?.takeIf { why == NotValidReason.Revoked }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ScanOutcome.NotValid(why, moved)
            }
        }
    }

    companion object {
        /** openapi `boardTraveller.qrPayload.maxLength` (and `boardTravellerAsGuide`'s). */
        const val QR_PAYLOAD_MAX = 512

        /** openapi `boardTraveller.ref.maxLength` (and `boardTravellerAsGuide`'s). */
        const val REF_MAX = 32

        /** Typing past [REF_MAX] still shows (the field says "too long") rather than being cut silently. */
        private const val REF_INPUT_MAX = REF_MAX * 2

        /** How long the code just shown is ignored after "Scan next" (the ticket is usually still in front of the camera). */
        val SAME_CODE_PAUSE = 3.seconds
    }
}

/**
 * Whether a scan ended without saying whether it was recorded: no answer (network, timeout), a server error (5xx, a body
 * that is not the contract's). "Try again" sends the same scan with the same key, which the server answers as before.
 */
private fun AppError.outcomeUnclear(): Boolean =
    when (this) {
        AppError.Network, AppError.Timeout, is AppError.Serialization, is AppError.Unknown -> true
        is AppError.Api ->
            (httpStatus ?: 0) >= SERVER_ERROR_FLOOR ||
                code == ApiErrorCodes.NON_JSON_RESPONSE ||
                code == ApiErrorCodes.UNKNOWN
    }

private const val SERVER_ERROR_FLOOR = 500

/** One `Idempotency-Key` per scan (a UUID will do, openapi). */
@OptIn(ExperimentalUuidApi::class)
fun newScanKey(): String = Uuid.random().toString()

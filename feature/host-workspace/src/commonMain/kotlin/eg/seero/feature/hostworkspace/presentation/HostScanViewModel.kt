package eg.seero.feature.hostworkspace.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.boarding.BoardingAnswer
import eg.seero.core.boarding.BoardingPort
import eg.seero.core.boarding.BoardingRefusal
import eg.seero.core.boarding.BoardingScan
import eg.seero.core.boarding.ScanEngine
import eg.seero.core.boarding.ScanUiState
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.hostworkspace.data.HostRefusal
import eg.seero.feature.hostworkspace.data.HostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.hostRefusal
import eg.seero.feature.hostworkspace.model.BoardedBookingDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

/** The scanner's state on host mode's routes (core:boarding's, MG-M3). */
internal typealias HostScanUiState = ScanUiState<BoardedBookingDto>

/**
 * Scanning tickets on one of the host's dates (M5-M5, `boardTraveller` / `undoBoarding`). The state machine is
 * core:boarding's [ScanEngine] (shared with guide mode since MG-M3; its doc has the rules); this view model only answers
 * its seam with host mode's routes, session and refusals, and forwards the screen's actions.
 */
internal class HostScanViewModel(
    departureId: String,
    repository: HostWorkspaceRepository,
    clock: Clock = Clock.System,
    newKey: () -> String = ::randomKey,
) : ViewModel() {
    private val engine = ScanEngine(HostBoardingPort(departureId, repository), viewModelScope, clock, newKey)
    val uiState: StateFlow<HostScanUiState> = engine.state

    /** A code the camera read (any number of times a second). */
    fun onCode(payload: String) = engine.onCode(payload)

    fun toggleTorch() = engine.toggleTorch()

    fun torchOff() = engine.torchOff()

    fun openRef() = engine.openRef()

    fun onRefText(value: String) = engine.onRefText(value)

    fun closeRef() = engine.closeRef()

    fun submitRef() = engine.submitRef()

    /** "Try again" after no answer: the same scan, the same key. */
    fun retry() = engine.retry()

    /** "Scan next": back to the camera; the code just shown is ignored for a moment. */
    fun next() = engine.next()

    fun undo() = engine.undo()

    companion object {
        const val QR_PAYLOAD_MAX = ScanEngine.QR_PAYLOAD_MAX
        const val REF_MAX = ScanEngine.REF_MAX
        val SAME_CODE_PAUSE = ScanEngine.SAME_CODE_PAUSE
    }
}

/** core:boarding's seam on host mode: one date's `/api/v1/host/` board and undo, the host's own session. */
private class HostBoardingPort(
    private val departureId: String,
    private val repository: HostWorkspaceRepository,
) : BoardingPort<BoardedBookingDto> {
    override val signedOut: Flow<Boolean> = repository.session.map { it is SessionState.SignedOut }

    override val currentSignIn: Long get() = repository.currentSignIn

    override suspend fun board(
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<BoardingAnswer<BoardedBookingDto>> = repository.board(departureId, idempotencyKey, scan)

    override suspend fun undo(ref: String): AppResult<Unit> = repository.undoBoarding(departureId, ref)

    // M5-W1 review: any FORBIDDEN (but HOST_SUSPENDED) and NOT_FOUND read alike on host routes.
    override fun refusal(error: AppError): BoardingRefusal =
        when (error.hostRefusal()) {
            HostRefusal.Suspended -> BoardingRefusal.Suspended
            HostRefusal.NotAvailable -> BoardingRefusal.NotAvailable
            HostRefusal.Other -> BoardingRefusal.Other
        }
}

package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.boarding.BoardingAnswer
import eg.seero.core.boarding.BoardingPort
import eg.seero.core.boarding.BoardingRefusal
import eg.seero.core.boarding.BoardingScan
import eg.seero.core.boarding.ScanEngine
import eg.seero.core.boarding.ScanUiState
import eg.seero.core.boarding.newScanKey
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.guide.data.GuideRefusal
import eg.seero.feature.guide.data.GuideWorkRepository
import eg.seero.feature.guide.data.guideRefusal
import eg.seero.feature.guide.model.GuideBoardedBookingDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock

/** The scanner's state on guide mode's routes (core:boarding's, MG-M3). */
internal typealias GuideScanUiState = ScanUiState<GuideBoardedBookingDto>

/**
 * Scanning tickets on a date the guide accepted (MG-M2, `boardTravellerAsGuide` / `undoBoardingAsGuide`), as host mode
 * does on the host's (M5-M5). The state machine is core:boarding's [ScanEngine] (MG-M3; its doc has the rules); this
 * view model only answers its seam with the guide's routes, sign-in and refusals, and forwards the screen's actions.
 */
internal class GuideScanViewModel(
    departureId: String,
    repository: GuideWorkRepository,
    clock: Clock = Clock.System,
    newKey: () -> String = ::newScanKey,
) : ViewModel() {
    private val engine = ScanEngine(GuideBoardingPort(departureId, repository), viewModelScope, clock, newKey)
    val uiState: StateFlow<GuideScanUiState> = engine.state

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

/**
 * core:boarding's seam on guide mode: one accepted date's `/api/v1/guide/` board and undo, on the traveller's sign-in
 * (the repository refreshes a token without the GUIDE role once and sends the same request, the same key, again).
 */
private class GuideBoardingPort(
    private val departureId: String,
    private val repository: GuideWorkRepository,
) : BoardingPort<GuideBoardedBookingDto> {
    override val signedOut: Flow<Boolean> get() = repository.signedOut

    override val currentSignIn: Long get() = repository.currentSignIn

    override suspend fun board(
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<BoardingAnswer<GuideBoardedBookingDto>> = repository.board(departureId, idempotencyKey, scan)

    override suspend fun undo(ref: String): AppResult<Unit> = repository.undoBoarding(departureId, ref)

    // GUIDE_SUSPENDED; GUIDE_NOT_ASSIGNED or NOT_FOUND. A FORBIDDEN without a reason (after the one refresh) is Other.
    override fun refusal(error: AppError): BoardingRefusal =
        when (error.guideRefusal()) {
            GuideRefusal.Suspended -> BoardingRefusal.Suspended
            GuideRefusal.NotAssigned -> BoardingRefusal.NotAvailable
            GuideRefusal.Other -> BoardingRefusal.Other
        }
}

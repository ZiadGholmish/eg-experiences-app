package eg.seero.feature.hostworkspace.presentation

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.boarding.NotValidReason
import eg.seero.core.boarding.RefForm
import eg.seero.core.boarding.RefProblem
import eg.seero.core.boarding.ScanOutcome
import eg.seero.core.boarding.ScanPhase
import eg.seero.core.boarding.ScanProblem
import eg.seero.core.boarding.UndoProblem
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.hostworkspace.data.FakeHostWorkspaceRepository
import eg.seero.feature.hostworkspace.data.apiError
import eg.seero.feature.hostworkspace.data.sampleBoardedBooking
import eg.seero.feature.hostworkspace.data.sampleBoarding
import eg.seero.feature.hostworkspace.model.BoardedBookingDto
import eg.seero.feature.hostworkspace.model.BoardingDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * M5-M5: one result per `boardTraveller` answer (BOARDED, ALREADY_BOARDED with its time, WRONG_DEPARTURE, NOT_VALID and
 * its reasons), one Idempotency-Key per scan reused only by "Try again", the camera's repeated frames dropped, a typed
 * reference, and undo (done, closed for the day, not on this date, no answer).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HostScanViewModelTest {
    private val id = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e"

    private fun TestScope.clock(): Clock =
        object : Clock {
            override fun now(): Instant = START + testScheduler.currentTime.milliseconds
        }

    private fun TestScope.viewModel(repository: FakeHostWorkspaceRepository): HostScanViewModel {
        var keys = 0
        return HostScanViewModel(id, repository, clock(), newKey = { "key-${++keys}" }).also { runCurrent() }
    }

    private fun HostScanViewModel.scan(code: String = CODE) {
        onCode(code)
    }

    private fun HostScanViewModel.outcome() = assertIs<ScanPhase.Result<BoardedBookingDto>>(uiState.value.phase).outcome

    @Test
    fun `a valid ticket boards - green with who and how many`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan()
            assertEquals(ScanPhase.Checking, vm.uiState.value.phase)
            runCurrent()

            val boarded = assertIs<ScanOutcome.Boarded<BoardedBookingDto>>(vm.outcome())
            assertEquals(sampleBoardedBooking(), boarded.booking)
            assertEquals(Instant.parse("2026-11-21T05:12:40+02:00"), boarded.at)
            assertEquals(listOf<Pair<String, BoardingScan>>("key-1" to BoardingScan.Code(CODE)), repository.boardings)
        }

    @Test
    fun `a ticket scanned before is amber with the first time`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeHostWorkspaceRepository(board = {
                        _,
                        _,
                        _,
                        ->
                        AppResult.Success(sampleBoarding(BoardingDto.ALREADY_BOARDED))
                    }),
                )
            vm.scan()
            runCurrent()
            val already = assertIs<ScanOutcome.AlreadyBoarded<BoardedBookingDto>>(vm.outcome())
            assertEquals(Instant.parse("2026-11-21T05:12:40+02:00"), already.at)
            assertEquals("SEERO-7K2M9QXA", already.booking?.ref)
        }

    @Test
    fun `another dates ticket is red - not for this trip`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeHostWorkspaceRepository(board = {
                        _,
                        _,
                        _,
                        ->
                        AppResult.Success(sampleBoarding(BoardingDto.WRONG_DEPARTURE))
                    }),
                )
            vm.scan()
            runCurrent()
            assertEquals(ScanOutcome.WrongDeparture, vm.outcome())
        }

    @Test
    fun `a ticket that does not board is red with its reason - an unknown or missing reason reads as none`() =
        runViewModelTest {
            mapOf(
                BoardingDto.REASON_UNREADABLE to NotValidReason.Unreadable,
                BoardingDto.REASON_REVOKED to NotValidReason.Revoked,
                BoardingDto.REASON_NOT_TODAY to NotValidReason.NotToday,
                "SOMETHING_NEW" to NotValidReason.Unknown,
                null to NotValidReason.Unknown,
            ).forEach { (reason, expected) ->
                val vm =
                    viewModel(
                        FakeHostWorkspaceRepository(board = {
                            _,
                            _,
                            _,
                            ->
                            AppResult.Success(sampleBoarding(BoardingDto.NOT_VALID, reason))
                        }),
                    )
                vm.scan()
                runCurrent()
                assertEquals(ScanOutcome.NotValid(expected), vm.outcome())
            }
        }

    @Test
    fun `the cameras repeated frames send one scan - and nothing is taken while a result shows`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            repeat(5) { vm.scan() }
            runCurrent()
            vm.scan("another code")
            runCurrent()
            assertEquals(1, repository.boardings.size)
        }

    @Test
    fun `after scan next the same ticket is ignored for a moment - then a new scan with a new key`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.next()
            assertEquals(ScanPhase.Looking, vm.uiState.value.phase)

            vm.scan()
            runCurrent()
            assertEquals(1, repository.boardings.size, "the ticket still in front of the camera is not scanned again at once")

            advanceTimeBy(HostScanViewModel.SAME_CODE_PAUSE + 1.seconds)
            vm.scan()
            runCurrent()
            assertEquals(listOf("key-1", "key-2"), repository.boardings.map { it.first })
        }

    @Test
    fun `another ticket right after scan next is taken at once`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.next()
            vm.scan("the next traveller")
            runCurrent()
            assertEquals(2, repository.boardings.size)
        }

    @Test
    fun `no answer - try again sends the same scan with the same key`() =
        runViewModelTest {
            var answer: AppResult<BoardingDto> = AppResult.Failure(AppError.Network)
            val repository = FakeHostWorkspaceRepository(board = { _, _, _ -> answer })
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.NoAnswer), vm.uiState.value.phase)

            answer = AppResult.Success(sampleBoarding())
            vm.retry()
            runCurrent()
            assertIs<ScanOutcome.Boarded<BoardedBookingDto>>(vm.outcome())
            assertEquals(
                listOf<Pair<String, BoardingScan>>("key-1" to BoardingScan.Code(CODE), "key-1" to BoardingScan.Code(CODE)),
                repository.boardings,
            )
        }

    @Test
    fun `a server error and a timeout are no answer too`() =
        runViewModelTest {
            listOf(apiError(ApiErrorCodes.INTERNAL_ERROR, 500), AppResult.Failure(AppError.Timeout)).forEach { failure ->
                val vm = viewModel(FakeHostWorkspaceRepository(board = { _, _, _ -> failure }))
                vm.scan()
                runCurrent()
                assertEquals(ScanPhase.Failed(ScanProblem.NoAnswer), vm.uiState.value.phase)
            }
        }

    @Test
    fun `a code longer than the contract allows is not ours - no request`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan("x".repeat(HostScanViewModel.QR_PAYLOAD_MAX + 1))
            assertEquals(ScanOutcome.NotValid(NotValidReason.Unreadable), vm.outcome())
            assertTrue(repository.boardings.isEmpty())
        }

    @Test
    fun `a code the server will not read is not ours`() =
        runViewModelTest {
            val vm = viewModel(FakeHostWorkspaceRepository(board = { _, _, _ -> apiError(ApiErrorCodes.VALIDATION_FAILED, 400) }))
            vm.scan()
            runCurrent()
            assertEquals(ScanOutcome.NotValid(NotValidReason.Unreadable), vm.outcome())
        }

    @Test
    fun `too many scans says until when`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeHostWorkspaceRepository(board = {
                        _,
                        _,
                        _,
                        ->
                        apiError(ApiErrorCodes.RATE_LIMITED, 429, retryAfter = 120)
                    }),
                )
            vm.scan()
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.TooMany(START + 120.seconds)), vm.uiState.value.phase)
        }

    @Test
    fun `a suspended host and another hosts date are told so`() =
        runViewModelTest {
            mapOf(
                apiError(ApiErrorCodes.FORBIDDEN, 403, ApiErrorReasons.HOST_SUSPENDED) to ScanProblem.Suspended,
                apiError(ApiErrorCodes.FORBIDDEN, 403) to ScanProblem.NotAvailable,
                apiError(ApiErrorCodes.NOT_FOUND, 404) to ScanProblem.NotAvailable,
            ).forEach { (failure, problem) ->
                val vm = viewModel(FakeHostWorkspaceRepository(board = { _, _, _ -> failure }))
                vm.scan()
                runCurrent()
                assertEquals(ScanPhase.Failed(problem), vm.uiState.value.phase)
            }
        }

    @Test
    fun `a typed reference is checked - then sent without spaces under a new key`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.openRef()
            assertEquals(ScanPhase.Looking, vm.uiState.value.phase)
            assertFalse(vm.uiState.value.looking, "the camera takes nothing while the reference is typed")

            vm.submitRef()
            assertEquals(
                RefProblem.Missing,
                vm.uiState.value.ref
                    ?.problem,
            )
            vm.onRefText("B".repeat(HostScanViewModel.REF_MAX + 1))
            vm.submitRef()
            assertEquals(
                RefProblem.TooLong,
                vm.uiState.value.ref
                    ?.problem,
            )

            vm.onRefText(" brl-7k4m 2x9p ")
            vm.submitRef()
            assertNull(vm.uiState.value.ref)
            runCurrent()
            assertIs<ScanOutcome.Boarded<BoardedBookingDto>>(vm.outcome())
            assertEquals<Pair<String, BoardingScan>>("key-2" to BoardingScan.Typed("brl-7k4m2x9p"), repository.boardings.last())
        }

    @Test
    fun `a typed reference the server refuses opens the form again`() =
        runViewModelTest {
            val vm = viewModel(FakeHostWorkspaceRepository(board = { _, _, _ -> apiError(ApiErrorCodes.VALIDATION_FAILED, 400) }))
            vm.openRef()
            vm.onRefText("BRL-1")
            vm.submitRef()
            runCurrent()
            assertEquals(RefForm(text = "BRL-1", problem = RefProblem.Rejected), vm.uiState.value.ref)
            assertEquals(ScanPhase.Looking, vm.uiState.value.phase)
        }

    @Test
    fun `undo takes the boarding back`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.undo()
            assertTrue(assertIs<ScanPhase.Result<BoardedBookingDto>>(vm.uiState.value.phase).undoing)
            runCurrent()
            assertEquals(ScanPhase.Undone("ندى حسن"), vm.uiState.value.phase)
            assertEquals(listOf("SEERO-7K2M9QXA"), repository.undone)
        }

    @Test
    fun `undo is refused after the day - or for a booking not on this date`() =
        runViewModelTest {
            mapOf(
                apiError(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.BOARDING_UNDO_CLOSED) to UndoProblem.Closed,
                apiError(ApiErrorCodes.NOT_FOUND, 404) to UndoProblem.NotAvailable,
            ).forEach { (failure, problem) ->
                val vm = viewModel(FakeHostWorkspaceRepository(undoBoarding = { _, _ -> failure }))
                vm.scan()
                runCurrent()
                vm.undo()
                runCurrent()
                val result = assertIs<ScanPhase.Result<BoardedBookingDto>>(vm.uiState.value.phase)
                assertEquals(problem, result.undoProblem)
                assertFalse(result.undoing)
                assertIs<ScanOutcome.Boarded<BoardedBookingDto>>(result.outcome)
            }
        }

    @Test
    fun `undo without an answer can be sent again`() =
        runViewModelTest {
            var answer: AppResult<Unit> = AppResult.Failure(AppError.Network)
            val repository = FakeHostWorkspaceRepository(undoBoarding = { _, _ -> answer })
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.undo()
            runCurrent()
            assertEquals(
                UndoProblem.Other(AppError.Network),
                assertIs<ScanPhase.Result<BoardedBookingDto>>(vm.uiState.value.phase).undoProblem,
            )
            answer = AppResult.Success(Unit)
            vm.undo()
            runCurrent()
            assertIs<ScanPhase.Undone>(vm.uiState.value.phase)
            assertEquals(2, repository.undone.size)
        }

    @Test
    fun `while an undo is pending nothing new starts - a reference - a code or scan next`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.undo()
            assertTrue(vm.uiState.value.busy)

            vm.openRef()
            assertNull(vm.uiState.value.ref, "the reference form waits for the undo's answer")
            vm.next()
            vm.scan("the next traveller")
            assertTrue(assertIs<ScanPhase.Result<BoardedBookingDto>>(vm.uiState.value.phase).undoing)
            assertEquals(1, repository.boardings.size)

            runCurrent()
            assertEquals(ScanPhase.Undone("ندى حسن"), vm.uiState.value.phase)
            vm.openRef()
            assertEquals(RefForm(), vm.uiState.value.ref)
        }

    @Test
    fun `undo is offered for boarded tickets only`() =
        runViewModelTest {
            val repository =
                FakeHostWorkspaceRepository(board = {
                    _,
                    _,
                    _,
                    ->
                    AppResult.Success(sampleBoarding(BoardingDto.WRONG_DEPARTURE))
                })
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            vm.undo()
            runCurrent()
            assertTrue(repository.undone.isEmpty())
        }

    @Test
    fun `the torch toggles and goes off when the camera has none`() =
        runViewModelTest {
            val vm = viewModel(FakeHostWorkspaceRepository())
            vm.toggleTorch()
            assertTrue(vm.uiState.value.torchOn)
            vm.torchOff()
            assertFalse(vm.uiState.value.torchOn)
        }

    @Test
    fun `an answer that comes back under another host sign-in is dropped`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            // Another host signs in while the scan is out (MG-M2 review #4, MG-M3: the engine checks the port's sign-in).
            repository.board = { _, _, _ ->
                repository.currentSignIn = 2L
                AppResult.Success(sampleBoarding())
            }
            val vm = viewModel(repository)
            vm.scan()
            runCurrent()
            assertEquals(ScanPhase.Looking, vm.uiState.value.phase)
        }

    @Test
    fun `host mode signed out elsewhere closes the scanner`() =
        runViewModelTest {
            val repository = FakeHostWorkspaceRepository()
            val vm = viewModel(repository)
            repository.sessionFlow.value = SessionState.SignedOut
            runCurrent()
            assertTrue(vm.uiState.value.signedOut)
        }

    private companion object {
        val START: Instant = Instant.parse("2026-11-21T03:00:00Z")
        const val CODE = "AQEBmafCWx58PZ8AGis8TV5vAZmnwlsefD2f"
    }
}

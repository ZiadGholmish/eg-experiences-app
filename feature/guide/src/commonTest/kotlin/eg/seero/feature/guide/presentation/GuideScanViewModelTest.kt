package eg.seero.feature.guide.presentation

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.boarding.NotValidReason
import eg.seero.core.boarding.ScanOutcome
import eg.seero.core.boarding.ScanPhase
import eg.seero.core.boarding.ScanProblem
import eg.seero.core.boarding.UndoProblem
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideWorkRepository
import eg.seero.feature.guide.data.apiError
import eg.seero.feature.guide.data.sampleBoarding
import eg.seero.feature.guide.model.GuideBoardedBookingDto
import eg.seero.feature.guide.model.GuideBoardingDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * MG-M2: the guide's scanner on `boardTravellerAsGuide` / `undoBoardingAsGuide`: each result, one Idempotency-Key per
 * scan reused only by "Try again", the guide's own refusals (not assigned any more, suspended), undo, and a sign-out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GuideScanViewModelTest {
    private fun TestScope.viewModel(repository: FakeGuideWorkRepository): GuideScanViewModel {
        var keys = 0
        val clock =
            object : Clock {
                override fun now(): Instant = START + testScheduler.currentTime.milliseconds
            }
        return GuideScanViewModel("d1", repository, clock, newKey = { "key-${++keys}" }).also { runCurrent() }
    }

    private fun GuideScanViewModel.outcome() = assertIs<ScanPhase.Result<GuideBoardedBookingDto>>(uiState.value.phase).outcome

    @Test
    fun `a valid ticket boards - green with who`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository()
            val vm = viewModel(repository)
            vm.onCode(CODE)
            runCurrent()

            val boarded = assertIs<ScanOutcome.Boarded<GuideBoardedBookingDto>>(vm.outcome())
            assertEquals("Mona Saeed", boarded.booking?.name)
            assertEquals(BoardingScan.Code(CODE), repository.boardCalls.single().third)
            assertEquals("key-1", repository.boardCalls.single().second)
        }

    @Test
    fun `already boarded - wrong departure and not valid`() =
        runViewModelTest {
            val answers =
                listOf(
                    sampleBoarding(GuideBoardingDto.ALREADY_BOARDED),
                    sampleBoarding(GuideBoardingDto.WRONG_DEPARTURE, booking = null, boardedAt = null),
                    sampleBoarding(
                        GuideBoardingDto.NOT_VALID,
                        booking = null,
                        boardedAt = null,
                        reason = GuideBoardingDto.REASON_NOT_TODAY,
                    ),
                )
            var i = 0
            val vm = viewModel(FakeGuideWorkRepository(board = { _, _, _ -> AppResult.Success(answers[i++]) }))

            vm.onCode("one")
            runCurrent()
            assertIs<ScanOutcome.AlreadyBoarded<GuideBoardedBookingDto>>(vm.outcome())
            vm.next()
            vm.onCode("two")
            runCurrent()
            assertEquals(ScanOutcome.WrongDeparture, vm.outcome())
            vm.next()
            vm.onCode("three")
            runCurrent()
            assertEquals(ScanOutcome.NotValid(NotValidReason.NotToday), vm.outcome())
        }

    @Test
    fun `no answer - try again sends the same scan with the same key`() =
        runViewModelTest {
            var fail = true
            val repository =
                FakeGuideWorkRepository(board = {
                    _,
                    _,
                    _,
                    ->
                    if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(sampleBoarding())
                })
            val vm = viewModel(repository)
            vm.onCode(CODE)
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.NoAnswer), vm.uiState.value.phase)

            fail = false
            vm.retry()
            runCurrent()

            assertEquals(listOf("key-1", "key-1"), repository.boardCalls.map { it.second })
            assertIs<ScanOutcome.Boarded<GuideBoardedBookingDto>>(vm.outcome())
        }

    @Test
    fun `no longer assigned and suspended are the guide's own refusals`() =
        runViewModelTest {
            val notAssigned =
                viewModel(
                    FakeGuideWorkRepository(board = {
                        _,
                        _,
                        _,
                        ->
                        AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_NOT_ASSIGNED, 403))
                    }),
                )
            notAssigned.onCode(CODE)
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.NotAvailable), notAssigned.uiState.value.phase)

            val suspended =
                viewModel(
                    FakeGuideWorkRepository(
                        board = { _, _, _ -> AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_SUSPENDED, 403)) },
                    ),
                )
            suspended.onCode(CODE)
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.Suspended), suspended.uiState.value.phase)
        }

    @Test
    fun `the same code right after scan next is ignored for a moment`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository()
            val vm = viewModel(repository)
            vm.onCode(CODE)
            runCurrent()
            vm.next()
            vm.onCode(CODE)
            runCurrent()
            assertEquals(1, repository.boardCalls.size)

            advanceTimeBy(GuideScanViewModel.SAME_CODE_PAUSE + 1.seconds)
            vm.onCode(CODE)
            runCurrent()
            assertEquals(2, repository.boardCalls.size)
        }

    @Test
    fun `undo - done - then closed for the day`() =
        runViewModelTest {
            var closed = false
            val repository =
                FakeGuideWorkRepository(
                    undo = { _, _ ->
                        if (closed) {
                            AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.BOARDING_UNDO_CLOSED))
                        } else {
                            AppResult.Success(Unit)
                        }
                    },
                )
            val vm = viewModel(repository)
            vm.onCode(CODE)
            runCurrent()
            vm.undo()
            runCurrent()
            assertEquals(ScanPhase.Undone("Mona Saeed"), vm.uiState.value.phase)

            closed = true
            vm.next()
            advanceTimeBy(GuideScanViewModel.SAME_CODE_PAUSE + 1.seconds)
            vm.onCode(CODE)
            runCurrent()
            vm.undo()
            runCurrent()
            assertEquals(UndoProblem.Closed, assertIs<ScanPhase.Result<GuideBoardedBookingDto>>(vm.uiState.value.phase).undoProblem)
        }

    @Test
    fun `a typed reference is sent without spaces`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository()
            val vm = viewModel(repository)
            vm.openRef()
            vm.onRefText(" BRL-7K4M 2X9P ")
            vm.submitRef()
            runCurrent()
            assertEquals(BoardingScan.Typed("BRL-7K4M2X9P"), repository.boardCalls.single().third)
        }

    @Test
    fun `an answer that comes back under another sign-in is dropped - scan and undo`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository()
            val vm = viewModel(repository)
            vm.onCode(CODE)
            runCurrent()
            // The account changes while the undo is out (MG-M2 review #4, MG-M3: the engine checks the port's sign-in).
            repository.undo = { _, _ ->
                repository.currentSignIn = 2L
                AppResult.Success(Unit)
            }
            vm.undo()
            runCurrent()
            assertEquals(ScanPhase.Looking, vm.uiState.value.phase)

            repository.board = { _, _, _ ->
                repository.currentSignIn = 3L
                AppResult.Success(sampleBoarding())
            }
            vm.onCode("another ticket")
            runCurrent()
            assertEquals(ScanPhase.Looking, vm.uiState.value.phase)
        }

    @Test
    fun `a sign-out ends the scanner`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository()
            val vm = viewModel(repository)
            repository.signedOutState.value = true
            runCurrent()
            assertTrue(vm.uiState.value.signedOut)
        }

    private companion object {
        const val CODE = "v1.eyJiIjoiMSJ9.c2ln"
        val START = Instant.parse("2026-12-20T02:50:00Z")
    }
}

package eg.seero.core.boarding

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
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
 * The scan engine on a hand-written port (MG-M3): what both modes share. Each mode's view model tests keep covering the
 * same rules through its wrapper; these pin the engine itself, the seam's refusal order, and the MG-M2 review #4 rule that
 * an answer from an ended sign-in is dropped.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScanEngineTest {
    private data class Traveller(
        override val ref: String,
        override val name: String,
    ) : BoardedTraveller

    private data class Answer(
        override val result: String,
        override val booking: Traveller? = TRAVELLER,
        override val boardedAt: String? = "2026-12-20T04:58:00+02:00",
        override val reason: String? = null,
        override val movedTo: String? = null,
    ) : BoardingAnswer<Traveller>

    private class FakePort(
        var board: suspend (String, BoardingScan) -> AppResult<BoardingAnswer<Traveller>> = { _, _ ->
            AppResult.Success(Answer(BoardingAnswer.BOARDED))
        },
        var undo: suspend (String) -> AppResult<Unit> = { AppResult.Success(Unit) },
        /** Host mode's reading by default: any FORBIDDEN or NOT_FOUND is not available, unless named a suspension. */
        var refusal: (AppError) -> BoardingRefusal = { error ->
            val api = error as? AppError.Api
            when {
                api?.reason == SUSPENDED -> BoardingRefusal.Suspended
                api?.code == ApiErrorCodes.FORBIDDEN || api?.code == ApiErrorCodes.NOT_FOUND -> BoardingRefusal.NotAvailable
                else -> BoardingRefusal.Other
            }
        },
    ) : BoardingPort<Traveller> {
        val signedOutState = MutableStateFlow(false)
        override val signedOut = signedOutState
        override var currentSignIn: Long = 1L

        val boardings = mutableListOf<Pair<String, BoardingScan>>()
        val undone = mutableListOf<String>()

        override suspend fun board(
            idempotencyKey: String,
            scan: BoardingScan,
        ): AppResult<BoardingAnswer<Traveller>> {
            boardings += idempotencyKey to scan
            return board.invoke(idempotencyKey, scan)
        }

        override suspend fun undo(ref: String): AppResult<Unit> {
            undone += ref
            return undo.invoke(ref)
        }

        override fun refusal(error: AppError): BoardingRefusal = refusal.invoke(error)
    }

    // The engine runs in backgroundScope: its sign-out collector never ends, and runTest would wait for it.
    private fun TestScope.engine(port: FakePort): ScanEngine<Traveller> {
        var keys = 0
        val clock =
            object : Clock {
                override fun now(): Instant = START + testScheduler.currentTime.milliseconds
            }
        return ScanEngine(port, backgroundScope, clock, newKey = { "key-${++keys}" }).also { runCurrent() }
    }

    private fun ScanEngine<Traveller>.phase() = state.value.phase

    private fun ScanEngine<Traveller>.outcome() = assertIs<ScanPhase.Result<Traveller>>(phase()).outcome

    private fun failure(
        code: String,
        status: Int,
        reason: String? = null,
        retryAfter: Long? = null,
    ): AppResult<Nothing> =
        AppResult.Failure(AppError.Api(code, message = null, httpStatus = status, reason = reason, retryAfterSeconds = retryAfter))

    @Test
    fun `each result reads as its outcome - an unknown result or reason did not board`() =
        runTest {
            val answers =
                listOf(
                    Answer(BoardingAnswer.BOARDED) to ScanOutcome.Boarded(TRAVELLER, BOARDED_AT),
                    Answer(BoardingAnswer.ALREADY_BOARDED) to ScanOutcome.AlreadyBoarded(TRAVELLER, BOARDED_AT),
                    Answer(BoardingAnswer.WRONG_DEPARTURE, booking = null, boardedAt = null) to ScanOutcome.WrongDeparture,
                    Answer(BoardingAnswer.NOT_VALID, null, null, BoardingAnswer.REASON_UNREADABLE) to
                        ScanOutcome.NotValid(NotValidReason.Unreadable),
                    Answer(BoardingAnswer.NOT_VALID, null, null, BoardingAnswer.REASON_REVOKED) to
                        ScanOutcome.NotValid(NotValidReason.Revoked),
                    Answer(BoardingAnswer.NOT_VALID, null, null, BoardingAnswer.REASON_NOT_TODAY) to
                        ScanOutcome.NotValid(NotValidReason.NotToday),
                    // MR-B1: a code made before its booking moved says where it went; only with REVOKED, and only a date.
                    Answer(BoardingAnswer.NOT_VALID, null, null, BoardingAnswer.REASON_REVOKED, movedTo = "2026-12-27") to
                        ScanOutcome.NotValid(NotValidReason.Revoked, LocalDate(2026, 12, 27)),
                    Answer(BoardingAnswer.NOT_VALID, null, null, BoardingAnswer.REASON_NOT_TODAY, movedTo = "2026-12-27") to
                        ScanOutcome.NotValid(NotValidReason.NotToday),
                    Answer(BoardingAnswer.NOT_VALID, null, null, BoardingAnswer.REASON_REVOKED, movedTo = "not a date") to
                        ScanOutcome.NotValid(NotValidReason.Revoked),
                    Answer(BoardingAnswer.NOT_VALID, null, null, "SOMETHING_NEW") to ScanOutcome.NotValid(NotValidReason.Unknown),
                    Answer("SOMETHING_NEW", null, null) to ScanOutcome.NotValid(NotValidReason.Unknown),
                    Answer(BoardingAnswer.BOARDED, boardedAt = "not a time") to ScanOutcome.Boarded(TRAVELLER, null),
                )
            answers.forEach { (answer, expected) ->
                val engine = engine(FakePort(board = { _, _ -> AppResult.Success(answer) }))
                engine.onCode(CODE)
                assertEquals(ScanPhase.Checking, engine.phase())
                runCurrent()
                assertEquals(expected, engine.outcome())
            }
        }

    @Test
    fun `one key per scan - try again after no answer resends it - scan next and a typed reference get new ones`() =
        runTest {
            var answer: AppResult<BoardingAnswer<Traveller>> = AppResult.Failure(AppError.Network)
            val port = FakePort(board = { _, _ -> answer })
            val engine = engine(port)
            engine.onCode(CODE)
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.NoAnswer), engine.phase())

            answer = AppResult.Success(Answer(BoardingAnswer.BOARDED))
            engine.retry()
            runCurrent()
            engine.retry() // not after a result: nothing is sent
            runCurrent()
            engine.next()
            engine.onCode("another ticket")
            runCurrent()
            engine.openRef()
            engine.onRefText("BRL-1")
            engine.submitRef()
            runCurrent()

            assertEquals(
                listOf(
                    "key-1" to BoardingScan.Code(CODE),
                    "key-1" to BoardingScan.Code(CODE),
                    "key-2" to BoardingScan.Code("another ticket"),
                    "key-3" to BoardingScan.Typed("BRL-1"),
                ),
                port.boardings,
            )
        }

    @Test
    fun `the same code is ignored for a moment after scan next - another code is taken at once`() =
        runTest {
            val port = FakePort()
            val engine = engine(port)
            repeat(3) { engine.onCode(CODE) }
            runCurrent()
            engine.next()
            engine.onCode(CODE)
            runCurrent()
            assertEquals(1, port.boardings.size)

            advanceTimeBy(ScanEngine.SAME_CODE_PAUSE + 1.seconds)
            engine.onCode(CODE)
            runCurrent()
            engine.next()
            engine.onCode("the next traveller")
            runCurrent()
            assertEquals(3, port.boardings.size)
        }

    @Test
    fun `the contract's limits - a code over 512 is not ours without a request - a reference over 32 is too long`() =
        runTest {
            val port = FakePort()
            val engine = engine(port)
            engine.onCode("x".repeat(ScanEngine.QR_PAYLOAD_MAX + 1))
            assertEquals(ScanOutcome.NotValid(NotValidReason.Unreadable), engine.outcome())

            engine.openRef()
            engine.submitRef()
            assertEquals(
                RefProblem.Missing,
                engine.state.value.ref
                    ?.problem,
            )
            engine.onRefText("B".repeat(ScanEngine.REF_MAX + 1))
            engine.submitRef()
            assertEquals(
                RefProblem.TooLong,
                engine.state.value.ref
                    ?.problem,
            )
            engine.onRefText(" " + "B".repeat(ScanEngine.REF_MAX) + " ")
            engine.submitRef()
            assertNull(engine.state.value.ref)
            runCurrent()
            assertEquals(listOf(BoardingScan.Typed("B".repeat(ScanEngine.REF_MAX))), port.boardings.map { it.second })
        }

    @Test
    fun `refusals - the codes the engine reads come before the mode's refusal`() =
        runTest {
            // A mode reading every error as a suspension still gets a validation error and a rate limit for what they are.
            val suspendedForAll = { _: AppError -> BoardingRefusal.Suspended }
            mapOf(
                failure(ApiErrorCodes.VALIDATION_FAILED, 400) to ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Unreadable)),
                failure(ApiErrorCodes.RATE_LIMITED, 429, retryAfter = 120) to ScanPhase.Failed(ScanProblem.TooMany(START + 120.seconds)),
                failure(ApiErrorCodes.FORBIDDEN, 403) to ScanPhase.Failed(ScanProblem.Suspended),
            ).forEach { (answer, expected) ->
                val engine = engine(FakePort(board = { _, _ -> answer }, refusal = suspendedForAll))
                engine.onCode(CODE)
                runCurrent()
                assertEquals(expected, engine.phase())
            }
            mapOf(
                failure(ApiErrorCodes.FORBIDDEN, 403, reason = SUSPENDED) to ScanProblem.Suspended,
                failure(ApiErrorCodes.NOT_FOUND, 404) to ScanProblem.NotAvailable,
                failure(ApiErrorCodes.RATE_LIMITED, 429) to ScanProblem.TooMany(null),
                // Not "no answer": a new scan (a new key) is the way on, never "Try again" with this one.
                failure(ApiErrorCodes.CONFLICT, 409, reason = ApiErrorReasons.IDEMPOTENCY_KEY_REUSED) to
                    ScanProblem.Other(AppError.Api(ApiErrorCodes.CONFLICT, null, 409, ApiErrorReasons.IDEMPOTENCY_KEY_REUSED)),
                failure(ApiErrorCodes.INTERNAL_ERROR, 500) to ScanProblem.NoAnswer,
                AppResult.Failure(AppError.Timeout) to ScanProblem.NoAnswer,
            ).forEach { (answer, problem) ->
                val engine = engine(FakePort(board = { _, _ -> answer }))
                engine.onCode(CODE)
                runCurrent()
                assertEquals(ScanPhase.Failed(problem), engine.phase())
            }
        }

    @Test
    fun `a typed reference the server refuses opens its form again`() =
        runTest {
            val engine = engine(FakePort(board = { _, _ -> failure(ApiErrorCodes.VALIDATION_FAILED, 400) }))
            engine.openRef()
            engine.onRefText("BRL-1")
            engine.submitRef()
            runCurrent()
            assertEquals(RefForm(text = "BRL-1", problem = RefProblem.Rejected), engine.state.value.ref)
            assertEquals(ScanPhase.Looking, engine.phase())
        }

    @Test
    fun `undo - done - closed - not available - suspended - and nothing new starts while it is out`() =
        runTest {
            val pending = CompletableDeferred<AppResult<Unit>>()
            val port = FakePort(undo = { pending.await() })
            val engine = engine(port)
            engine.onCode(CODE)
            runCurrent()
            engine.undo()
            assertTrue(engine.state.value.busy)
            engine.openRef()
            engine.next()
            engine.onCode("the next traveller")
            assertNull(engine.state.value.ref)
            assertEquals(1, port.boardings.size)
            pending.complete(AppResult.Success(Unit))
            runCurrent()
            assertEquals(ScanPhase.Undone(TRAVELLER.name), engine.phase())
            assertEquals(listOf(TRAVELLER.ref), port.undone)

            mapOf(
                failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.BOARDING_UNDO_CLOSED) to UndoProblem.Closed,
                failure(ApiErrorCodes.NOT_FOUND, 404) to UndoProblem.NotAvailable,
                AppResult.Failure(AppError.Network) to UndoProblem.Other(AppError.Network),
            ).forEach { (answer, problem) ->
                val other = engine(FakePort(undo = { answer }))
                other.onCode(CODE)
                runCurrent()
                other.undo()
                runCurrent()
                val result = assertIs<ScanPhase.Result<Traveller>>(other.phase())
                assertEquals(problem, result.undoProblem)
                assertFalse(result.undoing)
            }

            val suspended = engine(FakePort(undo = { failure(ApiErrorCodes.FORBIDDEN, 403, SUSPENDED) }))
            suspended.onCode(CODE)
            runCurrent()
            suspended.undo()
            runCurrent()
            assertEquals(ScanPhase.Failed(ScanProblem.Suspended), suspended.phase())
        }

    @Test
    fun `undo is offered for boarded tickets only`() =
        runTest {
            val port = FakePort(board = { _, _ -> AppResult.Success(Answer(BoardingAnswer.WRONG_DEPARTURE, null, null)) })
            val engine = engine(port)
            engine.onCode(CODE)
            runCurrent()
            engine.undo()
            runCurrent()
            assertTrue(port.undone.isEmpty())
        }

    @Test
    fun `a scan's answer from an ended sign-in is dropped - and try again has nothing to resend`() =
        runTest {
            val answer = CompletableDeferred<AppResult<BoardingAnswer<Traveller>>>()
            val port = FakePort(board = { _, _ -> answer.await() })
            val engine = engine(port)
            engine.onCode(CODE)
            runCurrent()
            port.currentSignIn = 2L
            answer.complete(AppResult.Failure(AppError.Network))
            runCurrent()

            assertEquals(ScanPhase.Looking, engine.phase(), "neither the old answer nor a stuck Checking")
            engine.retry()
            runCurrent()
            assertEquals(1, port.boardings.size)
        }

    @Test
    fun `an undo's answer from an ended sign-in is dropped`() =
        runTest {
            val answer = CompletableDeferred<AppResult<Unit>>()
            val port = FakePort(undo = { answer.await() })
            val engine = engine(port)
            engine.onCode(CODE)
            runCurrent()
            engine.undo()
            port.currentSignIn = 2L
            answer.complete(AppResult.Success(Unit))
            runCurrent()

            assertEquals(ScanPhase.Looking, engine.phase())
            assertFalse(engine.state.value.busy)
        }

    @Test
    fun `the torch toggles - and a sign-out closes the scanner`() =
        runTest {
            val port = FakePort()
            val engine = engine(port)
            engine.toggleTorch()
            assertTrue(engine.state.value.torchOn)
            engine.torchOff()
            assertFalse(engine.state.value.torchOn)

            port.signedOutState.value = true
            runCurrent()
            assertTrue(engine.state.value.signedOut)
        }

    private companion object {
        val START: Instant = Instant.parse("2026-12-20T02:50:00Z")
        val BOARDED_AT: Instant = Instant.parse("2026-12-20T04:58:00+02:00")
        val TRAVELLER = Traveller("BRL-7K4M2X9P", "Mona Saeed")
        const val CODE = "v1.eyJiIjoiMSJ9.c2ln"
        const val SUSPENDED = "SUSPENDED_FOR_TEST"
    }
}

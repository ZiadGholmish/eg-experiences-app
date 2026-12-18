package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.model.BookingDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

/**
 * A booking's details cache-then-network (MO-M1): the booking kept on the phone shows at once, the server's answer
 * replaces it, and when the server cannot be had the kept one stays saying since when, its code the one kept for the bus.
 */
class KeptBookingViewModelTest {
    private val ref = "BRL-7K4M2X9P"
    private val keptAt = Instant.parse("2026-11-19T08:42:00Z")

    @Test
    fun `the kept booking shows at once - no skeleton - and the server's answer replaces it`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<BookingDto>>()
            val kept = BookingFixtures.heldBooking(status = "CONFIRMED")
            val fresh = kept.copy(partySize = kept.partySize + 1)
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(bookingByRef = { answer.await() }, keptBooking = { KeptBooking(kept, keptAt) }),
                )
            advanceUntilIdle()

            assertFalse(vm.uiState.value.isLoading, "the kept booking, not a skeleton")
            assertEquals(kept, vm.uiState.value.booking)
            assertEquals(BoardingCode.Loading, vm.uiState.value.boarding, "its code still comes from the server")
            assertNull(vm.uiState.value.keptSince, "not stale yet: the server is still being asked")

            answer.complete(AppResult.Success(fresh))
            advanceUntilIdle()
            assertEquals(fresh, vm.uiState.value.booking)
            assertNull(vm.uiState.value.keptSince)
            assertIs<BoardingCode.Shown>(vm.uiState.value.boarding)
        }

    @Test
    fun `no signal - the kept booking stays - says since when - with the code kept for the bus`() =
        runViewModelTest {
            val kept = BookingFixtures.heldBooking(status = "CONFIRMED")
            val code = BookingFixtures.ticketCode()
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Network) },
                        ticket = { AppResult.Failure(AppError.Network) },
                        savedTicket = { code },
                        keptBooking = { KeptBooking(kept, keptAt) },
                    ),
                )
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(kept, state.booking)
            assertNull(state.error, "the kept ticket, not an error page")
            assertEquals(keptAt, state.keptSince)
            assertEquals(BoardingCode.Shown(code, saved = true), state.boarding)
        }

    @Test
    fun `a booking the server does not know is never shown kept`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Api(ApiErrorCodes.NOT_FOUND, null, httpStatus = 404)) },
                        keptBooking = { KeptBooking(BookingFixtures.heldBooking(status = "CONFIRMED"), keptAt) },
                    ),
                )
            advanceUntilIdle()

            assertNull(vm.uiState.value.booking)
            assertEquals(ApiErrorCodes.NOT_FOUND, (vm.uiState.value.error as AppError.Api).code)
            assertNull(vm.uiState.value.keptSince)
        }

    @Test
    fun `a failed refresh says since when the shown booking was current - a good one clears it`() =
        runViewModelTest {
            val shown = BookingFixtures.heldBooking(status = "CONFIRMED")
            var answer: AppResult<BookingDto> = AppResult.Success(shown)
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(bookingByRef = { answer }, keptBooking = { KeptBooking(shown, keptAt) }),
                )
            advanceUntilIdle()
            assertNull(vm.uiState.value.keptSince)

            answer = AppResult.Failure(AppError.Timeout)
            vm.refresh()
            advanceUntilIdle()
            assertEquals(keptAt, vm.uiState.value.keptSince)

            answer = AppResult.Success(shown)
            vm.refresh()
            advanceUntilIdle()
            assertNull(vm.uiState.value.keptSince)
        }

    @Test
    fun `right after paying the kept hold never shows - the server's confirmed booking does`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<BookingDto>>()
            val hold = BookingFixtures.heldBooking(status = "PAYMENT_PENDING")
            val paid = hold.copy(status = "CONFIRMED", holdExpiresAt = null)
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(bookingByRef = { answer.await() }, keptBooking = { KeptBooking(hold, keptAt) }),
                    offersCancel = false,
                )
            advanceUntilIdle()

            assertEquals(true, vm.uiState.value.isLoading, "the confirmation waits for the server, not the kept hold")
            assertNull(vm.uiState.value.booking)

            answer.complete(AppResult.Success(paid))
            advanceUntilIdle()
            assertEquals(
                TicketState.Confirmed,
                vm.uiState.value.booking
                    ?.ticketState,
            )
        }

    @Test
    fun `right after paying with no signal the kept booking stands in - saying since when`() =
        runViewModelTest {
            val kept = BookingFixtures.heldBooking(status = "CONFIRMED")
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Network) },
                        keptBooking = { KeptBooking(kept, keptAt) },
                    ),
                    offersCancel = false,
                )
            advanceUntilIdle()

            assertEquals(kept, vm.uiState.value.booking)
            assertEquals(keptAt, vm.uiState.value.keptSince)
        }

    @Test
    fun `a server error is said as such - the kept booking does not cover it - on either entry`() =
        runViewModelTest {
            val serverError = AppError.Api(ApiErrorCodes.UNKNOWN, null, httpStatus = 500)
            for (details in listOf(true, false)) {
                val vm =
                    BookingConfirmedViewModel(
                        ref,
                        FakeBookingRepository(
                            bookingByRef = { AppResult.Failure(serverError) },
                            keptBooking = { KeptBooking(BookingFixtures.heldBooking(status = "PAYMENT_PENDING"), keptAt) },
                        ),
                        offersCancel = details,
                    )
                advanceUntilIdle()

                assertNull(vm.uiState.value.booking, "details=$details")
                assertEquals(serverError, vm.uiState.value.error)
                assertNull(vm.uiState.value.keptSince)
            }
        }

    /** Review round 2 N1: a timeout (a line too weak to answer at the bus) keeps the booking, as no signal does. */
    @Test
    fun `load times out on the details - the kept booking stays - saying since when`() =
        runViewModelTest {
            val kept = BookingFixtures.heldBooking(status = "CONFIRMED")
            val code = BookingFixtures.ticketCode()
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Timeout) },
                        ticket = { AppResult.Failure(AppError.Timeout) },
                        savedTicket = { code },
                        keptBooking = { KeptBooking(kept, keptAt) },
                    ),
                )
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(kept, state.booking)
            assertNull(state.error)
            assertEquals(keptAt, state.keptSince)
            assertEquals(BoardingCode.Shown(code, saved = true), state.boarding)
        }

    @Test
    fun `load times out right after paying - the kept booking stands in - saying since when`() =
        runViewModelTest {
            val kept = BookingFixtures.heldBooking(status = "CONFIRMED")
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Timeout) },
                        keptBooking = { KeptBooking(kept, keptAt) },
                    ),
                    offersCancel = false,
                )
            advanceUntilIdle()

            assertEquals(kept, vm.uiState.value.booking)
            assertNull(vm.uiState.value.error)
            assertEquals(keptAt, vm.uiState.value.keptSince)
        }
}

package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingReviewDto
import eg.seero.feature.booking.model.TicketCodeDto
import eg.seero.feature.booking.model.rateable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The ticket's read (MV-M13): a return to the screen reads the booking again quietly, keeping what is shown while the
 * new read is on its way and when it fails, so a review just sent takes "Rate your trip" away without a skeleton.
 */
class BookingConfirmedViewModelTest {
    private val ref = "BRL-7K4M2X9P"

    @Test
    fun `a refresh replaces the booking without showing the skeleton`() =
        runViewModelTest {
            var booking = BookingFixtures.heldBooking(status = "COMPLETED", canReview = true)
            val vm = BookingConfirmedViewModel(ref, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
            advanceUntilIdle()
            assertTrue(assertNotNull(vm.uiState.value.booking).rateable)

            booking = booking.copy(canReview = false, review = BookingReviewDto("r1", "pending"))
            vm.refresh()
            assertFalse(vm.uiState.value.isLoading, "no skeleton while it reads again")
            advanceUntilIdle()

            assertFalse(assertNotNull(vm.uiState.value.booking).rateable, "reviewed: no Rate")
        }

    @Test
    fun `a failed refresh keeps the ticket shown`() =
        runViewModelTest {
            val shown = BookingFixtures.heldBooking(status = "CONFIRMED")
            var answer: AppResult<BookingDto> = AppResult.Success(shown)
            val vm = BookingConfirmedViewModel(ref, FakeBookingRepository(bookingByRef = { answer }))
            advanceUntilIdle()

            answer = AppResult.Failure(AppError.Network)
            vm.refresh()
            advanceUntilIdle()

            assertEquals(shown, vm.uiState.value.booking)
            assertNull(vm.uiState.value.error, "the ticket stays, no error over it")
            assertFalse(vm.uiState.value.isLoading)
        }

    @Test
    fun `a refresh while the first read is on its way does nothing`() =
        runViewModelTest {
            val first = CompletableDeferred<AppResult<BookingDto>>()
            var reads = 0
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(bookingByRef = {
                        reads++
                        first.await()
                    }),
                )
            advanceUntilIdle()
            vm.refresh()
            advanceUntilIdle()
            assertEquals(1, reads)

            first.complete(AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED")))
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.booking)
        }

    @Test
    fun `a refresh over an error reads it again in full`() =
        runViewModelTest {
            var answer: AppResult<BookingDto> = AppResult.Failure(AppError.Network)
            val vm = BookingConfirmedViewModel(ref, FakeBookingRepository(bookingByRef = { answer }))
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.error)

            answer = AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED"))
            vm.refresh()
            assertTrue(vm.uiState.value.isLoading)
            advanceUntilIdle()

            assertNull(vm.uiState.value.error)
            assertNotNull(vm.uiState.value.booking)
        }

    // ---------- The boarding code (M5-M4) ----------

    @Test
    fun `a confirmed booking shows its code from the server`() =
        runViewModelTest {
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED")) })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode()), vm.uiState.value.boarding)
            assertEquals(listOf(ref), repository.ticketReads)
        }

    @Test
    fun `a cancelled booking shows no code and forgets a kept one`() =
        runViewModelTest {
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CANCELLED")) })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
            assertEquals(listOf(ref), repository.forgottenTickets)
        }

    @Test
    fun `a date called off shows no code though the status says confirmed`() =
        runViewModelTest {
            val booking = BookingFixtures.heldBooking(status = "CONFIRMED", dateCalledOff = true)
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(booking) })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
            assertEquals(listOf(ref), repository.forgottenTickets)
        }

    @Test
    fun `a confirmed booking the server has no code for says so`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED")) },
                    ticket = { AppResult.Failure(AppError.Api(ApiErrorCodes.CONFLICT, null, CONFLICT, reason = "TICKET_NOT_AVAILABLE")) },
                    savedTicket = { BookingFixtures.ticketCode() },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.Unavailable, vm.uiState.value.boarding, "never the kept code once the server said none")
        }

    @Test
    fun `the code not reached - the kept one shows - saying so`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED")) },
                    ticket = { AppResult.Failure(AppError.Network) },
                    savedTicket = { BookingFixtures.ticketCode() },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode(), saved = true), vm.uiState.value.boarding)
        }

    @Test
    fun `a server error on the code is not offline - the kept code does not show`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED")) },
                    ticket = { AppResult.Failure(SERVER_ERROR) },
                    savedTicket = { BookingFixtures.ticketCode() },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.Failed(SERVER_ERROR), vm.uiState.value.boarding)
            assertTrue(repository.savedTicketReads.isEmpty(), "online: never \"you're offline\" under a fresh booking")
        }

    @Test
    fun `the code not reached and none kept - Try again reads only the code`() =
        runViewModelTest {
            var ticket: AppResult<TicketCodeDto> = AppResult.Failure(AppError.Timeout)
            var bookingReads = 0
            val repository =
                FakeBookingRepository(
                    bookingByRef = {
                        bookingReads++
                        AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED"))
                    },
                    ticket = { ticket },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()
            assertEquals(BoardingCode.Failed(AppError.Timeout), vm.uiState.value.boarding)

            ticket = AppResult.Success(BookingFixtures.ticketCode())
            vm.retryBoarding()
            assertEquals(BoardingCode.Loading, vm.uiState.value.boarding)
            advanceUntilIdle()

            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode()), vm.uiState.value.boarding)
            assertEquals(1, bookingReads)
        }

    @Test
    fun `no signal at all - the booking unreadable - the kept code still shows`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Failure(AppError.Network) },
                    ticket = { AppResult.Failure(AppError.Network) },
                    savedTicket = { BookingFixtures.ticketCode() },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            val state = vm.uiState.value
            assertNull(state.booking)
            assertEquals(AppError.Network, state.error)
            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode(), saved = true), state.boarding)
        }

    @Test
    fun `a booking that is not found never shows a kept code`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Failure(AppError.Api(ApiErrorCodes.NOT_FOUND, null, NOT_FOUND)) },
                    savedTicket = { BookingFixtures.ticketCode() },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
            assertTrue(repository.savedTicketReads.isEmpty())
        }

    @Test
    fun `a refresh reads the code again - a booking cancelled meanwhile drops it`() =
        runViewModelTest {
            var booking = BookingFixtures.heldBooking(status = "CONFIRMED")
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(booking) })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()
            assertIs<BoardingCode.Shown>(vm.uiState.value.boarding)

            booking = booking.copy(status = "CANCELLED")
            vm.refresh()
            advanceUntilIdle()

            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
            assertEquals(listOf(ref), repository.forgottenTickets)
        }

    @Test
    fun `a refresh whose code read fails keeps the code shown`() =
        runViewModelTest {
            var ticket: AppResult<TicketCodeDto> = AppResult.Success(BookingFixtures.ticketCode())
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED")) },
                    ticket = { ticket },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            ticket = AppResult.Failure(AppError.Network)
            vm.refresh()
            advanceUntilIdle()

            assertEquals(2, repository.ticketReads.size, "read again with the booking")
            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode()), vm.uiState.value.boarding)
        }

    /** M5-M4 review #1: "Try again" on its way, then a return to the screen whose booking read fails. */
    @Test
    fun `a retry cancelled by a failed refresh does not leave the code on its placeholder`() =
        runViewModelTest {
            var ticket: suspend () -> AppResult<TicketCodeDto> = { AppResult.Failure(AppError.Network) }
            var booking: AppResult<BookingDto> = AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED"))
            val repository = FakeBookingRepository(bookingByRef = { booking }, ticket = { ticket() })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()
            assertEquals(BoardingCode.Failed(AppError.Network), vm.uiState.value.boarding)

            val never = CompletableDeferred<AppResult<TicketCodeDto>>()
            ticket = { never.await() }
            vm.retryBoarding()
            advanceUntilIdle()
            assertEquals(BoardingCode.Loading, vm.uiState.value.boarding)

            booking = AppResult.Failure(AppError.Network)
            vm.refresh()
            advanceUntilIdle()

            assertEquals(BoardingCode.Failed(AppError.Network), vm.uiState.value.boarding, "\"Try again\" again, not a skeleton")
        }

    @Test
    fun `a retry cancelled by a failed refresh shows the kept code when there is one`() =
        runViewModelTest {
            var ticket: suspend () -> AppResult<TicketCodeDto> = { AppResult.Failure(AppError.Network) }
            var booking: AppResult<BookingDto> = AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED"))
            var saved: TicketCodeDto? = null
            val repository = FakeBookingRepository(bookingByRef = { booking }, ticket = { ticket() }, savedTicket = { saved })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            val never = CompletableDeferred<AppResult<TicketCodeDto>>()
            ticket = { never.await() }
            vm.retryBoarding()
            advanceUntilIdle()
            booking = AppResult.Failure(AppError.Timeout)
            saved = BookingFixtures.ticketCode()
            vm.refresh()
            advanceUntilIdle()

            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode(), saved = true), vm.uiState.value.boarding)
        }

    /** M5-M4 review #9: a past or cancelled ticket does not ask for a code on every return to it. */
    @Test
    fun `a refresh of a booking shown cancelled does not read the code`() =
        runViewModelTest {
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CANCELLED")) })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()
            val reads = repository.ticketReads.size

            vm.refresh()
            advanceUntilIdle()

            assertEquals(reads, repository.ticketReads.size)
            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
        }

    @Test
    fun `a refresh of an unpaid booking now confirmed reads its code`() =
        runViewModelTest {
            var booking = BookingFixtures.heldBooking(status = "HELD")
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(booking) })
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            booking = booking.copy(status = "CONFIRMED", holdExpiresAt = null)
            vm.refresh()
            advanceUntilIdle()

            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode()), vm.uiState.value.boarding)
        }

    private companion object {
        const val CONFLICT = 409
        const val NOT_FOUND = 404
        val SERVER_ERROR = AppError.Api(code = "INTERNAL_ERROR", message = null, httpStatus = 500)
    }
}

package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * The boarding code's window on the ticket (MO-M2, openapi `getBookingTicket`): a code fetched ahead shows the day it
 * boards, never as boarding now; one past its day never shows; the ticket follows the server-corrected clock across both
 * deadlines while it is open; and a code kept on the phone opens with no signal.
 */
class BoardingWindowViewModelTest {
    private val ref = "BRL-7K4M2X9P"
    private val code = BookingFixtures.ticketCode()
    private val confirmed = BookingFixtures.heldBooking(status = "CONFIRMED")

    /** The example code's day, 2026-11-21 in Cairo. */
    private val day = LocalDate(2026, 11, 21)

    @Test
    fun `offline - the code kept on the phone opens inside its window`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Network) },
                        ticket = { AppResult.Failure(AppError.Network) },
                        savedTicket = { code },
                    ),
                )
            runCurrent()

            assertEquals(BoardingCode.Shown(code, saved = true), vm.uiState.value.boarding)
        }

    @Test
    fun `fetched ahead - before its day the code says the day it boards`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Success(confirmed) },
                        ticketClock = { BookingFixtures.BEFORE_TICKET_DAY },
                    ),
                )
            runCurrent()

            assertEquals(BoardingCode.Shown(code, validOn = day), vm.uiState.value.boarding)
        }

    @Test
    fun `offline before its day - the kept code says the day it boards too`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Timeout) },
                        ticket = { AppResult.Failure(AppError.Timeout) },
                        savedTicket = { code },
                        ticketClock = { BookingFixtures.BEFORE_TICKET_DAY },
                    ),
                )
            runCurrent()

            assertEquals(BoardingCode.Shown(code, saved = true, validOn = day), vm.uiState.value.boarding)
        }

    @Test
    fun `left open - the code boards when its day starts and goes when it ends - by the server's clock`() =
        runViewModelTest {
            val start = BookingFixtures.BEFORE_TICKET_DAY
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Success(confirmed) },
                        ticketClock = { start + testScheduler.currentTime.milliseconds },
                    ),
                )
            runCurrent()
            assertEquals(BoardingCode.Shown(code, validOn = day), vm.uiState.value.boarding)

            // validFrom is 2026-11-21T00:00+02:00, 36 hours after the start.
            advanceTimeBy(36.hours - 1.milliseconds)
            runCurrent()
            assertEquals(day, (vm.uiState.value.boarding as BoardingCode.Shown).validOn, "a moment before: still ahead")
            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(BoardingCode.Shown(code), vm.uiState.value.boarding, "its day: the code to board with")

            advanceTimeBy(24.hours)
            runCurrent()
            assertEquals(BoardingCode.Unavailable, vm.uiState.value.boarding, "its day is over: it boards nobody")
        }

    @Test
    fun `back in front offline after the night - yesterday's code is gone at once - whatever the timer did`() =
        runViewModelTest {
            var now = BookingFixtures.INSIDE_TICKET_DAY
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(confirmed) }, ticketClock = { now })
            val vm = BookingConfirmedViewModel(ref, repository)
            runCurrent()
            assertEquals(BoardingCode.Shown(code), vm.uiState.value.boarding)

            // The phone slept: the wall clock is past validUntil (22:00Z), the timer has not run. No signal on the return.
            now = Instant.parse("2026-11-22T07:00:00Z")
            repository.bookingByRef = { AppResult.Failure(AppError.Network) }
            repository.ticket = { AppResult.Failure(AppError.Network) }
            vm.refresh()
            runCurrent()

            assertEquals(BoardingCode.Unavailable, vm.uiState.value.boarding)
        }

    @Test
    fun `back in front offline on the day - a valid-on code becomes the one to board with`() =
        runViewModelTest {
            var now = BookingFixtures.BEFORE_TICKET_DAY
            val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(confirmed) }, ticketClock = { now })
            val vm = BookingConfirmedViewModel(ref, repository)
            runCurrent()
            assertEquals(BoardingCode.Shown(code, validOn = day), vm.uiState.value.boarding)

            now = BookingFixtures.INSIDE_TICKET_DAY
            repository.bookingByRef = { AppResult.Failure(AppError.Network) }
            repository.ticket = { AppResult.Failure(AppError.Network) }
            vm.refresh()
            runCurrent()

            assertEquals(BoardingCode.Shown(code), vm.uiState.value.boarding)
        }

    @Test
    fun `a wait that ends before the deadline is taken again - the code still goes on time`() =
        runViewModelTest {
            // The server-corrected clock jumps an hour ahead of the timer once (a new skew came in): the first wait ends
            // early, and the follower waits again rather than stopping.
            val start = BookingFixtures.INSIDE_TICKET_DAY
            var jump = 0.hours
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Success(confirmed) },
                        ticketClock = { start + jump + testScheduler.currentTime.milliseconds },
                    ),
                )
            runCurrent()
            jump = (-1).hours
            // validUntil is 12 hours after the start by the first clock.
            advanceTimeBy(12.hours)
            runCurrent()
            assertEquals(BoardingCode.Shown(code), vm.uiState.value.boarding, "an hour still to go by the corrected clock")

            advanceTimeBy(1.hours)
            runCurrent()
            assertEquals(BoardingCode.Unavailable, vm.uiState.value.boarding)
        }

    @Test
    fun `a code past its day by the server's clock never shows - even served`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Success(confirmed) },
                        ticketClock = { Instant.parse("2026-11-21T22:00:00Z") },
                    ),
                )
            advanceUntilIdle()

            assertEquals(BoardingCode.Unavailable, vm.uiState.value.boarding)
        }

    @Test
    fun `a cancelled booking shows no code and forgets the kept one`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CANCELLED")) },
                    savedTicket = { code },
                )
            val vm = BookingConfirmedViewModel(ref, repository)
            advanceUntilIdle()

            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
            assertTrue(ref in repository.forgottenTickets)
            assertTrue(repository.savedTicketReads.isEmpty(), "the kept code is never offered for it")
        }
}

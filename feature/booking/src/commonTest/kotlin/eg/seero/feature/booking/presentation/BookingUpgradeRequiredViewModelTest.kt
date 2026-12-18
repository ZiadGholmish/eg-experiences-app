package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant

/**
 * MU-M1: the app below the server's minimum, online. Every read of the booking and its code answers 426
 * `UPGRADE_REQUIRED` (openapi `UpgradeRequired`: on a revalidation, keep the stored answer). The ticket kept on the phone
 * stays on screen, and its saved code says to update Seero, never that the phone is offline.
 */
class BookingUpgradeRequiredViewModelTest {
    private val ref = "BRL-7K4M2X9P"
    private val keptAt = Instant.parse("2026-12-14T08:42:00Z")
    private val confirmed = BookingFixtures.heldBooking(status = "CONFIRMED")

    @Test
    fun `a 426 on the booking keeps the stored booking and its code - saying update`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(REFUSED) },
                        ticket = { AppResult.Failure(REFUSED) },
                        savedTicket = { BookingFixtures.ticketCode() },
                        keptBooking = { KeptBooking(confirmed, keptAt) },
                    ),
                    connectivity = FakeConnectivity(),
                )
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.offline, "online: no offline banner")
            assertEquals(confirmed, state.booking)
            assertNull(state.error, "the stored ticket, not an error")
            assertEquals(keptAt, state.keptSince)
            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode(), saved = true, updateRequired = true), state.boarding)
        }

    @Test
    fun `a 426 on the code alone shows the kept code - saying update`() =
        runViewModelTest {
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Success(confirmed) },
                        ticket = { AppResult.Failure(REFUSED) },
                        savedTicket = { BookingFixtures.ticketCode() },
                    ),
                )
            advanceUntilIdle()

            assertEquals(BoardingCode.Shown(BookingFixtures.ticketCode(), saved = true, updateRequired = true), vm.uiState.value.boarding)
        }

    private companion object {
        val REFUSED = AppError.Api(code = ApiErrorCodes.UPGRADE_REQUIRED, message = null, httpStatus = 426)
    }
}

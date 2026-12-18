package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.StoredHold
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.navigation.HoldRoute
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * With no connection (MO-M3): a booking's details say how old they are at once and read again when the connection comes
 * back; the cancel and the payment steps, which need the server, are never sent offline (never queued either).
 */
class BookingOfflineViewModelTest {
    private val ref = "BRL-7K4M2X9P"
    private val keptAt = Instant.parse("2026-11-19T08:42:00Z")
    private val connectivity = FakeConnectivity()
    private val confirmed = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card")

    @Test
    fun `offline - the kept booking shows at once saying since when`() =
        runViewModelTest {
            connectivity.goOffline()
            val vm =
                BookingConfirmedViewModel(
                    ref,
                    FakeBookingRepository(
                        bookingByRef = { AppResult.Failure(AppError.Network) },
                        keptBooking = { KeptBooking(confirmed, keptAt) },
                    ),
                    connectivity = connectivity,
                )
            advanceUntilIdle()

            assertTrue(vm.uiState.value.offline)
            assertEquals(confirmed, vm.uiState.value.booking)
            assertEquals(keptAt, vm.uiState.value.keptSince)
        }

    @Test
    fun `the connection going - the booking on screen says how old it is - back - it is read again`() =
        runViewModelTest {
            var answer: AppResult<BookingDto> = AppResult.Success(confirmed)
            val repository = FakeBookingRepository(bookingByRef = { answer }, keptBooking = { KeptBooking(confirmed, keptAt) })
            val vm = BookingConfirmedViewModel(ref, repository, connectivity = connectivity)
            advanceUntilIdle()
            assertNull(vm.uiState.value.keptSince)

            connectivity.goOffline()
            advanceUntilIdle()
            assertEquals(keptAt, vm.uiState.value.keptSince)

            val fresh = confirmed.copy(partySize = confirmed.partySize + 1)
            answer = AppResult.Success(fresh)
            connectivity.goOnline()
            advanceUntilIdle()

            assertFalse(vm.uiState.value.offline)
            assertEquals(fresh, vm.uiState.value.booking)
            assertNull(vm.uiState.value.keptSince)
        }

    @Test
    fun `an error for want of a signal is read again when the connection comes back`() =
        runViewModelTest {
            connectivity.goOffline()
            var answer: AppResult<BookingDto> = AppResult.Failure(AppError.Network)
            val vm = BookingConfirmedViewModel(ref, FakeBookingRepository(bookingByRef = { answer }), connectivity = connectivity)
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.uiState.value.error)

            answer = AppResult.Success(confirmed)
            connectivity.goOnline()
            advanceUntilIdle()

            assertEquals(confirmed, vm.uiState.value.booking)
            assertNull(vm.uiState.value.error)
        }

    @Test
    fun `offline the cancel sheet does not open and nothing is sent`() =
        runViewModelTest {
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(confirmed) },
                    cancellationQuote = { AppResult.Success(BookingFixtures.quote()) },
                )
            val vm = BookingConfirmedViewModel(ref, repository, connectivity = connectivity)
            advanceUntilIdle()
            assertEquals(CancelOffer.Quoted(BookingFixtures.quote()), vm.uiState.value.cancelOffer)

            connectivity.goOffline()
            advanceUntilIdle()
            vm.openCancel()
            vm.confirmCancel()
            advanceUntilIdle()

            assertNull(vm.uiState.value.cancelSheet)
            assertTrue(repository.cancels.isEmpty())
        }

    // ---------- the held seats ----------

    private val hold =
        HoldRoute(
            ref = ref,
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "+201012345678",
        )
    private val placedAt = Instant.parse("2026-10-09T19:27:30Z")

    private fun TestScope.clock(): Clock =
        object : Clock {
            override fun now(): Instant = placedAt + testScheduler.currentTime.milliseconds
        }

    private fun TestScope.holdRepository() =
        FakeBookingRepository(
            heldBooking = { _, _ ->
                AppResult.Success(
                    BookingFixtures.heldBooking(
                        status = "HELD",
                        holdExpiresAt = hold.holdExpiresAt,
                        serverNow = (placedAt + testScheduler.currentTime.milliseconds).toString(),
                    ),
                )
            },
            startPayment = { _, _ -> AppResult.Success(BookingFixtures.paymentStarted()) },
        )

    @Test
    fun `offline the pay tap sends nothing - the countdown runs - back online the hold is read again`() =
        runViewModelTest {
            val repository = holdRepository()
            val store = FakeActiveHoldStore(StoredHold(hold.ref, hold.guestPhone, hold.holdExpiresAt, hold.serverNow))
            val vm = HoldViewModel(hold, repository, store, clock(), checkout = CheckoutConfig(null), connectivity = connectivity)
            vm.onStart()
            runCurrent()
            vm.onPayerNameChange("Nada Hassan")
            vm.onPayerPhoneChange("01012345678")
            val readsBefore = repository.bookingReads.size
            val secondsBefore = vm.uiState.value.secondsLeft

            connectivity.goOffline()
            runCurrent()
            vm.pay()
            testScheduler.advanceTimeBy(TWO_SECONDS)
            runCurrent()

            assertTrue(vm.uiState.value.offline)
            assertTrue(repository.payments.isEmpty(), "never sent, never queued")
            assertTrue(vm.uiState.value.secondsLeft < secondsBefore, "the countdown keeps going from the server's deadline")

            connectivity.goOnline()
            runCurrent()
            assertTrue(repository.bookingReads.size > readsBefore, "the hold as the server has it now")
            assertTrue(repository.payments.isEmpty(), "nothing sent on its own when the connection comes back")
            vm.onStop()
        }

    private companion object {
        const val TWO_SECONDS = 2_000L
    }
}

package eg.seero.feature.booking.presentation

import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.RecordingHoldReminderSchedule
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.navigation.HoldRoute
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * "Pay another way" on the held-seats screen (`abandonPayment`, 2026-11-19): while a payment waits for the provider the
 * person may give it up and pick a method again. Against a server whose booking status the test sets ([status]) and a
 * clock that moves with virtual time, as [CheckoutViewModelTest]. Never `advanceUntilIdle()` while the ticker runs.
 */
class ChangePaymentMethodViewModelTest {
    private val hold =
        HoldRoute(
            ref = "BRL-7K4M2X9P",
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "+201012345678",
        )

    private val placedAt = Instant.parse("2026-10-09T19:27:30Z")
    private val deviceStart = Instant.parse("2026-10-09T09:00:00Z")

    /** What the server says the booking is now. */
    private var status = "HELD"

    /** The server's `paymentAttemptsLeft` (2026-11-19); none by default, as an older server. */
    private var attemptsLeft: Int? = null

    private fun TestScope.elapsed(): Duration = testScheduler.currentTime.milliseconds

    private fun TestScope.deviceClock(): Clock =
        object : Clock {
            override fun now(): Instant = deviceStart + elapsed()
        }

    /** The booking as the server reads it now; a HELD read lists the methods of a server that takes test cash. */
    private fun TestScope.booking(bookingStatus: String = status): BookingDto =
        BookingFixtures.heldBooking(
            status = bookingStatus,
            holdExpiresAt = (placedAt + 15.minutes).toString(),
            serverNow = (placedAt + elapsed()).toString(),
            // As the server: no methods to offer once none can be started.
            paymentMethods = BookingFixtures.WITH_TEST_CASH.takeUnless { attemptsLeft == 0 },
            paymentAttemptsLeft = attemptsLeft,
        )

    /** `abandonPayment`'s 200: the booking HELD again (the server's side changes with it). */
    private fun TestScope.abandoned(): AppResult<BookingDto> {
        status = "HELD"
        return AppResult.Success(booking("HELD"))
    }

    private fun TestScope.repository() =
        FakeBookingRepository(
            heldBooking = { _, _ -> AppResult.Success(booking()) },
            startPayment = { _, _ ->
                status = "PAYMENT_PENDING"
                AppResult.Success(BookingFixtures.paymentStarted(walletPending = true))
            },
            abandonPayment = { abandoned() },
        )

    private val reminders = RecordingHoldReminderSchedule()
    private val store = FakeActiveHoldStore(StoredHold(hold.ref, hold.guestPhone, hold.holdExpiresAt, hold.serverNow))

    private fun TestScope.started(
        repo: FakeBookingRepository,
        connectivity: Connectivity = Connectivity.AlwaysOnline,
    ): HoldViewModel {
        val vm = HoldViewModel(hold, repo, store, deviceClock(), reminders, CheckoutConfig("eg.seero.app.dev://checkout"), connectivity)
        vm.onStart()
        runCurrent()
        return vm
    }

    /** Started, then paid with Vodafone Cash: the request waits on the phone. */
    private fun TestScope.paying(repo: FakeBookingRepository = repository()): HoldViewModel {
        val vm = started(repo)
        vm.pay()
        runCurrent()
        assertEquals(PaymentStep.AwaitingWallet, vm.uiState.value.payment)
        return vm
    }

    private fun apiError(
        code: String,
        status: Int,
    ) = AppError.Api(code = code, message = null, httpStatus = status)

    @Test
    fun `offered while waiting - asked first - then the methods are back with the server's list and no decline`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            assertTrue(vm.uiState.value.canChangeMethod)
            val heldBefore = reminders.held.size

            vm.requestChangeMethod()
            assertTrue(vm.uiState.value.isChangeMethodConfirmVisible)
            assertTrue(repo.abandons.isEmpty(), "nothing is given up before the person confirms")
            vm.confirmChangeMethod()
            runCurrent()

            assertEquals(listOf(hold.ref), repo.abandons)
            val state = vm.uiState.value
            assertEquals(PaymentStep.Choosing, state.payment)
            assertFalse(state.declined, "the person chose; the provider declined nothing")
            assertNull(state.paymentError)
            assertFalse(state.isChangeMethodConfirmVisible)
            assertFalse(state.isChangingMethod)
            assertNull(state.checkoutUrl)
            assertEquals(listOf(PaymentMethod.VodafoneCash, PaymentMethod.Card, PaymentMethod.TestCash), state.methods)
            assertTrue(state.canPay)
            assertEquals(HoldPhase.Holding, state.phase)
            // HELD again with time left: the reminder is back, from the server's deadline.
            assertEquals(heldBefore + 1, reminders.held.size)
            assertEquals(hold.ref, store.hold.value?.ref)

            // Still Choosing at the next polls: nothing flips it back.
            advanceTimeBy(HoldViewModel.POLL * 2)
            runCurrent()
            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)
            assertFalse(vm.uiState.value.declined)
            vm.onStop()
        }

    @Test
    fun `the pay bar while waiting - the card page is paid again - pay another way under it - wallet has that alone`() =
        runViewModelTest {
            val repo = repository()
            val wallet = paying(repo)
            assertEquals(PayBarLook.ChangeOnly, payBarLook(wallet.uiState.value))
            assertEquals(ChangeMethodOffer.Offered, changeMethodOffer(wallet.uiState.value))
            wallet.onStop()

            repo.startPayment = { _, _ ->
                status = "PAYMENT_PENDING"
                AppResult.Success(BookingFixtures.paymentStarted())
            }
            status = "HELD"
            val card = started(repo)
            card.selectMethod(PaymentMethod.Card)
            card.pay()
            runCurrent()
            assertEquals(PaymentStep.AwaitingCheckout, card.uiState.value.payment)
            assertEquals(PayBarLook.Reopen, payBarLook(card.uiState.value))
            assertEquals(ChangeMethodOffer.Offered, changeMethodOffer(card.uiState.value))

            // The server's last minute: the line instead of the button. Past the deadline unconfirmed: just waiting.
            advanceTimeBy(14.minutes + 1.seconds)
            runCurrent()
            assertEquals(ChangeMethodOffer.TooLate, changeMethodOffer(card.uiState.value))
            status = "EXPIRED"
            advanceTimeBy(2.minutes)
            runCurrent()
            assertEquals(PaymentStep.Late, card.uiState.value.payment)
            assertEquals(PayBarLook.Waiting, payBarLook(card.uiState.value))
            assertEquals(ChangeMethodOffer.None, changeMethodOffer(card.uiState.value))
            card.onStop()
        }

    @Test
    fun `already HELD - a payment found on a reopen - answers the same and the methods are back`() =
        runViewModelTest {
            status = "PAYMENT_PENDING"
            val repo = repository()
            val vm = started(repo)
            assertEquals(PaymentStep.Confirming, vm.uiState.value.payment)
            // The server had put it back to HELD already (declined meanwhile): 200 the same way.
            repo.abandonPayment = { AppResult.Success(booking("HELD")) }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)
            assertFalse(vm.uiState.value.declined)
            assertTrue(vm.uiState.value.canPay)
            vm.onStop()
        }

    @Test
    fun `a second tap while the first is out sends nothing more - and no poll goes out meanwhile`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<BookingDto>>()
            val repo = repository()
            val vm = paying(repo)
            repo.abandonPayment = { answer.await() }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()
            vm.confirmChangeMethod()
            vm.dismissChangeMethod()
            vm.requestLeave()
            val readsBefore = repo.bookingReads.size
            advanceTimeBy(HoldViewModel.POLL * 3)
            runCurrent()

            assertEquals(1, repo.abandons.size)
            assertTrue(vm.uiState.value.isChangingMethod)
            assertTrue(vm.uiState.value.isChangeMethodConfirmVisible, "a busy sheet stays")
            assertFalse(vm.uiState.value.isLeaveConfirmVisible)
            assertEquals(readsBefore, repo.bookingReads.size, "no poll while it is given up")

            answer.complete(abandoned())
            runCurrent()
            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)
            vm.onStop()
        }

    @Test
    fun `a poll already out answering PAYMENT_PENDING cannot bring the waiting back`() =
        runViewModelTest {
            val stale = CompletableDeferred<AppResult<BookingDto>>()
            val repo = repository()
            val vm = paying(repo)
            // The next poll goes out and hangs with the booking as it was before the switch.
            repo.heldBooking = { _, _ -> stale.await() }
            advanceTimeBy(HoldViewModel.POLL + 1.seconds)
            runCurrent()

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()
            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)
            stale.complete(AppResult.Success(booking("PAYMENT_PENDING")))
            runCurrent()

            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)
            assertTrue(vm.uiState.value.canPay)
            vm.onStop()
        }

    @Test
    fun `a read sent while it is given up cannot pass for a decline`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<BookingDto>>()
            val repo = repository()
            val vm = paying(repo)
            repo.abandonPayment = { answer.await() }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()
            // Back from another app mid-switch: the screen starts again and reads; the server already says HELD.
            val read = CompletableDeferred<AppResult<BookingDto>>()
            repo.heldBooking = { _, _ -> read.await() }
            vm.onStop()
            vm.onStart()
            runCurrent()
            answer.complete(abandoned())
            runCurrent()
            read.complete(AppResult.Success(booking("HELD")))
            runCurrent()

            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)
            assertFalse(vm.uiState.value.declined)
            vm.onStop()
        }

    @Test
    fun `CONFLICT means it was paid a moment before - the booking is read and the screen hands over`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            repo.abandonPayment = {
                status = "CONFIRMED"
                AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, 409))
            }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            assertEquals(HoldPhase.Paid, vm.uiState.value.phase)
            assertFalse(vm.uiState.value.isChangeMethodConfirmVisible)
            assertNull(store.hold.value)
            assertTrue(hold.ref in reminders.ended)
        }

    @Test
    fun `HOLD_EXPIRED keeps waiting for this payment - says so - and no longer offers another way`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            repo.abandonPayment = { AppResult.Failure(apiError(ApiErrorCodes.HOLD_EXPIRED, 410)) }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            var state = vm.uiState.value
            assertEquals(PaymentStep.AwaitingWallet, state.payment)
            assertTrue(state.changeMethodTooLate)
            assertFalse(state.canChangeMethod)
            assertFalse(state.isChangeMethodConfirmVisible)
            assertFalse(state.isChangingMethod)
            vm.requestChangeMethod()
            assertFalse(vm.uiState.value.isChangeMethodConfirmVisible)

            // Still polled: read at once, then on the usual rhythm, until it confirms.
            val readsBefore = repo.bookingReads.size
            advanceTimeBy(HoldViewModel.TICK)
            runCurrent()
            assertTrue(repo.bookingReads.size > readsBefore, "read again at once")
            status = "CONFIRMED"
            advanceTimeBy(HoldViewModel.POLL)
            runCurrent()
            state = vm.uiState.value
            assertEquals(HoldPhase.Paid, state.phase)
        }

    @Test
    fun `no connection says so in the sheet - the payment still waits - and another try goes through`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            val offline = AppError.Network
            repo.abandonPayment = { AppResult.Failure(offline) }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            var state = vm.uiState.value
            assertEquals(PaymentStep.AwaitingWallet, state.payment)
            assertEquals(offline, state.changeMethodError)
            assertTrue(state.isChangeMethodConfirmVisible)
            assertFalse(state.isChangingMethod)
            assertTrue(state.canChangeMethod)

            repo.abandonPayment = { abandoned() }
            vm.confirmChangeMethod()
            runCurrent()
            state = vm.uiState.value
            assertEquals(PaymentStep.Choosing, state.payment)
            assertNull(state.changeMethodError)
            vm.onStop()
        }

    @Test
    fun `rate limited or a code this app does not know - the payment still waits and another try is offered`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            for (refused in listOf(apiError(ApiErrorCodes.RATE_LIMITED, 429), apiError("PAYMENT_ATTEMPTS_EXCEEDED", 409))) {
                repo.abandonPayment = { AppResult.Failure(refused) }
                vm.requestChangeMethod()
                vm.confirmChangeMethod()
                runCurrent()

                val state = vm.uiState.value
                assertEquals(PaymentStep.AwaitingWallet, state.payment)
                assertEquals(refused, state.changeMethodError)
                assertFalse(state.isChangingMethod)
                assertFalse(state.changeMethodTooLate)
                assertTrue(state.canChangeMethod)
                vm.dismissChangeMethod()
            }
            vm.onStop()
        }

    @Test
    fun `paying again rate limited or with an unknown code - the form stays with the error - nothing assumed`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()
            for (refused in listOf(apiError(ApiErrorCodes.RATE_LIMITED, 429), apiError("PAYMENT_ATTEMPTS_EXCEEDED", 409))) {
                repo.startPayment = { _, _ -> AppResult.Failure(refused) }
                vm.pay()
                runCurrent()

                val state = vm.uiState.value
                assertEquals(PaymentStep.Choosing, state.payment)
                assertEquals(refused, state.paymentError)
                assertTrue(state.canPay)
            }
            vm.onStop()
        }

    @Test
    fun `a 200 that already reads CONFIRMED - the abandoned attempt's money landed first - hands over - no method picker`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            repo.abandonPayment = {
                status = "CONFIRMED"
                AppResult.Success(booking("CONFIRMED"))
            }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(HoldPhase.Paid, state.phase)
            assertEquals(PaymentStep.AwaitingWallet, state.payment, "never back to the picker")
            assertFalse(state.isChangingMethod)
            assertFalse(state.isChangeMethodConfirmVisible)
            assertNull(store.hold.value)
            assertTrue(hold.ref in reminders.ended)
        }

    @Test
    fun `the cap - the last attempt may still be given up - then the next start offers to release and hold again`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()
            assertEquals(PaymentStep.Choosing, vm.uiState.value.payment)

            val exhausted =
                AppError.Api(
                    code = ApiErrorCodes.CONFLICT,
                    message = null,
                    httpStatus = 409,
                    reason = ApiErrorReasons.PAYMENT_ATTEMPTS_EXHAUSTED,
                )
            repo.startPayment = { _, _ -> AppResult.Failure(exhausted) }
            repo.releaseHold = { _, _ -> AppResult.Success(Unit) }
            val readsBefore = repo.bookingReads.size
            vm.pay()
            runCurrent()

            var state = vm.uiState.value
            assertEquals(PaymentStep.Choosing, state.payment)
            assertTrue(state.attemptsExhausted)
            assertEquals(exhausted, state.paymentError)
            assertFalse(state.canPay)
            assertEquals(PayBarLook.HoldAgain, payBarLook(state))
            assertEquals(readsBefore, repo.bookingReads.size, "not read as a plain CONFLICT: the booking is HELD")
            // No more starts from here.
            vm.pay()
            runCurrent()
            assertEquals(2, repo.payments.size)

            vm.releaseAndHoldAgain()
            runCurrent()
            state = vm.uiState.value
            assertEquals(listOf(hold.ref to hold.guestPhone), repo.releases)
            assertEquals(HoldPhase.Released, state.phase)
            assertNull(store.hold.value)
        }

    // ---- Offline (MO-M3 review #7): each step that needs the server sends nothing, and nothing is queued ----

    @Test
    fun `offline - the payment page is not opened again`() =
        runViewModelTest {
            val connectivity = FakeConnectivity()
            val repo = repository()
            repo.startPayment = { _, _ ->
                status = "PAYMENT_PENDING"
                AppResult.Success(BookingFixtures.paymentStarted())
            }
            val vm = started(repo, connectivity)
            vm.selectMethod(PaymentMethod.Card)
            vm.pay()
            runCurrent()
            vm.onCheckoutClosed()
            assertEquals(PaymentStep.AwaitingCheckout, vm.uiState.value.payment)

            connectivity.goOffline()
            runCurrent()
            vm.reopenCheckout()

            assertNull(vm.uiState.value.checkoutToOpen)
            vm.onStop()
        }

    @Test
    fun `offline - pay another way neither asks nor gives the payment up - an open sheet's confirm sends nothing`() =
        runViewModelTest {
            val connectivity = FakeConnectivity()
            val repo = repository()
            val vm = started(repo, connectivity)
            vm.pay()
            runCurrent()
            assertTrue(vm.uiState.value.canChangeMethod)

            connectivity.goOffline()
            runCurrent()
            vm.requestChangeMethod()
            assertFalse(vm.uiState.value.isChangeMethodConfirmVisible)

            // The sheet opened online, then the connection went.
            connectivity.goOnline()
            runCurrent()
            vm.requestChangeMethod()
            connectivity.goOffline()
            runCurrent()
            vm.confirmChangeMethod()
            runCurrent()

            assertTrue(repo.abandons.isEmpty(), "never sent, never queued")
            assertFalse(vm.uiState.value.isChangingMethod)
            vm.onStop()
        }

    @Test
    fun `offline - hold again releases nothing`() =
        runViewModelTest {
            attemptsLeft = 0
            val connectivity = FakeConnectivity(online = false)
            val repo = repository().apply { releaseHold = { _, _ -> AppResult.Success(Unit) } }
            val vm = started(repo, connectivity)
            assertTrue(vm.uiState.value.attemptsExhausted)

            vm.releaseAndHoldAgain()
            runCurrent()

            assertTrue(repo.releases.isEmpty())
            assertFalse(vm.uiState.value.isReleasing)
            assertEquals(HoldPhase.Holding, vm.uiState.value.phase)
            vm.onStop()
        }

    @Test
    fun `attempts left from the server - the picker stays until none - then only hold again`() =
        runViewModelTest {
            attemptsLeft = 2
            val repo = repository()
            val vm = started(repo)
            assertFalse(vm.uiState.value.attemptsExhausted)
            assertEquals(PayBarLook.Pay, payBarLook(vm.uiState.value))

            // A reopen of a hold with none left: HELD, no methods listed, and not the defaults offered instead.
            attemptsLeft = 0
            vm.onStop()
            vm.onStart()
            runCurrent()

            val state = vm.uiState.value
            assertTrue(state.attemptsExhausted)
            assertFalse(state.canPay)
            assertEquals(PayBarLook.HoldAgain, payBarLook(state))
            vm.pay()
            runCurrent()
            assertTrue(repo.payments.isEmpty(), "nothing started once the server says none are left")
            vm.onStop()
        }

    @Test
    fun `the last payment waiting with none left - still offered - giving it up leads to release and hold again`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            attemptsLeft = 0
            advanceTimeBy(HoldViewModel.POLL)
            runCurrent()

            // Release is refused while it waits, so giving it up is the only way back to HELD.
            var state = vm.uiState.value
            assertEquals(PaymentStep.AwaitingWallet, state.payment)
            assertTrue(state.attemptsExhausted)
            assertTrue(state.canChangeMethod)

            vm.requestChangeMethod()
            assertTrue(vm.uiState.value.isChangeMethodConfirmVisible)
            vm.confirmChangeMethod()
            runCurrent()

            state = vm.uiState.value
            assertEquals(listOf(hold.ref), repo.abandons)
            assertEquals(PaymentStep.Choosing, state.payment)
            assertFalse(state.canPay)
            assertEquals(PayBarLook.HoldAgain, payBarLook(state))
            vm.onStop()
        }

    @Test
    fun `in the server's last minute it is not offered - the screen says it is too late - and the payment is still waited for`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            assertTrue(vm.uiState.value.canChangeMethod)

            // 14:01 in: 59 seconds left.
            advanceTimeBy(14.minutes + 1.seconds)
            runCurrent()

            val state = vm.uiState.value
            assertEquals(PaymentStep.AwaitingWallet, state.payment)
            assertTrue(state.isChangeMethodTooLate)
            assertFalse(state.canChangeMethod)
            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()
            assertTrue(repo.abandons.isEmpty())
            vm.onStop()
        }

    @Test
    fun `release and hold again releases at once - no question asked again - and a failure brings up the leave sheet`() =
        runViewModelTest {
            attemptsLeft = 0
            val repo = repository()
            val vm = started(repo)
            val answer = CompletableDeferred<AppResult<Unit>>()
            repo.releaseHold = { _, _ -> answer.await() }

            vm.releaseAndHoldAgain()
            runCurrent()
            assertTrue(vm.uiState.value.isReleasing)
            assertFalse(vm.uiState.value.isLeaveConfirmVisible, "the tap was the decision")
            assertEquals(PayBarLook.Releasing, payBarLook(vm.uiState.value))

            answer.complete(AppResult.Failure(AppError.Network))
            runCurrent()
            val state = vm.uiState.value
            assertFalse(state.isReleasing)
            assertEquals(AppError.Network, state.releaseError)
            assertTrue(state.isLeaveConfirmVisible, "said in the leave sheet, with leave anyway")
            vm.onStop()
        }

    @Test
    fun `a 200 to giving up that has none left is hold again - not the picker`() =
        runViewModelTest {
            // The read under way has not said the count yet (it comes on the next poll).
            val repo = repository()
            val vm = paying(repo)
            assertTrue(vm.uiState.value.canChangeMethod)
            repo.abandonPayment = {
                attemptsLeft = 0
                abandoned()
            }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(PaymentStep.Choosing, state.payment)
            assertTrue(state.attemptsExhausted)
            assertEquals(PayBarLook.HoldAgain, payBarLook(state))
            vm.onStop()
        }

    @Test
    fun `a plain CONFLICT on paying is not the cap - the booking is read`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo)
            repo.startPayment = { _, _ ->
                status = "PAYMENT_PENDING"
                AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, 409))
            }

            vm.pay()
            runCurrent()

            assertFalse(vm.uiState.value.attemptsExhausted)
            assertEquals(PaymentStep.Confirming, vm.uiState.value.payment)
            vm.onStop()
        }

    @Test
    fun `a refused token asks for the sign-in`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            repo.abandonPayment = { AppResult.Failure(apiError(ApiErrorCodes.UNAUTHORIZED, 401)) }

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            assertTrue(vm.uiState.value.signInRequested)
            assertEquals(PaymentStep.AwaitingWallet, vm.uiState.value.payment)
            vm.onStop()
        }

    @Test
    fun `not offered once the deadline passed with the payment unconfirmed`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            status = "EXPIRED"
            advanceTimeBy(HoldViewModel.POLL)
            runCurrent()
            assertEquals(PaymentStep.Late, vm.uiState.value.payment)

            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            assertFalse(vm.uiState.value.canChangeMethod)
            assertFalse(vm.uiState.value.isChangeMethodConfirmVisible)
            assertTrue(repo.abandons.isEmpty())
            vm.onStop()
        }

    @Test
    fun `after switching - the next payment is polled as usual and either one confirms it`() =
        runViewModelTest {
            val repo = repository()
            val vm = paying(repo)
            vm.requestChangeMethod()
            vm.confirmChangeMethod()
            runCurrent()

            vm.selectMethod(PaymentMethod.Card)
            repo.startPayment = { _, _ ->
                status = "PAYMENT_PENDING"
                AppResult.Success(BookingFixtures.paymentStarted())
            }
            vm.pay()
            runCurrent()
            assertEquals(PaymentStep.AwaitingCheckout, vm.uiState.value.payment)
            assertEquals(
                "card",
                repo.payments
                    .last()
                    .second.method,
            )
            vm.onCheckoutClosed()

            status = "CONFIRMED"
            advanceTimeBy(HoldViewModel.POLL)
            runCurrent()
            assertEquals(HoldPhase.Paid, vm.uiState.value.phase)
        }
}

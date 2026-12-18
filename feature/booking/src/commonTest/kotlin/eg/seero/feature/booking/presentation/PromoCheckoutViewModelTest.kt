package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.RecordingHoldReminderSchedule
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.PromoPreviewDto
import eg.seero.feature.booking.model.PromoPreviewRequest
import eg.seero.feature.booking.navigation.HoldRoute
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The checkout's promo code (MPC-M1): the live preview (debounced, only for a code's shape, never twice for one code),
 * the price it shows (the server's figures only), what `startPayment` sends, and the refusals. Never
 * `advanceUntilIdle()` while the ticker runs.
 */
class PromoCheckoutViewModelTest {
    private val hold =
        HoldRoute(
            ref = "BRL-7K4M2X9P",
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "+201012345678",
            departureId = DEPARTURE,
            partySize = 2,
        )

    /** The same hold placed with a link's code: 900 before it, 50 off. */
    private val heldWithCode =
        hold.copy(
            totalAmount = 850,
            listTotalAmount = 900,
            promoCode = "SUMMER25",
            promoDiscountAmount = 50,
        )

    private val placedAt = Instant.parse("2026-10-09T19:27:30Z")
    private val deviceStart = Instant.parse("2026-10-09T09:00:00Z")

    /** The hold's price as the server reads it now. */
    private var serverPromo: AppliedPromoDto? = null

    private fun TestScope.deviceClock(): Clock =
        object : Clock {
            override fun now(): Instant = deviceStart + testScheduler.currentTime.milliseconds
        }

    private fun TestScope.serverAnswer(): AppResult<BookingDto> =
        AppResult.Success(
            BookingFixtures.heldBooking(
                holdExpiresAt = (placedAt + 15.minutes).toString(),
                serverNow = (placedAt + testScheduler.currentTime.milliseconds).toString(),
                total = MoneyDto(if (serverPromo != null) 850 else 900, "EGP"),
                listTotal = MoneyDto(900, "EGP"),
                promo = serverPromo,
            ),
        )

    private fun preview(
        code: String,
        refusal: String? = null,
    ) = PromoPreviewDto(
        code = code,
        applies = refusal == null,
        refusal = refusal,
        listTotal = MoneyDto(900, "EGP"),
        discount = MoneyDto(if (refusal == null) 200 else 0, "EGP"),
        total = MoneyDto(if (refusal == null) 700 else 900, "EGP"),
    )

    private fun TestScope.repository(
        previews: (PromoPreviewRequest) -> AppResult<PromoPreviewDto> = { AppResult.Success(preview(it.code)) },
    ) = FakeBookingRepository(
        heldBooking = { _, _ -> serverAnswer() },
        startPayment = { _, _ -> AppResult.Success(BookingFixtures.paymentStarted()) },
        previewPromo = { previews(it) },
    )

    private val store = FakeActiveHoldStore(StoredHold(hold.ref, hold.guestPhone, hold.holdExpiresAt, hold.serverNow))

    private fun TestScope.started(
        repo: FakeBookingRepository,
        route: HoldRoute = hold,
    ): HoldViewModel {
        val vm = HoldViewModel(route, repo, store, deviceClock(), RecordingHoldReminderSchedule(), CheckoutConfig(null))
        vm.onStart()
        runCurrent()
        return vm
    }

    private fun HoldViewModel.type(text: String) = onPromoTextChange(text)

    @Test
    fun `typing is priced once it pauses - one preview for the whole code - and its price is the server's`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo)

            vm.openPromo()
            listOf("e", "ei", "eid", "eid1", "eid10").forEach {
                vm.type(it)
                advanceTimeBy(HoldViewModel.PROMO_DEBOUNCE / 2)
            }
            assertTrue(repo.previews.isEmpty(), "no preview while typing")
            advanceTimeBy(HoldViewModel.PROMO_DEBOUNCE)
            runCurrent()

            assertEquals(listOf(PromoPreviewRequest("EID10", DEPARTURE, 2)), repo.previews)
            val price = vm.uiState.value.price
            assertEquals(MoneyDto(700, "EGP"), price.total)
            assertEquals(MoneyDto(900, "EGP"), price.listTotal)
            assertEquals(MoneyDto(200, "EGP"), price.discount)
            assertTrue(price.discounted)
            vm.onStop()
        }

    @Test
    fun `a code already answered for - or not a code's shape - is not asked about again`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo)

            vm.type("EID10")
            vm.applyPromo()
            runCurrent()
            vm.type("eid10 ")
            vm.applyPromo()
            runCurrent()
            vm.type("ab")
            vm.applyPromo()
            runCurrent()

            assertEquals(1, repo.previews.size)
            assertTrue(vm.uiState.value.promo.invalidShape)
            vm.onStop()
        }

    @Test
    fun `a refused code shows its reason - keeps the hold's price - and is not sent`() =
        runViewModelTest {
            val repo = repository { AppResult.Success(preview(it.code, ApiErrorReasons.PROMO_EXPIRED)) }
            val vm = started(repo)

            vm.type("OLD10")
            vm.applyPromo()
            runCurrent()
            vm.pay()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(ApiErrorReasons.PROMO_EXPIRED, state.promo.refusal)
            assertEquals(MoneyDto(900, "EGP"), state.price.total)
            assertNull(
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `an applying code is sent with the payment`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo)

            vm.type("eid10")
            vm.applyPromo()
            runCurrent()
            vm.pay()
            runCurrent()

            assertEquals(
                "EID10",
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `the hold's own code is kept by sending none - and taken off by sending a blank one`() =
        runViewModelTest {
            serverPromo = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val repo = repository()
            val vm = started(repo, heldWithCode)
            assertEquals("SUMMER25", vm.uiState.value.price.code)

            vm.pay()
            runCurrent()
            assertNull(
                repo.payments
                    .last()
                    .second.promoCode,
            )

            vm.onStop()

            val second = started(repo, heldWithCode)
            second.removeHoldPromo()
            // Taken off: the hold's price before its code, the server's listTotal.
            assertEquals(MoneyDto(900, "EGP"), second.uiState.value.price.total)
            assertFalse(second.uiState.value.price.discounted)
            second.pay()
            runCurrent()
            assertEquals(
                "",
                repo.payments
                    .last()
                    .second.promoCode,
            )
            second.onStop()
        }

    @Test
    fun `typing the hold's own code is not previewed - it is the hold's`() =
        runViewModelTest {
            serverPromo = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val repo = repository()
            val vm = started(repo, heldWithCode)

            vm.removeHoldPromo()
            vm.type("summer25")
            vm.applyPromo()
            runCurrent()

            assertTrue(repo.previews.isEmpty())
            assertFalse(vm.uiState.value.promo.holdCodeRemoved)
            assertEquals("SUMMER25", vm.uiState.value.price.code)
            vm.onStop()
        }

    @Test
    fun `a payment refused for a new code says why under it and drops back to the hold's price`() =
        runViewModelTest {
            val repo = repository()
            repo.startPayment = { _, _ -> AppResult.Failure(conflict(ApiErrorReasons.PROMO_EXHAUSTED)) }
            val vm = started(repo)

            vm.type("EID10")
            vm.applyPromo()
            runCurrent()
            vm.pay()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(PaymentStep.Choosing, state.payment)
            assertEquals(ApiErrorReasons.PROMO_EXHAUSTED, state.promo.refusal)
            assertNull(state.paymentError)
            assertEquals(MoneyDto(900, "EGP"), state.price.total)
            vm.onStop()
        }

    @Test
    fun `a payment refused for the hold's own code says so - shows the price before it - and pays that next`() =
        runViewModelTest {
            serverPromo = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val repo = repository()
            repo.startPayment = { _, _ -> AppResult.Failure(conflict(ApiErrorReasons.PROMO_ALREADY_USED)) }
            val vm = started(repo, heldWithCode)

            vm.pay()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(ApiErrorReasons.PROMO_ALREADY_USED, state.promo.holdCodeRefusal)
            assertEquals(MoneyDto(900, "EGP"), state.price.total)
            assertFalse(state.price.discounted)
            repo.startPayment = { _, _ -> AppResult.Success(BookingFixtures.paymentStarted()) }
            vm.pay()
            runCurrent()
            assertEquals(listOf(null, ""), repo.payments.map { it.second.promoCode })
            vm.onStop()
        }

    @Test
    fun `pay with a code typed a moment ago prices it first - the next tap pays what it shows`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo)

            vm.type("EID10")
            vm.pay()
            runCurrent()
            assertTrue(repo.payments.isEmpty())
            assertEquals(1, repo.previews.size)
            assertEquals(MoneyDto(700, "EGP"), vm.uiState.value.price.total)

            vm.pay()
            runCurrent()
            assertEquals(
                "EID10",
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `a price that moved is said - the hold read again - and the code priced afresh`() =
        runViewModelTest {
            val repo = repository()
            repo.startPayment = { _, _ -> AppResult.Failure(conflict(ApiErrorReasons.PRICE_CHANGED)) }
            val vm = started(repo)
            vm.type("EID10")
            vm.applyPromo()
            runCurrent()
            val readsBefore = repo.bookingReads.size

            vm.pay()
            runCurrent()

            val state = vm.uiState.value
            assertEquals(ApiErrorReasons.PRICE_CHANGED, (state.paymentError as AppError.Api).reason)
            assertTrue(repo.bookingReads.size > readsBefore)
            assertEquals(2, repo.previews.size)
            vm.onStop()
        }

    @Test
    fun `a link's code the hold refused starts in the field with its reason - not asked about again`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo, hold.copy(offeredPromoCode = "OLD10", offeredPromoRefusal = ApiErrorReasons.PROMO_EXPIRED))

            val promo = vm.uiState.value.promo
            assertTrue(promo.open)
            assertEquals("OLD10", promo.text)
            assertEquals(ApiErrorReasons.PROMO_EXPIRED, promo.refusal)
            assertTrue(repo.previews.isEmpty())
            vm.onStop()
        }

    @Test
    fun `a hold that cannot be previewed offers no new code - and paying sends none`() =
        runViewModelTest {
            // Reopened from an older server's read (no Booking.departureId) with none stored: a code could not be shown priced.
            val repo = repository()
            val vm = started(repo, hold.copy(offeredPromoCode = "EID10", departureId = null))

            val promo = vm.uiState.value.promo
            assertFalse(promo.canPreview)
            assertEquals("", promo.text)
            vm.offerPromo("EID10")
            vm.pay()
            runCurrent()

            assertTrue(repo.previews.isEmpty())
            assertNull(
                repo.payments
                    .single()
                    .second.promoCode,
            )
            assertEquals(MoneyDto(900, "EGP"), vm.uiState.value.price.total)
            vm.onStop()
        }

    @Test
    fun `a hold that cannot be previewed still pays - and its own code can still be taken off`() =
        runViewModelTest {
            serverPromo = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val repo = repository()
            val vm = started(repo, heldWithCode.copy(departureId = null))

            vm.removeHoldPromo()
            vm.pay()
            runCurrent()

            assertTrue(repo.previews.isEmpty())
            assertEquals(
                "",
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `a link's code opened over the live hold is priced at once - and paid with`() =
        runViewModelTest {
            val repo = repository()
            val vm = started(repo)

            vm.offerPromo("eid10")
            runCurrent()

            val state = vm.uiState.value
            assertTrue(state.promo.open)
            assertEquals("EID10", state.promo.text)
            assertEquals(listOf("EID10"), repo.previews.map { it.code })
            assertEquals(MoneyDto(700, "EGP"), state.price.total)
            vm.pay()
            runCurrent()
            assertEquals(
                "EID10",
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `a link's code the hold already has is not offered again`() =
        runViewModelTest {
            serverPromo = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val repo = repository()
            val vm = started(repo, heldWithCode)

            vm.offerPromo("SUMMER25")
            runCurrent()

            assertEquals("", vm.uiState.value.promo.text)
            assertTrue(repo.previews.isEmpty())
            vm.onStop()
        }

    @Test
    fun `a preview priced on another list total than the hold's is not applied - nor sent`() =
        runViewModelTest {
            // The host raised the price after the seats were held: the preview prices today's 1000, the payment the hold's 900.
            val repo =
                repository {
                    AppResult.Success(
                        preview(it.code).copy(
                            listTotal = MoneyDto(1000, "EGP"),
                            total = MoneyDto(800, "EGP"),
                        ),
                    )
                }
            val vm = started(repo)

            vm.type("EID10")
            vm.applyPromo()
            runCurrent()

            val state = vm.uiState.value
            assertNull(state.promo.applied)
            assertEquals(ApiErrorReasons.PRICE_CHANGED, state.promo.refusal)
            assertEquals(MoneyDto(900, "EGP"), state.price.total)
            vm.pay()
            runCurrent()
            assertEquals(1, repo.previews.size)
            assertNull(
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `a rate-limited preview says so and is asked again on Apply`() =
        runViewModelTest {
            var limited = true
            val repo =
                repository {
                    if (limited) {
                        AppResult.Failure(
                            AppError.Api(ApiErrorCodes.RATE_LIMITED, "slow down", 429),
                        )
                    } else {
                        AppResult.Success(preview(it.code))
                    }
                }
            val vm = started(repo)

            vm.type("EID10")
            vm.applyPromo()
            runCurrent()
            assertEquals(ApiErrorCodes.RATE_LIMITED, (vm.uiState.value.promo.error as AppError.Api).code)

            limited = false
            vm.applyPromo()
            runCurrent()
            assertEquals(MoneyDto(700, "EGP"), vm.uiState.value.price.total)
            vm.onStop()
        }

    @Test
    fun `a hold reopened on another install prices a new code on the booking's departure - never its own code`() =
        runViewModelTest {
            // MPC-M2: nothing stored with the hold here; the read names its departure (Booking.departureId, MPC-B2).
            serverPromo = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val read = (serverAnswer() as AppResult.Success).data.copy(departureId = DEPARTURE)
            val elsewhere = StoredHold(hold.ref, hold.guestPhone, hold.holdExpiresAt, hold.serverNow)
            val route = reopenedHold(elsewhere, read, hold.holdExpiresAt)
            // Previewing the hold's own code as its account answers PROMO_ALREADY_USED (MPC-B2 review #3): never asked.
            val repo =
                repository {
                    if (it.code ==
                        "SUMMER25"
                    ) {
                        AppResult.Success(preview(it.code, ApiErrorReasons.PROMO_ALREADY_USED))
                    } else {
                        AppResult.Success(preview(it.code))
                    }
                }
            val vm = started(repo, route)

            assertTrue(vm.uiState.value.promo.canPreview)
            vm.offerPromo("summer25")
            vm.type("SUMMER25")
            vm.applyPromo()
            runCurrent()
            assertTrue(repo.previews.isEmpty())
            assertEquals("SUMMER25", vm.uiState.value.price.code)

            vm.type("EID10")
            vm.applyPromo()
            runCurrent()
            assertEquals(listOf(PromoPreviewRequest("EID10", DEPARTURE, 2)), repo.previews)
            vm.pay()
            runCurrent()
            assertEquals(
                "EID10",
                repo.payments
                    .single()
                    .second.promoCode,
            )
            vm.onStop()
        }

    @Test
    fun `a hold's code with no price before it offers no Remove - and paying keeps it`() =
        runViewModelTest {
            // MPC-M1 review #8, off contract: removing would show the discounted total while the server charged the full one.
            val code = AppliedPromoDto("SUMMER25", MoneyDto(50, "EGP"))
            val read = BookingFixtures.heldBooking(total = MoneyDto(850, "EGP"), promo = code).copy(listTotal = null)
            val repo = repository().apply { heldBooking = { _, _ -> AppResult.Success(read) } }
            val vm = started(repo, heldWithCode.copy(listTotalAmount = null))

            assertFalse(vm.uiState.value.holdCodeRemovable)
            vm.removeHoldPromo()
            assertFalse(vm.uiState.value.promo.holdCodeRemoved)
            vm.pay()
            runCurrent()
            assertNull(
                repo.payments
                    .single()
                    .second.promoCode,
            )
            assertEquals(MoneyDto(850, "EGP"), vm.uiState.value.price.total)
            vm.onStop()
        }

    private fun conflict(reason: String) = AppError.Api(code = ApiErrorCodes.CONFLICT, message = "no", httpStatus = 409, reason = reason)

    private companion object {
        const val DEPARTURE = "0199c3a0-5eed-7000-8000-000000000601"
    }
}

package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.ActiveHoldStore
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.BookingFixtures.held
import eg.seero.feature.booking.data.BookingFixtures.heldBooking
import eg.seero.feature.booking.data.BookingFixtures.saturdays
import eg.seero.feature.booking.data.BookingFixtures.trip
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.RecordingHoldReminderSchedule
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.HeldSeatsDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookingViewModelTest {
    private fun loaded(dates: () -> List<eg.seero.feature.booking.model.BookingDepartureDto> = { saturdays() }) =
        FakeBookingRepository(
            tripBySlug = { AppResult.Success(trip()) },
            departuresFor = { AppResult.Success(dates()) },
            placeHold = { AppResult.Success(held()) },
        )

    private fun BookingViewModel.fillGuest() {
        setGuestName("ندى حسن")
        setGuestPhone("010 1234 5678")
    }

    @Test
    fun `the date picked on the trip page starts selected`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-2", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.isLoading)
            assertEquals("dep-2", state.selectedDeparture?.id)
            assertEquals(4, state.departures.size)
        }

    @Test
    fun `a picked date that is no longer bookable is dropped`() =
        runViewModelTest {
            // dep-3 is sold out by the time the screen reads the dates.
            val vm = BookingViewModel(SLUG, "dep-3", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()

            assertNull(vm.uiState.value.selectedDepartureId)
            assertFalse(vm.uiState.value.canPlaceHold)
        }

    @Test
    fun `only an open date can be picked`() =
        runViewModelTest {
            val dates = saturdays().mapIndexed { i, d -> if (i == 0) d.copy(bookable = false, unavailableReason = "CANCELLED") else d }
            val vm = BookingViewModel(SLUG, "dep-2", loaded { dates }, FakeActiveHoldStore())
            advanceUntilIdle()

            vm.selectDeparture("dep-1") // cancelled
            vm.selectDeparture("dep-3") // sold out
            vm.selectDeparture("nope")
            assertEquals("dep-2", vm.uiState.value.selectedDepartureId)

            vm.selectDeparture("dep-4")
            assertEquals("dep-4", vm.uiState.value.selectedDepartureId)
        }

    @Test
    fun `an unknown reason is not bookable even if bookable says so`() =
        runViewModelTest {
            val dates = saturdays().mapIndexed { i, d -> if (i == 1) d.copy(unavailableReason = "WEATHER") else d }
            val vm = BookingViewModel(SLUG, "dep-2", loaded { dates }, FakeActiveHoldStore())
            advanceUntilIdle()

            assertNull(vm.uiState.value.selectedDepartureId)
        }

    @Test
    fun `the party stays between one and the policy's maximum`() =
        runViewModelTest {
            val repo = loaded().apply { tripBySlug = { AppResult.Success(trip(maxPartySize = 3)) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()

            vm.decreaseParty()
            assertEquals(1, vm.uiState.value.partySize)
            assertFalse(vm.uiState.value.canDecreaseParty)

            repeat(5) { vm.increaseParty() }
            assertEquals(3, vm.uiState.value.partySize)
            assertEquals(3, vm.uiState.value.maxPartySize)
            assertFalse(vm.uiState.value.canIncreaseParty)
        }

    @Test
    fun `without a stated policy the party limit falls back to six`() =
        runViewModelTest {
            val repo = loaded().apply { tripBySlug = { AppResult.Success(trip(maxPartySize = null)) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()

            assertEquals(BookingUiState.FALLBACK_MAX_PARTY_SIZE, vm.uiState.value.maxPartySize)
        }

    @Test
    fun `the phone is kept as typed and checked cleaned against the contract's pattern`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()

            vm.setGuestPhone("+20 10-1234 5678")
            assertEquals("+20 10-1234 5678", vm.uiState.value.guestPhone)
            assertEquals("+201012345678", vm.uiState.value.cleanGuestPhone)
            assertTrue(vm.uiState.value.isPhoneValid)

            vm.setGuestPhone("0101")
            assertFalse(vm.uiState.value.isPhoneValid)
        }

    @Test
    fun `typing 01012345678 key by key keeps every key - the leading 0 too`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()

            val number = "01012345678"
            number.indices.forEach { i ->
                vm.setGuestPhone(number.take(i + 1))
                assertEquals(number.take(i + 1), vm.uiState.value.guestPhone)
            }
            assertTrue(vm.uiState.value.isPhoneValid)
        }

    @Test
    fun `a pasted number is sent cleaned - with or without the country code`() =
        runViewModelTest {
            listOf("+20 10 1234 5678" to "+201012345678", "01012345678" to "01012345678").forEach { (pasted, sent) ->
                val repo = loaded()
                val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
                advanceUntilIdle()
                vm.setGuestName("ندى حسن")
                vm.setGuestPhone(pasted)
                assertTrue(vm.uiState.value.isPhoneValid, pasted)

                vm.placeHold()
                advanceUntilIdle()

                assertEquals(
                    sent,
                    repo.holdRequests
                        .single()
                        .guest.phone,
                )
                assertEquals(sent, assertNotNull(vm.uiState.value.held).guestPhone)
            }
        }

    @Test
    fun `a hold needs an open date and a name and a valid phone`() =
        runViewModelTest {
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()
            assertFalse(vm.uiState.value.canPlaceHold)

            vm.setGuestName("   ")
            vm.setGuestPhone("01012345678")
            assertFalse(vm.uiState.value.canPlaceHold)

            vm.setGuestName("ندى")
            assertTrue(vm.uiState.value.canPlaceHold)
        }

    @Test
    fun `placing a hold sends the date and party and guest and hands over the server's hold once`() =
        runViewModelTest {
            val repo = loaded()
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.increaseParty()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            val request = repo.holdRequests.single()
            assertEquals("dep-1", request.departureId)
            assertEquals(2, request.partySize)
            assertEquals("ندى حسن", request.guest.name)
            assertEquals("01012345678", request.guest.phone)
            // Left to the server: it defaults to the request's Accept-Language.
            assertNull(request.guest.locale)
            val route = assertNotNull(vm.uiState.value.held)
            assertEquals(held().ref, route.ref)
            assertEquals(held().holdExpiresAt, route.holdExpiresAt)
            assertEquals(held().serverNow, route.serverNow)
            assertEquals(900, route.totalAmount)
            assertEquals("EGP", route.totalCurrency)
            assertEquals("01012345678", route.guestPhone)
            // GAP-M1: the name goes on too, for the checkout's payer fields.
            assertEquals("ندى حسن", route.guestName)

            vm.onHeldHandled()
            assertNull(vm.uiState.value.held)
        }

    @Test
    fun `the hold screen gets the server's exact total - piastres included`() =
        runViewModelTest {
            // M3-M15: a fractional total travels in piastres; `amount` is only its rounded pounds.
            val exact = held().copy(total = MoneyDto(amount = 901, currencyCode = "EGP", amountPiastres = 90_050))
            val repo = loaded().apply { placeHold = { AppResult.Success(exact) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            val route = assertNotNull(vm.uiState.value.held)
            assertEquals(90_050, route.totalPiastres)
            assertEquals(901, route.totalAmount)
        }

    @Test
    fun `a placed hold is stored for Home before the hold screen opens`() =
        runViewModelTest {
            val store = FakeActiveHoldStore()
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), store)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertNotNull(vm.uiState.value.held)
            // With its departure (MPC-M1), so the hold reopened from the store can still price a promo code.
            val departure = held().departureId ?: "dep-1"
            assertEquals(StoredHold(held().ref, "01012345678", held().holdExpiresAt, held().serverNow, departure), store.hold.value)
        }

    @Test
    fun `with a live stored hold no second hold is placed and the stored one is handed back`() =
        runViewModelTest {
            // The first hold survived a restart; the back stack no longer knows about it.
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val store = FakeActiveHoldStore(stored)
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(heldBooking()) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, store)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertTrue(repo.holdRequests.isEmpty())
            assertEquals(listOf(stored.ref to stored.guestPhone), repo.bookingReads)
            val route = assertNotNull(vm.uiState.value.held)
            assertTrue(vm.uiState.value.heldAlready)
            assertEquals(stored.ref, route.ref)
            assertEquals(stored.guestPhone, route.guestPhone)
            // GAP-M1: what was typed now, for the checkout's payer name.
            assertEquals("ندى حسن", route.guestName)
            // The fresh read's pair for the countdown, so it is right before the hold screen's own
            // re-read; the placement's pair only for the bar's 100 % (15 minutes).
            assertEquals(heldBooking().holdExpiresAt, route.holdExpiresAt)
            assertEquals(heldBooking().serverNow, route.serverNow)
            assertEquals(900L, route.holdLengthSeconds)
            assertEquals(900, route.totalAmount)
            assertEquals(stored, store.hold.value)

            vm.onHeldHandled()
            assertFalse(vm.uiState.value.heldAlready)
        }

    @Test
    fun `a stored hold with an unreadable deadline counts as over as on Home and the hold screen`() =
        runViewModelTest {
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val store = FakeActiveHoldStore(stored)
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(heldBooking(serverNow = "garbled")) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, store)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertEquals(1, repo.holdRequests.size)
            assertFalse(vm.uiState.value.heldAlready)
            assertEquals(listOf(stored.ref), store.clears)
        }

    @Test
    fun `a hold that cannot be stored on the device still opens`() =
        runViewModelTest {
            val store =
                object : ActiveHoldStore {
                    override val hold = MutableStateFlow<StoredHold?>(null)

                    override suspend fun save(hold: StoredHold): Unit = error("disk full")

                    override suspend fun clear(ref: String) = Unit
                }
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), store)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertEquals(
                held().ref,
                vm.uiState.value.held
                    ?.ref,
            )
            assertFalse(vm.uiState.value.isPlacingHold)
        }

    @Test
    fun `a stored hold the server calls over is forgotten and the new hold placed`() =
        runViewModelTest {
            for (answer in listOf<AppResult<BookingDto>>(
                AppResult.Success(heldBooking(status = "EXPIRED")),
                AppResult.Failure(AppError.Api(ApiErrorCodes.NOT_FOUND, null, 404)),
            )) {
                val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
                val store = FakeActiveHoldStore(stored)
                val repo = loaded().apply { heldBooking = { _, _ -> answer } }
                val vm = BookingViewModel(SLUG, "dep-1", repo, store)
                advanceUntilIdle()
                vm.fillGuest()

                vm.placeHold()
                advanceUntilIdle()

                assertEquals(1, repo.holdRequests.size, "$answer")
                assertFalse(vm.uiState.value.heldAlready)
                assertEquals(held().ref, store.hold.value?.ref, "$answer")
                assertEquals(listOf(stored.ref), store.clears)
            }
        }

    @Test
    fun `no answer about the stored hold places nothing and says why`() =
        runViewModelTest {
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val store = FakeActiveHoldStore(stored)
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Failure(AppError.Network) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, store)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertTrue(repo.holdRequests.isEmpty())
            assertNull(vm.uiState.value.held)
            assertEquals(AppError.Network, vm.uiState.value.holdError)
            assertFalse(vm.uiState.value.isPlacingHold)
            assertEquals(stored, store.hold.value)
        }

    @Test
    fun `the hold carries the phone it was placed with not one typed while it was in flight`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<HeldSeatsDto>>()
            val repo = loaded().apply { placeHold = { answer.await() } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            runCurrent()
            vm.setGuestPhone("01099999999")
            answer.complete(AppResult.Success(held()))
            advanceUntilIdle()

            assertEquals(
                "01012345678",
                vm.uiState.value.held
                    ?.guestPhone,
            )
        }

    @Test
    fun `the stepper is capped at the selected date's seats left`() =
        runViewModelTest {
            // dep-2 has 2 seats left, dep-4 has 11; the policy allows 6.
            val vm = BookingViewModel(SLUG, "dep-2", loaded(), FakeActiveHoldStore())
            advanceUntilIdle()

            repeat(5) { vm.increaseParty() }
            assertEquals(2, vm.uiState.value.partySize)
            assertEquals(2, vm.uiState.value.seatsLeftCap)
            assertFalse(vm.uiState.value.canIncreaseParty)

            vm.selectDeparture("dep-4")
            assertNull(vm.uiState.value.seatsLeftCap)
            repeat(3) { vm.increaseParty() }
            assertEquals(5, vm.uiState.value.partySize)

            // Back to the small date: the party comes down to what fits, and the note says why.
            vm.selectDeparture("dep-2")
            assertEquals(2, vm.uiState.value.partySize)
            assertEquals(2, vm.uiState.value.seatsLeftCap)
        }

    @Test
    fun `fresh counts after a failed hold bring the party down to the seats left`() =
        runViewModelTest {
            var dates = saturdays()
            val repo =
                loaded { dates }.apply {
                    placeHold = { AppResult.Failure(AppError.Api(ApiErrorCodes.NO_SEATS_AVAILABLE, null, 409)) }
                }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            repeat(3) { vm.increaseParty() }
            assertEquals(4, vm.uiState.value.partySize)

            // Someone took 3 of dep-1's 6 seats: 3 are left, so a party of 4 no longer fits.
            dates = saturdays().map { if (it.id == "dep-1") it.copy(seatsRemaining = 3) else it }
            vm.placeHold()
            advanceUntilIdle()

            assertEquals("dep-1", vm.uiState.value.selectedDepartureId)
            assertEquals(3, vm.uiState.value.partySize)
            assertEquals(3, vm.uiState.value.seatsLeftCap)
        }

    @Test
    fun `back from a hold that ran out says so and re-reads the dates`() =
        runViewModelTest {
            val repo = loaded()
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            val reads = repo.departureReads

            vm.onHoldEnded(expired = true)
            advanceUntilIdle()

            assertTrue(vm.uiState.value.holdExpired)
            assertEquals(reads + 1, repo.departureReads)

            // Picking a date again clears the notice.
            vm.selectDeparture("dep-4")
            assertFalse(vm.uiState.value.holdExpired)
        }

    @Test
    fun `back from a released hold re-reads the dates without a notice`() =
        runViewModelTest {
            val repo = loaded()
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            val reads = repo.departureReads

            vm.onHoldEnded(expired = false)
            advanceUntilIdle()

            assertFalse(vm.uiState.value.holdExpired)
            assertEquals(reads + 1, repo.departureReads)
        }

    @Test
    fun `while a hold is in flight a second tap places nothing`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<HeldSeatsDto>>()
            val repo = loaded().apply { placeHold = { answer.await() } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            runCurrent()
            assertTrue(vm.uiState.value.isPlacingHold)
            assertFalse(vm.uiState.value.canPlaceHold)
            vm.placeHold()
            runCurrent()

            answer.complete(AppResult.Success(held()))
            advanceUntilIdle()
            assertEquals(1, repo.holdRequests.size)
            assertFalse(vm.uiState.value.isPlacingHold)
        }

    @Test
    fun `no seats re-reads the dates and drops a date that has filled up`() =
        runViewModelTest {
            var dates = saturdays()
            val repo =
                loaded { dates }.apply {
                    placeHold = { AppResult.Failure(AppError.Api(ApiErrorCodes.NO_SEATS_AVAILABLE, "gone", 409)) }
                }
            val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            val readsBefore = repo.departureReads

            // Someone else took the last two seats of dep-2 meanwhile.
            dates =
                saturdays().map {
                    if (it.id ==
                        "dep-2"
                    ) {
                        it.copy(seatsRemaining = 0, soldOut = true, bookable = false, unavailableReason = "SOLD_OUT")
                    } else {
                        it
                    }
                }
            vm.placeHold()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(readsBefore + 1, repo.departureReads)
            assertEquals(ApiErrorCodes.NO_SEATS_AVAILABLE, (state.holdError as AppError.Api).code)
            assertNull(state.selectedDepartureId)
            assertNull(state.held)
            assertFalse(state.isPlacingHold)
        }

    @Test
    fun `a date that closed meanwhile also re-reads the dates`() =
        runViewModelTest {
            val repo =
                loaded().apply {
                    placeHold = { AppResult.Failure(AppError.Api(ApiErrorCodes.DEPARTURE_NOT_OPEN, null, 409)) }
                }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            val readsBefore = repo.departureReads

            vm.placeHold()
            advanceUntilIdle()

            assertEquals(readsBefore + 1, repo.departureReads)
        }

    @Test
    fun `another failure keeps the dates and shows the error until the next edit`() =
        runViewModelTest {
            val repo = loaded().apply { placeHold = { AppResult.Failure(AppError.Network) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            val readsBefore = repo.departureReads

            vm.placeHold()
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.uiState.value.holdError)
            assertEquals(readsBefore, repo.departureReads)
            assertEquals("dep-1", vm.uiState.value.selectedDepartureId)

            vm.increaseParty()
            assertNull(vm.uiState.value.holdError)
        }

    @Test
    fun `failed live dates fall back to the trip's own dates`() =
        runViewModelTest {
            val repo = loaded().apply { departuresFor = { AppResult.Failure(AppError.Network) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()

            assertEquals(4, vm.uiState.value.departures.size)
            assertEquals("dep-1", vm.uiState.value.selectedDepartureId)
        }

    @Test
    fun `a failed trip is screen state and retry loads it`() =
        runViewModelTest {
            var fail = true
            val repo =
                loaded().apply {
                    tripBySlug = { if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(trip()) }
                    departuresFor = { awaitCancellation() }
                }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.uiState.value.loadError)

            fail = false
            vm.load()
            advanceUntilIdle()

            assertNull(vm.uiState.value.loadError)
            assertEquals(
                SLUG,
                vm.uiState.value.trip
                    ?.slug,
            )
        }

    @Test
    fun `a placed hold schedules its reminder and a stored hold found over cancels its own`() =
        runViewModelTest {
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val reminders = RecordingHoldReminderSchedule()
            val repo = loaded().apply { heldBooking = { _, _ -> AppResult.Success(heldBooking(status = "EXPIRED")) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(stored), reminders = reminders)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertEquals(listOf(stored.ref), reminders.ended)
            assertEquals(listOf(held().ref), reminders.held.map { it.first })
        }

    @Test
    fun `a hold that could not be stored gets no reminder - its tap could not read it back`() =
        runViewModelTest {
            val reminders = RecordingHoldReminderSchedule()
            val failing =
                object : ActiveHoldStore {
                    override val hold = MutableStateFlow<StoredHold?>(null)

                    override suspend fun save(hold: StoredHold) = error("disk full")

                    override suspend fun clear(ref: String) = Unit
                }
            val vm = BookingViewModel(SLUG, "dep-1", loaded(), failing, reminders = reminders)
            advanceUntilIdle()
            vm.fillGuest()

            vm.placeHold()
            advanceUntilIdle()

            assertNotNull(vm.uiState.value.held)
            assertTrue(reminders.held.isEmpty())
        }
}

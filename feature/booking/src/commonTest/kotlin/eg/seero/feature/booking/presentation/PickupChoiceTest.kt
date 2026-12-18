package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.BookingFixtures.held
import eg.seero.feature.booking.data.BookingFixtures.saturdays
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.PickupFixtures
import eg.seero.feature.booking.data.PickupFixtures.NASR_CITY
import eg.seero.feature.booking.data.PickupFixtures.TAHRIR
import eg.seero.feature.booking.model.BookingTripDto
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The pickup point on the date + party step (MK-M1): preselected alone, required among several, sent with the hold. */
class PickupChoiceTest {
    private fun repo(trip: () -> BookingTripDto) =
        FakeBookingRepository(
            tripBySlug = { AppResult.Success(trip()) },
            departuresFor = { AppResult.Success(saturdays()) },
            placeHold = { AppResult.Success(held()) },
        )

    private fun BookingViewModel.fillGuest() {
        setGuestName("ندى حسن")
        setGuestPhone("010 1234 5678")
    }

    @Test
    fun `a trip's only pickup is picked for the traveller and sent with the hold`() =
        runViewModelTest {
            val repo = repo { PickupFixtures.onePickup() }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            assertEquals(TAHRIR.id, vm.uiState.value.selectedPickupIdOrNull)
            assertTrue(vm.uiState.value.canPlaceHold)
            vm.placeHold()
            advanceUntilIdle()
            assertEquals(TAHRIR.id, repo.holdRequests.single().pickupId)
            // The hold took it: checkout sends none (review #6).
            val held = assertNotNull(vm.uiState.value.held)
            assertNull(held.pickupId)
        }

    @Test
    fun `the pickup picked rides on a live stored hold handed back - for checkout to send`() =
        runViewModelTest {
            // Review #5: no new hold took the pickup, so the route carries it to startPayment.
            val stored = StoredHold("BRL-OLD00001", "+201011111111", "2026-10-09T22:40:00+03:00", "2026-10-09T22:25:00+03:00")
            val repo =
                repo { PickupFixtures.twoPickups() }.apply { heldBooking = { _, _ -> AppResult.Success(BookingFixtures.heldBooking()) } }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore(stored))
            advanceUntilIdle()
            vm.fillGuest()
            vm.selectPickup(NASR_CITY.id)

            vm.placeHold()
            advanceUntilIdle()

            assertTrue(repo.holdRequests.isEmpty())
            assertTrue(vm.uiState.value.heldAlready)
            assertEquals(
                NASR_CITY.id,
                vm.uiState.value.held
                    ?.pickupId,
            )
        }

    @Test
    fun `a trip without pickups asks for none and sends none`() =
        runViewModelTest {
            val repo = repo { BookingFixtures.trip() }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            assertTrue(
                vm.uiState.value.pickupChoices
                    .isEmpty(),
            )
            vm.placeHold()
            advanceUntilIdle()
            assertNull(repo.holdRequests.single().pickupId)
        }

    @Test
    fun `among several pickups the hold waits for one to be picked`() =
        runViewModelTest {
            val repo = repo { PickupFixtures.twoPickups() }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()

            assertNull(vm.uiState.value.selectedPickupIdOrNull)
            assertFalse(vm.uiState.value.canPlaceHold)
            vm.selectPickup("not-a-pickup")
            assertFalse(vm.uiState.value.canPlaceHold)

            vm.selectPickup(NASR_CITY.id)
            assertTrue(vm.uiState.value.canPlaceHold)
            vm.placeHold()
            advanceUntilIdle()
            assertEquals(NASR_CITY.id, repo.holdRequests.single().pickupId)
        }

    @Test
    fun `each pickup shows its time on the date picked - from the trip's own dates`() =
        runViewModelTest {
            val trip =
                PickupFixtures.twoPickups().let { t ->
                    t.copy(
                        dates =
                            t.dates.map {
                                if (it.id ==
                                    "dep-2"
                                ) {
                                    it.copy(pickupTimes = it.pickupTimes?.map { p -> p.copy(timeLocal = "07:${p.timeLocal.takeLast(2)}") })
                                } else {
                                    it
                                }
                            },
                    )
                }
            val vm = BookingViewModel(SLUG, "dep-2", repo { trip }, FakeActiveHoldStore())
            advanceUntilIdle()

            // The live list (`listTripDepartures`) carries no times: the trip's own date does.
            assertEquals(
                listOf("07:00", "07:30"),
                vm.uiState.value.pickupChoices
                    .map { it.time },
            )
        }

    @Test
    fun `a date missing from the trip's list works its times out - the next day past midnight`() {
        val late = saturdays().first().copy(id = "dep-late", departTime = "23:45")
        val choices = PickupFixtures.twoPickups().pickupChoices(late)

        assertEquals(listOf("23:45", "00:15"), choices.map { it.time })
        assertEquals(listOf(false, true), choices.map { it.nextDay })
    }

    @Test
    fun `a pickup the server refuses re-reads the trip and asks for one again`() =
        runViewModelTest {
            var reads = 0
            val repo =
                repo {
                    reads++
                    // Staff took Nasr City off and added Maadi meanwhile.
                    if (reads ==
                        1
                    ) {
                        PickupFixtures.twoPickups()
                    } else {
                        PickupFixtures.twoPickups().copy(pickups = listOf(TAHRIR, NASR_CITY.copy(id = "pk-maadi")))
                    }
                }.apply {
                    placeHold = {
                        AppResult.Failure(
                            AppError.Api(
                                ApiErrorCodes.VALIDATION_FAILED,
                                message = null,
                                httpStatus = 400,
                                reason = ApiErrorReasons.PICKUP_UNKNOWN,
                            ),
                        )
                    }
                }
            val vm = BookingViewModel(SLUG, "dep-1", repo, FakeActiveHoldStore())
            advanceUntilIdle()
            vm.fillGuest()
            vm.selectPickup(NASR_CITY.id)

            vm.placeHold()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(2, reads)
            assertTrue(state.pickupChanged)
            assertNull(state.holdError)
            assertNull(state.selectedPickupIdOrNull)
            assertEquals(listOf(TAHRIR.id, "pk-maadi"), state.pickupChoices.map { it.id })
            assertFalse(state.canPlaceHold)

            vm.selectPickup("pk-maadi")
            assertFalse(vm.uiState.value.pickupChanged)
            assertTrue(vm.uiState.value.canPlaceHold)
        }
}

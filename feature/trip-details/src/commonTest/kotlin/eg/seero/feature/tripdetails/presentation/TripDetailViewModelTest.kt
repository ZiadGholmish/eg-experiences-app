package eg.seero.feature.tripdetails.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.tripdetails.data.FakeTripDetailRepository
import eg.seero.feature.tripdetails.data.TripFixtures.detail
import eg.seero.feature.tripdetails.data.TripFixtures.saturdays
import eg.seero.feature.tripdetails.data.TripFixtures.trip
import eg.seero.feature.tripdetails.data.waitlistMemory
import eg.seero.feature.tripdetails.model.DepartureDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripDetailViewModelTest {
    private fun loaded() =
        FakeTripDetailRepository(
            tripBySlug = { AppResult.Success(detail()) },
            departuresFor = { AppResult.Success(saturdays()) },
        )

    @Test
    fun `nothing is selected at first so the button asks for a date`() =
        runViewModelTest {
            val vm = TripDetailViewModel("burullus-dawn", loaded(), waitlistMemory())
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.isLoading)
            assertEquals(4, state.departures.size)
            assertNull(state.selectedDeparture)
            assertEquals(TripCta.ChooseDate, state.cta)
            assertNull(state.continueDepartureId)
        }

    /** MV-M7: the trip's own dates are drawn while the live read is on its way; only their seat counts shimmer. */
    @Test
    fun `seat counts shimmer until the live dates answer and stop when the read fails`() =
        runViewModelTest {
            val live = CompletableDeferred<AppResult<List<DepartureDto>>>()
            val repo = FakeTripDetailRepository(tripBySlug = { AppResult.Success(detail()) }, departuresFor = { live.await() })
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            assertFalse(vm.uiState.value.departuresLoading)
            assertTrue(vm.uiState.value.seatsLoading)

            live.complete(AppResult.Failure(AppError.Network))
            advanceUntilIdle()

            assertFalse(vm.uiState.value.seatsLoading)
            assertEquals(4, vm.uiState.value.departures.size)
        }

    @Test
    fun `nothing about the dates is known before the trip so the cards themselves shimmer`() =
        runViewModelTest {
            val repo = FakeTripDetailRepository(tripBySlug = { awaitCancellation() }, departuresFor = { awaitCancellation() })
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            assertTrue(vm.uiState.value.departuresLoading)
            assertFalse(vm.uiState.value.seatsLoading)
        }

    @Test
    fun `selecting a bookable date continues with that date and tapping it again clears it`() =
        runViewModelTest {
            val vm = TripDetailViewModel("burullus-dawn", loaded(), waitlistMemory())
            advanceUntilIdle()

            vm.selectDeparture("dep-2")
            assertEquals(TripCta.Continue, vm.uiState.value.cta)
            assertEquals("dep-2", vm.uiState.value.continueDepartureId)

            vm.selectDeparture("dep-4")
            assertEquals("dep-4", vm.uiState.value.continueDepartureId)

            vm.selectDeparture("dep-4")
            assertNull(vm.uiState.value.selectedDepartureId)
            assertEquals(TripCta.ChooseDate, vm.uiState.value.cta)
        }

    @Test
    fun `a sold-out date can be picked but cannot continue`() =
        runViewModelTest {
            val vm = TripDetailViewModel("burullus-dawn", loaded(), waitlistMemory())
            advanceUntilIdle()

            vm.selectDeparture("dep-3")

            val state = vm.uiState.value
            assertEquals("dep-3", state.selectedDepartureId)
            assertEquals(TripCta.SoldOut, state.cta)
            assertNull(state.continueDepartureId)
            // The notice points at the next date with seats.
            assertEquals("dep-4", state.alternative?.id)
        }

    @Test
    fun `a sold-out date with no later seats points back to an earlier one`() =
        runViewModelTest {
            val dates = saturdays().take(3)
            val repo =
                FakeTripDetailRepository(
                    tripBySlug = { AppResult.Success(detail(dates = dates)) },
                    departuresFor = { AppResult.Success(dates) },
                )
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            vm.selectDeparture("dep-3")

            assertEquals(
                "dep-1",
                vm.uiState.value.alternative
                    ?.id,
            )
        }

    @Test
    fun `a closed date that is not sold out cannot be picked and neither can an unknown one`() =
        runViewModelTest {
            val dates = saturdays().mapIndexed { i, d -> if (i == 0) d.copy(bookable = false, unavailableReason = "CLOSED") else d }
            val repo = FakeTripDetailRepository(tripBySlug = { AppResult.Success(detail()) }, departuresFor = { AppResult.Success(dates) })
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            vm.selectDeparture("dep-1")
            vm.selectDeparture("nope")

            assertNull(vm.uiState.value.selectedDepartureId)
        }

    @Test
    fun `a cancelled full date gets no sold-out notice and no alternative`() =
        runViewModelTest {
            // soldOut is true, but the reason is CANCELLED (D3 precedence): not pickable, no notice.
            val dates = saturdays().mapIndexed { i, d -> if (i == 2) d.copy(unavailableReason = "CANCELLED") else d }
            val repo = FakeTripDetailRepository(tripBySlug = { AppResult.Success(detail()) }, departuresFor = { AppResult.Success(dates) })
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            vm.selectDeparture("dep-3")

            assertNull(vm.uiState.value.selectedDepartureId)
            assertNull(vm.uiState.value.alternative)
        }

    @Test
    fun `the list card's text shows while the trip loads`() =
        runViewModelTest {
            val card = trip(1, title = "Dawn on Lake Burullus")
            val repo =
                FakeTripDetailRepository(
                    tripBySlug = { awaitCancellation() },
                    departuresFor = { awaitCancellation() },
                    cards = mapOf("burullus-dawn" to card),
                )
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            val state = vm.uiState.value
            assertTrue(state.isLoading)
            assertEquals(card, state.preview)
            assertTrue(state.departuresLoading)
        }

    @Test
    fun `failed departures fall back to the trip's own dates`() =
        runViewModelTest {
            val repo =
                FakeTripDetailRepository(
                    tripBySlug = { AppResult.Success(detail()) },
                    departuresFor = { AppResult.Failure(AppError.Network) },
                )
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()

            assertEquals(4, vm.uiState.value.departures.size)
            assertFalse(vm.uiState.value.departuresLoading)
            assertNull(vm.uiState.value.error)
        }

    @Test
    fun `a failed trip is screen state and retry loads it`() =
        runViewModelTest {
            var fail = true
            val repo =
                FakeTripDetailRepository(
                    tripBySlug = { if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(detail()) },
                    departuresFor = { AppResult.Success(saturdays()) },
                )
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()
            assertEquals(AppError.Network, vm.uiState.value.error)

            fail = false
            vm.load()
            advanceUntilIdle()

            assertNull(vm.uiState.value.error)
            assertEquals(
                "burullus-dawn",
                vm.uiState.value.trip
                    ?.slug,
            )
        }

    @Test
    fun `a refresh that drops the selected date clears the selection`() =
        runViewModelTest {
            var dates = saturdays()
            val repo = FakeTripDetailRepository(tripBySlug = { AppResult.Success(detail()) }, departuresFor = { AppResult.Success(dates) })
            val vm = TripDetailViewModel("burullus-dawn", repo, waitlistMemory())
            advanceUntilIdle()
            vm.selectDeparture("dep-1")

            dates = saturdays().drop(1)
            vm.load()
            advanceUntilIdle()

            assertNull(vm.uiState.value.selectedDepartureId)
        }
}

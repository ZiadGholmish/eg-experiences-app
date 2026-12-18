package eg.seero.feature.home.presentation

import androidx.paging.PagingData
import androidx.paging.PagingDataEvent
import androidx.paging.PagingDataPresenter
import androidx.paging.testing.ErrorRecovery
import androidx.paging.testing.LoadErrorHandler
import androidx.paging.testing.asSnapshot
import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.home.data.FakeTripRepository
import eg.seero.feature.home.data.TripFixtures.page
import eg.seero.feature.home.data.TripFixtures.trip
import eg.seero.feature.home.data.waitlistMemory
import eg.seero.feature.home.model.HomeDto
import eg.seero.feature.home.model.TripsSectionDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pull to refresh on Home (MH-M2): `/home` and "All trips" again, the indicator held by the view model. */
@OptIn(ExperimentalCoroutinesApi::class)
class TripListPullToRefreshTest {
    private val row = TripsSectionDto(id = "r", type = "trips", title = "Featured", layout = "row", items = listOf(trip(1)))

    private fun home(vararg ids: String) = AppResult.Success(HomeDto(ids.map { row.copy(id = it) }))

    @Test
    fun `the first load never shows the indicator`() =
        runViewModelTest {
            val vm = TripListViewModel(FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { home("r") }), waitlistMemory())

            runCurrent()
            assertFalse(vm.uiState.value.refreshing)
            advanceUntilIdle()
            vm.trips.asSnapshot()

            assertFalse(vm.uiState.value.refreshing)
            assertFalse(vm.uiState.value.keepsCards)
        }

    @Test
    fun `a pull reads home and the list's first page again - the indicator stays until both answered`() =
        runViewModelTest {
            var homeAnswer = home("r")
            var cards = listOf(trip(1))
            val repository = FakeTripRepository(listTrips = { page(cards) }, home = { homeAnswer })
            val vm = TripListViewModel(repository, waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            homeAnswer = home("r", "fresh")
            cards = listOf(trip(1), trip(2))
            vm.pullToRefresh()

            assertTrue(vm.uiState.value.refreshing, "set by the pull, at once")
            assertTrue(vm.uiState.value.keepsCards)
            assertEquals(
                listOf("r"),
                vm.uiState.value.sections
                    .map { it.id },
                "what is shown stays while it loads",
            )

            // `/home` answers; the list's first page has not been asked yet (nothing collects it here).
            advanceUntilIdle()
            assertEquals(
                listOf("r", "fresh"),
                vm.uiState.value.sections
                    .map { it.id },
            )
            assertTrue(vm.uiState.value.refreshing, "until the list has answered too")

            assertEquals(listOf("trip-1", "trip-2"), vm.trips.asSnapshot().map { it.slug })
            assertFalse(vm.uiState.value.refreshing, "cleared on the answer")
            assertEquals(2, repository.homeReads)
            assertEquals(listOf(0, 0), repository.requestedPages, "the list started over from page 0")
        }

    @Test
    fun `a failed pull keeps the sections - and says so once - in the error's own words`() =
        runViewModelTest {
            var homeAnswer: AppResult<HomeDto> = home("r")
            var listAnswer: AppResult<TripPageDto> = page(listOf(trip(1)))
            val repository = FakeTripRepository(listTrips = { listAnswer }, home = { homeAnswer })
            val errors = AppErrorController()
            val vm = TripListViewModel(repository, waitlistMemory(), errors = errors)
            advanceUntilIdle()
            vm.trips.asSnapshot()

            homeAnswer = AppResult.Failure(AppError.Network)
            listAnswer = AppResult.Failure(AppError.Network)
            vm.pullToRefresh()
            advanceUntilIdle()
            vm.trips.asSnapshot(onError = LoadErrorHandler { ErrorRecovery.RETURN_CURRENT_SNAPSHOT })

            assertFalse(vm.uiState.value.refreshing, "a failure is an answer too")
            assertTrue(vm.uiState.value.keepsCards, "the screen keeps the cards it holds")
            assertEquals(
                listOf("r"),
                vm.uiState.value.sections
                    .map { it.id },
            )
            val shown = errors.current.first()
            assertEquals(AppError.Network, shown?.error, "offline reads as the app's usual no-connection line")
            errors.dismiss(shown!!.id)
            assertNull(errors.current.first(), "both reads failed, one message")
        }

    @Test
    fun `a pull that only partly fails still says so - and a full success says nothing`() =
        runViewModelTest {
            var homeAnswer: AppResult<HomeDto> = home("r")
            val errors = AppErrorController()
            val vm =
                TripListViewModel(
                    FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { homeAnswer }),
                    waitlistMemory(),
                    errors = errors,
                )
            advanceUntilIdle()
            vm.trips.asSnapshot()

            vm.pullToRefresh()
            advanceUntilIdle()
            vm.trips.asSnapshot()
            assertNull(errors.current.first())

            homeAnswer = AppResult.Failure(AppError.Timeout)
            vm.pullToRefresh()
            advanceUntilIdle()
            vm.trips.asSnapshot()
            assertEquals(AppError.Timeout, errors.current.first()?.error)
            assertFalse(vm.uiState.value.refreshing)
        }

    @Test
    fun `a pull right after a retry is not throttled away - and its indicator still ends`() =
        runViewModelTest {
            val repository = FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { home("r") })
            val vm = TripListViewModel(repository, waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            vm.refresh()
            runCurrent()
            // Inside Retry's throttle window: a pull sent through it would set the indicator and load nothing.
            vm.pullToRefresh()
            advanceUntilIdle()
            vm.trips.asSnapshot()

            assertEquals(3, repository.homeReads, "the first load, the retry and the pull")
            assertFalse(vm.uiState.value.refreshing)
        }

    @Test
    fun `a second pull while one is under way is ignored`() =
        runViewModelTest {
            val slowHome = CompletableDeferred<AppResult<HomeDto>>()
            var reads = 0
            val repository =
                FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { if (reads++ == 0) home("r") else slowHome.await() })
            val vm = TripListViewModel(repository, waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            vm.pullToRefresh()
            runCurrent()
            vm.pullToRefresh()
            runCurrent()

            assertEquals(2, repository.homeReads, "the second pull did not start another read")
            slowHome.complete(home("r"))
            advanceUntilIdle()
            vm.trips.asSnapshot()
            assertFalse(vm.uiState.value.refreshing)
        }

    @Test
    fun `a chip tapped during a pull ends it with that chip's first page - and gives the cards back to the chip`() =
        runViewModelTest {
            val repository = FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { home("r") })
            val vm = TripListViewModel(repository, waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            vm.pullToRefresh()
            advanceUntilIdle()
            vm.selectFilter("weekend")
            vm.trips.asSnapshot()

            assertFalse(vm.uiState.value.refreshing)
            assertFalse(vm.uiState.value.keepsCards, "a new filter's cards are dimmed and slide in as before")
        }

    @Test
    fun `a pull after a chip's first page failed does not keep the old filter's cards`() =
        runViewModelTest {
            val repository =
                FakeTripRepository(
                    listFiltered = { q -> if (q.filter == "weekend") AppResult.Failure(AppError.Network) else page(listOf(trip(1))) },
                    home = { home("r") },
                )
            val vm = TripListViewModel(repository, waitlistMemory())
            // A presenter attached throughout, as the screen's: it keeps All trips' cards after Weekend fails.
            present(vm.trips)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.cardsAreCurrent)

            vm.selectFilter("weekend")
            advanceUntilIdle()
            assertFalse(vm.uiState.value.cardsAreCurrent, "Paging still holds All trips' cards; they are not Weekend's")

            vm.pullToRefresh()
            assertFalse(vm.uiState.value.keepsCards, "the pull reloads as the chip did: its error stays the list's")
            advanceUntilIdle()

            assertEquals(listOf(null, "weekend", "weekend"), repository.requestedQueries.map { it.filter })
            assertFalse(vm.uiState.value.refreshing)
            assertFalse(vm.uiState.value.keepsCards)
            assertFalse(vm.uiState.value.cardsAreCurrent)
        }

    @Test
    fun `a pull while a chip's first page is loading does not keep the old filter's cards`() =
        runViewModelTest {
            val vm = TripListViewModel(FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { home("r") }), waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            // The chip's first page not read yet: the cards Paging holds are still All trips'.
            vm.selectFilter("weekend")
            vm.pullToRefresh()

            assertTrue(vm.uiState.value.refreshing)
            assertFalse(vm.uiState.value.keepsCards, "dimmed under the chip until its own cards land, as before")
        }

    @Test
    fun `a failed pull's cards stay this filter's - so the next pull keeps them too`() =
        runViewModelTest {
            var listAnswer: AppResult<TripPageDto> = page(listOf(trip(1)))
            val vm = TripListViewModel(FakeTripRepository(listTrips = { listAnswer }, home = { home("r") }), waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            listAnswer = AppResult.Failure(AppError.Network)
            vm.pullToRefresh()
            advanceUntilIdle()
            vm.trips.asSnapshot(onError = LoadErrorHandler { ErrorRecovery.RETURN_CURRENT_SNAPSHOT })
            assertTrue(vm.uiState.value.cardsAreCurrent)

            vm.pullToRefresh()
            assertTrue(vm.uiState.value.keepsCards)
        }

    @Test
    fun `Retry during a pull ends it with its own answers - one message at most`() =
        runViewModelTest {
            var homeAnswer: AppResult<HomeDto> = home("r")
            val errors = AppErrorController()
            val repository = FakeTripRepository(listTrips = { page(listOf(trip(1))) }, home = { homeAnswer })
            val vm = TripListViewModel(repository, waitlistMemory(), errors = errors)
            advanceUntilIdle()
            vm.trips.asSnapshot()

            homeAnswer = AppResult.Failure(AppError.Timeout)
            vm.pullToRefresh()
            // Retry cancels the pull's `/home` read before it ran; its own read answers the pull instead.
            vm.refresh()
            advanceUntilIdle()
            vm.trips.asSnapshot()

            assertFalse(vm.uiState.value.refreshing)
            assertEquals(2, repository.homeReads, "the first load and the Retry's; the pull's was cancelled")
            val shown = errors.current.first()
            assertEquals(AppError.Timeout, shown?.error)
            errors.dismiss(shown!!.id)
            assertNull(errors.current.first(), "one message")
        }

    @Test
    fun `a refused filter falls back to every trip - and gives the cards back to it`() =
        runViewModelTest {
            val repository =
                FakeTripRepository(
                    listFiltered = { q ->
                        if (q.filter ==
                            "gone"
                        ) {
                            AppResult.Failure(AppError.Api(code = "VALIDATION_FAILED", message = null, httpStatus = 400))
                        } else {
                            page(listOf(trip(1)))
                        }
                    },
                    home = { home("r") },
                )
            val vm = TripListViewModel(repository, waitlistMemory())
            advanceUntilIdle()
            vm.trips.asSnapshot()

            vm.selectFilter("gone")
            advanceUntilIdle()
            vm.trips.asSnapshot(onError = LoadErrorHandler { ErrorRecovery.RETURN_CURRENT_SNAPSHOT })

            assertNull(vm.uiState.value.filter)
            assertFalse(vm.uiState.value.keepsCards)
        }

    /** A presenter on [trips] for the rest of the test, as `collectAsLazyPagingItems` would be. */
    private fun <T : Any> TestScope.present(trips: Flow<PagingData<T>>) {
        val presenter =
            object : PagingDataPresenter<T>() {
                override suspend fun presentPagingDataEvent(event: PagingDataEvent<T>) = Unit
            }
        backgroundScope.launch { trips.collectLatest(presenter::collectFrom) }
        runCurrent()
    }
}

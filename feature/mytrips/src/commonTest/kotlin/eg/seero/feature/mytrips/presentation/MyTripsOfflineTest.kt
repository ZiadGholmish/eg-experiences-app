package eg.seero.feature.mytrips.presentation

import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.PageDto
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.mytrips.data.BookingList
import eg.seero.feature.mytrips.data.FakeMyTripsRepository
import eg.seero.feature.mytrips.data.KeptBookings
import eg.seero.feature.mytrips.data.MyTripsFixtures
import eg.seero.feature.mytrips.data.TripPhotos
import eg.seero.feature.mytrips.data.UpcomingTickets
import eg.seero.feature.mytrips.model.MyBookingDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * My trips with no connection (MO-M3): the banner at once with the kept rows' age, a pull that says "No connection"
 * instead of an error screen (and asks nothing), the read again when the connection comes back, and the booked trips'
 * covers loaded onto the disk after each Upcoming read.
 */
class MyTripsOfflineTest {
    private val signedIn = SessionState.SignedIn("Sara", profileComplete = true, providers = setOf("google"))
    private val keptAt = Instant.parse("2026-11-18T08:42:00Z")
    private val connectivity = FakeConnectivity()
    private val errors = AppErrorController()

    private fun repository(read: AppResult<List<MyBookingDto>>? = null) =
        FakeMyTripsRepository(
            session = signedIn,
            kept = mutableMapOf(BookingList.Upcoming to KeptBookings(MyTripsFixtures.upcoming(), keptAt, totalItems = 2)),
        ).apply {
            if (read is AppResult.Failure) bookings = { _, _ -> read }
        }

    private class RecordingPhotos : TripPhotos {
        val calls = mutableListOf<List<String>>()

        override fun keep(bookings: List<MyBookingDto>) {
            calls += bookings.map { it.ref }
        }
    }

    private fun viewModel(
        repository: FakeMyTripsRepository,
        photos: TripPhotos = TripPhotos.None,
    ) = MyTripsViewModel(repository, UpcomingTickets.None, connectivity, errors, photos)

    @Test
    fun `offline - the kept rows show at once with the banner and their age`() =
        runViewModelTest {
            connectivity.goOffline()
            val vm = viewModel(repository(read = AppResult.Failure(AppError.Network)))
            advanceUntilIdle()

            val state = vm.uiState.value
            assertTrue(state.offline)
            assertIs<SectionLoad.Loaded<*>>(state.upcoming)
            assertEquals(keptAt, state.keptSince)
        }

    @Test
    fun `the connection going - rows read a moment ago say how old they are`() =
        runViewModelTest {
            val vm = viewModel(repository())
            advanceUntilIdle()
            assertNull(vm.uiState.value.keptSince, "the server's latest answer")

            connectivity.goOffline()
            advanceUntilIdle()

            assertTrue(vm.uiState.value.offline)
            assertEquals(keptAt, vm.uiState.value.keptSince)
        }

    @Test
    fun `a pull offline asks nothing - keeps the rows - and says No connection once`() =
        runViewModelTest {
            val repository = repository()
            val vm = viewModel(repository)
            advanceUntilIdle()
            val reads = repository.bookingReads.size
            connectivity.goOffline()
            advanceUntilIdle()

            vm.pullToRefresh()
            advanceUntilIdle()

            assertEquals(reads, repository.bookingReads.size, "no request while the platform says offline")
            assertFalse(vm.uiState.value.refreshing)
            assertIs<SectionLoad.Loaded<*>>(vm.uiState.value.upcoming)
            assertEquals(AppError.Network, errors.current.first()?.error)
        }

    @Test
    fun `a pull that cannot reach the server keeps the rows and says why`() =
        runViewModelTest {
            val repository = repository()
            val vm = viewModel(repository)
            advanceUntilIdle()
            repository.bookings = { _, _ -> AppResult.Failure(AppError.Timeout) }

            vm.pullToRefresh()
            advanceUntilIdle()

            assertIs<SectionLoad.Loaded<*>>(vm.uiState.value.upcoming)
            assertEquals(keptAt, vm.uiState.value.keptSince)
            assertEquals(AppError.Timeout, errors.current.first()?.error)
        }

    @Test
    fun `the connection back - the sections are read again and the age goes`() =
        runViewModelTest {
            connectivity.goOffline()
            val repository = repository(read = AppResult.Failure(AppError.Network))
            val vm = viewModel(repository)
            advanceUntilIdle()
            assertEquals(keptAt, vm.uiState.value.keptSince)
            repository.bookings = { _, _ -> AppResult.Success(PageDto(MyTripsFixtures.upcoming(), totalItems = 2, totalPages = 1)) }

            connectivity.goOnline()
            advanceUntilIdle()

            assertFalse(vm.uiState.value.offline)
            assertNull(vm.uiState.value.keptSince)
            assertTrue(repository.waitlistReads >= 2, "the waiting list too")
        }

    @Test
    fun `each Upcoming read hands its covers to the disk cache - a failed one none`() =
        runViewModelTest {
            val photos = RecordingPhotos()
            val repository = repository()
            val vm = viewModel(repository, photos)
            advanceUntilIdle()
            assertEquals(listOf(listOf("BRL-7K4M2X9P", "BRL-9Q3R5T7V")), photos.calls)

            repository.bookings = { _, _ -> AppResult.Failure(AppError.Network) }
            vm.refresh()
            advanceUntilIdle()

            assertEquals(1, photos.calls.size)
        }
}

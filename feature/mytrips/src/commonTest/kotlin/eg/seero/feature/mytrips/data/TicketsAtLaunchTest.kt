package eg.seero.feature.mytrips.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.PageDto
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.FakeConnectivity
import eg.seero.feature.mytrips.model.MyBookingDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The launch sync (MO-M2, MO-M3): Upcoming read and its codes and covers handed over whenever someone is signed in and the
 * phone is online, at launch, on each sign-in and when the connection comes back; a sign-out mid-read never costs the
 * next account its pass (MO-M2 review R2-1).
 */
class TicketsAtLaunchTest {
    private val signedIn = SessionState.SignedIn("Sara", profileComplete = true, providers = setOf("google"))
    private val other = SessionState.SignedIn("Omar", profileComplete = true, providers = setOf("apple"))
    private val tickets = RecordingTickets()
    private val photos = RecordingPhotos()
    private val connectivity = FakeConnectivity()

    private class RecordingTickets : UpcomingTickets {
        val calls = mutableListOf<List<String>>()

        override fun refresh(
            bookings: List<MyBookingDto>,
            force: Boolean,
        ) {
            calls += bookings.map { it.ref }
        }
    }

    private class RecordingPhotos : TripPhotos {
        val calls = mutableListOf<List<String>>()

        override fun keep(bookings: List<MyBookingDto>) {
            calls += bookings.map { it.ref }
        }
    }

    private fun TestScope.start(repository: FakeMyTripsRepository): Job {
        val running = Job()
        TicketsAtLaunch(repository, tickets, connectivity, photos).start(CoroutineScope(coroutineContext + running))
        runCurrent()
        return running
    }

    private fun page(vararg refs: String): AppResult<PageDto<MyBookingDto>> =
        AppResult.Success(
            PageDto(
                refs.map {
                    MyBookingDto(ref = it, status = "CONFIRMED", date = "2026-11-21", partySize = 2)
                },
                totalItems = refs.size.toLong(),
                totalPages = 1,
            ),
        )

    @Test
    fun `at launch signed in - Upcoming is read and its codes and covers handed over`() =
        runTest {
            val repository = FakeMyTripsRepository(session = signedIn, bookings = { _, _ -> page("BRL-A") })
            val running = start(repository)
            running.cancel()

            assertEquals(listOf(BookingList.Upcoming to 0), repository.bookingReads)
            assertEquals(listOf(listOf("BRL-A")), tickets.calls)
            assertEquals(listOf(listOf("BRL-A")), photos.calls)
        }

    @Test
    fun `at launch signed out - nothing is read`() =
        runTest {
            val repository = FakeMyTripsRepository(session = SessionState.SignedOut)
            val running = start(repository)
            running.cancel()

            assertTrue(repository.bookingReads.isEmpty())
            assertTrue(tickets.calls.isEmpty())
        }

    @Test
    fun `offline at launch nothing is read - the connection back reads Upcoming then`() =
        runTest {
            connectivity.goOffline()
            val repository = FakeMyTripsRepository(session = signedIn, bookings = { _, _ -> page("BRL-A") })
            val running = start(repository)
            assertTrue(repository.bookingReads.isEmpty(), "no request while the platform says offline")

            connectivity.goOnline()
            runCurrent()
            running.cancel()

            assertEquals(listOf(BookingList.Upcoming to 0), repository.bookingReads)
            assertEquals(listOf(listOf("BRL-A")), tickets.calls)
        }

    @Test
    fun `a read that failed offline is tried again when the connection comes back - MO-M2 review 8`() =
        runTest {
            var answer: AppResult<PageDto<MyBookingDto>> = AppResult.Failure(AppError.Network)
            val repository = FakeMyTripsRepository(session = signedIn, bookings = { _, _ -> answer })
            val running = start(repository)
            assertTrue(tickets.calls.isEmpty())

            connectivity.goOffline()
            runCurrent()
            answer = page("BRL-A")
            connectivity.goOnline()
            runCurrent()
            running.cancel()

            assertEquals(2, repository.bookingReads.size)
            assertEquals(listOf(listOf("BRL-A")), tickets.calls)
        }

    @Test
    fun `a sign-out during the last account's read - the next account's pass still runs - MO-M2 review R2-1`() =
        runTest {
            val gate = CompletableDeferred<AppResult<PageDto<MyBookingDto>>>()
            var reads = 0
            val repository =
                FakeMyTripsRepository(
                    session = signedIn,
                    bookings = { _, _ -> if (reads++ == 0) gate.await() else page("BRL-B") },
                )
            val running = start(repository)
            assertEquals(1, repository.bookingReads.size, "the first account's read is under way")

            repository.sessionState.value = SessionState.SignedOut
            runCurrent()
            repository.sessionState.value = other
            runCurrent()
            // The first account's answer arriving late changes nothing: its read was cancelled with its sign-in.
            gate.complete(page("BRL-A"))
            runCurrent()
            running.cancel()

            assertEquals(2, repository.bookingReads.size)
            assertEquals(listOf(listOf("BRL-B")), tickets.calls, "only the second account's codes are asked for")
        }

    @Test
    fun `a pass asked for - the app in front - reads Upcoming again - MV-M15`() =
        runTest {
            val repository = FakeMyTripsRepository(session = signedIn, bookings = { _, _ -> page("BRL-A") })
            val sync = TicketsAtLaunch(repository, tickets, connectivity, photos)
            val running = Job()
            sync.start(CoroutineScope(coroutineContext + running))
            runCurrent()

            sync.requestPass()
            runCurrent()
            running.cancel()

            assertEquals(2, repository.bookingReads.size, "the launch pass, then the one asked for")
            assertEquals(2, tickets.calls.size)
        }

    @Test
    fun `a pass asked for offline or signed out reads nothing - MV-M15`() =
        runTest {
            val repository = FakeMyTripsRepository(session = SessionState.SignedOut, bookings = { _, _ -> page("BRL-A") })
            val sync = TicketsAtLaunch(repository, tickets, connectivity, photos)
            val running = Job()
            sync.start(CoroutineScope(coroutineContext + running))
            runCurrent()

            sync.requestPass()
            runCurrent()
            connectivity.goOffline()
            repository.sessionState.value = signedIn
            runCurrent()
            sync.requestPass()
            runCurrent()
            running.cancel()

            assertTrue(repository.bookingReads.isEmpty())
        }
}

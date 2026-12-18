package eg.seero.feature.mytrips.data

import eg.seero.core.database.ListPage
import eg.seero.core.database.StoredBooking
import eg.seero.core.database.StoredDetail
import eg.seero.core.database.UPCOMING_LIST
import eg.seero.core.network.auth.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The My trips tab's badge (MV-M15): CONFIRMED trips dated today or later on the Cairo calendar, from the Upcoming rows
 * kept on the phone; holds, payments under way and cancellations left out; nothing while signed out; the date looked at
 * again on refresh and at midnight; a refresh asks for a read.
 */
class UpcomingTripsCounterTest {
    private val signedIn = SessionState.SignedIn("Sara", profileComplete = true, providers = setOf("google"))
    private val store = FakeBookingStore()
    private val repository = FakeMyTripsRepository(session = signedIn)
    private val clock = MovableClock(Instant.parse("2026-12-03T10:00:00Z"))
    private val midnights = MutableSharedFlow<Unit>()
    private var passes = 0

    private fun TestScope.counter(): Pair<UpcomingTripsCounter, Job> {
        val running = Job()
        val counter =
            UpcomingTripsCounter(
                repository = repository,
                store = store,
                requestPass = { passes++ },
                scope = CoroutineScope(coroutineContext + running),
                clock = clock,
                dayChanges = midnights,
            )
        runCurrent()
        return counter to running
    }

    private suspend fun keep(vararg rows: StoredBooking) {
        store.saveListPage(
            UPCOMING_LIST,
            ListPage(0, rows.toList(), etag = null, fetchedAt = clock.now(), totalItems = rows.size.toLong(), pages = 1, language = "en"),
            emptyList(),
            store.epoch(),
        )
    }

    @Test
    fun `confirmed trips today or later count - holds and payments under way do not`() =
        runTest {
            keep(
                row("BRL-TODAY", "CONFIRMED", "2026-12-03"),
                row("BRL-LATER", "CONFIRMED", "2026-12-20"),
                row("BRL-HELD", "HELD", "2026-12-10"),
                row("BRL-PAYING", "PAYMENT_PENDING", "2026-12-11"),
                row("BRL-GONE", "CANCELLED", "2026-12-12"),
            )
            val (counter, running) = counter()

            assertEquals(2, counter.count.value)
            running.cancel()
        }

    @Test
    fun `the count follows the kept rows - a cancel written into its row drops it at once - offline too`() =
        runTest {
            keep(row("BRL-A", "CONFIRMED", "2026-12-10"), row("BRL-B", "CONFIRMED", "2026-12-11"))
            val (counter, running) = counter()
            assertEquals(2, counter.count.value)

            // feature:booking's cancel writes the cancelled booking into its My trips row (BookingStore.saveDetail).
            store.saveDetail(StoredDetail(row("BRL-A", "CANCELLED", "2026-12-10"), null, clock.now(), "en"), null, store.epoch())
            runCurrent()
            assertEquals(1, counter.count.value)

            // A new read keeps a list with a third booking (just paid).
            keep(row("BRL-B", "CONFIRMED", "2026-12-11"), row("BRL-C", "CONFIRMED", "2026-12-12"), row("BRL-D", "CONFIRMED", "2026-12-13"))
            runCurrent()
            assertEquals(3, counter.count.value)
            running.cancel()
        }

    @Test
    fun `today is the Cairo day - late evening UTC is already tomorrow in Cairo`() =
        runTest {
            // 22:30 UTC on 2 December is 00:30 on 3 December in Cairo (UTC+2): a trip on the 2nd is over.
            clock.now = Instant.parse("2026-12-02T22:30:00Z")
            keep(row("BRL-YESTERDAY", "CONFIRMED", "2026-12-02"), row("BRL-TODAY", "CONFIRMED", "2026-12-03"))
            val (counter, running) = counter()

            assertEquals(1, counter.count.value)
            running.cancel()
        }

    @Test
    fun `a trip whose day passes leaves the count at midnight and on refresh - before any read says so`() =
        runTest {
            keep(row("BRL-TODAY", "CONFIRMED", "2026-12-03"), row("BRL-LATER", "CONFIRMED", "2026-12-20"))
            val (counter, running) = counter()
            assertEquals(2, counter.count.value)

            clock.now = Instant.parse("2026-12-03T22:00:01Z")
            midnights.emit(Unit)
            runCurrent()
            assertEquals(1, counter.count.value, "Cairo midnight")

            clock.now = Instant.parse("2026-12-21T08:00:00Z")
            counter.refresh()
            runCurrent()
            assertEquals(0, counter.count.value, "back in front, weeks later, offline: the kept rows are all past")
            running.cancel()
        }

    @Test
    fun `refresh asks for a read of Upcoming`() =
        runTest {
            val (counter, running) = counter()

            counter.refresh()
            counter.refresh()

            assertEquals(2, passes)
            running.cancel()
        }

    @Test
    fun `nobody signed in - no badge - and a sign-out clears it`() =
        runTest {
            keep(row("BRL-A", "CONFIRMED", "2026-12-10"))
            repository.sessionState.value = SessionState.SignedOut
            val (counter, running) = counter()
            assertNull(counter.count.value, "signed out: My trips lists no bookings")

            repository.sessionState.value = signedIn
            runCurrent()
            assertEquals(1, counter.count.value)

            // Signing out clears the store (BookingSessionCleanup) as the session changes.
            repository.sessionState.value = SessionState.SignedOut
            store.clearAccount()
            runCurrent()
            assertNull(counter.count.value)
            running.cancel()
        }

    @Test
    fun `a row that no longer decodes counts for nothing`() =
        runTest {
            keep(
                row("BRL-A", "CONFIRMED", "2026-12-10"),
                StoredBooking("BRL-B", "CONFIRMED", LocalDate.parse("2026-12-10"), "dawn", "{\"ref\":\"BRL-B\"}"),
                row("BRL-C", "CONFIRMED", "not-a-date"),
            )
            val (counter, running) = counter()

            assertEquals(1, counter.count.value)
            running.cancel()
        }

    private fun row(
        ref: String,
        status: String,
        date: String,
    ) = StoredBooking(
        ref = ref,
        status = status,
        lastDay = LocalDate.parse(date.takeIf { it.length == ISO_DATE_LENGTH && it[0].isDigit() } ?: "2026-12-10"),
        tripSlug = "dawn",
        json = "{\"ref\":\"$ref\",\"status\":\"$status\",\"date\":\"$date\",\"partySize\":2}",
    )

    private class MovableClock(
        var now: Instant,
    ) : Clock {
        override fun now(): Instant = now
    }

    private companion object {
        const val ISO_DATE_LENGTH = 10
    }
}

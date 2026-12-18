package eg.seero.core.database

import eg.seero.core.database.room.SeeroDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The bookings kept on the phone (MO-M1), on a real Room database with the platform's driver (Robolectric's SQLite on
 * the Android host, the bundled one on iOS): lists replaced and paged, the 304 freshness, details and their trip text,
 * the account cleared with in-flight writes refused, and past trips pruned on the Cairo calendar.
 */
class BookingStoreTest : DatabaseTest() {
    private val database: SeeroDatabase = inMemoryDatabase()
    private val store = RoomBookingStore(database, pastRetentionDays = 30, clock = FixedClock(NOW))

    @AfterTest
    fun close() = database.close()

    @Test
    fun `page 0 replaces the list - a later page is added after it - in the server's order`() =
        runTest {
            val epoch = store.epoch()
            assertTrue(store.saveListPage(UPCOMING, page(0, row("BRL-A"), row("BRL-B"), etag = "W/\"p0\""), emptyList(), epoch))
            assertTrue(store.saveListPage(UPCOMING, page(1, row("BRL-C"), etag = "W/\"p1\""), emptyList(), epoch))

            val kept = assertNotNull(store.list(UPCOMING))
            assertEquals(listOf("BRL-A", "BRL-B", "BRL-C"), kept.rows.map { it.ref })
            assertEquals("W/\"p0\"", kept.etag, "the tag names page 0's answer only")
            assertEquals(ANSWERED, kept.fetchedAt)
            assertEquals("ar", kept.language)

            // A new first page: a booking the server no longer lists is gone from the phone too.
            store.saveListPage(UPCOMING, page(0, row("BRL-B"), etag = "W/\"p0b\""), emptyList(), epoch)
            assertEquals(listOf("BRL-B"), store.list(UPCOMING)?.rows?.map { it.ref })
            assertNull(store.list(PAST), "each list on its own")
        }

    @Test
    fun `a 304 makes the kept list current again - nothing else changes`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING, page(0, row("BRL-A")), emptyList(), epoch)
            val later = Instant.parse("2026-11-19T10:42:00Z")

            assertTrue(store.confirmList(UPCOMING, later, epoch))

            val kept = assertNotNull(store.list(UPCOMING))
            assertEquals(later, kept.fetchedAt)
            assertEquals(listOf("BRL-A"), kept.rows.map { it.ref })
            assertFalse(store.confirmList(PAST, later, epoch), "nothing kept to confirm")
        }

    @Test
    fun `details are kept with their tag - a summary answers with its list's freshness`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING, page(0, row("BRL-A")), emptyList(), epoch)
            store.saveDetail(StoredDetail(row("BRL-D", json = "{\"ref\":\"BRL-D\"}"), "W/\"d\"", ANSWERED, "en"), null, epoch)

            val detail = assertNotNull(store.detail("BRL-D"))
            assertEquals("W/\"d\"", detail.etag)
            assertEquals("{\"ref\":\"BRL-D\"}", detail.booking.json)
            assertEquals("en", detail.language)

            val later = Instant.parse("2026-11-19T11:00:00Z")
            assertTrue(store.confirmDetail("BRL-D", later, epoch))
            assertEquals(later, store.detail("BRL-D")?.fetchedAt)
            assertFalse(store.confirmDetail("BRL-NONE", later, epoch))

            val summary = assertNotNull(store.summary("BRL-A"))
            assertNull(summary.etag)
            assertEquals(ANSWERED, summary.fetchedAt)
            assertNull(store.summary("BRL-D"), "a detail is not a list row")
        }

    @Test
    fun `clearing the account empties every table - and refuses a write read for it before`() =
        runTest {
            val before = store.epoch()
            store.saveListPage(UPCOMING, page(0, row("BRL-A")), listOf(trip("dawn")), before)
            store.saveDetail(StoredDetail(row("BRL-A"), null, ANSWERED, "ar"), trip("dawn"), before)

            store.clearAccount()

            assertNull(store.list(UPCOMING))
            assertNull(store.detail("BRL-A"))
            assertNull(store.trip("dawn"))
            // An answer for the account that left lands after the clear: refused, nothing written.
            assertFalse(store.saveListPage(UPCOMING, page(0, row("BRL-A")), emptyList(), before))
            assertFalse(store.saveDetail(StoredDetail(row("BRL-A"), null, ANSWERED, "ar"), null, before))
            assertFalse(store.confirmList(UPCOMING, ANSWERED, before))
            assertNull(store.list(UPCOMING))
            assertNull(store.detail("BRL-A"))
            // The next sign-in's reads are kept.
            assertTrue(store.saveListPage(UPCOMING, page(0, row("BRL-B")), emptyList(), store.epoch()))
            assertEquals(listOf("BRL-B"), store.list(UPCOMING)?.rows?.map { it.ref })
        }

    @Test
    fun `a list row keeps the day's plan a booking's details brought - in the same language only`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(StoredDetail(row("BRL-A"), null, ANSWERED, "ar"), trip("dawn", itinerary = "[{\"time\":\"05:00\"}]"), epoch)

            store.saveListPage(UPCOMING, page(0, row("BRL-A")), listOf(trip("dawn", title = "الفجر الجديد")), epoch)
            val same = assertNotNull(store.trip("dawn"))
            assertEquals("الفجر الجديد", same.title)
            assertEquals("[{\"time\":\"05:00\"}]", same.itineraryJson)

            store.saveListPage(UPCOMING, page(0, row("BRL-A")), listOf(trip("dawn", title = "Dawn", language = "en")), epoch)
            val other = assertNotNull(store.trip("dawn"))
            assertEquals("Dawn", other.title)
            assertNull(other.itineraryJson, "an Arabic plan under an English title would be the wrong one")
        }

    @Test
    fun `trips that ended more than the retention ago are pruned - on the Cairo calendar - with their trip text`() =
        runTest {
            val epoch = store.epoch()
            // NOW is 2026-11-19 in Cairo; 30 days back is 2026-10-20, which is still kept.
            store.saveListPage(
                PAST,
                page(0, row("BRL-OLD", lastDay = "2026-10-19", slug = "old"), row("BRL-EDGE", lastDay = "2026-10-20", slug = "edge")),
                listOf(trip("old"), trip("edge")),
                epoch,
            )
            store.saveDetail(StoredDetail(row("BRL-OLD", lastDay = "2026-10-19", slug = "old"), null, ANSWERED, "ar"), null, epoch)

            store.prune()

            assertEquals(listOf("BRL-EDGE"), store.list(PAST)?.rows?.map { it.ref })
            assertNull(store.detail("BRL-OLD"))
            assertNull(store.trip("old"), "nothing refers to it any more")
            assertNotNull(store.trip("edge"))
        }

    @Test
    fun `a newer answer for a booking replaces its My trips row in place - a cancel shows in both`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING, page(0, row("BRL-A"), row("BRL-B")), emptyList(), epoch)

            val cancelled =
                StoredBooking("BRL-A", "CANCELLED", LocalDate.parse("2026-11-27"), "dawn", "{\"ref\":\"BRL-A\",\"status\":\"CANCELLED\"}")
            store.saveDetail(StoredDetail(cancelled, null, ANSWERED, "ar"), null, epoch)

            val rows = assertNotNull(store.list(UPCOMING)).rows
            assertEquals(listOf("BRL-A", "BRL-B"), rows.map { it.ref }, "its place in the list stays")
            assertEquals("CANCELLED", rows.first().status)
            assertEquals(cancelled.json, rows.first().json)
            assertEquals("CANCELLED", store.summary("BRL-A")?.booking?.status)
        }

    @Test
    fun `forgetting a booking removes it from every list and its details`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING, page(0, row("BRL-A"), row("BRL-B")), emptyList(), epoch)
            store.saveDetail(StoredDetail(row("BRL-A"), null, ANSWERED, "ar"), null, epoch)

            store.forget("BRL-A")

            assertEquals(listOf("BRL-B"), store.list(UPCOMING)?.rows?.map { it.ref })
            assertNull(store.detail("BRL-A"))
        }

    /**
     * MV-M15: the My trips tab's badge follows the kept Upcoming rows. Each write the badge depends on reaches an observer
     * already collecting: a list kept, a cancel written into its row, the account cleared.
     */
    @Test
    fun `observed rows follow every change - a list kept - a cancel in place - the account cleared`() =
        runTest {
            // Room hands the changes over on its own threads: wait in real time, not the test's virtual clock.
            withContext(Dispatchers.Default) {
                val seen = Channel<List<String>>(Channel.UNLIMITED)
                val watching =
                    launch {
                        store.observeRows(UPCOMING).collect { rows -> seen.send(rows.map { "${it.ref}:${it.status}" }) }
                    }

                suspend fun next(expected: List<String>) =
                    withTimeout(OBSERVE_TIMEOUT_MS) {
                        // Room may emit the same rows twice (one table write, two invalidations): wait for the change.
                        while (seen.receive() != expected) Unit
                    }

                next(emptyList())
                val epoch = store.epoch()
                store.saveListPage(UPCOMING, page(0, row("BRL-A"), row("BRL-B")), emptyList(), epoch)
                next(listOf("BRL-A:CONFIRMED", "BRL-B:CONFIRMED"))

                val cancelled = StoredBooking("BRL-A", "CANCELLED", LocalDate.parse("2026-11-27"), "dawn", "{}")
                store.saveDetail(StoredDetail(cancelled, null, ANSWERED, "ar"), null, epoch)
                next(listOf("BRL-A:CANCELLED", "BRL-B:CONFIRMED"))

                store.clearAccount()
                next(emptyList())
                watching.cancel()
            }
        }

    private fun row(
        ref: String,
        lastDay: String = "2026-11-27",
        slug: String = "dawn",
        json: String = "{\"ref\":\"$ref\"}",
    ) = StoredBooking(ref, "CONFIRMED", LocalDate.parse(lastDay), slug, json)

    private fun page(
        number: Int,
        vararg rows: StoredBooking,
        etag: String? = null,
    ) = ListPage(number, rows.toList(), etag, ANSWERED, totalItems = rows.size.toLong(), pages = 1, language = "ar")

    private fun trip(
        slug: String,
        title: String = "الفجر على بحيرة البرلس",
        itinerary: String? = null,
        language: String = "ar",
    ) = TripSnapshot(slug, title, coverJson = null, itineraryJson = itinerary, language = language)

    private class FixedClock(
        private val now: Instant,
    ) : Clock {
        override fun now(): Instant = now
    }

    private companion object {
        const val UPCOMING = "upcoming"
        const val PAST = "past"

        /** 12:00 in Cairo on 2026-11-19. */
        val NOW: Instant = Instant.parse("2026-11-19T10:00:00Z")
        val ANSWERED: Instant = Instant.parse("2026-11-19T09:58:00Z")

        /** Real time: generous, a change normally lands in a few milliseconds. */
        const val OBSERVE_TIMEOUT_MS = 10_000L
    }
}

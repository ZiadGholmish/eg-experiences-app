package eg.bahr.core.database

import androidx.room3.withWriteTransaction
import eg.bahr.core.database.room.BahrDatabase
import eg.bahr.core.database.room.BookingDetailEntity
import eg.bahr.core.database.room.BookingListEntity
import eg.bahr.core.database.room.BookingSummaryEntity
import eg.bahr.core.database.room.EPOCH_ROW
import eg.bahr.core.database.room.OWNER_ACCOUNT
import eg.bahr.core.database.room.StoreEpochEntity
import eg.bahr.core.database.room.TripSnapshotEntity
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * [BookingStore] on Room. Every write that keeps a server answer runs in one write transaction that first checks the
 * epoch, so a [clearAccount] (which bumps it in its own transaction) either runs before the write, and the write is
 * refused, or after it, and removes what it wrote: never a row of the account that left surviving the clear.
 *
 * [pastRetentionDays]: a booking is kept until that many days after its trip's last day (Cairo calendar, the trips'
 * own), then pruned with its trip's text once nothing else refers to it.
 */
internal class RoomBookingStore(
    private val database: BahrDatabase,
    private val pastRetentionDays: Int = DEFAULT_PAST_RETENTION_DAYS,
    private val clock: Clock = Clock.System,
) : BookingStore {
    private val dao = database.bookings()

    override suspend fun epoch(): StoreEpoch = StoreEpoch(dao.epoch() ?: 0L)

    override suspend fun list(list: String): StoredList? {
        val state = dao.listState(OWNER_ACCOUNT, list) ?: return null
        return StoredList(
            rows = dao.summaries(OWNER_ACCOUNT, list).map { it.stored() },
            etag = state.etag,
            fetchedAt = Instant.fromEpochMilliseconds(state.fetchedAtMillis),
            totalItems = state.totalItems,
            pages = state.pages,
            language = state.language,
        )
    }

    override suspend fun saveListPages(
        list: String,
        pages: List<ListPage>,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            pages.forEach { keepPage(list, it) }
            trips.forEach { keepTrip(it) }
            pruneLocked()
            true
        }

    private suspend fun keepPage(
        list: String,
        page: ListPage,
    ) {
        val first = page.page == FIRST_PAGE
        val start =
            if (first) {
                dao.deleteSummaries(OWNER_ACCOUNT, list)
                0
            } else {
                (dao.lastPosition(OWNER_ACCOUNT, list) ?: -1) + 1
            }
        dao.insertSummaries(
            page.rows.mapIndexed { index, row ->
                BookingSummaryEntity(
                    owner = OWNER_ACCOUNT,
                    list = list,
                    ref = row.ref,
                    position = start + index,
                    status = row.status,
                    lastDay = row.lastDay.toString(),
                    tripSlug = row.tripSlug,
                    json = row.json,
                )
            },
        )
        val kept = dao.listState(OWNER_ACCOUNT, list)
        dao.upsertListState(
            BookingListEntity(
                owner = OWNER_ACCOUNT,
                list = list,
                // The tag names the first page's answer only; a later page keeps it, and its own answer counts for nothing.
                etag = if (first) page.etag else kept?.etag,
                language = page.language,
                fetchedAtMillis = if (first || kept == null) page.fetchedAt.toEpochMilliseconds() else kept.fetchedAtMillis,
                totalItems = page.totalItems,
                pages = page.pages,
            ),
        )
    }

    override suspend fun confirmList(
        list: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean = writeIfCurrent(epoch) { dao.touchList(OWNER_ACCOUNT, list, fetchedAt.toEpochMilliseconds()) > 0 }

    override suspend fun detail(ref: String): StoredDetail? =
        dao.detail(OWNER_ACCOUNT, ref)?.let {
            StoredDetail(
                booking = StoredBooking(it.ref, it.status, LocalDate.parse(it.lastDay), it.tripSlug, it.json),
                etag = it.etag,
                fetchedAt = Instant.fromEpochMilliseconds(it.fetchedAtMillis),
                language = it.language,
            )
        }

    override suspend fun summary(ref: String): StoredDetail? {
        val row = dao.summary(OWNER_ACCOUNT, ref) ?: return null
        val list = dao.listState(OWNER_ACCOUNT, row.list) ?: return null
        return StoredDetail(
            row.stored(),
            etag = null,
            fetchedAt = Instant.fromEpochMilliseconds(list.fetchedAtMillis),
            language = list.language,
        )
    }

    override suspend fun saveDetail(
        detail: StoredDetail,
        trip: TripSnapshot?,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            val booking = detail.booking
            dao.upsertDetail(
                BookingDetailEntity(
                    owner = OWNER_ACCOUNT,
                    ref = booking.ref,
                    status = booking.status,
                    lastDay = booking.lastDay.toString(),
                    tripSlug = booking.tripSlug,
                    json = booking.json,
                    etag = detail.etag,
                    language = detail.language,
                    fetchedAtMillis = detail.fetchedAt.toEpochMilliseconds(),
                ),
            )
            // The same booking in My trips takes the newer answer too, so offline the list and the details agree (a cancel
            // shows cancelled in both). Its place in the list stays; the next list read reorders it if it moved.
            dao.updateSummaries(OWNER_ACCOUNT, booking.ref, booking.status, booking.lastDay.toString(), booking.tripSlug, booking.json)
            trip?.let { keepTrip(it) }
            pruneLocked()
            true
        }

    override suspend fun confirmDetail(
        ref: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean = writeIfCurrent(epoch) { dao.touchDetail(OWNER_ACCOUNT, ref, fetchedAt.toEpochMilliseconds()) > 0 }

    override suspend fun forget(ref: String) {
        database.withWriteTransaction {
            dao.deleteDetail(OWNER_ACCOUNT, ref)
            dao.deleteSummary(OWNER_ACCOUNT, ref)
            dao.pruneOrphanTrips()
        }
    }

    override suspend fun trip(slug: String): TripSnapshot? =
        dao.trip(OWNER_ACCOUNT, slug)?.let { TripSnapshot(it.slug, it.title, it.coverJson, it.itineraryJson, it.language) }

    override suspend fun clearAccount() {
        database.withWriteTransaction {
            dao.deleteAllSummaries(OWNER_ACCOUNT)
            dao.deleteAllListStates(OWNER_ACCOUNT)
            dao.deleteAllDetails(OWNER_ACCOUNT)
            dao.deleteAllTrips(OWNER_ACCOUNT)
            // Bumped even with nothing to delete: a read for the account that left may still be on its way.
            dao.setEpoch(StoreEpochEntity(EPOCH_ROW, (dao.epoch() ?: 0L) + 1))
        }
    }

    override suspend fun prune() {
        database.withWriteTransaction { pruneLocked() }
    }

    /** [write] only if no clear has run since [epoch] was read; false when one has (nothing written) or [write] says so. */
    private suspend fun writeIfCurrent(
        epoch: StoreEpoch,
        write: suspend () -> Boolean,
    ): Boolean =
        database.withWriteTransaction {
            (dao.epoch() ?: 0L) == epoch.value && write()
        }

    /**
     * A trip's text from a booking: a newer one replaces it, except that a My trips row (no day's plan) keeps the plan a
     * booking's details brought, in the same language; in another language the old plan would be the wrong one.
     */
    private suspend fun keepTrip(trip: TripSnapshot) {
        val kept = dao.trip(OWNER_ACCOUNT, trip.slug)
        val itinerary = trip.itineraryJson ?: kept?.itineraryJson?.takeIf { kept.language == trip.language }
        dao.upsertTrip(
            TripSnapshotEntity(
                owner = OWNER_ACCOUNT,
                slug = trip.slug,
                title = trip.title ?: kept?.title?.takeIf { kept.language == trip.language },
                coverJson = trip.coverJson ?: kept?.coverJson,
                itineraryJson = itinerary,
                language = trip.language,
            ),
        )
    }

    private suspend fun pruneLocked() {
        val before = (today() - DatePeriod(days = pastRetentionDays)).toString()
        dao.pruneSummaries(before)
        dao.pruneDetails(before)
        dao.pruneOrphanTrips()
    }

    private fun today(): LocalDate = clock.now().toLocalDateTime(TRIPS_TIME_ZONE).date

    private fun BookingSummaryEntity.stored() = StoredBooking(ref, status, LocalDate.parse(lastDay), tripSlug, json)

    private companion object {
        const val FIRST_PAGE = 0

        /** The trips' calendar (openapi: dates are Cairo days), so "30 days after the trip" does not move with the phone. */
        val TRIPS_TIME_ZONE = TimeZone.of("Africa/Cairo")
    }
}

/** How long a booking is kept after its trip's last day (PLAN MO-M1: "past trips pruned after N days, default 30"). */
const val DEFAULT_PAST_RETENTION_DAYS = 30

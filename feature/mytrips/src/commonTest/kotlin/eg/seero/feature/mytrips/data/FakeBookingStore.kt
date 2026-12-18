package eg.seero.feature.mytrips.data

import eg.seero.core.database.BookingStore
import eg.seero.core.database.ListPage
import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredBooking
import eg.seero.core.database.StoredDetail
import eg.seero.core.database.StoredList
import eg.seero.core.database.TripSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.time.Instant

/**
 * [BookingStore] in memory, with the real one's epoch rule (a write after [clearAccount] is refused) and no pruning:
 * core:database's own tests cover Room and the pruning. [failing] makes every call throw, as a broken database would.
 */
internal class FakeBookingStore : BookingStore {
    val lists = mutableMapOf<String, StoredList>()
    val details = mutableMapOf<String, StoredDetail>()
    val trips = mutableMapOf<String, TripSnapshot>()
    var epochValue = 0L
    var failing = false
    var clears = 0
    val forgotten = mutableListOf<String>()

    override suspend fun epoch(): StoreEpoch = check { StoreEpoch(epochValue) }

    override suspend fun list(list: String): StoredList? = check { lists[list] }

    /** Bumped by every write that changes rows, as Room's invalidation would; a test that edits [lists] itself calls [changed]. */
    private val version = MutableStateFlow(0)

    fun changed() {
        version.value++
    }

    override fun observeRows(list: String): Flow<List<StoredBooking>> = version.map { lists[list]?.rows.orEmpty() }.distinctUntilChanged()

    /** Every multi-page save, page counts in order: what a list read whole kept at once. */
    val multiPageSaves = mutableListOf<Int>()

    override suspend fun saveListPages(
        list: String,
        pages: List<ListPage>,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean =
        check {
            if (epoch.value != epochValue) return@check false
            if (pages.size > 1) multiPageSaves += pages.size
            pages.forEach { page ->
                val kept = lists[list]
                lists[list] =
                    if (page.page == 0 || kept == null) {
                        StoredList(page.rows, page.etag, page.fetchedAt, page.totalItems, page.pages, page.language)
                    } else {
                        kept.copy(rows = kept.rows + page.rows, totalItems = page.totalItems, pages = page.pages)
                    }
            }
            trips.forEach { this.trips[it.slug] = it }
            changed()
            true
        }

    override suspend fun confirmList(
        list: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean =
        check {
            val kept = lists[list]
            if (epoch.value != epochValue || kept == null) return@check false
            lists[list] = kept.copy(fetchedAt = fetchedAt)
            true
        }

    override suspend fun detail(ref: String): StoredDetail? = check { details[ref] }

    override suspend fun summary(ref: String): StoredDetail? =
        check {
            lists.values.firstNotNullOfOrNull { list ->
                list.rows.firstOrNull { it.ref == ref }?.let { StoredDetail(it, null, list.fetchedAt, list.language) }
            }
        }

    override suspend fun saveDetail(
        detail: StoredDetail,
        trip: TripSnapshot?,
        epoch: StoreEpoch,
    ): Boolean =
        check {
            if (epoch.value != epochValue) return@check false
            details[detail.booking.ref] = detail
            // As the real store: the booking's My trips rows take the newer answer, in place.
            lists.keys.toList().forEach { key ->
                lists[key] =
                    lists.getValue(key).let { list ->
                        list.copy(
                            rows =
                                list.rows.map {
                                    if (it.ref ==
                                        detail.booking.ref
                                    ) {
                                        detail.booking
                                    } else {
                                        it
                                    }
                                },
                        )
                    }
            }
            trip?.let { trips[it.slug] = it }
            changed()
            true
        }

    override suspend fun confirmDetail(
        ref: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean =
        check {
            val kept = details[ref]
            if (epoch.value != epochValue || kept == null) return@check false
            details[ref] = kept.copy(fetchedAt = fetchedAt)
            true
        }

    override suspend fun forget(ref: String) =
        check {
            forgotten += ref
            details.remove(ref)
            lists.keys.toList().forEach { key ->
                lists[key] =
                    lists.getValue(key).let { list -> list.copy(rows = list.rows.filterNot { it.ref == ref }) }
            }
            changed()
            Unit
        }

    override suspend fun trip(slug: String): TripSnapshot? = check { trips[slug] }

    override suspend fun clearAccount() =
        check {
            clears++
            lists.clear()
            details.clear()
            trips.clear()
            epochValue++
            changed()
            Unit
        }

    override suspend fun prune() = check { }

    private inline fun <T> check(block: () -> T): T {
        if (failing) error("database not available")
        return block()
    }
}

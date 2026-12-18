package eg.seero.feature.mytrips.data

import co.touchlab.kermit.Logger
import eg.seero.core.database.BookingStore
import eg.seero.core.database.StoredBooking
import eg.seero.core.database.UPCOMING_LIST
import eg.seero.core.network.auth.SessionState
import eg.seero.core.network.decodeKept
import eg.seero.feature.mytrips.model.BookingStatus
import eg.seero.feature.mytrips.model.MyBookingDto
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * [UpcomingTrips] over the Upcoming rows kept on the phone ([BookingStore.observeRows], MO-M1), on the app's [scope].
 *
 * The rows are the one source: every read of Upcoming keeps them (My trips' visits and pulls, [TicketsAtLaunch] at launch,
 * on sign-in and on reconnect), a cancel writes the cancelled booking into its row at once (feature:booking's
 * `saveDetail`), and a sign-out clears them. So the count follows each of those without being told, offline too.
 * [refresh] asks for one more read ([requestPass]); the date is looked at again then, and at each Cairo midnight
 * ([dayChanges]), so a trip whose day has passed leaves the count before the next read says so.
 */
internal class UpcomingTripsCounter(
    private val repository: MyTripsRepository,
    store: BookingStore,
    private val requestPass: () -> Unit,
    scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    dayChanges: Flow<Unit> = cairoMidnights(clock),
) : UpcomingTrips {
    private val today = MutableStateFlow(clock.todayIn(CAIRO))

    override val count: StateFlow<Int?> =
        combine(repository.session, store.observeRows(UPCOMING_LIST), today) { session, rows, today ->
            // Kept rows are the signed-in account's (the store is cleared on sign-out); nobody signed in, no badge.
            if (session is SessionState.SignedIn) rows.count { it.isTripAhead(today) } else null
        }.catch { failed ->
            // A broken database is no reason to fail the bar: no badge, as when nothing is known.
            Logger.withTag(LOG_TAG).w(failed) { "The bookings kept on the phone could not be counted" }
            emit(null)
        }.stateIn(scope, SharingStarted.Eagerly, initialValue = null)

    init {
        scope.launch { dayChanges.collect { lookAtTheDate() } }
    }

    override fun refresh() {
        lookAtTheDate()
        requestPass()
    }

    private fun lookAtTheDate() {
        today.value = clock.todayIn(CAIRO)
    }

    private companion object {
        const val LOG_TAG = "UpcomingTrips"
    }
}

/** The trips' calendar: openapi dates are Cairo days, and `listMyBookings` splits Upcoming from Past on it. */
private val CAIRO = TimeZone.of("Africa/Cairo")

/**
 * A booked trip still ahead: CONFIRMED (not a hold, a payment under way, nor cancelled, which is also what a called-off
 * date makes of it) and dated [today] or later. The departure's date, not the store's last day: a trip of several days
 * that has started is in Past, as `listMyBookings` puts it. A row that no longer decodes counts for nothing.
 */
private fun StoredBooking.isTripAhead(today: LocalDate): Boolean {
    if (BookingStatus.of(status) != BookingStatus.Confirmed) return false
    val wire = decodeKept<MyBookingDto>(json)?.date ?: return false
    val date =
        try {
            LocalDate.parse(wire)
        } catch (_: IllegalArgumentException) {
            return false
        }
    return date >= today
}

/** Emits at each Cairo midnight, for as long as it is collected. */
private fun cairoMidnights(clock: Clock): Flow<Unit> =
    flow {
        while (true) {
            val tomorrow = clock.todayIn(CAIRO).plus(DatePeriod(days = 1))
            // Never a busy loop, even with a clock that does not move.
            delay((tomorrow.atStartOfDayIn(CAIRO) - clock.now()).coerceAtLeast(MIN_WAIT))
            emit(Unit)
        }
    }

private val MIN_WAIT = 1.seconds

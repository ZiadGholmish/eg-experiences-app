package eg.seero.feature.mytrips.data

import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.mytrips.di.UpcomingTicketsSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * [UpcomingTicketsSync]: whenever someone is signed in and the phone is online (at launch once the sign-in is read, on
 * every later sign-in, and when the connection comes back, MO-M3 / MO-M2 review #8), Upcoming is read through
 * [repository] (kept on the phone as My trips keeps it, so a booking cancelled elsewhere drops its code in that write),
 * its codes due are handed to [tickets] and its covers to [photos]. A read that fails does nothing more; the next
 * reconnect or My trips visit tries again.
 *
 * Never waits on a pass while the session moves on (MO-M2 review R2-1): the read runs under `collectLatest`, so a
 * sign-out cancels it and the next sign-in starts its own; the codes are handed off ([UpcomingTickets.refresh]), not
 * waited for, and the prefetcher keeps one pending pass for the next account behind the last one's.
 *
 * [requestPass] asks for one more pass now (MV-M15: the app came to the front, a booking was just paid), so the My trips
 * tab's badge, which follows the rows kept on the phone, catches up. One reader of Upcoming outside My trips: the
 * repository's 304 flag ([MyTripsRepository.upcomingUnchanged]) is read right after this class's own read.
 */
internal class TicketsAtLaunch(
    private val repository: MyTripsRepository,
    private val tickets: UpcomingTickets,
    private val connectivity: Connectivity = Connectivity.AlwaysOnline,
    private val photos: TripPhotos = TripPhotos.None,
) : UpcomingTicketsSync {
    /** Each [requestPass] bumps it: a new value is a new pass (the one under way, if any, gives way to it). */
    private val requests = MutableStateFlow(0)

    /** One more pass now, if someone is signed in and the phone is online; otherwise the next sign-in or reconnect's. */
    fun requestPass() {
        requests.update { it + 1 }
    }

    override fun start(scope: CoroutineScope) {
        scope.launch {
            // The state stays Unknown until the secure store is read.
            repository.loadSession()
            combine(repository.session, connectivity.online, requests) { session, online, request ->
                Pass(due = session is SessionState.SignedIn && online, request = request)
            }.distinctUntilChanged()
                // Not filtered before collectLatest: a `false` (signed out, offline) must cancel the read under way.
                .collectLatest { (due, _) ->
                    if (!due) return@collectLatest
                    val upcoming = repository.allBookings(BookingList.Upcoming)
                    if (upcoming is AppResult.Success) {
                        tickets.refresh(upcoming.data, force = !repository.upcomingUnchanged)
                        photos.keep(upcoming.data)
                    }
                }
        }
    }
}

/** Whether a pass is due, and which [TicketsAtLaunch.requestPass] asked for it (a new one starts a pass again). */
private data class Pass(
    val due: Boolean,
    val request: Int,
)

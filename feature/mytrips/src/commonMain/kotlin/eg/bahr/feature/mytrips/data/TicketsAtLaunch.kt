package eg.bahr.feature.mytrips.data

import eg.bahr.core.common.network.Connectivity
import eg.bahr.core.common.result.AppResult
import eg.bahr.core.network.auth.SessionState
import eg.bahr.feature.mytrips.di.UpcomingTicketsSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
 */
internal class TicketsAtLaunch(
    private val repository: MyTripsRepository,
    private val tickets: UpcomingTickets,
    private val connectivity: Connectivity = Connectivity.AlwaysOnline,
    private val photos: TripPhotos = TripPhotos.None,
) : UpcomingTicketsSync {
    override fun start(scope: CoroutineScope) {
        scope.launch {
            // The state stays Unknown until the secure store is read.
            repository.loadSession()
            combine(repository.session, connectivity.online) { session, online -> session is SessionState.SignedIn && online }
                .distinctUntilChanged()
                // Not filtered before collectLatest: a `false` (signed out, offline) must cancel the read under way.
                .collectLatest { due ->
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

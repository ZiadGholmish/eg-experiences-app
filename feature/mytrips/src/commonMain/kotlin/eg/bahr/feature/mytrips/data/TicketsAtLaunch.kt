package eg.bahr.feature.mytrips.data

import eg.bahr.core.common.result.AppResult
import eg.bahr.core.network.auth.AuthSession
import eg.bahr.core.network.auth.SessionState
import eg.bahr.feature.mytrips.di.UpcomingTicketsSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * [UpcomingTicketsSync]: at launch once the sign-in is read, and on every later sign-in, Upcoming is read through
 * [repository] (kept on the phone as My trips keeps it, so a booking cancelled elsewhere drops its code in that write)
 * and its codes due fetched by [tickets]. A read that fails (no signal at launch) does nothing more.
 */
internal class TicketsAtLaunch(
    private val session: AuthSession,
    private val repository: MyTripsRepository,
    private val tickets: TicketPrefetcher,
) : UpcomingTicketsSync {
    override fun start(scope: CoroutineScope) {
        scope.launch {
            // The state stays Unknown until the secure store is read.
            session.load()
            session.state
                .map { it is SessionState.SignedIn }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    val upcoming = repository.allBookings(BookingList.Upcoming)
                    if (upcoming is AppResult.Success) tickets.prefetch(upcoming.data, force = !repository.upcomingUnchanged)
                }
        }
    }
}

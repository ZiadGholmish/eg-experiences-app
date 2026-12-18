package eg.seero.feature.mytrips.di

import kotlinx.coroutines.CoroutineScope

/**
 * Fetches the boarding codes of the week ahead when the app starts with someone signed in, and again on each sign-in
 * (MO-M2), so the QR is on the phone before the traveller ever opens My trips: Upcoming is read (a 304 when nothing
 * changed), then the codes due. Started once by `:composeApp` at launch, for the life of the process; with no signal it
 * fails quietly and the next My trips refresh tries again.
 */
fun interface UpcomingTicketsSync {
    fun start(scope: CoroutineScope)
}

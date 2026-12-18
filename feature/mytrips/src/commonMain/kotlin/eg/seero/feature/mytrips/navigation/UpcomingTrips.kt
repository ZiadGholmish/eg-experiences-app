package eg.seero.feature.mytrips.navigation

import kotlinx.coroutines.flow.StateFlow

/**
 * The My trips tab's badge (MV-M15, user 2026-11-18): how many of the traveller's booked trips are still ahead, for
 * :composeApp to hand both bottom bars (Android's Compose bar, iOS's native one) and to call from the platform's entry
 * points. One per app (Koin), like Alerts' `UnreadAlerts`.
 *
 * Counted from what My trips itself keeps on the phone (Upcoming, MO-M1), so it works offline and never needs an endpoint
 * of its own: CONFIRMED bookings dated today or later on the Cairo calendar, as My trips splits Upcoming from Past. Holds
 * and payments under way are not trips booked yet; a cancelled booking (by the traveller, or its date called off) is not
 * a trip any more. Signed out, My trips lists no bookings, so there is nothing to count.
 */
interface UpcomingTrips {
    /** The trips ahead, 0 for none; null while nobody is signed in (no badge either way). */
    val count: StateFlow<Int?>

    /**
     * Read Upcoming again (the app came to the front, a booking was just paid or a push arrived) and look at the date
     * again (a trip whose day is over leaves the count). Quiet with no signal: the kept rows keep counting.
     */
    fun refresh()
}

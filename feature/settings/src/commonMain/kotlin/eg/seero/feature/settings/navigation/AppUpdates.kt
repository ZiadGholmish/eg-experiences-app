package eg.seero.feature.settings.navigation

import kotlinx.coroutines.flow.StateFlow

/**
 * The app update (MU-M1, PLAN MU): for :composeApp to lay the forced update over every tab (and host and guide mode,
 * which open in the tabs' stacks), hide the bars under it, and ask the server on launch and resume. One per app (Koin),
 * like My trips' `UpcomingTrips`.
 */
interface AppUpdates {
    /**
     * This build is below the server's minimum (a 426 on any call, or `getAppConfig`): only the update screen shows, but
     * for My trips' offline tickets ([UpdateRequiredSlot]'s "My tickets").
     */
    val blocked: StateFlow<Boolean>

    /** Ask the server's versions again: at launch and each time the app comes to the front; at most hourly unless blocked. */
    fun check()
}

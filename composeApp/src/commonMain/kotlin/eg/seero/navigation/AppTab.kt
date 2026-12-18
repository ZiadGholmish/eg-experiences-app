package eg.seero.navigation

import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.nav_item_unread
import eg.seero.core.localization.generated.resources.nav_item_upcoming
import eg.seero.core.localization.generated.resources.tab_home
import eg.seero.core.localization.generated.resources.tab_hosts
import eg.seero.core.localization.generated.resources.tab_map
import eg.seero.core.localization.generated.resources.tab_my_trips
import eg.seero.core.localization.generated.resources.tab_profile
import org.jetbrains.compose.resources.StringResource

/**
 * The bottom bar's tabs, in reading order: the bar is a row, so in Arabic Home sits at the right without
 * anyone reversing the list. Each tab is its own back stack with its own root.
 *
 * M3-M0b (user, 2026-10-14; handoff §1, option 1b): Home (feature:home) · Map (feature:map) · My trips
 * (feature:mytrips) · Alerts (feature:notifications) · Profile (feature:settings, which was the Settings
 * tab). The Search tab went: search opens full screen from Home's search field and the Map header, in
 * that tab's own stack. M3-M6a (user, 2026-10-23): the Alerts tab went too; its page is pushed from a bell
 * in Home's top bar, so the bar is Home · Map · My trips · Profile. MV-M1 (user, 2026-11-12): the hosts directory
 * gets its own tab, after Map: Home · Map · Hosts · My trips · Profile (the browsing tabs first, then the user's own).
 * Android draws the bar in Compose
 * ([AppTabs]); iOS keeps its native SwiftUI `TabView` (user decision 2026-10-14), fed from here.
 *
 * Public because Swift names the tabs: it asks for one Compose root per tab (`TabViewController(tab:)`).
 */
enum class AppTab {
    Home,
    Map,
    Hosts,
    MyTrips,
    Profile,
}

/** The tab's label, from core:localization. */
internal val AppTab.title: StringResource
    get() =
        when (this) {
            AppTab.Home -> Res.string.tab_home
            AppTab.Map -> Res.string.tab_map
            AppTab.Hosts -> Res.string.tab_hosts
            AppTab.MyTrips -> Res.string.tab_my_trips
            AppTab.Profile -> Res.string.tab_profile
        }

/** The bar's icon (Solar, bold when selected; Dec 2026, replacing the handoff's Material Symbols `NAVDEF`). */
internal val AppTab.icon: SeeroIcons
    get() =
        when (this) {
            AppTab.Home -> SeeroIcons.TabHome
            AppTab.Map -> SeeroIcons.TabMap
            AppTab.Hosts -> SeeroIcons.TabHosts
            AppTab.MyTrips -> SeeroIcons.TabMyTrips
            AppTab.Profile -> SeeroIcons.TabProfile
        }

/**
 * The count on [this] tab's item, for both bars: My trips' booked trips still ahead (MV-M15, feature:mytrips'
 * `UpcomingTrips`, [upcomingTrips]); none on the other tabs (the unread count moved with Alerts to Home's bell, M3-M6a).
 * Null or 0 draws no badge.
 */
internal fun AppTab.badgeCount(upcomingTrips: Int?): Int? = if (this == AppTab.MyTrips) upcomingTrips else null

/** How a screen reader says [this] tab's count with its name: "My trips, 2 upcoming" (MV-M15). */
internal val AppTab.badgeSpoken: StringResource
    get() = if (this == AppTab.MyTrips) Res.string.nav_item_upcoming else Res.string.nav_item_unread

/** For tests and UI automation: the bar's item for [this] tab. */
internal val AppTab.testTag: String get() = "tab_${name.lowercase()}"

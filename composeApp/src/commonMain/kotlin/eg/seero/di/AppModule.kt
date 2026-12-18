package eg.seero.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import coil3.ImageLoader
import eg.seero.core.catalog.di.catalogModule
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.push.PushChannel
import eg.seero.core.database.BookingStore
import eg.seero.core.database.di.databaseModule
import eg.seero.core.datastore.ActiveHoldStore
import eg.seero.core.datastore.AppSettingsStore
import eg.seero.core.datastore.createPreferencesDataStore
import eg.seero.core.datastore.di.dataStoreModule
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.LanguageTagProvider
import eg.seero.core.network.auth.AccountLocaleSync
import eg.seero.core.network.di.networkModule
import eg.seero.core.network.install.InstallRegistrar
import eg.seero.deeplink.BookingLinkResolver
import eg.seero.deeplink.DeepLinkParser
import eg.seero.deeplink.platformWebPageOpener
import eg.seero.feature.auth.di.AuthConfig
import eg.seero.feature.auth.di.authModule
import eg.seero.feature.booking.di.BookingSessionCleanup
import eg.seero.feature.booking.di.bookingModule
import eg.seero.feature.guide.di.GuideSessionCleanup
import eg.seero.feature.guide.di.guideModule
import eg.seero.feature.home.di.homeModule
import eg.seero.feature.host.di.hostModule
import eg.seero.feature.hostworkspace.di.hostWorkspaceModule
import eg.seero.feature.map.di.mapModule
import eg.seero.feature.mytrips.di.UpcomingTicketsSync
import eg.seero.feature.mytrips.di.myTripsModule
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import eg.seero.feature.notifications.di.notificationsModule
import eg.seero.feature.notifications.navigation.UnreadAlerts
import eg.seero.feature.reviews.di.reviewsModule
import eg.seero.feature.search.di.searchModule
import eg.seero.feature.settings.di.settingsModule
import eg.seero.feature.settings.navigation.AppUpdates
import eg.seero.feature.tripdetails.di.tripDetailsModule
import eg.seero.feature.triplisting.di.tripListingModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.core.Koin
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.module

/**
 * Where share links point, per environment: the host, and whether plain http is accepted (the local
 * flavor only, whose api serves its share page over http). [webPort] (MDL-M2) is the port the web pages are served on
 * when it is not the scheme's default (the local api's 8084), for the pages the app hands to the browser.
 */
data class AppLinkConfig(
    val host: String,
    val allowsHttp: Boolean,
    val webPort: Int? = null,
)

/**
 * Bindings only the app module can make: the API base URL and the share-link host live in the build
 * config, and the preferences file path is platform-specific. [api] carries the build's store version (MU-M1: sent
 * with every call, compared with the server's minimum and newest).
 */
fun appModule(
    api: ApiConfig,
    appLinks: AppLinkConfig,
    auth: AuthConfig,
    preferencesPath: () -> String,
    imageCachePath: () -> String,
) = module {
    single { api }
    // Sign-in client ids and whether fake sign-in is allowed (M3-M0), from the build config.
    single { auth }
    single { DeepLinkParser(host = appLinks.host, allowsHttp = appLinks.allowsHttp, webPort = appLinks.webPort) }
    // Where a booking link opens (MDL-M2): the phone's kept bookings (My trips) and its own hold, never the network.
    single {
        val bookings: BookingStore = get()
        val holds: ActiveHoldStore = get()
        BookingLinkResolver(
            isKept = { ref -> bookings.detail(ref) != null || bookings.summary(ref) != null },
            heldRef = { holds.hold.first()?.ref },
        )
    }
    single { platformWebPageOpener() }
    single<DataStore<Preferences>> { createPreferencesDataStore(preferencesPath) }

    // Every photo in the app (MO-M3): one Coil loader with a disk cache that keeps the booked trips' covers offline. The
    // platform's `PlatformContext` comes from its entry point (Android's `androidContext`, iOS's single instance).
    single<ImageLoader> { appImageLoader(get(), imageCachePath()) }

    // One per app: view models report transient errors here, App's SeeroErrorHost shows them.
    single { AppErrorController() }

    // The language every Compose root draws in (M4-M8): one value for Android's root and iOS's four.
    single {
        val settings: AppSettingsStore = get()
        AppLanguageState(
            stored = settings.language,
            store = settings::setLanguage,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    // Light, dark or the phone's (M3-M0b): one value for every Compose root and iOS's tab bar.
    single {
        AppAppearanceState(
            stored = get<AppSettingsStore>().appearance,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }

    /**
     * Reads the stored language on each request rather than caching it, so a
     * language switch changes the very next call's `Accept-Language`.
     *
     * `runBlocking` on a DataStore read is acceptable here and nowhere else:
     * it happens on Ktor's request pipeline, the value is already in memory
     * after the first read, and the alternative — a suspending header provider
     * — does not exist in Ktor's `defaultRequest`.
     */
    single<LanguageTagProvider> {
        val settings: AppSettingsStore = get()
        LanguageTagProvider {
            runBlocking { runCatching { settings.language.first() }.getOrDefault(AppLanguage.default) }.tag
        }
    }
}

/**
 * Every Koin module the app starts, in order. One list for [initKoin] and for the test that starts it
 * whole (M4-M7), so a type two modules both bind is caught before it reaches a device.
 */
fun appModules(
    api: ApiConfig,
    appLinks: AppLinkConfig,
    auth: AuthConfig,
    preferencesPath: () -> String,
    databasePath: () -> String,
    imageCachePath: () -> String,
): List<Module> =
    listOf(
        appModule(api, appLinks, auth, preferencesPath, imageCachePath),
        networkModule,
        dataStoreModule,
        // The traveller's bookings kept for offline use (MO-M1), opened on first use.
        databaseModule(databasePath),
        // Shared by Home and the trip lists (M4-M1c): one card cache, one waiting-list memory.
        catalogModule,
        homeModule,
        // The trip area (split from feature:trips, M3-M16).
        tripDetailsModule,
        tripListingModule,
        searchModule,
        hostModule,
        reviewsModule,
        bookingModule,
        mapModule,
        settingsModule,
        // Sign-in and the account, and the My trips tab (M3-M0).
        authModule,
        myTripsModule,
        notificationsModule,
        // Host mode (M5-M1): its own sign-in and client come from networkModule.
        hostWorkspaceModule,
        // Work as a trip guide (MG-M1).
        guideModule,
    )

fun initKoin(
    api: ApiConfig,
    appLinks: AppLinkConfig,
    auth: AuthConfig,
    preferencesPath: () -> String,
    databasePath: () -> String,
    imageCachePath: () -> String,
    appDeclaration: KoinAppDeclaration = {},
): KoinApplication =
    startKoin {
        appDeclaration()
        modules(appModules(api, appLinks, auth, preferencesPath, databasePath, imageCachePath))
    }.also { it.koin.useAppImageLoader() }

/**
 * After [initKoin] (M3-M5): reads the push permission once and starts this install's registration (`registerDevice`),
 * which runs for the life of the process on [scope]: now, on each sign-in and sign-out, and whenever the token changes.
 * Also starts the signed-in account's language following the app's (M3-M21), on the same scope, the bookings (MO-M1)
 * and boarding codes (M5-M4, MO-M2) kept for offline use and the guide profile kept in memory (MG-M1) being forgotten on
 * sign-out, and the week's codes being fetched
 * ahead at launch and on each sign-in (MO-M2).
 */
fun Koin.startInstallRegistration(scope: CoroutineScope) {
    get<BookingSessionCleanup>().start(scope)
    get<GuideSessionCleanup>().start(scope)
    get<UpcomingTicketsSync>().start(scope)
    getOrNull<PushChannel>()?.refresh()
    get<InstallRegistrar>().start(scope)
    // The store's own flow, not AppLanguageState's: that one starts at the default before the store is read, and an
    // English app would first tell its English account it is Arabic.
    get<AccountLocaleSync>().start(scope, get<AppSettingsStore>().language)
}

/**
 * The app came to the front (both platforms' entry points): the notification permission is read again (M3-M5), a
 * registration that did not land (an offline first launch) is tried again on [scope] (M3-M5 review #2), the bell's
 * unread count is read again (M3-M6, handoff §1: on app foreground), and so is My trips' badge (MV-M15). The server's
 * app versions are asked for (MU-M1: launch and resume, at most hourly unless the app is blocked); both platforms call
 * this on launch too, so it is also the launch check.
 */
fun Koin.onAppForeground(scope: CoroutineScope) {
    getOrNull<AppUpdates>()?.check()
    getOrNull<PushChannel>()?.refresh()
    getOrNull<InstallRegistrar>()?.onForeground(scope)
    getOrNull<UnreadAlerts>()?.refresh()
    getOrNull<UpcomingTrips>()?.refresh()
}

package eg.seero.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import eg.seero.core.catalog.data.TripCardCache
import eg.seero.core.catalog.data.TripListRepository
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.common.auth.DeviceIdRenewal
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.HostSessionStore
import eg.seero.core.common.auth.InstallSecretStore
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.datastore.ActiveHoldStore
import eg.seero.core.datastore.AppSettingsStore
import eg.seero.core.datastore.RecentSearchesStore
import eg.seero.core.datastore.WaitlistJoinsStore
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.LanguageTagProvider
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.HostHttpClient
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.install.InstallRegistrar
import eg.seero.core.network.version.UpgradeRequiredSignal
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.core.testing.runKoinGraphTest
import eg.seero.deeplink.BookingLinkResolver
import eg.seero.deeplink.DeepLinkParser
import eg.seero.deeplink.WebPageOpener
import eg.seero.feature.auth.di.AuthConfig
import eg.seero.feature.settings.navigation.AppUpdates
import io.ktor.client.HttpClient
import org.koin.core.Koin
import org.koin.core.error.DefinitionOverrideException
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * The app's whole Koin graph, [appModules] as [initKoin] starts it (M4-M7, M4-M1c round 2 #2). The
 * feature modules' own graph tests start each feature alone; only here do they meet, so only here is a
 * type that two of them both bind caught. Overrides are refused ([runKoinGraphTest]), so such a type
 * fails the load instead of one binding silently replacing the other.
 *
 * Nothing is stubbed: the real HTTP client is built but never called, and the preferences file is
 * never read (DataStore opens it on the first read). The platform entry points add only what common
 * code cannot bind: Android its `androidContext`, iOS the map's native views.
 *
 * The view models and repositories behind each feature are `internal` to it, so they are resolved by
 * the features' own graph tests (`HomeKoinGraphTest`, `TripsKoinGraphTest`); this test resolves what
 * the app module and the core modules bind, which every feature's bindings stand on.
 */
class AppKoinGraphTest {
    private fun modules() =
        appModules(
            api = ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false, appVersion = "1.4.0"),
            appLinks = AppLinkConfig(host = "seero.eg", allowsHttp = false),
            auth = AuthConfig(googleServerClientId = "", allowFakeSignIn = false),
            // Never opened: nothing here reads the store.
            preferencesPath = { "app-koin-graph-test.preferences_pb" },
            // Never opened either: the database is opened on first use, and nothing here uses it.
            databasePath = { "app-koin-graph-test.db" },
            // Never opened: the loader is built on the first image.
            imageCachePath = { "app-koin-graph-test-images" },
        )

    @Test
    fun `the full module list loads with no type bound twice - and its shared bindings resolve`() =
        runKoinGraphTest(modules()) { koin ->
            koin.resolvesAppBindings()
            assertSame(koin.get<TripCardCache>(), koin.get<TripCardCache>(), "one card cache for Home and the trip page")
            assertSame(koin.get<WaitlistMemory>(), koin.get<WaitlistMemory>(), "one waiting-list memory for every list")
            assertSame(koin.get<AuthSession>(), koin.get<AuthSession>(), "one sign-in for every request and screen (M3-M0)")
            assertSame(koin.get<InstallRegistrar>(), koin.get<InstallRegistrar>(), "one registration of the install at a time (M3-M5)")
            assertSame<Any>(koin.get<DeviceIdSource>(), koin.get<DeviceIdRenewal>(), "the id renewed is the id sent (M3-M5)")
            koin.get<InstallSecretStore>()
            koin.get<HttpClient>().close()
            // Host mode (M5-M1): its own session and client beside the traveller's, never the same objects.
            assertNotSame<Any>(koin.get<AuthSession>(), koin.get<HostSession>(), "host mode has its own sign-in")
            assertNotSame(koin.get<HttpClient>(), koin.get<HostHttpClient>().client, "host mode has its own client")
            koin.get<HostSessionStore>()
            koin.get<HostHttpClient>().client.close()
            // MU-M1: one refusal signal for both clients, and one app-level update state.
            assertSame(koin.get<UpgradeRequiredSignal>(), koin.get<UpgradeRequiredSignal>(), "one 426 signal for every client")
            assertSame(koin.get<AppUpdates>(), koin.get<AppUpdates>(), "one update state for every Compose root")
        }

    /** Proves the check above can fail: one more binding of a type the graph already has. */
    @Test
    fun `a type bound twice fails the load`() {
        assertFailsWith<DefinitionOverrideException> {
            runKoinGraphTest(modules() + module { single { TripCardCache() } }) {}
        }
    }

    private fun Koin.resolvesAppBindings() {
        get<ApiConfig>()
        get<DeepLinkParser>()
        // MDL-M2: a booking link's lookup and the browser it falls back to (constructed only).
        get<BookingLinkResolver>()
        get<WebPageOpener>()
        get<DataStore<Preferences>>()
        get<AppErrorController>()
        get<LanguageTagProvider>()
        get<AppSettingsStore>()
        get<ActiveHoldStore>()
        get<RecentSearchesStore>()
        get<WaitlistJoinsStore>()
        get<TripListRepository>()
        // The sign-in (M3-M0): constructed only; nothing reads the secure store here.
        get<AuthConfig>()
        get<SessionStore>()
        get<DeviceIdSource>()
        get<AuthSession>()
    }
}

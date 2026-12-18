package eg.seero.feature.host.di

import eg.seero.core.catalog.di.catalogModule
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.datastore.WaitlistJoinsStore
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.EMPTY_TRIP_PAGE_JSON
import eg.seero.core.testing.FakeSessionStore
import eg.seero.core.testing.FakeWaitlistJoinsStore
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.core.testing.jsonMockEngine
import eg.seero.core.testing.runKoinGraphTest
import eg.seero.feature.host.data.HostRepository
import eg.seero.feature.host.presentation.HostProfileViewModel
import eg.seero.feature.host.presentation.HostsViewModel
import io.ktor.client.HttpClient
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test

/**
 * The Koin graph a host's page runs on: `catalogModule` + `hostModule`,
 * with only what the app module and core:network / core:datastore provide stubbed (the HTTP client on a MockEngine,
 * the stores). A missing or duplicated binding fails here instead of at app start or on navigation (M4-M1c review #1;
 * split from feature:trips' graph test, M3-M16).
 */
class HostKoinGraphTest {
    /** The graph on a fresh Koin application, closed after (core:testing's [runKoinGraphTest]). */
    private fun withGraph(test: suspend (Koin) -> Unit) =
        runKoinGraphTest(
            listOf(
                catalogModule,
                hostModule,
                module {
                    single<HttpClient> {
                        apiHttpClient(jsonMockEngine { EMPTY_TRIP_PAGE_JSON }, ApiConfig(TEST_BASE_URL, isDebug = false)) { "en" }
                    }
                    single<WaitlistJoinsStore> { FakeWaitlistJoinsStore() }
                    // The app module's error outlet, which core:catalog's heart store reports to (MP-M1).
                    single { AppErrorController() }
                    // core:network's sign-in, signed out: the heart store follows it (MP-M1).
                    single { AuthSession(FakeSessionStore()) }
                },
            ),
            test,
        )

    @Test
    fun `every host page binding resolves`() =
        withGraph { koin ->
            koin.get<HostRepository>()
            koin.get<HostProfileViewModel> { parametersOf("red-sea-days", "Red Sea Days", null) }
            // MV-M1: the hosts directory, bare (the tab) and with search's text and an order.
            koin.get<HostsViewModel> { parametersOf(null, null) }
            koin.get<HostsViewModel> { parametersOf("hoda", "most_trips") }
        }
}

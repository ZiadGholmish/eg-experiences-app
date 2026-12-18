package eg.seero.feature.search.di

import eg.seero.core.catalog.di.catalogModule
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.datastore.RecentSearchesStore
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
import eg.seero.feature.search.data.FakeRecentSearchesStore
import eg.seero.feature.search.data.LastSearch
import eg.seero.feature.search.presentation.SearchTripsViewModel
import io.ktor.client.HttpClient
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertSame

/**
 * The Koin graph search runs on: `catalogModule` + `searchModule`,
 * with only what the app module and core:network / core:datastore provide stubbed (the HTTP client on a MockEngine,
 * the stores). A missing or duplicated binding fails here instead of at app start or on navigation (M4-M1c review #1;
 * split from feature:trips' graph test, M3-M16).
 */
class SearchKoinGraphTest {
    /** The graph on a fresh Koin application, closed after (core:testing's [runKoinGraphTest]). */
    private fun withGraph(test: suspend (Koin) -> Unit) =
        runKoinGraphTest(
            listOf(
                catalogModule,
                searchModule,
                module {
                    single<HttpClient> {
                        apiHttpClient(jsonMockEngine { EMPTY_TRIP_PAGE_JSON }, ApiConfig(TEST_BASE_URL, isDebug = false)) { "en" }
                    }
                    single<WaitlistJoinsStore> { FakeWaitlistJoinsStore() }
                    // The app module's error outlet, which core:catalog's heart store reports to (MP-M1).
                    single { AppErrorController() }
                    // core:network's sign-in, signed out: the heart store follows it (MP-M1).
                    single { AuthSession(FakeSessionStore()) }
                    single<RecentSearchesStore> { FakeRecentSearchesStore() }
                },
            ),
            test,
        )

    @Test
    fun `every search binding resolves - and the last search is one for the app`() =
        withGraph { koin ->
            koin.get<SearchTripsViewModel>()
            // A search link's text (MDL-M2), and none, as the screen asks for them.
            koin.get<SearchTripsViewModel> { parametersOf("lake birds") }
            koin.get<SearchTripsViewModel> { parametersOf(null) }
            assertSame(koin.get<LastSearch>(), koin.get<LastSearch>())
        }
}

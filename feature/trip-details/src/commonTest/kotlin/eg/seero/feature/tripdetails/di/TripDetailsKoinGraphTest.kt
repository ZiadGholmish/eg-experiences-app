package eg.seero.feature.tripdetails.di

import eg.seero.core.catalog.data.TripCardCache
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.catalog.di.catalogModule
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.datastore.WaitlistJoinsStore
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.EMPTY_TRIP_PAGE_JSON
import eg.seero.core.testing.FakeWaitlistJoinsStore
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.core.testing.jsonMockEngine
import eg.seero.core.testing.runKoinGraphTest
import eg.seero.feature.tripdetails.data.TripDetailRepository
import eg.seero.feature.tripdetails.data.TripFixtures.trip
import eg.seero.feature.tripdetails.presentation.TripDetailViewModel
import eg.seero.feature.tripdetails.presentation.TripLink
import io.ktor.client.HttpClient
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * The Koin graph the trip page runs on: `catalogModule` + `tripDetailsModule`,
 * with only what the app module and core:network / core:datastore provide stubbed (the HTTP client on a MockEngine,
 * the stores). A missing or duplicated binding fails here instead of at app start or on navigation (M4-M1c review #1;
 * split from feature:trips' graph test, M3-M16).
 */
class TripDetailsKoinGraphTest {
    /** The graph on a fresh Koin application, closed after (core:testing's [runKoinGraphTest]). */
    private fun withGraph(test: suspend (Koin) -> Unit) =
        runKoinGraphTest(
            listOf(
                catalogModule,
                tripDetailsModule,
                module {
                    single<HttpClient> {
                        apiHttpClient(jsonMockEngine { EMPTY_TRIP_PAGE_JSON }, ApiConfig(TEST_BASE_URL, isDebug = false)) { "en" }
                    }
                    single<WaitlistJoinsStore> { FakeWaitlistJoinsStore() }
                    // The app module's error outlet, which core:catalog's heart store reports to (MP-M1).
                    single { AppErrorController() }
                    // core:network's sign-in (the waiting-list email prefill, M3-M5), signed out.
                    single {
                        AuthSession(
                            object : SessionStore {
                                override suspend fun read(): StoredSession? = null

                                override suspend fun write(session: StoredSession?) = Unit
                            },
                        )
                    }
                },
            ),
            test,
        )

    @Test
    fun `every trip page binding resolves - and the shared catalog singles are single`() =
        withGraph { koin ->
            koin.get<TripDetailRepository>()
            koin.get<TripDetailViewModel> { parametersOf("burullus-dawn", TripLink()) }
            assertSame(koin.get<TripCardCache>(), koin.get<TripCardCache>())
            assertSame(koin.get<WaitlistMemory>(), koin.get<WaitlistMemory>())
        }

    @Test
    fun `a card Home put in the app's one card cache is the trip page's cached card`() =
        withGraph { koin ->
            val repository = koin.get<TripDetailRepository>()
            val card = trip(1, title = "Dawn on Lake Burullus")
            assertNull(repository.cachedCard(card.slug))

            // What feature:home's repository does with a row's cards, through the same single.
            koin.get<TripCardCache>().remember(listOf(card))

            assertEquals(card, repository.cachedCard(card.slug))
        }
}

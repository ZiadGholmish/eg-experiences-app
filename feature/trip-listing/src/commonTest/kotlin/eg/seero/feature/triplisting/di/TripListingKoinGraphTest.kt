package eg.seero.feature.triplisting.di

import eg.seero.core.catalog.data.TripHearts
import eg.seero.core.catalog.data.TripLikeStore
import eg.seero.core.catalog.data.TripListRepository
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
import eg.seero.feature.triplisting.data.TripListingRepository
import eg.seero.feature.triplisting.presentation.CategoryTripsViewModel
import eg.seero.feature.triplisting.presentation.CollectionViewModel
import eg.seero.feature.triplisting.presentation.LikedTripsViewModel
import eg.seero.feature.triplisting.presentation.SectionTripsViewModel
import io.ktor.client.HttpClient
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test

/**
 * The Koin graph the category page and "See all" run on: `catalogModule` + `tripListingModule`,
 * with only what the app module and core:network / core:datastore provide stubbed (the HTTP client on a MockEngine,
 * the stores). A missing or duplicated binding fails here instead of at app start or on navigation (M4-M1c review #1;
 * split from feature:trips' graph test, M3-M16).
 */
class TripListingKoinGraphTest {
    /** The graph on a fresh Koin application, closed after (core:testing's [runKoinGraphTest]). */
    private fun withGraph(test: suspend (Koin) -> Unit) =
        runKoinGraphTest(
            listOf(
                catalogModule,
                tripListingModule,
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
    fun `every trip list binding resolves`() =
        withGraph { koin ->
            koin.get<TripListingRepository>()
            koin.get<TripListRepository>()
            koin.get<CategoryTripsViewModel> { parametersOf("birds", null) }
            koin.get<SectionTripsViewModel> { parametersOf("s-1", "Featured") }
            koin.get<CollectionViewModel> { parametersOf("all-in-trips", null) }
            koin.get<LikedTripsViewModel>()
            // One heart store for the app, the card cache's too (MP-M1).
            check(koin.get<TripHearts>() === koin.get<TripLikeStore>())
        }
}

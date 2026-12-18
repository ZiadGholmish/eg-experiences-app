package eg.seero.feature.booking.di

import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.database.BookingStore
import eg.seero.core.database.TicketCodeStore
import eg.seero.core.datastore.ActiveHoldStore
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.runKoinGraphTest
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingStore
import eg.seero.feature.booking.data.MemoryTicketCodes
import eg.seero.feature.booking.presentation.BookingViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test

/**
 * The booking page's Koin binding (MPC-M1): almost every trip reaches it without a link's promo code, so the third route
 * argument is null far more often than not, and that must resolve as well as a code does.
 */
class BookingKoinGraphTest {
    @Test
    fun `the booking page resolves with and without a promo code`() =
        runKoinGraphTest(
            listOf(
                bookingModule,
                module {
                    single { AuthSession(NoSessionStore) }
                    single<TicketCodeStore> { MemoryTicketCodes() }
                    single<BookingStore> { FakeBookingStore() }
                    single<ActiveHoldStore> { FakeActiveHoldStore() }
                    // The page's first reads get a 404 here; only the construction is under test.
                    single { HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }) }
                },
            ),
        ) { koin ->
            koin.get<BookingViewModel> { parametersOf(SLUG, DEPARTURE_ID, null) }
            koin.get<BookingViewModel> { parametersOf(SLUG, DEPARTURE_ID, "SUMMER25") }
        }
}

private const val SLUG = "burullus-sunset-boat"
private const val DEPARTURE_ID = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e"

private object NoSessionStore : SessionStore {
    override suspend fun read(): StoredSession? = null

    override suspend fun write(session: StoredSession?) = Unit
}

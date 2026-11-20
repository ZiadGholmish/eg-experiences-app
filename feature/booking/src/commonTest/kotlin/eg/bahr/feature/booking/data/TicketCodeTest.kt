package eg.bahr.feature.booking.data

import eg.bahr.core.common.auth.AuthTokens
import eg.bahr.core.common.auth.SessionStore
import eg.bahr.core.common.auth.StoredSession
import eg.bahr.core.common.result.AppError
import eg.bahr.core.common.result.AppResult
import eg.bahr.core.datastore.StoredTicketCode
import eg.bahr.core.datastore.TicketCodeStore
import eg.bahr.core.network.ApiConfig
import eg.bahr.core.network.ApiErrorCodes
import eg.bahr.core.network.apiHttpClient
import eg.bahr.core.network.auth.AuthSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * `getBookingTicket` (M5-M4) through the app's real client on a MockEngine, answered with the contract's examples, and
 * what [DefaultBookingRepository] keeps of it for the bus with no signal.
 */
class TicketCodeTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val store = MemoryTicketCodes()

    /** The departure's day (the example's 2026-11-21, Cairo) at noon: the code is still good. */
    private val sameDay = FixedClock(Instant.parse("2026-11-21T10:00:00Z"))

    private fun repository(
        answer: () -> Pair<String, HttpStatusCode>?,
        signedIn: Boolean = true,
        clock: Clock = sameDay,
    ): DefaultBookingRepository {
        val engine =
            MockEngine { request ->
                requests += request
                val (body, status) = answer() ?: throw IOException("no signal")
                respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        val client = apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }
        return DefaultBookingRepository(
            BookingApiService(client),
            AuthSession(if (signedIn) SignedIn else SignedOut),
            store,
            FakeBookingStore(),
            clock = clock,
        )
    }

    @Test
    fun `reads the contract's example and keeps it`() =
        runTest {
            val result = repository({ TICKET to HttpStatusCode.OK }).ticket(REF)

            val sent = requests.single()
            assertEquals(HttpMethod.Get, sent.method)
            assertEquals("/api/v1/bookings/$REF/ticket", sent.url.encodedPath)
            assertEquals(BookingFixtures.ticketCode(), (result as AppResult.Success).data)
            assertEquals(STORED, store.codes[REF])
        }

    @Test
    fun `no code for the booking - 409 - is the contract's code and forgets the kept one`() =
        runTest {
            store.codes[REF] = STORED

            val result = repository({ NOT_AVAILABLE to HttpStatusCode.Conflict }).ticket(REF)

            val error = assertIs<AppError.Api>((result as AppResult.Failure).error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals("TICKET_NOT_AVAILABLE", error.reason)
            assertNull(store.codes[REF])
        }

    @Test
    fun `not found forgets the kept code too`() =
        runTest {
            store.codes[REF] = STORED

            repository({ NOT_FOUND to HttpStatusCode.NotFound }).ticket(REF)

            assertNull(store.codes[REF])
        }

    @Test
    fun `no signal keeps the kept code and it is served while its day lasts`() =
        runTest {
            store.codes[REF] = STORED
            val repository = repository({ null })

            assertIs<AppResult.Failure>(repository.ticket(REF))

            assertEquals(STORED, store.codes[REF])
            assertEquals(BookingFixtures.ticketCode(), repository.savedTicket(REF))
        }

    @Test
    fun `a kept code is not served once its day is over`() =
        runTest {
            store.codes[REF] = STORED

            val dayAfter = repository({ null }, clock = FixedClock(Instant.parse("2026-11-21T22:00:00Z")))

            assertNull(dayAfter.savedTicket(REF), "validUntil is 2026-11-22T00:00+02:00, which is 22:00Z")
        }

    @Test
    fun `signed out - no kept code is served and all are forgotten`() =
        runTest {
            store.codes[REF] = STORED
            store.codes["BRL-OTHER"] = STORED.copy(ref = "BRL-OTHER")

            assertNull(repository({ null }, signedIn = false).savedTicket(REF))

            assertTrue(store.codes.isEmpty())
        }

    @Test
    fun `a 5xx keeps the kept code`() =
        runTest {
            store.codes[REF] = STORED
            val engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }
            val repository =
                DefaultBookingRepository(
                    BookingApiService(apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }),
                    AuthSession(SignedIn),
                    store,
                    FakeBookingStore(),
                    clock = sameDay,
                )

            assertIs<AppResult.Failure>(repository.ticket(REF))

            assertEquals(STORED, store.codes[REF])
        }

    private class MemoryTicketCodes : TicketCodeStore {
        val codes = linkedMapOf<String, StoredTicketCode>()

        override suspend fun code(ref: String): StoredTicketCode? = codes[ref]

        override suspend fun save(
            code: StoredTicketCode,
            now: Instant,
        ) {
            codes[code.ref] = code
        }

        override suspend fun remove(ref: String) {
            codes.remove(ref)
        }

        override suspend fun clear() = codes.clear()
    }

    private class FixedClock(
        private val now: Instant,
    ) : Clock {
        override fun now(): Instant = now
    }

    private object SignedOut : SessionStore {
        override suspend fun read(): StoredSession? = null

        override suspend fun write(session: StoredSession?) = Unit
    }

    private object SignedIn : SessionStore {
        override suspend fun read(): StoredSession =
            StoredSession(
                tokens =
                    AuthTokens(
                        accessToken = "access",
                        accessTokenExpiresAt = "2099-01-01T00:00:00Z",
                        refreshToken = "refresh",
                        refreshTokenExpiresAt = "2099-01-01T00:00:00Z",
                    ),
            )

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val BASE_URL = "http://localhost/api/v1/"
        const val REF = "BRL-7K4M2X9P"

        val STORED =
            StoredTicketCode(
                ref = REF,
                qrPayload = BookingFixtures.QR_PAYLOAD,
                validFrom = "2026-11-21T00:00:00+02:00",
                validUntil = "2026-11-22T00:00:00+02:00",
            )

        /** openapi `getBookingTicket` 200 example. */
        val TICKET =
            """
            {"success":true,"data":{"qrPayload":"${BookingFixtures.QR_PAYLOAD}","ref":"BRL-7K4M2X9P",
            "validFrom":"2026-11-21T00:00:00+02:00","validUntil":"2026-11-22T00:00:00+02:00"},"error":null}
            """.trimIndent()

        /** openapi `ApiError` with the contract's reason for a booking without a code. */
        const val NOT_AVAILABLE =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"TICKET_NOT_AVAILABLE","message":"This booking has no boarding code."}}"""

        const val NOT_FOUND = """{"success":false,"data":null,"error":{"code":"NOT_FOUND","message":"Booking not found"}}"""
    }
}

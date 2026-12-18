package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.FakeSessionStore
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
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * `getBookingTicket` (M5-M4) through the app's real client on a MockEngine, answered with the contract's examples, and
 * what [DefaultBookingRepository] keeps of it for the bus with no signal (MO-M2: with its tag and the server's clock, in
 * core:database's store): asked again with `If-None-Match`, a 304 answering the kept code, 409/404 forgetting it, and a
 * kept code served only until its day ends by the server-corrected clock.
 */
class TicketCodeTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val store = MemoryTicketCodes()
    private val sessionStore = FakeSessionStore(SIGNED_IN)

    /** The departure's day (the example's 2026-11-21, Cairo) at noon by the phone: the code is still good. */
    private val sameDay = FixedClock(Instant.parse("2026-11-21T10:00:00Z"))

    private fun repository(
        clock: Clock = sameDay,
        answer: () -> Answer?,
    ): DefaultBookingRepository {
        val engine =
            MockEngine { request ->
                requests += request
                val (body, status, etag) = answer() ?: throw IOException("no signal")
                val headers =
                    listOfNotNull(
                        HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                        HttpHeaders.Date to listOf(SERVER_DATE),
                        etag?.let { HttpHeaders.ETag to listOf(it) },
                    )
                respond(body, status, headersOf(*headers.toTypedArray()))
            }
        val client = apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }
        return DefaultBookingRepository(BookingApiService(client), AuthSession(sessionStore), store, FakeBookingStore(), clock = clock)
    }

    @Test
    fun `reads the contract's example and keeps it with its tag and the server's clock`() =
        runTest {
            val result = repository { Answer(TICKET, HttpStatusCode.OK, TAG) }.ticket(REF)

            val sent = requests.single()
            assertEquals(HttpMethod.Get, sent.method)
            assertEquals("/api/v1/bookings/$REF/ticket", sent.url.encodedPath)
            assertNull(sent.headers[HttpHeaders.IfNoneMatch], "nothing kept: nothing to send back")
            assertEquals(BookingFixtures.ticketCode(), (result as AppResult.Success).data)
            val kept = store.codes.getValue(REF)
            assertEquals(TAG, kept.etag)
            assertEquals(Instant.parse("2026-11-21T10:05:00Z"), kept.checkedAt, "the answer's Date")
            assertEquals(5.minutes, kept.skew, "the server's clock is five minutes ahead of the phone's")
        }

    @Test
    fun `a kept code is asked for with its tag - a 304 answers it and makes it current`() =
        runTest {
            store.codes[REF] = STORED

            val result = repository { Answer("", HttpStatusCode.NotModified, TAG) }.ticket(REF)

            assertEquals(TAG, requests.single().headers[HttpHeaders.IfNoneMatch])
            assertEquals(BookingFixtures.ticketCode(), (result as AppResult.Success).data)
            assertEquals(listOf(REF), store.confirmed)
            assertEquals(5.minutes, store.codes.getValue(REF).skew)
        }

    @Test
    fun `a changed tag - a new code after a refund - replaces the kept one`() =
        runTest {
            store.codes[REF] = STORED.copy(qrPayload = "OLDCODE")

            repository { Answer(TICKET, HttpStatusCode.OK, "W/\"t2\"") }.ticket(REF)

            assertEquals(BookingFixtures.QR_PAYLOAD, store.codes.getValue(REF).qrPayload)
            assertEquals("W/\"t2\"", store.codes.getValue(REF).etag)
        }

    @Test
    fun `no code for the booking - 409 - is the contract's code and forgets the kept one`() =
        runTest {
            store.codes[REF] = STORED

            val result = repository { Answer(NOT_AVAILABLE, HttpStatusCode.Conflict) }.ticket(REF)

            val error = assertIs<AppError.Api>((result as AppResult.Failure).error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals("TICKET_NOT_AVAILABLE", error.reason)
            assertNull(store.codes[REF])
        }

    @Test
    fun `not found forgets the kept code too`() =
        runTest {
            store.codes[REF] = STORED

            repository { Answer(NOT_FOUND, HttpStatusCode.NotFound) }.ticket(REF)

            assertNull(store.codes[REF])
        }

    @Test
    fun `no signal keeps the kept code and it is served while its day lasts`() =
        runTest {
            store.codes[REF] = STORED
            val repository = repository { null }

            assertIs<AppResult.Failure>(repository.ticket(REF))

            assertEquals(STORED, store.codes[REF])
            assertEquals(BookingFixtures.ticketCode(), repository.savedTicket(REF))
        }

    @Test
    fun `a kept code is not served once its day is over by the server's clock - whatever the phone says`() =
        runTest {
            // validUntil is 2026-11-22T00:00+02:00, 22:00Z. The phone says 21:00Z, but its last answer put the server two
            // hours ahead: over.
            store.codes[REF] = STORED.copy(skew = 2.hours)
            assertNull(repository(FixedClock(Instant.parse("2026-11-21T21:00:00Z"))) { null }.savedTicket(REF))

            // The phone says 23:00Z (its clock runs fast), the server is two hours behind it: still the code's day.
            store.codes[REF] = STORED.copy(skew = (-2).hours)
            assertEquals(
                BookingFixtures.ticketCode(),
                repository(FixedClock(Instant.parse("2026-11-21T23:00:00Z"))) { null }.savedTicket(REF),
            )
        }

    @Test
    fun `the ticket's clock is the phone's corrected by the kept code's skew`() =
        runTest {
            store.codes[REF] = STORED.copy(skew = 2.hours)

            assertEquals(Instant.parse("2026-11-21T12:00:00Z"), repository { null }.ticketClock(REF))
        }

    @Test
    fun `signed out - no kept code is served - and none is kept`() =
        runTest {
            sessionStore.session = null
            store.codes[REF] = STORED
            val repository = repository { Answer(TICKET, HttpStatusCode.OK, TAG) }

            assertNull(repository.savedTicket(REF))

            store.codes.clear()
            repository.ticket(REF)
            assertNull(store.codes[REF], "a code is kept for a signed-in account only")
        }

    @Test
    fun `a code answered after a sign-out began is not kept for the next account`() =
        runTest {
            val repository =
                repository {
                    // The account's clear lands while the request is on its way.
                    store.clear()
                    Answer(TICKET, HttpStatusCode.OK, TAG)
                }

            assertIs<AppResult.Success<*>>(repository.ticket(REF))

            assertNull(store.codes[REF])
        }

    @Test
    fun `a 5xx keeps the kept code`() =
        runTest {
            store.codes[REF] = STORED
            val engine = MockEngine { respondError(HttpStatusCode.ServiceUnavailable) }
            val repository =
                DefaultBookingRepository(
                    BookingApiService(apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }),
                    AuthSession(sessionStore),
                    store,
                    FakeBookingStore(),
                    clock = sameDay,
                )

            assertIs<AppResult.Failure>(repository.ticket(REF))

            assertEquals(STORED, store.codes[REF])
        }

    /** One answer of the mock server: its body, status and `ETag`. */
    private data class Answer(
        val body: String,
        val status: HttpStatusCode,
        val etag: String? = null,
    )

    private class FixedClock(
        private val now: Instant,
    ) : Clock {
        override fun now(): Instant = now
    }

    private companion object {
        const val BASE_URL = "http://localhost/api/v1/"
        const val REF = "BRL-7K4M2X9P"
        const val TAG = "W/\"t1\""

        /** Five minutes after [sameDay] by the phone: the server's clock runs ahead. */
        const val SERVER_DATE = "Sat, 21 Nov 2026 10:05:00 GMT"

        val SIGNED_IN =
            StoredSession(
                AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"),
                accountName = "Sara",
            )

        val STORED =
            StoredTicketCode(
                ref = REF,
                qrPayload = BookingFixtures.QR_PAYLOAD,
                validFrom = "2026-11-21T00:00:00+02:00",
                validUntil = "2026-11-22T00:00:00+02:00",
                etag = TAG,
                checkedAt = Instant.parse("2026-11-20T08:00:00Z"),
                skew = Duration.ZERO,
            )

        /** openapi `getBookingTicket` 200 example. */
        val TICKET =
            """
            {"success":true,"data":{"qrPayload":"${BookingFixtures.QR_PAYLOAD}","ref":"BRL-7K4M2X9P",
            "validFrom":"2026-11-21T00:00:00+02:00","validUntil":"2026-11-22T00:00:00+02:00"},"error":null}
            """.trimIndent()

        /** openapi `ApiError` with the contract's reason for a booking without a code. */
        const val NOT_AVAILABLE =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"TICKET_NOT_AVAILABLE",""" +
                """"message":"This booking has no boarding code."}}"""

        const val NOT_FOUND = """{"success":false,"data":null,"error":{"code":"NOT_FOUND","message":"Booking not found"}}"""
    }
}

package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * `changeMyBookingPickup` (MK-M1) through the app's real client on a MockEngine: the PATCH and its body, the booking it
 * answers (with its `pickup`, including a next-day time) kept on the phone for the offline ticket, and the refusals.
 * Payloads built field for field from openapi `Booking` / `Pickup` / `ChangePickupRequest`.
 */
class ChangePickupApiTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val kept = FakeBookingStore()

    private fun repository(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): DefaultBookingRepository {
        val engine =
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        val client = apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }
        return DefaultBookingRepository(BookingApiService(client), AuthSession(SignedIn), MemoryTicketCodes(), kept)
    }

    @Test
    fun `patches the pickup - decodes the moved booking - and keeps it for the offline ticket`() =
        runTest {
            val result = repository(MOVED).changePickup(REF, PICKUP)

            val sent = requests.single()
            assertEquals(HttpMethod.Patch, sent.method)
            assertEquals("/api/v1/me/bookings/$REF/pickup", sent.url.encodedPath)
            assertEquals("""{"pickupId":"$PICKUP"}""", (sent.body as TextContent).text)
            val pickup = assertNotNull((result as AppResult.Success).data.pickup)
            assertEquals(PICKUP, pickup.id)
            assertEquals("00:15", pickup.timeLocal)
            assertEquals(1, pickup.dayOffset)
            val stored = assertNotNull(kept.details[REF], "the offline ticket must show the new pickup")
            assertTrue(
                stored.booking.json
                    .toString()
                    .contains(PICKUP),
            )
        }

    @Test
    fun `too late is CONFLICT with its reason and keeps nothing`() =
        runTest {
            val result = repository(CLOSED, HttpStatusCode.Conflict).changePickup(REF, PICKUP)

            val error = assertIs<AppError.Api>((result as AppResult.Failure).error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.PICKUP_CHANGE_CLOSED, error.reason)
            assertTrue(kept.details.isEmpty())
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
        const val PICKUP = "3f1c2a9e-0b6d-4e7a-9c1d-5a8b7e6f4d2c"

        /** openapi `Booking` after the change: a 23:45 bus at a +30 pickup is there at 00:15 the next day. */
        val MOVED =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","serverNow":"2026-10-05T12:00:01+03:00",
            "trip":{"slug":"burullus-dawn","title":"الفجر على بحيرة البرلس"},
            "date":"2026-10-10","partySize":2,"total":{"amount":900,"currency":"EGP"},
            "departure":{"placeName":"سيتي ستارز","city":"مدينة نصر","lat":30.0731,"lng":31.3456,"timeLocal":"00:15"},
            "pickup":{"id":"$PICKUP","placeName":"سيتي ستارز","city":"مدينة نصر","lat":30.0731,"lng":31.3456,
            "offsetMinutes":30,"timeLocal":"00:15","position":1,"dayOffset":1}},"error":null}
            """.trimIndent()

        const val CLOSED =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"PICKUP_CHANGE_CLOSED",""" +
                """"message":"The pickup can no longer be changed."}}"""
    }
}

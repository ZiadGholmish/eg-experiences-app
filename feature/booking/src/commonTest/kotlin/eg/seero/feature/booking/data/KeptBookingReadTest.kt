package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.ListPage
import eg.seero.core.database.storedBookingOf
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.FakeSessionStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * A booking's details kept on the phone (MO-M1) through the real client: `getBooking`'s answer kept with its tag and
 * trip text, the next read conditional (a 304 answers the kept booking with the `Date` header as `serverNow`), a 404
 * forgetting it, a guest's read by phone never kept, a sign-out mid-read never keeping the answer, and the cancel's
 * answer replacing the kept booking at once.
 */
class KeptBookingReadTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val store = FakeBookingStore()
    private val sessionStore = FakeSessionStore(SIGNED_IN)

    private fun repository(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        DefaultBookingRepository(
            BookingApiService(
                apiHttpClient(
                    MockEngine { request ->
                        requests += request
                        answer(request)
                    },
                    ApiConfig("http://localhost/api/v1/", isDebug = false),
                ) { "ar" },
            ),
            AuthSession(sessionStore),
            MemoryTicketCodes(),
            store,
        )

    private fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
        etag: String? = TAG,
    ) = respond(
        body,
        status,
        headersOf(
            *listOfNotNull(
                HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                HttpHeaders.Date to listOf(DATE),
                etag?.let { HttpHeaders.ETag to listOf(it) },
            ).toTypedArray(),
        ),
    )

    @Test
    fun `getBooking's answer is kept - with its tag - the server's clock - and the trip's day`() =
        runTest {
            val result = repository { json(BOOKING) }.bookingByRef(REF)

            assertEquals(REF, (result as AppResult.Success).data.ref)
            assertEquals(
                "05:00",
                result.data.trip
                    ?.itinerary
                    ?.single()
                    ?.time,
                "the day's plan, MO-B1",
            )
            assertNull(requests.single().headers[HttpHeaders.IfNoneMatch])
            val kept = assertNotNull(store.details[REF])
            assertEquals(TAG, kept.etag)
            assertEquals(Instant.parse("2026-11-19T10:42:07Z"), kept.fetchedAt)
            assertTrue(kept.booking.json.contains("Bus bay behind the hotel"))
            assertEquals("""[{"time":"05:00","text":"Meet at the bus","kind":"transit"}]""", store.trips["burullus-dawn"]?.itineraryJson)
        }

    @Test
    fun `the next read sends the tag - a 304 answers the kept booking - its serverNow the Date header`() =
        runTest {
            repository { json(BOOKING) }.bookingByRef(REF)
            requests.clear()

            val result =
                repository {
                    respond("", HttpStatusCode.NotModified, headersOf(HttpHeaders.ETag to listOf(TAG), HttpHeaders.Date to listOf(LATER)))
                }.bookingByRef(REF)

            assertEquals(TAG, requests.single().headers[HttpHeaders.IfNoneMatch])
            val booking = (result as AppResult.Success).data
            assertEquals("CONFIRMED", booking.status)
            assertEquals(Instant.parse("2026-11-19T11:00:00Z"), Instant.parse(booking.serverNow), "the kept serverNow is stale")
            assertEquals(Instant.parse("2026-11-19T11:00:00Z"), store.details[REF]?.fetchedAt)
        }

    @Test
    fun `a 304 with no clock is asked again whole`() =
        runTest {
            repository { json(BOOKING) }.bookingByRef(REF)
            var calls = 0
            val repository =
                repository {
                    calls++
                    if (calls == 1) respond("", HttpStatusCode.NotModified) else json(BOOKING)
                }
            requests.clear()

            assertEquals(REF, (repository.bookingByRef(REF) as AppResult.Success).data.ref)
            assertNull(requests.last().headers[HttpHeaders.IfNoneMatch])
        }

    @Test
    fun `a 404 forgets the kept booking - it must not show offline`() =
        runTest {
            repository { json(BOOKING) }.bookingByRef(REF)

            repository { json(NOT_FOUND, HttpStatusCode.NotFound, etag = null) }.bookingByRef(REF)

            assertNull(store.details[REF])
            assertEquals(listOf(REF), store.forgotten)
        }

    @Test
    fun `a guest's read by phone - or nobody signed in - keeps nothing`() =
        runTest {
            repository { json(BOOKING) }.bookingByRef(REF, phone = "01001234567")
            assertTrue(store.details.isEmpty())

            sessionStore.session = null
            repository { json(BOOKING) }.bookingByRef(REF)
            assertTrue(store.details.isEmpty())
            assertNull(repository { json(BOOKING) }.keptBooking(REF), "nothing shown signed out")
        }

    @Test
    fun `an answer that lands after a sign-out is not kept for the next account`() =
        runTest {
            repository {
                store.clearAccount()
                json(BOOKING)
            }.bookingByRef(REF)

            assertTrue(store.details.isEmpty())
            assertTrue(store.trips.isEmpty())
        }

    @Test
    fun `the trip group's link is kept with the booking - from its details and from its My trips row`() =
        runTest {
            // MW2-M1: offline, "Join the trip group" still opens; the link is in the raw answer the phone keeps.
            val withGroup = BOOKING_ITEM.replace(STATUS, "$STATUS\"groupLink\":\"$GROUP_LINK\",")
            val row = assertNotNull(storedBookingOf(Json.parseToJsonElement(withGroup).jsonObject))
            store.saveListPage(
                "upcoming",
                ListPage(0, listOf(row), null, Instant.parse("2026-11-19T08:00:00Z"), 1, 1, "ar"),
                emptyList(),
                store.epoch(),
            )
            assertEquals(GROUP_LINK, assertNotNull(repository { json(BOOKING) }.keptBooking(REF)).booking.groupLink)

            val read = repository { json("{\"success\":true,\"data\":$withGroup,\"error\":null}") }.bookingByRef(REF)
            assertEquals(GROUP_LINK, (read as AppResult.Success).data.groupLink)
            assertEquals(GROUP_LINK, assertNotNull(repository { json(BOOKING) }.keptBooking(REF)).booking.groupLink)
        }

    @Test
    fun `the note to the host is kept with the booking - line breaks and all - from its details and its My trips row`() =
        runTest {
            // MN-M1: offline, the ticket still shows "Your note to the host"; the note is in the raw answer the phone keeps.
            val withNote = BOOKING_ITEM.replace(STATUS, "$STATUS\"note\":\"Two kids\\nVegetarian\",")
            val row = assertNotNull(storedBookingOf(Json.parseToJsonElement(withNote).jsonObject))
            store.saveListPage(
                "upcoming",
                ListPage(0, listOf(row), null, Instant.parse("2026-11-19T08:00:00Z"), 1, 1, "ar"),
                emptyList(),
                store.epoch(),
            )
            assertEquals("Two kids\nVegetarian", assertNotNull(repository { json(BOOKING) }.keptBooking(REF)).booking.note)

            val read = repository { json("{\"success\":true,\"data\":$withNote,\"error\":null}") }.bookingByRef(REF)
            assertEquals("Two kids\nVegetarian", (read as AppResult.Success).data.note)
            assertEquals("Two kids\nVegetarian", assertNotNull(repository { json(BOOKING) }.keptBooking(REF)).booking.note)
        }

    @Test
    fun `the kept booking is getBooking's answer - else the My trips row - with when it was current`() =
        runTest {
            val listed = Instant.parse("2026-11-19T08:00:00Z")
            // listMyBookings carries no day's plan (MO-B1: getBooking only).
            val listItem = BOOKING_ITEM.replace(""","itinerary":[{"time":"05:00","text":"Meet at the bus","kind":"transit"}]""", "")
            val row = assertNotNull(storedBookingOf(Json.parseToJsonElement(listItem).jsonObject))
            store.saveListPage("upcoming", ListPage(0, listOf(row), null, listed, 1, 1, "ar"), emptyList(), store.epoch())

            val fromList = assertNotNull(repository { json(BOOKING) }.keptBooking(REF))
            assertEquals(listed, fromList.updatedAt)
            assertNull(fromList.booking.trip?.itinerary, "a list row has no day's plan")

            repository { json(BOOKING) }.bookingByRef(REF)
            val fromDetails = assertNotNull(repository { json(BOOKING) }.keptBooking(REF))
            assertEquals(Instant.parse("2026-11-19T10:42:07Z"), fromDetails.updatedAt)
            assertEquals(
                "05:00",
                fromDetails.booking.trip
                    ?.itinerary
                    ?.single()
                    ?.time,
            )
        }

    @Test
    fun `a cancel's answer replaces the kept booking at once - in its details and its My trips row - in its language`() =
        runTest {
            val row = assertNotNull(storedBookingOf(Json.parseToJsonElement(BOOKING_ITEM).jsonObject))
            store.saveListPage(
                "upcoming",
                ListPage(0, listOf(row), null, Instant.parse("2026-11-19T08:00:00Z"), 1, 1, "ar"),
                emptyList(),
                store.epoch(),
            )
            repository { json(BOOKING) }.bookingByRef(REF)

            val result =
                repository {
                    json(
                        BOOKING.replace("\"CONFIRMED\"", "\"CANCELLED\""),
                    )
                }.cancel(REF, "0b7d3e8a-4c1f-4e2a-9d5b-6f8e7a9c0d1e")

            assertEquals("CANCELLED", (result as AppResult.Success).data.status)
            val kept = assertNotNull(store.details[REF])
            assertEquals("CANCELLED", kept.booking.status)
            assertNull(kept.etag, "the cancel's answer carries no tag: the next read asks whole")
            assertEquals("ar", kept.language, "the language the cancel was asked in")
            assertEquals(
                "CANCELLED",
                store.lists["upcoming"]
                    ?.rows
                    ?.single()
                    ?.status,
                "offline, My trips agrees",
            )
        }

    @Test
    fun `money kept before M3-B3b reads as whole pounds - and kept piastres survive offline`() =
        runTest {
            // A row kept from an older server has no amountPiastres: no migration, it reads as before.
            val old = assertNotNull(storedBookingOf(Json.parseToJsonElement(BOOKING_ITEM).jsonObject))
            store.saveListPage(
                "upcoming",
                ListPage(0, listOf(old), null, Instant.parse("2026-11-19T08:00:00Z"), 1, 1, "ar"),
                emptyList(),
                store.epoch(),
            )
            val oldTotal = assertNotNull(repository { json(BOOKING) }.keptBooking(REF)).booking.total
            assertNull(oldTotal.amountPiastres)
            assertEquals(900, oldTotal.amount)

            // The kept JSON is the server's own, so an exact total is still exact with no signal.
            val exact =
                BOOKING.replace(
                    """"total":{"amount":900,"currency":"EGP"}""",
                    """"total":{"amount":901,"amountPiastres":90050,"currency":"EGP"}""",
                )
            repository { json(exact) }.bookingByRef(REF)
            assertEquals(90_050, assertNotNull(repository { json(exact) }.keptBooking(REF)).booking.total.amountPiastres)
        }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val TAG = "W/\"b0Kq2c9Q1rT7kZwXq3b6lA\""
        const val DATE = "Thu, 19 Nov 2026 10:42:07 GMT"
        const val LATER = "Thu, 19 Nov 2026 11:00:00 GMT"

        val SIGNED_IN =
            StoredSession(
                AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"),
                accountName = "Sara",
                profileComplete = true,
                providers = listOf("google"),
            )

        /** openapi `Booking` as getBooking answers it since MO-B1. */
        const val BOOKING_ITEM =
            """{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","serverNow":"2026-11-19T12:42:07+02:00","date":"2026-11-21",""" +
                """"trip":{"slug":"burullus-dawn","title":"الفجر على بحيرة البرلس",""" +
                """"itinerary":[{"time":"05:00","text":"Meet at the bus","kind":"transit"}]},""" +
                """"departure":{"placeName":"Ramses Hilton","timeLocal":"05:00","whereToStand":"Bus bay behind the hotel"},""" +
                """"partySize":2,"total":{"amount":900,"currency":"EGP"},"host":{"name":"Ashraf","phone":"+201001234567"}}"""

        const val GROUP_LINK = "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv"
        const val STATUS = "\"status\":\"CONFIRMED\","

        const val BOOKING = """{"success":true,"data":$BOOKING_ITEM,"error":null}"""

        const val NOT_FOUND = """{"success":false,"data":null,"error":{"code":"NOT_FOUND","message":"No such booking"}}"""
    }
}

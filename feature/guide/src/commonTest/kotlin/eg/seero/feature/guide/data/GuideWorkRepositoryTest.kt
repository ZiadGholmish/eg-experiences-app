package eg.seero.feature.guide.data

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.guide.model.BoardedByDto
import eg.seero.feature.guide.model.GuideBoardingDto
import eg.seero.feature.guide.model.GuideDepartureDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Guide mode's routes (MG-B2, MG-B3) through the app's real client on a MockEngine, payloads built from the contract's
 * schemas (`GuideAssignment`, `GuideDeparture`, `GuideBoarding`; the board answer is openapi's `boardTraveller`
 * example without `paid`): the paths and methods, the scan's Idempotency-Key and one-of body, an unknown field ignored,
 * and a token without the GUIDE role refreshed once and sent again.
 */
class GuideWorkRepositoryTest {
    private class MemoryStore : SessionStore {
        var session: StoredSession? = null

        override suspend fun read() = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private val requests = mutableListOf<HttpRequestData>()
    private val bodies = mutableListOf<String>()

    private suspend fun setUp(
        answer: suspend (HttpRequestData) -> Pair<HttpStatusCode, String>,
    ): Pair<DefaultGuideWorkRepository, AuthSession> {
        val session = AuthSession(MemoryStore())
        session.signedIn(TOKENS, accountName = "Menna Hassan", profileComplete = true, providers = listOf("google"))
        val client =
            apiHttpClient(
                engine =
                    MockEngine { request ->
                        requests += request
                        bodies += request.body.toByteArray().decodeToString()
                        val (status, body) = answer(request)
                        respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
                    },
                config = ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false),
                languageTagProvider = { "ar" },
                session = session,
                deviceIds = DeviceIdSource { "device" },
            )
        return DefaultGuideWorkRepository(GuideApiService(client), session) to session
    }

    private val HttpRequestData.path get() = url.encodedPath.removePrefix("/api/v1/")

    @Test
    fun `assignments - list - accept - decline - withdraw`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.OK to if (it.method == HttpMethod.Get) LIST else ONE }

            val list = assertIs<AppResult.Success<*>>(repository.assignments()).data as List<*>
            repository.accept(ID)
            repository.decline(ID)
            repository.withdraw(ID)

            assertEquals(1, list.size)
            assertEquals(
                listOf(
                    "GET guide/assignments",
                    "POST guide/assignments/$ID/accept",
                    "POST guide/assignments/$ID/decline",
                    "POST guide/assignments/$ID/withdraw",
                ),
                requests.map { "${it.method.value} ${it.path}" },
            )
        }

    @Test
    fun `the date reads - boardedBy and a null phone - an unknown field ignored`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.OK to DEPARTURE }

            val departure = assertIs<AppResult.Success<GuideDepartureDto>>(repository.departure(DEPARTURE_ID)).data

            assertEquals("guide/departures/$DEPARTURE_ID", requests.single().path)
            assertEquals("Sidi Gaber station", departure.meetingPoint?.placeName)
            assertEquals("https://chat.whatsapp.com/AbCdEf123", departure.groupLink?.url)
            val boarded = departure.bookings.first()
            assertEquals(BoardedByDto("GUIDE", "Menna Hassan"), boarded.boardedBy)
            assertNull(departure.bookings.last().phone)
            assertEquals(3, departure.seatsBoarded)
        }

    @Test
    fun `a scan posts one of code or ref with its key - undo deletes by reference`() =
        runTest {
            val (repository, _) =
                setUp { if (it.method == HttpMethod.Delete) HttpStatusCode.NoContent to "" else HttpStatusCode.OK to BOARDED }

            val boarding =
                assertIs<AppResult.Success<GuideBoardingDto>>(
                    repository.board(DEPARTURE_ID, "key-1", BoardingScan.Code("v1.abc")),
                ).data
            repository.board(DEPARTURE_ID, "key-2", BoardingScan.Typed("BRL-7K4M2X9P"))
            assertIs<AppResult.Success<*>>(repository.undoBoarding(DEPARTURE_ID, "BRL-7K4M2X9P"))

            assertEquals(GuideBoardingDto.BOARDED, boarding.result)
            assertEquals("Mona Saeed", boarding.booking?.name)
            assertEquals("guide/departures/$DEPARTURE_ID/board", requests[0].path)
            assertEquals("key-1", requests[0].headers["Idempotency-Key"])
            assertEquals("key-2", requests[1].headers["Idempotency-Key"])
            assertEquals(setOf("qrPayload"), Json.parseToJsonElement(bodies[0]).jsonObject.keys)
            assertEquals(
                "BRL-7K4M2X9P",
                Json
                    .parseToJsonElement(bodies[1])
                    .jsonObject["ref"]
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(HttpMethod.Delete, requests[2].method)
            assertEquals("guide/departures/$DEPARTURE_ID/board/BRL-7K4M2X9P", requests[2].path)
        }

    @Test
    fun `a token without GUIDE - one refresh - then the same request again`() =
        runTest {
            var refreshed = false
            val (repository, _) =
                setUp { request ->
                    when {
                        request.path == "auth/refresh" -> {
                            refreshed = true
                            HttpStatusCode.OK to REFRESHED
                        }
                        !refreshed -> HttpStatusCode.Forbidden to error(ApiErrorCodes.FORBIDDEN)
                        else -> HttpStatusCode.OK to LIST
                    }
                }

            assertIs<AppResult.Success<*>>(repository.assignments())
            assertEquals(listOf("guide/assignments", "auth/refresh", "guide/assignments"), requests.map { it.path })
            assertEquals("Bearer at2", requests.last().headers[HttpHeaders.Authorization])
        }

    @Test
    fun `a scan refused for a token without GUIDE - one refresh - then the same scan with the same key`() =
        runTest {
            var refreshed = false
            val (repository, _) =
                setUp { request ->
                    when {
                        request.path == "auth/refresh" -> {
                            refreshed = true
                            HttpStatusCode.OK to REFRESHED
                        }
                        !refreshed -> HttpStatusCode.Forbidden to error(ApiErrorCodes.FORBIDDEN)
                        else -> HttpStatusCode.OK to BOARDED
                    }
                }

            val boarding =
                assertIs<AppResult.Success<GuideBoardingDto>>(repository.board(DEPARTURE_ID, "key-1", BoardingScan.Code("v1.abc"))).data

            assertEquals(GuideBoardingDto.BOARDED, boarding.result)
            val board = "guide/departures/$DEPARTURE_ID/board"
            assertEquals(listOf(board, "auth/refresh", board), requests.map { it.path })
            // MG-M2 review #5: the retry is the same scan, so it carries the same key (the server answers it once).
            assertEquals(listOf("key-1", "key-1"), requests.filter { it.path == board }.map { it.headers["Idempotency-Key"] })
            assertEquals(bodies[0], bodies[2])
            assertEquals("Bearer at2", requests.last().headers[HttpHeaders.Authorization])
        }

    @Test
    fun `a named FORBIDDEN is the answer - no refresh`() =
        runTest {
            val (repository, _) = setUp { HttpStatusCode.Forbidden to error(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_NOT_ASSIGNED) }

            val error = assertIs<AppResult.Failure>(repository.departure(DEPARTURE_ID)).error

            assertEquals(GuideRefusal.NotAssigned, error.guideRefusal())
            assertEquals(1, requests.size)
        }

    @Test
    fun `signed out reads as such`() =
        runTest {
            val (repository, session) = setUp { HttpStatusCode.OK to LIST }
            assertFalse(repository.signedOut.first())
            session.clear()
            assertTrue(repository.signedOut.first())
        }

    private fun error(
        code: String,
        reason: String? = null,
    ): String {
        val reasonField = reason?.let { ""","reason":"$it"""" }.orEmpty()
        return """{"success":false,"data":null,"error":{"code":"$code","message":"…"$reasonField}}"""
    }

    private companion object {
        const val ID = "7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d"
        const val DEPARTURE_ID = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e"
        val TOKENS = AuthTokens("at", "2099-10-13T10:15:00+03:00", "rt", "2099-11-12T10:00:00+03:00")

        const val REFRESHED =
            """{"success":true,"data":{"accessToken":"at2","accessTokenExpiresAt":"2099-10-13T10:30:00Z","refreshToken":"rt2",""" +
                """"refreshTokenExpiresAt":"2099-11-13T10:00:00Z","roles":["CUSTOMER","GUIDE"]}}"""

        /** openapi `GuideAssignment`, every field set. */
        const val ASSIGNMENT =
            """{"id":"$ID","status":"PENDING","departure":{"id":"$DEPARTURE_ID","date":"2026-12-20","lastDay":"2026-12-20",""" +
                """"startsAt":"2026-12-20T05:00:00+02:00","endsAt":"2026-12-20T22:00:00+02:00","calledOff":false},""" +
                """"trip":{"slug":"burullus-dawn","title":"بحيرة البرلس مع الفجر"},""" +
                """"host":{"name":"Ashraf El Bahr","phone":"+201001234567"},""" +
                """"assignedAt":"2026-12-10T10:00:00+02:00","expiresAt":"2026-12-12T10:00:00+02:00",""" +
                """"withdrawUntil":"2026-12-19T05:00:00+02:00"}"""
        const val LIST = """{"success":true,"data":[$ASSIGNMENT],"error":null}"""
        const val ONE = """{"success":true,"data":$ASSIGNMENT,"error":null}"""

        /** openapi `GuideDeparture`, with a field this build doesn't know (`futureField`). */
        const val DEPARTURE =
            """{"success":true,"data":{"id":"$DEPARTURE_ID","assignmentId":"$ID","date":"2026-12-20","dayLabel":"الأحد 20 ديسمبر",""" +
                """"status":"OPEN","startsAt":"2026-12-20T05:00:00+02:00","endsAt":"2026-12-20T22:00:00+02:00","lastDay":"2026-12-20",""" +
                """"departTime":"05:00","returnTime":"22:00","trip":{"slug":"burullus-dawn","title":"Burullus at dawn","nights":0},""" +
                """"meetingPoint":{"placeName":"Sidi Gaber station","city":"Alexandria","governorate":"Alexandria",""" +
                """"lat":31.2,"lng":29.9,""" +
                """"timeLocal":"05:00","arriveBy":"04:45","whereToStand":"By the main gate"},""" +
                """"host":{"name":"Ashraf El Bahr","phone":"+201001234567"},"seatsBooked":5,"bookingsBoarded":1,"seatsBoarded":3,""" +
                """"phonesShownFrom":"2026-12-19T00:00:00+02:00","phonesShownUntil":"2026-12-20T22:00:00+02:00",""" +
                """"groupLink":{"url":"https://chat.whatsapp.com/AbCdEf123"},"futureField":1,"bookings":[""" +
                """{"ref":"BRL-3N8Q5W2R","name":"Karim Fawzy","phone":"+201223334445","partySize":3,""" +
                """"boardedAt":"2026-12-20T04:52:00+02:00","boardedBy":{"role":"GUIDE","guideName":"Menna Hassan"},"note":null},""" +
                """{"ref":"BRL-7K4M2X9P","name":"Mona Saeed","phone":null,"partySize":2,"boardedAt":null,"boardedBy":null,""" +
                """"note":"Vegetarian"}""" +
                """]},"error":null}"""

        /** openapi `boardTraveller`'s BOARDED example without `paid` (`GuideBoarding`). */
        const val BOARDED =
            """{"success":true,"data":{"result":"BOARDED","booking":{"ref":"BRL-7K4M2X9P","name":"Mona Saeed","partySize":2,""" +
                """"date":"2026-12-20","trip":{"slug":"burullus-dawn","title":"Burullus at dawn"}},""" +
                """"boardedAt":"2026-12-20T04:58:00+02:00","reason":null},"error":null}"""
    }
}

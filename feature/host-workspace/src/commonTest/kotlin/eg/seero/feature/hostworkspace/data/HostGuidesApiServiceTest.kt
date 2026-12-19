package eg.seero.feature.hostworkspace.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.hostApiHttpClient
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.hostworkspace.model.GuideAssignmentKind
import eg.seero.feature.hostworkspace.model.GuideAssignmentStatus
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * HG-M1: the guides' routes through the real host client on a MockEngine, payloads shaped as openapi's: the paths (a
 * removal names the guide, a rating and a report the assignment), the ask's body per kind (no `paidThroughSeero` without
 * a fee, `expectedDayRatePiastres` only on SEERO, the invite code on OWN), the lookup's one parameter, "Your guides"' window
 * and its OWN-only, one-per-guide picks, and a refusal's code and reason.
 */
class HostGuidesApiServiceTest {
    private class MemoryStore(
        var session: StoredSession? = null,
    ) : SessionStore {
        override suspend fun read() = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private class Sent(
        val method: String,
        val path: String,
        val query: Map<String, String>,
        val body: String,
    )

    private fun HttpRequestData.sent() =
        Sent(
            method = method.value,
            path = url.encodedPath,
            query = url.parameters.names().associateWith { url.parameters[it].orEmpty() },
            body = (body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty(),
        )

    private fun repository(
        status: HttpStatusCode,
        answer: String,
        sent: MutableList<Sent>,
    ): HostGuidesRepository {
        val engine =
            MockEngine { request ->
                sent += request.sent()
                respond(answer, status, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        val store = MemoryStore(StoredSession(AuthTokens("host-access", "2099-01-01T00:00:00Z", "host-refresh-0", "2099-02-01T00:00:00Z")))
        val client = hostApiHttpClient(engine, ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false), HostSession(store)) { "ar" }
        return DefaultHostGuidesRepository(HostGuidesApiService(client))
    }

    private fun json(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    private val assignment =
        """
        {"id":"7a1c3e5b-9d2f-4b6a-8c0e-2f4a6b8c0d1e","status":"PENDING","overlap":false,"assignedAt":"2026-11-19T10:00:00Z",
         "expiresAt":"2026-11-21T03:00:00Z","kind":"SEERO","paidThroughSeero":true,
         "fee":{"amount":1600,"amountPiastres":160000,"currency":"EGP"},
         "guide":{"id":"5b2d4f6a-8c0e-4a2c-9e1b-3d5f7a9c1e2b","name":"Youssef Kamal","city":"Kafr El Sheikh","languages":["ar","en"],"seeroGuide":true}}
        """.trimIndent()

    @Test
    fun `the dates guides are read and a Seero guide without a phone has none`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val result =
                repository(HttpStatusCode.OK, """{"success":true,"data":[$assignment],"error":null}""", sent)
                    .departureGuides("d1")
            val row = (result as AppResult.Success).data.single()
            assertEquals("/api/v1/host/departures/d1/guides", sent.single().path)
            assertEquals(GuideAssignmentKind.SEERO, row.kind)
            assertEquals(GuideAssignmentStatus.PENDING, row.status)
            assertNull(row.guide.phone)
            assertEquals(160000L, row.fee?.amountPiastres)
            assertTrue(row.guide.seeroGuide)
        }

    @Test
    fun `an own guide with a fee is asked with it - paid through Seero as chosen - and the code they were found by`() =
        runTest {
            val sent = mutableListOf<Sent>()
            repository(HttpStatusCode.Created, """{"success":true,"data":$assignment,"error":null}""", sent)
                .assign("d1", GuideAsk.Own("g1", feePiastres = 45050, paidThroughSeero = false, inviteCode = "K7M2QX"))
            val request = sent.single()
            assertEquals("POST", request.method)
            assertEquals("/api/v1/host/departures/d1/guides", request.path)
            val body = json(request.body)
            assertEquals("g1", body["guideId"]?.jsonPrimitive?.content)
            assertEquals("OWN", body["kind"]?.jsonPrimitive?.content)
            assertEquals("45050", body["feePiastres"]?.jsonPrimitive?.content)
            assertEquals("false", body["paidThroughSeero"]?.jsonPrimitive?.content)
            assertEquals("K7M2QX", body["inviteCode"]?.jsonPrimitive?.content)
            assertFalse("expectedDayRatePiastres" in body)
        }

    @Test
    fun `an own guide without a fee is asked without paidThroughSeero - which the server refuses alone`() =
        runTest {
            val sent = mutableListOf<Sent>()
            repository(HttpStatusCode.Created, """{"success":true,"data":$assignment,"error":null}""", sent)
                .assign("d1", GuideAsk.Own("g1", feePiastres = null, paidThroughSeero = true))
            val body = json(sent.single().body)
            assertEquals(setOf("guideId", "kind"), body.keys)
        }

    @Test
    fun `a Seero guide is asked with the day rate shown and nothing else`() =
        runTest {
            val sent = mutableListOf<Sent>()
            repository(HttpStatusCode.Created, """{"success":true,"data":$assignment,"error":null}""", sent)
                .assign("d1", GuideAsk.Seero("s1", expectedDayRatePiastres = 80000))
            val body = json(sent.single().body)
            assertEquals(setOf("guideId", "kind", "expectedDayRatePiastres"), body.keys)
            assertEquals("SEERO", body["kind"]?.jsonPrimitive?.content)
            assertEquals("80000", body["expectedDayRatePiastres"]?.jsonPrimitive?.content)
        }

    @Test
    fun `a changed price comes back as CONFLICT PRICE_CHANGED`() =
        runTest {
            val error =
                """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"PRICE_CHANGED","message":"x","httpStatus":409}}"""
            val result = repository(HttpStatusCode.Conflict, error, mutableListOf()).assign("d1", GuideAsk.Seero("s1", 80000))
            val api = (result as AppResult.Failure).error as AppError.Api
            assertEquals(ApiErrorCodes.CONFLICT, api.code)
            assertEquals(ApiErrorReasons.PRICE_CHANGED, api.reason)
        }

    @Test
    fun `a removal names the guide - not the assignment`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val result = repository(HttpStatusCode.NoContent, "", sent).remove("d1", "g1")
            assertTrue(result is AppResult.Success)
            assertEquals("DELETE", sent.single().method)
            assertEquals("/api/v1/host/departures/d1/guides/g1", sent.single().path)
        }

    @Test
    fun `a lookup sends exactly one parameter`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val repo = repository(HttpStatusCode.OK, """{"success":true,"data":[],"error":null}""", sent)
            repo.lookup(GuideQuery.Code("K7M2QX"))
            repo.lookup(GuideQuery.Phone("01001234567"))
            assertEquals("/api/v1/host/guides/lookup", sent[0].path)
            assertEquals(mapOf("code" to "K7M2QX"), sent[0].query)
            assertEquals(mapOf("phone" to "01001234567"), sent[1].query)
        }

    @Test
    fun `your guides read a window around today - latest first - and keep one own guide each`() =
        runTest {
            val sent = mutableListOf<Sent>()

            fun row(
                id: String,
                guide: String,
                kind: String,
            ) =
                """{"id":"$id","status":"ACCEPTED","kind":"$kind","assignedAt":"2026-11-01T10:00:00Z","overlap":false,"paidThroughSeero":false,
                 "departure":{"id":"d","date":"2026-11-01","dayLabel":"x","departTime":"05:00","status":"COMPLETED"},
                 "trip":{"id":"t","slug":"s","title":"T"},
                 "guide":{"id":"$guide","name":"N$guide","city":"C","languages":[],"seeroGuide":false}}"""
            val page =
                """{"success":true,"data":{"items":[${row(
                    "1",
                    "g1",
                    "OWN",
                )},${row("2", "g2", "SEERO")},${row("3", "g1", "OWN")},${row("4", "g3", "OWN")}],
                 "page":0,"size":50,"totalItems":4,"totalPages":1},"error":null}"""
            val result = repository(HttpStatusCode.OK, page, sent).yourGuides(LocalDate(2026, 11, 20))
            assertEquals(listOf("g1", "g3"), (result as AppResult.Success).data.map { it.id })
            val request = sent.single()
            assertEquals("/api/v1/host/guide-assignments", request.path)
            assertEquals("2026-01-24", request.query["from"])
            assertEquals("2027-01-19", request.query["to"])
            assertEquals("desc", request.query["order"])
            assertEquals("50", request.query["size"])
        }

    @Test
    fun `the Seero guides are read with their price and rating`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val body =
                """{"success":true,"data":[{"guide":{"id":"s1","name":"Y","city":"C","languages":["ar"]},
                  "dayRate":{"amount":800,"amountPiastres":80000,"currency":"EGP"},"days":2,
                  "price":{"amount":1600,"amountPiastres":160000,"currency":"EGP"},"rating":{"count":0}}],"error":null}"""
            val offer = (repository(HttpStatusCode.OK, body, sent).seeroGuides("d1") as AppResult.Success).data.single()
            assertEquals("/api/v1/host/departures/d1/seero-guides", sent.single().path)
            assertEquals(2, offer.days)
            assertNull(offer.rating.average)
        }

    @Test
    fun `a rating is put and a report posted on the assignment`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val rating =
                """{"success":true,"data":{"stars":4,"ratedAt":"2026-11-23T10:00:00Z",
                  "editableUntil":"2026-11-30T10:00:00Z"},"error":null}"""
            repository(HttpStatusCode.OK, rating, sent).rate("a1", 4, "Great")
            val receipt =
                """{"success":true,"data":{"id":"r1","guideId":"g1","reason":"LATE","status":"OPEN",
                  "createdAt":"2026-11-23T10:00:00Z"},"error":null}"""
            repository(HttpStatusCode.Created, receipt, sent).report("a1", "LATE", null)
            assertEquals("PUT", sent[0].method)
            assertEquals("/api/v1/host/guide-assignments/a1/rating", sent[0].path)
            assertEquals("4", json(sent[0].body)["stars"]?.jsonPrimitive?.content)
            assertEquals("Great", json(sent[0].body)["note"]?.jsonPrimitive?.content)
            assertEquals("POST", sent[1].method)
            assertEquals("/api/v1/host/guide-assignments/a1/reports", sent[1].path)
            assertEquals(setOf("reason"), json(sent[1].body).keys)
        }
}

package eg.seero.feature.hostworkspace.data

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.hostApiHttpClient
import eg.seero.core.testing.TEST_BASE_URL
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * M5-M5: `boardTraveller` and `undoBoarding` through the real host client on a MockEngine, with the contract's example
 * payloads: exactly one of `qrPayload` and `ref` in the body, the scan's own `Idempotency-Key`, the 204 of an undo, and
 * the manifest's boarded fields.
 */
class HostBoardingApiServiceTest {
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
        val key: String?,
        val bearer: String?,
        val body: String,
    )

    private fun HttpRequestData.sent() =
        Sent(
            method = method.value,
            path = url.encodedPath,
            key = headers["Idempotency-Key"],
            bearer = headers[HttpHeaders.Authorization],
            body = (body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty(),
        )

    private fun repository(
        status: HttpStatusCode,
        answer: String,
        sent: MutableList<Sent>,
    ): HostWorkspaceRepository {
        val engine =
            MockEngine { request ->
                sent += request.sent()
                respond(answer, status, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        val store = MemoryStore(StoredSession(AuthTokens("host-access", "2099-01-01T00:00:00Z", "host-refresh-0", "2099-02-01T00:00:00Z")))
        val session = HostSession(store)
        val client = hostApiHttpClient(engine, ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false), session) { "ar" }
        return DefaultHostWorkspaceRepository(HostWorkspaceApiService(client), session)
    }

    private fun json(body: String) = Json.parseToJsonElement(body).jsonObject

    @Test
    fun `a scanned code is sent alone with its scan key - and BOARDED reads`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val result = repository(HttpStatusCode.OK, BOARDED, sent).board("dep-1", "scan-key-1", BoardingScan.Code(QR))

            val boarding = (result as AppResult.Success).data
            assertEquals("BOARDED", boarding.result)
            assertEquals("Mona Ali", boarding.booking?.name)
            assertEquals(2, boarding.booking?.partySize)
            assertEquals("2026-11-21T05:12:40+02:00", boarding.boardedAt)
            val request = sent.single()
            assertEquals("POST", request.method)
            assertEquals("/api/v1/host/departures/dep-1/board", request.path)
            assertEquals("scan-key-1", request.key)
            assertEquals("Bearer host-access", request.bearer)
            // Exactly one of the two: the server refuses a body with both (VALIDATION_FAILED).
            assertEquals(setOf("qrPayload"), json(request.body).keys)
            assertEquals(QR, json(request.body)["qrPayload"]?.jsonPrimitive?.content)
        }

    @Test
    fun `a typed reference is sent alone - and NOT_VALID with its reason reads`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val result = repository(HttpStatusCode.OK, NOT_VALID, sent).board("dep-1", "scan-key-2", BoardingScan.Typed("BRL-7K4M2X9P"))

            val boarding = (result as AppResult.Success).data
            assertEquals("NOT_VALID", boarding.result)
            assertEquals("REVOKED", boarding.reason)
            assertNull(boarding.booking)
            assertEquals(setOf("ref"), json(sent.single().body).keys)
        }

    @Test
    fun `ALREADY_BOARDED - WRONG_DEPARTURE and an unknown reason read`() =
        runTest {
            val already = repository(HttpStatusCode.OK, BOARDED.replace("\"BOARDED\"", "\"ALREADY_BOARDED\""), mutableListOf())
            assertEquals("ALREADY_BOARDED", (already.board("d", "k", BoardingScan.Code(QR)) as AppResult.Success).data.result)
            val wrong = repository(HttpStatusCode.OK, WRONG_DEPARTURE, mutableListOf())
            val answer = (wrong.board("d", "k", BoardingScan.Code(QR)) as AppResult.Success).data
            assertEquals("WRONG_DEPARTURE", answer.result)
            assertNull(answer.booking)
            val later = repository(HttpStatusCode.OK, NOT_VALID.replace("REVOKED", "SOMETHING_NEW"), mutableListOf())
            assertEquals("SOMETHING_NEW", (later.board("d", "k", BoardingScan.Code(QR)) as AppResult.Success).data.reason)
        }

    @Test
    fun `an undo is a DELETE on the reference and its 204 is a success`() =
        runTest {
            val sent = mutableListOf<Sent>()
            assertEquals(AppResult.Success(Unit), repository(HttpStatusCode.NoContent, "", sent).undoBoarding("dep-1", "BRL-7K4M2X9P"))
            val request = sent.single()
            assertEquals("DELETE", request.method)
            assertEquals("/api/v1/host/departures/dep-1/board/BRL-7K4M2X9P", request.path)
        }

    @Test
    fun `the manifest reads who boarded and the servers boarded counts`() =
        runTest {
            val manifest = (repository(HttpStatusCode.OK, MANIFEST, mutableListOf()).departure("dep-1") as AppResult.Success).data
            assertEquals("2026-11-21T05:12:40+02:00", manifest.bookings.first().boardedAt)
            assertNull(manifest.bookings.last().boardedAt)
            assertEquals(1, manifest.bookingsBoarded)
            assertEquals(2, manifest.seatsBoarded)
        }

    private companion object {
        /** The contract's `scanned` example. */
        const val QR =
            "AQEBmafCWx58PZ8AGis8TV5vAZmnwlsefD2fAAAAAADQAQAAAAFrAMLgawIUYEQUjDt0gtw18VtKx3xr1kvZJNuOvhCt4xY1pyfySN5sOx" +
                "aWPxbUkmMbAUmwZlQiHeXhL0jlbpQivNhRY4uvvQg"

        /** The contract's `boarded`, `wrongDeparture` and `notValid` examples. */
        const val BOARDED =
            """{"success":true,"data":{"result":"BOARDED","booking":{"ref":"BRL-7K4M2X9P","name":"Mona Ali","partySize":2,""" +
                """"paid":true,"date":"2026-11-21","trip":{"slug":"burullus-dawn","title":"Burullus at dawn"}},""" +
                """"boardedAt":"2026-11-21T05:12:40+02:00","reason":null},"error":null}"""
        const val WRONG_DEPARTURE =
            """{"success":true,"data":{"result":"WRONG_DEPARTURE","booking":null,"boardedAt":null,"reason":null},"error":null}"""
        const val NOT_VALID =
            """{"success":true,"data":{"result":"NOT_VALID","booking":null,"boardedAt":null,"reason":"REVOKED"},"error":null}"""
        const val MANIFEST =
            """{"success":true,"data":{"id":"dep-1","date":"2026-11-21","dayLabel":"Sat 21 Nov","status":"OPEN",""" +
                """"trip":{"slug":"burullus-dawn-boat","title":"Dawn on Lake Burullus","departTime":"05:00","returnTime":null},""" +
                """"seatsBooked":3,"seatsHeld":0,"capacity":18,"collected":{"amount":6300,"amountPiastres":630000,"currency":"EGP"},""" +
                """"bookings":[{"id":"b1","ref":"SEERO-7K2M9QXA","name":"Mona Adel","phone":"+201001234567","partySize":2,"paid":true,""" +
                """"source":"APP","bookedAt":"2026-11-10T18:42:07+02:00","boardedAt":"2026-11-21T05:12:40+02:00"},""" +
                """{"id":"b2","ref":"SEERO-3H8N2RTB","name":"—","phone":null,"partySize":1,"paid":false,"source":"MANUAL",""" +
                """"bookedAt":"2026-11-09T10:00:00+02:00","boardedAt":null}],"broadcast":null,"bookingsBoarded":1,"seatsBoarded":2},""" +
                """"error":null}"""
    }
}

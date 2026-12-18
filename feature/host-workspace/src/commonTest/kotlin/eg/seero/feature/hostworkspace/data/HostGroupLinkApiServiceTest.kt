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
import eg.seero.feature.hostworkspace.model.GroupLinkSendReceiptDto
import eg.seero.feature.hostworkspace.model.HostGroupLinkDto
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
 * MW2-M1: `setGroupLink`, `removeGroupLink` and `sendGroupLink` through the real host client on a MockEngine, with
 * payloads shaped as openapi's: the PUT's `{url}` body and the manifest with `groupLink` and `groupLinkSentAt`, the
 * DELETE's 204, the send's own `Idempotency-Key`, no body, and its 202 receipt.
 */
class HostGroupLinkApiServiceTest {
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
    fun `saving puts the link and reads the manifest with it and each booking's queued time`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val result = repository(HttpStatusCode.OK, MANIFEST, sent).setGroupLink("dep-1", LINK)

            val request = sent.single()
            assertEquals("PUT", request.method)
            assertEquals("/api/v1/host/departures/dep-1/group-link", request.path)
            assertEquals("host-access", request.bearer?.removePrefix("Bearer "))
            assertEquals(LINK, json(request.body)["url"]?.jsonPrimitive?.content)
            val manifest = (result as AppResult.Success).data
            assertEquals(HostGroupLinkDto(LINK, "2026-11-19T20:15:00+02:00", 1), manifest.groupLink)
            assertEquals("2026-11-19T20:16:02+02:00", manifest.bookings.first().groupLinkSentAt)
            assertNull(manifest.bookings.last().groupLinkSentAt)
        }

    @Test
    fun `a manifest from a server before MW2-B1 reads with no link`() =
        runTest {
            val older = MANIFEST.replace(GROUP_FIELD, "").replace(SENT_FIELD, "")
            val manifest = (repository(HttpStatusCode.OK, older, mutableListOf()).departure("dep-1") as AppResult.Success).data
            assertNull(manifest.groupLink)
            assertNull(manifest.bookings.first().groupLinkSentAt)
        }

    @Test
    fun `removing is a DELETE and its 204 is a success`() =
        runTest {
            val sent = mutableListOf<Sent>()
            assertEquals(AppResult.Success(Unit), repository(HttpStatusCode.NoContent, "", sent).removeGroupLink("dep-1"))
            val request = sent.single()
            assertEquals("DELETE", request.method)
            assertEquals("/api/v1/host/departures/dep-1/group-link", request.path)
        }

    @Test
    fun `sending posts with the press's key and reads the 202 receipt`() =
        runTest {
            val sent = mutableListOf<Sent>()
            val result = repository(HttpStatusCode.Accepted, RECEIPT, sent).sendGroupLink("dep-1", "press-key-1")

            val request = sent.single()
            assertEquals("POST", request.method)
            assertEquals("/api/v1/host/departures/dep-1/group-link/send", request.path)
            assertEquals("press-key-1", request.key)
            assertEquals(GroupLinkSendReceiptDto(3, 1, 1, "2026-11-20T18:00:00+02:00"), (result as AppResult.Success).data)
        }

    @Test
    fun `NO_GROUP_LINK reads as a CONFLICT with its reason`() =
        runTest {
            val answer =
                """{"success":false,"data":null,"error":{"code":"CONFLICT","message":"No group link","reason":"NO_GROUP_LINK"}}"""
            val result = repository(HttpStatusCode.Conflict, answer, mutableListOf()).sendGroupLink("dep-1", "k")
            val error = (result as AppResult.Failure).error as AppError.Api
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.NO_GROUP_LINK, error.reason)
        }

    private companion object {
        const val LINK = "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv"
        const val GROUP_FIELD = ""","groupLink":{"url":"$LINK","setAt":"2026-11-19T20:15:00+02:00","sentCount":1}"""
        const val SENT_FIELD = ""","groupLinkSentAt":"2026-11-19T20:16:02+02:00""""
        const val MANIFEST =
            """{"success":true,"data":{"id":"dep-1","date":"2026-11-21","dayLabel":"Sat 21 Nov","status":"OPEN",""" +
                """"trip":{"slug":"burullus-dawn-boat","title":"Dawn on Lake Burullus","departTime":"05:00","returnTime":null},""" +
                """"seatsBooked":3,"seatsHeld":0,"capacity":18,"collected":{"amount":6300,"amountPiastres":630000,"currency":"EGP"},""" +
                """"bookings":[{"id":"b1","ref":"SEERO-7K2M9QXA","name":"Mona Adel","phone":"+201001234567","partySize":2,"paid":true,""" +
                """"source":"APP","bookedAt":"2026-11-10T18:42:07+02:00","boardedAt":null""" + SENT_FIELD + """},""" +
                """{"id":"b2","ref":"SEERO-3H8N2RTB","name":"—","phone":null,"partySize":1,"paid":false,"source":"MANUAL",""" +
                """"bookedAt":"2026-11-09T10:00:00+02:00","boardedAt":null,"groupLinkSentAt":null}],"broadcast":null,""" +
                """"bookingsBoarded":0,"seatsBoarded":0,"money":null""" + GROUP_FIELD + """},"error":null}"""
        const val RECEIPT =
            """{"success":true,"data":{"sentTo":3,"alreadySent":1,"unreachable":1,"sentAt":"2026-11-20T18:00:00+02:00"},"error":null}"""
    }
}

package eg.seero.core.network

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

/**
 * `callApiConditional` (MO-B1/MO-M1): a 200 with its `ETag` and the server's `Date`, a bodiless 304 (openapi
 * `NotModified`), `If-None-Match` sent only with a tag, and every other outcome as `callApi` reads it.
 */
class CallApiConditionalTest {
    @Serializable
    data class Payload(
        val ref: String,
    )

    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        status: HttpStatusCode,
        body: String = "",
        headers: Map<String, String> = emptyMap(),
        fail: Boolean = false,
    ) = HttpClient(
        MockEngine { request ->
            requests += request
            if (fail) throw IOException("no signal")
            val all =
                headers + (if (body.isEmpty()) emptyMap() else mapOf(HttpHeaders.ContentType to ContentType.Application.Json.toString()))
            respond(body, status, headersOf(*all.map { it.key to listOf(it.value) }.toTypedArray()))
        },
    ) {
        expectSuccess = false
        install(ContentNegotiation) { json(HttpClientFactory.json) }
    }

    @Test
    fun `a 200 is Fresh - with its body - its ETag - and the server's clock from Date`() =
        runTest {
            val client =
                client(
                    HttpStatusCode.OK,
                    """{"success":true,"data":{"ref":"BRL-7K4M2X9P"}}""",
                    mapOf(HttpHeaders.ETag to TAG, HttpHeaders.Date to DATE),
                )

            val result = callApiConditional<Payload> { client.get("bookings/BRL-7K4M2X9P") { ifNoneMatch(null) } }

            val fresh = assertIs<Conditional.Fresh<Payload>>(assertIs<AppResult.Success<Conditional<Payload>>>(result).data)
            assertEquals(Payload("BRL-7K4M2X9P"), fresh.data)
            assertEquals(TAG, fresh.etag)
            assertEquals(Instant.parse("2026-11-19T10:42:07Z"), fresh.serverTime)
            assertNull(requests.single().headers[HttpHeaders.IfNoneMatch], "no tag kept, no condition sent")
        }

    @Test
    fun `a 304 is NotModified - no body read - the tag sent as If-None-Match`() =
        runTest {
            val client = client(HttpStatusCode.NotModified, headers = mapOf(HttpHeaders.ETag to TAG, HttpHeaders.Date to DATE))

            val result = callApiConditional<Payload> { client.get("bookings/BRL-7K4M2X9P") { ifNoneMatch(TAG) } }

            val notModified = assertIs<Conditional.NotModified>(assertIs<AppResult.Success<Conditional<Payload>>>(result).data)
            assertEquals(TAG, notModified.etag)
            assertEquals(Instant.parse("2026-11-19T10:42:07Z"), notModified.serverTime, "the stale serverNow's stand-in")
            assertEquals(TAG, requests.single().headers[HttpHeaders.IfNoneMatch])
        }

    @Test
    fun `raw JSON comes through for a store to keep - and decodes like callApi`() =
        runTest {
            val client = client(HttpStatusCode.OK, """{"success":true,"data":{"ref":"BRL-1","extra":true}}""")

            val result = callApiConditional<JsonObject> { client.get("bookings/BRL-1") }

            val json = assertIs<Conditional.Fresh<JsonObject>>((result as AppResult.Success).data).data
            assertEquals(JsonPrimitive(true), json["extra"], "unknown keys kept in the raw answer")
            assertEquals(AppResult.Success(Payload("BRL-1")), decodeContract<Payload>(json))
            assertIs<AppResult.Failure>(decodeContract<Payload>(JsonObject(emptyMap())))
            assertNull(decodeKept<Payload>("not json"))
        }

    @Test
    fun `errors are callApi's - a 404 envelope - no signal - and an unreadable Date is no clock`() =
        runTest {
            val notFound =
                callApiConditional<Payload> {
                    client(HttpStatusCode.NotFound, """{"success":false,"error":{"code":"NOT_FOUND","message":"x"}}""").get("bookings/X")
                }
            assertEquals("NOT_FOUND", ((notFound as AppResult.Failure).error as AppError.Api).code)

            val offline = callApiConditional<Payload> { client(HttpStatusCode.OK, fail = true).get("bookings/X") }
            assertEquals(AppResult.Failure(AppError.Network), offline)

            val noClock =
                callApiConditional<Payload> {
                    client(HttpStatusCode.NotModified, headers = mapOf(HttpHeaders.Date to "yesterday")).get("bookings/X")
                }
            assertNull(((noClock as AppResult.Success).data as Conditional.NotModified).serverTime)
        }

    private companion object {
        const val TAG = "W/\"Xq3b6l0pV8m2c9Q1rT7kZw\""
        const val DATE = "Thu, 19 Nov 2026 10:42:07 GMT"
    }
}

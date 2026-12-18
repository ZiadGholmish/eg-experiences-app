package eg.seero.core.network.version

import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.callApi
import eg.seero.core.network.hostApiHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.get
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MU-B1's contract on the app's real clients (MockEngine): `X-App-Platform` + `X-App-Version` on every call, the
 * traveller's and host mode's alike, neither without a readable version; a 426 raises the app's [UpgradeRequiredSignal]
 * with the body's `storeUrl` and still reaches the caller as `UPGRADE_REQUIRED`.
 */
class AppVersionHeadersTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val signal = UpgradeRequiredSignal()

    private fun engine(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = OK,
        contentType: ContentType = ContentType.Application.Json,
    ) = MockEngine { request ->
        requests += request
        respond(body, status, headersOf(HttpHeaders.ContentType, contentType.toString()))
    }

    private fun traveller(
        version: String?,
        engine: MockEngine = engine(),
    ): HttpClient = apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false, appVersion = version), upgrades = signal) { "ar" }

    @Test
    fun `every call carries the platform and the version - the flavor suffix dropped`() =
        runTest {
            traveller("1.4.0-local").get("home")

            val headers = requests.single().headers
            assertEquals(appPlatform, headers[AppVersionHeaders.PLATFORM])
            assertTrue(appPlatform == "android" || appPlatform == "ios", "lowercase, as the contract's enum")
            assertEquals("1.4.0", headers[AppVersionHeaders.VERSION])
        }

    @Test
    fun `host mode's client carries them too - its routes are gated the same`() =
        runTest {
            val client =
                hostApiHttpClient(
                    engine(),
                    ApiConfig(BASE_URL, isDebug = false, appVersion = "2.1"),
                    HostSession(NoSession),
                    signal,
                ) { "en" }
            client.get("host/me")

            assertEquals(appPlatform, requests.single().headers[AppVersionHeaders.PLATFORM])
            assertEquals("2.1.0", requests.single().headers[AppVersionHeaders.VERSION])
        }

    @Test
    fun `no readable version - neither header - so the server never gates the call`() =
        runTest {
            traveller(null).get("home")
            traveller("garbled").get("home")

            requests.forEach {
                assertNull(it.headers[AppVersionHeaders.PLATFORM])
                assertNull(it.headers[AppVersionHeaders.VERSION])
            }
        }

    @Test
    fun `a 426 raises the signal with the store link - and the caller still gets UPGRADE_REQUIRED`() =
        runTest {
            val client = traveller("0.1", engine(HttpStatusCode.UpgradeRequired, UPGRADE_REQUIRED))

            val result = callApi<JsonElement> { client.get("me/bookings") }

            assertEquals(UpgradeRequired(STORE_URL), signal.required.value)
            val error = assertIs<AppError.Api>(assertIs<AppResult.Failure>(result).error)
            assertEquals(ApiErrorCodes.UPGRADE_REQUIRED, error.code)
            assertEquals(HttpStatusCode.UpgradeRequired.value, error.httpStatus)
        }

    @Test
    fun `a 426 that is not the contract's body is still a refusal - with no link`() =
        runTest {
            traveller("0.1", engine(HttpStatusCode.UpgradeRequired, "<html>426</html>", ContentType.Text.Html)).get("home")

            assertEquals(UpgradeRequired(storeUrl = null), signal.required.value)
        }

    @Test
    fun `any other answer leaves the signal alone`() =
        runTest {
            traveller("0.1", engine(HttpStatusCode.NotFound, NOT_FOUND)).get("trips/x")

            assertNull(signal.required.value)
        }

    private object NoSession : SessionStore {
        override suspend fun read(): StoredSession? = null

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val BASE_URL = "https://api.test/api/v1/"
        const val STORE_URL = "https://play.google.com/store/apps/details?id=eg.seero.app"
        const val OK = """{"success":true,"data":{},"error":null}"""

        // openapi components.responses.UpgradeRequired's example.
        const val UPGRADE_REQUIRED =
            """{"success":false,"data":null,"error":{"code":"UPGRADE_REQUIRED",""" +
                """"message":"This version of the app is no longer supported. Update the app to continue.",""" +
                """"storeUrl":"$STORE_URL"}}"""
        const val NOT_FOUND = """{"success":false,"data":null,"error":{"code":"NOT_FOUND","message":"No such trip"}}"""
    }
}

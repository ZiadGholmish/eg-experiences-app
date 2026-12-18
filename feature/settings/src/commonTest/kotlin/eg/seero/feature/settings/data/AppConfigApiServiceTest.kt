package eg.seero.feature.settings.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.apiHttpClient
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.settings.model.AppConfigDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant

/** openapi `getAppConfig` (MU-B1) on the real client (MockEngine), payloads from the contract's `AppConfig`. */
class AppConfigApiServiceTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun service(
        status: HttpStatusCode,
        body: String,
    ) = AppConfigApiService(
        apiHttpClient(
            MockEngine { request ->
                requests += request
                respond(
                    body,
                    status,
                    headersOf(
                        HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                        HttpHeaders.Date to listOf("Mon, 14 Dec 2026 10:00:00 GMT"),
                    ),
                )
            },
            ApiConfig(TEST_BASE_URL, isDebug = false, appVersion = "1.4.0"),
        ) { "ar" },
    )

    @Test
    fun `asks for the platform and reads the versions`() =
        runTest {
            val result =
                service(
                    HttpStatusCode.OK,
                    """{"success":true,"data":{"platform":"ios","minVersion":"1.2.0","latestVersion":"1.4.0",""" +
                        """"storeUrl":"https://apps.apple.com/app/id0"},"error":null}""",
                ).config("ios")

            val served = assertIs<AppResult.Success<ServedConfig>>(result).data
            assertEquals(AppConfigDto("ios", "1.2.0", "1.4.0", "https://apps.apple.com/app/id0"), served.config)
            // The answer's own `Date`: what tells a cached answer from one given after a 426.
            assertEquals(Instant.parse("2026-12-14T10:00:00Z"), served.serverTime)
            val request = requests.single()
            assertEquals("/api/v1/app/config", request.url.encodedPath)
            assertEquals("ios", request.url.parameters["platform"])
        }

    @Test
    fun `nothing set - the versions come back null`() =
        runTest {
            val result =
                service(
                    HttpStatusCode.OK,
                    """{"success":true,"data":{"platform":"android","minVersion":null,"latestVersion":null,""" +
                        """"storeUrl":null},"error":null}""",
                ).config("android")

            assertEquals(AppConfigDto("android"), assertIs<AppResult.Success<ServedConfig>>(result).data.config)
        }

    @Test
    fun `an unknown platform is VALIDATION_FAILED`() =
        runTest {
            val result =
                service(
                    HttpStatusCode.BadRequest,
                    """{"success":false,"data":null,"error":{"code":"VALIDATION_FAILED","message":"platform"}}""",
                ).config("web")

            assertEquals(ApiErrorCodes.VALIDATION_FAILED, assertIs<AppError.Api>(assertIs<AppResult.Failure>(result).error).code)
        }
}

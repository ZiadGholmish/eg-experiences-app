package eg.seero.feature.triplisting.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.apiHttpClient
import eg.seero.feature.triplisting.model.CollectionDto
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
import kotlin.test.assertNull

/**
 * MC-M1 on the wire: `GET /collections/{slug}` (`getCollection`, MC-B1), through the app's real client on a
 * MockEngine. Bodies follow openapi `Collection` (its example slug `all-in-trips`).
 */
class CollectionApiServiceTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun service(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): TripListingApiService {
        val engine =
            MockEngine { request ->
                requests += request
                respond(
                    content = body,
                    status = status,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }
        return TripListingApiService(apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" })
    }

    @Test
    fun `a campaign is read a page at a time - header and cards`() =
        runTest {
            val result = service(FULL).collection(slug = SLUG, page = 1)

            val request = requests.single()
            assertEquals("/api/v1/collections/$SLUG", request.url.encodedPath)
            assertEquals("1", request.url.parameters["page"])
            assertEquals("${TripListingApiService.PAGE_SIZE}", request.url.parameters["size"])
            assertEquals("ar", request.headers[HttpHeaders.AcceptLanguage])
            val collection = assertIs<AppResult.Success<CollectionDto>>(result).data
            assertEquals("الأتوبيس والمرشد والغدا، كله شامل", collection.title)
            assertEquals("كل رحلة هنا فيها الأتوبيس من القاهرة ومرشد وغدا.", collection.text)
            assertEquals(1600, collection.hero?.width)
            assertEquals("data:image/webp;base64,UklGR", collection.hero?.lqip)
            assertEquals("2026-11-01T00:00:00+02:00", collection.startsAt)
            assertEquals("https://seero.eg/c/all-in-trips", collection.shareUrl)
            assertEquals(listOf("burullus-dawn"), collection.trips.items.map { it.slug })
            assertEquals(21L, collection.trips.totalItems)
            assertEquals(2, collection.trips.totalPages)
        }

    @Test
    fun `the optional fields may be absent`() =
        runTest {
            val collection = assertIs<AppResult.Success<CollectionDto>>(service(MINIMAL).collection(slug = SLUG)).data

            assertNull(collection.text)
            assertNull(collection.hero)
            assertNull(collection.startsAt)
            assertNull(collection.endsAt)
            assertEquals(emptyList(), collection.trips.items)
        }

    @Test
    fun `a slug is sent as one encoded path segment`() =
        runTest {
            service(MINIMAL).collection(slug = "a/b c")

            assertEquals("/api/v1/collections/a%2Fb%20c", requests.single().url.encodedPath)
        }

    @Test
    fun `a campaign that is not live is NOT_FOUND`() =
        runTest {
            val result = service(NOT_FOUND, HttpStatusCode.NotFound).collection(slug = SLUG)

            assertEquals(ApiErrorCodes.NOT_FOUND, assertIs<AppError.Api>(assertIs<AppResult.Failure>(result).error).code)
        }

    private companion object {
        const val BASE_URL = "http://10.0.2.2:8084/api/v1/"
        const val SLUG = "all-in-trips"

        const val CARD = """{"slug":"burullus-dawn","title":"الفجر على بحيرة البرلس","durationLabel":"05:00 → 22:00",
            "price":{"amount":450,"currency":"EGP"},"categories":["on_the_boat"]}"""

        const val FULL = """{"success":true,"data":{"slug":"all-in-trips","title":"الأتوبيس والمرشد والغدا، كله شامل",
            "text":"كل رحلة هنا فيها الأتوبيس من القاهرة ومرشد وغدا.",
            "hero":{"url":"https://cdn.seero.eg/c/all-in.jpg","width":1600,"height":900,"lqip":"data:image/webp;base64,UklGR"},
            "startsAt":"2026-11-01T00:00:00+02:00","shareUrl":"https://seero.eg/c/all-in-trips",
            "trips":{"items":[$CARD],"page":1,"size":20,"totalItems":21,"totalPages":2}},"error":null}"""

        const val MINIMAL = """{"success":true,"data":{"slug":"all-in-trips","title":"All in",
            "shareUrl":"https://seero.eg/c/all-in-trips","trips":{"items":[],"page":0,"size":20,"totalItems":0,"totalPages":0}},
            "error":null}"""

        const val NOT_FOUND = """{"success":false,"data":null,"error":{"code":"NOT_FOUND","message":"No such collection"}}"""
    }
}

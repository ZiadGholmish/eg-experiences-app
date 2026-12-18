package eg.seero.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSURLCache
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLSessionConfiguration
import platform.posix.getenv
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * MO-M1 review #1: the API's iOS sessions keep no system HTTP cache, so a booking or boarding code answered
 * `private, no-cache` never lands in the app's `Cache.db`.
 */
@OptIn(ExperimentalForeignApi::class)
class NoUrlCacheTest {
    @Test
    fun `the API session has no URL cache`() {
        val configuration = NSURLSessionConfiguration.defaultSessionConfiguration()
        assertNotNull(configuration.URLCache, "the default the Darwin engine starts from has one: the shared cache")

        configuration.withoutUrlCache()

        assertNull(configuration.URLCache)
    }

    /**
     * Against a real server, when `SEERO_CACHE_PROBE_URL` is given (simctl passes `SIMCTL_CHILD_SEERO_CACHE_PROBE_URL` in;
     * e.g. a local server answering `/api/v1/me/bookings` with `Cache-Control: private, no-cache`): a default Darwin
     * client leaves the answer in the shared cache (the bug), the app's client does not. Without the variable there is no
     * server to ask, and it checks nothing.
     */
    @Test
    fun `against a real server - the default session caches the answer - the app's does not`() =
        runBlocking {
            val url = getenv("SEERO_CACHE_PROBE_URL")?.toKString() ?: return@runBlocking
            println("Cache.db lives under ${NSHomeDirectory()}/Library/Caches")
            val request = NSURLRequest.requestWithURL(requireNotNull(NSURL.URLWithString(url)))
            val cache = NSURLCache.sharedURLCache
            cache.removeAllCachedResponses()

            HttpClient(Darwin).use { it.get(url).bodyAsText() }
            delay(CACHE_WRITE_MS)
            assertNotNull(cache.cachedResponseForRequest(request), "the default session stores it (what the fix prevents)")

            cache.removeAllCachedResponses()
            HttpClient(Darwin) { platformHttp() }.use { it.get(url).bodyAsText() }
            delay(CACHE_WRITE_MS)
            assertNull(cache.cachedResponseForRequest(request), "the app's session stores nothing")
        }

    private companion object {
        /** NSURLCache writes after the response is handed over. */
        const val CACHE_WRITE_MS = 1_500L
    }
}

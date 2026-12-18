package eg.seero.core.network

import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.DarwinClientEngineConfig
import platform.Foundation.NSURLCache
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSUserDefaults

internal actual fun HttpClientConfig<*>.platformHttp() {
    forgetCachedAnswersOnce()
    engine {
        // Only when the client builds its own Darwin engine; a test's MockEngine has nothing to configure.
        (this as? DarwinClientEngineConfig)?.configureSession { withoutUrlCache() }
    }
}

/**
 * No `NSURLCache` for the session: Ktor's Darwin engine starts from the default configuration, whose shared cache stores
 * any answer its `Cache-Control` allows (Ktor's per-request `ReloadIgnoringCacheData` only stops reading it). Our own
 * `If-None-Match` (core:database's tags) is all the revalidation the app does.
 */
internal fun NSURLSessionConfiguration.withoutUrlCache() {
    setURLCache(null)
}

/**
 * Builds before MO-M1's review fix let the shared cache store API answers (bookings, boarding codes). Emptied once, the
 * first launch with this build; nothing of the API's is written there after. Other users of the shared cache (image
 * loads through the default session) simply load again.
 */
private fun forgetCachedAnswersOnce() {
    val defaults = NSUserDefaults.standardUserDefaults
    if (defaults.boolForKey(URL_CACHE_CLEARED_KEY)) return
    NSURLCache.sharedURLCache.removeAllCachedResponses()
    defaults.setBool(true, forKey = URL_CACHE_CLEARED_KEY)
}

private const val URL_CACHE_CLEARED_KEY = "seero.urlCacheCleared.moM1"

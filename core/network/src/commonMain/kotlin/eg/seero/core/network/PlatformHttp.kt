package eg.seero.core.network

import io.ktor.client.HttpClientConfig

/**
 * What the platform's HTTP engine needs beyond Ktor's defaults, applied to every client the factory builds (MO-M1 review
 * #1). iOS: no system HTTP cache. The API's personal answers (`private, no-cache` since MO-B1: My trips, a booking, its
 * boarding code) would otherwise be written to the app's `Cache.db`, which sign-out never clears; the phone keeps them
 * only in core:database and core:datastore, which it does clear. Android: nothing (OkHttp has no cache unless given one).
 */
internal expect fun HttpClientConfig<*>.platformHttp()

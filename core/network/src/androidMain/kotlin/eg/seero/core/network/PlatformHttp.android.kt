package eg.seero.core.network

import io.ktor.client.HttpClientConfig

/** OkHttp keeps no HTTP cache unless one is set, and the app sets none. */
internal actual fun HttpClientConfig<*>.platformHttp() = Unit

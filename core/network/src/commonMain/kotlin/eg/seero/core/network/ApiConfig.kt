package eg.seero.core.network

/**
 * Everything the HTTP client needs that only the app module knows.
 *
 * [baseUrl] comes from a `BuildConfig` field on Android and from the Xcode
 * configuration on iOS, so it cannot be a constant in this module.
 */
data class ApiConfig(
    val baseUrl: String,
    val isDebug: Boolean,
    /**
     * The build's store version (MU-B1: Android's `versionName`, iOS's `CFBundleShortVersionString`), sent as
     * `X-App-Version` with `X-App-Platform` on every call. Null or unreadable: neither header is sent, and the server
     * never gates such a call.
     */
    val appVersion: String? = null,
)

/**
 * Supplies the language tag for the `Accept-Language` header on every request.
 *
 * A function rather than a value because the user can switch language inside
 * the app, and the next request has to carry the new one.
 */
fun interface LanguageTagProvider {
    fun currentLanguageTag(): String
}

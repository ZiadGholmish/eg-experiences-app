package eg.seero.feature.settings.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.Conditional
import eg.seero.core.network.callApiConditional
import eg.seero.feature.settings.model.AppConfigDto
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlin.time.Instant

/** `getAppConfig`'s answer and when the server gave it (its `Date`; a cache keeps the origin's), null when absent. */
internal data class ServedConfig(
    val config: AppConfigDto,
    val serverTime: Instant?,
)

/** The server's app versions for one platform (MU-M1): [AppConfigApiService], or a test's fake. */
internal fun interface AppConfigSource {
    suspend fun config(platform: String): AppResult<ServedConfig>
}

/** openapi `getAppConfig` (MU-B1): public, never refused with 426 itself, so a blocked app can still ask. */
internal class AppConfigApiService(
    private val client: HttpClient,
) : AppConfigSource {
    // Read as a conditional answer for its `Date`; no `If-None-Match` is sent, so the server never answers 304.
    override suspend fun config(platform: String): AppResult<ServedConfig> =
        when (val result = callApiConditional<AppConfigDto> { client.get("app/config") { parameter("platform", platform) } }) {
            is AppResult.Failure -> result
            is AppResult.Success ->
                when (val answer = result.data) {
                    is Conditional.Fresh -> AppResult.Success(ServedConfig(answer.data, answer.serverTime))
                    is Conditional.NotModified -> AppResult.Failure(AppError.Unknown("getAppConfig answered 304 unasked"))
                }
        }
}

package eg.seero.core.network.version

import eg.seero.core.network.ApiEnvelope
import eg.seero.core.network.serverTime
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Raises [signal] on every 426 (MU-B1), with the store link the body names. Watches responses only: the call still
 * reaches its caller as the failure `callApi` makes of it (`UPGRADE_REQUIRED`), so a screen that keeps a stored answer
 * (an offline ticket) goes on showing it. Ktor 3 keeps a response body in memory, so reading it here leaves it whole
 * for `callApi`.
 */
internal fun upgradeRequiredObserver(
    signal: UpgradeRequiredSignal,
    json: Json,
) = createClientPlugin("UpgradeRequiredObserver") {
    onResponse { response ->
        if (response.status != HttpStatusCode.UpgradeRequired) return@onResponse
        val storeUrl =
            try {
                json.decodeFromString<ApiEnvelope<JsonElement>>(response.bodyAsText()).error?.storeUrl
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SerializationException) {
                // Not the contract's envelope (a proxy's page): still a refusal, the app's own store page is the way out.
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IOException) {
                null
            }
        signal.raise(storeUrl?.takeIf { it.isNotBlank() }, response.serverTime())
    }
}

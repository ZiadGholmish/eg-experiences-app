package eg.seero.core.network.version

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Instant

/**
 * The server refused this build (MU-B1: 426 `UPGRADE_REQUIRED` on any call but `getAppConfig`). One per app (Koin): every
 * client raises it from the response itself, whichever screen made the call, so the app-level update gate hears of it
 * without each repository reporting it. Kept in memory only: the next launch asks the server again.
 */
class UpgradeRequiredSignal {
    private val _required = MutableStateFlow<UpgradeRequired?>(null)

    /** The last refusal, or null while none came (or the server's config since said this build may pass). */
    val required: StateFlow<UpgradeRequired?> = _required.asStateFlow()

    fun raise(
        storeUrl: String?,
        serverTime: Instant? = null,
    ) {
        val earlier = _required.value
        // A refusal without a store link does not drop one an earlier refusal gave; the latest refusal's time counts.
        _required.value = UpgradeRequired(storeUrl ?: earlier?.storeUrl, serverTime ?: earlier?.serverTime)
    }

    /**
     * The server's config, as of [configTime] (its `Date`), says this build may pass again. Cleared only when that answer
     * is newer than the last refusal: `getAppConfig` is cacheable (`max-age=300, public`), so a cache could still hand out
     * the answer from before the minimum was raised, and clearing on it would lift the gate until the next 426. Without
     * either time (a server that sends no `Date`) the answer is taken as it is.
     */
    fun clear(configTime: Instant? = null) {
        val refused = _required.value ?: return
        val refusedAt = refused.serverTime
        if (refusedAt != null && configTime != null && configTime <= refusedAt) return
        _required.value = null
    }
}

/**
 * A 426 `UPGRADE_REQUIRED`: [storeUrl] is the store page the server named (`error.storeUrl`), null when it named none;
 * [serverTime] the response's `Date`, null when absent.
 */
data class UpgradeRequired(
    val storeUrl: String?,
    val serverTime: Instant? = null,
)

/** The two headers every call carries (openapi `AppPlatform`, `AppVersion`). */
object AppVersionHeaders {
    const val PLATFORM = "X-App-Platform"
    const val VERSION = "X-App-Version"
}

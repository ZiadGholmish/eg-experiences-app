package eg.seero.feature.settings.data

import co.touchlab.kermit.Logger
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.UpdateOfferStore
import eg.seero.core.network.version.StoreVersion
import eg.seero.core.network.version.UpgradeRequired
import eg.seero.core.network.version.UpgradeRequiredSignal
import eg.seero.feature.settings.model.AppConfigDto
import eg.seero.feature.settings.navigation.AppUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.io.IOException
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Where the app stands against the server's versions (MU-M1). */
internal sealed interface AppUpdateState {
    /** Nothing forced, nothing offered (or the offer already answered). */
    data object None : AppUpdateState

    /** A newer version is out ([version], as the server names it): the banner, once per version. */
    data class Offered(
        val version: String,
        val storeUrl: String?,
    ) : AppUpdateState

    /** This build is below the minimum: only the update screen (and the offline tickets). */
    data class Required(
        val storeUrl: String?,
    ) : AppUpdateState
}

/**
 * The app-level update state (MU-M1), one per app (Koin): a 426 from any call ([UpgradeRequiredSignal], raised by
 * core:network's clients) or the server's config ([AppConfigApiService], read on launch and on resume, at most hourly)
 * below the minimum means [AppUpdateState.Required]; below the newest version, [AppUpdateState.Offered] until the
 * traveller answers that version's banner ([UpdateOfferStore]).
 *
 * The forced state is kept in memory only: each launch asks the server again. While blocked, every resume asks (no
 * hourly wait), so a minimum lowered on the server lets the app through as soon as it comes back to the front.
 */
internal class AppUpdateController(
    private val api: AppConfigSource,
    private val signal: UpgradeRequiredSignal,
    private val offers: UpdateOfferStore,
    appVersion: String?,
    private val platform: String,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) : AppUpdates {
    private val current = StoreVersion.parse(appVersion)
    private val config = MutableStateFlow<AppConfigDto?>(null)

    // Written on the controller's scope, read on the caller's thread (a resume).
    @Volatile private var checkedAt: Instant? = null

    @Volatile private var checking: Job? = null

    // While something draws it (a root's update screen, banner or the tab state): the answered version is read from the
    // preferences file only then, never just because the graph was built. A store that cannot be read offers as if
    // nothing was answered, rather than failing the app.
    val state: StateFlow<AppUpdateState> =
        combine(signal.required, config, offers.answeredVersion.catch { emit(null) }) { refused, served, answered ->
            resolve(refused, served, answered)
        }.stateIn(scope, SharingStarted.WhileSubscribed(), AppUpdateState.None)

    override val blocked: StateFlow<Boolean> =
        state.map { it is AppUpdateState.Required }.stateIn(scope, SharingStarted.WhileSubscribed(), false)

    override fun check() {
        if (checking?.isActive == true) return
        val now = clock.now()
        val recent = checkedAt?.let { now - it < CHECK_EVERY } == true
        // From the inputs, not [state]: a 426 that just came may not have reached it yet, and nothing may be drawing it.
        val blockedNow = signal.required.value != null || below(config.value?.minVersion)
        if (recent && !blockedNow) return
        checking =
            scope.launch {
                // A failed read (no signal) changes nothing: the next launch or resume asks again.
                val served = (api.config(platform) as? AppResult.Success)?.data ?: return@launch
                checkedAt = now
                config.value = served.config
                // The server says this build may pass (its minimum lowered or cleared): an earlier 426 no longer stands,
                // if this answer is newer than it (the signal checks; a cached answer may be from before the raise).
                if (!below(served.config.minVersion)) signal.clear(served.serverTime)
            }
    }

    /** The traveller answered [version]'s banner ("Update" or "Not now"): it does not show again for that version. */
    fun answerOffer(version: String) {
        scope.launch {
            try {
                offers.answer(version)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failed: IOException) {
                // The preferences file could not be written: the banner may show again next launch, which is all it costs.
                Logger.withTag(LOG_TAG).w(failed) { "The answered update offer could not be kept" }
            }
        }
    }

    private fun resolve(
        refused: UpgradeRequired?,
        served: AppConfigDto?,
        answered: String?,
    ): AppUpdateState {
        val storeUrl = served?.storeUrl ?: refused?.storeUrl
        if (refused != null || below(served?.minVersion)) return AppUpdateState.Required(storeUrl)
        val latest = served?.latestVersion
        return if (latest != null && below(latest) && latest != answered) {
            AppUpdateState.Offered(latest, storeUrl)
        } else {
            AppUpdateState.None
        }
    }

    /** Whether this build is below [version]; never when either cannot be read (the server does not gate those either). */
    private fun below(version: String?): Boolean {
        val wanted = StoreVersion.parse(version) ?: return false
        return current != null && current < wanted
    }

    companion object {
        /** openapi `getAppConfig`: "on launch and on resume (at most hourly)". */
        val CHECK_EVERY: Duration = 1.hours

        private const val LOG_TAG = "AppUpdates"
    }
}

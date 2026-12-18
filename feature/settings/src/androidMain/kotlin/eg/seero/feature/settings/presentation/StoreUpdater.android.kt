package eg.seero.feature.settings.presentation

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import co.touchlab.kermit.Logger
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.android.play.core.ktx.requestAppUpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Google Play In-App Updates (MU-M1): immediate for the forced update, flexible for the offered one. Play updates only an
 * install it made; anything else (a build installed by hand, no Play Store, Play answering nothing to update yet) opens
 * the store page instead, the server's or this app's own Play listing.
 */
@Composable
internal actual fun rememberStoreUpdater(): StoreUpdater {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val manager = remember(context) { PlayUpdates.manager(context) }
    // Play's own screens report back here; nothing to do on the result: the gate stays until the new build runs.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    // Once per process, not on every return to a tab root (review MU-M1 #5): the listener keeps it current after that.
    LaunchedEffect(manager) { PlayUpdates.checkDownloadedOnce(manager) }
    val playListing = "$PLAY_LISTING${context.packageName}"
    return remember(manager, launcher, uriHandler, scope, playListing) {
        PlayStoreUpdater(manager, launcher, uriHandler, scope, playListing)
    }
}

/**
 * One per process: Play's manager on the application context, its install listener registered once for the process's
 * life, and whether a flexible update has downloaded. Touched from the main thread only (composition and Play's
 * callbacks, which arrive on it).
 */
private object PlayUpdates {
    private var manager: AppUpdateManager? = null
    private var downloadChecked = false

    val downloaded = mutableStateOf(false)

    fun manager(context: Context): AppUpdateManager =
        manager ?: AppUpdateManagerFactory.create(context.applicationContext).also { created ->
            manager = created
            created.registerListener(
                InstallStateUpdatedListener { state -> if (state.installStatus() == InstallStatus.DOWNLOADED) downloaded.value = true },
            )
        }

    /** A flexible update that finished downloading while the app was away still waits for its restart. */
    suspend fun checkDownloadedOnce(manager: AppUpdateManager) {
        if (downloadChecked) return
        downloadChecked = true
        playCall { manager.requestAppUpdateInfo() }?.let { if (it.installStatus() == InstallStatus.DOWNLOADED) downloaded.value = true }
    }
}

private class PlayStoreUpdater(
    private val manager: AppUpdateManager,
    private val launcher: ActivityResultLauncher<IntentSenderRequest>,
    private val uriHandler: UriHandler,
    private val scope: CoroutineScope,
    private val playListing: String,
) : StoreUpdater {
    override val downloaded: Boolean by PlayUpdates.downloaded

    override fun update(
        immediate: Boolean,
        storeUrl: String?,
    ) {
        val type = if (immediate) AppUpdateType.IMMEDIATE else AppUpdateType.FLEXIBLE
        scope.launch {
            val info = playCall { manager.requestAppUpdateInfo() }
            val started =
                info != null &&
                    info.isUpdateTypeAllowed(type) &&
                    info.updateAvailability() in STARTABLE &&
                    start(info, type)
            if (!started) openStore(storeUrl ?: playListing)
        }
    }

    override fun install() {
        manager.completeUpdate()
    }

    override fun resumeInterrupted() {
        scope.launch {
            val info = playCall { manager.requestAppUpdateInfo() } ?: return@launch
            if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) start(info, AppUpdateType.IMMEDIATE)
        }
    }

    private suspend fun start(
        info: AppUpdateInfo,
        type: Int,
    ): Boolean = playCall { manager.startUpdateFlowForResult(info, launcher, AppUpdateOptions.newBuilder(type).build()) } == true

    private fun openStore(url: String) {
        try {
            uriHandler.openUri(url)
        } catch (noStore: ActivityNotFoundException) {
            Logger.withTag(LOG_TAG).w(noStore) { "Nothing opens the store page" }
        } catch (refused: IllegalArgumentException) {
            Logger.withTag(LOG_TAG).w(refused) { "The store page did not open" }
        }
    }
}

/**
 * [block] against Play, or null when Play cannot answer: an install Play did not make, no Play Store, no account. Play's
 * task failures arrive as its `InstallException`, an `ApiException`: a **checked** exception, so catching only
 * `RuntimeException` let it through and crashed every sideloaded, emulator and Play-less install at launch (GAP-M0,
 * 17 Dec 2026 run). Anything Play throws means "open the store page instead"; a cancelled coroutine stays cancelled.
 */
@Suppress(
    // Play reports failures as its own checked ApiException subclasses as well as runtime ones; all mean the same here.
    "TooGenericExceptionCaught",
)
internal suspend fun <T> playCall(block: suspend () -> T): T? =
    try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failed: Exception) {
        Logger.withTag(LOG_TAG).i { "Play cannot update this install: ${failed::class.simpleName}" }
        null
    }

/** Play has an update for this install, or an immediate one it started is still under way (resumed, not restarted). */
private val STARTABLE = setOf(UpdateAvailability.UPDATE_AVAILABLE, UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS)

/** This app's own Play listing, when the server names no store page. */
private const val PLAY_LISTING = "https://play.google.com/store/apps/details?id="
private const val LOG_TAG = "StoreUpdater"

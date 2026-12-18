package eg.seero.feature.settings.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import co.touchlab.kermit.Logger

/** iOS has no in-app update: the App Store page opens, and the App Store installs the update. */
@Composable
internal actual fun rememberStoreUpdater(): StoreUpdater {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) { AppStoreUpdater(uriHandler) }
}

private class AppStoreUpdater(
    private val uriHandler: UriHandler,
) : StoreUpdater {
    override val downloaded: Boolean = false

    override fun update(
        immediate: Boolean,
        storeUrl: String?,
    ) {
        try {
            uriHandler.openUri(storeUrl ?: APP_STORE)
        } catch (refused: IllegalArgumentException) {
            Logger.withTag(LOG_TAG).w(refused) { "The App Store link did not open" }
        }
    }

    override fun install() = Unit

    override fun resumeInterrupted() = Unit

    private companion object {
        /**
         * The App Store app itself, when the server names no page (`APP_STORE_URL_IOS` unset): the app has no App Store id
         * of its own to build one from until it is listed. The traveller finds Seero from there.
         */
        const val APP_STORE = "itms-apps://apps.apple.com"
        const val LOG_TAG = "StoreUpdater"
    }
}

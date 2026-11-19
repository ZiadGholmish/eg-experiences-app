package eg.bahr.feature.triplisting.presentation

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import co.touchlab.kermit.Logger

/** The system's share chooser (`ACTION_SEND`, `text/plain`): the app names no target and needs no permission. */
@Composable
internal actual fun rememberLinkSharer(): LinkSharer {
    val context = LocalContext.current
    return remember(context) { IntentLinkSharer(context) }
}

private class IntentLinkSharer(
    private val context: Context,
) : LinkSharer {
    // The chooser is a bottom sheet on every Android device: it points at nothing.
    override fun share(
        url: String,
        anchor: Rect?,
    ) {
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = MIME_TEXT
                putExtra(Intent.EXTRA_TEXT, url)
            }
        val chooser =
            Intent.createChooser(send, null).apply {
                // Outside an Activity (never expected from a screen) a new task is the only way to start one.
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        try {
            context.startActivity(chooser)
        } catch (nothing: ActivityNotFoundException) {
            // The chooser itself is the system's and always there; logged rather than crashing if a device lacks it.
            Logger.withTag(LOG_TAG).w(nothing) { "No share sheet" }
        }
    }

    private companion object {
        const val MIME_TEXT = "text/plain"
        const val LOG_TAG = "ShareLink"
    }
}

package eg.seero.core.designsystem.platform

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
actual fun rememberShareSheet(): ShareSheet {
    val context = LocalContext.current
    return remember(context) { IntentShareSheet(context) }
}

private class IntentShareSheet(
    private val context: Context,
) : ShareSheet {
    // The chooser is a bottom sheet on every Android device: it points at nothing. A link and text go the same way.
    override fun shareLink(
        url: String,
        anchor: Rect?,
    ) = send(url)

    override fun shareText(
        text: String,
        anchor: Rect?,
    ) = send(text)

    private fun send(text: String) {
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = MIME_TEXT
                putExtra(Intent.EXTRA_TEXT, text)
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
        const val LOG_TAG = "ShareSheet"
    }
}

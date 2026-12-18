package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberClipboardReader(): ClipboardReader {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    return remember(clipboard, context) {
        ClipboardReader {
            val clip = clipboard.getClipEntry()?.clipData
            // A copied link may come as a URI item rather than text: coerceToText gives either as text.
            clip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(context)
                ?.toString()
        }
    }
}

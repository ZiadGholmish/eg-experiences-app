package eg.seero.feature.guide.presentation.components

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard

@Composable
internal actual fun rememberClipboardWriter(): ClipboardWriter {
    val clipboard = LocalClipboard.current
    return remember(clipboard) {
        ClipboardWriter { text -> clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(CLIP_LABEL, text))) }
    }
}

/** The clip's label, which only the system's clipboard editor may show; the code itself is what is pasted. */
private const val CLIP_LABEL = "Seero"

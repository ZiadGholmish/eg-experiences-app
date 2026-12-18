package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import platform.UIKit.UIPasteboard

@Composable
internal actual fun rememberClipboardReader(): ClipboardReader =
    remember {
        // A copied link may sit on the pasteboard as a URL only: fall back to it when there is no string.
        ClipboardReader { UIPasteboard.generalPasteboard.string ?: UIPasteboard.generalPasteboard.URL?.absoluteString }
    }

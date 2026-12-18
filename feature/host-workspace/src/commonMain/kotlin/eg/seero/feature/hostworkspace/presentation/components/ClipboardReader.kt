package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.runtime.Composable

/**
 * The clipboard's plain text, read only when asked (the host's tap on "Paste", MW2-M1), never ahead: iOS asks the user
 * before an app reads what another app copied, and Android shows a "pasted" toast. Null when there is no text.
 * Compose's common `ClipEntry` has no text accessor, so each platform reads its own clipboard.
 */
internal fun interface ClipboardReader {
    suspend fun read(): String?
}

@Composable
internal expect fun rememberClipboardReader(): ClipboardReader

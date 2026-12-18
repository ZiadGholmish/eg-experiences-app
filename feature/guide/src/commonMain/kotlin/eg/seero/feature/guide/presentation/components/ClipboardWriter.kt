package eg.seero.feature.guide.presentation.components

import androidx.compose.runtime.Composable

/**
 * Puts plain text on the clipboard (the guide's invite code, MG-M1). Compose's common `ClipEntry` cannot be built from
 * text in common code, so each platform writes its own clipboard. Private to this feature until a second caller.
 */
internal fun interface ClipboardWriter {
    suspend fun write(text: String)
}

@Composable
internal expect fun rememberClipboardWriter(): ClipboardWriter

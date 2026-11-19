package eg.bahr.feature.triplisting.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect

/**
 * The platform's share sheet for a link (MC-M1: a campaign's `shareUrl`). No Google/AndroidX library shares from
 * common code on both platforms, so each side calls its own: Android's chooser, iOS's `UIActivityViewController`.
 * Private to this feature until a second caller (the trip page's Share) needs it.
 */
internal fun interface LinkSharer {
    /**
     * [anchor]: the tapped button's bounds in the Compose root, in pixels. iPad shows the sheet as a popover pointing
     * at it (MC-M1 review #3); the phones ignore it.
     */
    fun share(
        url: String,
        anchor: Rect?,
    )
}

@Composable
internal expect fun rememberLinkSharer(): LinkSharer

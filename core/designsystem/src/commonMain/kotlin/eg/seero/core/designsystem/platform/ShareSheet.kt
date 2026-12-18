package eg.seero.core.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect

/**
 * The platform's share sheet (MC-M1: a campaign's `shareUrl`; MG-M1: a guide's invite code). No Google/AndroidX library
 * shares from common code on both platforms, so each side calls its own: Android's chooser, iOS's
 * `UIActivityViewController`. In the design system since MG-M1, its second caller.
 *
 * [anchor] on both calls: the tapped button's bounds in the Compose root, in pixels. iPad shows the sheet as a popover
 * pointing at it (MC-M1 review #3); the phones ignore it.
 */
interface ShareSheet {
    /** A link: on iOS it goes as a URL, so targets offer it as a link (a preview, "Open in"). */
    fun shareLink(
        url: String,
        anchor: Rect?,
    )

    /** Plain text: on iOS it goes as a string, even when it happens to parse as a (relative) URL. */
    fun shareText(
        text: String,
        anchor: Rect?,
    )
}

@Composable
expect fun rememberShareSheet(): ShareSheet

package eg.seero.core.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

/** The system share sheet (`UIActivityViewController`): a link as a URL, so targets offer it as a link; text as a string. */
@Composable
actual fun rememberShareSheet(): ShareSheet {
    val host = LocalUIViewController.current
    // Compose measures in pixels; UIKit lays out in points, and the Compose density is the screen's scale.
    val scale = LocalDensity.current.density
    return remember(host, scale) { ActivityShareSheet(host, scale) }
}

private class ActivityShareSheet(
    private val host: UIViewController,
    private val scale: Float,
) : ShareSheet {
    override fun shareLink(
        url: String,
        anchor: Rect?,
    ) = present(NSURL.URLWithString(url) ?: url, anchor)

    override fun shareText(
        text: String,
        anchor: Rect?,
    ) = present(text, anchor)

    @OptIn(ExperimentalForeignApi::class)
    private fun present(
        item: Any,
        anchor: Rect?,
    ) {
        val sheet = UIActivityViewController(activityItems = listOf(item), applicationActivities = null)
        // On iPad the sheet is a popover and must be anchored, or UIKit throws; on iPhone this is ignored. It points at
        // the Share button in the Compose root's view (MC-M1 review #3), or that view's top right corner
        // (where the bar's end is in English) when the bounds are unknown.
        sheet.popoverPresentationController?.let { popover ->
            val view = host.view
            popover.sourceView = view
            popover.sourceRect =
                if (anchor != null) {
                    CGRectMake(
                        (anchor.left / scale).toDouble(),
                        (anchor.top / scale).toDouble(),
                        (anchor.width / scale).toDouble(),
                        (anchor.height / scale).toDouble(),
                    )
                } else {
                    view.bounds.useContents { CGRectMake(size.width, 0.0, 0.0, 0.0) }
                }
        }
        topmost(host).presentViewController(sheet, animated = true, completion = null)
    }
}

/** What is on screen: a sheet already shown over the root is presented from. */
private fun topmost(root: UIViewController): UIViewController {
    var top = root
    while (true) top = top.presentedViewController ?: return top
}

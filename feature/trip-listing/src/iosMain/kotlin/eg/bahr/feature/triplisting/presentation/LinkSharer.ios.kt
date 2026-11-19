package eg.bahr.feature.triplisting.presentation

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

/** The system share sheet (`UIActivityViewController`) with the link as a URL, so targets offer it as a link. */
@Composable
internal actual fun rememberLinkSharer(): LinkSharer {
    val host = LocalUIViewController.current
    // Compose measures in pixels; UIKit lays out in points, and the Compose density is the screen's scale.
    val scale = LocalDensity.current.density
    return remember(host, scale) { ActivitySheetLinkSharer(host, scale) }
}

private class ActivitySheetLinkSharer(
    private val host: UIViewController,
    private val scale: Float,
) : LinkSharer {
    @OptIn(ExperimentalForeignApi::class)
    override fun share(
        url: String,
        anchor: Rect?,
    ) {
        val item: Any = NSURL.URLWithString(url) ?: url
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

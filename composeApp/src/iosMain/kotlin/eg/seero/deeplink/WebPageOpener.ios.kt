package eg.seero.deeplink

import co.touchlab.kermit.Logger
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

/**
 * Safari's sheet over the app (MDL-M2), presented from the topmost screen. Not `openURL`: the app claims `/b/` in its
 * associated domains, and a sheet never routes a page back to the app that owns it.
 */
internal actual fun platformWebPageOpener(): WebPageOpener = WebPageOpener(::openInSafari)

private fun openInSafari(url: String) {
    val page = NSURL.URLWithString(url) ?: return
    val top = topViewController()
    if (top == null) {
        log.w { "No screen to show a booking page over" }
        return
    }
    top.presentViewController(SFSafariViewController(uRL = page), animated = true, completion = null)
}

/** The key window's root, then down whatever it presents (a sheet, the tab host's own presentations). */
private fun topViewController(): UIViewController? {
    val windows =
        UIApplication.sharedApplication.connectedScenes
            .mapNotNull { it as? UIWindowScene }
            .flatMap { scene -> scene.windows.mapNotNull { it as? UIWindow } }
    var top = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController ?: return null
    while (true) top = top.presentedViewController ?: return top
}

private val log = Logger.withTag("WebPageOpener")

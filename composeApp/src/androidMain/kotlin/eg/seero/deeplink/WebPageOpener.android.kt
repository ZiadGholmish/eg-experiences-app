package eg.seero.deeplink

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import org.koin.core.context.GlobalContext

/**
 * A browser chosen by package (MDL-M2): the phone's default browser when there is one, else the first browser found,
 * never this app, whose App Links filter claims the very page. The browsers are those that open a plain https page
 * nobody verified (`example.invalid`), which App Links cannot claim; the manifest's `<queries>` lets the app see them
 * (Android 11+ package visibility).
 */
internal actual fun platformWebPageOpener(): WebPageOpener = WebPageOpener(::openInBrowser)

private fun openInBrowser(url: String) {
    // The Application context from Koin's androidContext (startApp): opened as a new task, beside the app's.
    val context = GlobalContext.getOrNull()?.getOrNull<Context>() ?: return
    val browser = browserPackage(context)
    if (browser == null) {
        log.w { "No browser for a booking page" }
        return
    }
    val page =
        Intent(Intent.ACTION_VIEW, url.toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(browser)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(page)
    } catch (gone: ActivityNotFoundException) {
        log.w(gone) { "The browser did not open the booking page" }
    }
}

private fun browserPackage(context: Context): String? {
    val probe = Intent(Intent.ACTION_VIEW, BROWSER_PROBE_URL.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
    val packages = context.packageManager
    val browsers =
        packages
            .queryIntentActivities(probe, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
    // With no default set this is the system's chooser ("android"), which is not in the list.
    val default = packages.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    return default?.takeIf { it in browsers } ?: browsers.firstOrNull()
}

/** A page no app can claim (`.invalid` is reserved, RFC 2606): only browsers answer it. */
private const val BROWSER_PROBE_URL = "https://example.invalid/"

private val log = Logger.withTag("WebPageOpener")

package eg.seero

import android.annotation.SuppressLint
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.net.toUri
import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.push.PushChannel
import eg.seero.core.common.theme.AppAppearance
import eg.seero.core.database.di.SEERO_DATABASE_FILE
import eg.seero.core.datastore.APP_PREFERENCES_FILE
import eg.seero.core.datastore.AppSettingsStore
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.connectivity.AndroidConnectivity
import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.deeplink.isPaymentReturn
import eg.seero.di.AppLinkConfig
import eg.seero.di.IMAGE_CACHE_DIRECTORY
import eg.seero.di.initKoin
import eg.seero.di.onAppForeground
import eg.seero.di.seedStoredAppearance
import eg.seero.di.startInstallRegistration
import eg.seero.feature.auth.di.AuthConfig
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.di.HoldReminder
import eg.seero.feature.booking.di.HoldReminders
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import eg.seero.feature.notifications.navigation.UnreadAlerts
import eg.seero.push.PUSH_REF
import eg.seero.push.PUSH_TYPE
import eg.seero.testing.exposeTestTags
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.GlobalContext
import org.koin.dsl.module

/**
 * The Android entry points `:androidApp` calls (M3-M13), as iOS's `startApp` / `onDeepLink` are for Swift. The
 * application module holds only the manifest, BuildConfig and the `Application`/`Activity` shells, so it depends on
 * this module alone (seero-modularization: `:androidApp → :composeApp`); the wiring that needs `core:*` and
 * `feature:*` stays here. Plain values in, no module types: [startApp]'s parameters are BuildConfig's fields.
 *
 * Starts Koin with the per-flavor values ([appLinkHost]/[appLinkAllowsHttp]: the same values as the manifest's App
 * Links intent filter; [googleServerClientId] and [allowFakeSignIn]: Sign in with Google, fake sign-in on the local
 * flavor only, M3-M0), then follows the stored appearance. [paymentReturnUrl] is where the hosted checkout returns
 * (M3-M1; the manifest's `<application id>://checkout` filter); empty sends none. [appVersion] is the build's
 * `versionName` (MU-M1: `X-App-Version`; a flavor's `-local`/`-dev` suffix is ignored, as the server ignores it).
 */
fun Application.startApp(
    baseUrl: String,
    isDebug: Boolean,
    appVersion: String,
    appLinkHost: String,
    appLinkAllowsHttp: Boolean,
    googleServerClientId: String,
    allowFakeSignIn: Boolean,
    pushChannelId: String,
    pushChannelName: String,
    pushSmallIcon: Int,
    holdReminderReceiver: Class<out BroadcastReceiver>,
    paymentReturnUrl: String,
) {
    paymentReturnUrlInUse = paymentReturnUrl
    // Maestro (ME-3) finds composables by test tag in debug builds only.
    exposeTestTags = isDebug
    pushChannelIdInUse = pushChannelId
    pushSmallIconInUse = pushSmallIcon
    val push = AndroidPush.start(this, appScope, pushChannelId, pushChannelName)
    val holdReminders = AndroidHoldReminders(this, holdReminderReceiver).also { holdRemindersInUse = it }
    initKoin(
        api = ApiConfig(baseUrl = baseUrl, isDebug = isDebug, appVersion = appVersion),
        // The local flavor's web pages are the local api's own (its port, e.g. 8084), MDL-M2; every other flavor's are on 443.
        appLinks =
            AppLinkConfig(
                host = appLinkHost,
                allowsHttp = appLinkAllowsHttp,
                webPort =
                    if (appLinkAllowsHttp) {
                        baseUrl.toUri().port.takeIf {
                            it >
                                0
                        }
                    } else {
                        null
                    },
            ),
        auth = AuthConfig(googleServerClientId = googleServerClientId, allowFakeSignIn = allowFakeSignIn),
        // filesDir is app-private and survives updates; DataStore appends
        // its own file name.
        preferencesPath = { filesDir.resolve(APP_PREFERENCES_FILE).absolutePath },
        // The app's private databases directory, where Android keeps every app's SQLite files.
        databasePath = { getDatabasePath(SEERO_DATABASE_FILE).absolutePath },
        // The app's cache directory: the system may empty it when space runs low, never while the app is running.
        imageCachePath = { cacheDir.resolve(IMAGE_CACHE_DIRECTORY).absolutePath },
    ) {
        androidContext(this@startApp)
        androidLogger()
        // The platform's push (M3-M5): core:network registers the install with its token.
        modules(module { single<PushChannel> { push } })
        // Whether the phone is online (MO-M3): the offline banner, the actions that need the server, the read on reconnect.
        modules(module { single<Connectivity> { AndroidConnectivity(this@startApp) } })
        // The hold reminder (M3-M7), scheduled on the phone: feature:booking decides when.
        modules(module { single<HoldReminders> { holdReminders } })
        // Checkout (M3-M1): where the hosted checkout sends the browser back to.
        modules(module { single { CheckoutConfig(returnUrl = paymentReturnUrl.ifBlank { null }) } })
    }
    followAppearance()
    GlobalContext.get().startInstallRegistration(appScope)
}

/** The process's own scope for what runs as long as the app: the install's registration and the push channel. */
private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** [startApp]'s channel id and monochrome small icon (`:androidApp`'s drawable), for pushes shown while the app is in front. */
private var pushChannelIdInUse = ""
private var pushSmallIconInUse = 0

/** [startApp]'s payment return link: the checkout coming back is not a link to open ([onDeepLink]). */
private var paymentReturnUrlInUse = ""

/** [startApp]'s hold reminders, for a server `hold_expiring` push shown in front (it takes the local one's place). */
@SuppressLint(
    // Holds the Application (startApp's receiver), never an Activity: the process-wide context a static may keep.
    "StaticFieldLeak",
)
private var holdRemindersInUse: AndroidHoldReminders? = null

/**
 * The hold reminder's alarm went off (M3-M7; `:androidApp`'s `HoldReminderReceiver`, which [startApp] named): posted
 * on the default channel, with the monochrome icon, if it still makes sense. The Application has run first, so both
 * are set even in a process the system started only for the alarm.
 */
fun Context.onHoldReminderAlarm(intent: Intent) {
    AndroidHoldReminders.post(this, intent, pushChannelIdInUse, pushSmallIconInUse)
}

/**
 * The activity's intent (launch or `onNewIntent`): a tap on a push the system showed in the background carries the
 * push's data as extras (M3-M5); anything else that is a link is a deep link. True when it was a push.
 */
fun onPushIntent(intent: Intent): Boolean = AndroidPush.openFromExtras(intent)

/** `FirebaseMessagingService.onNewToken` (M3-M5). The token is never logged. */
fun onPushToken(token: String) {
    AndroidPush.onNewToken(token)
}

/** `FirebaseMessagingService.onMessageReceived` while the app is in front (M3-M5): shown as the system would. */
fun Context.onPushMessage(
    title: String?,
    body: String?,
    data: Map<String, String>,
    tag: String?,
) {
    // A server `hold_expiring` for a hold whose reminder is still to come (M3-M7): the push takes its place, once.
    data[PUSH_REF]?.takeIf { data[PUSH_TYPE] == HoldReminder.TYPE }?.let { holdRemindersInUse?.cancelPending(it) }
    AndroidPush.showInForeground(this, pushChannelIdInUse, pushSmallIconInUse, title, body, data, tag)
    // A new item in the inbox: the bell's count, and an open notifications page, read again (M3-M6). It may be about a
    // booking (cancelled, its date called off): My trips' badge is read again too (MV-M15).
    val koin = GlobalContext.getOrNull()
    koin?.getOrNull<UnreadAlerts>()?.onPushReceived()
    koin?.getOrNull<UpcomingTrips>()?.refresh()
}

/**
 * The activity came to the front: the notification permission may have changed in the system settings (M3-M5), a
 * registration that failed offline is tried again (M3-M5 review #2), and the bell's count is read again (M3-M6).
 */
fun onAppForeground() {
    val koin = GlobalContext.getOrNull() ?: return
    koin.onAppForeground(appScope)
}

/** A link the activity received (launch or `onNewIntent`); it waits in the inbox until the Home tab's NavHost opens it. */
fun onDeepLink(url: String) {
    // The hosted checkout returning (M3-M1) only brings the app forward; the held seats re-read the booking on start.
    if (isPaymentReturn(url, paymentReturnUrlInUse)) return
    AppDeepLinkInbox.offer(url)
}

/**
 * Profile → Appearance (M3-M0b) before the first frame (review R4-1): the stored value is read once
 * and seeds the app's [eg.seero.di.AppAppearanceState], which the Compose theme reads, and AppCompat's
 * night mode, which the window and system bars follow (Light: no, Dark: yes, System: the phone's).
 * So a stored Dark starts dark everywhere. A later pick recreates the activity in the new mode, with
 * its state saved.
 */
private fun followAppearance() {
    val koin = GlobalContext.get()
    AppCompatDelegate.setDefaultNightMode(koin.seedStoredAppearance().nightMode())
    // The store's own flow: it starts with the value just applied, then brings each new pick.
    val store = koin.get<AppSettingsStore>()
    MainScope().launch { store.appearance.distinctUntilChanged().collect { AppCompatDelegate.setDefaultNightMode(it.nightMode()) } }
}

private fun AppAppearance.nightMode(): Int =
    when (this) {
        AppAppearance.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
        AppAppearance.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        AppAppearance.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

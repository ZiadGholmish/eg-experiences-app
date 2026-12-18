package eg.seero.feature.settings.presentation

import androidx.compose.runtime.Composable

/**
 * Starts the store update (MU-M1). Android: Google Play In-App Updates, immediate for the forced update and flexible for
 * the offered one, falling back to the store page when Play cannot update this install (a build not installed from Play,
 * no Play Store). iOS: the App Store page.
 */
internal interface StoreUpdater {
    /**
     * Update now: [immediate] for the forced update (Play's full-screen flow), else the offered one (downloads in the
     * background). [storeUrl] is the server's store page; null opens the platform's own page for this app.
     */
    fun update(
        immediate: Boolean,
        storeUrl: String?,
    )

    /** An offered update finished downloading and waits for a restart (Android's flexible flow; never on iOS). */
    val downloaded: Boolean

    /** Restart into the downloaded update ([downloaded]). */
    fun install()

    /**
     * The forced update's screen came to the front: an immediate update Play had started (the app left mid-download) is
     * taken up again, as Play's guidance asks. Nothing on iOS, or when none is under way.
     */
    fun resumeInterrupted()
}

@Composable
internal expect fun rememberStoreUpdater(): StoreUpdater

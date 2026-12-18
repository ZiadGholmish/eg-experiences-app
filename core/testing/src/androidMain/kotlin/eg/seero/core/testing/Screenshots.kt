package eg.seero.core.testing

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.github.takahirom.roborazzi.roborazziSystemPropertyOutputDirectory

/**
 * Captures the whole composition as `<module>/src/androidHostTest/screenshots/<name>.png`
 * (the module's `roborazzi.outputDir`).
 *
 * Names are explicit, not derived from the test method, so one test can capture a series
 * (`trip_list_loaded_ar`, `trip_list_loaded_en`) and a renamed test does not orphan its golden.
 *
 * Under `testAndroidHostTest` this only writes to the build output; `recordRoborazziAndroidHostTest`
 * rewrites the goldens and `verifyRoborazziAndroidHostTest` fails on any pixel difference.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun ComposeContentTestRule.captureScreenshot(name: String) {
    waitForLotties()
    onRoot().captureRoboImage(
        filePath = "${roborazziSystemPropertyOutputDirectory()}/$name.png",
        roborazziOptions = RoborazziOptions(),
    )
}

/**
 * As [captureScreenshot], but the whole screen, every window included. A dialog is a second
 * window (a second compose root), which [captureScreenshot]'s single root cannot show.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun ComposeContentTestRule.captureFullScreen(name: String) {
    waitForLotties()
    captureScreenRoboImage(
        filePath = "${roborazziSystemPropertyOutputDirectory()}/$name.png",
        roborazziOptions = RoborazziOptions(),
    )
}

/**
 * Idle, and no Lottie animation still being read (M6-M4). The design system's player parses its file off the main
 * thread, which idle does not wait for, so a picture that comes with a state (the no-connection traveller on every
 * screen's network error) would be shot as an empty box, or not, by timing. The tag is the design system's
 * `SEERO_LOTTIE_LOADING_TAG`, as a literal: core:testing may not depend on core:designsystem.
 */
private fun ComposeContentTestRule.waitForLotties() {
    waitForIdle()
    val deadline = System.currentTimeMillis() + LOTTIE_LOAD_TIMEOUT_MS
    while (onAllNodesWithTag(SCREENSHOT_LOTTIE_LOADING_TAG, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
        check(System.currentTimeMillis() < deadline) {
            "A Lottie animation was still loading, or failed to load (no fallback), after $LOTTIE_LOAD_TIMEOUT_MS ms"
        }
        // The parsed file reaches the screen on the next frame; a test that holds the clock gets that frame here.
        if (!mainClock.autoAdvance) mainClock.advanceTimeByFrame()
        Thread.sleep(LOTTIE_POLL_MS)
        waitForIdle()
    }
}

/**
 * Turns the system's animations off for this test (Robolectric resets it after each), so `SeeroTheme`'s default
 * reduced motion is on and a Lottie shows its still frame (M6-M4: the no-connection traveller on a screen's network
 * error). Call it before `setContent`. A playing loop would be shot at whatever frame the load finished on.
 */
fun reduceSystemMotion() {
    val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
}

/**
 * The design system's `SEERO_LOTTIE_LOADING_TAG`, repeated: core:testing may not depend on core:designsystem. Public so
 * the design system's `LottieLoadingTagTest` can pin the two together; a rename on one side fails that test.
 */
const val SCREENSHOT_LOTTIE_LOADING_TAG = "seero_lottie_loading"
private const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
private const val LOTTIE_POLL_MS = 10L

package eg.seero.core.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SeeroLottie costs no frames when nothing visibly moves (M3-M8; the iPhone ran hot): a played-once
 * animation stops asking for frames when it rests; a looping one plays while on screen and asks for none
 * while scrolled out of view or with the app in the background; under reduced motion nothing plays.
 * "Asks for frames" is the recomposer's pending work, which includes every coroutine waiting on the next
 * frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class SeeroLottieFramesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun playedOnceStopsAskingForFramesAtRest() {
        show(SeeroLottie.Playback.Once)
        assertTrue(asksForFrames(), "it plays")
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames(), "at rest, no more frames")
    }

    /** MV-M5: the confirmation's celebration rests too (its file is cut at the comp's own end). */
    @Test
    fun bookingConfirmedStopsAskingForFramesAtRest() {
        show(SeeroLottie.Playback.Once, animation = SeeroLottie.Animation.BookingConfirmed)
        assertTrue(asksForFrames(), "it plays")
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames(), "at rest, no more frames")
    }

    /** M3-M8b: the done moments' check, the longest file, rests too. */
    @Test
    fun successCheckStopsAskingForFramesAtRest() {
        show(SeeroLottie.Playback.Once, animation = SeeroLottie.Animation.SuccessCheck)
        assertTrue(asksForFrames(), "it plays")
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames(), "at rest, no more frames")
    }

    /** M3-M8b, the user's call: a loop keeps going round, past the end of its file, while on screen. */
    @Test
    fun loopPlaysWhileOnScreen() {
        show(SeeroLottie.Playback.Loop)
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertTrue(asksForFrames())
    }

    /** The empty states' loops (M3-M8b) pause out of view like the bell. */
    @Test
    fun mapLoopOutOfViewAsksForNoFrames() {
        show(SeeroLottie.Playback.Loop, offScreen = true, animation = SeeroLottie.Animation.MapRoute)
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames())
    }

    @Test
    fun loopOutOfViewAsksForNoFrames() {
        show(SeeroLottie.Playback.Loop, offScreen = true)
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames())
    }

    @Test
    fun reducedMotionAsksForNoFrames() {
        show(SeeroLottie.Playback.Loop, reducedMotion = true)
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames())
    }

    /** The app in the background (stopped): paused; back in the foreground: playing again. */
    @Test
    fun loopPausesInTheBackground() {
        val owner = TestLifecycleOwner()
        show(SeeroLottie.Playback.Loop, lifecycleOwner = owner)
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.CREATED }
        compose.mainClock.advanceTimeBy(LONGER_THAN_ANY_ANIMATION_MS)
        assertFalse(asksForFrames(), "paused in the background")
        compose.runOnUiThread { owner.registry.currentState = Lifecycle.State.RESUMED }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        assertTrue(asksForFrames(), "playing again in the foreground")
    }

    private fun show(
        playback: SeeroLottie.Playback,
        offScreen: Boolean = false,
        reducedMotion: Boolean = false,
        lifecycleOwner: LifecycleOwner? = null,
        animation: SeeroLottie.Animation = SeeroLottie.Animation.Bell,
    ) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            if (lifecycleOwner == null) {
                Sample(playback, offScreen, reducedMotion, animation)
            } else {
                CompositionLocalProvider(
                    LocalLifecycleOwner provides lifecycleOwner,
                ) { Sample(playback, offScreen, reducedMotion, animation) }
            }
        }
        // The file loads off the main thread; frames carry its result into the composition.
        compose.waitUntil(LOAD_TIMEOUT_MS) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    @Composable
    private fun Sample(
        playback: SeeroLottie.Playback,
        offScreen: Boolean,
        reducedMotion: Boolean,
        animation: SeeroLottie.Animation,
    ) {
        SeeroTheme(locale = SeeroLocale.English, reducedMotion = reducedMotion) {
            Box(Modifier.fillMaxSize()) {
                SeeroLottie(
                    modifier = Modifier.offset(y = if (offScreen) OFF_SCREEN else 0.dp).width(SeeroSize.lottieState),
                    props = SeeroLottie.Props(animation, playback = playback),
                )
            }
        }
    }

    /** A lifecycle the test moves by hand, starting resumed. */
    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    private fun asksForFrames(): Boolean = Recomposer.runningRecomposers.value.any { it.hasPendingWork }

    private companion object {
        /** The longest shipped file is the map's, 6 s (144 frames at 24 fps, 2026-11-12). */
        const val LONGER_THAN_ANY_ANIMATION_MS = 7_000L
        const val LOAD_TIMEOUT_MS = 10_000L

        /** Well below the 640dp test screen. */
        val OFF_SCREEN = 2_000.dp
    }
}

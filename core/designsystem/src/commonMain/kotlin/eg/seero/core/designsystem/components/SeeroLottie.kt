package eg.seero.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import eg.seero.core.designsystem.generated.resources.Res
import eg.seero.core.designsystem.theme.SeeroExtendedColors
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import io.github.alexzhirkevich.compottie.Compottie
import io.github.alexzhirkevich.compottie.LottieClipSpec
import io.github.alexzhirkevich.compottie.LottieComposition
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.animateLottieCompositionAsState
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter
import kotlin.math.ceil

/**
 * A Lottie animation from the design system's own files (M3-M8, Compottie on Android and iOS), in the
 * current theme's colours.
 *
 * - Its box keeps the animation's aspect ratio from the first frame, before the file has loaded, so
 *   nothing moves when it appears. Give it one dimension (a width or a height) in [modifier].
 * - Plays once and rests on its last frame (a moment: booking confirmed, joined), or loops ([Props.playback];
 *   an empty state, M3-M8b, the user's call). Either way it plays only while on screen with the app in the
 *   foreground; a played-once animation asks for no frames once it rests, a loop none while paused.
 * - Under reduced motion (SeeroTheme.reducedMotion) it does not play: it shows its still frame, the last
 *   one unless [Animation] names another (a loop whose last frame is empty).
 * - Decorative unless [Props.contentDescription] is given: most sit next to a title that already says it.
 *
 * Use sparingly, where motion adds meaning (PLAN M3-M8): an empty state, a hero.
 */
interface SeeroLottie {
    /**
     * The animations the design system ships, named for what they show, not where they are used
     * (sources and licences: `composeResources/files/licenses/lottie_simple_license.txt`).
     */
    enum class Animation(
        internal val path: String,
        /** Width / height of the file's canvas, reserved before it loads. */
        internal val aspectRatio: Float,
        /**
         * The frame shown still (reduced motion), as progress 0..1; null: the last whole frame, where a
         * played-once animation stops anyway.
         */
        internal val stillProgress: Float? = null,
    ) {
        /** A bell in a disc, rung once with two rings going out (624 x 663). */
        Bell("files/lottie/bell.json", BELL_WIDTH / BELL_HEIGHT),

        /** A line-drawn sailing boat rocking on waves, on a `surface` ground (348 x 240). */
        Sailboat("files/lottie/sailboat.json", SAILBOAT_WIDTH / SAILBOAT_HEIGHT),

        /** A tick drawn into a `success` disc, a ring and a halo going out, then still (square). */
        SuccessCheck("files/lottie/success_check.json", SQUARE),

        /**
         * MV-M5: a white disc in a pale ring, the tick drawn in, confetti, streamers and two bursts going out, then
         * still (500 x 400). Drawn for the confirmation's teal header: its disc and white confetti are `onHero`, the
         * tick `heroStart`, the rest `primaryBright` and `secondary`, so it needs that ground in every theme.
         */
        BookingConfirmed("files/lottie/booking_confirmed.json", BOOKING_CONFIRMED_WIDTH / BOOKING_CONFIRMED_HEIGHT),

        /**
         * A line-drawn folded map that opens, its roads drawn in, a pin dropping and a dotted route
         * leading from it to a cross, then held (square). Its still frame is the last: the whole map.
         */
        MapRoute("files/lottie/map_route.json", SQUARE),

        /** A magnifying glass with a sad face that changes its mind now and then (square). */
        Magnifier("files/lottie/magnifier.json", SQUARE),

        /**
         * MP-M3 (user, 2026-11-14): a hand-drawn cat curled up asleep, breathing in a loop: a traveller keeping to
         * themselves (1910 x 1550, cropped round the cat). Its still frame is the last, the cat as at the start.
         */
        SleepingCat("files/lottie/sleeping_cat.json", SLEEPING_CAT_WIDTH / SLEEPING_CAT_HEIGHT),

        /**
         * M6-M4 (user, 2026-11-17): a traveller on a folded paper boat, looking out through a spyglass, the boat
         * bobbing on a wave under three clouds: the "no connection" state (610 x 495). A 2 s loop of one pose, so
         * its still frame (the last) is the whole scene. The traveller's skin and hair are the file's own colours,
         * the same in every theme; the rest takes roles.
         */
        NoConnection("files/lottie/no_connection.json", NO_CONNECTION_WIDTH / NO_CONNECTION_HEIGHT),
    }

    enum class Playback { Once, Loop }

    /**
     * What the animation is drawn on (M3-M8b). The files paint their ground-coloured parts (the boat's
     * water band, the check's gap and tick) in the `surface` role; on the page's `background` (the
     * sign-in sheet; booking confirmed until MV-M5) they take that colour instead, or they would show as a box; in a
     * snackbar ("Your profile is saved") its `inverseSurface`.
     */
    enum class Ground { Surface, Background, InverseSurface }

    @Immutable
    data class Props(
        val animation: Animation,
        val playback: Playback = Playback.Once,
        val ground: Ground = Ground.Surface,
        /** For screen readers; null when the animation is decoration (the usual case). */
        val contentDescription: String? = null,
    )
}

/**
 * [fallback] (MP-M3), when given, is drawn instead if the file cannot be read or parsed, so a page whose picture
 * carries weight is never left with an empty box.
 */
@Composable
fun SeeroLottie(
    modifier: Modifier = Modifier,
    props: SeeroLottie.Props,
    fallback: (@Composable () -> Unit)? = null,
) = SeeroLottie(modifier, props, fixedProgress = null, fallback = fallback)

/**
 * [SeeroLottie], or, with [fixedProgress], one still frame of it (0..1): the design system's screenshot
 * tests use it to show a moving part's colours mid-animation.
 */
@Composable
internal fun SeeroLottie(
    modifier: Modifier = Modifier,
    props: SeeroLottie.Props,
    fixedProgress: Float?,
    fallback: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val extended = SeeroTheme.colors
    // Keyed on both colour sets: a theme switch re-tints (the success roles are the extended set's).
    val spec =
        remember(props.animation, props.ground, scheme, extended) {
            TintedLottieSpec(props.animation, lottieRoles(scheme, extended, props.ground))
        }
    val result = rememberLottieComposition(spec)
    if (fallback != null && result.isFailure) {
        fallback()
        return
    }
    val composition by result
    val reduced = SeeroTheme.reducedMotion
    var onScreen by remember { mutableStateOf(false) }
    val progress: () -> Float =
        if (fixedProgress != null) {
            { fixedProgress }
        } else if (reduced) {
            { composition?.let { props.animation.stillProgress ?: it.restingProgress() } ?: 0f }
        } else {
            // Frames only while someone can see it (the iPhone ran hot, M3-M8): paused while the app is in
            // the background or the box is scrolled out of view, and picked up where it stopped (no restart).
            // Leaving the composition cancels it outright, and a played-once animation that has ended asks for
            // no more frames. Under reduced motion (above) it never runs at all.
            val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val playing = onScreen && lifecycle.isAtLeast(Lifecycle.State.STARTED)
            val state =
                animateLottieCompositionAsState(
                    composition = composition,
                    isPlaying = playing,
                    restartOnPlay = false,
                    // Ends on the last whole frame: on the out-point itself, layers that end there are gone.
                    clipSpec = composition?.let { LottieClipSpec.Progress(min = 0f, max = it.restingProgress()) },
                    iterations = if (props.playback == SeeroLottie.Playback.Loop) Compottie.IterateForever else 1,
                )
            state::value
        }
    val painter =
        rememberLottiePainter(
            composition = composition,
            progress = progress,
            // The shipped files use none; skipping them skips the script engine's set-up.
            enableExpressions = false,
        )
    // The painter's size is a 1x1 placeholder until the file is parsed and the painter built.
    val ready = painter.intrinsicSize.width > 1f
    Image(
        painter = painter,
        contentDescription = props.contentDescription,
        contentScale = ContentScale.Fit,
        modifier =
            modifier
                .aspectRatio(props.animation.aspectRatio)
                .onVisibilityChanged(minFractionVisible = VISIBLE_FRACTION) { onScreen = it }
                .testTag(if (ready) SEERO_LOTTIE_READY_TAG else SEERO_LOTTIE_LOADING_TAG),
    )
}

/** For tests: a [SeeroLottie] whose animation has loaded and draws (screenshots wait for it). */
const val SEERO_LOTTIE_READY_TAG = "seero_lottie_ready"

/**
 * For tests: a [SeeroLottie] whose file is still being read (M6-M4). core:testing's `captureScreenshot` waits until
 * none is left, by this same literal (it may not depend on the design system; `LottieLoadingTagTest` pins the two),
 * so a screen whose picture appears
 * with an error state never shoots its empty box.
 */
const val SEERO_LOTTIE_LOADING_TAG = "seero_lottie_loading"

/**
 * The roles the shipped files name (`seero.<role>`), from the current theme. Never `tertiary`: coral is
 * the action colour only.
 */
private fun lottieRoles(
    scheme: ColorScheme,
    extended: SeeroExtendedColors,
    ground: SeeroLottie.Ground,
): Map<String, Color> =
    mapOf(
        "primary" to scheme.primary,
        "primaryContainer" to scheme.primaryContainer,
        "onPrimaryContainer" to scheme.onPrimaryContainer,
        "secondary" to scheme.secondary,
        "primaryBright" to extended.primaryBright,
        "onHero" to extended.onHero,
        "heroStart" to extended.heroStart,
        "surface" to
            when (ground) {
                SeeroLottie.Ground.Surface -> scheme.surface
                SeeroLottie.Ground.Background -> scheme.background
                SeeroLottie.Ground.InverseSurface -> scheme.inverseSurface
            },
        "success" to extended.success,
        "successContainer" to extended.successContainer,
        // MP-M3: the sleeping cat's line, fur, patches, paw pads and shadow.
        "onSurface" to scheme.onSurface,
        "secondaryContainer" to scheme.secondaryContainer,
        "primaryDim" to extended.primaryDim,
        "secondaryDim" to extended.secondaryDim,
        "quaternary" to extended.quaternary,
        "outlineVariant" to scheme.outlineVariant,
        // M6-M4: the no-connection traveller's clouds.
        "surfaceVariant" to scheme.surfaceVariant,
    )

/**
 * One file in one theme's colours. Its [key] names both, so the player's composition cache keeps one
 * parsed copy per theme, and a screen entered again draws from its first frame.
 */
private data class TintedLottieSpec(
    val animation: SeeroLottie.Animation,
    val roles: Map<String, Color>,
) : LottieCompositionSpec {
    override val key: String =
        "seero_${animation.name}_" + roles.entries.sortedBy { it.key }.joinToString("_") { it.value.toArgb().toString(HEX) }

    override suspend fun load(): LottieComposition =
        LottieComposition.parse(tintLottieJson(Res.readBytes(animation.path).decodeToString(), roles))
}

/** The last frame drawn before the out-point (see the clip in [SeeroLottie]). */
private fun LottieComposition.lastWholeFrame(): Int = ceil(endFrame).toInt() - 1

/** Where a played-once animation rests, as progress: its last whole frame. */
private fun LottieComposition.restingProgress(): Float = ((lastWholeFrame() - startFrame) / durationFrames).coerceIn(0f, 1f)

private const val HEX = 16

/** Share of the box on screen for the animation to count as seen (and play). */
private const val VISIBLE_FRACTION = .25f

private const val BELL_WIDTH = 624f
private const val BELL_HEIGHT = 663f
private const val SAILBOAT_WIDTH = 348f
private const val SAILBOAT_HEIGHT = 240f
private const val BOOKING_CONFIRMED_WIDTH = 500f
private const val BOOKING_CONFIRMED_HEIGHT = 400f
private const val SLEEPING_CAT_WIDTH = 1910f
private const val SLEEPING_CAT_HEIGHT = 1550f
private const val NO_CONNECTION_WIDTH = 610f
private const val NO_CONNECTION_HEIGHT = 495f

/** The success check, map and magnifier files have square canvases. */
private const val SQUARE = 1f

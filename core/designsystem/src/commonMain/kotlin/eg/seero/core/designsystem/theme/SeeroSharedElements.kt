package eg.seero.core.designsystem.theme

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/*
 * Shared-element morphs between screens (M4-M6): a Home category chip grows into the category page's
 * header, a Home row's title into its "See all" page's heading. Compose's shared transitions are in
 * `compose.animation` common code, so the same morph runs on Android and iOS.
 *
 * The app wraps its NavHost in [SeeroSharedTransitions]; each destination hands its own
 * AnimatedVisibilityScope down with [SeeroDestination]. Both scopes travel as CompositionLocals so
 * a screen deep in a feature can mark an element with [seeroSharedBounds] without its callers knowing.
 * Outside them (tests, previews) the modifier does nothing.
 */

@OptIn(ExperimentalSharedTransitionApi::class)
private val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

internal val LocalNavVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Around the NavHost: every destination under it can share elements with the others. [backSwipe] says
 * whether a back swipe is driving the pop under way (M3-M12), which the destinations' dim follows
 * ([SeeroDestination]); the NavHost's pop transitions get the same answer.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun SeeroSharedTransitions(
    backSwipe: () -> SeeroBackSwipe = { SeeroBackSwipe.None },
    content: @Composable () -> Unit,
) {
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, LocalBackSwipe provides backSwipe) { content() }
    }
}

/**
 * Marks this element as the same one as the element with [key] on the screen being left or opened:
 * during the screen transition its bounds morph from one to the other while the two contents
 * crossfade. Nothing under reduce motion, or with no [key], or outside a NavHost destination.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.seeroSharedBounds(key: String?): Modifier {
    val transitions = LocalSharedTransitionScope.current
    val destination = LocalNavVisibilityScope.current
    if (key == null || transitions == null) return this
    if (destination == null || SeeroTheme.reducedMotion) return this
    return with(transitions) {
        this@seeroSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = destination,
            // The same duration and easing as the screen transition around it, so they land together.
            enter = fadeIn(screenTransitionSpec()),
            exit = fadeOut(screenTransitionSpec()),
            boundsTransform = { _, _ -> screenTransitionSpec() },
        )
    }
}

/**
 * Marks this element as the same one as the element with [key] elsewhere under [SeeroSharedTransitions], with its
 * visibility in the caller's hands rather than a screen transition's (MV-M3): a gallery thumbnail is [visible] while the
 * full-screen viewer is closed, the viewer's page while it is open, and on each switch the one shown flies from the
 * other's bounds. Nothing under reduce motion (the viewer fades instead), with no [key], or outside the layout (tests).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.seeroSharedElement(
    key: String?,
    visible: Boolean,
): Modifier {
    val transitions = LocalSharedTransitionScope.current
    if (key == null || transitions == null || SeeroTheme.reducedMotion) return this
    return with(transitions) {
        this@seeroSharedElement.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(key),
            visible = visible,
            boundsTransform = { _, _ -> tween(SeeroMotion.Medium, easing = SeeroMotion.Standard) },
        )
    }
}

/** Whether [seeroSharedElement] can fly an element here: under [SeeroSharedTransitions], and not under reduce motion. */
@Composable
fun seeroSharedElementsActive(): Boolean = LocalSharedTransitionScope.current != null && !SeeroTheme.reducedMotion

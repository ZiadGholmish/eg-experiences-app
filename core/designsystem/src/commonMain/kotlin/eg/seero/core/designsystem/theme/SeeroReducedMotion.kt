package eg.seero.core.designsystem.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/*
 * Reduce motion (M4-M6): the platform's own setting, read once at the theme and handed down.
 *
 * - Android: "Remove animations" (Settings → Accessibility), which sets the animator duration scale
 *   to 0. Compose on Android already scales every animation's duration by it, so most motion is
 *   instant there anyway; the flag is still read so that what is not a duration (a slide's offset, a
 *   shared-element morph, a screen transition) is skipped too.
 * - iOS: Settings → Accessibility → Motion → Reduce Motion. Compose on iOS does not read it, so
 *   without this flag nothing would honour it.
 *
 * With it on, every animation the design system offers is instant: colours and counts change at
 * once, lists do not slide, screens change without a transition.
 */

/** Whether the platform asks for reduced motion, kept current while the screen is shown. */
@Composable
internal expect fun systemReducesMotion(): Boolean

internal val LocalSeeroReducedMotion = staticCompositionLocalOf { false }

/** True when animations should be instant. See [SeeroTheme] (`reducedMotion`). */
val SeeroTheme.reducedMotion: Boolean
    @Composable @ReadOnlyComposable
    get() = LocalSeeroReducedMotion.current

/**
 * A token tween, or an instant change under reduce motion. Every animation in the app goes through
 * this (or [SeeroScreenTransitions]) so no screen has to remember the setting itself.
 */
@Composable
@ReadOnlyComposable
fun <T> seeroTween(
    durationMillis: Int = SeeroMotion.Medium,
    easing: Easing = SeeroMotion.Standard,
): FiniteAnimationSpec<T> = if (SeeroTheme.reducedMotion) snap() else tween(durationMillis, easing = easing)

/**
 * A token tween, or null under reduce motion: for APIs where null means "do not animate"
 * (`LazyItemScope.animateItem`'s fade and placement specs).
 */
@Composable
@ReadOnlyComposable
fun <T> seeroTweenOrNull(
    durationMillis: Int = SeeroMotion.Medium,
    easing: Easing = SeeroMotion.Standard,
): FiniteAnimationSpec<T>? = if (SeeroTheme.reducedMotion) null else tween(durationMillis, easing = easing)

/**
 * `animateItem` with the design system's timing: an item fades in and out and slides to its new place when the list
 * around it changes, instant under reduce motion (null specs). The one list-item motion of the app: the paged trip
 * lists (core:catalog), the hosts directory, the reviews and the notifications (M3-M23, moved here from core:catalog).
 */
@Suppress(
    // A LazyItemScope extension, not a Modifier one (Android Lint's ModifierFactoryExtensionFunction): `Modifier.animateItem`
    // is a member of LazyItemScope, which a Modifier extension can only reach with context parameters (not enabled here).
    "ModifierFactoryExtensionFunction",
)
@Composable
fun LazyItemScope.seeroAnimateItem(): Modifier =
    Modifier.animateItem(
        fadeInSpec = seeroTweenOrNull(),
        placementSpec = seeroTweenOrNull(),
        fadeOutSpec = seeroTweenOrNull(),
    )

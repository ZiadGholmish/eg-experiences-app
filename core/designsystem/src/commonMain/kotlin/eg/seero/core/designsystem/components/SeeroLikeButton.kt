package eg.seero.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.like_action
import eg.seero.core.localization.generated.resources.like_count
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The like pill (MP-M1, reshaped in MP-M4; HANDOFF "Trip cards" / trip page item 1: a translucent favourite button over
 * the photo): a filled heart when [Props.liked], an outlined one when not, and the trip's public like count beside it.
 *
 * Shape (MP-M6, user 2026-11-18: "the whole content to resize width, not the content"): the pill hugs what it holds.
 * At 0 likes it is the heart alone in a circle; with a count it is a pill with room either side of the heart and the
 * digits (MP-M4: "more wider so look nice"). When the count gains or loses a digit (0 → 1, 9 → 10, and back) the pill
 * itself grows or shrinks, its ground and shadow with it, in step with the digit roll. Its end edge stays put (it is
 * drawn at the end of its touch target and its callers anchor it at their end), so it grows inward, toward the badges
 * or the back button, and never pushes them.
 *
 * Motion (MP-M4), all from [SeeroMotion] and all instant under reduce motion ([SeeroTheme.reducedMotion]):
 * - the count rolls when it changes: each digit that changes slides up and out while its new digit slides up and in
 *   when the count rises (a like), and down when it falls (an unlike, or the rollback of a like the server refused).
 *   Digits that stay the same do not move (12 → 13 rolls one digit; 19 → 20 rolls both). When the number of digits
 *   changes (0 → 1, 9 → 10) the whole count rolls, since there is no old digit to roll from;
 * - a tap that likes pops the heart (it swells to [SeeroMotion.LikePopScale] and settles). An unlike, or a rollback,
 *   does not pop.
 *
 * A toggle for screen readers, read as one label ("Like, checked, 12 likes" / its Arabic plural), whatever is rolling.
 * The digits are [SeeroFormat.count]'s, left to right in Arabic too.
 *
 * Touch: both pills are laid out in a 48dp target (the card's is drawn 34dp tall, the hero's 44dp, as the back button
 * beside it). The hero's caller takes the 2dp either side back from its padding so the drawn pill stays level with Back.
 * The round pill at 0 is narrower than the target: it sits at the target's end, the rest of the target before it.
 *
 * Teal (`primary`), not the prototype's coral: coral (`tertiary`) is the action colour and nothing else
 * (docs/design-language.md); see the MP-M1 report.
 *
 * Two callers: core:catalog's trip card ([Size.Card]: Home rails, the trip lists, Liked trips) and the trip page's hero
 * ([Size.Hero], at the back button's size and float shadow).
 */
interface SeeroLikeButton {
    enum class Size { Card, Hero }

    @Immutable
    data class Props(
        val liked: Boolean,
        /** The trip's like count; 0 shows the heart alone. */
        val count: Int,
        val size: Size = Size.Card,
        /** Off on a card that cannot be used (a stale list's): drawn, not tappable. */
        val enabled: Boolean = true,
        val onToggle: () -> Unit = {},
    )
}

@Composable
fun SeeroLikeButton(
    modifier: Modifier = Modifier,
    props: SeeroLikeButton.Props,
) {
    val hero = props.size == SeeroLikeButton.Size.Hero
    val height = if (hero) SeeroSpacing.minTouch else SeeroSize.likeButton
    val shape = SeeroTheme.shapes.full
    val shadow = if (hero) Modifier.seeroShadow(SeeroElevation.Float, shape, SeeroTheme.colors) else Modifier
    val label = stringResource(Res.string.like_action)
    val spoken = "$label, ${pluralStringResource(Res.plurals.like_count, props.count, props.count)}"
    val reduced = SeeroTheme.reducedMotion
    val style = countStyle()
    // Read only in the draw phase (graphicsLayer), so the pop never recomposes the pill.
    val pop = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val interactions = remember { MutableInteractionSource() }
    // The toggle is the whole 48dp target, the pill drawn in its middle. A layout target alone
    // (minimumInteractiveComponentSize around a smaller toggle) leaves the band around the pill to hit testing's own
    // extension, which loses to anything tappable underneath: over the trip page's photos it would open the photo.
    Box(
        modifier =
            modifier
                .heightIn(min = SeeroSize.touchTarget)
                .widthIn(min = SeeroSize.touchTarget)
                .toggleable(
                    value = props.liked,
                    enabled = props.enabled,
                    role = Role.Checkbox,
                    interactionSource = interactions,
                    // Drawn on the pill below, not on the invisible target.
                    indication = null,
                    onValueChange = { liking ->
                        if (liking && !reduced) {
                            scope.launch {
                                pop.animateTo(SeeroMotion.LikePopScale, tween(SeeroMotion.Short, easing = SeeroMotion.Standard))
                                pop.animateTo(1f, tween(SeeroMotion.Medium, easing = SeeroMotion.Standard))
                            }
                        }
                        props.onToggle()
                    },
                ).semantics { contentDescription = spoken }
                .testTag(LIKE_BUTTON_TAG),
        // At the end, not the middle: the round pill at 0 is narrower than the target, and its end edge must not move
        // when it grows into a pill.
        contentAlignment = Alignment.CenterEnd,
    ) {
        // The pill's width is its insets plus the heart and the count's own animated width (the roll's size transform),
        // so it grows and shrinks with the roll; the insets follow in the same time, read only while laying out.
        val countInset = countInset(props.size)
        val withCount = animateFloatAsState(if (props.count > 0) 1f else 0f, seeroTween())
        Box(
            modifier =
                Modifier
                    .testTag(LIKE_PILL_TAG)
                    .height(height)
                    .then(shadow)
                    .clip(shape)
                    .background(SeeroTheme.colors.surfaceTranslucent)
                    .indication(interactions, LocalIndication.current)
                    .pillInsets(height = height, countInset = countInset, withCount = { withCount.value }),
            contentAlignment = Alignment.Center,
        ) {
            PillContent(liked = props.liked, count = props.count, style = style, reduced = reduced, pop = { pop.value })
        }
    }
}

/**
 * The like pill's width with a two-digit count, its touch target included: the widest it gets below 100 likes (MP-M6).
 * A neighbour laid out beside the pill (a trip card's badges) measures against this, not the pill's live width, so a
 * like that grows the pill (0 → 1, 9 → 10) never moves the neighbour from beside the pill to under it. The pill reaches
 * past it only at 100 likes.
 *
 * A whole number of pixels, summed part by part as [pillInsets] and the pill's row lay the live pill out, so
 * `roundToPx()` on it gives the live target's width at 10 to 99 at any density. A caller adding padding around the
 * button rounds that padding on its own too, as `Modifier.padding` does (each side to whole pixels), never adds it in dp
 * first.
 */
@Composable
fun seeroLikeButtonWidestWidth(size: SeeroLikeButton.Size = SeeroLikeButton.Size.Card): Dp {
    val style = countStyle()
    val density = LocalDensity.current
    val fonts = LocalFontFamilyResolver.current
    return remember(style, density, size, fonts) {
        with(density) {
            val digits = WidestDigits.widthPx(style, density, fonts)
            val pill =
                2 * countInset(size).roundToPx() + SeeroSize.iconMedium.roundToPx() + COUNT_GAP.roundToPx() + digits
            maxOf(SeeroSize.touchTarget.roundToPx(), pill).toDp()
        }
    }
}

/**
 * "00" measured once for every card on screen, not once per card (cards are lazy-list items): kept until the style, the
 * density (with its font scale) or the fonts change. Composition runs on the main thread, so a plain field is enough.
 */
private object WidestDigits {
    private var key: Key? = null
    private var width = 0

    fun widthPx(
        style: TextStyle,
        density: Density,
        fonts: FontFamily.Resolver,
    ): Int {
        val wanted = Key(style, density, fonts)
        if (wanted != key) {
            val measurer = TextMeasurer(fonts, density, LayoutDirection.Ltr, cacheSize = 0)
            width = measurer.measure(WIDEST_SHORT_COUNT, style, maxLines = 1).size.width
            key = wanted
        }
        return width
    }

    private data class Key(
        val style: TextStyle,
        val density: Density,
        val fonts: FontFamily.Resolver,
    )
}

@Composable
@ReadOnlyComposable
private fun countStyle(): TextStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_DIGITS)

/** The pill's inset either side of the heart and its count (MP-M4's room either side). */
private fun countInset(size: SeeroLikeButton.Size): Dp = if (size == SeeroLikeButton.Size.Hero) SeeroSpacing.lg else SeeroSpacing.md

/**
 * The pill's side insets, read in the layout phase so the animated change never recomposes the pill. At 0 likes
 * ([withCount] 0) they make the heart alone a circle: in whole pixels they add up to the pill's height less the heart's,
 * the odd pixel, if any, on the end side, so the circle is exactly round at any density. With a count ([withCount] 1)
 * each is [countInset], rounded on its own as [seeroLikeButtonWidestWidth] sums it.
 */
private fun Modifier.pillInsets(
    height: Dp,
    countInset: Dp,
    withCount: () -> Float,
): Modifier =
    layout { measurable, constraints ->
        val round = height.roundToPx() - SeeroSize.iconMedium.roundToPx()
        val wide = 2 * countInset.roundToPx()
        val total = round + ((wide - round) * withCount()).roundToInt()
        val start = total / 2
        val placeable = measurable.measure(constraints.offset(horizontal = -total))
        val width = constraints.constrainWidth(placeable.width + total)
        layout(width, placeable.height) { placeable.placeRelative(start, 0) }
    }

/** The heart and the count. */
@Composable
private fun PillContent(
    liked: Boolean,
    count: Int,
    style: TextStyle,
    reduced: Boolean,
    pop: () -> Float,
) {
    // Said in the pill's own label, with its plural: never digit by digit, nor twice while a digit rolls.
    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (liked) SeeroIcons.Favorite.filled() else SeeroIcons.Favorite.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier =
                Modifier.size(SeeroSize.iconMedium).graphicsLayer {
                    scaleX = pop()
                    scaleY = pop()
                },
        )
        LikeCount(count = count, style = style, reduced = reduced)
    }
}

/**
 * The count, digit by digit (see [SeeroLikeButton]'s KDoc for the roll). Nothing at 0. Laid out left to right whatever
 * the language, so 12 never reads 21 in Arabic.
 */
@Composable
private fun LikeCount(
    count: Int,
    style: TextStyle,
    reduced: Boolean,
) {
    val motion = RollMotion(slide = seeroTween(), fade = seeroTween(), size = seeroTween())
    // The gap to the heart goes on the heart's side, which the digits' own left-to-right layout no longer knows.
    val heartOnRight = LocalLayoutDirection.current == LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        if (reduced) {
            Digits(Shown(count), style, heartOnRight, motion = null)
        } else {
            AnimatedContent(
                targetState = Shown(count),
                // A new length rolls the whole count (no old digit to roll from); the same length rolls digit by digit,
                // inside.
                contentKey = { it.text.length },
                transitionSpec = { motion.roll(rising = targetState.count > initialState.count) },
                modifier = Modifier.clipToBounds(),
            ) { shown -> Digits(shown, style, heartOnRight, motion) }
        }
    }
}

@Composable
private fun Digits(
    shown: Shown,
    style: TextStyle,
    heartOnRight: Boolean,
    /** Null under reduce motion: the digits change at once. */
    motion: RollMotion?,
) {
    if (shown.text.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (!heartOnRight) Spacer(Modifier.width(COUNT_GAP))
        shown.text.forEachIndexed { at, char ->
            // Keyed from the units end, so each slot keeps its place value.
            key(shown.text.length - at) {
                if (motion == null) {
                    Digit(char, style)
                } else {
                    AnimatedContent(
                        targetState = Slot(char, shown.count),
                        // Only a digit that changes rolls; the others keep their content and do not move.
                        contentKey = { it.char },
                        transitionSpec = { motion.roll(rising = targetState.count > initialState.count) },
                        // Clipped so a rolling digit never paints over its neighbours.
                        modifier = Modifier.clipToBounds(),
                    ) { slot -> Digit(slot.char, style) }
                }
            }
        }
        if (heartOnRight) Spacer(Modifier.width(COUNT_GAP))
    }
}

@Composable
private fun Digit(
    char: Char,
    style: TextStyle,
) {
    Text(char.toString(), style = style, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
}

/** The roll's timing, read from the theme in composition (a transition spec is not composable). */
private class RollMotion(
    val slide: FiniteAnimationSpec<IntOffset>,
    val fade: FiniteAnimationSpec<Float>,
    val size: FiniteAnimationSpec<IntSize>,
) {
    /** Up for a rising count (the new digit comes from below), down for a falling one. */
    fun roll(rising: Boolean): ContentTransform {
        val enterFrom = if (rising) 1 else -1
        return ContentTransform(
            targetContentEnter = slideInVertically(slide) { it * enterFrom } + fadeIn(fade),
            initialContentExit = slideOutVertically(slide) { -it * enterFrom } + fadeOut(fade),
            // The count's width follows the roll (0 → 1, 9 → 10), and the pill hugs it: this is what grows the pill.
            sizeTransform = SizeTransform(clip = false) { _, _ -> size },
        )
    }
}

/** The count and its digits ("" at 0). */
@Immutable
private data class Shown(
    val count: Int,
) {
    val text: String = if (count > 0) SeeroFormat.count(count) else ""
}

/** One digit's slot: its digit, and the whole count, which says which way it rolls. */
@Immutable
private data class Slot(
    val char: Char,
    val count: Int,
)

/** For tests: a heart (its whole touch target). */
const val LIKE_BUTTON_TAG = "seero_like_button"

/** For tests: the drawn pill inside [LIKE_BUTTON_TAG]'s target. */
internal const val LIKE_PILL_TAG = "seero_like_pill"

/** Any two digits: tabular, so as wide as every count from 10 to 99. */
private const val WIDEST_SHORT_COUNT = "00"

/** Every digit the same width, so a count that keeps its length (12 → 13) keeps the pill's width. */
private const val TABULAR_DIGITS = "tnum"

/** Between the heart and the count. */
private val COUNT_GAP = SeeroSpacing.sm

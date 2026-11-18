package eg.bahr.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.theme.BahrElevation
import eg.bahr.core.designsystem.theme.BahrMotion
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.designsystem.theme.bahrShadow
import eg.bahr.core.designsystem.theme.bahrTween
import eg.bahr.core.designsystem.theme.reducedMotion
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.like_action
import eg.bahr.core.localization.generated.resources.like_count
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The like pill (MP-M1, reshaped in MP-M4; HANDOFF "Trip cards" / trip page item 1: a translucent favourite button over
 * the photo): a filled heart when [Props.liked], an outlined one when not, and the trip's public like count beside it.
 *
 * Shape (MP-M4, user 2026-11-18: "more wider so look nice"): a pill with room either side, never a tight circle. Its
 * width is stable: it always reserves room for the heart and a two-digit count, so liking a trip (0 → 1, 9 → 10) never
 * changes the pill's width and the badges beside it on a card never reflow. It grows only past 99. At 0 the count is
 * hidden and the heart sits in the middle of that same pill; when a count arrives the heart glides to the start as the
 * digit rolls in.
 *
 * Motion (MP-M4), all from [BahrMotion] and all instant under reduce motion ([BahrTheme.reducedMotion]):
 * - the count rolls when it changes: each digit that changes slides up and out while its new digit slides up and in
 *   when the count rises (a like), and down when it falls (an unlike, or the rollback of a like the server refused).
 *   Digits that stay the same do not move (12 → 13 rolls one digit; 19 → 20 rolls both). When the number of digits
 *   changes (0 → 1, 9 → 10) the whole count rolls, since there is no old digit to roll from;
 * - a tap that likes pops the heart (it swells to [BahrMotion.LikePopScale] and settles). An unlike, or a rollback,
 *   does not pop.
 *
 * A toggle for screen readers, read as one label ("Like, checked, 12 likes" / its Arabic plural), whatever is rolling.
 * The digits are [BahrFormat.count]'s, left to right in Arabic too.
 *
 * Touch: both pills are laid out in a 48dp target (the card's is drawn 34dp tall, the hero's 44dp, as the back button
 * beside it). The hero's caller takes the 2dp either side back from its padding so the drawn pill stays level with Back.
 *
 * Teal (`primary`), not the prototype's coral: coral (`tertiary`) is the action colour and nothing else
 * (docs/design-language.md); see the MP-M1 report.
 *
 * Two callers: core:catalog's trip card ([Size.Card]: Home rails, the trip lists, Liked trips) and the trip page's hero
 * ([Size.Hero], at the back button's size and float shadow).
 */
interface BahrLikeButton {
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
fun BahrLikeButton(
    modifier: Modifier = Modifier,
    props: BahrLikeButton.Props,
) {
    val hero = props.size == BahrLikeButton.Size.Hero
    val height = if (hero) BahrSpacing.minTouch else BahrSize.likeButton
    val shape = BahrTheme.shapes.full
    val shadow = if (hero) Modifier.bahrShadow(BahrElevation.Float, shape, BahrTheme.colors) else Modifier
    val label = stringResource(Res.string.like_action)
    val spoken = "$label, ${pluralStringResource(Res.plurals.like_count, props.count, props.count)}"
    val reduced = BahrTheme.reducedMotion
    val style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TABULAR_DIGITS)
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
                .heightIn(min = BahrSize.touchTarget)
                .widthIn(min = BahrSize.touchTarget)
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
                                pop.animateTo(BahrMotion.LikePopScale, tween(BahrMotion.Short, easing = BahrMotion.Standard))
                                pop.animateTo(1f, tween(BahrMotion.Medium, easing = BahrMotion.Standard))
                            }
                        }
                        props.onToggle()
                    },
                ).semantics { contentDescription = spoken }
                .testTag(LIKE_BUTTON_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .height(height)
                    .then(shadow)
                    .clip(shape)
                    .background(BahrTheme.colors.surfaceTranslucent)
                    .indication(interactions, LocalIndication.current)
                    .padding(horizontal = if (hero) BahrSpacing.lg else BahrSpacing.md),
            contentAlignment = Alignment.Center,
        ) {
            PillContent(liked = props.liked, count = props.count, style = style, reduced = reduced, pop = { pop.value })
        }
    }
}

/** The heart and the count, over the room the pill always keeps for them. */
@Composable
private fun PillContent(
    liked: Boolean,
    count: Int,
    style: TextStyle,
    reduced: Boolean,
    pop: () -> Float,
) {
    // The widest the pill gets below 100 likes: what holds its width still (drawn in no colour, never read out).
    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(BahrSize.iconMedium))
        Spacer(Modifier.width(COUNT_GAP))
        Text(RESERVED_COUNT, style = style, color = Color.Transparent, maxLines = 1)
    }
    // Said in the pill's own label, with its plural: never digit by digit, nor twice while a digit rolls.
    Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (liked) BahrIcons.Favorite.filled() else BahrIcons.Favorite.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier =
                Modifier.size(BahrSize.iconMedium).graphicsLayer {
                    scaleX = pop()
                    scaleY = pop()
                },
        )
        LikeCount(count = count, style = style, reduced = reduced)
    }
}

/**
 * The count, digit by digit (see [BahrLikeButton]'s KDoc for the roll). Nothing at 0. Laid out left to right whatever
 * the language, so 12 never reads 21 in Arabic.
 */
@Composable
private fun LikeCount(
    count: Int,
    style: TextStyle,
    reduced: Boolean,
) {
    val motion = RollMotion(slide = bahrTween(), fade = bahrTween(), size = bahrTween())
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
            // The pill's content resizes with the roll (0 → 1, 9 → 10), so the heart glides rather than jumps.
            sizeTransform = SizeTransform(clip = false) { _, _ -> size },
        )
    }
}

/** The count and its digits ("" at 0). */
@Immutable
private data class Shown(
    val count: Int,
) {
    val text: String = if (count > 0) BahrFormat.count(count) else ""
}

/** One digit's slot: its digit, and the whole count, which says which way it rolls. */
@Immutable
private data class Slot(
    val char: Char,
    val count: Int,
)

/** For tests: a heart. */
const val LIKE_BUTTON_TAG = "bahr_like_button"

/** The digits the pill's width always has room for: two, so 0 → 1 → 99 never resizes it. Tabular, so any two fit. */
private const val RESERVED_COUNT = "00"
private const val TABULAR_DIGITS = "tnum"

/** Between the heart and the count. */
private val COUNT_GAP = BahrSpacing.sm

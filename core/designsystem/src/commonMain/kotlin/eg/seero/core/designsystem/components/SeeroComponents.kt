package eg.seero.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.overlineCase
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.a11y_busy
import eg.seero.core.localization.generated.resources.departure_seats_left
import eg.seero.core.localization.generated.resources.departure_sold_out
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * Ported from the design handoff, vendored at `../docs/design/compose-reference/components/SeeroComponents.kt`
 * (relative to mobile-app). Signatures are kept as delivered (plus a defaulted `loading` on the
 * button, and `SeatBadge` reading the theme locale), so these do not follow the Interface + Props
 * pattern new components use.
 *
 * Icons: Material Symbols Rounded, the prototype's set. Callers pass `SeeroIcons.X.outlined()` or
 * `.filled()`; components never hard-code icons.
 */

private const val PRIMARY_BUTTON_MIN_HEIGHT = 54
private const val PRIMARY_BUTTON_ICON = 18
private const val TRAILING_ALPHA = .85f
private const val PROGRESS_STROKE = 2
private const val CHIP_ICON = 15
private const val CHIP_GAP = 5
private const val CHIP_COUNT_ALPHA = .22f
private const val CHIP_COUNT_PADDING_H = 5
private const val CHIP_COUNT_PADDING_V = 1
private const val SEAT_BADGE_PADDING_V = 3
private const val FEW_SEATS_THRESHOLD = 4

private const val SCRIM_TOP_ALPHA = .45f
private const val SCRIM_TOP_END = .4f
private const val SCRIM_BOTTOM_START = .38f
private const val SCRIM_BOTTOM_ALPHA = .72f

/**
 * How the primary button looks and behaves for a given [enabled] / [loading] pair.
 *
 * Loading is not disabled: work the user started is in flight, so the button keeps its coral
 * fill and shows progress, but ignores further taps (a second tap must not place a second hold).
 */
internal data class PrimaryButtonAppearance(
    val clickable: Boolean,
    val filled: Boolean,
    val showsProgress: Boolean,
)

internal fun primaryButtonAppearance(
    enabled: Boolean,
    loading: Boolean,
) = PrimaryButtonAppearance(
    clickable = enabled && !loading,
    filled = enabled || loading,
    showsProgress = loading,
)

/**
 * The one coral button. Use once per screen, for the step forward.
 *
 * [loading] is an addition to the handoff signature (defaulted, so handoff-style calls still
 * compile): see [primaryButtonAppearance].
 */
@Composable
fun SeeroPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: String? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    /** The label's style: `titleMedium` (a screen's one big step); a button among smaller ones may pass theirs. */
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    /** Said instead of [text] by screen readers when the short label leaves something out (whom it messages, say). */
    contentDescription: String? = null,
) {
    val appearance = primaryButtonAppearance(enabled, loading)
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scheme = MaterialTheme.colorScheme
    // Fills are States read only where they draw (Compose audit L4): a press or a toggle eases them
    // without recomposing the button or chip on each frame. `drawRect` inside the clip is what
    // `background(color)` drew.
    val bg =
        animateColorAsState(
            if (!appearance.filled) {
                SeeroTheme.colors.track
            } else if (pressed && appearance.clickable) {
                SeeroTheme.colors.tertiaryHover
            } else {
                scheme.tertiary
            },
            tween(SeeroMotion.Short, easing = SeeroMotion.Standard),
        )
    val shape = SeeroTheme.shapes.full
    val busy = stringResource(Res.string.a11y_busy)
    Row(
        modifier
            .heightIn(min = PRIMARY_BUTTON_MIN_HEIGHT.dp)
            .then(if (appearance.filled) Modifier.seeroShadow(SeeroElevation.Cta, shape, SeeroTheme.colors) else Modifier)
            .clip(shape)
            .drawBehind { drawRect(bg.value) }
            .clickable(src, indication = null, enabled = appearance.clickable, role = Role.Button, onClick = onClick)
            // While loading, `clickable` reports the button as disabled; without a state a screen reader
            // would say the same as for an invalid form. This says it is busy (M0-M2 review R2-1).
            .then(if (appearance.showsProgress) Modifier.semantics { stateDescription = busy } else Modifier)
            .then(if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier)
            .padding(horizontal = SeeroSpacing.xl),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm, Alignment.CenterHorizontally),
    ) {
        val fg = if (appearance.filled) scheme.onTertiary else SeeroTheme.colors.onSurfaceDisabled
        if (appearance.showsProgress) {
            // Sits where the leading icon goes, so the label stays put and readable.
            CircularProgressIndicator(
                modifier = Modifier.size(PRIMARY_BUTTON_ICON.dp),
                color = fg,
                strokeWidth = PROGRESS_STROKE.dp,
            )
        } else if (leadingIcon != null) {
            Icon(leadingIcon, null, tint = fg, modifier = Modifier.size(PRIMARY_BUTTON_ICON.dp))
        }
        // No maxLines: at a large font scale the label wraps and the button grows (its height is a minimum), never clips.
        Text(
            text,
            style = textStyle,
            color = fg,
            modifier = if (contentDescription != null) Modifier.clearAndSetSemantics {} else Modifier,
        )
        if (trailing != null) {
            Text(trailing, style = MaterialTheme.typography.labelLarge, color = fg.copy(alpha = TRAILING_ALPHA))
        }
    }
}

/**
 * Filter chip: unselected = surfaceContainer, selected = primary with teal shadow. Count is optional.
 *
 * M4-M6: selecting or leaving a chip animates its fill, label, icon and count pill rather than
 * flipping them, and a new count crossfades in while the chip eases to its new width, so a row of
 * chips does not jump when their counts change. Instant under reduce motion (`seeroTween`).
 */
@Composable
fun SeeroFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    count: Int? = null,
) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val disabled = count == 0 && !selected
    val shape = SeeroTheme.shapes.full
    val bg =
        animateColorAsState(
            when {
                selected -> c.primary
                disabled -> x.surfaceLowest
                else -> c.surfaceContainer
            },
            seeroTween(SeeroMotion.Short),
        )
    val fg by animateColorAsState(
        when {
            selected -> c.onPrimary
            disabled -> x.onSurfaceDisabled
            else -> x.onSurfaceSecondary
        },
        seeroTween(SeeroMotion.Short),
    )
    val iconTint by animateColorAsState(
        when {
            selected -> x.primaryBright
            disabled -> x.onSurfaceDisabled
            else -> c.primary
        },
        seeroTween(SeeroMotion.Short),
    )
    val countColor by animateColorAsState(if (selected) c.onPrimary else c.onSurfaceVariant, seeroTween(SeeroMotion.Short))
    val countPill =
        animateColorAsState(
            if (selected) c.onPrimary.copy(alpha = CHIP_COUNT_ALPHA) else x.track,
            seeroTween(SeeroMotion.Short),
        )
    Row(
        modifier
            .heightIn(min = SeeroSpacing.minTouch)
            .then(if (selected) Modifier.seeroShadow(SeeroElevation.Chip, shape, x) else Modifier)
            .clip(shape)
            .drawBehind { drawRect(bg.value) }
            .clickable(enabled = !disabled, role = Role.Checkbox, onClick = onClick)
            .animateContentSize(seeroTween(SeeroMotion.Short))
            .padding(horizontal = SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CHIP_GAP.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(CHIP_ICON.dp), tint = iconTint)
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
        if (count != null) {
            val fade = seeroTween<Float>(SeeroMotion.Short)
            AnimatedContent(
                targetState = count,
                transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) using SizeTransform(clip = false) },
                modifier =
                    Modifier
                        .clip(shape)
                        .drawBehind { drawRect(countPill.value) }
                        .padding(horizontal = CHIP_COUNT_PADDING_H.dp, vertical = CHIP_COUNT_PADDING_V.dp),
            ) { shown ->
                Text(shown.toString(), style = MaterialTheme.typography.labelMedium, color = countColor)
            }
        }
    }
}

enum class SeatState { Available, Few, SoldOut }

fun seatState(left: Int) =
    when {
        left <= 0 -> SeatState.SoldOut
        left <= FEW_SEATS_THRESHOLD -> SeatState.Few
        else -> SeatState.Available
    }

/**
 * Seats-left badge used in the date strip, calendar and host view.
 *
 * Copy comes from `core:localization` (the handoff hard-coded EN/AR here) as a plural, so Arabic
 * reads right for 1, 2, 3–10 and 11+ (M0-M2 review R2-2); the few/available distinction is
 * carried by colour, as both read "N seats left".
 */
@Composable
fun SeatBadge(
    left: Int,
    modifier: Modifier = Modifier,
) {
    val x = SeeroTheme.colors
    val c = MaterialTheme.colorScheme
    val seatsLeft = pluralStringResource(Res.plurals.departure_seats_left, left, left)
    val (bg, fg, text) =
        when (seatState(left)) {
            SeatState.SoldOut -> Triple(c.errorContainer, c.error, stringResource(Res.string.departure_sold_out))
            SeatState.Few -> Triple(c.tertiaryContainer, c.onTertiaryContainer, seatsLeft)
            SeatState.Available -> Triple(x.successContainer, x.onSuccessContainer, seatsLeft)
        }
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = fg,
        modifier =
            modifier
                .clip(SeeroTheme.shapes.full)
                .background(bg)
                .padding(horizontal = SeeroSpacing.sm, vertical = SEAT_BADGE_PADDING_V.dp),
    )
}

/** Bottom action bar: translucent surface, top shadow, price on the start side, CTA on the end side. */
@Composable
fun StickyActionBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .seeroShadow(SeeroElevation.Sticky, RectangleShape, SeeroTheme.colors)
            .background(SeeroTheme.colors.surfaceTranslucent)
            .navigationBarsPadding()
            .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        content = content,
    )
}

/**
 * Image placeholder. Paints surfaceDim immediately so layout, title, price and CTA never wait on
 * the network; the image (Coil 3 AsyncImage) fades in over it.
 */
@Composable
fun ImageGround(
    modifier: Modifier = Modifier,
    scrimTop: Boolean = false,
    scrimBottom: Boolean = false,
    image: @Composable () -> Unit = {},
) {
    val ink = SeeroTheme.colors.scrimInk
    // The scrims are drawn over the image by the ground itself, with their brushes built once per
    // size, rather than as two extra boxes with a new brush each composition (Compose audit L7).
    val scrims =
        if (scrimTop || scrimBottom) {
            Modifier.drawWithCache {
                val top =
                    if (scrimTop) {
                        Brush.verticalGradient(
                            0f to ink.copy(alpha = SCRIM_TOP_ALPHA),
                            SCRIM_TOP_END to ink.copy(alpha = 0f),
                        )
                    } else {
                        null
                    }
                val bottom =
                    if (scrimBottom) {
                        Brush.verticalGradient(
                            SCRIM_BOTTOM_START to ink.copy(alpha = 0f),
                            1f to ink.copy(alpha = SCRIM_BOTTOM_ALPHA),
                        )
                    } else {
                        null
                    }
                onDrawWithContent {
                    drawContent()
                    top?.let { drawRect(it) }
                    bottom?.let { drawRect(it) }
                }
            }
        } else {
            Modifier
        }
    Box(modifier.background(SeeroTheme.colors.surfaceDim).then(scrims)) {
        image()
    }
}

/** Overline label: uppercase + tracked in English, plain in Arabic. */
@Composable
fun Overline(
    text: String,
    modifier: Modifier = Modifier,
) {
    val ar = SeeroTheme.locale.isArabic
    Text(
        text.overlineCase(ar),
        style = SeeroTheme.type.overline,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Surface card. HighContrast swaps the shadow for a 1dp outline ([seeroShadow] draws it). */
@Composable
fun SeeroCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.card
    Column(
        modifier
            .seeroShadow(SeeroElevation.Level1, shape, x)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

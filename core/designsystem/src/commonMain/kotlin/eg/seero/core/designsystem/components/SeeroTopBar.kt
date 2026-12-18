package eg.seero.core.designsystem.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_back
import org.jetbrains.compose.resources.stringResource

/**
 * The pinned app bar of a pushed screen (user, 2026-12-18: "the top bar should be fixed with the back, in all screens").
 * The round back button at the start (its arrow mirrors in RTL), an optional title, and [actions] at the end. It carries
 * the status-bar inset itself (edge-to-edge: each screen handles its own top inset), so it sits at the top of a Column
 * above the content, or over it in a Box.
 *
 * Two progress readings, each 0..1 and read only in the draw phase, so scrolling never recomposes the bar:
 * - [surface]: the bar's own ground. At 0 it has none (the page shows through); at 1 it is the sticky bar's translucent
 *   surface with a hairline `outlineVariant` divider under it, for content that has scrolled under the bar. Once
 *   solid it also takes the touches that land on it, so a tap on its empty middle never reaches the card under it.
 * - [reveal]: the title (with its [leading] avatar or icon, when given) fades in and rises into place. A screen whose
 *   header scrolls into the bar (a collapsing toolbar: the host page, a category page) drives it from how far that
 *   header has gone; by default it follows [surface]. Hidden, the title is not read out, so a screen reader does not
 *   hear the page's heading twice.
 *
 * [SeeroTopBar.Style.OverImage] is for a page that opens on a full-bleed photo (the trip page): the back button is the
 * translucent floating circle that reads on any photo, and [actions] are expected to be the same (the like pill's Hero
 * size). [SeeroTopBar.Style.Plain] is the list pages' `primaryContainer` button ([SeeroBackButton]).
 *
 * Laid out as the list pages' bar always was (16dp start and end, 12dp above and below a 44dp button), so moving a
 * screen onto it moves nothing at rest. Under reduce motion the title appears at once at half way rather than fading
 * and rising, and [animateTopBarSurface] snaps.
 */
interface SeeroTopBar {
    enum class Style { Plain, OverImage }

    @Immutable
    data class Props(
        val onBack: () -> Unit = {},
        /** The page's name, shown as [reveal] rises; null draws no title. */
        val title: String? = null,
        val style: Style = Style.Plain,
    )
}

@Composable
fun SeeroTopBar(
    modifier: Modifier = Modifier,
    props: SeeroTopBar.Props,
    surface: () -> Float = { 0f },
    reveal: () -> Float = surface,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val ground = SeeroTheme.colors.surfaceTranslucent
    val divider = MaterialTheme.colorScheme.outlineVariant
    val currentSurface by rememberUpdatedState(surface)
    val solid by remember { derivedStateOf { currentSurface() >= SOLID_FROM } }
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                // Drawn after the content in the screen's Box, but read first: it is the page's way out.
                .semantics {
                    isTraversalGroup = true
                    traversalIndex = TRAVERSAL_FIRST
                }.then(if (solid) Modifier.blocksTouchesUnder() else Modifier)
                .drawBehind {
                    val alpha = surface().coerceIn(0f, 1f)
                    if (alpha > 0f) {
                        drawRect(ground, alpha = alpha)
                        val line = SeeroBorder.hairline.toPx()
                        drawRect(divider, topLeft = Offset(0f, size.height - line), size = Size(size.width, line), alpha = alpha)
                    }
                }.windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md)
                .testTag(SEERO_TOP_BAR_TAG),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            when (props.style) {
                SeeroTopBar.Style.Plain ->
                    SeeroBackButton(
                        modifier = Modifier.testTag(SEERO_TOP_BAR_BACK_TAG),
                        props = SeeroBackButton.Props(onClick = props.onBack),
                    )
                SeeroTopBar.Style.OverImage ->
                    FloatingBackButton(
                        onClick = props.onBack,
                        modifier = Modifier.testTag(SEERO_TOP_BAR_BACK_TAG),
                    )
            }
            val title = props.title
            if (title != null) {
                BarTitle(title = title, reveal = reveal, leading = leading, modifier = Modifier.weight(1f))
            } else {
                Spacer(Modifier.weight(1f))
            }
            actions?.invoke(this)
        }
    }
}

/**
 * A bar's [SeeroTopBar] surface that eases in and out when [raised] flips (the content under it has scrolled, or a
 * hero has gone), rather than following the scroll pixel by pixel: instant under reduce motion. Read the returned
 * lambda only where the bar reads it (the draw phase).
 */
@Composable
fun animateTopBarSurface(raised: Boolean): () -> Float {
    val progress = animateFloatAsState(if (raised) 1f else 0f, seeroTween())
    return remember(progress) { { progress.value } }
}

@Composable
private fun BarTitle(
    title: String,
    reveal: () -> Float,
    leading: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val reduced = SeeroTheme.reducedMotion
    val currentReveal by rememberUpdatedState(reveal)
    val shown by remember { derivedStateOf { currentReveal() >= SOLID_FROM } }
    Row(
        modifier =
            modifier
                .graphicsLayer {
                    val progress = if (reduced) (if (reveal() >= SOLID_FROM) 1f else 0f) else reveal().coerceIn(0f, 1f)
                    alpha = progress
                    // Rises the last few dp into place, as the header it stands for scrolls up under the bar.
                    translationY = if (reduced) 0f else (1f - progress) * SeeroSpacing.sm.toPx()
                }.then(if (shown) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {}),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A title that changes while shown (a category page switched to another chip) crossfades rather than jumping.
        val fade = seeroTween<Float>()
        AnimatedContent(targetState = title, transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }) { shownTitle ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                leading?.invoke()
                Text(
                    text = shownTitle,
                    // A Latin name inside an Arabic page reads in its own direction.
                    style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(SEERO_TOP_BAR_TITLE_TAG),
                )
            }
        }
    }
}

/**
 * The translucent round back button over a photo (moved from the trip page's hero): the handoff draws it at 38px; it
 * is laid out at the 44dp touch minimum instead, with the float shadow, as the like pill beside it.
 */
@Composable
private fun FloatingBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = SeeroTheme.shapes.full
    Box(
        modifier =
            modifier
                .size(SeeroSpacing.minTouch)
                .seeroShadow(SeeroElevation.Float, shape, SeeroTheme.colors)
                .clip(shape)
                .background(SeeroTheme.colors.surfaceTranslucent)
                .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = SeeroIcons.ArrowBack.outlined(),
            contentDescription = stringResource(Res.string.action_back),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Takes every touch that lands on the solid bar and that its buttons left, so it does not fall through to the list
 * under it. Only while solid: over a hero the bar must let swipes reach the photos.
 */
private fun Modifier.blocksTouchesUnder(): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            do {
                val event = awaitPointerEvent(PointerEventPass.Main)
                event.changes.forEach { if (!it.isConsumed) it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }

/** From here on the bar counts as solid (takes touches) and its title as shown (read out). */
private const val SOLID_FROM = .5f

/** Before the screen's content, which is drawn first. */
private const val TRAVERSAL_FIRST = -1f

/** For tests: the bar, its back button and its title. */
const val SEERO_TOP_BAR_TAG = "seero_top_bar"
const val SEERO_TOP_BAR_BACK_TAG = "seero_top_bar_back"
const val SEERO_TOP_BAR_TITLE_TAG = "seero_top_bar_title"

package eg.seero.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Dp
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShimmer
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.a11y_busy
import org.jetbrains.compose.resources.stringResource

/*
 * Skeleton building blocks (M3-M14): the placeholders a loading screen is drawn from, each a
 * pulsing `surfaceDim` shape (theme/SeeroShimmer.kt). A screen's skeleton mirrors its loaded layout
 * with these, so nothing jumps when the content arrives, and keeps the text-first rule (HANDOFF
 * §loading): what is already known is drawn as text; only what is not shimmers.
 */

/**
 * The root of a loading region (a list's first page, Home's sections, a form still loading). For
 * screen readers it is one "Loading" node instead of silence, as the spinner it replaces was: it
 * clears the semantics of everything inside. That includes fixed text drawn in the region (Home's
 * "All trips", the booking form's "Pick a date", the edit form's labels), which screen readers do not
 * hear until the content arrives. The trip and host pages do not use it, since there the known text
 * (title, price) is the page's real content and must stay readable while the rest loads.
 */
@Composable
fun SeeroSkeleton(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(SeeroSpacing.lg),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val busy = stringResource(Res.string.a11y_busy)
    Column(
        modifier =
            modifier.clearAndSetSemantics {
                contentDescription = busy
                testTag = SEERO_SKELETON_TAG
            },
        verticalArrangement = verticalArrangement,
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

/** For tests: the root of a [SeeroSkeleton]. */
const val SEERO_SKELETON_TAG = "seero_skeleton"

/** One line of text still loading: [SeeroSize.skeletonLine] tall, rounded like the prototypes' 6px lines. */
interface SeeroSkeletonLine {
    @Immutable
    data class Props(
        /** Share of the available width; a paragraph's last line is shorter. */
        val widthFraction: Float = 1f,
        val height: Dp = SeeroSize.skeletonLine,
    )
}

@Composable
fun SeeroSkeletonLine(
    modifier: Modifier = Modifier,
    props: SeeroSkeletonLine.Props = SeeroSkeletonLine.Props(),
) {
    Box(
        modifier
            .fillMaxWidth(props.widthFraction)
            .height(props.height)
            .seeroShimmer(SeeroTheme.shapes.extraSmall),
    )
}

/**
 * A photo, a card's picture, a tile: any rectangle still loading. The caller sizes it (an aspect
 * ratio for photos, so the reserved room is the loaded photo's).
 */
interface SeeroSkeletonBlock {
    @Immutable
    data class Props(
        val shape: Shape = RectangleShape,
    )
}

@Composable
fun SeeroSkeletonBlock(
    modifier: Modifier = Modifier,
    props: SeeroSkeletonBlock.Props = SeeroSkeletonBlock.Props(),
) {
    Box(modifier.seeroShimmer(props.shape))
}

/** An avatar or icon disc still loading. */
interface SeeroSkeletonCircle {
    @Immutable
    data class Props(
        val size: Dp,
    )
}

@Composable
fun SeeroSkeletonCircle(
    modifier: Modifier = Modifier,
    props: SeeroSkeletonCircle.Props,
) {
    Box(modifier.size(props.size).seeroShimmer(SeeroTheme.shapes.full))
}

/**
 * A card still loading: the [SeeroCard] itself (its radius, `level1` shadow and HighContrast outline)
 * is drawn for real, so the page's rhythm is there at once; the placeholders go inside, as the
 * loaded card's content would.
 */
@Composable
fun SeeroSkeletonCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    SeeroCard(modifier = modifier.fillMaxWidth(), content = content)
}

package eg.seero.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroTheme

/**
 * A status-bar-high strip of the translucent surface, drawn over a page whose header runs full-bleed under the status
 * bar (M1-M1 review #2, option a). Once that header has scrolled away, text and cards would pass under the clock with
 * nothing behind them, so the strip fades in while [Props.visible] says so. Place it on top of the scrolling content,
 * at the top of the page.
 *
 * [Props.visible] is read in a derived state, so a scroll that does not change the answer does not recompose.
 *
 * Callers: the trip page (feature:trip-details) and the booking's ticket (feature:booking, GAP-M2).
 */
interface SeeroStatusBarScrim {
    @Immutable
    data class Props(
        val visible: () -> Boolean,
    )
}

@Composable
fun SeeroStatusBarScrim(
    modifier: Modifier = Modifier,
    props: SeeroStatusBarScrim.Props,
) {
    val visible by rememberUpdatedState(props.visible)
    val shown by remember { derivedStateOf { visible() } }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(SeeroMotion.Short, easing = SeeroMotion.Standard),
    )
    // The tag only while shown, so tests can tell the strip being there from it being faded out.
    val tagged = if (shown) Modifier.testTag(STATUS_BAR_SCRIM_TAG) else Modifier
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsTopHeight(WindowInsets.statusBars)
            .graphicsLayer { this.alpha = alpha }
            .background(SeeroTheme.colors.surfaceTranslucent)
            .then(tagged),
    )
}

/** For tests: the status bar's strip, while it is shown. */
const val STATUS_BAR_SCRIM_TAG = "status_bar_scrim"

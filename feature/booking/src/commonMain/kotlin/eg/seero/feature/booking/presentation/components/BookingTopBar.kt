package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.components.SeeroTopBar
import eg.seero.core.designsystem.components.animateTopBarSurface
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.booking_step_of
import org.jetbrains.compose.resources.stringResource

/**
 * The booking flow's app bar (HANDOFF screens 4–5): a round back button, the step's title, and the
 * three-segment step indicator. It carries the status-bar inset itself (edge-to-edge is on and each
 * screen handles its own top inset, M1-M1a review #10).
 *
 * Since 2026-12-18 it is the design system's pinned [SeeroTopBar], as every pushed screen's: it stays above the form,
 * and once [scrolled] says the form has moved under it, its surface and hairline divider ease in. The title is always
 * shown here (the step's name, not a header scrolled into the bar).
 *
 * [step] is 1-based, out of [BOOKING_STEPS].
 */
@Composable
internal fun BookingTopBar(
    title: String,
    step: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // Read here, not by the screen, so only the bar recomposes when the form starts or stops being scrolled.
    scrolled: () -> Boolean = { false },
) {
    val currentScrolled by rememberUpdatedState(scrolled)
    val raised by remember { derivedStateOf { currentScrolled() } }
    SeeroTopBar(
        modifier = modifier,
        props = SeeroTopBar.Props(onBack = onBack, title = title),
        surface = animateTopBarSurface(raised),
        reveal = { 1f },
        actions = { StepIndicator(step) },
    )
}

/** Done and current segments in `primary`, the rest in `track`; read out as "Step 1 of 3". */
@Composable
private fun StepIndicator(step: Int) {
    val description = stringResource(Res.string.booking_step_of, step, BOOKING_STEPS)
    Row(
        modifier = Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        repeat(BOOKING_STEPS) { index ->
            Box(
                Modifier
                    .size(width = SeeroSize.stepSegmentWidth, height = SeeroSize.stepSegmentHeight)
                    .clip(SeeroTheme.shapes.full)
                    .background(if (index < step) MaterialTheme.colorScheme.primary else SeeroTheme.colors.track),
            )
        }
    }
}

/** Date and party, payment, confirmation. */
internal const val BOOKING_STEPS = 3

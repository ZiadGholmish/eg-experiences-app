package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.components.SeeroBackButton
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
 * [step] is 1-based, out of [BOOKING_STEPS].
 */
@Composable
internal fun BookingTopBar(
    title: String,
    step: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        SeeroBackButton(props = SeeroBackButton.Props(onClick = onBack))
        Text(text = title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
        StepIndicator(step)
    }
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

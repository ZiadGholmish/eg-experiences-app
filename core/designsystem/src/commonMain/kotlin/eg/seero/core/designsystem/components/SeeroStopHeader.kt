package eg.seero.core.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing

/**
 * A stop's heading over the people boarding there (MK-M1): a pin, the place, a quiet line under it (counts) and the
 * bus's time at the end in `primary`. One heading for screen readers, so they jump from stop to stop. Strings only: the
 * caller formats the place, the time (left to right) and the line.
 *
 * Callers: host mode's manifest (feature:host-workspace) and guide mode's (feature:guide), grouped by pickup point.
 */
interface SeeroStopHeader {
    @Immutable
    data class Props(
        val place: String,
        val detail: String? = null,
        val time: String? = null,
        val testTag: String? = null,
    )
}

@Composable
fun SeeroStopHeader(
    modifier: Modifier = Modifier,
    props: SeeroStopHeader.Props,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = SeeroSpacing.sm)
                .semantics(mergeDescendants = true) { heading() }
                .then(props.testTag?.let { Modifier.testTag(it) } ?: Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Icon(SeeroIcons.PinDrop.filled(), contentDescription = null, tint = c.primary, modifier = Modifier.size(SeeroSize.iconMedium))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(text = props.place, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            props.detail?.let { Text(text = it, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant) }
        }
        props.time?.let { Text(text = it, style = MaterialTheme.typography.titleSmall, color = c.primary) }
    }
}

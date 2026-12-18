package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme

/**
 * A small icon + label pill in an app bar, on `primaryContainer` (HANDOFF Home: the app bar's
 * `map` + "Map" button; the map screen's way back, "List"). A way around the app, not the goal of
 * the screen, so never coral. At least the 44dp touch height. Promoted when the map screen (M4-M2)
 * became its second caller next to Home.
 */
interface SeeroPillButton {
    @Immutable
    data class Props(
        val text: String,
        val icon: SeeroIcons,
        val onClick: () -> Unit = {},
        /** False while it cannot work (MO-M3: offline, for an action that needs the server): greyed, not tappable. */
        val enabled: Boolean = true,
    )
}

@Composable
fun SeeroPillButton(
    modifier: Modifier = Modifier,
    props: SeeroPillButton.Props,
) {
    Row(
        modifier =
            modifier
                .heightIn(min = SeeroSpacing.minTouch)
                .clip(SeeroTheme.shapes.full)
                .background(if (props.enabled) MaterialTheme.colorScheme.primaryContainer else SeeroTheme.colors.surfaceLowest)
                .clickable(enabled = props.enabled, role = Role.Button, onClick = props.onClick)
                .padding(horizontal = SeeroSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        val ink = if (props.enabled) MaterialTheme.colorScheme.primary else SeeroTheme.colors.onSurfaceDisabled
        Icon(
            imageVector = props.icon.outlined(),
            // The label says it; the icon would only repeat it.
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
        Text(
            text = props.text,
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            maxLines = 1,
        )
    }
}

package eg.seero.core.designsystem.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroTheme

/**
 * The full-width secondary action: outlined, pill-shaped, its label in `primary`, never coral (coral is the screen's
 * one step forward, [SeeroPrimaryButton]). At least the 48dp touch height.
 *
 * Callers: a bottom sheet's way out ([SeeroBottomSheet.Props.cancel]), and the held-seats pay bar's "Pay another way"
 * (feature:booking, 2026-11-19), which promoted it from the sheet.
 */
interface SeeroSecondaryButton {
    @Immutable
    data class Props(
        val text: String,
        val onClick: () -> Unit = {},
        val enabled: Boolean = true,
        val testTag: String? = null,
    )
}

@Composable
fun SeeroSecondaryButton(
    modifier: Modifier = Modifier,
    props: SeeroSecondaryButton.Props,
) {
    OutlinedButton(
        onClick = props.onClick,
        enabled = props.enabled,
        shape = SeeroTheme.shapes.full,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .then(props.testTag?.let { Modifier.testTag(it) } ?: Modifier),
    ) {
        Text(props.text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

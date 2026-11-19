package eg.bahr.core.designsystem.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrTheme

/**
 * The full-width secondary action: outlined, pill-shaped, its label in `primary`, never coral (coral is the screen's
 * one step forward, [BahrPrimaryButton]). At least the 48dp touch height.
 *
 * Callers: a bottom sheet's way out ([BahrBottomSheet.Props.cancel]), and the held-seats pay bar's "Pay another way"
 * (feature:booking, 2026-11-19), which promoted it from the sheet.
 */
interface BahrSecondaryButton {
    @Immutable
    data class Props(
        val text: String,
        val onClick: () -> Unit = {},
        val enabled: Boolean = true,
        val testTag: String? = null,
    )
}

@Composable
fun BahrSecondaryButton(
    modifier: Modifier = Modifier,
    props: BahrSecondaryButton.Props,
) {
    OutlinedButton(
        onClick = props.onClick,
        enabled = props.enabled,
        shape = BahrTheme.shapes.full,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = BahrSize.touchTarget)
                .then(props.testTag?.let { Modifier.testTag(it) } ?: Modifier),
    ) {
        Text(props.text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

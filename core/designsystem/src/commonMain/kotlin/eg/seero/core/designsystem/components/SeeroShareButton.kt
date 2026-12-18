package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_share
import org.jetbrains.compose.resources.stringResource

/**
 * Share, as a [SeeroTopBar] action beside the bar's back button and in its style: not coral, it is no booking step.
 * Moved from the collection page (MC-M1) when the trip and host pages became its next callers (MDL-M1).
 * - [SeeroTopBar.Style.Plain]: the list pages' round `primaryContainer` button, as [SeeroBackButton].
 * - [SeeroTopBar.Style.OverImage]: the translucent floating circle over a photo (the trip page's hero: back / share /
 *   favourite, HANDOFF screen 3), as the bar's floating back button.
 *
 * Read out as "Share". [Props.onClick] gets the button's bounds in the Compose root, in pixels, for
 * [eg.seero.core.designsystem.platform.ShareSheet]'s iPad popover arrow. They are kept in a plain holder written at
 * placement, so a layout pass never recomposes anything.
 */
interface SeeroShareButton {
    @Immutable
    data class Props(
        val style: SeeroTopBar.Style = SeeroTopBar.Style.Plain,
        val onClick: (anchor: Rect?) -> Unit = {},
    )
}

@Composable
fun SeeroShareButton(
    modifier: Modifier = Modifier,
    props: SeeroShareButton.Props,
) {
    val bounds = remember { BoundsHolder() }
    val shape = SeeroTheme.shapes.full
    val overImage = props.style == SeeroTopBar.Style.OverImage
    Box(
        modifier =
            modifier
                .size(SeeroSpacing.minTouch)
                .onPlaced { bounds.rect = it.boundsInRoot() }
                .then(if (overImage) Modifier.seeroShadow(SeeroElevation.Float, shape, SeeroTheme.colors) else Modifier)
                .clip(shape)
                .background(if (overImage) SeeroTheme.colors.surfaceTranslucent else MaterialTheme.colorScheme.primaryContainer)
                .clickable(role = Role.Button, onClick = { props.onClick(bounds.rect) }),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = SeeroIcons.IosShare.outlined(),
            contentDescription = stringResource(Res.string.action_share),
            tint = if (overImage) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            // Each at its neighbour's size: the plain back arrow's medium icon, the floating back arrow's full one.
            modifier = if (overImage) Modifier else Modifier.size(SeeroSize.iconMedium),
        )
    }
}

/** Where the button was last placed; read only when it is tapped. */
private class BoundsHolder {
    var rect: Rect? = null
}

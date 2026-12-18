package eg.seero.core.catalog.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroTheme

/**
 * A category's tinted tile (HANDOFF Home → category row): its filled [icon] (a Material Symbols name)
 * on the container of its [tone] (the contract's `Tone`). Home's category row draws one per category
 * (M4-M1), and the category page's header the one it is about (M4-M1b). Decorative: the caption or
 * label next to it is what gets read.
 *
 * [compact] is the small tile in front of the category's name in the page's pinned bar, once the header has scrolled up
 * into it (2026-12-18): the size of the host page's small photo there, its corners and icon scaled down with it.
 */
@Composable
fun CategoryTile(
    icon: String?,
    tone: String?,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val tint = toneTint(tone).colors()
    Box(
        modifier =
            modifier
                .size(if (compact) SeeroSize.avatarSmall else SeeroSize.categoryTile)
                .clip(if (compact) SeeroTheme.shapes.small else SeeroTheme.shapes.extraLarge)
                .background(tint.container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = symbolIcon(icon).filled(),
            contentDescription = null,
            tint = tint.icon,
            modifier = Modifier.size(if (compact) SeeroSize.iconMedium else SeeroSize.iconLarge),
        )
    }
}

package eg.seero.feature.reviews.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eg.seero.core.designsystem.components.SeeroSkeletonCard
import eg.seero.core.designsystem.components.SeeroSkeletonCircle
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing

/**
 * A [ReviewCard] still loading (M3-M14): the card, the avatar's circle, the name and date line, and
 * two lines of text, at the loaded card's padding and gaps.
 */
@Composable
internal fun ReviewCardSkeleton() {
    SeeroSkeletonCard {
        Column(modifier = Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                SeeroSkeletonCircle(props = SeeroSkeletonCircle.Props(size = SeeroSize.avatarSmall))
                SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = REVIEW_SKELETON_NAME_WIDTH))
            }
            SeeroSkeletonLine()
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = REVIEW_SKELETON_LAST_LINE_WIDTH))
        }
    }
}

/** The skeleton's name line (a share of the row after the avatar) and its paragraph's shorter last line. */
private const val REVIEW_SKELETON_NAME_WIDTH = .4f
private const val REVIEW_SKELETON_LAST_LINE_WIDTH = .6f

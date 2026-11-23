package eg.bahr.core.designsystem.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import eg.bahr.core.designsystem.icon.BahrIcons
import eg.bahr.core.designsystem.theme.BahrSize
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.offline_banner_body
import eg.bahr.core.localization.generated.resources.offline_banner_title
import eg.bahr.core.localization.generated.resources.offline_needs_connection
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * "You're offline" (MO-M3): one quiet band over what a screen shows from the phone while the platform says there is no
 * connection. It says so at once, instead of after a request times out, and under it, when the screen knows, when what is
 * shown was last current ([BahrLastUpdated]: "Last updated 10:42"). Tonal (`surfaceVariant`), never an error colour:
 * nothing went wrong, and the screen still works from what is kept.
 *
 * A live region: a screen reader says it when it appears. Callers: My trips (feature:mytrips) and a booking's details
 * (feature:booking), in the place the "Last updated" line had (it is that line's frame while offline).
 */
interface BahrOfflineBanner {
    @Immutable
    data class Props(
        /** When what is shown was last current (the server's clock); null when the screen cannot tell. */
        val lastUpdated: Instant? = null,
        val now: Instant = Clock.System.now(),
    )
}

@Composable
fun BahrOfflineBanner(
    modifier: Modifier = Modifier,
    props: BahrOfflineBanner.Props = BahrOfflineBanner.Props(),
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(BahrTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = BahrSpacing.md, vertical = BahrSpacing.sm)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag(OFFLINE_BANNER_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.md),
    ) {
        Icon(
            BahrIcons.CloudOff.outlined(),
            // The title says it.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(BahrSize.iconMedium),
        )
        Column(verticalArrangement = Arrangement.spacedBy(BahrSpacing.xs)) {
            Text(
                text = stringResource(Res.string.offline_banner_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.offline_banner_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            props.lastUpdated?.let { BahrLastUpdated(props = BahrLastUpdated.Props(at = it, now = props.now)) }
        }
    }
}

/** For tests: a [BahrOfflineBanner] on screen. */
const val OFFLINE_BANNER_TAG = "bahr_offline_banner"

/**
 * "Needs a connection" (MO-M3): the line under an action that needs the server (cancel, pay, change the method, review)
 * while the phone is offline. The action is shown disabled, never queued, and this says why in a few words. One wording
 * for every such action, so the traveller learns it once.
 */
@Composable
fun BahrNeedsConnection(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.testTag(NEEDS_CONNECTION_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BahrSpacing.xs),
    ) {
        Icon(
            BahrIcons.CloudOff.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(BahrSize.iconSmall),
        )
        Text(
            text = stringResource(Res.string.offline_needs_connection),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** For tests: a [BahrNeedsConnection] line on screen. */
const val NEEDS_CONNECTION_TAG = "bahr_needs_connection"

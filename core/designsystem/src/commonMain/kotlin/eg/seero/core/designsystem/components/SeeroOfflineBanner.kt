package eg.seero.core.designsystem.components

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
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.offline_banner_body
import eg.seero.core.localization.generated.resources.offline_banner_title
import eg.seero.core.localization.generated.resources.offline_needs_connection
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * "You're offline" (MO-M3): one quiet band over what a screen shows from the phone while the platform says there is no
 * connection. It says so at once, instead of after a request times out, and under it, when the screen knows, when what is
 * shown was last current ([SeeroLastUpdated]: "Last updated 10:42"). Tonal (`surfaceVariant`), never an error colour:
 * nothing went wrong, and the screen still works from what is kept.
 *
 * A live region: a screen reader says it when it appears. Callers: My trips (feature:mytrips) and a booking's details
 * (feature:booking), in the place the "Last updated" line had (it is that line's frame while offline).
 */
interface SeeroOfflineBanner {
    @Immutable
    data class Props(
        /** When what is shown was last current (the server's clock); null when the screen cannot tell. */
        val lastUpdated: Instant? = null,
        val now: Instant = Clock.System.now(),
    )
}

@Composable
fun SeeroOfflineBanner(
    modifier: Modifier = Modifier,
    props: SeeroOfflineBanner.Props = SeeroOfflineBanner.Props(),
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = SeeroSpacing.md, vertical = SeeroSpacing.sm)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag(OFFLINE_BANNER_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Icon(
            SeeroIcons.CloudOff.outlined(),
            // The title says it.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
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
            props.lastUpdated?.let { SeeroLastUpdated(props = SeeroLastUpdated.Props(at = it, now = props.now)) }
        }
    }
}

/** For tests: a [SeeroOfflineBanner] on screen. */
const val OFFLINE_BANNER_TAG = "seero_offline_banner"

/**
 * "Needs a connection" (MO-M3): the line under an action that needs the server (cancel, pay, change the method, review)
 * while the phone is offline. The action is shown disabled, never queued, and this says why in a few words. One wording
 * for every such action, so the traveller learns it once.
 */
@Composable
fun SeeroNeedsConnection(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.testTag(NEEDS_CONNECTION_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Icon(
            SeeroIcons.CloudOff.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(
            text = stringResource(Res.string.offline_needs_connection),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** For tests: a [SeeroNeedsConnection] line on screen. */
const val NEEDS_CONNECTION_TAG = "seero_needs_connection"

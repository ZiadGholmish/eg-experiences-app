package eg.bahr.core.designsystem.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import eg.bahr.core.designsystem.format.BahrFormat
import eg.bahr.core.localization.generated.resources.Res
import eg.bahr.core.localization.generated.resources.kept_last_updated
import eg.bahr.core.localization.generated.resources.kept_last_updated_on
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * "Last updated 10:42" (MO-M1): one quiet line over what a screen shows from the phone because the server could not be
 * reached, so stored data is never passed off as live. The time is the phone's local time, 24 h and left to right; on
 * another day than [Props.now] the day comes first ("Last updated 18 Nov, 10:42").
 *
 * Callers: My trips (feature:mytrips) and a booking's details (feature:booking). MO-M3 adds the offline banner around it.
 */
interface BahrLastUpdated {
    @Immutable
    data class Props(
        val at: Instant,
        val now: Instant = Clock.System.now(),
        val timeZone: TimeZone = TimeZone.currentSystemDefault(),
    )
}

@Composable
fun BahrLastUpdated(
    modifier: Modifier = Modifier,
    props: BahrLastUpdated.Props,
) {
    val at = props.at.toLocalDateTime(props.timeZone)
    val time = BahrFormat.ltr(BahrFormat.time(at.time))
    val text =
        if (at.date == props.now.toLocalDateTime(props.timeZone).date) {
            stringResource(Res.string.kept_last_updated, time)
        } else {
            stringResource(Res.string.kept_last_updated_on, BahrFormat.dayMonth(at.date), time)
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.testTag(LAST_UPDATED_TAG),
    )
}

const val LAST_UPDATED_TAG = "kept_last_updated"

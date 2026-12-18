package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import eg.seero.core.designsystem.theme.SeeroExtendedColors
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme

/**
 * Tinted status pill: a category on a trip card, "Verified host", a booking's status.
 *
 * Not in the handoff (it only has the seat-specific [SeatBadge]); kept from the provisional
 * `EgBadge` because three screens use it, and rebuilt on Seero tokens. The tone decides the
 * container/content pair, so a caller cannot pass raw colours.
 */
interface SeeroBadge {
    /**
     * Mirrors the contract's `Tone` enum (openapi.yaml), so a server-sent tone maps one-to-one; plus [Error], the app's
     * own tone for a status that ended badly (a cancelled booking, M6-M1), which no server tone names.
     */
    enum class Tone { Primary, Secondary, Tertiary, Quaternary, Success, Error }

    @Immutable
    data class Props(
        val text: String,
        val tone: Tone = Tone.Primary,
    )
}

@Composable
fun SeeroBadge(
    modifier: Modifier = Modifier,
    props: SeeroBadge.Props,
) {
    val (container, content) = props.tone.colors()
    Text(
        text = props.text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        maxLines = 1,
        // A badge given less room than its text (a narrow trip card beside the heart, MP-M1) ends in "…", never cut.
        overflow = TextOverflow.Ellipsis,
        modifier =
            modifier
                .clip(SeeroTheme.shapes.full)
                .background(container)
                .padding(horizontal = SeeroSpacing.sm, vertical = SeeroSpacing.xs),
    )
}

/**
 * The tone's container and content colours, in the current theme. The content colour is the dark
 * "on container" role, so it reads at ≥ 3:1 on a light surface too (the bottom bar's tab tones, M4-M8).
 */
@Composable
fun SeeroBadge.Tone.colors(): Pair<Color, Color> = colorsIn(MaterialTheme.colorScheme, SeeroTheme.colors)

/** [colors] for a given theme, outside composition, so a test can check every theme's pairs. */
internal fun SeeroBadge.Tone.colorsIn(
    c: ColorScheme,
    x: SeeroExtendedColors,
): Pair<Color, Color> =
    when (this) {
        SeeroBadge.Tone.Primary -> c.primaryContainer to c.onPrimaryContainer
        SeeroBadge.Tone.Secondary -> c.secondaryContainer to c.onSecondaryContainer
        // tertiaryContainer is the hold / sold-out ground (tokens.json), not the action colour.
        SeeroBadge.Tone.Tertiary -> c.tertiaryContainer to c.onTertiaryContainer
        SeeroBadge.Tone.Quaternary -> x.quaternaryContainer to x.onQuaternaryContainer
        SeeroBadge.Tone.Success -> x.successContainer to x.onSuccessContainer
        // The scheme's error pair: what the inbox tints a cancelled booking's row with.
        SeeroBadge.Tone.Error -> c.errorContainer to c.onErrorContainer
    }

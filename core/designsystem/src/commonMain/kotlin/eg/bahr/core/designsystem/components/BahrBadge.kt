package eg.bahr.core.designsystem.components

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
import eg.bahr.core.designsystem.theme.BahrExtendedColors
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme

/**
 * Tinted status pill: a category on a trip card, "Verified host", a booking's status.
 *
 * Not in the handoff (it only has the seat-specific [SeatBadge]); kept from the provisional
 * `EgBadge` because three screens use it, and rebuilt on Bahr tokens. The tone decides the
 * container/content pair, so a caller cannot pass raw colours.
 */
interface BahrBadge {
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
fun BahrBadge(
    modifier: Modifier = Modifier,
    props: BahrBadge.Props,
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
                .clip(BahrTheme.shapes.full)
                .background(container)
                .padding(horizontal = BahrSpacing.sm, vertical = BahrSpacing.xs),
    )
}

/**
 * The tone's container and content colours, in the current theme. The content colour is the dark
 * "on container" role, so it reads at ≥ 3:1 on a light surface too (the bottom bar's tab tones, M4-M8).
 */
@Composable
fun BahrBadge.Tone.colors(): Pair<Color, Color> = colorsIn(MaterialTheme.colorScheme, BahrTheme.colors)

/** [colors] for a given theme, outside composition, so a test can check every theme's pairs. */
internal fun BahrBadge.Tone.colorsIn(
    c: ColorScheme,
    x: BahrExtendedColors,
): Pair<Color, Color> =
    when (this) {
        BahrBadge.Tone.Primary -> c.primaryContainer to c.onPrimaryContainer
        BahrBadge.Tone.Secondary -> c.secondaryContainer to c.onSecondaryContainer
        // tertiaryContainer is the hold / sold-out ground (tokens.json), not the action colour.
        BahrBadge.Tone.Tertiary -> c.tertiaryContainer to c.onTertiaryContainer
        BahrBadge.Tone.Quaternary -> x.quaternaryContainer to x.onQuaternaryContainer
        BahrBadge.Tone.Success -> x.successContainer to x.onSuccessContainer
        // The scheme's error pair: what the inbox tints a cancelled booking's row with.
        BahrBadge.Tone.Error -> c.errorContainer to c.onErrorContainer
    }

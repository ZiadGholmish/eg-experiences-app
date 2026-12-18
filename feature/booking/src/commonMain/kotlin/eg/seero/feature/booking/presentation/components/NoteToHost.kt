package eg.seero.feature.booking.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.booking_note_hint
import eg.seero.core.localization.generated.resources.booking_note_label
import eg.seero.core.localization.generated.resources.note_counter
import eg.seero.core.localization.generated.resources.note_too_long
import eg.seero.feature.booking.model.NOTE_MAX_LENGTH
import org.jetbrains.compose.resources.stringResource

/**
 * "Note to the host (optional)" (MN-M1, user 2026-12-09): on the date + party step, in the open under the party, so
 * "kids, preferences…" is written where the seats are chosen. Several lines, with the count as the server counts it
 * ([length], code points after trimming) and, past [NOTE_MAX_LENGTH], why the hold waits. The return key starts a new
 * line; the screen's `imePadding` keeps the box above the keyboard.
 */
@Composable
internal fun NoteToHostField(
    note: String,
    length: Int,
    tooLong: Boolean,
    onNoteChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SeeroFormField(
        modifier = modifier,
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.booking_note_label),
                value = note,
                onValueChange = onNoteChange,
                placeholder = stringResource(Res.string.booking_note_hint),
                counter = stringResource(Res.string.note_counter, length, NOTE_MAX_LENGTH),
                error = if (tooLong) stringResource(Res.string.note_too_long, NOTE_MAX_LENGTH) else null,
                imeAction = ImeAction.Default,
                minLines = NOTE_MIN_LINES,
                testTag = NOTE_FIELD_TAG,
            ),
    )
}

/** Three lines: room for a sentence or two before it grows, and plainly a box to write in. */
private const val NOTE_MIN_LINES = 3

/** The note to the host, for tests. */
internal const val NOTE_FIELD_TAG = "booking_note_field"

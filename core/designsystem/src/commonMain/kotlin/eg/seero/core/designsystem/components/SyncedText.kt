package eg.seero.core.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/**
 * A text field's value and change handler for text a view model owns, given to `BasicTextField` / `OutlinedTextField`
 * in place of the view model's text and handler (user bug, 2026-12-09, iPhone).
 *
 * Why: a view model's text comes back through a StateFlow a frame after the key, and the field recomposes in between
 * with the old text. `BasicTextField(String)` then cuts its cursor down to that shorter text and keeps it: after the
 * first key into an empty field the cursor sat at the start, and "010…" came out "10…0". With [value] the field gets
 * its own text back at once, so it never sees the old one.
 *
 * Still the `String` overload, on purpose: it reports each change of text against the last one it reported, so two
 * edits before a frame (a key and its backspace, an autocorrection's delete then insert) both reach the caller. The
 * `TextFieldValue` overload compares with the value of its last composition and drops an edit back to it.
 *
 * Callers: [SeeroFormField], feature:booking's guest details, feature:trip-details' waiting-list email,
 * feature:host-workspace's broadcast message, feature:reviews' review text.
 */
class SyncedText internal constructor(
    /** What the field shows: its own text while the caller catches up, else the caller's. */
    val value: String,
    /** Give to the field's `onValueChange`; tells the caller of every change of text. */
    val onValueChange: (String) -> Unit,
)

/** [SyncedText] for [value], the caller's text, which [onValueChange] is told of. See [FieldText] for the rules. */
@Composable
fun rememberSyncedText(
    value: String,
    onValueChange: (String) -> Unit,
): SyncedText {
    val text = remember { FieldText(value) }
    LaunchedEffect(text.sent) { text.awaitCaller() }
    return SyncedText(text.shown(value)) { edited ->
        if (text.edit(edited, value)) onValueChange(edited)
    }
}

/**
 * The field's own text. Until the caller hands back what was [sent], the field shows it. Text the caller sets from
 * outside (a draft typed in another tab, a form cleared) replaces it. Text the caller refuses (a `take(max)`) is given
 * up after [CALLER_FRAMES] frames, and the caller's shows again.
 */
@Stable
internal class FieldText(
    initial: String,
) {
    private var text by mutableStateOf(initial)

    /** Text sent to the caller that it has not handed back yet. */
    var sent by mutableStateOf<String?>(null)
        private set

    fun shown(value: String): String =
        when {
            // The caller has not caught up yet.
            sent != null -> text
            else -> value
        }

    /**
     * Takes an edit; true when it differs from what the caller last knows of ([sent], else [value], the caller's text
     * at the last composition), which is when the caller hears of it.
     */
    fun edit(
        edited: String,
        value: String,
    ): Boolean {
        text = edited
        if (edited == (sent ?: value)) return false
        sent = edited
        return true
    }

    suspend fun awaitCaller() {
        if (sent == null) return
        repeat(CALLER_FRAMES) { withFrameNanos {} }
        sent = null
    }
}

/** Frames a caller gets to hand an edit back before the field shows the caller's text again (see [FieldText]). */
private const val CALLER_FRAMES = 2

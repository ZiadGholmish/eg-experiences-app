package eg.seero.core.designsystem.components

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * User bug, 2026-12-09 (iPhone, "Complete your profile"): after the first key typed into an empty field the cursor
 * jumped to the start, so "01012345678" came out "10123456780". A view model's text reaches the screen through a
 * StateFlow a frame after the key, and the field recomposed in between with the old text: `BasicTextField(String)`
 * cut its cursor down to that shorter text and kept it there. Here the caller hands the text back a frame late the
 * same way, so the field must keep its own cursor until the caller catches up (SyncedText).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ar")
class SeeroFormFieldCursorTest {
    @get:Rule
    val compose = createComposeRule()

    /** What the caller hands the field. */
    private var value by mutableStateOf("")

    /** What the field last sent up. */
    private var typed by mutableStateOf<String?>(null)

    private fun show(
        leftToRight: Boolean = false,
        locale: SeeroLocale = SeeroLocale.Arabic,
        onValueChange: (String) -> Unit = { typed = it },
        minLines: Int = 1,
    ) {
        compose.setContent {
            SeeroTheme(locale = locale) {
                SeeroFormField(
                    props =
                        SeeroFormField.Props(
                            label = "Mobile",
                            value = value,
                            onValueChange = onValueChange,
                            leftToRight = leftToRight,
                            testTag = FIELD_TAG,
                            minLines = minLines,
                            // A multi-line box (MN-M1's note): the return key writes a new line.
                            imeAction = if (minLines > 1) ImeAction.Default else ImeAction.Next,
                        ),
                )
                // A frame late, as a view model's StateFlow collected by the screen.
                LaunchedEffect(typed) {
                    val text = typed ?: return@LaunchedEffect
                    withFrameNanos {}
                    value = text
                }
            }
        }
    }

    private fun shownText(): String =
        compose
            .onNodeWithTag(FIELD_TAG)
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text

    /** One key at a time; performTextInput focuses the field itself (a second tap would open Robolectric's magnifier, which crashes). */
    private fun typeKeys(keys: String) {
        keys.forEach {
            compose.onNodeWithTag(FIELD_TAG).performTextInput(it.toString())
            compose.waitForIdle()
        }
    }

    @Test
    fun `keys typed into an empty field stay in the order typed while the caller catches up a frame late`() {
        show(leftToRight = true)

        typeKeys(MOBILE)

        assertEquals(MOBILE, value)
        assertEquals(MOBILE, shownText())
    }

    @Test
    fun `an Arabic-direction field keeps the order typed too`() {
        show()

        typeKeys(NAME)

        assertEquals(NAME, value)
        assertEquals(NAME, shownText())
    }

    @Test
    fun `an English field keeps the order typed too`() {
        show(locale = SeeroLocale.English)

        typeKeys(NAME)

        assertEquals(NAME, value)
        assertEquals(NAME, shownText())
    }

    @Test
    fun `a key typed into the middle stays where the cursor is while the caller catches up`() {
        show(leftToRight = true)
        typeKeys("0101")

        compose.onNodeWithTag(FIELD_TAG).performTextInputSelection(TextRange(2))
        compose.waitForIdle()
        typeKeys("98")

        assertEquals("019801", value)
        assertEquals("019801", shownText())
    }

    @Test
    fun `a backspace takes the last key away`() {
        show()
        typeKeys("abc")

        compose.onNodeWithTag(FIELD_TAG).performKeyInput { pressKey(Key.Backspace) }
        compose.waitForIdle()
        typeKeys("d")

        assertEquals("abd", value)
        assertEquals("abd", shownText())
    }

    @Test
    fun `two edits before a frame both reach the caller, the second undoing the first`() {
        show()
        compose.onNodeWithTag(FIELD_TAG).performTextInput("M")
        compose.waitForIdle()

        // A key and its undo (a backspace, an autocorrection's delete) before the field draws again: the second edit's
        // text is the text last drawn, and still has to reach the caller, which by then has "Mo".
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(FIELD_TAG).performTextInput("o")
        compose.onNodeWithTag(FIELD_TAG).performTextReplacement("M")
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        repeat(SETTLE_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()

        assertEquals("M", value)
        assertEquals("M", shownText())
    }

    @Test
    fun `a form cleared while the field is focused shows empty, and the next key starts it again`() {
        show()
        typeKeys("Mona")

        value = ""
        compose.waitForIdle()
        assertEquals("", shownText())
        typeKeys("Z")

        assertEquals("Z", value)
        assertEquals("Z", shownText())
    }

    @Test
    fun `text the caller sets from outside replaces the field's`() {
        show()
        typeKeys("M")

        // E.g. a draft typed in another tab's sheet. The cursor stays where it was, as BasicTextField(String) keeps it.
        value = "Mona"
        compose.waitForIdle()

        assertEquals("Mona", shownText())
    }

    @Test
    fun `text the caller refuses goes back to the caller's`() {
        // Cut at once (a view model's `take(max)`): the caller's value never takes the refused key.
        show(onValueChange = { value = it.take(MAX) })

        typeKeys("abcd")
        // The field waits a couple of frames for a late caller before it gives in.
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        assertEquals("abc", value)
        assertEquals("abc", shownText())
    }

    /**
     * MN-M1: the note to the host is a multi-line [SeeroFormField] fed from a view model the same way. Typed key by key,
     * the return key included, the lines stay in the order typed while the caller is a frame behind.
     */
    @Test
    fun `a multi-line field keeps every key and new line in order while the caller catches up`() {
        show(minLines = NOTE_LINES)

        typeKeys(NOTE)

        assertEquals(NOTE, value)
        assertEquals(NOTE, shownText())
    }

    @Test
    fun `a key typed into the middle of a multi-line field stays where the cursor is`() {
        show(minLines = NOTE_LINES, locale = SeeroLocale.English)
        typeKeys("Two\nfour")

        // After "Two\n": the start of the second line.
        compose.onNodeWithTag(FIELD_TAG).performTextInputSelection(TextRange(4))
        compose.waitForIdle()
        typeKeys("kids, one is ")

        assertEquals("Two\nkids, one is four", value)
        assertEquals("Two\nkids, one is four", shownText())
    }

    private companion object {
        const val FIELD_TAG = "field"
        const val MOBILE = "01012345678"
        const val NAME = "Mona Ali"
        const val MAX = 3
        const val NOTE_LINES = 3
        const val NOTE = "أطفال\nأكل نباتي"

        /** More than the frames the field waits for a late caller. */
        const val SETTLE_FRAMES = 4
    }
}

package eg.seero.feature.booking.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.presentation.components.NOTE_FIELD_TAG
import eg.seero.feature.booking.presentation.components.PHONE_FIELD_TAG
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The phone field on date + party stays above the sticky bar once the keyboard is up (M2-M1
 * follow-up, M2-M2 review #2). The keyboard is a real IME inset dispatched to the window, the way the
 * platform delivers it; the field is focused first, as a tap does, and the inset arrives after.
 *
 * No app code does this: Compose's own bring-into-view for a focused text field re-runs as the IME
 * inset shrinks the form. M2-M2 shipped a helper for it (`keptAboveKeyboard`); with it stubbed out
 * this test still passed and its goldens were pixel-identical (M2-M2 review R2-1), so it was removed
 * in M2-M4 and this test stays as the guard for the platform behaviour. A real soft keyboard on a
 * device is still the M2 integration check's.
 *
 * The asserts measure the phone field itself (by tag) with unclipped geometry, `positionInRoot` +
 * `size`: the floating label sits on the field's top border, and `boundsInRoot` is clipped by the
 * scroll viewport, so either would pass with the field half hidden.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class BookingKeyboardTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun edgeToEdge() {
        // As MainActivity (enableEdgeToEdge): the window hands the insets to Compose.
        compose.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
    }

    @Test
    fun phoneFieldStaysAboveTheBarEnglish() = check(AppLanguage.ENGLISH, "Hold seats and pay")

    @Test
    fun phoneFieldStaysAboveTheBarArabic() = check(AppLanguage.ARABIC, "احجز المقاعد وادفع")

    /**
     * MV-M12 (user bug: "can't type 010", the screen jumps on each digit): with the keyboard up, typing the number key by
     * key keeps every key, the leading 0 too, with the cursor after the last one, and the form does not move under the
     * field as it is typed into (it was brought into view once, when it took the focus).
     */
    @Test
    fun typingKeyByKeyKeepsEveryDigitAndTheFormStillArabic() = typeKeyByKey(AppLanguage.ARABIC)

    @Test
    fun typingKeyByKeyKeepsEveryDigitAndTheFormStillEnglish() = typeKeyByKey(AppLanguage.ENGLISH)

    private fun typeKeyByKey(language: AppLanguage) {
        val vm = showForm(language)
        raiseKeyboard()

        val field = compose.onNodeWithTag(PHONE_FIELD_TAG)
        val top = field.fetchSemanticsNode().positionInRoot.y
        NUMBER.forEachIndexed { i, digit ->
            field.performTextInput(digit.toString())
            compose.waitForIdle()
            val typed = NUMBER.take(i + 1)
            assertEquals(typed, vm.uiState.value.guestPhone)
            val node = field.fetchSemanticsNode()
            assertEquals(typed, node.config[SemanticsProperties.EditableText].text)
            assertEquals(TextRange(typed.length), node.config[SemanticsProperties.TextSelectionRange], "the cursor after $typed")
            assertEquals(top, node.positionInRoot.y, "the form moved under the field after $typed")
        }
        assertTrue(vm.uiState.value.isPhoneValid)
        compose.captureScreenshot("booking_phone_typed_${language.tag}")
    }

    /**
     * MN-M1: the note to the host, focused and written in with the keyboard up: it stays above the sticky bar, and the
     * return key gives a new line in the note (not a hold).
     */
    @Test
    fun noteFieldStaysAboveTheBarArabic() = writeNote(AppLanguage.ARABIC, "احجز المقاعد وادفع")

    @Test
    fun noteFieldStaysAboveTheBarEnglish() = writeNote(AppLanguage.ENGLISH, "Hold seats and pay")

    private fun writeNote(
        language: AppLanguage,
        cta: String,
    ) {
        val vm = showForm(language)
        raiseKeyboard(NOTE_FIELD_TAG)

        compose.onNodeWithTag(NOTE_FIELD_TAG).performTextInput(NOTE)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()

        assertEquals(NOTE, vm.uiState.value.note)
        assertNull(vm.uiState.value.held, "the return key is a new line, not a hold")
        val rootHeight =
            compose
                .onRoot()
                .fetchSemanticsNode()
                .size.height
        val field = compose.onNodeWithTag(NOTE_FIELD_TAG).fetchSemanticsNode().unclippedBounds()
        val button = compose.onNodeWithText(cta).fetchSemanticsNode().unclippedBounds()
        assertTrue(button.bottom <= rootHeight - rootHeight * IME_SHARE / 100 + 1, "the bar sits on the keyboard: $button")
        assertTrue(field.bottom <= button.top, "the note ($field) is above the bar's button ($button)")
        assertTrue(field.top >= 0f, "the note ($field) is on screen")
        compose.captureScreenshot("booking_note_keyboard_${language.tag}")
    }

    private fun showForm(language: AppLanguage): BookingViewModel {
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip()) },
                departuresFor = { AppResult.Success(BookingFixtures.saturdays()) },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        BookingScreen(slug = SLUG, departureId = "dep-2", onBack = {}, onHeld = { _, _ -> }, viewModel = vm)
                    }
                }
            }
        }
        compose.waitForIdle()
        vm.setGuestName("Nada Hassan")
        compose.waitForIdle()
        return vm
    }

    /** Taps the field ([tag]), scrolled to just above the bar, then lets a real IME inset arrive, as the platform does. */
    private fun raiseKeyboard(tag: String = PHONE_FIELD_TAG) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
        val rootHeight =
            compose
                .onRoot()
                .fetchSemanticsNode()
                .size.height
        val imeHeight = rootHeight * IME_SHARE / 100
        compose.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeight))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
    }

    private fun check(
        language: AppLanguage,
        cta: String,
    ) {
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip()) },
                departuresFor = { AppResult.Success(BookingFixtures.saturdays()) },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        BookingScreen(slug = SLUG, departureId = "dep-2", onBack = {}, onHeld = { _, _ -> }, viewModel = vm)
                    }
                }
            }
        }
        compose.waitForIdle()

        // Scrolled so the field sits just above the bar, then tapped: the worst case, where the
        // keyboard's arrival alone pushes it under the bar.
        compose.onNodeWithTag(PHONE_FIELD_TAG).performScrollTo().performClick()
        compose.waitForIdle()

        val rootHeight =
            compose
                .onRoot()
                .fetchSemanticsNode()
                .size.height
        val imeHeight = rootHeight * IME_SHARE / 100
        compose.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imeHeight))
                    .setVisible(WindowInsetsCompat.Type.ime(), true)
                    .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()

        val field = compose.onNodeWithTag(PHONE_FIELD_TAG).fetchSemanticsNode().unclippedBounds()
        val button = compose.onNodeWithText(cta).fetchSemanticsNode().unclippedBounds()
        assertTrue(button.bottom <= rootHeight - imeHeight + 1, "the bar sits on the keyboard: $button, ime from ${rootHeight - imeHeight}")
        assertTrue(field.bottom <= button.top, "the phone field ($field) is above the bar's button ($button)")
        assertTrue(field.top >= 0f, "the phone field ($field) is on screen")

        compose.captureScreenshot("booking_keyboard_${language.tag}")
    }

    /** Where the node really is, clipped by nothing (`boundsInRoot` is cut to the scroll viewport). */
    private fun SemanticsNode.unclippedBounds(): Rect = Rect(positionInRoot, size.toSize())

    private companion object {
        /** A phone keyboard takes about 40 % of the screen's height. */
        const val IME_SHARE = 40
        const val SETTLE_MS = 1_000L
        const val NUMBER = "01012345678"
        const val NOTE = "Two kids\nOne is 4"
    }
}

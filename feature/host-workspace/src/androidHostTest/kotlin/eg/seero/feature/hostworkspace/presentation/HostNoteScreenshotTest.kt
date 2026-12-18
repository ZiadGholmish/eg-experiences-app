package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.hostworkspace.data.sampleTravellers
import eg.seero.feature.hostworkspace.presentation.components.TravellerRow
import eg.seero.feature.hostworkspace.presentation.components.noteTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * MN-M1, host mode × {ar, en} × {light, dark}: the booker's note on the manifest's rows (the note icon and two lines,
 * then the whole note after a tap; a row without a note is unchanged), and the manual booking's note (written, over
 * 500 characters, read back on the review step).
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class HostNoteScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    // ---------- manifest rows ----------

    @Test fun rowsAr() = rows(AppLanguage.ARABIC, dark = false)

    @Test fun rowsEn() = rows(AppLanguage.ENGLISH, dark = false)

    @Test fun rowsDarkAr() = rows(AppLanguage.ARABIC, dark = true)

    @Test fun rowsDarkEn() = rows(AppLanguage.ENGLISH, dark = true)

    /** A long note folded to two lines, the same opened by a tap, a short one, and a row with none. */
    private fun rows(
        language: AppLanguage,
        dark: Boolean,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val (first, second, third, fourth) = sampleTravellers()
        val long = if (arabic) LONG_AR else LONG_EN
        val travellers =
            listOf(
                first.copy(note = long),
                second.copy(note = long),
                third.copy(note = if (arabic) SHORT_AR else SHORT_EN),
                fourth,
            )
        show(language, dark) {
            Column(Modifier.padding(SeeroSpacing.gutter), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                travellers.forEachIndexed { index, traveller ->
                    TravellerRow(
                        traveller = traveller,
                        tone = TONES[index],
                        canMarkPaid = false,
                        onCall = {},
                        onMarkPaid = {},
                    )
                }
            }
        }
        // A screen reader hears the note itself, not only that there is one.
        compose
            .onNodeWithTag(noteTag(travellers[0].ref))
            .assertHasClickAction()
            .assert(hasContentDescription(long, substring = true))
        // Folded at first; a tap shows the note whole.
        compose.onNodeWithTag(noteTag(travellers[1].ref)).performClick()
        compose.waitForIdle()
        compose.captureScreenshot("host_note_rows${if (dark) "_dark" else ""}_${language.tag}")
    }

    // ---------- manual booking ----------

    private val withNote =
        ManualForm(name = "كريم السيد", phone = "٠١٠ ٤٤١٢ ٧٧٣٩", partySize = 3, paid = true, locale = "ar", note = SHORT_AR)

    @Test fun manualNoteAr() =
        shoot("host_manual_note", AppLanguage.ARABIC) {
            ManualBookingSheet(withNote, "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteEn() =
        shoot("host_manual_note", AppLanguage.ENGLISH) {
            ManualBookingSheet(englishNote(), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteDarkAr() =
        shoot("host_manual_note_dark", AppLanguage.ARABIC, dark = true) {
            ManualBookingSheet(withNote, "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteDarkEn() =
        shoot("host_manual_note_dark", AppLanguage.ENGLISH, dark = true) {
            ManualBookingSheet(englishNote(), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteTooLongAr() =
        shoot("host_manual_note_too_long", AppLanguage.ARABIC) {
            ManualBookingSheet(withNote.copy(note = "أ".repeat(OVER)), "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteTooLongEn() =
        shoot("host_manual_note_too_long", AppLanguage.ENGLISH) {
            ManualBookingSheet(englishNote().copy(note = "a".repeat(OVER)), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteReviewAr() =
        shoot("host_manual_note_review", AppLanguage.ARABIC) {
            ManualBookingSheet(withNote.copy(step = ManualStep.Review, checked = true), "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualNoteReviewEn() =
        shoot("host_manual_note_review", AppLanguage.ENGLISH) {
            ManualBookingSheet(englishNote().copy(step = ManualStep.Review, checked = true), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    private fun englishNote() = withNote.copy(name = "Karim El Sayed", locale = "en", note = SHORT_EN)

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        show(language, dark, content)
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun show(
        language: AppLanguage,
        dark: Boolean,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = if (dark) SeeroThemeName.Dark else SeeroThemeName.LakeBurullus,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
    }

    private companion object {
        val TONES = listOf(SeeroBadge.Tone.Primary, SeeroBadge.Tone.Secondary, SeeroBadge.Tone.Quaternary, SeeroBadge.Tone.Tertiary)
        const val OVER = 501
        const val SHORT_EN = "Two kids, one is 4.\nVegetarian food if possible."
        const val SHORT_AR = "معانا طفلين، واحد عنده ٤ سنين.\nوعايزين أكل نباتي لو ينفع."
        const val LONG_EN =
            "We are three families travelling together. Two of the kids get seasick, so seats near the front of the bus " +
                "would help. One of us is vegetarian and another cannot eat nuts. We will join at Ramses, not Tahrir."
        const val LONG_AR =
            "إحنا تلات عائلات مسافرين مع بعض. اتنين من الأطفال بيدوخوا في العربية، فياريت كراسي قدام في الأتوبيس. " +
                "واحد مننا نباتي وواحد عنده حساسية من المكسرات. هنركب من رمسيس مش من التحرير."
    }
}

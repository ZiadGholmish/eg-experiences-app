package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MN-M1: [SeeroFormField] with `minLines` over 1, the note to the host. Empty (the hint wraps over the lines), written
 * (several lines, the counter at the bottom end) and over the limit (the error under it), in {ar, en} x {light, dark};
 * and the return key writes a new line rather than firing the field's IME action.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class SeeroFormFieldMultilineTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun statesArabic() = states(AppLanguage.ARABIC, SeeroThemeName.LakeBurullus, "form_field_multiline")

    @Test
    fun statesEnglish() = states(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, "form_field_multiline")

    @Test
    fun statesDarkArabic() = states(AppLanguage.ARABIC, SeeroThemeName.Dark, "form_field_multiline_dark")

    @Test
    fun statesDarkEnglish() = states(AppLanguage.ENGLISH, SeeroThemeName.Dark, "form_field_multiline_dark")

    @Test
    fun `the return key starts a new line - the IME action is not fired`() {
        var actions = 0
        var value = ""
        compose.setContent {
            Themed(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus) {
                var text by remember { mutableStateOf("") }
                SeeroFormField(
                    props =
                        SeeroFormField.Props(
                            label = "Note",
                            value = text,
                            onValueChange = {
                                text = it
                                value = it
                            },
                            imeAction = ImeAction.Default,
                            onImeAction = { actions++ },
                            minLines = 3,
                            testTag = FIELD,
                        ),
                )
            }
        }
        compose.onNodeWithTag(FIELD).performTextInput("Two kids\nOne is 4")
        compose.waitForIdle()

        assertEquals("Two kids\nOne is 4", value)
        assertEquals(0, actions)
    }

    private fun states(
        language: AppLanguage,
        theme: SeeroThemeName,
        prefix: String,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            Themed(language, theme) {
                Column(
                    modifier = Modifier.background(MaterialTheme.colorScheme.background).padding(SeeroSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xl),
                ) {
                    val label = if (arabic) "ملاحظة للمنظِّم (اختياري)" else "Note to the host (optional)"
                    val hint = if (arabic) HINT_AR else HINT_EN
                    val written = if (arabic) WRITTEN_AR else WRITTEN_EN
                    Note(label, "", hint, "0 / 500")
                    Note(label, written, hint, "56 / 500")
                    Note(
                        label,
                        written,
                        hint,
                        "501 / 500",
                        error = if (arabic) "متعديش 500 حرف في الملاحظة." else "Keep the note to 500 characters.",
                    )
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    @Composable
    private fun Note(
        label: String,
        value: String,
        hint: String,
        counter: String,
        error: String? = null,
    ) {
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = label,
                    value = value,
                    placeholder = hint,
                    counter = counter,
                    error = error,
                    imeAction = ImeAction.Default,
                    minLines = 3,
                ),
        )
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: SeeroThemeName,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(
                locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                theme = theme,
                reducedMotion = true,
                content = content,
            )
        }
    }

    private companion object {
        const val FIELD = "note"
        const val HINT_AR = "في حاجة المنظِّم لازم يعرفها؟ أطفال، طلبات خاصة…"
        const val HINT_EN = "Anything the host should know? Kids, preferences…"
        const val WRITTEN_AR = "معانا طفلين، واحد عنده ٤ سنين.\nوعايزين أكل نباتي لو ينفع."
        const val WRITTEN_EN = "Two kids, one is 4.\nVegetarian food if possible."
    }
}

package eg.bahr.core.designsystem.components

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
import eg.bahr.core.common.locale.AppLanguage
import eg.bahr.core.designsystem.theme.BahrLocale
import eg.bahr.core.designsystem.theme.BahrSpacing
import eg.bahr.core.designsystem.theme.BahrTheme
import eg.bahr.core.designsystem.theme.BahrThemeName
import eg.bahr.core.localization.ProvideAppLanguage
import eg.bahr.core.testing.captureScreenshot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MN-M1: [BahrFormField] with `minLines` over 1, the note to the host. Empty (the hint wraps over the lines), written
 * (several lines, the counter at the bottom end) and over the limit (the error under it), in {ar, en} x {light, dark};
 * and the return key writes a new line rather than firing the field's IME action.
 *
 * Record: `./gradlew :core:designsystem:recordRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class BahrFormFieldMultilineTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun statesArabic() = states(AppLanguage.ARABIC, BahrThemeName.LakeBurullus, "form_field_multiline")

    @Test
    fun statesEnglish() = states(AppLanguage.ENGLISH, BahrThemeName.LakeBurullus, "form_field_multiline")

    @Test
    fun statesDarkArabic() = states(AppLanguage.ARABIC, BahrThemeName.Dark, "form_field_multiline_dark")

    @Test
    fun statesDarkEnglish() = states(AppLanguage.ENGLISH, BahrThemeName.Dark, "form_field_multiline_dark")

    @Test
    fun `the return key starts a new line - the IME action is not fired`() {
        var actions = 0
        var value = ""
        compose.setContent {
            Themed(AppLanguage.ENGLISH, BahrThemeName.LakeBurullus) {
                var text by remember { mutableStateOf("") }
                BahrFormField(
                    props =
                        BahrFormField.Props(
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
        theme: BahrThemeName,
        prefix: String,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            Themed(language, theme) {
                Column(
                    modifier = Modifier.background(MaterialTheme.colorScheme.background).padding(BahrSpacing.gutter),
                    verticalArrangement = Arrangement.spacedBy(BahrSpacing.xl),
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
        BahrFormField(
            props =
                BahrFormField.Props(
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
        theme: BahrThemeName,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            BahrTheme(
                locale = if (language == AppLanguage.ARABIC) BahrLocale.Arabic else BahrLocale.English,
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

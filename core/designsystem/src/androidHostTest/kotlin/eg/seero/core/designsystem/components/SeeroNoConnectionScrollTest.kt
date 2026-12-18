package eg.seero.core.designsystem.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * M6-M4: the no-connection state keeps its one way out reachable. On a page too short for the picture, the two lines
 * and the button (a phone on its side under Home's bar), it scrolls to "Try again"; as a paged list's item, with no
 * height to fill, it takes its own height and does not scroll (a nested vertical scroll cannot be measured there).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w640dp-h360dp-xhdpi")
class SeeroNoConnectionScrollTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `on a short page it scrolls to Try again`() {
        var retries = 0
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                SeeroNoConnectionView(onRetry = { retries++ }, modifier = Modifier.height(SHORT_PAGE.dp))
            }
        }
        compose.onNodeWithText("Try again").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `as a lazy list item it lays out without a nested scroll`() {
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                LazyColumn { item { SeeroNoConnectionView(onRetry = {}) } }
            }
        }
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    private companion object {
        /** Shorter than the state's picture, lines and button together. */
        const val SHORT_PAGE = 200
    }
}

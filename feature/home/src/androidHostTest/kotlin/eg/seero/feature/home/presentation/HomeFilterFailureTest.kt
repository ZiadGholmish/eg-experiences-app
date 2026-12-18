package eg.seero.feature.home.presentation

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.SCREENSHOT_LOTTIE_LOADING_TAG
import eg.seero.feature.home.data.FakeTripRepository
import eg.seero.feature.home.data.TripFixtures.facets
import eg.seero.feature.home.data.TripFixtures.page
import eg.seero.feature.home.data.TripFixtures.trip
import eg.seero.feature.home.data.waitlistMemory
import eg.seero.feature.home.model.HomeDto
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertNull

/**
 * M4-M1 review #2: once the list has answered, a filter whose reload fails shows its error and Retry
 * inside the page, under the chips (never the whole-screen error), so the filter can be changed back:
 * "All trips" brings the list back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class HomeFilterFailureTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a failed filter reload keeps the chips with an inline Retry - All recovers the list`() {
        val repository =
            FakeTripRepository(
                listFiltered = { q ->
                    if (q.filter == "weekend") {
                        AppResult.Failure(AppError.Network)
                    } else {
                        page(listOf(trip(1, title = "Dawn on Lake Burullus")), facets = facets(filter = q.filter))
                    }
                },
                home = { AppResult.Success(HomeDto()) },
            )
        val viewModel = TripListViewModel(repository, waitlistMemory())
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    TripListScreen(onTripClick = {}, viewModel = viewModel)
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Dawn on Lake Burullus").assertIsDisplayed()

        compose.onNodeWithText("Weekend").performClick()
        compose.waitForIdle()

        // The page is still Home: the chips and the list's own error with its Retry, in the list.
        compose.onNode(hasScrollToKeyAction()).assertExists()
        compose.onNodeWithText("Weekend").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
        compose.onNodeWithText("Dawn on Lake Burullus").assertDoesNotExist()
        // The error's no-connection traveller is a Lottie parsed off the main thread. Left loading, its answer lands in
        // the next test's composition and stalls that one's paged list (MH-M2: HomePullToRefreshTest, run after this one).
        compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MILLIS) {
            compose.onAllNodesWithTag(SCREENSHOT_LOTTIE_LOADING_TAG).fetchSemanticsNodes().isEmpty()
        }

        // The "All trips" chip, the first of the two "All trips" (the heading under the chips is the other).
        compose.onAllNodesWithText("All trips").onFirst().performClick()
        compose.waitForIdle()

        assertNull(viewModel.uiState.value.filter)
        compose.onNodeWithText("Dawn on Lake Burullus").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertDoesNotExist()
    }

    private companion object {
        /** Real time: the file is parsed on a background thread, not on the test clock. */
        const val LOTTIE_LOAD_TIMEOUT_MILLIS = 10_000L
    }
}

package eg.seero.feature.home.presentation

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.catalog.presentation.components.REFRESH_BAR_TAG
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.feature.home.data.FakeTripRepository
import eg.seero.feature.home.data.TripFixtures.facets
import eg.seero.feature.home.data.TripFixtures.page
import eg.seero.feature.home.data.TripFixtures.trip
import eg.seero.feature.home.data.waitlistMemory
import eg.seero.feature.home.model.HomeDto
import eg.seero.feature.home.model.TripsSectionDto
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Pull to refresh on Home (MH-M2), through the screen: only a vertical pull at the top reloads (a sideways swipe on a
 * row of cards scrolls the row), in both directions of text, and a reload that fails keeps the cards on screen, but
 * only cards that are the current filter's own (review #1).
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class HomePullToRefreshTest {
    @get:Rule
    val compose = createComposeRule()

    private val row =
        TripsSectionDto(
            id = "row",
            type = "trips",
            title = "Featured",
            layout = "row",
            items = (1..5).map { trip(it, title = "Row trip $it") },
        )

    private var listAnswer: AppResult<TripPageDto> = page(listOf(trip(10, title = "Dawn on Lake Burullus")))
    private val repository = FakeTripRepository(listTrips = { listAnswer }, home = { AppResult.Success(HomeDto(listOf(row))) })
    private val errors = AppErrorController()
    private val viewModel by lazy { TripListViewModel(repository, waitlistMemory(), errors = errors) }

    private fun show(language: AppLanguage) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    TripListScreen(onTripClick = {}, viewModel = viewModel)
                }
            }
        }
        compose.waitForIdle()
    }

    /** A pull down on the page, then idle: a fake that answers at once has ended the pull by then. */
    private fun pullDown() {
        page().performTouchInput { swipeDown() }
        compose.waitForIdle()
    }

    private fun page() =
        compose.onNode(
            hasScrollToKeyAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )

    @Test
    fun `a sideways swipe on a row does not refresh - a pull down at the top does`() = sidewaysThenPull(AppLanguage.ENGLISH)

    @Test
    fun `the same in Arabic - right to left`() = sidewaysThenPull(AppLanguage.ARABIC)

    private fun sidewaysThenPull(language: AppLanguage) {
        show(language)
        assertEquals(1, repository.homeReads)

        compose.onNodeWithText("Row trip 1").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Row trip 2").performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, repository.homeReads, "a sideways swipe scrolls the row, it is not a pull")
        assertFalse(viewModel.uiState.value.refreshing)

        pullDown()

        assertEquals(2, repository.homeReads, "the pull read Home again")
        assertEquals(listOf(0, 0), repository.requestedPages, "and the list from its first page")
        assertFalse(viewModel.uiState.value.refreshing, "the indicator stopped on the answers")
    }

    @Test
    fun `a failed pull keeps the cards and the sections on screen - and says so through the message host`() {
        show(AppLanguage.ENGLISH)
        compose.onNodeWithText("Dawn on Lake Burullus").assertIsDisplayed()

        listAnswer = AppResult.Failure(AppError.Network)
        pullDown()

        assertEquals(2, repository.homeReads)
        compose.onNodeWithText("Dawn on Lake Burullus").assertIsDisplayed()
        compose.onNodeWithText("Featured").assertIsDisplayed()
        assertFalse(viewModel.uiState.value.refreshing)
        assertNotNull(runBlocking { errors.current.first() })

        // Under the held cards, the failure's Retry (review #3): it reads the first page again.
        listAnswer = page(listOf(trip(11, title = "Reed-cutters' channels")))
        compose.onNode(hasText("Try again") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Reed-cutters' channels").assertExists()
        compose.onNodeWithText("Dawn on Lake Burullus").assertDoesNotExist()
        compose.onNodeWithText("Try again").assertDoesNotExist()
    }

    @Test
    fun `while a pull's first page is pending the cards stay as they were - no bar under the chips`() {
        var listReads = 0
        repository.listTrips = {
            if (listReads++ == 0) page(listOf(trip(10, title = "Dawn on Lake Burullus")), facets = facets()) else awaitCancellation()
        }
        show(AppLanguage.ENGLISH)

        pullDown()

        assertTrue(viewModel.uiState.value.refreshing, "the pull's first page has not answered")
        assertTrue(viewModel.uiState.value.keepsCards)
        compose.onNodeWithText("Dawn on Lake Burullus").assertIsDisplayed()
        compose.onNodeWithTag(REFRESH_BAR_TAG).assertDoesNotExist()
    }

    @Test
    fun `a chip whose list failed - then a failed pull - keeps the chip's error, never the old filter's cards`() {
        repository.listFiltered = { q ->
            if (q.filter == "weekend") {
                // Not Network: its no-connection picture is a Lottie this test does not need to wait for.
                AppResult.Failure(AppError.Timeout)
            } else {
                page(listOf(trip(10, title = "Dawn on Lake Burullus")), facets = facets(filter = q.filter))
            }
        }
        show(AppLanguage.ENGLISH)
        compose.onNodeWithText("Weekend").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Try again").assertIsDisplayed()

        pullDown()

        assertEquals(listOf(null, "weekend", "weekend"), repository.requestedQueries.map { it.filter })
        compose.onNodeWithText("Try again").assertIsDisplayed()
        compose.onNodeWithText("Dawn on Lake Burullus").assertDoesNotExist()
        assertFalse(viewModel.uiState.value.refreshing)
    }
}

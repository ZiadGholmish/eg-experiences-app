package eg.seero.feature.search.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import eg.seero.core.catalog.model.HostCardDto
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.feature.search.data.FakeHostListRepository
import eg.seero.feature.search.data.FakeRecentSearchesStore
import eg.seero.feature.search.data.FakeTripListRepository
import eg.seero.feature.search.data.LastSearch
import eg.seero.feature.search.data.SearchLimits
import eg.seero.feature.search.data.TripFixtures.page
import eg.seero.feature.search.data.TripFixtures.trip
import eg.seero.feature.search.data.TripQuery
import eg.seero.feature.search.data.waitlistMemory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.assertEquals

/**
 * M4-M3 on the screen: the field takes focus on the way in (and only then), a recent search runs at
 * once and fills the field, and × goes back to the recent searches.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class SearchScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    @Before
    fun saveLocale() {
        deviceLocale = Locale.getDefault()
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    @Test
    fun `a recent search fills the field and shows its results - x goes back to the recents`() {
        val repository = FakeTripListRepository(listFiltered = { q -> page(listOf(trip(1, title = "A trip for ${q.q}"))) })
        val vm =
            SearchTripsViewModel(
                repository,
                FakeRecentSearchesStore(listOf("birds", "kayak")),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        show(vm)
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()

        compose.onNodeWithText("kayak").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("A trip for kayak").assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertTextEquals("kayak", includeEditableText = true)
        assertEquals(listOf(TripQuery(0, q = "kayak")), repository.requestedQueries)
        assertEquals(listOf("kayak", "birds"), vm.uiState.value.recents)

        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("A trip for kayak").assertDoesNotExist()
        compose.onNodeWithText("Recent searches").assertIsDisplayed()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
    }

    @Test
    fun `typed or pasted control characters never reach the field`() {
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        show(vm)

        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("bi\u0000rd\u001Bs")
        compose.waitForIdle()

        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertTextEquals("birds", includeEditableText = true)
        assertEquals("birds", vm.uiState.value.text)
    }

    @Test
    fun `a control character pasted mid-text is dropped where it is and the cursor stays after the paste`() {
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        show(vm)
        val field = compose.onNodeWithTag(SEARCH_FIELD_TAG)
        field.performTextInput("bird")
        field.performTextInputSelection(TextRange(2))

        field.performTextInput("X\u0000Y")
        compose.waitForIdle()

        field.assertTextEquals("biXYrd", includeEditableText = true)
        // After "XY", where a paste without the control character would leave it, not at the end.
        field.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(4)))
    }

    @Test
    fun `the field refuses a paste longer than the cap`() {
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        show(vm)

        compose.onNodeWithTag(SEARCH_FIELD_TAG).performTextInput("a".repeat(SearchLimits.MAX_QUERY_LENGTH + 1))
        compose.waitForIdle()

        // Refused whole (InputTransformation.maxLength reverts the change), not cut to the cap. The
        // editable text only: the node's Text also carries the placeholder.
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        assertEquals("", vm.uiState.value.text)
    }

    @Test
    fun `coming back to search does not take the focus again`() {
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        var shown by mutableStateOf(true)
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    // A back-stack entry keeps the screen's saved state while a trip page is on top; a
                    // saveable-state holder does the same here (a plain `if` would forget it).
                    val entries = rememberSaveableStateHolder()
                    if (shown) {
                        entries.SaveableStateProvider("search") {
                            SearchTripsScreen(onBack = {}, onTripClick = {}, viewModel = vm)
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()

        compose.runOnIdle { shown = false }
        compose.runOnIdle { shown = true }
        compose.waitForIdle()

        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
    }

    @Test
    fun `as the Search tab it waits for Home's entry to take the focus - with no Back`() {
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        val requests = Channel<Unit>(Channel.CONFLATED)
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    SearchTripsScreen(
                        onBack = null,
                        onTripClick = {},
                        focusOnEntry = false,
                        focusRequests = requests.receiveAsFlow(),
                        viewModel = vm,
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsNotFocused()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()

        requests.trySend(Unit)
        compose.waitForIdle()

        compose.onNodeWithTag(SEARCH_FIELD_TAG).assertIsFocused()
    }

    /** MV-M1: a matching host opens their page, and "See all hosts" the directory with the text searched. */
    @Test
    fun `a matching host opens - and See all hosts carries the search text`() {
        val hosts =
            FakeHostListRepository(
                listHosts = { FakeHostListRepository.hosts(HostCardDto(slug = "hoda-eissa", name = "Hoda Eissa", publishedTrips = 1)) },
            )
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(listFiltered = { page(listOf(trip(1))) }),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                hosts,
            )
        val opened = mutableListOf<String>()
        val seeAll = mutableListOf<String>()
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    SearchTripsScreen(
                        onBack = {},
                        onTripClick = {},
                        onHostClick = { opened += it.slug },
                        onSeeAllHosts = { seeAll += it },
                        viewModel = vm,
                    )
                }
            }
        }
        compose.runOnIdle { vm.searchRecent("hoda") }
        compose.waitForIdle()

        compose.onNodeWithText("Hoda Eissa").performClick()
        compose.onNodeWithTag(SEE_ALL_HOSTS_TAG).performClick()

        assertEquals(listOf("hoda-eissa"), opened)
        assertEquals(listOf("hoda"), seeAll)
    }

    private fun show(vm: SearchTripsViewModel) {
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    SearchTripsScreen(onBack = {}, onTripClick = {}, viewModel = vm)
                }
            }
        }
        compose.waitForIdle()
    }
}

package eg.seero.feature.search.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import eg.seero.core.catalog.model.GovernorateDto
import eg.seero.core.catalog.model.HostCardDto
import eg.seero.core.catalog.model.HostCardRatingDto
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.search.data.FakeHostListRepository
import eg.seero.feature.search.data.FakeRecentSearchesStore
import eg.seero.feature.search.data.FakeTripListRepository
import eg.seero.feature.search.data.LastSearch
import eg.seero.feature.search.data.TripFixtures.facets
import eg.seero.feature.search.data.TripFixtures.page
import eg.seero.feature.search.data.TripFixtures.trip
import eg.seero.feature.search.data.waitlistMemory
import kotlinx.coroutines.awaitCancellation
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * M4-M3: the search screen × {ar, en} × {recent searches, start hint, loading, results, no results, error}, through the
 * real view model on a fake repository. A search is started the way a recent-search tap starts one
 * (at once), not by typing: the clock is paused here, so a debounce would never end. Device English
 * on purpose (see feature:home's TripListScreenshotTest).
 *
 * Record: `./gradlew :feature:search:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class SearchScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    @Before
    fun setUp() {
        deviceLocale = Locale.getDefault()
        compose.mainClock.autoAdvance = false
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    /** Nothing typed yet: the field focused, the recent searches (mixed languages) with "Clear all". */
    @Test
    fun recentsArabic() = recents(AppLanguage.ARABIC)

    @Test
    fun recentsEnglish() = recents(AppLanguage.ENGLISH)

    private fun recents(language: AppLanguage) {
        val store = FakeRecentSearchesStore(listOf("فلوكة", "birds", "بلطيم", "kayak"))
        val vm = SearchTripsViewModel(FakeTripListRepository(), store, waitlistMemory(), LastSearch(), FakeHostListRepository())
        snap("search_recents", language, vm)
    }

    /** No recent searches yet: the line on what can be searched. */
    @Test
    fun startArabic() =
        snap(
            "search_start",
            AppLanguage.ARABIC,
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            ),
        )

    @Test
    fun startEnglish() =
        snap(
            "search_start",
            AppLanguage.ENGLISH,
            SearchTripsViewModel(
                FakeTripListRepository(),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            ),
        )

    /** A search waiting for its first page: the spinner under the field, the text kept. */
    @Test
    fun loadingArabic() = loading(AppLanguage.ARABIC, "فلوكة")

    @Test
    fun loadingEnglish() = loading(AppLanguage.ENGLISH, "felucca")

    /** The results' skeleton in dark mode (M3-M14). */
    @Test
    fun loadingDarkArabic() = loading(AppLanguage.ARABIC, "فلوكة", SeeroThemeName.Dark)

    @Test
    fun loadingDarkEnglish() = loading(AppLanguage.ENGLISH, "felucca", SeeroThemeName.Dark)

    private fun loading(
        language: AppLanguage,
        text: String,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val vm =
            SearchTripsViewModel(
                FakeTripListRepository(listFiltered = { awaitCancellation() }),
                FakeRecentSearchesStore(),
                waitlistMemory(),
                LastSearch(),
                FakeHostListRepository(),
            )
        vm.searchRecent(text)
        snap(if (theme == SeeroThemeName.Dark) "search_loading_dark" else "search_loading", language, vm, theme)
    }

    /** A search with results: the count, the filter chips with the search's counts, the cards best match first. */
    @Test
    fun resultsArabic() = results(AppLanguage.ARABIC, "البرلس")

    @Test
    fun resultsEnglish() = results(AppLanguage.ENGLISH, "Burullus")

    private fun results(
        language: AppLanguage,
        text: String,
    ) {
        val arabic = language == AppLanguage.ARABIC
        // The chips count only the matches, as the server's do: both cards, both on a weekend, one under 400.
        val counts = mapOf("all" to 2, "weekend" to 2, "under_400" to 1, "half_day" to 0)
        val chips = facets(arabic = arabic).map { it.copy(count = counts[it.key] ?: it.count) }
        val repository = FakeTripListRepository(listFiltered = { page(cards(arabic), facets = chips, totalItems = 2) })
        val vm = SearchTripsViewModel(repository, FakeRecentSearchesStore(), waitlistMemory(), LastSearch(), FakeHostListRepository())
        vm.searchRecent(text)
        snap("search_results", language, vm)
    }

    /**
     * MV-M1: a host's name typed: up to three matching hosts above the trips, under "Hosts" with "See all hosts" (the
     * host's trips match the name too, as `listTrips` matches host names).
     */
    @Test
    fun withHostsArabic() = withHosts(AppLanguage.ARABIC, "هدى")

    @Test
    fun withHostsEnglish() = withHosts(AppLanguage.ENGLISH, "Hoda")

    @Test
    fun withHostsDarkArabic() = withHosts(AppLanguage.ARABIC, "هدى", SeeroThemeName.Dark)

    @Test
    fun withHostsDarkEnglish() = withHosts(AppLanguage.ENGLISH, "Hoda", SeeroThemeName.Dark)

    private fun withHosts(
        language: AppLanguage,
        text: String,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val repository =
            FakeTripListRepository(listFiltered = { page(cards(arabic).take(1), facets = facets(arabic = arabic), totalItems = 1) })
        val hosts =
            FakeHostListRepository(
                listHosts = {
                    FakeHostListRepository.hosts(
                        HostCardDto(
                            slug = "hoda-eissa",
                            kind = "person",
                            name = if (arabic) "هدى عيسى" else "Hoda Eissa",
                            verified = true,
                            rating = HostCardRatingDto(4.8, 9),
                            publishedTrips = 2,
                            governorates = listOf(GovernorateDto("kafr-el-sheikh", if (arabic) "كفر الشيخ" else "Kafr El Sheikh")),
                        ),
                        HostCardDto(
                            slug = "hoda-boats",
                            kind = "company",
                            name = if (arabic) "مراكب هدى" else "Hoda Boats",
                            publishedTrips = 1,
                            governorates = listOf(GovernorateDto("red-sea", if (arabic) "البحر الأحمر" else "Red Sea")),
                        ),
                    )
                },
            )
        val vm = SearchTripsViewModel(repository, FakeRecentSearchesStore(), waitlistMemory(), LastSearch(), hosts)
        vm.searchRecent(text)
        snap(if (theme == SeeroThemeName.Dark) "search_with_hosts_dark" else "search_with_hosts", language, vm, theme)
        compose.onNodeWithTag(SEE_ALL_HOSTS_TAG).assertExists()
    }

    /**
     * Nothing matches: the looping magnifier (M3-M8b, shot still under reduced motion) over the sentence
     * naming what was typed; the zero-count chips are left out (M4-M3 review S1).
     */
    @Test
    fun noResultsArabic() = noResults(AppLanguage.ARABIC, "غطس")

    @Test
    fun noResultsEnglish() = noResults(AppLanguage.ENGLISH, "scuba")

    @Test
    fun noResultsDarkArabic() = noResults(AppLanguage.ARABIC, "غطس", SeeroThemeName.Dark)

    @Test
    fun noResultsDarkEnglish() = noResults(AppLanguage.ENGLISH, "scuba", SeeroThemeName.Dark)

    private fun noResults(
        language: AppLanguage,
        text: String,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val zero = facets(arabic = arabic).map { it.copy(count = 0) }
        val repository = FakeTripListRepository(listFiltered = { page(emptyList(), facets = zero, totalItems = 0, totalPages = 0) })
        val vm = SearchTripsViewModel(repository, FakeRecentSearchesStore(), waitlistMemory(), LastSearch(), FakeHostListRepository())
        vm.searchRecent(text)
        snap(if (theme == SeeroThemeName.Dark) "search_no_results_dark" else "search_no_results", language, vm, theme, lottie = true)
    }

    /**
     * M4-M6: a filter chip tapped while the search's results are on screen. They stay, dimmed and not
     * tappable, with the thin progress bar under the field, until the filtered results answer.
     */
    @Test
    fun refreshingArabic() = refreshing(AppLanguage.ARABIC, "البرلس")

    @Test
    fun refreshingEnglish() = refreshing(AppLanguage.ENGLISH, "Burullus")

    private fun refreshing(
        language: AppLanguage,
        text: String,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val repository =
            FakeTripListRepository(
                listFiltered = { q ->
                    if (q.filter != null) awaitCancellation()
                    page(cards(arabic), facets = facets(arabic = arabic), totalItems = 2)
                },
            )
        val vm = SearchTripsViewModel(repository, FakeRecentSearchesStore(), waitlistMemory(), LastSearch(), FakeHostListRepository())
        vm.searchRecent(text)
        shoot("search_refreshing", language, act = { vm.selectFilter("weekend") }) {
            SearchTripsScreen(onBack = {}, onTripClick = {}, viewModel = vm)
        }
    }

    /** The search failed (no connection): the error with its retry, the text still in the field. */
    @Test
    fun errorArabic() = error(AppLanguage.ARABIC, "فلوكة")

    @Test
    fun errorEnglish() = error(AppLanguage.ENGLISH, "felucca")

    private fun error(
        language: AppLanguage,
        text: String,
    ) {
        val repository = FakeTripListRepository(listFiltered = { AppResult.Failure(AppError.Network) })
        val vm = SearchTripsViewModel(repository, FakeRecentSearchesStore(), waitlistMemory(), LastSearch(), FakeHostListRepository())
        vm.searchRecent(text)
        // M6-M4: a network failure shows the traveller; its still frame, once its file has loaded.
        snap("search_error", language, vm, lottie = true)
    }

    // ---------- Fixtures and plumbing ----------

    private fun cards(arabic: Boolean) =
        listOf(
            trip(
                1,
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                nextDeparture = NextDepartureDto(FRIDAY, seatsRemaining = 6, capacity = 18, soldOut = false),
            ),
            trip(
                2,
                title = if (arabic) "جداريات برج البرلس على رجليك" else "Murals of Burg El Burullus, on foot",
                priceEgp = 220,
                durationLabel = "07:00 → 16:00",
                nextDeparture = NextDepartureDto(SATURDAY, seatsRemaining = 2, capacity = 12, soldOut = false),
            ),
        )

    /** As the app ships it since M4-M8: the Search tab's root (no Back), focused as from Home's entry. */
    private fun snap(
        prefix: String,
        language: AppLanguage,
        vm: SearchTripsViewModel,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        lottie: Boolean = false,
    ) = shoot(prefix, language, theme = theme, lottie = lottie) { SearchTripsScreen(onBack = null, onTripClick = {}, viewModel = vm) }

    /**
     * [act], when given, runs once the screen has settled (a tap's effect on the view model), and the
     * clock then runs through the longest animation so the shot is the state it settles in. [lottie]: the
     * shot holds a SeeroLottie, drawn still under reduced motion once its file has loaded.
     */
    private fun shoot(
        prefix: String,
        language: AppLanguage,
        act: (() -> Unit)? = null,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        lottie: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        var current by mutableStateOf(language)
        compose.setContent {
            ProvideAppLanguage(current) {
                SeeroTheme(
                    locale = if (current == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = theme,
                    reducedMotion = lottie,
                ) {
                    // The app's tab Scaffold sets onBackground as the content colour; a bare test root does not, so dark
                    // shots would draw uncoloured text black on the dark page (light goldens keep their recorded black).
                    CompositionLocalProvider(
                        LocalContentColor provides
                            if (theme == SeeroThemeName.Dark) MaterialTheme.colorScheme.onBackground else LocalContentColor.current,
                    ) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                    }
                }
            }
        }
        compose.waitForIdle()
        // The paged list fills in after its first frame (the presenter collects in an effect); a
        // couple of frames let the cards, the empty line or the error land.
        repeat(SETTLE_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        // M4-M6: cards fade and slide in; run the clock through the longest animation so the shot is
        // the state the screen settles in, not a frame of the fade.
        settleAnimations()
        act?.let {
            compose.runOnIdle(it)
            settleAnimations()
        }
        if (lottie) {
            // Read off the main thread; with the clock paused, frames carry the parsed file in.
            compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MS) {
                compose.mainClock.advanceTimeByFrame()
                compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    /**
     * With the clock paused, state written by an effect (the paging presenter's) is drawn only on a
     * later frame: frames first, the longest animation, then frames again for what that started.
     */
    private fun settleAnimations() {
        repeat(SETTLE_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(SeeroMotion.Long.toLong())
        compose.waitForIdle()
        repeat(SETTLE_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
    }

    private companion object {
        const val SETTLE_FRAMES = 2
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
        val FRIDAY = LocalDate(2026, 10, 16)
        val SATURDAY = LocalDate(2026, 10, 17)
    }
}

package eg.seero.feature.triplisting.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import eg.seero.core.catalog.model.BadgeDto
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.model.TripPageDto
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.triplisting.data.FakeTripListingRepository
import eg.seero.feature.triplisting.data.TripFixtures.facets
import eg.seero.feature.triplisting.data.TripFixtures.page
import eg.seero.feature.triplisting.data.TripFixtures.sectionPage
import eg.seero.feature.triplisting.data.TripFixtures.trip
import eg.seero.feature.triplisting.data.waitlistMemory
import kotlinx.coroutines.CompletableDeferred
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
 * M4-M1b: the category page × {ar, en} × {filtered, empty, loading, stale key} and a row's "See all"
 * list × {ar, en} × {loaded, gone}, through the real view models on a fake repository (Home's row with
 * its "See all" link is feature:home's `HomeSeeAllScreenshotTest`, M4-M1c). The server answers in the request's language, so each language gets its
 * own copy. Device English on purpose (see feature:home's TripListScreenshotTest).
 *
 * Record: `./gradlew :feature:trip-listing:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class TripListsScreenshotTest {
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

    // ---------- Category page ----------

    /** "On the boat" with the Weekend chip on: the header tile, wrapped chips (one dimmed), two cards. */
    @Test
    fun categoryFilteredArabic() = category("category_filtered", AppLanguage.ARABIC, filter = "weekend")

    @Test
    fun categoryFilteredEnglish() = category("category_filtered", AppLanguage.ENGLISH, filter = "weekend")

    /** A filter nothing matches: the chips stay, the list says so. */
    @Test
    fun categoryEmptyArabic() = category("category_empty", AppLanguage.ARABIC, filter = "under_400", trips = { emptyList() })

    @Test
    fun categoryEmptyEnglish() = category("category_empty", AppLanguage.ENGLISH, filter = "under_400", trips = { emptyList() })

    /** Before the first page: the opener's label (a Home chip's, in the app's language), then a spinner. */
    @Test
    fun categoryLoadingArabic() = categoryLoading(AppLanguage.ARABIC, "في القارب")

    @Test
    fun categoryLoadingEnglish() = categoryLoading(AppLanguage.ENGLISH, "On the boat")

    private fun categoryLoading(
        language: AppLanguage,
        title: String,
    ) {
        val repository = FakeTripListingRepository(listFiltered = { awaitCancellation() })
        val vm = CategoryTripsViewModel("on_the_boat", title, repository, waitlistMemory())
        snap("category_loading", language) { CategoryTripsScreen("on_the_boat", title, {}, {}, viewModel = vm) }
    }

    /**
     * M4-M6: a filter chip tapped while the previous filter's cards are on screen. The new chip is
     * selected at once; the old cards stay, dimmed and not tappable, under the thin progress bar, and
     * the count keeps its line, dimmed, until the new first page answers.
     */
    @Test
    fun categoryRefreshingArabic() = categoryRefreshing(AppLanguage.ARABIC)

    @Test
    fun categoryRefreshingEnglish() = categoryRefreshing(AppLanguage.ENGLISH)

    private fun categoryRefreshing(language: AppLanguage) {
        val arabic = language == AppLanguage.ARABIC
        val weekend = CompletableDeferred<AppResult<TripPageDto>>()
        val repository =
            FakeTripListingRepository(
                listFiltered = { q ->
                    if (q.filter != null) weekend.await() else page(cards(arabic), facets = facets(category = q.category, arabic = arabic))
                },
            )
        val vm = CategoryTripsViewModel("on_the_boat", null, repository, waitlistMemory())
        snap("category_refreshing", language, act = { vm.selectFilter("weekend") }) {
            CategoryTripsScreen("on_the_boat", null, {}, {}, viewModel = vm)
        }

        // The answer lands: the new cards replace the dimmed ones and come to rest fully opaque, with
        // the new count; the bar is gone (M4-M6). Catches a slide left half-way.
        compose.runOnIdle {
            weekend.complete(
                page(
                    cards(arabic).take(1),
                    facets = facets(category = "on_the_boat", filter = "weekend", arabic = arabic),
                    totalItems = WEEKEND_TRIPS,
                ),
            )
        }
        // Half-way through the slide: Weekend is after All, so the cards come in from the end side
        // (the right in English, the left in Arabic), shifted that way and fading in.
        repeat(SETTLE_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeBy(SeeroMotion.Medium / 2L)
        compose.waitForIdle()
        compose.captureScreenshot("category_switching_${language.tag}")
        settleAnimations()
        compose.captureScreenshot("category_switched_${language.tag}")
    }

    /** A stale key (VALIDATION_FAILED): the page falls back to every trip, titled "All trips". */
    @Test
    fun categoryStaleKeyArabic() = categoryStaleKey(AppLanguage.ARABIC)

    @Test
    fun categoryStaleKeyEnglish() = categoryStaleKey(AppLanguage.ENGLISH)

    private fun categoryStaleKey(language: AppLanguage) {
        val arabic = language == AppLanguage.ARABIC
        val refused = AppResult.Failure(AppError.Api("VALIDATION_FAILED", "Unknown category", 400))
        val repository =
            FakeTripListingRepository(
                // Every published trip: the All chip's count.
                listFiltered = { q ->
                    if (q.category !=
                        null
                    ) {
                        refused
                    } else {
                        page(cards(arabic), facets = facets(arabic = arabic), totalItems = 6)
                    }
                },
            )
        val vm = CategoryTripsViewModel("gone", null, repository, waitlistMemory())
        snap("category_stale_key", language) { CategoryTripsScreen("gone", null, {}, {}, viewModel = vm) }
    }

    /*
     * Collapsing header (2026-12-18): scrolled, the category's small tile and name have risen into the pinned bar, on its
     * surface over the list; the section page's title the same, without a tile.
     */

    @Test
    fun categoryCollapsedArabic() = category("category_collapsed", AppLanguage.ARABIC, filter = "weekend", scroll = CATEGORY_LIST_TAG)

    @Test
    fun categoryCollapsedEnglish() = category("category_collapsed", AppLanguage.ENGLISH, filter = "weekend", scroll = CATEGORY_LIST_TAG)

    @Test
    fun sectionCollapsedArabic() = section("section_collapsed", AppLanguage.ARABIC, "مختارات", scroll = true)

    @Test
    fun sectionCollapsedEnglish() = section("section_collapsed", AppLanguage.ENGLISH, "Featured trips", scroll = true)

    private fun scrollUp(tag: String) {
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, COLLAPSE_SCROLL_PX) }
    }

    private fun category(
        prefix: String,
        language: AppLanguage,
        filter: String?,
        trips: (Boolean) -> List<TripCardDto> = ::cards,
        scroll: String? = null,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val repository =
            FakeTripListingRepository(
                listFiltered = { q ->
                    val chips = facets(category = q.category, filter = q.filter, arabic = arabic)
                    // The header's count is the selected filter chip's, as the server's would be.
                    val total = chips.first { it.type == "filter" && it.selected }.count ?: 0
                    page(trips(arabic), facets = chips, totalItems = total.toLong())
                },
            )
        val vm = CategoryTripsViewModel("on_the_boat", null, repository, waitlistMemory())
        filter?.let(vm::selectFilter)
        snap(prefix, language, act = scroll?.let { { scrollUp(it) } }) { CategoryTripsScreen("on_the_boat", null, {}, {}, viewModel = vm) }
    }

    // ---------- A row's "See all" ----------

    @Test
    fun sectionLoadedArabic() = section("section_loaded", AppLanguage.ARABIC, "مختارات")

    @Test
    fun sectionLoadedEnglish() = section("section_loaded", AppLanguage.ENGLISH, "Featured trips")

    /** The section was switched off since Home was read: 404, the error state with its retry. */
    @Test
    fun sectionGone() {
        val notFound = AppResult.Failure(AppError.Api("NOT_FOUND", null, 404))
        val repository = FakeTripListingRepository(sectionTrips = { _, _ -> notFound })
        val vm = SectionTripsViewModel("s-1", "Featured trips", repository, waitlistMemory())
        snap("section_gone", AppLanguage.ARABIC, AppLanguage.ENGLISH) {
            SectionTripsScreen("s-1", "Featured trips", {}, {}, viewModel = vm)
        }
    }

    private fun section(
        prefix: String,
        language: AppLanguage,
        title: String,
        scroll: Boolean = false,
    ) {
        val repository =
            FakeTripListingRepository(sectionTrips = {
                _,
                _,
                ->
                sectionPage(cards(language == AppLanguage.ARABIC), totalPages = 3, totalItems = 41)
            })
        val vm = SectionTripsViewModel("s-1", title, repository, waitlistMemory())
        snap(prefix, language, act = if (scroll) ({ scrollUp(SECTION_LIST_TAG) }) else null) {
            SectionTripsScreen("s-1", title, {}, {}, viewModel = vm)
        }
    }

    // ---------- Fixtures and plumbing ----------

    private fun cards(arabic: Boolean) =
        listOf(
            trip(
                1,
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                badge = BadgeDto(label = if (arabic) "الأكثر حجزًا" else "Most booked", tone = "primary"),
                nextDeparture = NextDepartureDto(FRIDAY, seatsRemaining = 6, capacity = 18, soldOut = false),
            ),
            trip(
                2,
                title = if (arabic) "قنوات قطّاعي البوص بالكياك" else "Reed-cutters' channels, by kayak",
                priceEgp = 520,
                durationLabel = "05:00 → 19:00",
                nextDeparture = NextDepartureDto(SATURDAY, seatsRemaining = 2, capacity = 12, soldOut = false),
            ),
        )

    /**
     * One screen, shot in each of [languages] in turn (the view model and its answers stay). [act],
     * when given, runs once the first screen has settled (a tap's effect on the view model), and the
     * clock then runs through the longest animation so the shot is the state it settles in.
     */
    private fun snap(
        prefix: String,
        vararg languages: AppLanguage,
        act: (() -> Unit)? = null,
        content: @Composable () -> Unit,
    ) {
        var language by mutableStateOf(languages.first())
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        languages.forEach { shotLanguage ->
            compose.runOnUiThread { language = shotLanguage }
            compose.waitForIdle()
            // A language switch re-keys the screen and its Paging presenter starts over: cached cards
            // come back at once, a cached error a pass later. Two frames let either land.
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
            compose.captureScreenshot("${prefix}_${shotLanguage.tag}")
        }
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

        /** 100dp at xhdpi: past the header, so its title has risen into the bar. */
        const val COLLAPSE_SCROLL_PX = 200f

        /** The Weekend chip's count in [facets]. */
        const val WEEKEND_TRIPS = 4L
        val FRIDAY = LocalDate(2026, 10, 16)
        val SATURDAY = LocalDate(2026, 10, 17)
    }
}

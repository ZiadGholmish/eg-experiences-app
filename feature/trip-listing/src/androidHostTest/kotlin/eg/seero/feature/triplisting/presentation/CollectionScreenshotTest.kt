package eg.seero.feature.triplisting.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import eg.seero.core.catalog.model.BadgeDto
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.triplisting.data.FakeTripListingRepository
import eg.seero.feature.triplisting.data.TripFixtures.collectionPage
import eg.seero.feature.triplisting.data.TripFixtures.trip
import eg.seero.feature.triplisting.data.waitlistMemory
import eg.seero.feature.triplisting.model.CollectionDto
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
 * MC-M1: a campaign's page × {ar, en} × {light, dark} × {loaded, loading, empty, ended}, through the real view model on
 * a fake repository. Loaded: Back and Share, the hero's reserved space (its URL never loads here, so the ground shows:
 * a shot must not depend on the network), the title with the count, the short text, then the cards. Loading: the
 * opener's title (a Home row's) over the skeleton cards, no Share yet. Ended: the server's NOT_FOUND.
 *
 * Record: `./gradlew :feature:trip-listing:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class CollectionScreenshotTest {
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

    @Test
    fun loadedArabic() = snap(State.Loaded, AppLanguage.ARABIC)

    @Test
    fun loadedEnglish() = snap(State.Loaded, AppLanguage.ENGLISH)

    @Test
    fun loadedDarkArabic() = snap(State.Loaded, AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun loadedDarkEnglish() = snap(State.Loaded, AppLanguage.ENGLISH, SeeroThemeName.Dark)

    @Test
    fun loadingArabic() = snap(State.Loading, AppLanguage.ARABIC)

    @Test
    fun loadingEnglish() = snap(State.Loading, AppLanguage.ENGLISH)

    @Test
    fun loadingDarkArabic() = snap(State.Loading, AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun loadingDarkEnglish() = snap(State.Loading, AppLanguage.ENGLISH, SeeroThemeName.Dark)

    @Test
    fun emptyArabic() = snap(State.Empty, AppLanguage.ARABIC)

    @Test
    fun emptyEnglish() = snap(State.Empty, AppLanguage.ENGLISH)

    @Test
    fun emptyDarkArabic() = snap(State.Empty, AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun emptyDarkEnglish() = snap(State.Empty, AppLanguage.ENGLISH, SeeroThemeName.Dark)

    @Test
    fun endedArabic() = snap(State.Ended, AppLanguage.ARABIC)

    @Test
    fun endedEnglish() = snap(State.Ended, AppLanguage.ENGLISH)

    @Test
    fun endedDarkArabic() = snap(State.Ended, AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun endedDarkEnglish() = snap(State.Ended, AppLanguage.ENGLISH, SeeroThemeName.Dark)

    /** 2026-12-18: scrolled past the hero and title, the campaign's title has risen into the pinned bar. */
    @Test
    fun collapsedArabic() = snap(State.Collapsed, AppLanguage.ARABIC)

    @Test
    fun collapsedEnglish() = snap(State.Collapsed, AppLanguage.ENGLISH)

    private enum class State { Loaded, Loading, Empty, Ended, Collapsed }

    private fun snap(
        state: State,
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val answer: suspend (String, Int) -> AppResult<CollectionDto> =
            when (state) {
                State.Loaded, State.Collapsed -> { _, _ -> header(cards(arabic), arabic, totalItems = TOTAL_TRIPS) }
                State.Loading -> { _, _ -> awaitCancellation() }
                State.Empty -> { _, _ -> header(emptyList(), arabic, totalItems = 0) }
                State.Ended -> { _, _ -> AppResult.Failure(AppError.Api(ApiErrorCodes.NOT_FOUND, "No such collection", 404)) }
            }
        // Loading shows the opener's title: a Home row's "See all" carries it; a banner or a link carries none.
        val opener = if (state == State.Loading) (if (arabic) "كله شامل" else "All in") else null
        val vm = CollectionViewModel(SLUG, opener, FakeTripListingRepository(collection = answer), waitlistMemory())
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    // The app's tab Scaffold sets onBackground as the content colour; a bare test root does not.
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            CollectionScreen(SLUG, opener, onBack = {}, onHome = {}, onTripClick = {}, viewModel = vm)
                        }
                    }
                }
            }
        }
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
        if (state == State.Collapsed) {
            compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, COLLAPSE_SCROLL_PX) }
            compose.mainClock.advanceTimeBy(SeeroMotion.Long.toLong())
            compose.waitForIdle()
        }
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("collection_${state.name.lowercase()}${dark}_${language.tag}")
    }

    private fun header(
        trips: List<TripCardDto>,
        arabic: Boolean,
        totalItems: Long,
    ) = collectionPage(
        trips,
        totalItems = totalItems,
        title = if (arabic) "الأتوبيس والمرشد والغدا، كله شامل" else "Bus, guide and lunch, all in",
        text =
            if (arabic) {
                "كل رحلة هنا فيها الأتوبيس من القاهرة ومرشد وغدا."
            } else {
                "Every trip here includes the bus from Cairo, a guide and lunch."
            },
        hero = HERO,
    )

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

    private companion object {
        /** Past the hero and the title (xhdpi), so the title is in the bar. */
        const val COLLAPSE_SCROLL_PX = 900f

        const val SLUG = "all-in-trips"
        const val SETTLE_FRAMES = 2
        const val TOTAL_TRIPS = 2L
        val FRIDAY = LocalDate(2026, 10, 16)
        val SATURDAY = LocalDate(2026, 10, 17)

        /** Never fetched here (`.invalid`): the shot shows the reserved space on its ground colour. */
        val HERO = ImageDto(url = "https://cdn.invalid/all-in.jpg", width = 1600, height = 900)
    }
}

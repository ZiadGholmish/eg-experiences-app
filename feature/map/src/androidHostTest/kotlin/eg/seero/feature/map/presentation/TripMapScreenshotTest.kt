package eg.seero.feature.map.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroMotion
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.core.testing.reduceSystemMotion
import eg.seero.feature.map.data.FakeTripMapRepository
import eg.seero.feature.map.data.MapFixtures
import eg.seero.feature.map.model.TripMapDto
import eg.seero.feature.map.presentation.components.GeoBounds
import eg.seero.feature.map.presentation.components.TripMapCanvas
import kotlinx.coroutines.awaitCancellation
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * M4-M2: the map screen × {ar, en} × {loading, legend, a sold-out
 * overnight pin's card, error, empty}, through the real view model on a fake repository; since M5-M3
 * the loaded map shows a cluster, and a cluster tapped once.
 *
 * The map itself is [TripMapCanvas], the plain-ground fallback a build without a Maps key draws:
 * neither Google map (maps-compose's MapView, the iOS SDK's GMSMapView) can render under Robolectric.
 * So these goldens cover the chrome (bar, legend, card, states) and the pins' own pictures,
 * not Google's tiles, style or camera.
 *
 * Record: `./gradlew :feature:map:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class TripMapScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pauseClock() {
        compose.mainClock.autoAdvance = false
    }

    @Test
    fun loadingArabic() = loading(AppLanguage.ARABIC)

    @Test
    fun loadingEnglish() = loading(AppLanguage.ENGLISH)

    private fun loading(language: AppLanguage) {
        val vm = TripMapViewModel(FakeTripMapRepository(tripMap = { awaitCancellation() }))
        shoot("map_loading", language, vm)
    }

    /**
     * Every pin framed, the legend with "Sold out"; the panel runs to the bottom (no note since M4-M12).
     * Since M5-M3 the three Burullus pins, overlapping at this zoom, are one cluster: "3", "From 220 EGP".
     */
    @Test
    fun loadedArabic() = loaded(AppLanguage.ARABIC)

    @Test
    fun loadedEnglish() = loaded(AppLanguage.ENGLISH)

    private fun loaded(language: AppLanguage) = shoot("map_loaded", language, viewModel(language))

    /** The sold-out two-day pin's card: "Sold out", the nights badge, its own bus time. */
    @Test
    fun soldOutArabic() = soldOut(AppLanguage.ARABIC)

    @Test
    fun soldOutEnglish() = soldOut(AppLanguage.ENGLISH)

    private fun soldOut(language: AppLanguage) {
        val vm = viewModel(language)
        shoot("map_sold_out", language, vm) { vm.selectPin("white-desert-overnight") }
    }

    /**
     * M5-M3: the Burullus cluster tapped once. The map zooms in on its pins: Dawn stands apart, the fish
     * market and the murals, a few hundred metres apart, are still one cluster ("2 trips, from 220").
     */
    @Test
    fun clusterZoomedArabic() = clusterZoomed(AppLanguage.ARABIC)

    @Test
    fun clusterZoomedEnglish() = clusterZoomed(AppLanguage.ENGLISH)

    private fun clusterZoomed(language: AppLanguage) {
        val vm = viewModel(language)
        shoot("map_cluster_zoomed", language, vm) {
            vm.zoomToCluster(GeoBounds(south = 31.503, west = 30.804, north = 31.5905, east = 30.9905))
        }
    }

    @Test
    fun errorArabic() = error(AppLanguage.ARABIC)

    @Test
    fun errorEnglish() = error(AppLanguage.ENGLISH)

    private fun error(language: AppLanguage) {
        // M6-M4: a network failure shows the traveller; its still frame, as reduced motion draws it.
        reduceSystemMotion()
        val vm = TripMapViewModel(FakeTripMapRepository(tripMap = { AppResult.Failure(AppError.Network) }))
        shoot("map_error", language, vm)
    }

    @Test
    fun emptyArabic() = empty(AppLanguage.ARABIC)

    @Test
    fun emptyEnglish() = empty(AppLanguage.ENGLISH)

    private fun empty(language: AppLanguage) {
        val vm = TripMapViewModel(FakeTripMapRepository(tripMap = { AppResult.Success(TripMapDto()) }))
        shoot("map_empty", language, vm)
    }

    /** Not a golden: a tap on a pin opens its card, and the card's "View trip" opens the trip. */
    @Test
    fun tappingAPinThenItsCardOpensTheTrip() {
        val vm = viewModel(AppLanguage.ENGLISH)
        val opened = mutableListOf<String>()
        setContent(AppLanguage.ENGLISH) { TripMapScreen(onBack = {}, onTripClick = { opened += it }, viewModel = vm, map = stubMap) }
        settle()

        // At country zoom the three Burullus pins are one cluster (M5-M3): a tap zooms in and parts them.
        compose.onNodeWithContentDescription("Dawn on Lake Burullus · 450 EGP").assertDoesNotExist()
        compose.onNodeWithContentDescription(BURULLUS_CLUSTER_EN).performClick()
        settle()
        compose.onNodeWithContentDescription("Dawn on Lake Burullus · 450 EGP").performClick()
        settle()
        assertEquals("burullus-dawn", vm.uiState.value.selectedSlug)
        compose.onNodeWithText("View trip").performClick()

        assertEquals(listOf("burullus-dawn"), opened)
    }

    /** Not a golden (M3-M0b): the header's search button opens search; without [onSearch] there is none. */
    @Test
    fun theHeaderSearchButtonOpensSearch() {
        var searches = 0
        val withSearch = mutableStateOf(true)
        setContent(AppLanguage.ENGLISH) {
            TripMapScreen(
                onBack = null,
                onTripClick = {},
                onList = {},
                onSearch = if (withSearch.value) ({ searches++ }) else null,
                viewModel = viewModel(AppLanguage.ENGLISH),
                map = stubMap,
            )
        }
        settle()

        compose.onNodeWithTag(MAP_SEARCH_TAG).performClick()
        assertEquals(1, searches)

        compose.runOnIdle { withSearch.value = false }
        settle()
        compose.onNodeWithTag(MAP_SEARCH_TAG).assertDoesNotExist()
    }

    // ---------- Plumbing ----------

    private fun viewModel(language: AppLanguage) =
        TripMapViewModel(FakeTripMapRepository(tripMap = { AppResult.Success(MapFixtures.map(arabic = language == AppLanguage.ARABIC)) }))

    private val stubMap: MapContent = { scene, events, padding, modifier -> TripMapCanvas(scene, events, padding, modifier) }

    /** [act] runs once the screen has settled (taps on the view model); the shot is what it settles in. */
    private fun shoot(
        prefix: String,
        language: AppLanguage,
        vm: TripMapViewModel,
        act: (() -> Unit)? = null,
    ) {
        // As the app ships it: the Map tab's root, with no Back (M4-M8), "List" and, since M3-M0b, the
        // header's search button.
        setContent(language) { TripMapScreen(onBack = null, onTripClick = {}, onList = {}, onSearch = {}, viewModel = vm, map = stubMap) }
        settle()
        act?.let {
            compose.runOnIdle(it)
            settle()
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun setContent(
        language: AppLanguage,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
    }

    /**
     * With the clock paused: a few frames for the loaded state and the chrome's measured padding to
     * land, the longest animation (the legend/card crossfade), then frames again.
     */
    private fun settle() {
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
        const val SETTLE_FRAMES = 3
        const val BURULLUS_CLUSTER_EN = "3 trips here, from 220 EGP. Zoom in to see each one."
    }
}

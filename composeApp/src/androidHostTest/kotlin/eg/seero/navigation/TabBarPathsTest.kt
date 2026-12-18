package eg.seero.navigation

import android.app.Application
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavGraph
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.presentation.media.LocalMediaViewer
import eg.seero.core.catalog.presentation.media.MediaViewerController
import eg.seero.core.catalog.presentation.media.MediaViewerHost
import eg.seero.core.catalog.presentation.media.ViewerMedia
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.deeplink.BookingLinkResolver
import eg.seero.di.AppLanguageState
import eg.seero.feature.booking.navigation.BookingConfirmedRoute
import eg.seero.feature.booking.navigation.OpenHoldRoute
import eg.seero.feature.booking.navigation.navigateToBookingByRef
import eg.seero.feature.booking.navigation.navigateToBookingDetails
import eg.seero.feature.home.navigation.TripListRoute
import eg.seero.feature.host.navigation.HostProfileRoute
import eg.seero.feature.host.navigation.HostsRoute
import eg.seero.feature.host.navigation.HostsTabRoute
import eg.seero.feature.host.navigation.navigateToHostProfile
import eg.seero.feature.host.navigation.navigateToHosts
import eg.seero.feature.map.navigation.TripMapRoute
import eg.seero.feature.mytrips.navigation.MyTripsRoute
import eg.seero.feature.notifications.navigation.NotificationsRoute
import eg.seero.feature.notifications.navigation.navigateToNotifications
import eg.seero.feature.reviews.navigation.ReviewsRoute
import eg.seero.feature.search.navigation.SearchTripsRoute
import eg.seero.feature.search.navigation.navigateToSearchTrips
import eg.seero.feature.settings.navigation.ProfileRoute
import eg.seero.feature.splash.navigation.SplashRoute
import eg.seero.feature.tripdetails.navigation.TripDetailRoute
import eg.seero.feature.tripdetails.navigation.navigateToTripDetail
import eg.seero.feature.triplisting.navigation.CategoryTripsRoute
import eg.seero.feature.triplisting.navigation.CollectionRoute
import eg.seero.feature.triplisting.navigation.SectionTripsRoute
import eg.seero.feature.triplisting.navigation.navigateToCategoryTrips
import eg.seero.feature.triplisting.navigation.navigateToCollection
import eg.seero.feature.triplisting.navigation.navigateToSectionTrips
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * MV-M8 (the bar over the trip page on iOS): the bar's visibility as [AppTabsState] derives it, along every path to a
 * trip page, on the features' real routes and `navigateToX` calls. Each tab is reported the way [AppNavHost] reports
 * it: [AppTabsState.followBackStack] over [atRootOf], and the real [MediaViewerHost]'s `onOpenChange`. The
 * destinations are empty stand-ins (the screens need the network and Koin); the trip page's stand-in keeps the viewer
 * controller so a test can open and close the viewer over it.
 *
 * What iOS then shows is the selected tab's [AppTabsState.Snapshot.barVisible] (IosBarMirror, TabBarModel.isBarHidden).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class TabBarPathsTest {
    @get:Rule
    val compose = createComposeRule()

    private val tabs = AppTabsState(splashDone = true)
    private lateinit var nav: TestNavHostController
    private var viewer: MediaViewerController? = null
    private val languageScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    @After
    fun tearDown() = languageScope.cancel()

    @Test
    fun `a Home card opens the trip page - bar hidden - Back shows it`() {
        show(AppTab.Home)
        assertBar(visible = true, "Home's root")

        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false, "trip page")

        onUi { nav.popBackStack() }
        assertBar(visible = true, "back on Home")
    }

    @Test
    fun `See all and a category open a list then the trip - bar hidden on both`() {
        show(AppTab.Home)

        onUi { nav.navigateToSectionTrips(SECTION) }
        assertBar(visible = false, "a row's See all")
        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false, "trip from See all")
        onUi { nav.popBackStack(TripListRoute, inclusive = false) }
        assertBar(visible = true)

        onUi { nav.navigateToCategoryTrips(CATEGORY) }
        assertBar(visible = false, "a category")
        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false, "trip from a category")
    }

    @Test
    fun `search over Home and over the map opens the trip - bar hidden`() {
        listOf(AppTab.Home, AppTab.Map).forEach { tab ->
            show(tab)
            onUi { nav.navigateToSearchTrips() }
            assertBar(visible = false, "${tab.name}: search")
            onUi { nav.navigateToTripDetail(SLUG) }
            assertBar(visible = false, "${tab.name}: trip from search")
            onUi {
                nav.popBackStack()
                nav.popBackStack()
            }
            assertBar(visible = true, "${tab.name}: root")
        }
    }

    @Test
    fun `the map card opens the trip in the Map tab - bar hidden`() {
        show(AppTab.Map)

        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false)
    }

    @Test
    fun `Hosts tab - host - trip keeps the bar hidden - and Back Back shows it`() {
        show(AppTab.Hosts)

        onUi { nav.navigateToHostProfile(SLUG) }
        assertBar(visible = false, "host page")
        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false, "trip from the host")
        onUi { nav.popBackStack() }
        assertBar(visible = false, "back on the host page")
        onUi { nav.popBackStack() }
        assertBar(visible = true, "the directory")
    }

    @Test
    fun `Home's hosts See all - host - trip keeps the bar hidden`() {
        show(AppTab.Home)

        onUi {
            nav.navigateToHosts()
            nav.navigateToHostProfile(SLUG)
            nav.navigateToTripDetail(SLUG)
        }
        assertBar(visible = false)
    }

    @Test
    fun `My trips - booking details - View trip keeps the bar hidden`() {
        show(AppTab.MyTrips)

        onUi { nav.navigateToBookingDetails(REF) }
        assertBar(visible = false, "details")
        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false, "trip from the details")
        onUi {
            nav.popBackStack()
            nav.popBackStack()
        }
        assertBar(visible = true, "My trips")
    }

    @Test
    fun `a link or a tapped push opens the trip over Home - bar hidden - from any tab`() {
        // A link while another tab is selected: the app switches to Home, whose NavHost opens it.
        show(AppTab.Profile)
        show(AppTab.Home)
        tabs.select(AppTab.Profile)
        assertBar(visible = true, "Profile's root")

        tabs.select(AppTab.Home)
        onUi { destinations().openTrip(SLUG, date = null, placeOpened = false) }
        assertBar(visible = false, "linked trip")

        // A push's place-opened link, or a notification's booking then its trip.
        onUi { destinations().openTrip(SLUG, date = DATE, placeOpened = true) }
        assertBar(visible = false, "pushed trip")
        onUi {
            nav.navigateToNotifications()
            nav.navigateToBookingByRef(REF)
            nav.navigateToTripDetail(SLUG)
        }
        assertBar(visible = false, "trip from a notification's booking")
    }

    /**
     * MC-M1: a campaign link opens its page over Home (whatever was open goes), bar hidden; the same link handed over
     * twice (iOS) is one page, so one Back is Home. A banner or a row's "See all" pushes it on top of Home too.
     */
    @Test
    fun `a campaign link opens its page over Home once - bar hidden - Back shows it`() {
        show(AppTab.Home)
        onUi { nav.navigateToTripDetail(SLUG) }

        onUi { destinations().openCollection(COLLECTION) }
        assertBar(visible = false, "linked campaign")
        assertTrue(nav.isShowingCollection(COLLECTION))
        assertFalse(nav.isShowingCollection("another-campaign"))

        onUi { destinations().openCollection(COLLECTION) }
        onUi { nav.popBackStack() }
        assertBar(visible = true, "one Back from the linked campaign is Home")

        onUi { nav.navigateToCollection(COLLECTION, title = "Featured") }
        assertBar(visible = false, "a banner's or a row's campaign")
        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false, "trip from a campaign")
        assertFalse(nav.isShowingCollection(COLLECTION), "only the top entry counts")
    }

    /**
     * MDL-M2: a host link opens the host's page over Home, once; a search link opens search with its text (a second
     * text is a second search), a category alone that category's page; Back from each is Home.
     */
    @Test
    fun `host and search links open their pages over Home - bar hidden - Back shows it`() {
        show(AppTab.Home)
        onUi { nav.navigateToTripDetail(SLUG) }

        onUi { destinations().openHost(HOST) }
        onUi { destinations().openHost(HOST) }
        assertBar(visible = false, "linked host")
        assertTrue(nav.isShowingHost(HOST))
        assertEquals(listOf(TripListRoute::class.simpleName, HostProfileRoute::class.simpleName), screens())

        onUi { destinations().openSearch(query = "lake birds", category = null) }
        onUi { destinations().openSearch(query = "lake birds", category = CATEGORY) }
        assertTrue(nav.isShowingSearch("lake birds"))
        assertEquals("lake birds", nav.currentBackStackEntry?.toRoute<SearchTripsRoute>()?.q)
        assertEquals(listOf(TripListRoute::class.simpleName, SearchTripsRoute::class.simpleName), screens(), "one search, Home under it")

        onUi { destinations().openSearch(query = null, category = CATEGORY) }
        assertEquals(CATEGORY, nav.currentBackStackEntry?.toRoute<CategoryTripsRoute>()?.category)
        assertEquals(listOf(TripListRoute::class.simpleName, CategoryTripsRoute::class.simpleName), screens())
        onUi { nav.popBackStack() }
        assertBar(visible = true, "one Back from a linked category is Home")

        onUi { destinations().openSearch(query = null, category = null) }
        assertEquals(null, nav.currentBackStackEntry?.toRoute<SearchTripsRoute>()?.q, "a bare search link reopens the last search")
    }

    /** MDL-M2: a booking link opens the ticket of a booking the phone keeps, on top; any other goes to the browser. */
    @Test
    fun `a booking link opens a kept booking's ticket - another goes to the browser`() {
        show(AppTab.Home)
        val browser = mutableListOf<String>()

        onUi { destinations(kept = setOf(REF), browser = browser).openBooking(REF, "https://seero.eg/b/$REF") }
        assertEquals(REF, nav.currentBackStackEntry?.toRoute<BookingConfirmedRoute>()?.ref)
        assertEquals(emptyList(), browser)

        onUi { destinations(kept = setOf(REF), browser = browser).openBooking("BRL-OTHER001", "https://seero.eg/b/BRL-OTHER001") }
        assertEquals(listOf("https://seero.eg/b/BRL-OTHER001"), browser)
        assertEquals(REF, nav.currentBackStackEntry?.toRoute<BookingConfirmedRoute>()?.ref, "nothing pushed for the browser's")
    }

    /** MDL-M2 review #4: a booking link for the hold this phone placed opens its held seats (reading the hold again). */
    @Test
    fun `a booking link for the phone's own hold opens its held seats`() {
        show(AppTab.Home)
        val browser = mutableListOf<String>()

        onUi { destinations(held = REF, browser = browser).openBooking(REF, "https://seero.eg/b/$REF") }

        assertEquals(REF, nav.currentBackStackEntry?.toRoute<OpenHoldRoute>()?.ref)
        assertEquals(listOf(TripListRoute::class.simpleName, OpenHoldRoute::class.simpleName), screens())
        assertEquals(emptyList(), browser)
    }

    /** MV-M3's viewer over the trip page: open hides the bar (it already is), close leaves it hidden; Back shows it. */
    @Test
    fun `the viewer opened and closed on a trip page leaves the bar hidden`() {
        show(AppTab.Home)
        onUi { nav.navigateToTripDetail(SLUG) }

        onUi { viewer!!.open(listOf(ViewerMedia.Photo(PHOTO)), index = 0) }
        assertBar(visible = false, "viewer open")
        assertTrue(tabs.state.value.fullScreen, "status bar hidden too")

        onUi { viewer!!.close() }
        compose.mainClock.advanceTimeBy(VIEWER_FADE_MS)
        compose.waitForIdle()
        assertFalse(tabs.state.value.fullScreen, "viewer closed")
        assertBar(visible = false, "still on the trip page")

        onUi { nav.popBackStack() }
        assertBar(visible = true, "back on Home")
    }

    /** A host's page and "See all reviews" open the viewer too (the avatar, review photos): the same rule. */
    @Test
    fun `the viewer over a host page or the reviews closes to a hidden bar`() {
        show(AppTab.Hosts)
        onUi {
            nav.navigateToHostProfile(SLUG)
            nav.navigate(ReviewsRoute(host = SLUG))
        }

        onUi { viewer!!.open(listOf(ViewerMedia.Photo(PHOTO)), index = 0) }
        onUi { viewer!!.close() }
        compose.mainClock.advanceTimeBy(VIEWER_FADE_MS)
        compose.waitForIdle()

        assertBar(visible = false)
    }

    /** A re-tap off the root pops to it (AppNavHost's reselect): the bar comes back. */
    @Test
    fun `a re-tap on a trip page pops to the root - bar shown`() {
        show(AppTab.Map)
        onUi { nav.navigateToTripDetail(SLUG) }
        assertBar(visible = false)

        onUi { nav.popBackStack(AppTab.Map.rootRoute, inclusive = false) }

        assertBar(visible = true)
    }

    /**
     * The user's bug: a `?lang=` link switches the language, which rebuilds Home's NavHost, and the link's trip opens in
     * the new one. However late the tab state hears of the language, the bar stays hidden over the trip.
     */
    @Test
    fun `a language switch with a trip opened in the new language keeps the bar hidden - whichever lands first`() {
        listOf(true, false).forEach { languageFirst ->
            val state = AppTabsState(splashDone = true).apply { onLanguage(AppLanguage.ARABIC) }
            show(AppTab.Home, language = AppLanguage.ARABIC, state = state)
            onUi { nav.navigateToTripDetail(SLUG) }

            if (languageFirst) state.onLanguage(AppLanguage.ENGLISH)
            show(AppTab.Home, language = AppLanguage.ENGLISH, state = state)
            onUi { nav.navigateToTripDetail(SLUG) }
            if (!languageFirst) state.onLanguage(AppLanguage.ENGLISH)

            assertFalse(state.state.value.barVisible, "language first: $languageFirst")
        }
    }

    // ---------- Plumbing ----------

    private fun assertBar(
        visible: Boolean,
        message: String? = null,
    ) {
        compose.waitForIdle()
        if (visible) assertTrue(tabs.state.value.barVisible, message) else assertFalse(tabs.state.value.barVisible, message)
    }

    /** A fresh NavHost for [tab], at its root, selected, reporting to [state] as AppNavHost does; one per call. */
    private fun show(
        tab: AppTab,
        language: AppLanguage? = null,
        state: AppTabsState = tabs,
    ) {
        state.select(tab)
        val fresh = TestNavHostController(RuntimeEnvironment.getApplication())
        fresh.navigatorProvider.addNavigator(ComposeNavigator())
        nav = fresh
        val shown = Shown(fresh, tab, language, state)
        val current = host
        if (current == null) {
            host = mutableStateOf(shown)
            compose.setContent {
                val (controller, shownTab, builtIn, reportTo) = host!!.value
                key(controller) {
                    LaunchedEffect(controller, reportTo) { reportTo.followBackStack(shownTab, controller.atRootOf(shownTab), builtIn) }
                    ProvideAppLanguage(AppLanguage.ENGLISH) {
                        SeeroTheme(locale = SeeroLocale.English) {
                            MediaViewerHost(onOpenChange = { open -> reportTo.reportViewerOpen(shownTab, open) }) {
                                NavHost(navController = controller, startDestination = shownTab.rootRoute) {
                                    composable<SplashRoute> {}
                                    composable<TripListRoute> {}
                                    composable<SearchTripsRoute> {}
                                    composable<TripMapRoute> {}
                                    composable<HostsTabRoute> {}
                                    composable<HostsRoute> {}
                                    composable<HostProfileRoute> {}
                                    composable<MyTripsRoute> {}
                                    composable<NotificationsRoute> {}
                                    composable<ProfileRoute> {}
                                    composable<CategoryTripsRoute> {}
                                    composable<SectionTripsRoute> {}
                                    composable<CollectionRoute> {}
                                    composable<BookingConfirmedRoute> {}
                                    composable<OpenHoldRoute> {}
                                    composable<ReviewsRoute> { viewer = LocalMediaViewer.current }
                                    composable<TripDetailRoute> { viewer = LocalMediaViewer.current }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            compose.runOnUiThread { current.value = shown }
        }
        compose.waitForIdle()
    }

    private data class Shown(
        val controller: TestNavHostController,
        val tab: AppTab,
        val language: AppLanguage?,
        val state: AppTabsState,
    )

    private var host: MutableState<Shown>? = null

    /**
     * The deep-link destinations AppNavHost gives the inbox, over the current controller. [kept]: the bookings the phone
     * keeps (MDL-M2); [browser] records the pages handed to the browser.
     */
    private fun destinations(
        kept: Set<String> = emptySet(),
        held: String? = null,
        browser: MutableList<String> = mutableListOf(),
    ) = NavControllerDeepLinkDestinations(
        nav,
        AppLanguageState(stored = MutableStateFlow(AppLanguage.ARABIC), store = {}, scope = languageScope),
        languageScope,
        BookingLinkResolver(isKept = { it in kept }, heldRef = { held }),
        { browser += it },
    )

    private fun onUi(block: () -> Unit) {
        compose.runOnUiThread(block)
        compose.waitForIdle()
    }

    /** The screens on the back stack, bottom first, by route class (the graph's own entry left out). */
    private fun screens(): List<String?> =
        nav.currentBackStack.value
            .map { it.destination }
            .filter { it !is NavGraph }
            .map {
                it.route
                    ?.substringBefore('/')
                    ?.substringBefore('?')
                    ?.substringAfterLast('.')
            }

    private companion object {
        const val HOST = "burullus-travels"
        const val SLUG = "lake-burullus-birds"
        const val SECTION = "leaving-soon"
        const val CATEGORY = "birds"
        const val COLLECTION = "all-in-trips"
        const val REF = "BRL-7K4M2X9P"
        const val DATE = "2026-11-20"

        /** Longer than the viewer's fade out (SeeroMotion.Medium). */
        const val VIEWER_FADE_MS = 1_000L
        val PHOTO = ImageDto(url = "http://127.0.0.1:9/photo.png", width = 900, height = 560, alt = "Photo")
    }
}

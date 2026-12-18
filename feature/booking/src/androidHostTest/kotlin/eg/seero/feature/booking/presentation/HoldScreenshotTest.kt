package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.NEEDS_CONNECTION_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.navigation.HoldRoute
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
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Held seats × {ar, en} × {loading, loaded, checking at 00:00, the leave sheet}, through the real view
 * model on a fake repository and a clock that only moves when the test moves it, so the countdown in
 * each golden is fixed.
 *
 * - loading: the re-read has not answered; the countdown and total (from the route) draw, the summary
 *   is a skeleton.
 * - loaded: the server answered 8 seconds after the hold (14:52, the handoff's value).
 * - checking: the deadline passed and the re-read failed: 00:00 in error colour, "trying again".
 * - leave: Back asked "Leave and release your seats?".
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h740dp-xhdpi")
class HoldScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    /** The device clock; stands still unless a test moves it. */
    private var now = Instant.parse("2026-10-09T19:27:30Z")
    private val clock =
        object : Clock {
            override fun now(): Instant = this@HoldScreenshotTest.now
        }

    private val hold =
        HoldRoute(
            ref = "BRL-7K4M2X9P",
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "01012345678",
            // A hold placed on this install (MPC-M1): a promo code can be priced, so "Have a promo code?" shows.
            departureId = "0199c3a0-5eed-7000-8000-000000000601",
            partySize = 2,
        )

    @Before
    fun setUp() {
        deviceLocale = Locale.getDefault()
        compose.mainClock.autoAdvance = false
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    @Test
    fun loadingArabic() = snapLoading(AppLanguage.ARABIC)

    @Test
    fun loadingEnglish() = snapLoading(AppLanguage.ENGLISH)

    @Test
    fun loadedArabic() = snapLoaded(AppLanguage.ARABIC)

    @Test
    fun loadedEnglish() = snapLoaded(AppLanguage.ENGLISH)

    @Test
    fun checkingArabic() = snapChecking(AppLanguage.ARABIC)

    @Test
    fun checkingEnglish() = snapChecking(AppLanguage.ENGLISH)

    @Test
    fun leaveArabic() = snapLeave(AppLanguage.ARABIC)

    @Test
    fun leaveEnglish() = snapLeave(AppLanguage.ENGLISH)

    @Test
    fun alreadyHeldArabic() = snapAlreadyHeld(AppLanguage.ARABIC)

    @Test
    fun alreadyHeldEnglish() = snapAlreadyHeld(AppLanguage.ENGLISH)

    /** Multi-day (M4-B0b, M4-M1a review #7): the summary names the day it is back. */
    @Test
    fun multiDayArabic() = snapMultiDay(AppLanguage.ARABIC)

    @Test
    fun multiDayEnglish() = snapMultiDay(AppLanguage.ENGLISH)

    /**
     * MO-M3: no connection on the held seats. The countdown keeps going from the server's deadline; the pay button (it
     * needs the server) is disabled, with the line saying why, never queued.
     */
    @Test
    fun offlineArabic() = snapOffline(AppLanguage.ARABIC)

    @Test
    fun offlineEnglish() = snapOffline(AppLanguage.ENGLISH)

    private fun snapOffline(language: AppLanguage) {
        val vm = HoldViewModel(hold, answering(language), FakeActiveHoldStore(), clock, connectivity = FakeConnectivity(online = false))
        show(language, vm)
        compose.onNodeWithTag(PAY_BUTTON_TAG).assertIsNotEnabled()
        compose.onNodeWithTag(NEEDS_CONNECTION_TAG).assertExists()
        capture("hold_offline", language)
    }

    /** M3-M15: a total that is not whole pounds prints its piastres (the server's `amountPiastres`), never rounded. */
    @Test
    fun exactTotalArabic() = snapExactTotal(AppLanguage.ARABIC, "900.50 ج.م")

    @Test
    fun exactTotalEnglish() = snapExactTotal(AppLanguage.ENGLISH, "900.50 EGP")

    private fun snapExactTotal(
        language: AppLanguage,
        total: String,
    ) {
        val exact = hold.copy(totalAmount = 901, totalPiastres = 90_050)
        // The read answers the same exact total: since MPC-M1 a held read's price is the one shown.
        val read = MoneyDto(amount = 901, currencyCode = "EGP", amountPiastres = 90_050)
        show(language, HoldViewModel(exact, answering(language, total = read), FakeActiveHoldStore(), clock))
        compose.onNodeWithText(total).assertExists()
        capture("hold_exact_total", language)
    }

    private fun snapMultiDay(language: AppLanguage) {
        show(language, HoldViewModel(hold, answering(language, returnDate = SUNDAY), FakeActiveHoldStore(), clock))
        capture("hold_multi_day", language)
    }

    /** Continue elsewhere turned back to this live hold (M2-M2 guard, M2-M4 stored-hold guard). */
    private fun snapAlreadyHeld(language: AppLanguage) {
        show(language, HoldViewModel(hold, answering(language), FakeActiveHoldStore(), clock), alreadyHeldNotice = true)
        capture("hold_already_held", language)
    }

    /** The summary's placeholders in dark mode (M3-M14). */
    @Test
    fun loadingDarkArabic() = snapLoading(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun loadingDarkEnglish() = snapLoading(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    private fun snapLoading(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        show(language, HoldViewModel(hold, neverAnswers(), FakeActiveHoldStore(), clock), theme = theme)
        capture(if (theme == SeeroThemeName.Dark) "hold_loading_dark" else "hold_loading", language)
    }

    private fun snapLoaded(language: AppLanguage) {
        show(language, HoldViewModel(hold, answering(language), FakeActiveHoldStore(), clock))
        capture("hold_loaded", language)
    }

    private fun snapChecking(language: AppLanguage) {
        val vm = HoldViewModel(hold, offline(), FakeActiveHoldStore(), clock)
        // The phone was away past the deadline; on return the re-read cannot get through.
        now += 16.minutes
        show(language, vm)
        capture("hold_checking", language)
    }

    private fun snapLeave(language: AppLanguage) {
        val vm = HoldViewModel(hold, answering(language), FakeActiveHoldStore(), clock)
        show(language, vm)
        compose.runOnUiThread { vm.requestLeave() }
        compose.waitForIdle()
        // The leave confirm is a bottom sheet since M3-M0b: let it slide fully up before the shot.
        repeat(SHEET_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        compose.onNodeWithTag(LEAVE_STAY_TAG, useUnmergedTree = true).assertExists()
        // The sheet's own window does not reach Robolectric's capture: the shot draws its inside, over
        // the dimmed page, as the other sheets' goldens do.
        val state = vm.uiState.value
        compose.runOnUiThread { vm.dismissLeave() }
        sheetShot.value = { LeaveSheetContent(state) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.captureScreenshot("hold_leave_${language.tag}")
    }

    /**
     * M3-M0b review R4-2: while the release is under way the sheet cannot be swiped away (Material hides
     * a sheet before it asks the screen), so a failure that comes back is shown in it, with "Leave anyway".
     */
    @Test
    fun `while releasing a swipe keeps the leave sheet - and a failure then offers to leave anyway`() {
        val answer = CompletableDeferred<AppResult<Unit>>()
        val repository = answering(AppLanguage.ENGLISH).apply { releaseHold = { _, _ -> answer.await() } }
        val vm = HoldViewModel(hold, repository, FakeActiveHoldStore(), clock)
        show(AppLanguage.ENGLISH, vm)
        compose.runOnUiThread { vm.requestLeave() }
        frames()
        compose.onNodeWithTag(LEAVE_CONFIRM_TAG, useUnmergedTree = true).performClick()
        frames()
        assertTrue(vm.uiState.value.isReleasing)

        compose.onNodeWithText("Leave and release your seats?", useUnmergedTree = true).performTouchInput { swipeDown() }
        frames()
        compose.onNodeWithTag(LEAVE_STAY_TAG, useUnmergedTree = true).assertIsDisplayed()

        answer.complete(AppResult.Failure(AppError.Network))
        frames()
        compose.onNodeWithText("Leave anyway", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(vm.uiState.value.isLeaveConfirmVisible)
    }

    private fun frames() {
        compose.waitForIdle()
        repeat(SHEET_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
    }

    /** The re-read never answers (a slow network): the summary waits, the countdown does not. */
    private fun neverAnswers() = FakeBookingRepository(heldBooking = { _, _ -> awaitCancellation() })

    /** The re-read cannot get through. */
    private fun offline() = FakeBookingRepository(heldBooking = { _, _ -> AppResult.Failure(AppError.Network) })

    /** The re-read, answered 8 seconds after the hold was placed. */
    private fun answering(
        language: AppLanguage,
        returnDate: LocalDate? = null,
        total: MoneyDto = MoneyDto(amount = 900, currencyCode = "EGP"),
    ): FakeBookingRepository {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures.heldBooking(
                serverNow = (Instant.parse("2026-10-09T19:27:30Z") + 8.seconds).toString(),
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                city = if (arabic) "القاهرة" else "Cairo",
                placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                returnDate = returnDate,
                total = total,
            )
        return FakeBookingRepository(heldBooking = { _, _ -> AppResult.Success(booking) })
    }

    /** A sheet's inside drawn over the screen, as the sheet would show it (see [snapLeave]). */
    private val sheetShot = mutableStateOf<(@Composable () -> Unit)?>(null)

    private fun show(
        language: AppLanguage,
        viewModel: HoldViewModel,
        alreadyHeldNotice: Boolean = false,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    // The app's tab Scaffold sets onBackground as the content colour; a bare test root does not, so dark
                    // shots would draw uncoloured text black on the dark page (light goldens keep their recorded black).
                    CompositionLocalProvider(
                        LocalContentColor provides
                            if (theme == SeeroThemeName.Dark) MaterialTheme.colorScheme.onBackground else LocalContentColor.current,
                    ) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            HoldScreen(hold = hold, onEnded = {}, alreadyHeldNotice = alreadyHeldNotice, viewModel = viewModel)
                            sheetShot.value?.let { sheet ->
                                Box(Modifier.fillMaxSize().background(SeeroTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
                                    Box(
                                        Modifier
                                            .clip(
                                                SeeroTheme.shapes.sheet,
                                            ).background(MaterialTheme.colorScheme.surface)
                                            .padding(top = SeeroSpacing.xl),
                                    ) { sheet() }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun capture(
        prefix: String,
        language: AppLanguage,
    ) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private companion object {
        const val SHEET_FRAMES = 60
        const val SETTLE_MS = 1_000L

        /** The day after the held Saturday, 10 Oct: back from a one-night trip. */
        val SUNDAY = LocalDate(2026, 10, 11)
    }
}

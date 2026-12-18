package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.PickupFixtures
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.DeparturePickupTimeDto
import eg.seero.feature.booking.model.PickupDto
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * MK-M1 × {ar, en}: a booking's details at its pickup point (the row names the stop and the bus's time there, "Change
 * pickup point" under the directions); the same past midnight (the next day's date beside the time) and offline (the
 * change disabled, saying why); and the "Change pickup point" sheet, open and after the server's "too late".
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1600dp-xhdpi")
class ChangePickupScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun detailsArabic() = shootDetails(AppLanguage.ARABIC, "ticket_pickup")

    @Test
    fun detailsEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_pickup")

    @Test
    fun nextDayArabic() = shootDetails(AppLanguage.ARABIC, "ticket_pickup_next_day", nextDay = true)

    @Test
    fun nextDayEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_pickup_next_day", nextDay = true)

    @Test
    fun offlineArabic() = shootDetails(AppLanguage.ARABIC, "ticket_pickup_offline", online = false)

    @Test
    fun offlineEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_pickup_offline", online = false)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetArabic() = shootSheet(AppLanguage.ARABIC, "pickup_sheet", problem = null)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetEnglish() = shootSheet(AppLanguage.ENGLISH, "pickup_sheet", problem = null)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetClosedArabic() = shootSheet(AppLanguage.ARABIC, "pickup_sheet_closed", problem = PickupProblem.Closed)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetClosedEnglish() = shootSheet(AppLanguage.ENGLISH, "pickup_sheet_closed", problem = PickupProblem.Closed)

    private fun pickups(language: AppLanguage): Pair<PickupDto, PickupDto> =
        if (language == AppLanguage.ARABIC) {
            PickupFixtures.TAHRIR to PickupFixtures.NASR_CITY
        } else {
            PickupFixtures.TAHRIR.copy(placeName = "Tahrir Square", city = "Cairo") to
                PickupFixtures.NASR_CITY.copy(placeName = "City Stars", city = "Nasr City")
        }

    private fun shootDetails(
        language: AppLanguage,
        golden: String,
        nextDay: Boolean = false,
        online: Boolean = true,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val (tahrir, nasr) = pickups(language)
        val boards = if (nextDay) nasr.copy(timeLocal = "00:15", dayOffset = 1) else nasr
        val booking: BookingDto =
            BookingFixtures
                .heldBooking(
                    status = "CONFIRMED",
                    title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                    dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                    city = boards.city.orEmpty(),
                    placeName = boards.placeName.orEmpty(),
                    method = "card",
                    host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
                ).copy(pickup = boards)
        val trip =
            PickupFixtures.twoPickups().copy(pickups = listOf(tahrir, nasr)).let { t ->
                if (!nextDay) {
                    t
                } else {
                    // A 23:45 bus: the booking's own date reads Nasr City at 00:15 the next day, so the sheet finds it.
                    val late =
                        listOf(
                            DeparturePickupTimeDto(tahrir.id, "23:45"),
                            DeparturePickupTimeDto(nasr.id, "00:15", dayOffset = 1),
                        )
                    t.copy(dates = t.dates.mapIndexed { i, d -> if (i == 0) d.copy(departTime = "23:45", pickupTimes = late) else d })
                }
            }
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Success(booking) },
                tripBySlug = { AppResult.Success(trip) },
            )
        val viewModel = BookingConfirmedViewModel(REF, repository, connectivity = FakeConnectivity(online = online))
        setThemed(language) {
            BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
        }
        compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MS) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        if (!online) compose.onNodeWithTag(TICKET_CHANGE_PICKUP_TAG).assertIsNotEnabled()
        compose.captureScreenshot("${golden}_${language.tag}")
    }

    private fun shootSheet(
        language: AppLanguage,
        golden: String,
        problem: PickupProblem?,
    ) {
        val (tahrir, nasr) = pickups(language)
        val choices = listOf(tahrir, nasr).map { it.choice() }
        val sheet = PickupSheet(choices, selectedId = nasr.id, problem = problem)
        setThemed(language, Alignment.BottomCenter) {
            PickupSheetContent(sheet, current = tahrir.id, date = BookingFixtures.saturdays().first().date)
        }
        compose.captureScreenshot("${golden}_${language.tag}")
    }

    private fun setThemed(
        language: AppLanguage,
        alignment: Alignment = Alignment.TopStart,
        content: @Composable () -> Unit,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = SeeroThemeName.LakeBurullus,
                    reducedMotion = true,
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = alignment) {
                            content()
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
    }
}

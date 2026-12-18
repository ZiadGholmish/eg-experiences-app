package eg.seero.feature.booking.presentation

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

/**
 * A guard (user report 2026-11-17: on a Pixel the details opened scrolled down, the header gone). Not a reproduction:
 * the bug did not show here, and the Pixel opens at the top with this build. A fresh open stays at the top while the
 * booking, its boarding code and its cancellation quote land one after another, with motion on and the header's
 * celebration loaded. Robolectric runs in touch mode with no accessibility service, so it cannot cover those causes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class OpensAtTopTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `a fresh open stays at the top while the booking - its code and its quote arrive`() {
        val booking = CompletableDeferred<AppResult<BookingDto>>()
        val code = CompletableDeferred<AppResult<TicketCodeDto>>()
        val repository =
            FakeBookingRepository(
                bookingByRef = { booking.await() },
                ticket = { code.await() },
                cancellationQuote = { AppResult.Success(BookingFixtures.quote()) },
            )
        val viewModel = BookingConfirmedViewModel(REF, repository)
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = false) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
            }
        }
        compose.waitForIdle()
        booking.complete(
            AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED", method = "card", host = BookingFixtures.host())),
        )
        code.complete(AppResult.Success(BookingFixtures.ticketCode()))
        // The header's celebration loads off the main thread, as on a phone: wait for it, as the screenshot tests do.
        compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MS) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()

        compose.onNodeWithTag(TICKET_CANCEL_TAG).assertExists() // the quote, the last to land, is in
        val back = compose.onNodeWithTag(TICKET_BACK_TAG).getBoundsInRoot()
        assertTrue(back.top.value >= 0f, "the bar is on screen, not scrolled off: ${back.top}")
        val reference = compose.onNodeWithTag(TICKET_REF_TAG).getBoundsInRoot()
        val qr = compose.onNodeWithTag(TICKET_QR_TAG).getBoundsInRoot()
        assertTrue(reference.top.value >= 0f && reference.top < qr.top, "the header (with the reference) is on screen above the code")
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val SETTLE_MS = 3_000L
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
    }
}

package eg.seero.feature.booking.navigation

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The booking feature's navigation functions on a real back stack (a NavHost with empty
 * destinations): a trip opened by a link over a live hold, Continue from it, and the way back to
 * date + party when a hold ends. The trip and list routes are stand-ins, as this feature may not
 * import `feature:trip-details`; `:composeApp` pushes the linked trip the same way (no `popUpTo`).
 */
@RunWith(RobolectricTestRunner::class)
class BookingNavigationTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var nav: NavHostController

    private val hold =
        HoldRoute(
            ref = "BRL-7K4M2X9P",
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "01012345678",
        )

    @Before
    fun setUp() {
        compose.setContent {
            nav = rememberNavController()
            NavHost(navController = nav, startDestination = ListStub) {
                composable<ListStub> {}
                composable<TripStub> {}
                composable<BookingRoute> {}
                composable<HoldRoute> {}
                composable<OpenHoldRoute> {}
                composable<BookingConfirmedRoute> {}
            }
        }
        compose.waitForIdle()
    }

    private fun onNav(block: NavHostController.() -> Unit) {
        compose.runOnUiThread { nav.block() }
        compose.waitForIdle()
    }

    private inline fun <reified T : Any> onTop(): Boolean = nav.currentBackStackEntry?.destination?.hasRoute<T>() == true

    /** List → trip → date + party → held seats → a trip opened by a link on top. */
    private fun holdUnderLinkedTrip() {
        onNav {
            navigate(TripStub("burullus-dawn"))
            navigateToBooking("burullus-dawn", "dep-2")
            navigateToHold(hold)
            navigate(TripStub("burullus-murals"))
        }
    }

    /**
     * M6-M1 review: booking A's details are open and a push (or a row) opens booking B. B gets its own back-stack entry,
     * so its own view model and scroll; single-top must not hand B the entry (and the page) of A. The same booking twice
     * (a double tap, the same push again) still does not stack.
     */
    @Test
    fun `another booking's details get their own entry - the same booking again does not stack`() {
        onNav { navigateToBookingDetails("BRL-AAAAAAAA") }
        val first = assertNotNullEntry()
        onNav { navigateToBookingDetails("BRL-BBBBBBBB") }
        val second = assertNotNullEntry()

        assertTrue(first.id != second.id, "a new entry, not A's reused")
        assertEquals("BRL-BBBBBBBB", second.toRoute<BookingConfirmedRoute>().ref)
        assertEquals("BRL-AAAAAAAA", nav.previousBackStackEntry?.toRoute<BookingConfirmedRoute>()?.ref, "Back returns to A")

        onNav { navigateToBookingDetails("BRL-BBBBBBBB") }
        assertEquals(second.id, assertNotNullEntry().id, "the same booking again: still the one entry")
        assertEquals("BRL-AAAAAAAA", nav.previousBackStackEntry?.toRoute<BookingConfirmedRoute>()?.ref)
    }

    private fun assertNotNullEntry() = kotlin.test.assertNotNull(nav.currentBackStackEntry)

    @Test
    fun `nothing in progress on the list`() {
        assertFalse(nav.hasBookingInProgress())
        onNav { navigateToBooking("burullus-dawn", "dep-2") }
        assertTrue(nav.hasBookingInProgress())
    }

    @Test
    fun `back from a trip opened over a hold returns to the countdown`() {
        holdUnderLinkedTrip()
        assertTrue(nav.hasBookingInProgress())

        onNav { popBackStack() }

        assertTrue(onTop<HoldRoute>())
    }

    @Test
    fun `continue from a trip opened over a hold goes back to that hold instead of a second booking`() {
        holdUnderLinkedTrip()

        onNav { navigateToBooking("burullus-murals", "dep-9") }

        assertTrue(onTop<HoldRoute>())
        assertEquals(true, nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>(ALREADY_HELD_KEY))
        // Only the one date + party, the one under the hold.
        val bookings = nav.currentBackStack.value.count { it.destination.hasRoute<BookingRoute>() }
        assertEquals(1, bookings)
    }

    @Test
    fun `without a hold continue opens date and party`() {
        onNav {
            navigate(TripStub("burullus-dawn"))
            navigateToBooking("burullus-dawn", "dep-2")
        }

        assertTrue(onTop<BookingRoute>())
    }

    @Test
    fun `a stored hold handed back instead of a second one replaces that date and party`() {
        onNav {
            navigate(TripStub("burullus-murals"))
            navigateToBooking("burullus-murals", "dep-9")
            navigateToHold(hold, alreadyHeld = true)
        }

        assertTrue(onTop<HoldRoute>())
        assertEquals(true, nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>(ALREADY_HELD_KEY))
        // The date + party that was about to place a second hold is gone: it belonged to another booking.
        assertEquals(0, nav.currentBackStack.value.count { it.destination.hasRoute<BookingRoute>() })

        // When the hold ends the user lands on the trip they were on.
        onNav { returnToDateSelection(holdExpired = false) }
        assertTrue(onTop<TripStub>())
    }

    @Test
    fun `the Home card opens the hold once however often it is tapped and its end returns to Home`() {
        onNav {
            navigateToHold(hold)
            navigateToHold(hold)
        }

        assertTrue(onTop<HoldRoute>())
        assertEquals(1, nav.currentBackStack.value.count { it.destination.hasRoute<HoldRoute>() })
        assertEquals(null, nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>(ALREADY_HELD_KEY))

        onNav { returnToDateSelection(holdExpired = true) }
        assertTrue(onTop<ListStub>())
    }

    @Test
    fun `a hold that ran out returns to its date and party and says so`() {
        onNav {
            navigateToBooking("burullus-dawn", "dep-2")
            navigateToHold(hold)
            returnToDateSelection(holdExpired = true)
        }

        assertTrue(onTop<BookingRoute>())
        assertEquals(HOLD_ENDED_EXPIRED, nav.currentBackStackEntry?.savedStateHandle?.get<String>(HOLD_ENDED_KEY))
    }

    @Test
    fun `a released hold returns to date and party marked released`() {
        onNav {
            navigateToBooking("burullus-dawn", "dep-2")
            navigateToHold(hold)
            returnToDateSelection(holdExpired = false)
        }

        assertTrue(onTop<BookingRoute>())
        assertEquals(HOLD_ENDED_RELEASED, nav.currentBackStackEntry?.savedStateHandle?.get<String>(HOLD_ENDED_KEY))
    }

    @Test
    fun `a hold just placed from date and party offers the reminder prompt - one reopened does not`() {
        onNav {
            navigateToBooking("burullus-dawn", "dep-2")
            navigateToHold(hold)
        }
        assertEquals(true, nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>(REMINDER_PROMPT_KEY))

        // Home's "Continue your booking" card opens the same hold again: no prompt.
        onNav {
            popBackStack<ListStub>(inclusive = false)
            navigateToHold(hold)
        }
        assertEquals(null, nav.currentBackStackEntry?.savedStateHandle?.get<Boolean>(REMINDER_PROMPT_KEY))
    }

    @Test
    fun `a tapped reminder goes back to its held seats when they are on the stack`() {
        holdUnderLinkedTrip()

        onNav { navigateToHoldByRef(hold.ref) }

        assertTrue(onTop<HoldRoute>())
        assertFalse(nav.currentBackStack.value.any { it.destination.hasRoute<OpenHoldRoute>() })
    }

    @Test
    fun `a tapped reminder for a hold not on the stack reads it first and its seats then take its place`() {
        onNav { navigateToHoldByRef(hold.ref) }
        assertTrue(onTop<OpenHoldRoute>())

        onNav { openHeldSeats(hold) }

        assertTrue(onTop<HoldRoute>())
        assertFalse(nav.currentBackStack.value.any { it.destination.hasRoute<OpenHoldRoute>() })
        // Back from the held seats is where the tap landed.
        assertTrue(nav.previousBackStackEntry?.destination?.hasRoute<ListStub>() == true)
    }

    /** MV-M4: the server's accepted methods ride on the route, so test cash shows from the first frame; none stays none. */
    @Test
    fun `the held seats' route keeps the accepted methods`() {
        val withTestCash = hold.copy(paymentMethods = listOf("card", "vodafone_cash", "test_cash"))
        onNav { navigateToHold(withTestCash) }
        assertEquals(withTestCash, nav.currentBackStackEntry?.toRoute<HoldRoute>())
    }

    @Test
    fun `a route without accepted methods reads none - not an empty list`() {
        onNav { navigateToHold(hold) }
        assertNull(nav.currentBackStackEntry?.toRoute<HoldRoute>()?.paymentMethods)
    }
}

/** Stand-in for the trip list (navigation reflects on the route class, so it is not private). */
@Serializable
internal data object ListStub

/** Stand-in for a trip page. */
@Serializable
internal data class TripStub(
    val slug: String,
)

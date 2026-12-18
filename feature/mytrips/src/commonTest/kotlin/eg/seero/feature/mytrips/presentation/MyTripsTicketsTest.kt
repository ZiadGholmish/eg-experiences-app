package eg.seero.feature.mytrips.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.mytrips.data.FakeMyTripsRepository
import eg.seero.feature.mytrips.data.UpcomingTickets
import eg.seero.feature.mytrips.model.MyBookingDto
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * My trips hands each Upcoming it reads to the codes fetched ahead (MO-M2), after the list is shown and without waiting:
 * the list, and a pull's indicator, never depend on the codes. A pull or a changed list asks for them fresh; a failed read
 * asks for none.
 */
class MyTripsTicketsTest {
    private val signedIn = SessionState.SignedIn("Sara", profileComplete = true, providers = setOf("google"))

    /** Every hand-over, as the references and whether it was forced. Never completes anything: it is fire-and-forget. */
    private class RecordingTickets : UpcomingTickets {
        val calls = mutableListOf<Pair<List<String>, Boolean>>()

        override fun refresh(
            bookings: List<MyBookingDto>,
            force: Boolean,
        ) {
            calls += bookings.map { it.ref } to force
        }
    }

    @Test
    fun `each Upcoming read is handed over once shown - a visit unforced - a pull forced - and the pull ends on the list alone`() =
        runViewModelTest {
            val tickets = RecordingTickets()
            val vm = MyTripsViewModel(FakeMyTripsRepository(session = signedIn), tickets)
            advanceUntilIdle()

            assertIs<SectionLoad.Loaded<*>>(vm.uiState.value.upcoming)
            assertEquals(listOf(listOf("BRL-7K4M2X9P", "BRL-9Q3R5T7V") to false), tickets.calls)

            vm.refresh()
            advanceUntilIdle()
            vm.pullToRefresh()
            advanceUntilIdle()

            assertEquals(listOf(false, false, true), tickets.calls.map { it.second })
            assertFalse(vm.uiState.value.refreshing, "the indicator went with the list and the waiting list")
        }

    @Test
    fun `an Upcoming that changed - not a 304 - asks for every code again`() =
        runViewModelTest {
            val tickets = RecordingTickets()
            val repository = FakeMyTripsRepository(session = signedIn).apply { upcomingUnchanged = false }
            MyTripsViewModel(repository, tickets)
            advanceUntilIdle()

            assertEquals(listOf(true), tickets.calls.map { it.second }, "a refund re-issues a code without changing its status")
        }

    @Test
    fun `an Upcoming that could not be read hands nothing over`() =
        runViewModelTest {
            val tickets = RecordingTickets()
            MyTripsViewModel(FakeMyTripsRepository(session = signedIn, bookings = { _, _ -> AppResult.Failure(AppError.Network) }), tickets)
            advanceUntilIdle()

            assertTrue(tickets.calls.isEmpty())
        }
}
